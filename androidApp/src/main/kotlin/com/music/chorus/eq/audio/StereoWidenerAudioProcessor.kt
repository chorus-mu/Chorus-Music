package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Clean-room Mid/Side Stereo Widener + sinusoidal Spatial 8D Orbit panner.
 * Runs in real time inside ExoPlayer's existing audio sink chain.
 */
@UnstableApi
class StereoWidenerAudioProcessor : BaseAudioProcessor() {

    @Volatile var widenerEnabled: Boolean = false
    @Volatile var widenAmount: Float = 1.45f
    @Volatile var spatial8dEnabled: Boolean = false
    @Volatile var spatial8dSpeedHz: Float = 0.14f
    @Volatile var spatial8dDepth: Float = 0.75f

    private var sampleRate = 48_000
    private var channelCount = 2
    private var phase = 0.0

    override fun isActive(): Boolean =
        super.isActive() && (widenerEnabled || spatial8dEnabled)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount
        return inputAudioFormat
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        phase = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val doWiden = widenerEnabled
        val do8d = spatial8dEnabled
        if (!doWiden && !do8d) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val width = widenAmount.coerceIn(1f, 2f)
        val speed = spatial8dSpeedHz.coerceIn(0.02f, 0.6f)
        val depth = spatial8dDepth.coerceIn(0f, 1f)
        val phaseInc = (2.0 * PI * speed) / sampleRate.toDouble()

        val frameBytes = channelCount * 2
        val frames = remaining / frameBytes
        for (f in 0 until frames) {
            var l = inputBuffer.short / 32768f
            var r = inputBuffer.short / 32768f

            if (doWiden) {
                val mid = (l + r) * 0.5f
                val side = (l - r) * 0.5f * width
                l = (mid + side).coerceIn(-1f, 1f)
                r = (mid - side).coerceIn(-1f, 1f)
            }

            if (do8d) {
                // Equal-power sinusoidal orbit pan (-1..+1) scaled by depth
                val pan = sin(phase).toFloat() * depth
                val angle = (pan + 1f) * 0.25f * PI.toFloat()
                val gL = cos(angle)
                val gR = sin(angle)
                l = (l * gL * 1.25f).coerceIn(-1f, 1f)
                r = (r * gR * 1.25f).coerceIn(-1f, 1f)
                phase += phaseInc
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }

            outputBuffer.putShort((l * 32767f).toInt().toShort())
            outputBuffer.putShort((r * 32767f).toInt().toShort())
            for (extra in 2 until channelCount) {
                outputBuffer.putShort(inputBuffer.short)
            }
        }
        outputBuffer.flip()
    }
}
