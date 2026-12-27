package pushkar.chorus.music.lyrics.synced

import java.io.File
import java.util.Locale

/**
 * Converts plain line-synced LRC into real word-by-word TTML [LyricLine]s
 * using local sliding-window tempo calibration (so mixed-tempo songs with slow
 * and fast sections adapt per section), musical phrasing weights, real
 * [GrowingWord] held-note eligibility, and optional disk caching of audio-refined TTML.
 * using local sliding-window tempo calibration, syllable weighting, and
 * natural phrase pacing.
 */
object LrcToTtmlConverter {

    private val WORD_TOKEN_REGEX = Regex("\\S+")
    private val SUSTAINED_VOWEL_REGEX = Regex("[aeiou]{2,}|[ー～~]")
    private const val CACHE_DIR_NAME = "ttml_converted_v2"

    private data class LineWeightMetrics(
        val tokens: List<String>,
        val wordWeights: FloatArray,
        val pauseWeights: FloatArray,
        val totalWeight: Float,
    )

    private fun measureLineWeights(text: String): LineWeightMetrics? {
        val tokens = WORD_TOKEN_REGEX.findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return null

        val wordWeights = FloatArray(tokens.size)
        val pauseWeights = FloatArray(tokens.size)
        var totalWeight = 0f

        tokens.forEachIndexed { i, token ->
            var cjkWeight = 0f
            var latinLetters = 0
            var otherChars = 0
            for (ch in token) {
                when {
                    ch in '\u3040'..'\u30FF' || ch in '\u4E00'..'\u9FFF' || ch in '\uAC00'..'\uD7AF' -> cjkWeight += 2.2f
                    ch == 'ー' || ch == '~' || ch == '～' -> cjkWeight += 1.6f
                    ch in 'a'..'z' || ch in 'A'..'Z' || ch in '\u00C0'..'\u024F' -> latinLetters++
                    ch.isLetterOrDigit() -> otherChars++
                    else -> cjkWeight += 0.2f
                }
            }
            val w = if (latinLetters > 0 && cjkWeight == 0f) {
                val syllables = countLatinSyllables(token)
                // Combine syllable count with a gentle consonant/length factor so
                // "strengths" (1 syl) doesn't stretch 3x longer than "idea" (3 syl).
                syllables * 1.35f + (latinLetters * 0.14f)
            } else {
                cjkWeight + otherChars * 1.0f
            }
            val phraseFactor = when {
                i == tokens.lastIndex -> 1.25f
                SUSTAINED_VOWEL_REGEX.containsMatchIn(token.lowercase(Locale.ROOT)) -> 1.15f
                latinLetters in 1..2 && tokens.size > 2 -> 0.85f
                else -> 1.0f
            }
            val clampedWord = (w * phraseFactor).coerceAtLeast(0.85f)
            wordWeights[i] = clampedWord
            totalWeight += clampedWord

            if (i < tokens.lastIndex) {
                val last = token.last()
                val pause = when (last) {
                    ',', ';', ':' -> 0.45f
                    '.', '!', '?', '—', '…', '、', '。' -> 0.85f
                    else -> 0.0f
                }
                pauseWeights[i] = pause
                totalWeight += pause
            }
        }
        if (totalWeight <= 0f) return null
        return LineWeightMetrics(tokens, wordWeights, pauseWeights, totalWeight)
    }

    private fun countLatinSyllables(token: String): Int {
        val lower = token.lowercase(Locale.ROOT)
        var syllables = 0
        var prevVowel = false
        for (ch in lower) {
            val isVowel = ch in "aeiouy" || ch in '\u00C0'..'\u024F'
            if (isVowel && !prevVowel) {
                syllables++
            }
            prevVowel = isVowel
        }
        val alphaOnly = lower.filter { it in 'a'..'z' }
        if (syllables > 1 && alphaOnly.endsWith('e') && !alphaOnly.endsWith("le")) {
            syllables--
        }
        return syllables.coerceAtLeast(1)
    }

