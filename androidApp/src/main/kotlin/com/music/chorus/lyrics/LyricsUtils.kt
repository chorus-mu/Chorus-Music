package pushkar.chorus.music.lyrics

import android.text.format.DateUtils
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

@Suppress("RegExpRedundantEscape")
object LyricsUtils {
    val LINE_REGEX = "((\\[\\d\\d:\\d\\d\\.\\d{2,3}\\] ?)+)(.+)".toRegex()
    val TIME_REGEX = "\\[(\\d\\d):(\\d\\d)\\.(\\d{2,3})\\]".toRegex()

    private val RICH_SYNC_LINE_REGEX = "\\[(\\d{1,2}):(\\d{2})\\.(\\d{2,3})\\](.+)".toRegex()
    private val RICH_SYNC_WORD_REGEX = "<(\\d{1,2}):(\\d{2})\\.(\\d{2,3})(?:\\|(\\d+(?:\\.\\d+)?))?>\\s*([^<]+)".toRegex()

    private val AGENT_REGEX = "\\{agent:([^}]+)\\}".toRegex()
    private val BACKGROUND_REGEX = "^\\{bg\\}".toRegex()

    private val HEX_ENTITY_REGEX = "&#x([0-9a-fA-F]+);".toRegex()
    private val DEC_ENTITY_REGEX = "&#(\\d+);".toRegex()

    private fun decodeHtmlEntities(text: String): String =
        text
            .replace(HEX_ENTITY_REGEX) { match ->
                match.groupValues[1].toIntOrNull(16)
                    ?.takeIf { it in 0..0x10FFFF }
                    ?.let { String(Character.toChars(it)) }
                    ?: match.value
            }
            .replace(DEC_ENTITY_REGEX) { match ->
                match.groupValues[1].toIntOrNull()
                    ?.takeIf { it in 0..0x10FFFF }
                    ?.let { String(Character.toChars(it)) }
                    ?: match.value
            }
            .replace("&apos;", "'")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")

