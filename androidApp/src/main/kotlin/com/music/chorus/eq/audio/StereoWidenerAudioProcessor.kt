package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.tanh

/**
 * Clean-room bass-preserving Mid/Side Stereo Widener + true binaural Spatial 8D Orbit panner.
 *
 * Quality guarantees:
 * - Zero heap allocations inside [queueInput].
 * - Click-free ~15 ms wet/bypass mix ramping when toggling ON/OFF.
 * - Side channel high-passed at ~180 Hz so bass/kicks stay tight & centered.
 * - 8D Orbit uses equal-power panning + contralateral head-shadow LP + subtle ~0.35 ms ITD
 *   (no harsh volume-boost clipping).
 * - Transparent soft-knee ceiling (unity linear below 0.88 FS, smooth saturation above).
 */
@UnstableApi
class StereoWidenerAudioProcessor : BaseAudioProcessor() {

    @Volatile var widenerEnabled: Boolean = false
    @Volatile var widenAmount: Float = 1.35f
    @Volatile var spatial8dEnabled: Boolean = false
    @Volatile var spatial8dSpeedHz: Float = 0.14f
    @Volatile var spatial8dDepth: Float = 0.75f

    private var sampleRate = 48_000
    private var channelCount = 2
    private var isFloatEncoding = false
    private var phase = 0.0

    // Click-free ~15 ms mix ramps (audio thread only)
    private var widenMix = 0f
    private var orbitMix = 0f
    private var rampStep = 1f / 720f

    // 180 Hz low-pass for bass-preserving side extraction + dedicated side presence FIR buffer.
    private var sideLp = 0f
    private var sideLpAlpha = 0.023f
    private var widenFirSide = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var widenFirIdx = 0

    // Contralateral head-shadow LP + rear HRTF pinna FIR + micro ITD buffers for true circular 8D orbit.
    private var shadowL = 0f
    private var shadowR = 0f
    private var shadowAlpha = 0.35f
    private var rearFirL = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var rearFirR = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var rearFirIdx = 0
    private var itdBufL = FloatArray(1)
    private var itdBufR = FloatArray(1)
    private var itdIdx = 0

    override fun isActive(): Boolean =
        super.isActive() && (widenerEnabled || spatial8dEnabled || widenMix > 0.0001f || orbitMix > 0.0001f)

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
        sideLpAlpha = (1.0 - exp(-2.0 * PI * 180.0 / sampleRate.toDouble())).toFloat().coerceIn(0.004f, 0.45f)
        shadowAlpha = (1.0 - exp(-2.0 * PI * 3200.0 / sampleRate.toDouble())).toFloat().coerceIn(0.08f, 0.90f)
        val itdLen = ((0.6f / 1000f) * sampleRate).toInt().coerceAtLeast(8)
        itdBufL = FloatArray(itdLen)
        itdBufR = FloatArray(itdLen)
        itdIdx = 0
        sideLp = 0f
        shadowL = 0f
        shadowR = 0f
        widenFirSide.fill(0f)
        widenFirIdx = 0
        rearFirL.fill(0f)
        rearFirR.fill(0f)
        rearFirIdx = 0
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        phase = 0.0
        sideLp = 0f
        shadowL = 0f
        shadowR = 0f
        itdBufL.fill(0f)
        itdBufR.fill(0f)
        itdIdx = 0
        widenFirSide.fill(0f)
        widenFirIdx = 0
        rearFirL.fill(0f)
        rearFirR.fill(0f)
        rearFirIdx = 0
        widenMix = if (widenerEnabled) 1f else 0f
        orbitMix = if (spatial8dEnabled) 1f else 0f
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetWiden = if (widenerEnabled) 1f else 0f
        val targetOrbit = if (spatial8dEnabled) 1f else 0f

