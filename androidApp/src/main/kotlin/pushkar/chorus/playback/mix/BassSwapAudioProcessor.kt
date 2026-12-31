package pushkar.chorus.music.playback.mix

import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class BassSwapAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var bassGain: Float = 1f // 1f = flat normal, 0f = bass cut during overlap

    private var prevIn = FloatArray(2)
    private var prevLow = FloatArray(2)
    private var alpha = 0.02f
    private var isFloatEncoding = false

    fun setBassGain(gain: Float) {
        bassGain = gain.coerceIn(0f, 1f)
    }

    override fun isActive(): Boolean = super.isActive() && bassGain < 0.99f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != androidx.media3.common.C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        isFloatEncoding = inputAudioFormat.encoding == androidx.media3.common.C.ENCODING_PCM_FLOAT
        val channels = inputAudioFormat.channelCount.coerceIn(1, 2)
        prevIn = FloatArray(channels)
        prevLow = FloatArray(channels)

        val dt = 1.0 / inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        val rc = 1.0 / (2.0 * PI * 120.0)
        alpha = (dt / (rc + dt)).toFloat().coerceIn(0.001f, 0.2f)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val gain = bassGain
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return
        val output = replaceOutputBuffer(remaining)

        if (gain >= 0.99f) {
            output.put(inputBuffer)
            output.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceIn(1, 2)
        var ch = 0
        if (isFloatEncoding) {
            while (inputBuffer.remaining() >= 4) {
                val sample = inputBuffer.float
                val low = prevLow[ch] + alpha * (sample - prevLow[ch])
                prevLow[ch] = low
                val high = sample - low
                output.putFloat((high + low * gain).coerceIn(-1f, 1f))
                ch = (ch + 1) % channels
            }
        } else {
            while (inputBuffer.remaining() >= 2) {
                val sample = inputBuffer.short.toFloat()
                val low = prevLow[ch] + alpha * (sample - prevLow[ch])
                prevLow[ch] = low
                val high = sample - low
                val mixed = (high + low * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                output.putShort(mixed.toShort())
                ch = (ch + 1) % channels
            }
        }
        output.flip()
    }

    override fun onReset() {
        bassGain = 1f
        prevIn.fill(0f)
        prevLow.fill(0f)
    }

    @Suppress("unused")
    private fun equalPowerPair(progress: Float): Pair<Float, Float> {
        val angle = progress.coerceIn(0f, 1f) * (PI / 2.0)
        return cos(angle).toFloat() to sin(angle).toFloat()
    }
}
