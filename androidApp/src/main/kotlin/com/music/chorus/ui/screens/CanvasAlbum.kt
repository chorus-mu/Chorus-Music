package pushkar.chorus.music.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import pushkar.chorus.music.canvas.CanvasArtwork
import pushkar.chorus.music.ui.player.CanvasArtworkPlaybackCache
import pushkar.chorus.music.ui.player.CanvasArtworkResolver

@Composable
fun rememberAlbumCanvas(
    albumTitle: String?,
    artistName: String?,
    firstSongTitle: String? = null,
): CanvasArtwork? {
    val cacheKey = remember(albumTitle, artistName) {
        if (!albumTitle.isNullOrBlank() && !artistName.isNullOrBlank()) {
            "album|$albumTitle|$artistName"
        } else {
            null
        }
    }

    var canvasArtwork by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { CanvasArtworkPlaybackCache.get(it) })
    }

    val storefront = remember { CanvasArtworkResolver.defaultStorefront() }

    LaunchedEffect(albumTitle, artistName, firstSongTitle) {
        if (canvasArtwork != null || cacheKey == null) return@LaunchedEffect
        if (albumTitle.isNullOrBlank() || artistName.isNullOrBlank()) {
            canvasArtwork = null
            return@LaunchedEffect
        }

        val resolved = CanvasArtworkResolver.resolveAlbumCanvas(
            albumTitle = albumTitle,
            artistName = artistName,
            firstSongTitle = firstSongTitle,
            storefront = storefront,
        )
        if (resolved != null) {
            canvasArtwork = resolved
        }
    }

    return canvasArtwork
}
