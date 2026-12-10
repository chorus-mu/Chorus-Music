package pushkar.chorus.music.utils

import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.R

private val embeddedArtworkCache = LruCache<String, ImageBitmap>(48)

/**
 * Loads embedded artwork for a local MediaStore/content audio URI off the main thread,
 * caching decoded bitmaps to avoid repeated I/O while scrolling offline lists.
 */
@Composable
fun rememberEmbeddedAudioArtwork(
    audioUriString: String?,
    enabled: Boolean,
): ImageBitmap? {
    val context = LocalContext.current
    val uriKey = remember(audioUriString, enabled) {
        if (enabled && !audioUriString.isNullOrBlank() && audioUriString.startsWith("content://")) {
            audioUriString
        } else {
            null
        }
    }
    var bitmap by remember(uriKey) {
        mutableStateOf(uriKey?.let(embeddedArtworkCache::get))
    }

    LaunchedEffect(uriKey) {
        val target = uriKey ?: return@LaunchedEffect
        embeddedArtworkCache.get(target)?.let { cached ->
            bitmap = cached
            return@LaunchedEffect
        }
        val decoded = withContext(Dispatchers.IO) {
            try {
                val uri = Uri.parse(target)
                val viaResolver = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    runCatching {
                        context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
                    }.getOrNull()
                } else {
                    null
                }
                val finalBmp = viaResolver ?: extractEmbeddedRetrieverBitmap(context, uri)
                finalBmp?.asImageBitmap()
            } catch (_: Exception) {
                null
            }
        }
        if (decoded != null) {
            embeddedArtworkCache.put(target, decoded)
            bitmap = decoded
        }
    }

    return bitmap
}

private fun extractEmbeddedRetrieverBitmap(
    context: android.content.Context,
    uri: Uri,
): android.graphics.Bitmap? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        val picture = retriever.embeddedPicture ?: return null
        BitmapFactory.decodeByteArray(picture, 0, picture.size)
    } catch (_: Exception) {
        null
    } finally {
        try {
            retriever.release()
        } catch (_: Exception) {
        }
    }
}

@Composable
fun OfflineArtworkPlaceholder(
    shape: Shape,
    modifier: Modifier = Modifier,
    iconRes: Int = R.drawable.music_note,
    iconSize: Dp = 24.dp,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier.size(iconSize),
        )
    }
}
