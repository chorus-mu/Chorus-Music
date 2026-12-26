package pushkar.chorus.music.ml

import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

internal object AudioDspTransforms {

    const val UMX_FFT_SIZE = 4096
    const val UMX_HOP_SIZE = 1024
    const val UMX_BINS = UMX_FFT_SIZE / 2 + 1 // 2049
    const val UMX_CHUNK_FRAMES = 960

    const val BEAT_SAMPLE_RATE = 22_050
    const val BEAT_FFT_SIZE = 1024
    const val BEAT_HOP_SIZE = 441 // 20 ms @ 22.05 kHz (50 fps)
    const val BEAT_MEL_BINS = 128

    private val umxHann by lazy { hannWindow(UMX_FFT_SIZE) }
    private val beatHann by lazy { hannWindow(BEAT_FFT_SIZE) }
    private val beatMelBank by lazy {
        buildMelFilterbank(
            sampleRate = BEAT_SAMPLE_RATE,
            fftSize = BEAT_FFT_SIZE,
            melBins = BEAT_MEL_BINS,
            minHz = 30.0,
            maxHz = 11_000.0,
        )
    }

    private fun hannWindow(size: Int): FloatArray = FloatArray(size) { i ->
        (0.5 * (1.0 - cos(2.0 * PI * i / size))).toFloat()
    }

