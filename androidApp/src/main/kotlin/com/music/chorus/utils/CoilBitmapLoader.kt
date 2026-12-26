package pushkar.chorus.music.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.guava.future
import pushkar.chorus.music.playback.OfflineBundleManager
import timber.log.Timber

class CoilBitmapLoader(
    private val context: Context,
    private val scope: CoroutineScope,
) : BitmapLoader {

    override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val bitmap = BitmapFactory.decodeByteArray(data, 0, data.size)
                ?: throw IllegalStateException("Failed to decode bitmap data")
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
                ?: throw IllegalStateException("Failed to copy decoded bitmap")
        }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> =
        scope.future(Dispatchers.IO) {
            val rawUri = uri.toString()

            // 1. Offline-first: check pinned offline artwork file before Coil or network.
            OfflineBundleManager.resolveOfflineArtworkByUrl(rawUri)?.let { localFile ->
                runCatching {
                    BitmapFactory.decodeFile(localFile.absolutePath)
                        ?.let { bmp -> bmp.copy(Bitmap.Config.ARGB_8888, false) ?: bmp }
                }.getOrNull()?.let { return@future it }
            }

            // 2. Normal Coil fetch (memory/disk/network).
            val request = ImageRequest.Builder(context)
                .data(rawUri)
                .size(1080)
                .allowHardware(false)
                .build()

            var result = context.imageLoader.execute(request)

            // 3. Offline disk-cache fallback when network request fails.
            if (result is ErrorResult) {
                val cacheRequest = request.newBuilder()
                    .networkCachePolicy(CachePolicy.READ_ONLY)
                    .build()
                result = context.imageLoader.execute(cacheRequest)
            }

            if (result is SuccessResult) {
                val bitmap = result.image.toBitmap()
                return@future bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: bitmap
            }

            // 4. Local content:// embedded artwork fallback.
            if (uri.scheme == "content") {
                runCatching {
                    android.media.MediaMetadataRetriever().use { mmr ->
                        mmr.setDataSource(context, uri)
                        mmr.embeddedPicture?.let { bytes ->
                            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                ?.copy(Bitmap.Config.ARGB_8888, false)
                        }
                    }
                }.getOrNull()?.let { return@future it }
            }

            Timber.tag("CoilBitmapLoader").w("Failed to load artwork bitmap for %s", uri)
            throw IllegalStateException("Failed to load artwork bitmap for $uri")
        }
}
