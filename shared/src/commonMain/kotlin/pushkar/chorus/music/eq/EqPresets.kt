package pushkar.chorus.music.eq

import kotlin.math.max
import kotlin.math.min

/**
 * Canonical 10-band Equalizer frequencies, presets (in real decibels, -12..+12 dB),
 * and automatic headroom compensation shared across Android, Desktop, and future iOS.
 */
data class EqPreset(
    val id: String,
    val name: String,
    val bandsDb: List<Double>,
)

object EqPresets {
    val FREQUENCIES_HZ: IntArray = intArrayOf(31, 62, 125, 250, 500, 1000, 2000, 4000, 8000, 16000)
    const val MIN_GAIN_DB = -12.0
    const val MAX_GAIN_DB = 12.0
    const val MIN_PREAMP_DB = -18.0
    const val MAX_PREAMP_DB = 12.0

    val ALL: List<EqPreset> = listOf(
        EqPreset("flat", "Flat", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0)),
        EqPreset("chorus_signature", "Chorus Signature", listOf(2.5, 2.0, 1.0, 0.0, -0.5, 0.0, 1.5, 2.5, 3.0, 2.5)),
        EqPreset("bass_boost", "Bass Boost", listOf(6.0, 5.5, 4.0, 1.5, 0.0, -0.5, 0.0, 1.0, 2.0, 2.5)),
        EqPreset("soft_bass", "Soft Bass", listOf(4.0, 3.5, 2.5, 1.0, 0.0, 0.0, 0.5, 1.0, 1.5, 2.0)),
        EqPreset("vocal_clarity", "Vocal Clarity", listOf(-2.5, -1.5, -0.5, 1.0, 3.0, 4.0, 3.5, 2.0, 0.5, -0.5)),
        EqPreset("acoustic", "Acoustic", listOf(2.5, 2.0, 1.0, 1.5, 2.0, 1.5, 2.5, 3.0, 2.5, 1.5)),
        EqPreset("electronic", "Electronic", listOf(5.0, 4.0, 2.0, -1.0, -2.0, 1.0, 2.5, 4.0, 5.0, 5.5)),
        EqPreset("rock", "Rock", listOf(4.5, 3.5, 2.0, 0.5, -1.5, 1.5, 3.0, 3.5, 4.5, 5.0)),
        EqPreset("pop", "Pop", listOf(-1.5, 0.0, 1.5, 2.5, 3.5, 3.0, 2.0, 1.0, -0.5, -1.5)),
        EqPreset("jazz", "Jazz", listOf(2.5, 1.5, 1.0, 2.0, 2.5, 2.5, 1.5, 2.5, 3.0, 2.5)),
        EqPreset("treble_boost", "Treble Boost", listOf(0.0, 0.0, 0.0, 0.0, 0.0, 1.0, 2.5, 4.0, 5.5, 6.0)),
        EqPreset("late_night", "Late Night", listOf(3.0, 2.5, 1.5, 0.5, -1.0, -1.0, -0.5, -1.5, -2.5, -3.0)),
    )

    /**
     * Compute safe preamp attenuation in dB so positive EQ boosts do not clip.
     * When [autoPreamp] is true, subtracts the peak positive band boost (plus 1 dB safety margin
     * when overlapping bands both boost).
     */
    fun effectivePreampDb(
        bandsDb: List<Double>,
        userPreampDb: Double,
        autoPreamp: Boolean,
    ): Double {
        val clampedUser = userPreampDb.coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
        if (!autoPreamp) return clampedUser
        val maxBoost = bandsDb.maxOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val overlapMargin = if (bandsDb.count { it > 1.0 } >= 2) 1.0 else 0.0
        val totalCut = maxBoost + overlapMargin
        val autoCut = if (totalCut <= 0.0) 0.0 else -totalCut
        return min(clampedUser, max(MIN_PREAMP_DB, autoCut))
    }
}
