package pushkar.chorus.music.lyrics.cantus

import pushkar.chorus.music.lyrics.synced.LyricLine

enum class CantusMode {
    OFF,
    ENSEMBLE,
    BOSS,
}

enum class SegmentKind {
    SINGING,
    SPOKEN_SKIT,
    SPONSOR_OR_INTRO,
    INSTRUMENTAL,
    OUTRO,
}

data class CantusSegment(
    val audioStartMs: Long,
    val audioEndMs: Long,
    val kind: SegmentKind,
    val confidence: Float = 1f,
) {
    val durationMs: Long get() = (audioEndMs - audioStartMs).coerceAtLeast(0L)
}

data class CantusWarpPoint(
    val lyricTimeMs: Long,
    val audioTimeMs: Long,
)

data class CantusScore(
    val trackId: String,
    val rawHash: Int,
    val mode: CantusMode,
    val segments: List<CantusSegment> = emptyList(),
    val warpMap: List<CantusWarpPoint> = emptyList(),
    val alignedLines: List<LyricLine>? = null,
    val globalOffsetMs: Long = 0L,
    val confidence: Float = 0f,
    val isInstantVocal: Boolean = false,
    val introShiftMs: Long = 0L,
    val reason: String = "",
) {

    fun mapAudioToLyricMs(audioPosMs: Long): Long {
        if (warpMap.isEmpty()) {
            return (audioPosMs - globalOffsetMs).coerceAtLeast(0L)
        }
        val first = warpMap.first()
        if (audioPosMs <= first.audioTimeMs) {
            return (first.lyricTimeMs - (first.audioTimeMs - audioPosMs)).coerceAtLeast(0L)
        }
        val last = warpMap.last()
        if (audioPosMs >= last.audioTimeMs) {
            return (last.lyricTimeMs + (audioPosMs - last.audioTimeMs)).coerceAtLeast(0L)
        }
        for (i in 0 until warpMap.lastIndex) {
            val a = warpMap[i]
            val b = warpMap[i + 1]
            if (audioPosMs in a.audioTimeMs..b.audioTimeMs) {
                val audioSpan = (b.audioTimeMs - a.audioTimeMs).coerceAtLeast(1L)
                val lyricSpan = b.lyricTimeMs - a.lyricTimeMs
                if (lyricSpan == 0L) {
                    // Hold window (e.g. spoken skit / sponsor / intro).
                    return a.lyricTimeMs
                }
                val t = (audioPosMs - a.audioTimeMs).toDouble() / audioSpan.toDouble()
                return (a.lyricTimeMs + (lyricSpan * t)).toLong().coerceAtLeast(0L)
            }
        }
        return (audioPosMs - globalOffsetMs).coerceAtLeast(0L)
    }

    fun mapLyricToAudioMs(lyricPosMs: Long): Long {
        if (warpMap.isEmpty()) {
            return (lyricPosMs + globalOffsetMs).coerceAtLeast(0L)
        }
        val first = warpMap.first()
        if (lyricPosMs <= first.lyricTimeMs) {
            return (first.audioTimeMs - (first.lyricTimeMs - lyricPosMs)).coerceAtLeast(0L)
        }
        val last = warpMap.last()
        if (lyricPosMs >= last.lyricTimeMs) {
            return (last.audioTimeMs + (lyricPosMs - last.lyricTimeMs)).coerceAtLeast(0L)
        }
        for (i in 0 until warpMap.lastIndex) {
            val a = warpMap[i]
            val b = warpMap[i + 1]
            val lyricSpan = b.lyricTimeMs - a.lyricTimeMs
            // Skip flat hold windows (sponsor/skit) so tap-to-seek lands on real singing audio.
            if (lyricSpan <= 0L) continue
            if (lyricPosMs in a.lyricTimeMs..b.lyricTimeMs) {
                val t = (lyricPosMs - a.lyricTimeMs).toDouble() / lyricSpan.toDouble()
                return (a.audioTimeMs + ((b.audioTimeMs - a.audioTimeMs) * t)).toLong().coerceAtLeast(0L)
            }
        }
        return (lyricPosMs + globalOffsetMs).coerceAtLeast(0L)
    }

    fun isInNonSongHold(audioPosMs: Long): Boolean {
        for (i in segments.indices) {
            val seg = segments[i]
            if ((seg.kind == SegmentKind.SPOKEN_SKIT || seg.kind == SegmentKind.SPONSOR_OR_INTRO) &&
                audioPosMs in seg.audioStartMs until seg.audioEndMs
            ) {
                return true
            }
        }
        return false
    }
}

object CantusCacheKey {
    const val ALIGNMENT_VERSION: Int = 5

    fun compute(
        rawLyrics: String,
        modelSignature: Int = 0,
        alignmentVersion: Int = ALIGNMENT_VERSION,
    ): Int {
        var h = rawLyrics.hashCode()
        h = (h * 31) xor modelSignature
        h = h xor (alignmentVersion * 997)
        return h
    }
}