    fun convertToTtmlLines(lines: List<LyricLine>): List<LyricLine> {
        if (lines.none { it.timeMs > 0L }) return lines

        val rawEndPerLine = arrayOfNulls<Long>(lines.size)
        val availablePerLine = LongArray(lines.size)
        val metricsPerLine = arrayOfNulls<LineWeightMetrics>(lines.size)
        val pacePerLine = arrayOfNulls<Float>(lines.size)
        val allValidPaces = ArrayList<Float>(lines.size)

        lines.forEachIndexed { index, line ->
            if (line.isGap) return@forEachIndexed
            val nextDistinctTime = (index + 1 until lines.size)
                .asSequence()
                .map { lines[it] }
                .firstOrNull { !it.isGap && it.timeMs > line.timeMs + 250L }
                ?.timeMs
            val sungUntil = line.sungUntilMs
            val rawEndMs = when {
                sungUntil != null && nextDistinctTime != null -> {
                    val gap = nextDistinctTime - sungUntil
                    if (sungUntil > line.timeMs + 250L && gap >= 250L) sungUntil else minOf(maxOf(sungUntil, nextDistinctTime), nextDistinctTime)
                }
                sungUntil != null -> sungUntil
                else -> nextDistinctTime
            }
            rawEndPerLine[index] = rawEndMs
            val availableMs = if (rawEndMs != null) {
                val tightToNext = nextDistinctTime != null && (nextDistinctTime - rawEndMs) < 120L
                val margin = if (tightToNext) 25L else 0L
                (rawEndMs - line.timeMs - margin).coerceAtLeast(240L)
            } else {
                -1L
            }
            availablePerLine[index] = availableMs

            if (!line.isWordSynced && line.text.isNotBlank()) {
                val m = measureLineWeights(line.text)
                metricsPerLine[index] = m
                // Exclude sparse short lines before long instrumental breaks so they don't skew tempo
                val isSparseBeforeGap = (m?.tokens?.size ?: 0) <= 3 && availableMs > 3_200L
                if (m != null && !isSparseBeforeGap && availableMs in 280L..6_800L) {
                    val pace = (availableMs.toFloat() / m.totalWeight).coerceIn(45f, 340f)
                    pacePerLine[index] = pace
                    allValidPaces += pace
                }
            }
        }

        val globalMedianPace = if (allValidPaces.isNotEmpty()) {
            allValidPaces.sort()
            allValidPaces[allValidPaces.size / 2]
        } else {
            155f
        }

        fun localPaceFor(index: Int): Float {
            val window = ArrayList<Float>(16)
            val from = (index - 4).coerceAtLeast(0)
            val to = (index + 4).coerceAtMost(lines.lastIndex)
            for (i in from..to) {
                val pace = pacePerLine[i] ?: continue
                val dist = kotlin.math.abs(i - index)
                val reps = when {
                    dist == 0 -> 3
                    dist <= 2 -> 2
                    else -> 1
                }
                repeat(reps) { window += pace }
            }
            if (window.isEmpty()) return globalMedianPace
            window.sort()
            return window[window.size / 2]
        }

        return lines.mapIndexed { index, line ->
            if (line.isGap) return@mapIndexed line
            val rawEndMs = rawEndPerLine[index]
            val localPace = localPaceFor(index)
            val bg = line.background
            val splitTrailingBg = bg != null && !bg.isWordSynced && bg.text.isNotBlank() && bg.timeMs <= line.timeMs

            val availableMs = if (availablePerLine[index] > 0L) {
                availablePerLine[index]
            } else {
                val leadW = metricsPerLine[index]?.totalWeight ?: measureLineWeights(line.text)?.totalWeight ?: 4f
                val bgW = if (splitTrailingBg) (measureLineWeights(bg.text)?.totalWeight ?: 0f) else 0f
                ((leadW + bgW) * localPace).toLong().coerceIn(900L, 6_500L)
            }

            val leadAvailableMs = if (splitTrailingBg) {
                val leadW = metricsPerLine[index]?.totalWeight ?: measureLineWeights(line.text)?.totalWeight ?: 1f
                val bgW = measureLineWeights(bg.text)?.totalWeight ?: 1f
                val share = (leadW / (leadW + bgW).coerceAtLeast(0.1f)).coerceIn(0.38f, 0.72f)
                (availableMs * share).toLong().coerceAtLeast(350L)
            } else {
                availableMs
            }

            val words = if (line.isWordSynced || line.text.isBlank()) {
                line.words
            } else {
                buildWordTimings(
                    text = line.text,
                    startMs = line.timeMs,
                    availableMs = leadAvailableMs,
                    msPerWeight = localPace,
                    fillPhrase = !splitTrailingBg && rawEndMs != null && availableMs <= 5_500L,
                )
            }

            val updatedBg = bg?.let {
                if (it.isWordSynced || it.text.isBlank()) {
                    it
                } else {
                    val bgStart = if (splitTrailingBg) {
                        val leadEnd = words.lastOrNull()?.endMs ?: (line.timeMs + leadAvailableMs)
                        (leadEnd - 40L).coerceAtLeast(line.timeMs + 140L)
                    } else if (it.timeMs > 0L) {
                        it.timeMs
                    } else {
                        line.timeMs
                    }
                    val bgAvailable = if (rawEndMs != null) {
                        (rawEndMs - bgStart).coerceAtLeast(700L)
                    } else {
                        (line.timeMs + availableMs - bgStart).coerceAtLeast(700L)
                    }
                    val bgWords = buildWordTimings(
                        text = it.text,
                        startMs = bgStart,
                        availableMs = bgAvailable,
                        msPerWeight = localPace,
                        fillPhrase = rawEndMs != null && bgAvailable <= 5_500L,
                        minEstimatedMs = 650L,
                    )
                    if (bgWords.isEmpty()) {
                        it
                    } else {
                        it.copy(
                            timeMs = bgStart,
                            words = bgWords,
                            sungUntilMs = if (splitTrailingBg || rawEndMs == null) {
                                bgWords.last().endMs
                            } else {
                                it.sungUntilMs ?: bgWords.last().endMs
                            },
                        )
                    }
                }
            }

            if (line.isWordSynced || line.text.isBlank() || words.isEmpty()) {
                val resolvedEnd = listOfNotNull(line.sungUntilMs, updatedBg?.sungUntilMs).maxOrNull()
                if (updatedBg === line.background && resolvedEnd == line.sungUntilMs) {
                    line
                } else {
                    line.copy(sungUntilMs = resolvedEnd, background = updatedBg)
                }
            } else {
                // Only advertise sungUntilMs when the source already knew the real line end
                // (or on the final line), preventing synthetic word estimates from spawning
                // false 3-dot instrumental breaks between normal LRC lines.
                val resolvedEnd = if (line.sungUntilMs != null || index == lines.lastIndex) {
                    listOfNotNull(
                        line.sungUntilMs,
                        words.last().endMs,
                        updatedBg?.sungUntilMs,
                    ).maxOrNull()
                } else {
                    null
                }
                line.copy(
                    words = words,
                    sungUntilMs = resolvedEnd,
                    background = updatedBg,
                )
            }
        }
    }

