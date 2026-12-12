package pushkar.chorus.music.lyrics.synced

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Converts plain, untimed lyrics (e.g. Genius or any unsynced source) into
 * line-synced and word-by-word TTML [LyricLine]s.
 *
 * - Strips bracketed Genius section headers (`[Verse 1]`, `[Chorus]`, etc.) while
 *   extracting dual-vocal / duet agent tags (`v1`, `v2`, `v1000`) when present.
 * - Splits trailing parenthetical second-line/backing vocals via [withBackgroundVocals].
 * - Maps syllable-weighted lines onto on-device [NeuralVocalAligner] Silero VAD
 *   vocal-activity regions when local/cached audio is available (skipping
 *   instrumental intros, solos, and outros so [withInstrumentalGaps] renders
 *   the 3-dot instrumental indicator), with a duration-weighted instant preview.
 * - Delegates final word/syllable timing and held-note eligibility to [LrcToTtmlConverter].
 */
object PlainTextToTtmlConverter {

    private val SECTION_HEADER_REGEX = Regex("^\\s*\\[(.+?)]\\s*$")
    private val INLINE_AGENT_PREFIX_REGEX = Regex("^([A-Za-z0-9][A-Za-z0-9 .,'&-]{0,28}):\\s+(.+)$")
    private val WORD_TOKEN_REGEX = Regex("\\S+")
    private val FOOTER_NOISE_REGEX = Regex("^(\\d*\\s*Contributors?(\\s*Embed)?|Embed|You might also like|See .* Live|Get tickets as low as.*)$", RegexOption.IGNORE_CASE)

    internal data class ParsedPlainLine(
        val text: String,
        val agent: String? = null,
        val stanzaBreakBefore: Boolean = false,
        val syllableWeight: Float = 1f,
    )

    internal fun isPlainTextOnly(lines: List<LyricLine>): Boolean =
        lines.any { !it.isGap && it.text.isNotBlank() } &&
            lines.none { !it.isGap && it.timeMs > 0L }

    internal fun extractSingableLines(rawText: String): List<ParsedPlainLine> {
        if (rawText.isBlank()) return emptyList()

        val agentOrder = LinkedHashMap<String, String>()
        var currentAgent: String? = null
        var sawBlankSinceLastLine = false
        val out = mutableListOf<ParsedPlainLine>()

        fun agentForLabel(rawLabel: String): String? {
            val cleaned = rawLabel.trim()
            if (cleaned.isBlank()) return null
            val lower = cleaned.lowercase(Locale.ROOT)
            if (lower == "both" || lower == "all" || lower == "together" ||
                cleaned.contains("&") || cleaned.contains(" and ", ignoreCase = true) ||
                cleaned.contains("+") || cleaned.contains("/")
            ) {
                return "v1000"
            }
            return agentOrder.getOrPut(lower) {
                val idx = agentOrder.size + 1
                if (idx <= 2) "v$idx" else "v$idx"
            }
        }

        val rawLines = rawText.replace("\r\n", "\n").split('\n')
        for (raw in rawLines) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                if (out.isNotEmpty()) sawBlankSinceLastLine = true
                continue
            }
            if (FOOTER_NOISE_REGEX.matches(trimmed)) continue

            val headerMatch = SECTION_HEADER_REGEX.matchEntire(trimmed)
            if (headerMatch != null) {
                val inside = headerMatch.groupValues[1].trim()
                val colonIdx = inside.indexOf(':')
                if (colonIdx >= 0) {
                    val speaker = inside.substring(colonIdx + 1).trim()
                    currentAgent = agentForLabel(speaker)
                } else {
                    currentAgent = null
                }
                if (out.isNotEmpty()) sawBlankSinceLastLine = true
                continue
            }

            var lineText = trimmed
            var lineAgent = currentAgent
            val inlineSpeaker = INLINE_AGENT_PREFIX_REGEX.matchEntire(trimmed)
            if (inlineSpeaker != null) {
                val speaker = inlineSpeaker.groupValues[1].trim()
                val spoken = inlineSpeaker.groupValues[2].trim()
                if (spoken.isNotBlank() && speaker.split(' ').size <= 3) {
                    lineAgent = agentForLabel(speaker)
                    lineText = spoken
                }
            }