    fun fftInPlace(real: FloatArray, imag: FloatArray) {
        val n = real.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while ((j and bit) != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = real[i]
                real[i] = real[j]
                real[j] = tr
                val ti = imag[i]
                imag[i] = imag[j]
                imag[j] = ti
            }
        }
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val angle = -2.0 * PI / len
            val wLenR = cos(angle).toFloat()
            val wLenI = sin(angle).toFloat()
            var start = 0
            while (start < n) {
                var wR = 1f
                var wI = 0f
                for (k in 0 until half) {
                    val u = start + k
                    val v = u + half
                    val tR = wR * real[v] - wI * imag[v]
                    val tI = wR * imag[v] + wI * real[v]
                    real[v] = real[u] - tR
                    imag[v] = imag[u] - tI
                    real[u] += tR
                    imag[u] += tI
                    val nextWR = wR * wLenR - wI * wLenI
                    wI = wR * wLenI + wI * wLenR
                    wR = nextWR
                }
                start += len
            }
            len = len shl 1
        }
    }

    fun stftMagnitudeStereoChunk(
        left: FloatArray,
        right: FloatArray,
        startFrame: Int,
        outChunk: FloatBuffer,
    ) {
        val total = 2 * UMX_BINS * UMX_CHUNK_FRAMES
        for (i in 0 until total) outChunk.put(i, 0f)
        val totalSamples = minOf(left.size, right.size)
        val real = FloatArray(UMX_FFT_SIZE)
        val imag = FloatArray(UMX_FFT_SIZE)
        val halfPad = UMX_FFT_SIZE / 2
        val channelStride = UMX_BINS * UMX_CHUNK_FRAMES

        for (t in 0 until UMX_CHUNK_FRAMES) {
            val frameIdx = startFrame + t
            val center = frameIdx * UMX_HOP_SIZE
            if (center - halfPad >= totalSamples) break

            for (ch in 0..1) {
                val src = if (ch == 0) left else right
                real.fill(0f)
                imag.fill(0f)
                for (i in 0 until UMX_FFT_SIZE) {
                    val sampleIdx = center - halfPad + i
                    if (sampleIdx in 0 until totalSamples) {
                        real[i] = src[sampleIdx] * umxHann[i]
                    }
                }
                fftInPlace(real, imag)
                val chBase = ch * channelStride
                for (b in 0 until UMX_BINS) {
                    val r = real[b]
                    val im = imag[b]
                    outChunk.put(chBase + b * UMX_CHUNK_FRAMES + t, sqrt(r * r + im * im))
                }
            }
        }
    }

    fun stftMagnitudeStereoChunk(
        left: FloatArray,
        right: FloatArray,
        startFrame: Int,
        outChunk: FloatArray,
    ) {
        outChunk.fill(0f)
        val totalSamples = minOf(left.size, right.size)
        val real = FloatArray(UMX_FFT_SIZE)
        val imag = FloatArray(UMX_FFT_SIZE)
        val halfPad = UMX_FFT_SIZE / 2
        val channelStride = UMX_BINS * UMX_CHUNK_FRAMES

        for (t in 0 until UMX_CHUNK_FRAMES) {
            val frameIdx = startFrame + t
            val center = frameIdx * UMX_HOP_SIZE
            if (center - halfPad >= totalSamples) break

            for (ch in 0..1) {
                val src = if (ch == 0) left else right
                real.fill(0f)
                imag.fill(0f)
                for (i in 0 until UMX_FFT_SIZE) {
                    val sampleIdx = center - halfPad + i
                    if (sampleIdx in 0 until totalSamples) {
                        real[i] = src[sampleIdx] * umxHann[i]
                    }
                }
                fftInPlace(real, imag)
                val chBase = ch * channelStride
                for (b in 0 until UMX_BINS) {
                    val r = real[b]
                    val im = imag[b]
                    outChunk[chBase + b * UMX_CHUNK_FRAMES + t] = sqrt(r * r + im * im)
                }
            }
        }
    }

    fun logMelSpectrogram(mono22k: FloatArray): Pair<Int, FloatArray> {
        if (mono22k.size < BEAT_FFT_SIZE) return 0 to FloatArray(0)
        val numFrames = ((mono22k.size - BEAT_FFT_SIZE) / BEAT_HOP_SIZE) + 1
        if (numFrames <= 0) return 0 to FloatArray(0)

        val out = FloatArray(numFrames * BEAT_MEL_BINS)
        val real = FloatArray(BEAT_FFT_SIZE)
        val imag = FloatArray(BEAT_FFT_SIZE)
        val powerBins = BEAT_FFT_SIZE / 2 + 1
        val power = FloatArray(powerBins)
        val bank = beatMelBank

        for (t in 0 until numFrames) {
            val base = t * BEAT_HOP_SIZE
            for (i in 0 until BEAT_FFT_SIZE) {
                real[i] = mono22k[base + i] * beatHann[i]
                imag[i] = 0f
            }
            fftInPlace(real, imag)
            for (b in 0 until powerBins) {
                val r = real[b]
                val im = imag[b]
                power[b] = r * r + im * im
            }
            val rowOffset = t * BEAT_MEL_BINS
            for (m in 0 until BEAT_MEL_BINS) {
                val weights = bank[m]
                var energy = 0f
                for (b in 0 until powerBins) {
                    val w = weights[b]
                    if (w > 0f) energy += w * power[b]
                }
                out[rowOffset + m] = ln(1f + 1000f * energy)
            }
        }
        return numFrames to out
    }

    fun pickRefinedPeakTimesMs(
        logits: FloatArray,
        frameMs: Float = 20f,
        peakHalfWindow: Int = 3,
        minSeparationMs: Long = 220L,
    ): LongArray {
        if (logits.size < 3) return LongArray(0)
        val peaks = ArrayList<Int>()
        for (i in logits.indices) {
            if (logits[i] <= 0f) continue
            var isMax = true
            val from = maxOf(0, i - peakHalfWindow)
            val to = minOf(logits.lastIndex, i + peakHalfWindow)
            for (j in from..to) {
                if (logits[j] > logits[i]) {
                    isMax = false
                    break
                }
            }
            if (isMax) peaks += i
        }
        if (peaks.isEmpty()) return LongArray(0)

        val timesMs = ArrayList<Long>()
        var lastPeakMs = -minSeparationMs
        var idx = 0
        while (idx < peaks.size) {
            var sum = peaks[idx].toDouble()
            var count = 1
            while (idx + 1 < peaks.size && peaks[idx + 1] - (sum / count) <= 1.0) {
                idx++
                count++
                sum += peaks[idx]
            }
            val fractionalFrame = if (count == 1) {
                val frame = peaks[idx]
                if (frame in 1 until logits.lastIndex) {
                    val left = logits[frame - 1].toDouble()
                    val centre = logits[frame].toDouble()
                    val right = logits[frame + 1].toDouble()
                    val den = left - 2.0 * centre + right
                    if (abs(den) > 1e-9 && den < 0.0) {
                        frame + (0.5 * (left - right) / den).coerceIn(-0.5, 0.5)
                    } else {
                        frame.toDouble()
                    }
                } else {
                    frame.toDouble()
                }
            } else {
                sum / count
            }
            val tMs = (fractionalFrame * frameMs).roundToLong().coerceAtLeast(0L)
            if (tMs - lastPeakMs >= minSeparationMs) {
                timesMs += tMs
                lastPeakMs = tMs
            }
            idx++
        }
        return timesMs.toLongArray()
    }

    fun snapDownbeatsToBeats(beatsMs: LongArray, downbeatsMs: LongArray): LongArray {
        if (beatsMs.isEmpty() || downbeatsMs.isEmpty()) return LongArray(0)
        return downbeatsMs
            .map { db -> beatsMs.minByOrNull { abs(it - db) } ?: db }
            .distinct()
            .sorted()
            .toLongArray()
    }

    fun pickPeakTimesMs(
        logits: FloatArray,
        frameMs: Float = 20f,
        threshold: Float = 0.5f,
        minSeparationMs: Long = 220L,
    ): LongArray {
        if (logits.size < 3) return LongArray(0)
        val probs = FloatArray(logits.size) { i ->
            val x = logits[i].coerceIn(-16f, 16f)
            1f / (1f + exp(-x))
        }
        val peaks = ArrayList<Long>()
        var lastPeakMs = -minSeparationMs
        for (i in 1 until probs.lastIndex) {
            val p = probs[i]
            if (p >= threshold && p >= probs[i - 1] && p >= probs[i + 1]) {
                val tMs = (i * frameMs).toLong()
                if (tMs - lastPeakMs >= minSeparationMs) {
                    peaks += tMs
                    lastPeakMs = tMs
                }
            }
        }
        return peaks.toLongArray()
    }

    private fun hzToMel(hz: Double): Double = 2595.0 * log10(1.0 + hz / 700.0)
    private fun melToHz(mel: Double): Double = 700.0 * (10.0.pow(mel / 2595.0) - 1.0)

    private fun buildMelFilterbank(
        sampleRate: Int,
        fftSize: Int,
        melBins: Int,
        minHz: Double,
        maxHz: Double,
    ): Array<FloatArray> {
        val bins = fftSize / 2 + 1
        val minMel = hzToMel(minHz)
        val maxMel = hzToMel(maxHz)
        val melPoints = DoubleArray(melBins + 2) { i ->
            minMel + (maxMel - minMel) * i / (melBins + 1)
        }
        val binFreqs = DoubleArray(bins) { b -> b.toDouble() * sampleRate / fftSize }
        val bank = Array(melBins) { FloatArray(bins) }
        for (m in 0 until melBins) {
            val left = melToHz(melPoints[m])
            val center = melToHz(melPoints[m + 1])
            val right = melToHz(melPoints[m + 2])
            for (b in 0 until bins) {
                val f = binFreqs[b]
                bank[m][b] = when {
                    f < left || f > right -> 0f
                    f <= center -> ((f - left) / (center - left).coerceAtLeast(1e-6)).toFloat()
                    else -> ((right - f) / (right - center).coerceAtLeast(1e-6)).toFloat()
                }
            }
        }
        return bank
    }
}
