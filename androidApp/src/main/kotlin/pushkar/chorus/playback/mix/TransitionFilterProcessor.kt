package pushkar.chorus.music.playback.mix

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * Per-deck transition DSP processor for dual-deck crossmix blending:
 *  - 24 dB/oct Butterworth SVF low-pass & high-pass filters (cascaded 2-stage ZDF/TPT)
 *  - 3-band DJ EQ (low shelf 250 Hz, mid peak 1 kHz, high shelf 4 kHz)
 *  - Lazily allocated feedback delay for tempo-synced echo-out tails
 *  - Smooth overlap headroom trim
 *
 * Zero CPU overhead when idle (bypassed when filters are open, EQ is flat, echo is off, and trim is 1.0).
 */
class TransitionFilterProcessor : BaseAudioProcessor() {

    @Volatile private var targetLowPassHz = OPEN_HZ
    @Volatile private var targetHighPassHz = OFF_HZ
    @Volatile private var targetLowDb = 0f
    @Volatile private var targetMidDb = 0f
    @Volatile private var targetHighDb = 0f
    @Volatile private var targetHeadroomGain = 1f

    @Volatile private var echoEngaged = false
    @Volatile private var echoTargetSend = 0f
    @Volatile private var echoTargetDry = 1f
    @Volatile private var echoSeconds = 0f
    @Volatile private var echoGeneration = 0
    @Volatile private var pendingEchoRing: FloatArray? = null
    @Volatile private var echoFormatRate = 0
    @Volatile private var echoFormatChannels = 0

    @Volatile var leadUs: Long = 0L

    private var channelCount = 0
    private var sampleRate = 0
    private var encoding = C.ENCODING_PCM_16BIT

    private var currentLowPassHz = OPEN_HZ
    private var currentHighPassHz = OFF_HZ
    private var currentLowDb = 0f
    private var currentMidDb = 0f
    private var currentHighDb = 0f
    private var currentHeadroomGain = 1f

    // 2 cascaded SVF stages, 2 integrator states (ic1eq, ic2eq) per stage per channel.
    private var lowState = FloatArray(0)
    private var highState = FloatArray(0)
    private val lowA1 = FloatArray(STAGES)
    private val lowA2 = FloatArray(STAGES)
    private val lowA3 = FloatArray(STAGES)
    private val highA1 = FloatArray(STAGES)
    private val highA2 = FloatArray(STAGES)
    private val highA3 = FloatArray(STAGES)
    private val highK = FloatArray(STAGES)

    // 3 biquad EQ bands: b0, b1, b2, a1, a2 normalized per band.
    private val eqCoeffs = FloatArray(EQ_BANDS * 5)
    private var eqState = FloatArray(0)

    // Echo delay state (audio-thread owned except pendingEchoRing handoff).
    private var echoRing = FloatArray(0)
    private var echoSeenGeneration = 0
    private var echoDelayFrames = 0
    private var echoPos = 0
    private var echoSend = 0f
    private var echoDry = 1f
    private var echoLowState = FloatArray(0)
    private var echoHighState = FloatArray(0)
    private var echoLowCoeff = 0f
    private var echoHighCoeff = 0f

    fun setCutoffs(lowPassHz: Float, highPassHz: Float) {
        targetLowPassHz = lowPassHz.coerceIn(MIN_HZ, OPEN_HZ)
        targetHighPassHz = highPassHz.coerceIn(OFF_HZ, MAX_HIGH_PASS_HZ)
    }

