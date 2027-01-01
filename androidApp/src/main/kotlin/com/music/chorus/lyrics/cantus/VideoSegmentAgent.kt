package pushkar.chorus.music.lyrics.cantus

import pushkar.chorus.music.models.SponsorBlockSegment

object VideoSegmentAgent {
    private val NON_SONG_CATEGORIES = setOf("sponsor", "intro", "selfpromo", "interaction", "music_offtopic")

    fun buildSegments(
        audioDurationMs: Long,
        sponsorSegments: List<SponsorBlockSegment>,
        expectedVideoExtraMs: Long,
        vadProbs32ms: FloatArray? = null,
        singingProbs32ms: FloatArray? = null,
    ): List<CantusSegment> {
        val raw = mutableListOf<CantusSegment>()

        sponsorSegments.forEach { seg ->
            if (seg.segment.size < 2) return@forEach
            val cat = seg.category.lowercase()
            if (cat !in NON_SONG_CATEGORIES && cat != "outro") return@forEach
            val startMs = (seg.segment[0] * 1000f).toLong().coerceAtLeast(0L)
            val endMs = (seg.segment[1] * 1000f).toLong().coerceAtLeast(startMs)
            if (endMs - startMs < 500L) return@forEach
            val kind = if (cat == "outro") SegmentKind.OUTRO else SegmentKind.SPONSOR_OR_INTRO
            raw.add(CantusSegment(startMs, endMs, kind, confidence = 0.95f))
        }

        if (vadProbs32ms != null && singingProbs32ms != null) {
            val n = minOf(vadProbs32ms.size, singingProbs32ms.size)
            var runStart = -1
            for (i in 0 until n) {
                val isSpeechOnly = vadProbs32ms[i] >= 0.72f && singingProbs32ms[i] <= 0.16f
                if (isSpeechOnly) {
                    if (runStart < 0) runStart = i
                } else if (runStart >= 0) {
                    val durMs = (i - runStart) * 32L
                    if (durMs >= 2_500L) {
                        raw.add(
                            CantusSegment(
                                audioStartMs = runStart * 32L,
                                audioEndMs = i * 32L,
                                kind = SegmentKind.SPOKEN_SKIT,
                                confidence = 0.82f,
                            )
                        )
                    }
                    runStart = -1
                }
            }
            if (runStart >= 0) {
                val durMs = (n - runStart) * 32L
                if (durMs >= 2_500L) {
                    raw.add(CantusSegment(runStart * 32L, n * 32L, SegmentKind.SPOKEN_SKIT, confidence = 0.82f))
                }
            }
        }

        val hasEarlyIntro = raw.any { it.audioStartMs <= 3_000L && it.kind != SegmentKind.OUTRO }
        if (!hasEarlyIntro && expectedVideoExtraMs >= 1_500L) {
            val firstSingMs = singingProbs32ms?.let { SingingVsSpeechAgent.findFirstSingingOnsetMs(it) }
            val introEnd = if (firstSingMs != null && firstSingMs in 1_000L..(expectedVideoExtraMs + 10_000L)) {
                firstSingMs
            } else {
                expectedVideoExtraMs.coerceAtMost(audioDurationMs.coerceAtLeast(0L) / 2L)
            }
            if (introEnd >= 1_500L) {
                raw.add(CantusSegment(0L, introEnd, SegmentKind.SPONSOR_OR_INTRO, confidence = 0.72f))
            }
        }

        return mergeOverlapping(raw)
    }

    fun buildWarpMap(
        segments: List<CantusSegment>,
        audioDurationMs: Long,
        baseOffsetMs: Long = 0L,
    ): List<CantusWarpPoint> {
        val holds = segments
            .filter { it.kind == SegmentKind.SPOKEN_SKIT || it.kind == SegmentKind.SPONSOR_OR_INTRO }
            .sortedBy { it.audioStartMs }

        if (holds.isEmpty()) {
            return if (baseOffsetMs == 0L) {
                emptyList()
            } else {
                listOf(
                    CantusWarpPoint(lyricTimeMs = 0L, audioTimeMs = baseOffsetMs.coerceAtLeast(0L)),
                    CantusWarpPoint(
                        lyricTimeMs = (audioDurationMs - baseOffsetMs).coerceAtLeast(0L),
                        audioTimeMs = audioDurationMs.coerceAtLeast(baseOffsetMs.coerceAtLeast(0L)),
                    ),
                )
            }
        }

        val points = mutableListOf<CantusWarpPoint>()
        var cumulativeHoldMs = baseOffsetMs.coerceAtLeast(0L)

        if (holds.first().audioStartMs > 0L) {
            points.add(CantusWarpPoint(lyricTimeMs = 0L, audioTimeMs = 0L))
        }

        holds.forEach { seg ->
            val startLyricMs = (seg.audioStartMs - cumulativeHoldMs).coerceAtLeast(0L)
            points.add(CantusWarpPoint(lyricTimeMs = startLyricMs, audioTimeMs = seg.audioStartMs))
            points.add(CantusWarpPoint(lyricTimeMs = startLyricMs, audioTimeMs = seg.audioEndMs))
            cumulativeHoldMs += seg.durationMs
        }

        val endAudio = maxOf(audioDurationMs, holds.last().audioEndMs + 1_000L)
        val endLyric = (endAudio - cumulativeHoldMs).coerceAtLeast(points.last().lyricTimeMs)
        points.add(CantusWarpPoint(lyricTimeMs = endLyric, audioTimeMs = endAudio))
        return points
    }

    private fun mergeOverlapping(segments: List<CantusSegment>): List<CantusSegment> {
        if (segments.size <= 1) return segments
        val sorted = segments.sortedBy { it.audioStartMs }
        val merged = mutableListOf<CantusSegment>()
        var cur = sorted[0]
        for (i in 1 until sorted.size) {
            val next = sorted[i]
            if (next.audioStartMs <= cur.audioEndMs + 300L && next.kind == cur.kind) {
                cur = cur.copy(
                    audioEndMs = maxOf(cur.audioEndMs, next.audioEndMs),
                    confidence = maxOf(cur.confidence, next.confidence),
                )
            } else {
                merged.add(cur)
                cur = next
            }
        }
        merged.add(cur)
        return merged
    }
}
