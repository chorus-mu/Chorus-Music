package pushkar.chorus.music.lyrics.cantus

import pushkar.chorus.music.models.SponsorBlockSegment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import pushkar.chorus.music.lyrics.synced.LyricLine
import pushkar.chorus.music.lyrics.synced.MmsForcedAligner
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.lyrics.synced.PlainTextToTtmlConverter
import pushkar.chorus.music.ml.BeatTrackerEngine
import java.io.File

object CantusConductor {
    private val _activeScore = MutableStateFlow<CantusScore?>(null)
    val activeScore: StateFlow<CantusScore?> = _activeScore.asStateFlow()

    fun clear() {
        _activeScore.value = null
        SingingVsSpeechAgent.resetLive()
    }

    fun buildFastScore(
        trackId: String,
        rawHash: Int,
        mode: CantusMode,
        audioDurationMs: Long,
        sponsorSegments: List<SponsorBlockSegment>,
        expectedVideoExtraMs: Long,
    ): CantusScore? {
        if (mode == CantusMode.OFF) return null
        val segments = VideoSegmentAgent.buildSegments(
            audioDurationMs = audioDurationMs,
            sponsorSegments = sponsorSegments,
            expectedVideoExtraMs = expectedVideoExtraMs,
        )
        if (segments.isEmpty()) return null
        val warpMap = VideoSegmentAgent.buildWarpMap(segments, audioDurationMs)
        val introShift = segments
            .firstOrNull { it.audioStartMs <= 3_000L && it.kind == SegmentKind.SPONSOR_OR_INTRO }
            ?.durationMs ?: 0L
        return CantusScore(
            trackId = trackId,
            rawHash = rawHash,
            mode = mode,
            segments = segments,
            warpMap = warpMap,
            globalOffsetMs = introShift,
            confidence = 0.72f,
            introShiftMs = introShift,
            reason = if (introShift > 0L) "Fast video intro shift +${introShift / 1000.0}s" else "Sponsor/skit map ready",
        ).also { _activeScore.value = it }
    }

    suspend fun conduct(
        trackId: String,
        rawHash: Int,
        mode: CantusMode,
        filesDir: File,
        rawLyrics: String,
        baseLines: List<LyricLine>,
        isPlainSource: Boolean,
        convertedSyllable: Boolean,
        convertedSynced: Boolean,
        audioDurationMs: Long,
        pcm16k: FloatArray,
        vadProbs32ms: FloatArray?,
        umxVocalProbs32ms: FloatArray?,
        beatAnchorsMs: LongArray?,
        sponsorSegments: List<SponsorBlockSegment>,
        expectedVideoExtraMs: Long,
    ): CantusScore = withContext(Dispatchers.Default) {
        if (mode == CantusMode.OFF || pcm16k.isEmpty()) {
            return@withContext CantusScore(
                trackId = trackId,
                rawHash = rawHash,
                mode = CantusMode.OFF,
                reason = "Cantus OFF (enable all required models)",
            )
        }

        val singingProbs = SingingVsSpeechAgent.classifyOffline(
            pcm16k = pcm16k,
            vadProbs32ms = vadProbs32ms,
            umxVocalProbs32ms = umxVocalProbs32ms,
        )

        val firstSingingMs = SingingVsSpeechAgent.findFirstSingingOnsetMs(singingProbs)
        val isInstantVocal = firstSingingMs != null && firstSingingMs <= 450L
        val segments = VideoSegmentAgent.buildSegments(
            audioDurationMs = audioDurationMs,
            sponsorSegments = sponsorSegments,
            expectedVideoExtraMs = expectedVideoExtraMs,
            vadProbs32ms = vadProbs32ms,
            singingProbs32ms = singingProbs,
        )
        val introShiftMs = segments
            .firstOrNull { it.audioStartMs <= 3_000L && (it.kind == SegmentKind.SPONSOR_OR_INTRO || it.kind == SegmentKind.SPOKEN_SKIT) }
            ?.durationMs ?: 0L

        var alignedLines: List<LyricLine>? = null
        var globalOffsetMs = 0L
        var confidence = 0f
        var reason = ""

        if (isPlainSource && (convertedSyllable || convertedSynced)) {
            val plain = PlainTextToTtmlConverter.alignPlainTextWithProbs(
                rawText = rawLyrics,
                probs = singingProbs,
                trackDurationMs = audioDurationMs,
                wordByWord = convertedSyllable,
                beatAnchorsMs = beatAnchorsMs ?: LongArray(0),
            )
            alignedLines = if (mode == CantusMode.BOSS) {
                MmsForcedAligner.alignPlainText(
                    filesDir = filesDir,
                    mono16k = pcm16k,
                    rawText = rawLyrics,
                    wordByWord = convertedSyllable,
                    vocalGuideProbs32ms = singingProbs,
                ).takeIf { it.isNotEmpty() } ?: plain
            } else {
                plain
            }
            val verification = alignedLines.takeIf { it.isNotEmpty() }?.let { OffsetVerifierAgent.verify(it, singingProbs) }
            confidence = verification?.bestCorrelation ?: 0.75f
            reason = if (mode == CantusMode.BOSS) "Boss CTC aligned (plain)" else "Ensemble singing aligned (plain)"
        } else if (!isPlainSource && baseLines.isNotEmpty()) {
            val check = OffsetVerifierAgent.verify(baseLines, singingProbs)
            confidence = check.bestCorrelation
            if (check.needsCorrection) {
                globalOffsetMs = check.bestOffsetMs
                alignedLines = baseLines.map { line ->
                    val shiftedStart = (line.timeMs + globalOffsetMs).coerceAtLeast(0L)
                    val shiftedUntil = line.sungUntilMs?.let { (it + globalOffsetMs).coerceAtLeast(shiftedStart) }
                    val shiftedWords = line.words.map { w ->
                        w.copy(
                            startMs = (w.startMs + globalOffsetMs).coerceAtLeast(0L),
                            endMs = (w.endMs + globalOffsetMs).coerceAtLeast(0L),
                            syllables = w.syllables.map { s ->
                                s.copy(
                                    startMs = (s.startMs + globalOffsetMs).coerceAtLeast(0L),
                                    endMs = (s.endMs + globalOffsetMs).coerceAtLeast(0L),
                                )
                            },
                        )
                    }
                    line.copy(timeMs = shiftedStart, sungUntilMs = shiftedUntil, words = shiftedWords)
                }
                reason = "Shifted ${if (globalOffsetMs > 0) "+" else ""}${"%.2f".format(globalOffsetMs / 1000.0)}s (${(confidence * 100).toInt()}%)"
            } else {
                reason = "Synced OK (${(check.baselineCorrelation * 100).toInt()}%)"
            }
        }

        val warpMap = VideoSegmentAgent.buildWarpMap(
            segments = segments,
            audioDurationMs = audioDurationMs,
            baseOffsetMs = 0L, // offset already baked into alignedLines when corrected
        )

        val score = CantusScore(
            trackId = trackId,
            rawHash = rawHash,
            mode = mode,
            segments = segments,
            warpMap = warpMap,
            alignedLines = alignedLines,
            globalOffsetMs = globalOffsetMs,
            confidence = confidence.coerceIn(0f, 1f),
            isInstantVocal = isInstantVocal,
            introShiftMs = introShiftMs,
            reason = reason,
        )
        _activeScore.value = score
        score
    }
}
