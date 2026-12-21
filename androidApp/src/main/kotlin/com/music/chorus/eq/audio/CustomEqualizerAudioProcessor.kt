package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.eq.data.ParametricEQ
import pushkar.chorus.music.eq.data.ParametricEQBand
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Click-free, thread-safe ExoPlayer [AudioProcessor] with:
 * - Lock-free `@Volatile` snapshot swaps (UI thread never races the audio thread)
 * - In-place biquad coefficient updates (no delay-line wipe pops while dragging sliders)
 * - Automatic headroom safety (never hard-clips into buzzing distortion)
 * - Gentle `tanh` soft limiter ceiling at 0.98
 * - Support for both `PCM_16BIT` and `PCM_FLOAT` streams
 */
@UnstableApi
@SuppressWarnings("Deprecated")
class CustomEqualizerAudioProcessor : AudioProcessor {

    private var sampleRate = 0
    private var channelCount = 0
    private var encoding = C.ENCODING_INVALID
    private var isActive = false

    @Volatile
    private var equalizerEnabled = false

    @Volatile
    private var filters: List<BiquadFilter> = emptyList()

    @Volatile
    private var targetPreampGain: Double = 1.0
    private var smoothedPreampGain: Double = 1.0

    @Volatile
    private var pendingProfile: ParametricEQ? = null

    private var internalBuffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    companion object {
        private const val TAG = "CustomEqualizerAudioProcessor"
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private const val SOFT_CLIP_KNEE = 0.85
        private const val SOFT_CLIP_HEADROOM = 1.0 - SOFT_CLIP_KNEE
        private const val GAIN_SMOOTH_ALPHA = 0.002
    }

    @Synchronized
    fun applyProfile(parametricEQ: ParametricEQ) {
        if (sampleRate == 0) {
            pendingProfile = parametricEQ
            equalizerEnabled = true
            return
        }

        val activeBands = parametricEQ.bands.filter { it.enabled && it.frequency < sampleRate * 0.45 }
        val maxBoost = activeBands.maxOfOrNull { it.gain }?.coerceAtLeast(0.0) ?: 0.0
        val overlapMargin = if (activeBands.count { it.gain > 1.0 } >= 2) 1.0 else 0.0
        val safePreampDb = minOf(parametricEQ.preamp, -(maxBoost + overlapMargin)).coerceIn(-24.0, 12.0)
        targetPreampGain = 10.0.pow(safePreampDb / 20.0)

        val current = filters
        val canUpdateInPlace = current.size == activeBands.size &&
            current.indices.all { current[it].filterType == activeBands[it].filterType }

        if (canUpdateInPlace) {
            // Update coefficients in place so delay lines stay continuous (zero clicks/pops on slider drag).
            for (i in activeBands.indices) {
                val band = activeBands[i]
                current[i].updateParams(sampleRate, band.frequency, band.gain, band.q)
            }
        } else {
            filters = activeBands.map { band ->
                BiquadFilter(
                    sampleRate = sampleRate,
                    frequency = band.frequency,
                    gain = band.gain,
                    q = band.q,
                    filterType = band.filterType,
                )
            }
        }

        equalizerEnabled = true
        Timber.tag(TAG).d("Applied EQ (${activeBands.size} bands, safePreamp=${safePreampDb}dB, inPlace=$canUpdateInPlace)")
    }

    @Synchronized
    fun disable() {
        equalizerEnabled = false
        targetPreampGain = 1.0
        pendingProfile = null
        Timber.tag(TAG).d("Equalizer disabled")
    }

    fun isEnabled(): Boolean = equalizerEnabled

