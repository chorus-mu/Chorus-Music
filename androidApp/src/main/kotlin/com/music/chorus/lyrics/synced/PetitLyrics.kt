package pushkar.chorus.music.lyrics.synced

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.Request
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Fetches word-by-word synced (<wsy>) and plain-text lyrics from PetitLyrics.
 */
object PetitLyrics {

    private const val ENDPOINT = "https://p1.petitlyrics.com/api/GetPetitLyricsData.php"
    private const val CLIENT_APP_ID = "p1110417"

    private val httpClient by lazy {
        providerHttpClient.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private fun newDocumentBuilder() = DocumentBuilderFactory.newInstance().apply {
        val _ = runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        val _ = runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
        val _ = runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        isExpandEntityReferences = false
    }.newDocumentBuilder()

    suspend fun lyrics(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        // Try word/character-synced XML first (lyricsType=3).
        val wsyXml = fetchDecoded(title, artist, lyricsType = "3")
        if (!wsyXml.isNullOrBlank()) {
            val formatted = parseWsyToChorusLyrics(wsyXml)
            if (!formatted.isNullOrBlank()) return@withContext formatted
        }
        // Fall back to plain text (lyricsType=1), which PlainTextToTtmlConverter upgrades.
        val plain = fetchDecoded(title, artist, lyricsType = "1")
        plain?.takeIf { it.isNotBlank() }?.replace("\r\n", "\n")?.trim()
    }

    private fun fetchDecoded(title: String, artist: String, lyricsType: String): String? = runCatching {
        val body = FormBody.Builder()
            .add("key_title", title)
            .add("key_artist", artist)
            .add("lyricsType", lyricsType)
            .add("terminalType", "10")
            .add("clientAppId", CLIENT_APP_ID)
            .build()
        val request = Request.Builder()
            .url(ENDPOINT)
            .post(body)
            .header("User-Agent", "Dalvik/2.1.0 (Linux; U; Android 14)")
            .build()
        val xml = httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) return@runCatching null
            resp.body.string()
        }
        val b64 = extractFirstLyricsDataBase64(xml) ?: return@runCatching null
        String(Base64.getDecoder().decode(b64.trim()), Charsets.UTF_8)
    }.getOrNull()

    private fun extractFirstLyricsDataBase64(xml: String): String? = runCatching {
        val doc = newDocumentBuilder().parse(InputSource(StringReader(xml)))
        val nodes = doc.getElementsByTagName("lyricsData")
        for (i in 0 until nodes.length) {
            val text = nodes.item(i)?.textContent
            if (!text.isNullOrBlank()) return@runCatching text
        }
        null
    }.getOrNull()

    internal fun parseWsyToChorusLyrics(wsyXml: String): String? {
        if (!wsyXml.contains("<wsy", ignoreCase = true)) return null
        val doc = runCatching { newDocumentBuilder().parse(InputSource(StringReader(wsyXml))) }.getOrNull()
            ?: return null

        val out = StringBuilder()
        val lineNodes = doc.getElementsByTagName("line")
        for (i in 0 until lineNodes.length) {
            val lineElem = lineNodes.item(i) as? Element ?: continue
            val currentLineText = lineElem.getElementsByTagName("linestring").item(0)?.textContent.orEmpty()
            if (currentLineText.isBlank()) continue

            val wordNodes = lineElem.getElementsByTagName("word")
            val charWords = mutableListOf<Triple<Long, Long, String>>()
            for (j in 0 until wordNodes.length) {
                val wordElem = wordNodes.item(j) as? Element ?: continue
                val startMs = wordElem.getElementsByTagName("starttime").item(0)?.textContent?.trim()?.toLongOrNull() ?: -1L
                val endMs = wordElem.getElementsByTagName("endtime").item(0)?.textContent?.trim()?.toLongOrNull() ?: -1L
                val wordStr = wordElem.getElementsByTagName("wordstring").item(0)?.textContent.orEmpty()
                if (startMs >= 0L && endMs > startMs && wordStr.isNotEmpty()) {
                    charWords += Triple(startMs, endMs, wordStr)
                }
            }

            if (charWords.isNotEmpty()) {
                val grouped = groupCharsIntoWords(charWords)
                if (grouped.isNotEmpty()) {
                    val lineStartMs = grouped.first().first
                    out.append(formatLrcStamp(lineStartMs)).append(currentLineText.trim()).append('\n')
                    out.append('<')
                    grouped.forEachIndexed { idx, (s, e, tok) ->
                        if (idx > 0) out.append('|')
                        val cleanTok = tok.replace(":", "").replace("|", "").replace("<", "").replace(">", "")
                        out.append(cleanTok).append(':')
                            .append(String.format(Locale.US, "%.3f", s / 1000.0)).append(':')
                            .append(String.format(Locale.US, "%.3f", e / 1000.0))
                    }
                    out.append(">\n")
                }
            }
        }
        return out.toString().trim().takeIf { it.isNotBlank() }
    }

    private fun groupCharsIntoWords(chars: List<Triple<Long, Long, String>>): List<Triple<Long, Long, String>> {
        val words = mutableListOf<Triple<Long, Long, String>>()
        var accText = StringBuilder()
        var accStart = -1L
        var accEnd = -1L

        fun flush() {
            if (accText.isNotEmpty() && accStart >= 0L && accEnd > accStart) {
                words += Triple(accStart, accEnd, accText.toString())
            }
            accText = StringBuilder()
            accStart = -1L
            accEnd = -1L
        }

        for ((s, e, ch) in chars) {
            if (ch.isBlank()) {
                flush()
            } else {
                if (accStart < 0L) accStart = s
                accEnd = maxOf(accEnd, e)
                accText.append(ch)
            }
        }
        flush()
        return words
    }

    private fun formatLrcStamp(ms: Long): String {
        val clamped = ms.coerceAtLeast(0L)
        val minutes = clamped / 60_000L
        val seconds = (clamped % 60_000L) / 1000L
        val centis = (clamped % 1000L) / 10L
        return String.format(Locale.US, "[%02d:%02d.%02d]", minutes, seconds, centis)
    }
}
