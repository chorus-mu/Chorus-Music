package pushkar.chorus.music.eq

import kotlin.math.max
import kotlin.math.min

/**
 * Canonical 3-band and 5-band Equalizer definitions, presets (in real decibels, -12..+12 dB),
 * and loudness-preserving headroom compensation shared across platforms.
 */
data class EqBandSpec(
    val frequencyHz: Int,
    val label: String,
    val shortLabel: String,
    val filterKind: EqFilterKind,
    val q: Double,
)

enum class EqFilterKind {
    LOW_SHELF,
    PEAKING,
    HIGH_SHELF,
}

data class EqPreset(
    val id: String,
    val name: String,
    val threeBandDb: List<Double>,
    val fiveBandDb: List<Double>,
)

object EqPresets {
    const val MIN_GAIN_DB = -12.0
    const val MAX_GAIN_DB = 12.0
    const val MIN_PREAMP_DB = -18.0
    const val MAX_PREAMP_DB = 12.0

    val THREE_BAND_SPECS: List<EqBandSpec> = listOf(
        EqBandSpec(120, "Low / Bass", "Bass", EqFilterKind.LOW_SHELF, 0.707),
        EqBandSpec(1000, "Mid", "Mid", EqFilterKind.PEAKING, 0.85),
        EqBandSpec(6000, "High / Treble", "Treble", EqFilterKind.HIGH_SHELF, 0.707),
    )

    val FIVE_BAND_SPECS: List<EqBandSpec> = listOf(
        EqBandSpec(60, "60 Hz", "60", EqFilterKind.LOW_SHELF, 0.707),
        EqBandSpec(230, "230 Hz", "230", EqFilterKind.PEAKING, 1.1),
        EqBandSpec(910, "910 Hz", "910", EqFilterKind.PEAKING, 1.1),
        EqBandSpec(3600, "3.6 kHz", "3.6k", EqFilterKind.PEAKING, 1.1),
        EqBandSpec(14000, "14 kHz", "14k", EqFilterKind.HIGH_SHELF, 0.707),
    )

    fun specsForBandCount(bandCount: Int): List<EqBandSpec> =
        if (bandCount <= 3) THREE_BAND_SPECS else FIVE_BAND_SPECS

    val ALL: List<EqPreset> = listOf(
        EqPreset(
            id = "flat",
            name = "Flat",
            threeBandDb = listOf(0.0, 0.0, 0.0),
            fiveBandDb = listOf(0.0, 0.0, 0.0, 0.0, 0.0),
        ),
        EqPreset(
            id = "chorus_signature",
            name = "Chorus Signature",
            threeBandDb = listOf(2.0, 0.0, 2.5),
            fiveBandDb = listOf(2.5, 0.5, 0.0, 2.0, 3.0),
        ),
        EqPreset(
            id = "bass_boost",
            name = "Bass Boost",
            threeBandDb = listOf(5.5, -0.5, 1.5),
            fiveBandDb = listOf(6.0, 3.0, -0.5, 1.0, 2.0),
        ),
        EqPreset(
            id = "soft_bass",
            name = "Soft Bass",
            threeBandDb = listOf(3.5, 0.0, 1.0),
            fiveBandDb = listOf(4.0, 2.0, 0.0, 0.5, 1.5),
        ),
        EqPreset(
            id = "vocal_clarity",
            name = "Vocal Clarity",
            threeBandDb = listOf(-1.5, 3.5, 1.5),
            fiveBandDb = listOf(-2.0, 0.5, 3.5, 3.0, 0.5),
        ),
        EqPreset(
            id = "acoustic",
            name = "Acoustic",
            threeBandDb = listOf(2.0, 1.5, 2.5),
            fiveBandDb = listOf(2.5, 1.5, 2.0, 2.5, 2.0),
        ),
        EqPreset(
            id = "electronic",
            name = "Electronic",
            threeBandDb = listOf(4.5, -1.0, 4.5),
            fiveBandDb = listOf(5.0, 0.5, -1.5, 3.0, 5.0),
        ),
        EqPreset(
            id = "rock",
            name = "Rock",
            threeBandDb = listOf(4.0, 0.5, 4.0),
            fiveBandDb = listOf(4.5, 1.5, -1.0, 3.0, 4.5),
        ),
        EqPreset(
            id = "pop",
            name = "Pop",
            threeBandDb = listOf(-0.5, 3.0, 0.5),
            fiveBandDb = listOf(-1.0, 2.0, 3.5, 1.5, -0.5),
        ),
        EqPreset(
            id = "jazz",
            name = "Jazz",
            threeBandDb = listOf(2.0, 2.0, 2.5),
            fiveBandDb = listOf(2.5, 1.5, 2.5, 2.0, 2.5),
        ),
        EqPreset(
            id = "treble_boost",
            name = "Treble Boost",
            threeBandDb = listOf(0.0, 1.0, 5.5),
            fiveBandDb = listOf(0.0, 0.0, 1.0, 3.5, 6.0),
        ),
        EqPreset(
            id = "late_night",
            name = "Late Night",
            threeBandDb = listOf(2.5, -1.0, -2.0),
            fiveBandDb = listOf(3.0, 1.0, -1.0, -1.0, -2.5),
        ),
    )

