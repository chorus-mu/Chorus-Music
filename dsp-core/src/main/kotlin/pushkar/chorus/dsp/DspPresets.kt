package pushkar.chorus.dsp

/**
 * Pure Kotlin/JVM DSP contracts and preset definitions (no Android dependency).
 * Provides a clean seam for future native/Rust or multiplatform DSP backends.
 */
data class DspEqBand(
    val frequencyHz: Float,
    val gainDb: Float,
    val q: Float = 1.0f,
) {
    init {
        require(frequencyHz > 0f) { "frequencyHz must be > 0" }
        require(q > 0f) { "q must be > 0" }
    }
}

data class DspEffectConfig(
    val eqBands: List<DspEqBand> = emptyList(),
    val stereoWidth: Float = 1.0f,
    val reverbWetMix: Float = 0.0f,
    val automixDuckGain: Float = 1.0f,
) {
    fun clamped(): DspEffectConfig = copy(
        stereoWidth = stereoWidth.coerceIn(0f, 2f),
        reverbWetMix = reverbWetMix.coerceIn(0f, 1f),
        automixDuckGain = automixDuckGain.coerceIn(0f, 1f),
        eqBands = eqBands.map { it.copy(gainDb = it.gainDb.coerceIn(-15f, 15f)) },
    )
}

object DspPresets {
    val FLAT = DspEffectConfig(stereoWidth = 1.0f, reverbWetMix = 0.0f)

    val BASS_BOOST = DspEffectConfig(
        eqBands = listOf(
            DspEqBand(frequencyHz = 60f, gainDb = 6f, q = 0.8f),
            DspEqBand(frequencyHz = 120f, gainDb = 4f, q = 0.9f),
        ),
        stereoWidth = 1.05f,
    )

    val SPATIAL_WIDE = DspEffectConfig(
        stereoWidth = 1.35f,
        reverbWetMix = 0.18f,
    )
}