        // Bit-exact passthrough when both modes are completely settled OFF.
        if (targetWiden == 0f && widenMix <= 0.0001f && targetOrbit == 0f && orbitMix <= 0.0001f) {
            widenMix = 0f
            orbitMix = 0f
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val width = widenAmount.coerceIn(1f, 1.8f)
        val speed = spatial8dSpeedHz.coerceIn(0.02f, 0.6f)
        val depth = spatial8dDepth.coerceIn(0f, 1f)
        val phaseInc = (2.0 * PI * speed) / sampleRate.toDouble()
        val itdLen = itdBufL.size
        val maxItdSamples = ((0.35f / 1000f) * sampleRate).toInt().coerceIn(1, itdLen - 1)
        val firLen = HrtfBinauralBank.TAP_COUNT

        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val frameBytes = channelCount * bytesPerSample
        val frames = remaining / frameBytes
        for (f in 0 until frames) {
            widenMix = stepToward(widenMix, targetWiden, rampStep)
            orbitMix = stepToward(orbitMix, targetOrbit, rampStep)

            val rawL = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f
            val rawR = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f
            var outL = rawL
            var outR = rawR

            if (widenMix > 0.0001f) {
                val mid = (rawL + rawR) * 0.5f
                val side = (rawL - rawR) * 0.5f
                // High-pass the side channel at ~180 Hz so sub-bass stays tight and centered.
                sideLp += sideLpAlpha * (side - sideLp)
                val sideLow = sideLp
                val sideHigh = side - sideLp
                // Dedicated Stereo Widener presence FIR for cleaner left-right separation (no rear notches).
                widenFirSide[widenFirIdx] = sideHigh
                val shapedSideHigh = HrtfBinauralBank.convolve(
                    widenFirSide,
                    widenFirIdx,
                    HrtfBinauralBank.widenerSideKernel,
                )
                widenFirIdx = (widenFirIdx + 1) % firLen
                val widenedSide = sideLow + shapedSideHigh * width
                val wL = mid + widenedSide
                val wR = mid - widenedSide
                // Gentle makeup trim keeps loudness balanced vs bypassed stereo.
                val trim = 1f / (1f + (width - 1f) * 0.22f)
                outL = rawL + (wL * trim - rawL) * widenMix
                outR = rawR + (wR * trim - rawR) * widenMix
            }

            if (orbitMix > 0.0001f) {
                val baseL = outL
                val baseR = outR
                itdBufL[itdIdx] = baseL
                itdBufR[itdIdx] = baseR

                // True circular angle: pan (left<->right) + backAmount (0 in front .. 1 behind head).
                val pan = sin(phase).toFloat() * depth // -1 (left) .. +1 (right)
                val backAmount = (-cos(phase).toFloat()).coerceAtLeast(0f) * depth
                val angle = (pan + 1f) * 0.25f * PI.toFloat()
                val gL = cos(angle)
                val gR = sin(angle)

                // Micro Woodworth ITD delay on the far ear for realistic spherical orbit
                val itdDelay = (abs(pan) * maxItdSamples).toInt().coerceIn(0, itdLen - 1)
                val delayedIdx = (itdIdx - itdDelay + itdLen) % itdLen
                val farL = itdBufL[delayedIdx]
                val farR = itdBufR[delayedIdx]
                itdIdx = (itdIdx + 1) % itdLen

                // Contralateral head-shadow low-pass darkening on the far ear
                shadowL += shadowAlpha * (farL - shadowL)
                shadowR += shadowAlpha * (farR - shadowR)
                val earL = if (pan > 0f) (baseL * (1f - pan) + shadowL * pan) else baseL
                val earR = if (pan < 0f) (baseR * (1f + pan) + shadowR * (-pan)) else baseR

                // Dedicated 8D rear pinna HRTF blend so the orbit genuinely wraps *behind* your head.
                rearFirL[rearFirIdx] = earL
                rearFirR[rearFirIdx] = earR
                val backL = HrtfBinauralBank.convolve(rearFirL, rearFirIdx, HrtfBinauralBank.orbitRearKernel)
                val backR = HrtfBinauralBank.convolve(rearFirR, rearFirIdx, HrtfBinauralBank.orbitRearKernel)
                rearFirIdx = (rearFirIdx + 1) % firLen

                val lSrc = earL + (backL - earL) * (backAmount * 0.85f)
                val rSrc = earR + (backR - earR) * (backAmount * 0.85f)

                // Subtle distance attenuation behind head + equal-power binaural pan (zero clipping boost)
                val depthTrim = 1f - backAmount * 0.14f
                val oL = lSrc * gL * 1.12f * depthTrim
                val oR = rSrc * gR * 1.12f * depthTrim
                outL = baseL + (oL - baseL) * orbitMix
                outR = baseR + (oR - baseR) * orbitMix

                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }

            // Transparent soft-knee limiter (linear & untouched below 0.88 FS)
            outL = softLimit(outL)
            outR = softLimit(outR)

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
