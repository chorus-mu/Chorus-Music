package pushkar.chorus.music.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.guava.asListenableFuture
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.withTimeoutOrNull
import pushkar.chorus.music.playback.OfflineBundleManager
import timber.log.Timber
import java.util.concurrent.ConcurrentHashMap

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {

    private companion object {
        const val MAX_CACHE_BYTES = 16 * 1024 * 1024 // 16 MB notification artwork cache
        const val REQUEST_TIMEOUT_MS = 6_000L
        const val ARTWORK_SIZE_PX = 512
    }

    private val memoryCache = object : LruCache<String, Bitmap>(MAX_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val inFlight = ConcurrentHashMap<String, Deferred<Bitmap>>()

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
        val decoded = BitmapFactory.decodeByteArray(data, 0, data.size)
            ?: return Futures.immediateFailedFuture(IllegalStateException("Failed to decode bitmap data"))
        val safe = decoded.squared().copyIfNeeded()
        return Futures.immediateFuture(safe)
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        val rawUri = uri.toString()
        memoryCache.get(rawUri)?.let { cached ->
            if (!cached.isRecycled) {
                return Futures.immediateFuture(cached.copyIfNeeded())
            }
            memoryCache.remove(rawUri)
        }

        val existing = inFlight[rawUri]
        if (existing != null && existing.isActive) {
            return existing.asListenableFuture()
        }

        val deferred = scope.async(Dispatchers.IO) {
            try {
                val loaded = fetchBitmap(uri, rawUri)
                val finalBmp = loaded.squared().copyIfNeeded()
                memoryCache.put(rawUri, finalBmp)
                finalBmp
            } finally {
                inFlight.remove(rawUri)
            }
        }
        inFlight[rawUri] = deferred
        return deferred.asListenableFuture()
    }

    private suspend fun fetchBitmap(uri: Uri, rawUri: String): Bitmap {
        // 1. Offline-first: check pinned offline artwork file before Coil or network.
        OfflineBundleManager.resolveOfflineArtworkByUrl(rawUri)?.let { localFile ->
            runCatching {
                BitmapFactory.decodeFile(localFile.absolutePath)
            }.getOrNull()?.let { return it }
        }

        // 2. Normal Coil fetch with 6s timeout so hung requests never stall notification updates.
        val request = ImageRequest.Builder(context)
            .data(rawUri)
            .size(ARTWORK_SIZE_PX)
            .allowHardware(false)
            .build()

        var result = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
            context.imageLoader.execute(request)
        }

        // 3. Offline disk-cache fallback when network request fails or times out.
        if (result == null || result is ErrorResult) {
            val cacheRequest = request.newBuilder()
                .networkCachePolicy(CachePolicy.READ_ONLY)
                .build()
            result = withTimeoutOrNull(REQUEST_TIMEOUT_MS) {
                context.imageLoader.execute(cacheRequest)
            }
        }

        if (result is SuccessResult) {
            return result.image.toBitmap()
        }

        // 4. Local content:// embedded artwork fallback.
        if (uri.scheme == "content") {
            runCatching {
                android.media.MediaMetadataRetriever().use { mmr ->
                    mmr.setDataSource(context, uri)
                    mmr.embeddedPicture?.let { bytes ->
                        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    }
                }
            }.getOrNull()?.let { return it }
        }

        Timber.tag("CoilBitmapLoader").w("Failed to load artwork bitmap for %s", uri)
        throw IllegalStateException("Failed to load artwork bitmap for $uri")
    }

    private fun Bitmap.squared(): Bitmap {
        val side = minOf(width, height)
        if (side <= 0 || width == height) return this
        val x = (width - side) / 2
        val y = (height - side) / 2
        return Bitmap.createBitmap(this, x, y, side, side)
    }

    private fun Bitmap.copyIfNeeded(): Bitmap {
        if (isRecycled) return this
        if (config == Bitmap.Config.ARGB_8888 && !isMutable) return this
        return copy(Bitmap.Config.ARGB_8888, false) ?: this
    }
}
