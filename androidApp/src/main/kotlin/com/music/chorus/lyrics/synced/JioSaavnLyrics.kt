package pushkar.chorus.music.lyrics.synced

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

/**
 * Fetches plain-text lyrics from JioSaavn's public search & lyrics API.
 * Upgraded to word-by-word TTML automatically via [PlainTextToTtmlConverter].
 */
object JioSaavnLyrics {

    private const val API_URL = "https://www.jiosaavn.com/api.php"
    private val json by lazy { Json { ignoreUnknownKeys = true; isLenient = true } }

    private val httpClient by lazy {
        providerHttpClient.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    suspend fun lyrics(title: String, artist: String): String? = withContext(Dispatchers.IO) {
        if (title.isBlank()) return@withContext null
        val query = listOf(title, artist).filter { it.isNotBlank() }.joinToString(" ")
        val searchUrl = API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("__call", "search.getResults")
            .addQueryParameter("q", query)
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .addQueryParameter("n", "5")
            .build()
            .toString()

        val searchBody = httpGet(searchUrl) ?: return@withContext null
        val lyricsId = runCatching {
            val results = json.parseToJsonElement(searchBody).jsonObject["results"]?.jsonArray
                ?: return@runCatching null
            results.firstOrNull { elem ->
                val obj = elem.jsonObject
                obj["has_lyrics"]?.jsonPrimitive?.contentOrNull == "true" &&
                    !obj["id"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
            }?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return@withContext null

        val lyricsUrl = API_URL.toHttpUrl().newBuilder()
            .addQueryParameter("__call", "lyrics.getLyrics")
            .addQueryParameter("lyrics_id", lyricsId)
            .addQueryParameter("_format", "json")
            .addQueryParameter("_marker", "0")
            .build()
            .toString()

        val lyricsBody = httpGet(lyricsUrl) ?: return@withContext null
        val rawHtml = runCatching {
            json.parseToJsonElement(lyricsBody).jsonObject["lyrics"]?.jsonPrimitive?.contentOrNull
        }.getOrNull() ?: return@withContext null

        cleanHtmlLyrics(rawHtml)
    }

    internal fun cleanHtmlLyrics(rawHtml: String): String? {
        if (rawHtml.isBlank()) return null
        val withNewlines = rawHtml
            .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        val text = Jsoup.parse(withNewlines).wholeText()
            .replace("\r\n", "\n")
            .lines()
            .joinToString("\n") { it.trim() }
            .trim()
        return text.takeIf { it.isNotBlank() }
    }

    private fun httpGet(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/141.0.0.0 Safari/537.36")
            .build()
        httpClient.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) null else resp.body.string()
        }
    }.getOrNull()
}