    /**
     * Compute loudness-preserving preamp compensation in dB.
     * Instead of attenuating by the full `-maxBoost` (which drops mid/vocal volume severely),
     * this applies a modest perceptual trim when boosting or gentle makeup when cutting,
     * relying on the peak-aware limiter + soft ceiling in the DSP to prevent clipping.
     */
    fun effectivePreampDb(
        bandsDb: List<Double>,
        userPreampDb: Double,
        autoPreamp: Boolean,
    ): Double {
        val clampedUser = userPreampDb.coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
        if (!autoPreamp || bandsDb.isEmpty()) return clampedUser

        val avgDb = bandsDb.average()
        val maxBoost = bandsDb.maxOrNull()?.coerceAtLeast(0.0) ?: 0.0
        val boostingBands = bandsDb.count { it > 1.5 }

        val compensationDb = if (avgDb >= 0.0) {
            val trim = avgDb * 0.40 + maxBoost * 0.15 + if (boostingBands >= 2) 0.5 else 0.0
            -min(4.5, trim)
        } else {
            val makeup = (-avgDb * 0.40) - (maxBoost * 0.10)
            max(0.0, min(3.5, makeup))
        }

        return (clampedUser + compensationDb).coerceIn(MIN_PREAMP_DB, MAX_PREAMP_DB)
    }

    /**
     * Resample an arbitrary list of gains (e.g., imported profile or 3 <-> 5 band conversion)
     * to the target band count cleanly.
     */
    fun mapGainsToBandCount(gainsDb: List<Double>, targetCount: Int): List<Double> {
        if (gainsDb.isEmpty()) return List(targetCount) { 0.0 }
        if (gainsDb.size == targetCount) return gainsDb.map { it.coerceIn(MIN_GAIN_DB, MAX_GAIN_DB) }
        if (targetCount == 3 && gainsDb.size == 5) {
            return listOf(
                ((gainsDb[0] * 0.65) + (gainsDb[1] * 0.35)).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                ((gainsDb[1] * 0.2) + (gainsDb[2] * 0.6) + (gainsDb[3] * 0.2)).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                ((gainsDb[3] * 0.35) + (gainsDb[4] * 0.65)).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
            )
        }
        if (targetCount == 5 && gainsDb.size == 3) {
            return listOf(
                gainsDb[0].coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                ((gainsDb[0] * 0.6) + (gainsDb[1] * 0.4)).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                gainsDb[1].coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                ((gainsDb[1] * 0.4) + (gainsDb[2] * 0.6)).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
                gainsDb[2].coerceIn(MIN_GAIN_DB, MAX_GAIN_DB),
            )
        }
        return List(targetCount) { idx ->
            val pos = if (targetCount <= 1) 0.0 else idx.toDouble() / (targetCount - 1) * (gainsDb.size - 1)
            val lo = pos.toInt().coerceIn(0, gainsDb.lastIndex)
            val hi = (lo + 1).coerceIn(0, gainsDb.lastIndex)
            val frac = pos - lo
            (gainsDb[lo] * (1.0 - frac) + gainsDb[hi] * frac).coerceIn(MIN_GAIN_DB, MAX_GAIN_DB)
        }
    }
}