    fun parseLyrics(lyrics: String): List<LyricsEntry> {
        val unescapedLyrics = lyrics
            .trim()
            .removePrefix("\"")
            .removeSuffix("\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
            .replace("\\r", "\r")
            .replace("\\t", "\t")

        val decodedLyrics = decodeHtmlEntities(unescapedLyrics)

        val lines = decodedLyrics.lines()
            .filter { it.isNotBlank() && !it.trim().startsWith("[offset:") }

        val isRichSync = lines.any { line ->
            RICH_SYNC_LINE_REGEX.matches(line.trim()) &&
                RICH_SYNC_WORD_REGEX.containsMatchIn(line)
        }

        return if (isRichSync) {
            parseRichSyncLyrics(lines)
        } else {
            parseStandardLyrics(lines)
        }
    }

    private fun parseRichSyncLyrics(lines: List<String>): List<LyricsEntry> {
        val result = mutableListOf<LyricsEntry>()

        lines.forEachIndexed { index, line ->
            val matchResult = RICH_SYNC_LINE_REGEX.matchEntire(line.trim())
            if (matchResult != null) {
                val minutes = matchResult.groupValues[1].toLongOrNull() ?: 0L
                val seconds = matchResult.groupValues[2].toLongOrNull() ?: 0L
                val centiseconds = matchResult.groupValues[3].toLongOrNull() ?: 0L

                val millisPart = if (matchResult.groupValues[3].length == 3) centiseconds else centiseconds * 10
                val lineTimeMs = minutes * DateUtils.MINUTE_IN_MILLIS + seconds * DateUtils.SECOND_IN_MILLIS + millisPart

                var content = matchResult.groupValues[4]

                val agentMatch = AGENT_REGEX.find(content)
                val agent = agentMatch?.groupValues?.get(1)
                if (agentMatch != null) {
                    content = content.replaceFirst(AGENT_REGEX, "")
                }

                val isBackground = BACKGROUND_REGEX.containsMatchIn(content)
                if (isBackground) {
                    content = content.replaceFirst(BACKGROUND_REGEX, "")
                }

                val wordTimings = parseRichSyncWords(content, index, lines)

                val plainText = content.replace(Regex("<\\d{1,2}:\\d{2}\\.\\d{2,3}(?:\\|[^>]+)?>\\s*"), "").trim()

                if (plainText.isNotEmpty()) {
                    result.add(LyricsEntry(lineTimeMs, plainText, wordTimings, agent = agent, isBackground = isBackground))
                }
            }
        }

        return result.sorted()
    }

    private fun parseRichSyncWords(content: String, currentIndex: Int, allLines: List<String>): List<WordTimestamp>? {
        val wordMatches = RICH_SYNC_WORD_REGEX.findAll(content).toList()
        if (wordMatches.isEmpty()) return null

        val wordTimings = mutableListOf<WordTimestamp>()

        wordMatches.forEachIndexed { index, match ->
            val minutes = match.groupValues[1].toLongOrNull() ?: 0L
            val seconds = match.groupValues[2].toLongOrNull() ?: 0L
            val fraction = match.groupValues[3].toLongOrNull() ?: 0L

            val fractionPart = if (match.groupValues[3].length == 3) fraction / 1000.0 else fraction / 100.0
            val startTimeSeconds = minutes * 60.0 + seconds + fractionPart

            val explicitEndSec = match.groupValues[4].toDoubleOrNull()
            val wordText = match.groupValues[5].trim()

            val endTimeSeconds = when {
                explicitEndSec != null && explicitEndSec > startTimeSeconds -> explicitEndSec
                index < wordMatches.size - 1 -> {
                    val nextMatch = wordMatches[index + 1]
                    val nextMinutes = nextMatch.groupValues[1].toLongOrNull() ?: 0L
                    val nextSeconds = nextMatch.groupValues[2].toLongOrNull() ?: 0L
                    val nextFraction = nextMatch.groupValues[3].toLongOrNull() ?: 0L
                    val nextFractionPart = if (nextMatch.groupValues[3].length == 3) nextFraction / 1000.0 else nextFraction / 100.0
                    nextMinutes * 60.0 + nextSeconds + nextFractionPart
                }
                else -> {
                    val nextLineTime = getNextLineStartTime(currentIndex, allLines)
                    if (nextLineTime != null && nextLineTime > startTimeSeconds) {
                        minOf(startTimeSeconds + 0.8, nextLineTime - 0.1)
                    } else {
                        startTimeSeconds + 0.5
                    }
                }
            }

            if (wordText.isNotEmpty()) {
                wordTimings.add(WordTimestamp(wordText, startTimeSeconds, endTimeSeconds))
            }
        }

        return wordTimings.takeIf { it.isNotEmpty() }
    }

    private fun getNextLineStartTime(currentIndex: Int, allLines: List<String>): Double? {
        if (currentIndex + 1 >= allLines.size) return null

        val nextLine = allLines[currentIndex + 1].trim()
        val matchResult = RICH_SYNC_LINE_REGEX.matchEntire(nextLine) ?: return null

        val minutes = matchResult.groupValues[1].toLongOrNull() ?: return null
        val seconds = matchResult.groupValues[2].toLongOrNull() ?: return null
        val fraction = matchResult.groupValues[3].toLongOrNull() ?: 0L

        val fractionPart = if (matchResult.groupValues[3].length == 3) fraction / 1000.0 else fraction / 100.0
        return minutes * 60.0 + seconds + fractionPart
    }

    private fun parseStandardLyrics(lines: List<String>): List<LyricsEntry> {
        val result = mutableListOf<LyricsEntry>()

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (!line.trim().startsWith("<") || !line.trim().endsWith(">")) {
                val entries = parseLine(line, null)
                if (entries != null) {
                    val wordTimestamps = if (i + 1 < lines.size) {
                        val nextLine = lines[i + 1]
                        if (nextLine.trim().startsWith("<") && nextLine.trim().endsWith(">")) {
                            parseWordTimestamps(nextLine.trim().removeSurrounding("<", ">"))
                        } else null
                    } else null

                    if (wordTimestamps != null) {
                        result.addAll(entries.map { entry ->
                            LyricsEntry(entry.time, entry.text, wordTimestamps, agent = entry.agent, isBackground = entry.isBackground)
                        })
                    } else {
                        result.addAll(entries)
                    }
                }
            }
            i++
        }
        return result.sorted()
    }