    private fun buildWordTimings(
        text: String,
        startMs: Long,
        availableMs: Long,
        msPerWeight: Float,
        fillPhrase: Boolean = false,
        minEstimatedMs: Long = 220L,
    ): List<LyricWord> {
        val metrics = measureLineWeights(text) ?: return emptyList()
        val tokens = metrics.tokens
        val wordWeights = metrics.wordWeights
        val pauseWeights = metrics.pauseWeights
        val totalWeight = metrics.totalWeight

        val estimatedMs = (totalWeight * msPerWeight).toLong().coerceIn(minEstimatedMs, 7_200L)
        val phraseFloorMs = if (fillPhrase) {
            minOf((availableMs * 0.72f).toLong(), (estimatedMs * 1.15f).toLong())
        } else {
            200L
        }
        val baseWindowMs = minOf(availableMs, maxOf(estimatedMs, phraseFloorMs)).coerceAtLeast(200L)

        // Keep converted words flowing smoothly like natural TTML, with a modest
        // final-word hold only when the phrase genuinely breathes before a gap.
        val spareMs = (availableMs - baseWindowMs).coerceAtLeast(0L)
        val finalHoldBonusMs = if (spareMs in 500L..2_400L) (spareMs * 0.35f).toLong().coerceAtMost(650L) else 0L

        val windowEndMs = startMs + availableMs
        val rawStarts = LongArray(tokens.size)
        val rawEnds = LongArray(tokens.size)
        var cursorWeight = 0f
        tokens.forEachIndexed { i, _ ->
            rawStarts[i] = if (i == 0) {
                startMs
            } else {
                startMs + (baseWindowMs * (cursorWeight / totalWeight)).toLong()
            }
            cursorWeight += wordWeights[i]
            val bonus = if (i == tokens.lastIndex) finalHoldBonusMs else 0L
            rawEnds[i] = (startMs + (baseWindowMs * (cursorWeight / totalWeight)).toLong() + bonus)
                .coerceAtMost(windowEndMs)
            cursorWeight += pauseWeights[i]
        }

        // Enforce strictly monotonic, non-overlapping [wStart, wEnd] spans while
        // preserving explicit punctuation rest gaps (just like native TTML spans).
        val minWordMs = minOf(75L, (availableMs / tokens.size.coerceAtLeast(1)) - 1L).coerceAtLeast(25L)
        val result = ArrayList<LyricWord>(tokens.size)
        var prevEnd = startMs
        tokens.forEachIndexed { i, token ->
            val maxStart = (windowEndMs - (tokens.size - i) * minWordMs).coerceAtLeast(prevEnd)
            val wStart = when {
                i == 0 -> startMs
                else -> maxOf(rawStarts[i], prevEnd).coerceAtMost(maxStart)
            }
            val nextBoundary = if (i < tokens.lastIndex) {
                val nextPlannedStart = maxOf(rawStarts[i + 1], wStart + minWordMs)
                val maxAllowedForWord = (windowEndMs - (tokens.size - 1 - i) * minWordMs).coerceAtLeast(wStart + 1L)
                minOf(nextPlannedStart, maxAllowedForWord)
            } else {
                windowEndMs
            }
            val rawEnd = rawEnds[i].coerceAtLeast(wStart + minWordMs)
            val pauseReserve = if (i < tokens.lastIndex && pauseWeights[i] > 0f) {
                val plannedGap = (nextBoundary - rawEnd).coerceAtLeast(0L)
                if (plannedGap >= 40L) plannedGap else minOf(40L, (nextBoundary - wStart) / 4L)
            } else {
                0L
            }
            val wordEnd = (if (i < tokens.lastIndex) {
                minOf(rawEnd, (nextBoundary - pauseReserve).coerceAtLeast(wStart + 1L))
            } else {
                rawEnd.coerceAtMost(windowEndMs)
            }).coerceAtLeast(wStart + 1L)

            val syllables = buildWordSyllables(
                token = token,
                startMs = wStart,
                endMs = wordEnd,
                isPhraseFinal = i == tokens.lastIndex,
            )
            result += LyricWord(startMs = wStart, endMs = wordEnd, text = token, syllables = syllables)
            prevEnd = wordEnd
        }
        return result
    }

