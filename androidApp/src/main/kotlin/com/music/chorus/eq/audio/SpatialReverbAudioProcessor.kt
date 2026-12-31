package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.eq.ReverbSettings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh

/**
 * Clean-room stereo algorithmic reverb processor matching Desktop's 6 room presets
 * and fine-tuning parameters (`dry`, `wet`, `decay`, `preDelay`, `damping`, `reflections`).
 *
 * Upgraded with:
 * - 2 cascaded Schroeder allpass diffusers per channel (smooth, non-metallic room tail)
 * - Proper 0.25x comb-sum normalization (zero clipping on loud tracks / long halls)
 * - Click-free ~15 ms wet/bypass mix ramping
 * - Transparent soft-knee peak limiter (linear below 0.88 FS)
 */
@UnstableApi
class SpatialReverbAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var settings = ReverbSettings()

    private var sampleRate = 48_000
    private var channelCount = 2
    private var isFloatEncoding = false

    private var wetMix = 0f
    private var rampStep = 1f / 720f

    private var preDelayBufL = FloatArray(1)
    private var preDelayBufR = FloatArray(1)
    private var preDelayIdx = 0

    // 4 parallel damped feedback comb filters per channel (Schroeder/Freeverb style)
    private val combBaseMs = floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)
    private var combsL = Array(4) { FloatArray(1) }
    private var combsR = Array(4) { FloatArray(1) }
    private var combIdxL = IntArray(4)
    private var combIdxR = IntArray(4)
    private var dampL = FloatArray(4)
    private var dampR = FloatArray(4)

    // 2 cascaded Schroeder allpass diffusers per channel for lush, ringing-free diffusion
    private var apL1 = FloatArray(1)
    private var apL2 = FloatArray(1)
    private var apR1 = FloatArray(1)
    private var apR2 = FloatArray(1)
    private var apIdxL1 = 0
    private var apIdxL2 = 0
    private var apIdxR1 = 0
    private var apIdxR2 = 0

    fun updateSettings(next: ReverbSettings) {
        settings = next
    }

    override fun isActive(): Boolean = super.isActive() && (settings.enabled || wetMix > 0.0001f)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if ((inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount < 2
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        isFloatEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount
        rampStep = 1f / (sampleRate * 0.015f).coerceAtLeast(64f)
        initBuffers()
        return inputAudioFormat
    }

    private fun initBuffers() {
        val maxPreDelaySamples = ((200f / 1000f) * sampleRate).toInt().coerceAtLeast(1)
        preDelayBufL = FloatArray(maxPreDelaySamples)
        preDelayBufR = FloatArray(maxPreDelaySamples)
        preDelayIdx = 0

        combsL = Array(4) { i ->
            FloatArray(((combBaseMs[i] / 1000f) * sampleRate).toInt().coerceAtLeast(8))
        }
        combsR = Array(4) { i ->
            FloatArray((((combBaseMs[i] + 1.4f) / 1000f) * sampleRate).toInt().coerceAtLeast(8))
        }
        combIdxL = IntArray(4)
        combIdxR = IntArray(4)
        dampL = FloatArray(4)
        dampR = FloatArray(4)

        apL1 = FloatArray(((5.0f / 1000f) * sampleRate).toInt().coerceAtLeast(11))
        apL2 = FloatArray(((1.7f / 1000f) * sampleRate).toInt().coerceAtLeast(7))
        apR1 = FloatArray(((5.6f / 1000f) * sampleRate).toInt().coerceAtLeast(13))
        apR2 = FloatArray(((2.1f / 1000f) * sampleRate).toInt().coerceAtLeast(9))
        apIdxL1 = 0
        apIdxL2 = 0
        apIdxR1 = 0
        apIdxR2 = 0
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        preDelayBufL.fill(0f)
        preDelayBufR.fill(0f)
        preDelayIdx = 0
        for (i in 0..3) {
            combsL[i].fill(0f)
            combsR[i].fill(0f)
            combIdxL[i] = 0
            combIdxR[i] = 0
            dampL[i] = 0f
            dampR[i] = 0f
        }
        apL1.fill(0f)
        apL2.fill(0f)
        apR1.fill(0f)
        apR2.fill(0f)
        apIdxL1 = 0
        apIdxL2 = 0
        apIdxR1 = 0
        apIdxR2 = 0
        wetMix = if (settings.enabled && settings.wet > 0) 1f else 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val s = settings
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetMix = if (s.enabled && s.wet > 0) 1f else 0f
        if (targetMix == 0f && wetMix <= 0.0001f) {
            wetMix = 0f
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val dryGain = (s.dry.coerceIn(0, 100) / 100f)
        val wetGain = (s.wet.coerceIn(0, 100) / 100f) * 0.65f
        val reflScale = (s.reflections.coerceIn(0, 100) / 100f)
        val decaySec = s.decay.coerceIn(0.1f, 10.0f)
        val feedback = (0.50f + 0.40f * (1f - exp(-decaySec / 2.2f))).coerceIn(0.32f, 0.91f)
        val dampHz = s.damping.coerceIn(500, 20_000).toFloat()
        val lpCoeff = (1f - exp(-2.0 * PI * dampHz / sampleRate)).toFloat().coerceIn(0.05f, 0.98f)
        val preDelaySamples = ((s.preDelay.coerceIn(0, 200) / 1000f) * sampleRate)
            .toInt()
            .coerceIn(0, preDelayBufL.size - 1)

        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val frameBytes = channelCount * bytesPerSample
        val frames = remaining / frameBytes
        for (f in 0 until frames) {
            val inL = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f
            val inR = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f

            preDelayBufL[preDelayIdx] = inL
            preDelayBufR[preDelayIdx] = inR
            val readIdx = (preDelayIdx - preDelaySamples + preDelayBufL.size) % preDelayBufL.size
            val dL = preDelayBufL[readIdx]
            val dR = preDelayBufR[readIdx]
            preDelayIdx = (preDelayIdx + 1) % preDelayBufL.size

            var revL = 0f
            var revR = 0f
            val feedInL = dL * reflScale
            val feedInR = dR * reflScale
            for (i in 0..3) {
                val cL = combsL[i]
                val idxL = combIdxL[i]
                val yL = cL[idxL]
                dampL[i] += lpCoeff * (yL - dampL[i])
                cL[idxL] = feedInL + dampL[i] * feedback
                combIdxL[i] = (idxL + 1) % cL.size
                revL += yL

                val cR = combsR[i]
                val idxR = combIdxR[i]
                val yR = cR[idxR]
                dampR[i] += lpCoeff * (yR - dampR[i])
                cR[idxR] = feedInR + dampR[i] * feedback
                combIdxR[i] = (idxR + 1) % cR.size
                revR += yR
            }

            // Normalize 4 summed combs (0.25x) then diffuse through 2 cascaded Schroeder allpasses.
            var diffL = allpass(revL * 0.25f, apL1, apIdxL1, 0.50f)
            apIdxL1 = (apIdxL1 + 1) % apL1.size
            diffL = allpass(diffL, apL2, apIdxL2, 0.50f)
            apIdxL2 = (apIdxL2 + 1) % apL2.size

            var diffR = allpass(revR * 0.25f, apR1, apIdxR1, 0.50f)
            apIdxR1 = (apIdxR1 + 1) % apR1.size
            diffR = allpass(diffR, apR2, apIdxR2, 0.50f)
            apIdxR2 = (apIdxR2 + 1) % apR2.size

            wetMix = stepToward(wetMix, targetMix, rampStep)
            val mixL = inL * dryGain + diffL * wetGain
            val mixR = inR * dryGain + diffR * wetGain
            val outL = softLimit(inL + (mixL - inL) * wetMix)
            val outR = softLimit(inR + (mixR - inR) * wetMix)

            if (isFloatEncoding) {
                outputBuffer.putFloat(outL)
                outputBuffer.putFloat(outR)
                for (extra in 2 until channelCount) {
                    outputBuffer.putFloat(inputBuffer.float)
                }
            } else {
                outputBuffer.putShort((outL * 32767f).toInt().toShort())
                outputBuffer.putShort((outR * 32767f).toInt().toShort())
                for (extra in 2 until channelCount) {
                    outputBuffer.putShort(inputBuffer.short)
                }
            }
        }
        outputBuffer.flip()
    }

    private fun allpass(input: Float, buf: FloatArray, idx: Int, g: Float): Float {
        val bufOut = buf[idx]
        val out = -g * input + bufOut
        buf[idx] = input + g * bufOut
        return out
    }

    private fun stepToward(current: Float, target: Float, step: Float): Float = when {
        current < target -> (current + step).coerceAtMost(target)
        current > target -> (current - step).coerceAtLeast(target)
        else -> target
    }

    private fun softLimit(x: Float): Float {
        val knee = 0.88f
        val ceiling = 0.985f
        val a = abs(x)
        if (a <= knee) return x
        val headroom = ceiling - knee
        val over = (a - knee) / headroom
        val limited = knee + headroom * tanh(over.toDouble()).toFloat()
        return if (x >= 0f) limited else -limited
    }
}