            val weight = estimateLineWeight(lineText)
            out += ParsedPlainLine(
                text = lineText,
                agent = lineAgent,
                stanzaBreakBefore = sawBlankSinceLastLine,
                syllableWeight = weight,
            )
            sawBlankSinceLastLine = false
        }

        // Only keep agent tags when at least two distinct vocalists/agents appear.
        val distinctAgents = out.mapNotNull { it.agent }.distinct()
        return if (distinctAgents.size <= 1 && distinctAgents.firstOrNull() != "v1000") {
            out.map { it.copy(agent = null) }
        } else {
            out
        }
    }

    /**
     * Instant duration-weighted conversion from plain text to word-by-word TTML [LyricLine]s.
     * Ensures [SyncedLyricsView] receives `timeMs > 0L` and `isWordSynced == true` immediately.
     */
    fun convertToTtmlLines(
        rawText: String,
        trackDurationMs: Long = 0L,
        introOffsetMs: Long = 0L,
    ): List<LyricLine> = convertToTimedLines(rawText, trackDurationMs, introOffsetMs, wordByWord = true)

    /**
     * Instant duration-weighted conversion from plain text to line-synced LRC-style [LyricLine]s
     * (`timeMs > 0L`, `isWordSynced == false`).
     */
    fun convertToSyncedLines(
        rawText: String,
        trackDurationMs: Long = 0L,
        introOffsetMs: Long = 0L,
    ): List<LyricLine> = convertToTimedLines(rawText, trackDurationMs, introOffsetMs, wordByWord = false)

    private fun convertToTimedLines(
        rawText: String,
        trackDurationMs: Long = 0L,
        introOffsetMs: Long = 0L,
        wordByWord: Boolean,
    ): List<LyricLine> {
        val parsed = extractSingableLines(rawText)
        if (parsed.isEmpty()) return emptyList()

        val durationMs = trackDurationMs.takeIf { it > 15_000L }
            ?: (parsed.size * 3_400L).coerceIn(30_000L, 420_000L)
        val defaultIntroMs = minOf((durationMs * 0.08).toLong(), 12_000L).coerceAtLeast(1_200L)
        val introMs = maxOf(defaultIntroMs, introOffsetMs.coerceIn(0L, (durationMs * 0.5).toLong()))
        val outroMs = minOf((durationMs * 0.06).toLong(), 10_000L).coerceAtLeast(1_000L)
        val activeSpanMs = (durationMs - introMs - outroMs).coerceAtLeast(parsed.size * 1_200L)

        val stanzaPauseWeight = 0.85f
        val totalWeight = parsed.sumOf {
            (it.syllableWeight + if (it.stanzaBreakBefore) stanzaPauseWeight else 0f).toDouble()
        }.toFloat().coerceAtLeast(1f)

        var cursorWeight = 0f
        val timedLines = parsed.mapIndexed { idx, line ->
            if (line.stanzaBreakBefore && idx > 0) {
                cursorWeight += stanzaPauseWeight
            }
            val startMs = introMs + ((cursorWeight / totalWeight) * activeSpanMs).toLong()
            cursorWeight += line.syllableWeight
            val rawEndMs = introMs + ((cursorWeight / totalWeight) * activeSpanMs).toLong()
            val endMs = rawEndMs.coerceAtLeast(startMs + 650L).coerceAtMost(durationMs - 200L)
            LyricLine(
                timeMs = startMs.coerceAtLeast(1L),
                text = line.text,
                sungUntilMs = endMs,
                alignment = if (line.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
            )
        }

        val withBg = timedLines.withBackgroundVocals()
        return if (wordByWord) LrcToTtmlConverter.convertToTtmlLines(withBg) else withBg
    }

    /**
     * Resolves parsed [base] lines according to the two conversion toggles:
     * - Native word-synced TTML/Enhanced LRC is always preserved as word-by-word.
     * - [convertedSyllable] converts both plain text and line-synced LRC to word-by-word.
     * - [convertedSynced] converts plain text to line-synced LRC when [convertedSyllable] is off.
     */
    fun resolveLines(
        rawText: String,
        base: List<LyricLine>,
        trackDurationMs: Long = 0L,
        convertedSyllable: Boolean,
        convertedSynced: Boolean,
        introOffsetMs: Long = 0L,
    ): List<LyricLine> {
        val isPlain = isPlainTextOnly(base)
        return when {
            convertedSyllable && isPlain -> convertToTtmlLines(rawText, trackDurationMs, introOffsetMs)
            convertedSyllable -> LrcToTtmlConverter.convertToTtmlLines(base)
            convertedSynced && isPlain -> convertToSyncedLines(rawText, trackDurationMs, introOffsetMs)
            else -> base
        }
    }

    /**
     * Maps plain-text lines onto detected 32ms Silero VAD vocal probabilities so
     * instrumental intros, bridges, and solos are skipped cleanly.
     */
    internal fun alignWithVocalProbs(
        parsed: List<ParsedPlainLine>,
        probs: FloatArray,
        frameMs: Float = 32f,
        trackDurationMs: Long = 0L,
        wordByWord: Boolean = true,
    ): List<LyricLine> {
        if (parsed.isEmpty()) return emptyList()
        if (probs.isEmpty()) {
            val fallbackTotal = parsed.sumOf { it.syllableWeight.toDouble() }.toFloat().coerceAtLeast(1f)
            val fallbackDur = trackDurationMs.takeIf { it > 15_000L } ?: (fallbackTotal * 600L).toLong()
            val introMs = minOf((fallbackDur * 0.08).toLong(), 12_000L).coerceAtLeast(1_200L)
            val span = (fallbackDur - introMs - 1_000L).coerceAtLeast(parsed.size * 1_000L)
            var acc = 0f
            val fallback = parsed.map { line ->
                val s = introMs + ((acc / fallbackTotal) * span).toLong()
                acc += line.syllableWeight
                val e = (introMs + ((acc / fallbackTotal) * span).toLong()).coerceAtLeast(s + 650L)
                LyricLine(
                    timeMs = s.coerceAtLeast(1L),
                    text = line.text,
                    sungUntilMs = e,
                    alignment = if (line.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
                )
            }
            val withBg = fallback.withBackgroundVocals()
            return if (wordByWord) LrcToTtmlConverter.convertToTtmlLines(withBg) else withBg
        }

        // Smooth short <650ms breaths (~20 frames) inside vocal phrases, and zero out
        // extended instrumental breaks so lyrics pause across solos & intros.
        val active = BooleanArray(probs.size) { idx -> probs[idx] >= 0.35f }
        val maxBridgeFrames = (650f / frameMs).toInt().coerceAtLeast(1)
        var i = 0
        while (i < active.size) {
            if (!active[i]) {
                val start = i
                while (i < active.size && !active[i]) i++
                val gapLen = i - start
                if (start > 0 && i < active.size && gapLen <= maxBridgeFrames) {
                    for (k in start until i) active[k] = true
                }
            } else {
                i++
            }
        }

        // Drop tiny <250ms isolated vocal blips in instrumental intros/outros.
        val minPhraseFrames = (250f / frameMs).toInt().coerceAtLeast(1)
        i = 0
        while (i < active.size) {
            if (active[i]) {
                val start = i
                while (i < active.size && active[i]) i++
                if (i - start < minPhraseFrames) {
                    for (k in start until i) active[k] = false
                }
            } else {
                i++
            }
        }

        // Build cumulative vocal-activity density across the track (zero weight on silent
        // intros/gaps so lines land strictly on active singing regions).
        val firstActiveFrame = active.indexOfFirst { it }.takeIf { it >= 0 } ?: 0
        val cdf = FloatArray(probs.size + 1)
        for (f in probs.indices) {
            val w = if (active[f]) probs[f].coerceAtLeast(0.45f) else 0f
            cdf[f + 1] = cdf[f] + w
        }
        val totalActivity = cdf[probs.size]
        if (totalActivity <= 0f) return emptyList()

        val maxAudioMs = (probs.size * frameMs).toLong()
        fun timeAtWeightRatio(ratio: Float): Long {
            val clamped = ratio.coerceIn(0f, 1f)
            if (clamped <= 0f) return (firstActiveFrame * frameMs).toLong().coerceIn(1L, maxAudioMs)
            val target = clamped * totalActivity
            var lo = 0
            var hi = probs.size
            while (lo < hi) {
                val mid = (lo + hi) ushr 1
                if (cdf[mid] < target) lo = mid + 1 else hi = mid
            }
            val idx = lo.coerceIn(1, probs.size)
            val prev = cdf[idx - 1]
            val seg = (cdf[idx] - prev).coerceAtLeast(1e-5f)
            val frac = ((target - prev) / seg).coerceIn(0f, 1f)
            return (((idx - 1) + frac) * frameMs).toLong().coerceIn(1L, maxAudioMs)
        }

        val stanzaPauseWeight = 0.6f
        val totalLineWeight = parsed.sumOf {
            (it.syllableWeight + if (it.stanzaBreakBefore) stanzaPauseWeight else 0f).toDouble()
        }.toFloat().coerceAtLeast(1f)

        var cursorWeight = 0f
        val timedLines = parsed.mapIndexed { idx, line ->
            if (line.stanzaBreakBefore && idx > 0) {
                cursorWeight += stanzaPauseWeight
            }
            val startMs = timeAtWeightRatio(cursorWeight / totalLineWeight)
            cursorWeight += line.syllableWeight
            val rawEndMs = timeAtWeightRatio(cursorWeight / totalLineWeight)
            val endMs = rawEndMs.coerceAtLeast(startMs + 600L).coerceAtMost(maxAudioMs)
            LyricLine(
                timeMs = startMs.coerceAtLeast(1L),
                text = line.text,
                sungUntilMs = endMs,
                alignment = if (line.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
            )
        }

        val withBg = timedLines.withBackgroundVocals()
        return if (wordByWord) LrcToTtmlConverter.convertToTtmlLines(withBg) else withBg
    }

    /**
     * Full on-device neural alignment for plain-text lyrics against a local/cached audio file.
     */
    suspend fun alignPlainTextWithAudio(
        filesDir: File,
        audioPath: String,
        rawText: String,
        trackDurationMs: Long = 0L,
        maxSeconds: Int = 300,
        wordByWord: Boolean = true,
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        val parsed = extractSingableLines(rawText)
        if (parsed.isEmpty()) return@withContext emptyList()
        fun fallback(): List<LyricLine> =
            if (wordByWord) convertToTtmlLines(rawText, trackDurationMs) else convertToSyncedLines(rawText, trackDurationMs)

        if (!NeuralVocalAligner.isModelDownloaded(filesDir)) {
            return@withContext fallback()
        }
        val pcm16k = NeuralVocalAligner.decodeTo16kMono(audioPath, maxSeconds)
            ?: return@withContext fallback()
        val probs = NeuralVocalAligner.scoreFrames16k(filesDir, pcm16k)
        if (probs.isEmpty()) {
            return@withContext fallback()
        }
        val mapped = alignWithVocalProbs(parsed, probs, trackDurationMs = trackDurationMs, wordByWord = wordByWord)
        if (mapped.isEmpty()) return@withContext fallback()
        if (wordByWord) {
            NeuralVocalAligner.alignFileLines(filesDir, audioPath, mapped, maxSeconds)
        } else {
            mapped
        }
    }

    private fun estimateLineWeight(text: String): Float {
        val tokens = WORD_TOKEN_REGEX.findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return 1f
        var total = 0f
        for (token in tokens) {
            var syllables = 0
            var prevVowel = false
            var cjk = 0
            for (ch in token.lowercase(Locale.ROOT)) {
                when {
                    ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FFF' || ch in '\uAC00'..'\uD7AF' -> cjk++
                    ch in "aeiouy" || ch in '\u00C0'..'\u024F' -> {
                        if (!prevVowel) syllables++
                        prevVowel = true
                    }
                    else -> prevVowel = false
                }
            }
            total += if (cjk > 0) cjk * 2.0f else syllables.coerceAtLeast(1) * 1.35f + 0.3f
        }
        return total.coerceAtLeast(1.2f)
    }
}
