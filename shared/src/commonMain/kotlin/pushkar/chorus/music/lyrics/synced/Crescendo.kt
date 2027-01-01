package pushkar.chorus.music.lyrics.synced

/**
 * **Crescendo** — Musical lyric glow & growth expression calculator.
 */
object Crescendo {
    const val ATTACK_RATE = 0.34f
    const val RELEASE_RATE = 0.11f

    private const val PRESSURE_GLOW_GAIN = 0.85f

    fun computeGlowFraction(
        vocalPressure: Float,
        isSustained: Boolean,
        cantusActive: Boolean,
        singingConfidence: Float,
        inNonSongHold: Boolean,
    ): Float {
        if (cantusActive && inNonSongHold) return 0f

        val pressureCurve = ((vocalPressure - 0.10f) / 0.45f).coerceIn(0f, 1f)
        val easedPressure = 1f - (1f - pressureCurve) * (1f - pressureCurve)
        val sustainBoost = if (isSustained) 0.15f else 0f

        val base = (easedPressure * PRESSURE_GLOW_GAIN + sustainBoost).coerceIn(0f, 1f)

        return if (cantusActive) {
            val singingGate = (0.35f + 0.65f * singingConfidence.coerceIn(0f, 1f))
            (base * singingGate).coerceIn(0f, 1f)
        } else {
            base
        }
    }

    fun shouldRenderGlow(isGrowing: Boolean, glowAlpha: Float): Boolean =
        isGrowing && glowAlpha > 0.01f
}