    private fun buildWordSyllables(
        token: String,
        startMs: Long,
        endMs: Long,
        isPhraseFinal: Boolean,
    ): List<LyricSyllable> {
        val spanMs = endMs - startMs
        if (token.length < 2 || spanMs < 160L) return emptyList()

        val hasNonLatinLetters = token.any { it.isLetter() && it !in 'a'..'z' && it !in 'A'..'Z' && it !in '\u00C0'..'\u024F' }
        val splits: IntArray
        if (hasNonLatinLetters) {
            val units = token.indices.filter { token[it].isLetterOrDigit() }
            if (units.size < 2) return emptyList()
            splits = IntArray(units.size + 1)
            splits[0] = 0
            for (u in 1 until units.size) {
                splits[u] = units[u]
            }
            splits[units.size] = token.length
        } else {
            if (token.length < 4) return emptyList()
            val lower = token.lowercase(Locale.ROOT)
            fun isVowel(c: Char) = c in "aeiouy" || c in '\u00C0'..'\u024F'

            val nuclei = ArrayList<IntRange>(4)
            var i = 0
            while (i < lower.length) {
                if (isVowel(lower[i])) {
                    val s = i
                    while (i < lower.length && isVowel(lower[i])) i++
                    nuclei += s until i
                } else {
                    i++
                }
            }
            if (nuclei.size > 1) {
                val lastNucleus = nuclei.last()
                val afterLast = lower.substring(lastNucleus.last + 1)
                val trailingAlpha = afterLast.all { !it.isLetter() }
                if (trailingAlpha && lower[lastNucleus.first] == 'e' && lastNucleus.first == lastNucleus.last) {
                    val prevCons = lower.getOrNull(lastNucleus.first - 1)
                    if (prevCons != 'l') {
                        nuclei.removeAt(nuclei.lastIndex)
                    }
                }
            }
            if (nuclei.size < 2) return emptyList()

            splits = IntArray(nuclei.size + 1)
            splits[0] = 0
            for (n in 1 until nuclei.size) {
                val gapStart = nuclei[n - 1].last + 1
                val gapEnd = nuclei[n].first
                val gapLen = gapEnd - gapStart
                splits[n] = if (gapLen <= 1) gapStart else gapStart + (gapLen / 2)
            }
            splits[nuclei.size] = token.length
        }

        val count = splits.size - 1
        val weights = FloatArray(count)
        var totalW = 0f
        for (s in 0 until count) {
            val charLen = (splits[s + 1] - splits[s]).coerceAtLeast(1)
            val tailBoost = if (s == count - 1) (if (isPhraseFinal) 1.45f else 1.22f) else 1.0f
            val w = (0.70f + charLen * 0.12f) * tailBoost
            weights[s] = w
            totalW += w
        }
        if (totalW <= 0f) return emptyList()

        val parts = ArrayList<LyricSyllable>(count)
        var acc = 0f
        for (s in 0 until count) {
            val sStart = startMs + (spanMs * (acc / totalW)).toLong()
            acc += weights[s]
            val sEnd = if (s == count - 1) endMs else (startMs + (spanMs * (acc / totalW)).toLong()).coerceAtLeast(sStart + 1L)
            parts += LyricSyllable(
                startMs = sStart,
                endMs = maxOf(sStart + 1L, sEnd),
                startChar = splits[s],
                endChar = splits[s + 1],
            )
        }
        return LyricSyllable.normalized(parts, token.length)
    }

