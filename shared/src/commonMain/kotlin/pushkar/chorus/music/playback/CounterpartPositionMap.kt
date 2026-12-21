package pushkar.chorus.music.playback

/**
 * One stretch of a track shared between an audio version and its music video counterpart.
 * Mirrors desktop `Segment` in `desktopApp/crates/innertube/src/models/metadata.rs`:
 * `startMs` into this version, `twinStartMs` into its counterpart, running `durationMs` in both.
 */
data class CounterpartSegment(
    val startMs: Long,
    val twinStartMs: Long,
    val durationMs: Long,
)

/**
 * Maps playback timestamps accurately between an audio song and its music video counterpart,
 * handling cinematic intros, outros, and mid-song breaks without rewinding or landing off-beat.
 */
data class CounterpartPositionMap(
    val segments: List<CounterpartSegment>,
) {
    /**
     * Maps [positionMs] from the source version into the counterpart version.
     * Falls back cleanly to `positionMs.coerceAtLeast(0L)` when no segments are available.
     */
    fun mapPosition(positionMs: Long): Long {
        val pos = positionMs.coerceAtLeast(0L)
        if (segments.isEmpty()) return pos
        for (segment in segments) {
            if (pos < segment.startMs) return segment.twinStartMs.coerceAtLeast(0L)
            val offset = pos - segment.startMs
            if (offset < segment.durationMs) return (segment.twinStartMs + offset).coerceAtLeast(0L)
        }
        val last = segments.last()
        return (last.twinStartMs + last.durationMs).coerceAtLeast(0L)
    }

    /** Returns the inverse map (e.g. Video -> Audio). */
    fun reversed(): CounterpartPositionMap =
        CounterpartPositionMap(
            segments.map { seg ->
                CounterpartSegment(
                    startMs = seg.twinStartMs,
                    twinStartMs = seg.startMs,
                    durationMs = seg.durationMs,
                )
            }.sortedBy { it.startMs },
        )

    companion object {
        val EMPTY = CounterpartPositionMap(emptyList())

        fun fromSegments(segments: List<CounterpartSegment>): CounterpartPositionMap =
            CounterpartPositionMap(segments.filter { it.durationMs >= 0L }.sortedBy { it.startMs })
    }
}