    /** Transparent soft limiter preventing harsh hard-clipping above [SOFT_CLIP_KNEE]. */
    private fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = abs(x)
        if (ax <= SOFT_CLIP_KNEE) return x
        val excess = (ax - SOFT_CLIP_KNEE) / SOFT_CLIP_HEADROOM
        val limited = SOFT_CLIP_KNEE + SOFT_CLIP_HEADROOM * tanh(excess)
        return if (x >= 0.0) limited else -limited
    }

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        if ((encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) || channelCount !in 1..2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        pendingProfile?.let { profile ->
            pendingProfile = null
            applyProfile(profile)
        }

        smoothedPreampGain = targetPreampGain
        isActive = true
        return inputAudioFormat
    }

    override fun isActive(): Boolean = isActive

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val activeFilters = filters
        if (!equalizerEnabled || activeFilters.isEmpty()) {
            val out = replaceOutputBuffer(remaining)
            out.put(inputBuffer)
            out.flip()
            return
        }

        val out = replaceOutputBuffer(remaining)
        val targetGain = targetPreampGain

        when (encoding) {
            C.ENCODING_PCM_16BIT -> process16Bit(inputBuffer, out, activeFilters, targetGain)
            C.ENCODING_PCM_FLOAT -> processFloat(inputBuffer, out, activeFilters, targetGain)
            else -> out.put(inputBuffer)
        }
        out.flip()
    }

    private fun process16Bit(
        input: ByteBuffer,
        output: ByteBuffer,
        activeFilters: List<BiquadFilter>,
        targetGain: Double,
    ) {
        val frames = (input.remaining() / 2) / channelCount
        repeat(frames) {
            smoothedPreampGain += (targetGain - smoothedPreampGain) * GAIN_SMOOTH_ALPHA
            val g = smoothedPreampGain
            if (channelCount == 1) {
                var s = (input.getShort().toDouble() / 32768.0) * g
                for (i in activeFilters.indices) {
                    s = activeFilters[i].processSample(s)
                }
                val outS = (softLimit(s) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
                output.putShort(outS)
            } else {
                var l = (input.getShort().toDouble() / 32768.0) * g
                var r = (input.getShort().toDouble() / 32768.0) * g
                for (i in activeFilters.indices) {
                    val (nl, nr) = activeFilters[i].processStereo(l, r)
                    l = nl
                    r = nr
                }
                val outL = (softLimit(l) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
                val outR = (softLimit(r) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
                output.putShort(outL)
                output.putShort(outR)
            }
        }
    }

    private fun processFloat(
        input: ByteBuffer,
        output: ByteBuffer,
        activeFilters: List<BiquadFilter>,
        targetGain: Double,
    ) {
        val frames = (input.remaining() / 4) / channelCount
        repeat(frames) {
            smoothedPreampGain += (targetGain - smoothedPreampGain) * GAIN_SMOOTH_ALPHA
            val g = smoothedPreampGain
            if (channelCount == 1) {
                var s = input.getFloat().toDouble() * g
                for (i in activeFilters.indices) {
                    s = activeFilters[i].processSample(s)
                }
                output.putFloat(softLimit(s).toFloat())
            } else {
                var l = input.getFloat().toDouble() * g
                var r = input.getFloat().toDouble() * g
                for (i in activeFilters.indices) {
                    val (nl, nr) = activeFilters[i].processStereo(l, r)
                    l = nl
                    r = nr
                }
                output.putFloat(softLimit(l).toFloat())
                output.putFloat(softLimit(r).toFloat())
            }
        }
    }

    override fun getOutput(): ByteBuffer {
        val buffer = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return buffer
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer.remaining() == 0

    @Deprecated("Deprecated in Java")
    override fun flush() {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        filters.forEach { it.reset() }
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (internalBuffer.capacity() < size) {
            internalBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            internalBuffer.clear()
        }
        outputBuffer = internalBuffer
        return internalBuffer
    }

    override fun reset() {
        @Suppress("DEPRECATION")
        flush()
        internalBuffer = EMPTY_BUFFER
        sampleRate = 0
        channelCount = 0
        encoding = C.ENCODING_INVALID
        isActive = false
        filters = emptyList()
    }

    override fun queueEndOfStream() {
        inputEnded = true
    }
}
