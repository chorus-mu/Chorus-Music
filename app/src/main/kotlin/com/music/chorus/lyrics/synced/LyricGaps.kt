package pushkar.chorus.music.lyrics.synced

internal const val MIN_GAP_MS = 4_000L
private const val LEADING_INTRO_MIN_MS = 1L

internal fun List<LyricLine>.withInstrumentalGaps(): List<LyricLine> {
    val nonGap = filter { !it.isGap }
    if (nonGap.isEmpty()) return this
    val out = ArrayList<LyricLine>(nonGap.size + 6)

    if (nonGap.first().timeMs >= LEADING_INTRO_MIN_MS) out += LyricLine(0L, "")
    nonGap.forEachIndexed { index, line ->
        out += line
        val next = nonGap.getOrNull(index + 1) ?: return@forEachIndexed
        if (!line.hasKnownEnd) return@forEachIndexed
        val silence = next.timeMs - line.endMs

        if (silence >= MIN_GAP_MS && line.endMs > line.timeMs) out += LyricLine(line.endMs, "")
    }
    return out
}
