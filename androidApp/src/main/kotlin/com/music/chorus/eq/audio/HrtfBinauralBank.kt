package pushkar.chorus.music.eq.audio

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Clean-room, zero-allocation high-resolution (64-tap) binaural HRTF FIR filter bank
 * & room-specific 6-tap early-reflection presets shared independently by
 * [Spatial360AudioProcessor] and [StereoWidenerAudioProcessor] (8D Orbit).
 *
 * Uses symmetric spherical-head + dual-band pinna-notch FIR kernels (64 taps each, < 2 KB total):
 * - Front (±35°): natural bright forward presence (gentle upper-mid lift + smooth rolloff).
 * - Side (±95°): wide interaural shadow & subtle concha pinna dip.
 * - Rear (±140°): dual rear pinna notches (~5.2 kHz primary + ~9.8 kHz secondary) so cues
 *   actually read *behind* your head instead of merely muffled.
 * - Height (+45°): Blauert elevation cue (~4.1 kHz dip + ~7.8 kHz presence peak) for upward lift.
 */
object HrtfBinauralBank {
    const val TAP_COUNT = 64

    data class ReflectionTap(val delayMs: Float, val gainL: Float, val gainR: Float)

    // Pre-computed linear-phase Hamming-windowed pinna FIR kernels (synthesized once, zero runtime alloc).
    val frontPinnaKernel: FloatArray = buildPinnaKernel(
        notchHz = 8200.0,
        notchWidth = 0.30,
        notchDepth = 0.14,
        secondaryNotchHz = 0.0,
        secondaryDepth = 0.0,
        boostHz = 3200.0,
        boostWidth = 0.32,
        boostGain = 0.18,
        highShelfGain = 1.04,
    )

    val rearPinnaKernel: FloatArray = buildPinnaKernel(
        notchHz = 5200.0,
        notchWidth = 0.20,
        notchDepth = 0.68,
        secondaryNotchHz = 9800.0,
        secondaryDepth = 0.45,
        boostHz = 0.0,
        boostWidth = 0.25,
        boostGain = 0.0,
        highShelfGain = 0.66,
    )

    val heightPinnaKernel: FloatArray = buildPinnaKernel(
        notchHz = 4100.0,
        notchWidth = 0.18,
        notchDepth = 0.58,
        secondaryNotchHz = 0.0,
        secondaryDepth = 0.0,
        boostHz = 7800.0,
        boostWidth = 0.22,
        boostGain = 0.42,
        highShelfGain = 1.18,
    )

    val sidePinnaKernel: FloatArray = buildPinnaKernel(
        notchHz = 6400.0,
        notchWidth = 0.20,
        notchDepth = 0.42,
        secondaryNotchHz = 11200.0,
        secondaryDepth = 0.25,
        boostHz = 2600.0,
        boostWidth = 0.28,
        boostGain = 0.10,
        highShelfGain = 0.88,
    )

    // Dedicated smoother rear-sweep kernel exclusively for 8D Orbit (distinct from Spatial 360).
    val orbitRearKernel: FloatArray = buildPinnaKernel(
        notchHz = 4800.0,
        notchWidth = 0.28,
        notchDepth = 0.56,
        secondaryNotchHz = 8800.0,
        secondaryDepth = 0.34,
        boostHz = 0.0,
        boostWidth = 0.25,
        boostGain = 0.0,
        highShelfGain = 0.70,
    )

    // Dedicated everyday presence-lift kernel exclusively for Stereo Widener (no rear/height notches).
    val widenerSideKernel: FloatArray = buildPinnaKernel(
        notchHz = 9200.0,
        notchWidth = 0.32,
        notchDepth = 0.10,
        secondaryNotchHz = 0.0,
        secondaryDepth = 0.0,
        boostHz = 4200.0,
        boostWidth = 0.30,
        boostGain = 0.22,
        highShelfGain = 1.08,
    )

    // Distinct 6-tap binaural early-reflection patterns per room mode.
    val STUDIO_SPHERE_TAPS: Array<ReflectionTap> = arrayOf(
        ReflectionTap(6.2f, 0.11f, 0.04f),
        ReflectionTap(8.4f, 0.04f, 0.10f),
        ReflectionTap(11.7f, 0.08f, 0.06f),
        ReflectionTap(14.9f, 0.05f, 0.08f),
        ReflectionTap(18.3f, 0.06f, 0.04f),
        ReflectionTap(21.6f, 0.04f, 0.05f),
    )