    fun setEq(lowDb: Float, midDb: Float, highDb: Float) {
        targetLowDb = lowDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB)
        targetMidDb = midDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB)
        targetHighDb = highDb.coerceIn(MIN_EQ_DB, MAX_EQ_DB)
    }

    fun setHeadroomGain(gain: Float) {
        targetHeadroomGain = gain.coerceIn(0.5f, 1f)
    }

    fun setBassGain(gain: Float) {
        val g = gain.coerceIn(0.05f, 1f)
        targetLowDb = if (g >= 0.99f) 0f else (20f * log10(g)).coerceIn(MIN_EQ_DB, 0f)
    }

    fun setEcho(delaySeconds: Float, send: Float, dry: Float = 1f) {
        val clampedDelay = delaySeconds.coerceIn(0.05f, MAX_ECHO_SECONDS)
        if (!echoEngaged || abs(clampedDelay - echoSeconds) > 0.005f) {
            val frames = (clampedDelay * echoFormatRate).toInt().coerceAtLeast(1)
            val needed = frames * echoFormatChannels.coerceAtLeast(1)
            if (needed > echoRing.size) {
                pendingEchoRing = FloatArray(needed)
            }
            echoSeconds = clampedDelay
            echoGeneration++
        }
        echoTargetSend = send.coerceIn(0f, 1f)
        echoTargetDry = dry.coerceIn(0f, 1f)
        echoEngaged = echoTargetSend > 0.001f || echoSend > 0.001f
    }

    fun parkEcho() {
        echoEngaged = false
        echoTargetSend = 0f
        echoTargetDry = 1f
    }

    fun open() {
        setCutoffs(OPEN_HZ, OFF_HZ)
        setEq(0f, 0f, 0f)
        setHeadroomGain(1f)
        parkEcho()
    }

    fun resetImmediate() {
        open()
        currentLowPassHz = OPEN_HZ
        currentHighPassHz = OFF_HZ
        currentLowDb = 0f
        currentMidDb = 0f
        currentHighDb = 0f
        currentHeadroomGain = 1f
        echoSend = 0f
        echoDry = 1f
        lowState.fill(0f)
        highState.fill(0f)
        eqState.fill(0f)
        echoLowState.fill(0f)
        echoHighState.fill(0f)
        echoRing.fill(0f)
    }

    private fun isEqFlat(): Boolean =
        abs(targetLowDb) < 0.05f && abs(targetMidDb) < 0.05f && abs(targetHighDb) < 0.05f &&
            abs(currentLowDb) < 0.05f && abs(currentMidDb) < 0.05f && abs(currentHighDb) < 0.05f

    private fun isFilterOpen(): Boolean =
        targetLowPassHz >= OPEN_HZ - SETTLED_HZ && currentLowPassHz >= OPEN_HZ - SETTLED_HZ &&
            targetHighPassHz <= OFF_HZ + SETTLED_HZ && currentHighPassHz <= OFF_HZ + SETTLED_HZ

    private fun isBypassed(): Boolean =
        isFilterOpen() && isEqFlat() && !echoEngaged &&
            abs(targetHeadroomGain - 1f) < 0.005f && abs(currentHeadroomGain - 1f) < 0.005f

    override fun isActive(): Boolean = super.isActive() && !isBypassed()

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        encoding = inputAudioFormat.encoding
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount.coerceIn(1, 8)
        echoFormatRate = sampleRate
        echoFormatChannels = channelCount

        val svfSize = channelCount * STAGES * 2
        if (lowState.size != svfSize) {
            lowState = FloatArray(svfSize)
            highState = FloatArray(svfSize)
        }
        val eqSize = channelCount * EQ_BANDS * 2
        if (eqState.size != eqSize) {
            eqState = FloatArray(eqSize)
        }
        if (echoLowState.size != channelCount) {
            echoLowState = FloatArray(channelCount)
            echoHighState = FloatArray(channelCount)
        }
        echoLowCoeff = onePoleCoeff(ECHO_LOW_PASS_HZ, sampleRate)
        echoHighCoeff = onePoleCoeff(ECHO_HIGH_PASS_HZ, sampleRate)
        echoSeenGeneration = echoGeneration - 1

        currentLowPassHz = targetLowPassHz
        currentHighPassHz = targetHighPassHz
        currentLowDb = targetLowDb
        currentMidDb = targetMidDb
        currentHighDb = targetHighDb
        currentHeadroomGain = targetHeadroomGain
        updateSvfCoefficients()
        updateEqCoefficients()
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)

        if (isBypassed() || channelCount <= 0 || sampleRate <= 0) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        glideParameters()
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        val frameSize = bytesPerSample * channelCount
        val frameCount = remaining / frameSize
        val trim = currentHeadroomGain
        val doLow = currentLowPassHz < OPEN_HZ - SETTLED_HZ
        val doHigh = currentHighPassHz > OFF_HZ + SETTLED_HZ
        val doEq = !isEqFlat()
        val doEcho = echoEngaged

        if (doEcho) prepareEchoBuffer()

        for (frame in 0 until frameCount) {
            for (ch in 0 until channelCount) {
                var s = if (encoding == C.ENCODING_PCM_FLOAT) {
                    inputBuffer.float
                } else {
                    inputBuffer.short / 32768f
                }

                if (doLow) s = processSvfLowPass(s, ch)
                if (doHigh) s = processSvfHighPass(s, ch)
                if (doEq) s = processEq(s, ch)
                if (doEcho) s = processEcho(s, ch)
                s *= trim

                if (encoding == C.ENCODING_PCM_FLOAT) {
                    output.putFloat(s)
                } else {
                    val pcm16 = (s * 32767f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    output.putShort(pcm16.toShort())
                }
            }
        }
        // Copy any trailing partial bytes unchanged (shouldn't happen for aligned PCM).
        if (inputBuffer.hasRemaining()) {
            output.put(inputBuffer)
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        lowState.fill(0f)
        highState.fill(0f)
        eqState.fill(0f)
        echoLowState.fill(0f)
        echoHighState.fill(0f)
    }

    override fun onReset() {
        resetImmediate()
    }

    private fun glideParameters() {
        currentLowPassHz = glideLog(currentLowPassHz, targetLowPassHz, 0.25f)
        currentHighPassHz = glideLog(currentHighPassHz, targetHighPassHz, 0.25f)
        currentLowDb += (targetLowDb - currentLowDb) * 0.22f
        currentMidDb += (targetMidDb - currentMidDb) * 0.22f
        currentHighDb += (targetHighDb - currentHighDb) * 0.22f
        currentHeadroomGain += (targetHeadroomGain - currentHeadroomGain) * 0.25f
        echoSend += (echoTargetSend - echoSend) * 0.25f
        echoDry += (echoTargetDry - echoDry) * 0.25f
        updateSvfCoefficients()
        updateEqCoefficients()
    }

    private fun glideLog(current: Float, target: Float, alpha: Float): Float {
        if (current <= 0f || target <= 0f) return target
        return exp(ln(current) + (ln(target) - ln(current)) * alpha)
    }

    private fun updateSvfCoefficients() {
        val lpHz = currentLowPassHz.coerceIn(MIN_HZ, (sampleRate * 0.45f).coerceAtMost(OPEN_HZ))
        val hpHz = currentHighPassHz.coerceIn(OFF_HZ, (sampleRate * 0.45f).coerceAtMost(MAX_HIGH_PASS_HZ))
        val gLp = tan(PI * lpHz / sampleRate).toFloat()
        val gHp = tan(PI * hpHz / sampleRate).toFloat()
        for (stage in 0 until STAGES) {
            val k = BUTTERWORTH_K[stage]
            val a1Lp = 1f / (1f + gLp * (gLp + k))
            lowA1[stage] = a1Lp
            lowA2[stage] = gLp * a1Lp
            lowA3[stage] = gLp * gLp * a1Lp

            val a1Hp = 1f / (1f + gHp * (gHp + k))
            highA1[stage] = a1Hp
            highA2[stage] = gHp * a1Hp
            highA3[stage] = gHp * gHp * a1Hp
            highK[stage] = k
        }
    }

    private fun processSvfLowPass(input: Float, ch: Int): Float {
        var v0 = input
        for (stage in 0 until STAGES) {
            val base = (ch * STAGES + stage) * 2
            val ic1 = lowState[base]
            val ic2 = lowState[base + 1]
            val v3 = v0 - ic2
            val v1 = lowA1[stage] * ic1 + lowA2[stage] * v3
            val v2 = ic2 + lowA2[stage] * ic1 + lowA3[stage] * v3
            lowState[base] = 2f * v1 - ic1
            lowState[base + 1] = 2f * v2 - ic2
            v0 = v2
        }
        return v0
    }

    private fun processSvfHighPass(input: Float, ch: Int): Float {
        var v0 = input
        for (stage in 0 until STAGES) {
            val base = (ch * STAGES + stage) * 2
            val ic1 = highState[base]
            val ic2 = highState[base + 1]
            val v3 = v0 - ic2
            val v1 = highA1[stage] * ic1 + highA2[stage] * v3
            val v2 = ic2 + highA2[stage] * ic1 + highA3[stage] * v3
            highState[base] = 2f * v1 - ic1
            highState[base + 1] = 2f * v2 - ic2
            v0 = v0 - highK[stage] * v1 - v2
        }
        return v0
    }

    private fun updateEqCoefficients() {
        writeLowShelf(0, 250f, currentLowDb)
        writePeaking(5, 1_000f, currentMidDb, 0.9f)
        writeHighShelf(10, 4_000f, currentHighDb)
    }

    private fun writeLowShelf(offset: Int, freq: Float, db: Float) {
        val a = 10.0.pow(db / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2.0 * sqrt(2.0)
        val sqrtA2 = 2.0 * sqrt(a) * alpha
        val b0 = a * ((a + 1) - (a - 1) * cosW + sqrtA2)
        val b1 = 2 * a * ((a - 1) - (a + 1) * cosW)
        val b2 = a * ((a + 1) - (a - 1) * cosW - sqrtA2)
        val a0 = (a + 1) + (a - 1) * cosW + sqrtA2
        val a1 = -2 * ((a - 1) + (a + 1) * cosW)
        val a2 = (a + 1) + (a - 1) * cosW - sqrtA2
        storeBiquad(offset, b0, b1, b2, a0, a1, a2)
    }

    private fun writeHighShelf(offset: Int, freq: Float, db: Float) {
        val a = 10.0.pow(db / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val sinW = sin(w0)
        val alpha = sinW / 2.0 * sqrt(2.0)
        val sqrtA2 = 2.0 * sqrt(a) * alpha
        val b0 = a * ((a + 1) + (a - 1) * cosW + sqrtA2)
        val b1 = -2 * a * ((a - 1) + (a + 1) * cosW)
        val b2 = a * ((a + 1) + (a - 1) * cosW - sqrtA2)
        val a0 = (a + 1) - (a - 1) * cosW + sqrtA2
        val a1 = 2 * ((a - 1) - (a + 1) * cosW)
        val a2 = (a + 1) - (a - 1) * cosW - sqrtA2
        storeBiquad(offset, b0, b1, b2, a0, a1, a2)
    }

    private fun writePeaking(offset: Int, freq: Float, db: Float, q: Float) {
        val a = 10.0.pow(db / 40.0)
        val w0 = 2.0 * PI * freq / sampleRate
        val cosW = cos(w0)
        val alpha = sin(w0) / (2.0 * q)
        val b0 = 1 + alpha * a
        val b1 = -2 * cosW
        val b2 = 1 - alpha * a
        val a0 = 1 + alpha / a
        val a1 = -2 * cosW
        val a2 = 1 - alpha / a
        storeBiquad(offset, b0, b1, b2, a0, a1, a2)
    }

    private fun storeBiquad(offset: Int, b0: Double, b1: Double, b2: Double, a0: Double, a1: Double, a2: Double) {
        val inv = 1.0 / a0
        eqCoeffs[offset] = (b0 * inv).toFloat()
        eqCoeffs[offset + 1] = (b1 * inv).toFloat()
        eqCoeffs[offset + 2] = (b2 * inv).toFloat()
        eqCoeffs[offset + 3] = (a1 * inv).toFloat()
        eqCoeffs[offset + 4] = (a2 * inv).toFloat()
    }

    private fun processEq(input: Float, ch: Int): Float {
        var x = input
        for (band in 0 until EQ_BANDS) {
            val c = band * 5
            val s = (ch * EQ_BANDS + band) * 2
            val z1 = eqState[s]
            val z2 = eqState[s + 1]
            val y = eqCoeffs[c] * x + z1
            eqState[s] = eqCoeffs[c + 1] * x - eqCoeffs[c + 3] * y + z2
            eqState[s + 1] = eqCoeffs[c + 2] * x - eqCoeffs[c + 4] * y
            x = y
        }
        return x
    }

    private fun prepareEchoBuffer() {
        pendingEchoRing?.let {
            echoRing = it
            pendingEchoRing = null
        }
        if (echoSeenGeneration != echoGeneration) {
            echoSeenGeneration = echoGeneration
            echoRing.fill(0f)
            echoLowState.fill(0f)
            echoHighState.fill(0f)
            echoDelayFrames = (echoSeconds * sampleRate).toInt()
                .coerceIn(1, (echoRing.size / channelCount.coerceAtLeast(1)).coerceAtLeast(1))
            echoPos = 0
        }
        if (echoDelayFrames <= 0 || echoRing.isEmpty()) return
        if (echoTargetSend <= 0.001f && echoSend <= 0.001f) {
            echoEngaged = false
        }
    }

    private fun processEcho(input: Float, ch: Int): Float {
        if (echoDelayFrames <= 0 || echoRing.isEmpty()) return input
        val idx = echoPos * channelCount + ch
        val delayed = echoRing[idx]
        // Darken & thin feedback tail so repeats sit naturally behind the incoming track.
        var fb = echoLowState[ch] + echoLowCoeff * (delayed - echoLowState[ch])
        echoLowState[ch] = fb
        echoHighState[ch] += echoHighCoeff * (fb - echoHighState[ch])
        fb -= echoHighState[ch]
        val writeVal = (input * echoSend + fb * ECHO_FEEDBACK).coerceIn(-2f, 2f)
        echoRing[idx] = writeVal
        if (ch == channelCount - 1) {
            echoPos = (echoPos + 1) % echoDelayFrames
        }
        return input * echoDry + delayed * 0.7f
    }

    private fun onePoleCoeff(cutoffHz: Float, sr: Int): Float =
        (1.0 - exp(-2.0 * PI * cutoffHz / sr)).toFloat().coerceIn(0.001f, 0.99f)

    companion object {
        const val OPEN_HZ = 20_000f
        const val OFF_HZ = 20f
        const val MIN_HZ = 80f
        const val MAX_HIGH_PASS_HZ = 4_000f
        private const val SETTLED_HZ = 15f
        const val MIN_EQ_DB = -12f
        const val MAX_EQ_DB = 6f
        private const val STAGES = 2
        private const val EQ_BANDS = 3
        private const val MAX_ECHO_SECONDS = 2.0f
        private const val ECHO_FEEDBACK = 0.56f
        private const val ECHO_LOW_PASS_HZ = 3_200f
        private const val ECHO_HIGH_PASS_HZ = 260f

        // 4th-order Butterworth damping factors (1/Q) for two cascaded biquads.
        private val BUTTERWORTH_K = floatArrayOf(0.76536685f, 1.8477591f)
    }
}
