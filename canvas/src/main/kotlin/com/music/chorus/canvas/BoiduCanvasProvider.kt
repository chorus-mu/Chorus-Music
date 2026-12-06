package pushkar.chorus.music.canvas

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
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Fetches Spotify Canvas MP4 loops and Apple Music animated artwork fallbacks
 * via the open-source artwork.boidu.dev API.
 */
object BoiduCanvasProvider {
    private const val BASE_URL = "https://artwork.boidu.dev"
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
                connectTimeoutMillis = 12_000
                requestTimeoutMillis = 20_000
                socketTimeoutMillis = 20_000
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
        val value: CanvasArtwork?,
        val expiresAtMs: Long,
    )

    private val cache = ConcurrentHashMap<String, CacheEntry>()

    @Serializable
    private data class BoiduCanvasResponse(
        val trackId: String? = null,
        val videoUrl: String? = null,
    )

    @Serializable
    private data class BoiduArtworkResponse(
        val name: String? = null,
        val artist: String? = null,
        val albumId: String? = null,
        val static: String? = null,
        val animated: String? = null,
        val animatedVertical: String? = null,
        val videoUrl: String? = null,
        val videoUrlVertical: String? = null,
    )

    suspend fun getSpotifyCanvas(
        song: String,
        artist: String,
        album: String? = null,
    ): CanvasArtwork? {
        val key = cacheKey("spotify", song, artist, album.orEmpty())
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }

        val result = runCatching {
            val response = client.get("$BASE_URL/canvas") {
                parameter("s", song)
                parameter("a", artist)
                if (!album.isNullOrBlank()) parameter("al", album)
            }
            if (response.status != HttpStatusCode.OK) return@runCatching null
            val body = response.body<BoiduCanvasResponse>()
            val url = body.videoUrl?.takeIf { it.isNotBlank() } ?: return@runCatching null
            CanvasArtwork(
                name = song,
                artist = artist,
                albumName = album,
                videoUrl = url,
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()

        cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        return result
    }

    suspend fun getAppleFallback(
        song: String,
        artist: String,
        album: String? = null,
    ): CanvasArtwork? {
        val key = cacheKey("apple_fb", song, artist, album.orEmpty())
        cache[key]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }?.let { return it.value }

        val result = runCatching {
            val response = client.get(BASE_URL) {
                parameter("s", song)
                parameter("a", artist)
                if (!album.isNullOrBlank()) parameter("al", album)
            }
            if (response.status != HttpStatusCode.OK) return@runCatching null
            val body = response.body<BoiduArtworkResponse>()
            val animatedUrl = body.animated?.takeIf { it.isNotBlank() }
                ?: body.animatedVertical?.takeIf { it.isNotBlank() }
            val videoUrl = body.videoUrl?.takeIf { it.isNotBlank() }
                ?: body.videoUrlVertical?.takeIf { it.isNotBlank() }
            if (animatedUrl == null && videoUrl == null) return@runCatching null

            CanvasArtwork(
                name = body.name ?: song,
                artist = body.artist ?: artist,
                albumId = body.albumId,
                albumName = album,
                static = body.static,
                animated = animatedUrl,
                videoUrl = videoUrl,
            )
        }.onFailure {
            if (it is CancellationException) throw it
        }.getOrNull()

        cache[key] = CacheEntry(result, System.currentTimeMillis() + CACHE_TTL_MS)
        return result
    }

    private fun cacheKey(prefix: String, vararg parts: String): String =
        "$prefix|" + parts.joinToString("|") { it.trim().lowercase(Locale.ROOT) }
}