    val LIVE_ARENA_TAPS: Array<ReflectionTap> = arrayOf(
        ReflectionTap(12.5f, 0.15f, 0.06f),
        ReflectionTap(17.8f, 0.06f, 0.14f),
        ReflectionTap(24.3f, 0.12f, 0.09f),
        ReflectionTap(31.1f, 0.08f, 0.11f),
        ReflectionTap(38.6f, 0.09f, 0.06f),
        ReflectionTap(46.2f, 0.06f, 0.08f),
    )

    val INTIMATE_DOME_TAPS: Array<ReflectionTap> = arrayOf(
        ReflectionTap(4.8f, 0.10f, 0.05f),
        ReflectionTap(7.1f, 0.05f, 0.09f),
        ReflectionTap(9.6f, 0.07f, 0.06f),
        ReflectionTap(12.4f, 0.05f, 0.07f),
        ReflectionTap(15.2f, 0.05f, 0.04f),
        ReflectionTap(17.9f, 0.04f, 0.05f),
    )

    val CINEMA_360_TAPS: Array<ReflectionTap> = arrayOf(
        ReflectionTap(9.4f, 0.14f, 0.05f),
        ReflectionTap(14.2f, 0.05f, 0.13f),
        ReflectionTap(19.8f, 0.11f, 0.08f),
        ReflectionTap(26.5f, 0.07f, 0.10f),
        ReflectionTap(33.4f, 0.08f, 0.05f),
        ReflectionTap(41.0f, 0.05f, 0.07f),
    )

    fun reflectionTapsFor(mode: String): Array<ReflectionTap> = when (mode) {
        "live_arena" -> LIVE_ARENA_TAPS
        "intimate_dome" -> INTIMATE_DOME_TAPS
        "cinema_360" -> CINEMA_360_TAPS
        else -> STUDIO_SPHERE_TAPS
    }

    /** Zero-allocation circular-buffer FIR convolution for one sample. */
    fun convolve(
        buffer: FloatArray,
        writeIdx: Int,
        kernel: FloatArray,
    ): Float {
        val len = buffer.size
        var acc = 0f
        var k = 0
        while (k < kernel.size) {
            var idx = writeIdx - k
            if (idx < 0) idx += len
            acc += buffer[idx] * kernel[k]
            k++
        }
        return acc
    }

    private fun buildPinnaKernel(
        notchHz: Double,
        notchWidth: Double,
        notchDepth: Double,
        secondaryNotchHz: Double,
        secondaryDepth: Double,
        boostHz: Double,
        boostWidth: Double,
        boostGain: Double,
        highShelfGain: Double,
    ): FloatArray {
        val sampleRate = 48_000.0
        val center = (TAP_COUNT - 1) / 2.0
        val kernel = FloatArray(TAP_COUNT)
        val omega0 = 2.0 * PI * notchHz / sampleRate
        val omega1 = 2.0 * PI * secondaryNotchHz / sampleRate
        val omegaBoost = 2.0 * PI * boostHz / sampleRate

        // Build magnitude target via cosine-sum IDFT approximation (64-tap linear-phase pinna FIR).
        val bins = TAP_COUNT
        var sum = 0.0
        for (n in 0 until TAP_COUNT) {
            val t = n - center
            var v = 0.0
            for (k in 0 until bins) {
                val freqRatio = k.toDouble() / bins.toDouble()
                val omega = PI * freqRatio
                val dist0 = (omega - omega0) / (PI * notchWidth)
                var mag = 1.0 - notchDepth * exp(-dist0 * dist0)
                if (secondaryNotchHz > 0.0 && secondaryDepth > 0.0) {
                    val dist1 = (omega - omega1) / (PI * 0.18)
                    mag *= (1.0 - secondaryDepth * exp(-dist1 * dist1))
                }
                if (boostHz > 0.0 && boostGain > 0.0) {
                    val distB = (omega - omegaBoost) / (PI * boostWidth)
                    mag *= (1.0 + boostGain * exp(-distB * distB))
                }
                val shelf = if (freqRatio > 0.30) {
                    1.0 + (highShelfGain - 1.0) * ((freqRatio - 0.30) / 0.70)
                } else {
                    1.0
                }
                mag = (mag * shelf).coerceIn(0.15, 1.85)
                val weight = if (k == 0) 0.5 else 1.0
                v += weight * mag * cos(omega * t)
            }
            val window = 0.54 - 0.46 * cos(2.0 * PI * n / (TAP_COUNT - 1))
            val sample = (v / bins) * window
            kernel[n] = sample.toFloat()
            sum += sample
        }
        // Normalize DC gain so overall track loudness stays transparent.
        val norm = if (sum > 1e-6) (1.0 / sum).toFloat() else 1f
        for (n in 0 until TAP_COUNT) kernel[n] *= norm
        return kernel
    }
}