    private fun parseWordTimestamps(data: String): List<WordTimestamp>? {
        if (data.isBlank()) return null
        return try {
            data.split("|").mapNotNull { wordData ->
                val parts = wordData.split(":")
                if (parts.size == 3) {
                    WordTimestamp(
                        text = parts[0],
                        startTime = parts[1].toDoubleOrNull() ?: 0.0,
                        endTime = parts[2].toDoubleOrNull() ?: 0.0
                    )
                } else null
            }
        } catch (e: Exception) {
            null
        }
    }

    private fun parseLine(line: String, words: List<WordTimestamp>? = null): List<LyricsEntry>? {
        if (line.isEmpty()) {
            return null
        }
        val matchResult = LINE_REGEX.matchEntire(line.trim()) ?: return null
        val times = matchResult.groupValues[1]
        var text = matchResult.groupValues[3]
        val timeMatchResults = TIME_REGEX.findAll(times)

        val agentMatch = AGENT_REGEX.find(text)
        val agent = agentMatch?.groupValues?.get(1)
        if (agentMatch != null) {
            text = text.replaceFirst(AGENT_REGEX, "")
        }

        val isBackground = BACKGROUND_REGEX.containsMatchIn(text)
        if (isBackground) {
            text = text.replaceFirst(BACKGROUND_REGEX, "")
        }

        return timeMatchResults
            .map { timeMatchResult ->
                val min = timeMatchResult.groupValues[1].toLongOrNull() ?: 0L
                val sec = timeMatchResult.groupValues[2].toLongOrNull() ?: 0L
                val milString = timeMatchResult.groupValues[3]
                var mil = milString.toLongOrNull() ?: 0L
                if (milString.length == 2) {
                    mil *= 10
                }
                val time = min * DateUtils.MINUTE_IN_MILLIS + sec * DateUtils.SECOND_IN_MILLIS + mil
                LyricsEntry(time, text, words, agent = agent, isBackground = isBackground)
            }.toList()
    }

    fun findCurrentLineIndex(
        lines: List<LyricsEntry>,
        position: Long,
    ): Int {
        for (index in lines.indices) {
            if (lines[index].time >= position + 300L) {
                return index - 1
            }
        }
        return lines.lastIndex
    }

    private val INSTRUMENTAL_TITLE_REGEX = Regex(
        """(?i)(?:\(\s*instrumental(?:\s+version)?\s*\)|\[\s*instrumental(?:\s+version)?\s*]|-\s*instrumental\b|\binstrumental\s+version\b|\bkaraoke\s+version\b)""",
    )

    fun isInstrumentalTrackTitle(title: String): Boolean =
        INSTRUMENTAL_TITLE_REGEX.containsMatchIn(title)

    private val VALIDATION_STOP_WORDS = setOf(
        "the", "and", "for", "you", "your", "with", "from", "feat", "featuring",
        "mix", "remix", "version", "edit", "live", "official", "audio", "video",
        "lyric", "lyrics", "music", "song", "full", "remaster", "remastered",
    )
    private val LRC_TIME_SCAN_REGEX = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")
    private val TTML_END_SCAN_REGEX = Regex("(?:end|begin)=\"(?:(\\d{1,2}):)?(\\d{1,2}):(\\d{2}(?:\\.\\d{1,3})?)\"")

