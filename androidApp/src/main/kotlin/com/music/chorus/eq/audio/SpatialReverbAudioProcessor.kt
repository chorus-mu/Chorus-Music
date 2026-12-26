package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.eq.ReverbSettings
import java.nio.ByteBuffer
import kotlin.math.exp
import kotlin.math.PI

/**
 * Clean-room lightweight stereo algorithmic reverb processor matching Desktop's 6 room presets
 * and fine-tuning parameters (`dry`, `wet`, `decay`, `preDelay`, `damping`, `reflections`).
 */
@UnstableApi
class SpatialReverbAudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var settings = ReverbSettings()

    private var sampleRate = 48_000
    private var channelCount = 2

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

    fun updateSettings(next: ReverbSettings) {
        settings = next
    }

    override fun isActive(): Boolean =
        super.isActive() && settings.enabled && settings.wet > 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount < 2) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount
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
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val s = settings
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        if (!s.enabled || s.wet <= 0) {
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val dryGain = (s.dry.coerceIn(0, 100) / 100f)
        val wetGain = (s.wet.coerceIn(0, 100) / 100f) * 0.28f
        val reflScale = (s.reflections.coerceIn(0, 100) / 100f)
        val decaySec = s.decay.coerceIn(0.1f, 10.0f)
        val feedback = (0.52f + 0.42f * (1f - exp(-decaySec / 2.2f))).coerceIn(0.35f, 0.94f)
        val dampHz = s.damping.coerceIn(500, 20_000).toFloat()
        val lpCoeff = (1f - exp(-2.0 * PI * dampHz / sampleRate)).toFloat().coerceIn(0.05f, 0.98f)
        val preDelaySamples = ((s.preDelay.coerceIn(0, 200) / 1000f) * sampleRate)
            .toInt()
            .coerceIn(0, preDelayBufL.size - 1)

        val frameBytes = channelCount * 2
        val frames = remaining / frameBytes
        for (f in 0 until frames) {
            val inL = inputBuffer.short / 32768f
            val inR = inputBuffer.short / 32768f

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

            val outL = (inL * dryGain + revL * wetGain).coerceIn(-1f, 1f)
            val outR = (inR * dryGain + revR * wetGain).coerceIn(-1f, 1f)
            outputBuffer.putShort((outL * 32767f).toInt().toShort())
            outputBuffer.putShort((outR * 32767f).toInt().toShort())
            for (extra in 2 until channelCount) {
                outputBuffer.putShort(inputBuffer.short)
            }
        }
        outputBuffer.flip()
    }
}
