package pushkar.chorus.music.motionart

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cache.HttpCache
import io.ktor.client.plugins.compression.ContentEncoding
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Stream-only fallback provider for Apple Music animated album artwork (.m3u8 HLS)
 * via the open-source https://artwork.m8tec.top REST API (no auth, no permanent downloads).
 */
object M8tecMotionArtProvider {
    private const val BASE_URL = "https://artwork.m8tec.top"
    private const val CACHE_TTL_MS = 1000L * 60 * 60 * 24

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
    }

    private val client by lazy {
        HttpClient(OkHttp) {
            install(ContentNegotiation) { json(json) }
            install(HttpTimeout) {
                connectTimeoutMillis = 10_000
                requestTimeoutMillis = 15_000
                socketTimeoutMillis = 15_000
            }
            install(ContentEncoding) {
                gzip()
                deflate()
            }
            install(HttpCache)
            expectSuccess = false
        }
    }

    private data class CacheEntry(
        val value: MotionArt?,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    @Serializable
    private data class M8tecArtworkResponse(
        val url: String? = null,
        @SerialName("url_tall") val urlTall: String? = null,
        val artist: String? = null,
        val album: String? = null,
    )

    suspend fun getByAlbumArtist(
        album: String,
        artist: String,
    ): MotionArt? {
        val cleanAlbum = album.trim()
        val cleanArtist = artist.trim()
        if (cleanAlbum.isBlank() || cleanArtist.isBlank()) return null

        val key = "${cleanArtist.lowercase(Locale.ROOT)}|${cleanAlbum.lowercase(Locale.ROOT)}"
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }

        val result = runCatching {
            val response = client.get("$BASE_URL/api/v1/artwork/search") {
                parameter("artist", cleanArtist)
                parameter("album", cleanAlbum)
            }
            if (response.status != HttpStatusCode.OK) return@runCatching null
            val body = response.body<M8tecArtworkResponse>()
            val squareUrl = body.url?.takeIf { it.isNotBlank() }
            val tallUrl = body.urlTall?.takeIf { it.isNotBlank() }
            if (squareUrl == null && tallUrl == null) return@runCatching null
            val primaryUrl = squareUrl ?: tallUrl
            MotionArt(
                artist = body.artist ?: cleanArtist,
                albumName = body.album ?: cleanAlbum,
                animated = primaryUrl,
                videoUrl = tallUrl?.takeIf { it != primaryUrl },
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()

        cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        return result
    }
}