    private fun extractLastTimestampMs(lyrics: String): Pair<Int, Long> {
        var count = 0
        var maxMs = 0L
        LRC_TIME_SCAN_REGEX.findAll(lyrics).forEach { m ->
            val mins = m.groupValues[1].toLongOrNull() ?: return@forEach
            val secs = m.groupValues[2].toLongOrNull() ?: return@forEach
            val ms = mins * 60_000L + secs * 1_000L
            if (ms > maxMs) maxMs = ms
            count++
        }
        if (count == 0 && lyrics.contains("<tt", ignoreCase = true)) {
            TTML_END_SCAN_REGEX.findAll(lyrics).forEach { m ->
                val hrs = m.groupValues[1].toLongOrNull() ?: 0L
                val mins = m.groupValues[2].toLongOrNull() ?: return@forEach
                val secs = m.groupValues[3].toDoubleOrNull() ?: return@forEach
                val ms = hrs * 3_600_000L + mins * 60_000L + (secs * 1_000.0).toLong()
                if (ms > maxMs) maxMs = ms
                count++
            }
        }
        return count to maxMs
    }

    fun isValidLyrics(
        lyrics: String,
        expectedTitle: String,
        expectedArtist: String = "",
        expectedDurationSec: Int = 0,
    ): Boolean {
        val lower = lyrics.lowercase()
        if (lower.contains("lyrics not available") ||
            lower.contains("instrumental") ||
            lower.contains("pure music, please enjoy") ||
            lower.contains("no lyrics")
        ) {
            return false
        }

        val tiRegex = "\\[ti:(.+?)]".toRegex(RegexOption.IGNORE_CASE)
        val tiMatch = tiRegex.find(lyrics)
        if (tiMatch != null && expectedTitle.isNotBlank()) {
            val tiWords = tiMatch.groupValues[1]
                .lowercase()
                .replace(Regex("[^a-z0-9]"), " ")
                .split("\\s+".toRegex())
                .filter { it.length >= 3 && it !in VALIDATION_STOP_WORDS }
            val reqTitle = expectedTitle.lowercase().replace(Regex("[^a-z0-9]"), " ")
            if (tiWords.isNotEmpty() && tiWords.none { reqTitle.contains(it) }) {
                return false
            }
        }

        val arRegex = "\\[ar:(.+?)]".toRegex(RegexOption.IGNORE_CASE)
        val arMatch = arRegex.find(lyrics)
        if (arMatch != null && expectedArtist.isNotBlank()) {
            val arWords = arMatch.groupValues[1]
                .lowercase()
                .replace(Regex("[^a-z0-9]"), " ")
                .split("\\s+".toRegex())
                .filter { it.length >= 3 && it !in VALIDATION_STOP_WORDS }
            val reqArtist = expectedArtist.lowercase().replace(Regex("[^a-z0-9]"), " ")
            if (arWords.isNotEmpty() && arWords.none { reqArtist.contains(it) }) {
                return false
            }
        }

        // Cross-check last lyric timestamp against actual track duration (LRC & TTML).
        if (expectedDurationSec > 30) {
            val (tsCount, maxMs) = extractLastTimestampMs(lyrics)
            if (tsCount >= 4 && maxMs > 0L) {
                val expectedMs = expectedDurationSec * 1_000L
                if (maxMs > expectedMs + 20_000L) return false
                if (maxMs < (expectedMs * 0.35f).toLong()) return false
            }
        }
        return true
    }

    fun containsNonLatinLetters(text: String): Boolean {
        for (ch in text) {
            if (!ch.isLetter()) continue
            if (ch.code > 0x024F) return true
        }
        return false
    }

    fun hasJapaneseKana(text: String): Boolean =
        text.any { it in '\u3040'..'\u30FF' }

    data class RomanizationOptions(
        val allowJapanese: Boolean = true,
        val allowKorean: Boolean = true,
        val allowChinese: Boolean = true,
        val allowHindi: Boolean = true,
        val allowPunjabi: Boolean = true,
        val allowRussian: Boolean = true,
        val allowUkrainian: Boolean = true,
        val allowSerbian: Boolean = true,
        val allowBulgarian: Boolean = true,
        val allowBelarusian: Boolean = true,
        val allowKyrgyz: Boolean = true,
        val allowMacedonian: Boolean = true,
    )

    data class RomanizeSlot(
        val lineIndex: Int,
        val background: Boolean,
        val text: String,
    )

