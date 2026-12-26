package pushkar.chorus.music.ui.theme

import android.content.Context
import android.util.LruCache
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.request.crossfade
import coil3.toBitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Single source of truth for album-art color extraction across MainActivity, Lockscreen,
 * Player, MiniPlayer, and AlbumGradient. Deduplicates in-flight decodes and pre-samples
 * upcoming queue artwork so track transitions recolor on frame 0.
 */
object AlbumThemeRepository {
    private const val CACHE_SIZE = 512
    private const val DECODE_SIZE = 128

    private val cache = LruCache<String, CoverPalette>(CACHE_SIZE)
    private val inFlightMutex = Mutex()
    private val inFlight = mutableMapOf<String, CompletableDeferred<CoverPalette>>()
    private val prefetchScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun getCached(url: String?): CoverPalette? {
        if (url.isNullOrBlank()) return null
        return cache.get(url)
    }

    suspend fun getPalette(context: Context, url: String?): CoverPalette {
        if (url.isNullOrBlank()) return CoverPalette()
        cache.get(url)?.let { return it }

        val (deferred, isOwner) = inFlightMutex.withLock {
            cache.get(url)?.let { return it }
            val existing = inFlight[url]
            if (existing != null) {
                existing to false
            } else {
                CompletableDeferred<CoverPalette>().also { inFlight[url] = it } to true
            }
        }

        if (!isOwner) {
            return deferred.await()
        }

        return try {
            val palette = extractUncached(context.applicationContext, url)
            cache.put(url, palette)
            deferred.complete(palette)
            palette
        } catch (ce: CancellationException) {
            deferred.cancel(ce)
            throw ce
        } catch (_: Throwable) {
            val fallback = CoverPalette()
            deferred.complete(fallback)
            fallback
        } finally {
            withContext(NonCancellable) {
                inFlightMutex.withLock {
                    if (inFlight[url] === deferred) {
                        inFlight.remove(url)
                    }
                }
            }
        }
    }

    fun prefetch(context: Context, url: String?) {
        if (url.isNullOrBlank() || cache.get(url) != null) return
        val appContext = context.applicationContext
        prefetchScope.launch {
            val _ = runCatching { getPalette(appContext, url) }
        }
    }

    private suspend fun extractUncached(context: Context, url: String): CoverPalette {
        val result = withContext(Dispatchers.IO) {
            context.imageLoader.execute(
                ImageRequest.Builder(context)
                    .data(url)
                    .size(DECODE_SIZE, DECODE_SIZE)
                    .allowHardware(false)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .crossfade(false)
                    .build()
            )
        }
        val bitmap = result.image?.toBitmap() ?: return CoverPalette()
        return withContext(Dispatchers.Default) {
            ArtworkPaletteExtractor.extract(bitmap)
        }
    }
}
