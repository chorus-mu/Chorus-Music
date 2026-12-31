package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.eq.data.ParametricEQ
import timber.log.Timber
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Click-free, thread-safe ExoPlayer [AudioProcessor] with:
 * - Lock-free `@Volatile` snapshot swaps (UI thread never races the audio thread)
 * - In-place biquad coefficient updates (no delay-line wipe pops while dragging sliders)
 * - Loudness-preserving preamp compensation (avoids severe volume drops on bass/treble modulation)
 * - Peak-aware envelope-following limiter (1 ms attack, 80 ms release) + `tanh` soft-knee safety ceiling
 * - Clean unity bypass when disabled or when System EQ is active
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

    // Peak-aware limiter state (audio thread only after configure/flush)
    private var limiterGain: Double = 1.0
    private var attackAlpha: Double = 0.02
    private var releaseAlpha: Double = 0.0003

    @Volatile
    private var pendingProfile: ParametricEQ? = null

    private var internalBuffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    companion object {
        private const val TAG = "CustomEqualizerAudioProcessor"
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
        private const val LIMITER_THRESHOLD = 0.92
        private const val SOFT_CLIP_KNEE = 0.92
        private const val SOFT_CLIP_CEILING = 0.985
        private const val SOFT_CLIP_HEADROOM = SOFT_CLIP_CEILING - SOFT_CLIP_KNEE
        private const val GAIN_SMOOTH_ALPHA = 0.002
        private const val LIMITER_ATTACK_SEC = 0.001
        private const val LIMITER_RELEASE_SEC = 0.080
    }

    @Synchronized
    fun applyProfile(parametricEQ: ParametricEQ) {
        if (sampleRate == 0) {
            pendingProfile = parametricEQ
            equalizerEnabled = true
            return
        }

        val activeBands = parametricEQ.bands.filter { it.enabled && it.frequency < sampleRate * 0.45 }
        val preampDb = parametricEQ.preamp.coerceIn(-24.0, 12.0)
        targetPreampGain = 10.0.pow(preampDb / 20.0)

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
        Timber.tag(TAG).d("Applied App EQ (${activeBands.size} bands, preamp=${preampDb}dB, inPlace=$canUpdateInPlace)")
    }

    @Synchronized
    fun disable() {
        equalizerEnabled = false
        targetPreampGain = 1.0
        limiterGain = 1.0
        pendingProfile = null
        Timber.tag(TAG).d("App EQ bypassed/disabled")
    }

    fun isEnabled(): Boolean = equalizerEnabled

    /** Transparent soft-knee safety ceiling preventing hard-clipping above [SOFT_CLIP_KNEE]. */
    private fun softLimit(x: Double): Double {
        if (!x.isFinite()) return 0.0
        val ax = abs(x)
        if (ax <= SOFT_CLIP_KNEE) return x
        val excess = (ax - SOFT_CLIP_KNEE) / SOFT_CLIP_HEADROOM
        val limited = SOFT_CLIP_KNEE + SOFT_CLIP_HEADROOM * tanh(excess)
        return if (x >= 0.0) limited else -limited
    }

    private fun updateLimiterGain(peak: Double): Double {
        val desiredGain = if (peak > LIMITER_THRESHOLD && peak.isFinite()) {
            (LIMITER_THRESHOLD / peak).coerceIn(0.05, 1.0)
        } else {
            1.0
        }
        val alpha = if (desiredGain < limiterGain) attackAlpha else releaseAlpha
        limiterGain += (desiredGain - limiterGain) * alpha
        return limiterGain
    }

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        if ((encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) || channelCount !in 1..2) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        if (sampleRate > 0) {
            attackAlpha = 1.0 - exp(-1.0 / (LIMITER_ATTACK_SEC * sampleRate))
            releaseAlpha = 1.0 - exp(-1.0 / (LIMITER_RELEASE_SEC * sampleRate))
        }

        pendingProfile?.let { profile ->
            pendingProfile = null
            applyProfile(profile)
        }

        smoothedPreampGain = targetPreampGain
        limiterGain = 1.0
        isActive = true
        return inputAudioFormat
    }

    override fun isActive(): Boolean = isActive && equalizerEnabled && filters.isNotEmpty()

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
                val lg = updateLimiterGain(abs(s))
                val outS = (softLimit(s * lg) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
                output.putShort(outS)
            } else {
                var l = (input.getShort().toDouble() / 32768.0) * g
                var r = (input.getShort().toDouble() / 32768.0) * g
                for (i in activeFilters.indices) {
                    val f = activeFilters[i]
                    f.processStereoInPlace(l, r)
                    l = f.stereoOutL
                    r = f.stereoOutR
                }
                val lg = updateLimiterGain(max(abs(l), abs(r)))
                val outL = (softLimit(l * lg) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
                val outR = (softLimit(r * lg) * 32767.0).coerceIn(-32768.0, 32767.0).toInt().toShort()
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
                val lg = updateLimiterGain(abs(s))
                output.putFloat(softLimit(s * lg).toFloat())
            } else {
                var l = input.getFloat().toDouble() * g
                var r = input.getFloat().toDouble() * g
                for (i in activeFilters.indices) {
                    val f = activeFilters[i]
                    f.processStereoInPlace(l, r)
                    l = f.stereoOutL
                    r = f.stereoOutR
                }
                val lg = updateLimiterGain(max(abs(l), abs(r)))
                output.putFloat(softLimit(l * lg).toFloat())
                output.putFloat(softLimit(r * lg).toFloat())
            }
        }
    }

    override fun getOutput(): ByteBuffer {
        val buffer = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return buffer
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer.remaining() == 0

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        limiterGain = 1.0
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
        flush(AudioProcessor.StreamMetadata.DEFAULT)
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