    fun toTtmlXml(lines: List<LyricLine>): String {
        val sb = StringBuilder(lines.size * 96)
        sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n")
        sb.append("<tt xmlns=\"http://www.w3.org/ns/ttml\">\n  <body>\n    <div>\n")
        for (line in lines) {
            if (line.isGap || line.text.isBlank()) continue
            sb.append("      <p begin=\"").append(formatTtmlTime(line.timeMs))
                .append("\" end=\"").append(formatTtmlTime(line.endMs)).append("\">")
            if (line.words.isEmpty()) {
                sb.append(escapeXml(line.text))
            } else {
                line.words.forEachIndexed { idx, w ->
                    if (idx > 0) sb.append(' ')
                    sb.append("<span begin=\"").append(formatTtmlTime(w.startMs))
                        .append("\" end=\"").append(formatTtmlTime(w.endMs)).append("\">")
                        .append(escapeXml(w.text)).append("</span>")
                }
            }
            sb.append("</p>\n")
        }
        sb.append("    </div>\n  </body>\n</tt>\n")
        return sb.toString()
    }

    val alignedCacheVersion = kotlinx.coroutines.flow.MutableStateFlow(0)

    fun loadCachedTtml(
        cacheDir: File?,
        songId: String?,
        rawHash: Int,
        wordByWord: Boolean = true,
    ): List<LyricLine>? {
        if (cacheDir == null || songId.isNullOrBlank()) return null
        return runCatching {
            val safeId = songId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val suffix = if (wordByWord) "w" else "l"
            val file = File(File(cacheDir, CACHE_DIR_NAME), "${safeId}_${rawHash}_$suffix.ttml")
            if (!file.exists() || file.length() < 40L) return@runCatching null
            TtmlLyrics.parse(file.readText()).takeIf { lines ->
                if (wordByWord) {
                    lines.any { !it.isGap && it.isWordSynced }
                } else {
                    lines.any { !it.isGap && it.timeMs > 0L }
                }
            }
        }.getOrNull()
    }

    fun saveCachedTtml(
        cacheDir: File?,
        songId: String?,
        rawHash: Int,
        lines: List<LyricLine>,
        wordByWord: Boolean = true,
    ) {
        if (cacheDir == null || songId.isNullOrBlank()) return
        val _ = runCatching {
            val dir = File(cacheDir, CACHE_DIR_NAME).apply { mkdirs() }
            val safeId = songId.replace(Regex("[^a-zA-Z0-9_-]"), "_")
            val suffix = if (wordByWord) "w" else "l"
            File(dir, "${safeId}_${rawHash}_$suffix.ttml").writeText(toTtmlXml(lines))
            alignedCacheVersion.value = alignedCacheVersion.value + 1
        }
    }

    private fun formatTtmlTime(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val totalSec = clamped / 1000L
        val millis = clamped % 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%02d:%02d.%03d", mins, secs, millis)
    }

    private fun escapeXml(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
}
