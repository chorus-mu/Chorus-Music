package pushkar.chorus.music.eq.audio

import pushkar.chorus.music.eq.data.FilterType
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable RBJ Audio EQ Cookbook biquad coefficients for lock-free audio-thread swaps.
 */
data class BiquadCoeffs(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double,
) {
    companion object {
        val IDENTITY = BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0)

        fun compute(
            sampleRate: Int,
            frequency: Double,
            gainDb: Double,
            q: Double,
            filterType: FilterType,
        ): BiquadCoeffs {
            if (sampleRate <= 0 || !frequency.isFinite() || !gainDb.isFinite() || !q.isFinite()) {
                return IDENTITY
            }
            val safeFreq = frequency.coerceIn(10.0, sampleRate * 0.45)
            val safeQ = q.coerceIn(0.1, 18.0)
            val safeGain = gainDb.coerceIn(-24.0, 24.0)

            val omega = 2.0 * PI * safeFreq / sampleRate
            val sinOmega = sin(omega)
            val cosOmega = cos(omega)
            val alpha = sinOmega / (2.0 * safeQ)

            val raw = when (filterType) {
                FilterType.PK -> {
                    val a = 10.0.pow(safeGain / 40.0)
                    val a0 = 1.0 + alpha / a
                    BiquadCoeffs(
                        b0 = (1.0 + alpha * a) / a0,
                        b1 = (-2.0 * cosOmega) / a0,
                        b2 = (1.0 - alpha * a) / a0,
                        a1 = (-2.0 * cosOmega) / a0,
                        a2 = (1.0 - alpha / a) / a0,
                    )
                }
                FilterType.LSC -> {
                    val a = 10.0.pow(safeGain / 40.0)
                    val shelfAlpha = sinOmega / 2.0 * sqrt((a + 1.0 / a) * (1.0 / 1.0 - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * shelfAlpha
                    val aPlusOne = a + 1.0
                    val aMinusOne = a - 1.0
                    val a0 = aPlusOne + aMinusOne * cosOmega + twoSqrtAAlpha
                    BiquadCoeffs(
                        b0 = (a * (aPlusOne - aMinusOne * cosOmega + twoSqrtAAlpha)) / a0,
                        b1 = (2.0 * a * (aMinusOne - aPlusOne * cosOmega)) / a0,
                        b2 = (a * (aPlusOne - aMinusOne * cosOmega - twoSqrtAAlpha)) / a0,
                        a1 = (-2.0 * (aMinusOne + aPlusOne * cosOmega)) / a0,
                        a2 = (aPlusOne + aMinusOne * cosOmega - twoSqrtAAlpha) / a0,
                    )
                }
                FilterType.HSC -> {
                    val a = 10.0.pow(safeGain / 40.0)
                    val shelfAlpha = sinOmega / 2.0 * sqrt((a + 1.0 / a) * (1.0 / 1.0 - 1.0) + 2.0)
                    val twoSqrtAAlpha = 2.0 * sqrt(a) * shelfAlpha
                    val aPlusOne = a + 1.0
                    val aMinusOne = a - 1.0
                    val a0 = aPlusOne - aMinusOne * cosOmega + twoSqrtAAlpha
                    BiquadCoeffs(
                        b0 = (a * (aPlusOne + aMinusOne * cosOmega + twoSqrtAAlpha)) / a0,
                        b1 = (-2.0 * a * (aMinusOne + aPlusOne * cosOmega)) / a0,
                        b2 = (a * (aPlusOne + aMinusOne * cosOmega - twoSqrtAAlpha)) / a0,
                        a1 = (2.0 * (aMinusOne - aPlusOne * cosOmega)) / a0,
                        a2 = (aPlusOne - aMinusOne * cosOmega - twoSqrtAAlpha) / a0,
                    )
                }
                FilterType.LPQ -> {
                    val a0 = 1.0 + alpha
                    val oneMinusCos = 1.0 - cosOmega
                    BiquadCoeffs(
                        b0 = (oneMinusCos / 2.0) / a0,
                        b1 = oneMinusCos / a0,
                        b2 = (oneMinusCos / 2.0) / a0,
                        a1 = (-2.0 * cosOmega) / a0,
                        a2 = (1.0 - alpha) / a0,
                    )
                }
                FilterType.HPQ -> {
                    val a0 = 1.0 + alpha
                    val onePlusCos = 1.0 + cosOmega
                    BiquadCoeffs(
                        b0 = (onePlusCos / 2.0) / a0,
                        b1 = (-onePlusCos) / a0,
                        b2 = (onePlusCos / 2.0) / a0,
                        a1 = (-2.0 * cosOmega) / a0,
                        a2 = (1.0 - alpha) / a0,
                    )
                }
            }

            return if (raw.b0.isFinite() && raw.b1.isFinite() && raw.b2.isFinite() &&
                raw.a1.isFinite() && raw.a2.isFinite()
            ) {
                raw
            } else {
                IDENTITY
            }
        }
    }
}

/**
 * Thread-safe RBJ biquad filter using Transposed Direct Form II (better numerical stability
 * than Direct Form I for low-frequency bass bands). Updating [coeffs] never wipes delay state,
 * preventing clicks/pops during live slider drags.
 */
class BiquadFilter(
    sampleRate: Int,
    frequency: Double,
    gain: Double,
    q: Double = 1.41,
    val filterType: FilterType = FilterType.PK,
) {
    @Volatile
    private var coeffs: BiquadCoeffs = BiquadCoeffs.compute(sampleRate, frequency, gain, q, filterType)

    private var z1L = 0.0
    private var z2L = 0.0
    private var z1R = 0.0
    private var z2R = 0.0

    fun updateParams(sampleRate: Int, frequency: Double, gain: Double, q: Double) {
        coeffs = BiquadCoeffs.compute(sampleRate, frequency, gain, q, filterType)
    }

    fun processSample(input: Double): Double {
        val c = coeffs
        val output = c.b0 * input + z1L
        if (!output.isFinite()) {
            z1L = 0.0
            z2L = 0.0
            return input
        }
        z1L = c.b1 * input - c.a1 * output + z2L
        z2L = c.b2 * input - c.a2 * output
        return output
    }

    var stereoOutL: Double = 0.0
        private set
    var stereoOutR: Double = 0.0
        private set

    fun processStereoInPlace(inputLeft: Double, inputRight: Double) {
        val c = coeffs
        var outL = c.b0 * inputLeft + z1L
        if (!outL.isFinite()) {
            z1L = 0.0
            z2L = 0.0
            outL = inputLeft
        } else {
            z1L = c.b1 * inputLeft - c.a1 * outL + z2L
            z2L = c.b2 * inputLeft - c.a2 * outL
        }

        var outR = c.b0 * inputRight + z1R
        if (!outR.isFinite()) {
            z1R = 0.0
            z2R = 0.0
            outR = inputRight
        } else {
            z1R = c.b1 * inputRight - c.a1 * outR + z2R
            z2R = c.b2 * inputRight - c.a2 * outR
        }
        stereoOutL = outL
        stereoOutR = outR
    }

    fun processStereo(inputLeft: Double, inputRight: Double): Pair<Double, Double> {
        processStereoInPlace(inputLeft, inputRight)
        return stereoOutL to stereoOutR
    }

    fun reset() {
        z1L = 0.0
        z2L = 0.0
        z1R = 0.0
        z2R = 0.0
    }
}