    data class RomanizedBatchResult(
        val mainLines: Map<Int, String>,
        val backings: Map<Int, String>,
        val sourceLanguage: String,
    )

    private data class CachedRomanization(
        val sourceLanguage: String,
        val texts: List<String>,
    )

    private data class Batch(
        val slots: List<RomanizeSlot>,
        val payload: String,
    )

    private data class BatchAnswer(
        val texts: List<String>,
        val sourceLanguage: String,
        val weight: Int,
    )

    private const val ROMANIZE_ENDPOINT = "https://translate.googleapis.com/translate_a/single"
    private const val CACHE_VERSION = 1
    private const val CACHE_DIR_NAME = "lyrics_romanization_v1"
    private const val MAX_CACHE_BYTES = 2L * 1024L * 1024L
    private const val MAX_BATCH_CHARS = 3_500
    private const val MAX_PARALLEL_REQUESTS = 2
    private val markerRegex = Regex("\\uE000[^\\uE000\\uE001]*[\\uE000\\uE001]")
    private val diskMutex = Mutex()

    @Volatile
    var romanizationCacheDir: File? = null

    var activeTranslationSongId by mutableStateOf<String?>(null)

    private val memory = object {
        private val entries = object : LinkedHashMap<String, CachedRomanization>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: Map.Entry<String, CachedRomanization>) = size > 12
        }

        @Synchronized
        fun get(key: String): CachedRomanization? = entries[key]

        @Synchronized
        fun put(key: String, value: CachedRomanization) {
            entries[key] = value
        }
    }

    internal fun splitMarked(body: String): List<String> = body.split(markerRegex).map(String::trim)

    internal fun buildBatchesForTest(texts: List<String>): List<String> =
        batches(texts.mapIndexed { idx, t -> RomanizeSlot(idx, false, t) }).map { it.payload }

    fun isLanguageAllowed(sourceLanguage: String, options: RomanizationOptions): Boolean {
        val base = sourceLanguage.lowercase().substringBefore('-').substringBefore('_')
        return when (base) {
            "ja" -> options.allowJapanese
            "ko" -> options.allowKorean
            "zh" -> options.allowChinese
            "hi" -> options.allowHindi
            "pa" -> options.allowPunjabi
            "ru" -> options.allowRussian
            "uk" -> options.allowUkrainian
            "sr" -> options.allowSerbian
            "bg" -> options.allowBulgarian
            "be" -> options.allowBelarusian
            "ky" -> options.allowKyrgyz
            "mk" -> options.allowMacedonian
            else -> true
        }
    }

    fun getCachedRomanizedLines(slots: List<RomanizeSlot>): RomanizedBatchResult? =
        getCachedBatch(slots, "romanize")

    fun getCachedTranslatedLines(slots: List<RomanizeSlot>, targetLanguage: String): RomanizedBatchResult? =
        getCachedBatch(slots, "translate:${targetLanguage.trim().ifBlank { "en" }}")

    private fun getCachedBatch(slots: List<RomanizeSlot>, modeKey: String): RomanizedBatchResult? {
        if (slots.isEmpty()) return null
        val key = cacheKey(slots, modeKey)
        val cached = memory.get(key) ?: return null
        if (cached.texts.size != slots.size) return null
        return buildResult(slots, cached.texts, cached.sourceLanguage)
    }

    suspend fun romanizeBatch(slots: List<RomanizeSlot>): RomanizedBatchResult? {
        if (slots.isEmpty() || slots.none { containsNonLatinLetters(it.text) }) return null
        return executeBatch(slots, modeKey = "romanize", targetLanguage = "en", dt = "rm", segmentIndex = 3)
    }

    suspend fun translateBatch(slots: List<RomanizeSlot>, targetLanguage: String): RomanizedBatchResult? {
        val target = targetLanguage.trim().ifBlank { "en" }
        if (slots.isEmpty()) return null
        return executeBatch(slots, modeKey = "translate:$target", targetLanguage = target, dt = "t", segmentIndex = 0)
    }

    fun isSameLanguage(sourceLanguage: String, targetLanguage: String): Boolean {
        val s = canonicalLang(sourceLanguage)
        val t = canonicalLang(targetLanguage)
        return s.isNotBlank() && s == t
    }

    private fun canonicalLang(tag: String): String {
        val base = tag.trim().lowercase().substringBefore('-').substringBefore('_')
        return when (base) {
            "iw" -> "he"
            "in" -> "id"
            else -> base
        }
    }

    private suspend fun executeBatch(
        slots: List<RomanizeSlot>,
        modeKey: String,
        targetLanguage: String,
        dt: String,
        segmentIndex: Int,
    ): RomanizedBatchResult? {
        val key = cacheKey(slots, modeKey)
        val cached = memory.get(key) ?: readCache(key)?.also { memory.put(key, it) }
        if (cached != null && cached.texts.size == slots.size) {
            return buildResult(slots, cached.texts, cached.sourceLanguage)
        }

        val batches = batches(slots)
        val answers = coroutineScope {
            batches.chunked(MAX_PARALLEL_REQUESTS).flatMap { group ->
                group.map { batch ->
                    async(Dispatchers.IO) { requestGoogleBatch(batch, targetLanguage, dt, segmentIndex) }
                }.awaitAll()
            }
        }
        if (answers.any { it == null }) return null
        val complete = answers.filterNotNull()
        val source = complete
            .groupBy { canonicalLang(it.sourceLanguage) }
            .maxByOrNull { (_, values) -> values.sumOf { it.weight } }
            ?.key
            .orEmpty()
        val transformed = complete.flatMap { it.texts }
        if (source.isBlank() || transformed.size != slots.size) return null
        if (dt == "rm" && slots.indices.all { i -> transformed[i].trim() == slots[i].text.trim() }) {
            return null
        }

        val entry = CachedRomanization(sourceLanguage = source, texts = transformed)
        memory.put(key, entry)
        writeCache(key, entry)
        return buildResult(slots, transformed, source)
    }

    suspend fun romanizeLineSmart(
        text: String,
        songHasJapaneseKana: Boolean = false,
        options: RomanizationOptions = RomanizationOptions(),
    ): String? {
        if (!containsNonLatinLetters(text)) return null
        val result = romanizeBatch(listOf(RomanizeSlot(0, false, text))) ?: return null
        if (!isLanguageAllowed(result.sourceLanguage, options)) return null
        return result.mainLines[0]?.takeIf { it.isNotBlank() && it != text }
    }

    private fun buildResult(
        slots: List<RomanizeSlot>,
        texts: List<String>,
        sourceLanguage: String,
    ): RomanizedBatchResult {
        val mains = HashMap<Int, String>(slots.size)
        val bgs = HashMap<Int, String>()
        slots.forEachIndexed { idx, slot ->
            val value = texts[idx]
            if (value.isNotBlank() && value != slot.text) {
                if (slot.background) {
                    bgs[slot.lineIndex] = value
                } else {
                    mains[slot.lineIndex] = value
                }
            }
        }
        return RomanizedBatchResult(mains, bgs, sourceLanguage)
    }

    private fun batches(slots: List<RomanizeSlot>): List<Batch> {
        val result = mutableListOf<Batch>()
        var current = mutableListOf<RomanizeSlot>()
        var length = 0

        fun flush() {
            if (current.isEmpty()) return
            result += Batch(current.toList(), payload(current))
            current = mutableListOf()
            length = 0
        }

        slots.forEach { slot ->
            val added = slot.text.length + if (current.isEmpty()) 0 else 8
            if (current.isNotEmpty() && length + added > MAX_BATCH_CHARS) flush()
            current += slot
            length += added
        }
        flush()
        return result
    }

    private fun payload(slots: List<RomanizeSlot>): String = buildString {
        slots.forEachIndexed { index, slot ->
            if (index > 0) append('\n').append(marker(index)).append('\n')
            append(slot.text)
        }
    }

    private fun marker(index: Int): String = "\uE000${index.toString().padStart(4, '0')}\uE001"

    private fun requestGoogleBatch(
        batch: Batch,
        targetLanguage: String,
        dt: String,
        segmentIndex: Int,
    ): BatchAnswer? {
        val conn = try {
            val form = buildString {
                append("client=").append(URLEncoder.encode("dict-chrome-ex", "UTF-8"))
                append("&sl=auto")
                append("&tl=").append(URLEncoder.encode(targetLanguage, "UTF-8"))
                append("&dt=").append(dt)
                append("&q=").append(URLEncoder.encode(batch.payload, "UTF-8"))
            }
            (URL(ROMANIZE_ENDPOINT).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5_000
                readTimeout = 12_000
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Mozilla/5.0")
                OutputStreamWriter(outputStream, Charsets.UTF_8).use { it.write(form) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            return null
        }

        return try {
            if (conn.responseCode != 200) return null
            val response = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val root = JSONArray(response)
            val segments = root.optJSONArray(0) ?: return null
            val body = buildString {
                for (i in 0 until segments.length()) {
                    val seg = segments.optJSONArray(i) ?: continue
                    val part = seg.optString(segmentIndex)
                    if (part.isNotEmpty() && part != "null") append(part)
                }
            }
            val source = root.optString(2).takeIf { it.isNotBlank() && it != "null" }.orEmpty()
            val parts = splitMarked(body)
            if (source.isBlank() || parts.size != batch.slots.size || parts.any { it.isBlank() }) {
                return null
            }
            BatchAnswer(parts, source, batch.payload.length)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun cacheKey(slots: List<RomanizeSlot>, modeKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("$modeKey:v$CACHE_VERSION".toByteArray())
        slots.forEach { slot ->
            digest.update(0)
            digest.update(slot.text.toByteArray())
        }
        return digest.digest().joinToString(separator = "") { "%02x".format(it) }
    }

    private suspend fun readCache(key: String): CachedRomanization? = withContext(Dispatchers.IO) {
        val dir = romanizationCacheDir?.let { File(it, CACHE_DIR_NAME) } ?: return@withContext null
        val file = File(dir, "$key.json.gz")
        if (!file.isFile) return@withContext null
        diskMutex.withLock {
            runCatching {
                val raw = GZIPInputStream(FileInputStream(file)).use { it.bufferedReader().readText() }
                val obj = JSONObject(raw)
                if (obj.optInt("v", 0) != CACHE_VERSION) {
                    file.delete()
                    return@runCatching null
                }
                val source = obj.optString("sl")
                val arr = obj.optJSONArray("t") ?: return@runCatching null
                val texts = List(arr.length()) { i -> arr.optString(i) }
                file.setLastModified(System.currentTimeMillis())
                CachedRomanization(source, texts)
            }.getOrNull()
        }
    }

    private suspend fun writeCache(key: String, entry: CachedRomanization) = withContext(Dispatchers.IO) {
        val base = romanizationCacheDir ?: return@withContext
        val dir = File(base, CACHE_DIR_NAME)
        diskMutex.withLock {
            runCatching {
                dir.mkdirs()
                val obj = JSONObject().apply {
                    put("v", CACHE_VERSION)
                    put("sl", entry.sourceLanguage)
                    put("t", JSONArray(entry.texts))
                }
                val target = File(dir, "$key.json.gz")
                val temp = File(dir, "$key.tmp")
                GZIPOutputStream(FileOutputStream(temp)).use { gzip ->
                    gzip.write(obj.toString().toByteArray())
                }
                if (!temp.renameTo(target)) {
                    temp.copyTo(target, overwrite = true)
                    temp.delete()
                }
                trimCache(dir)
            }
        }
    }

    private fun trimCache(dir: File) {
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(".json.gz") } ?: return
        var total = files.sumOf { it.length() }
        if (total <= MAX_CACHE_BYTES) return
        files.sortedBy { it.lastModified() }.forEach { file ->
            if (total <= MAX_CACHE_BYTES) return
            val size = file.length()
            if (file.delete()) total -= size
        }
    }
}
