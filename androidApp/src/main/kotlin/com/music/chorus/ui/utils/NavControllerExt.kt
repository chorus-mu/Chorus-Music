package pushkar.chorus.music.ui.utils

import androidx.navigation.NavController
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem

fun NavController.navigateToArtist(
    artistId: String?,
    title: String? = null,
    subtitle: String? = null,
    thumbnailUrl: String? = null,
) {
    if (artistId.isNullOrBlank()) return
    if (!title.isNullOrBlank() || !thumbnailUrl.isNullOrBlank()) {
        PageHeroSeedStore.record(
            id = artistId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
        )
    }
    val currentEntry = currentBackStackEntry
    if (
        currentEntry?.destination?.route == "artist/{artistId}" &&
        currentEntry.arguments?.getString("artistId") == artistId
    ) {
        return
    }
    val targetRoute = "artist/$artistId"
    if (popBackStack(targetRoute, inclusive = false)) {
        return
    }
    navigate(targetRoute)
}

fun NavController.navigateToArtist(artist: ArtistItem) = navigateToArtist(
    artistId = artist.id,
    title = artist.title,
    subtitle = null,
    thumbnailUrl = artist.thumbnail,
)

fun NavController.navigateToAlbum(
    albumId: String?,
    title: String? = null,
    subtitle: String? = null,
    thumbnailUrl: String? = null,
) {
    if (albumId.isNullOrBlank()) return
    if (!title.isNullOrBlank() || !thumbnailUrl.isNullOrBlank()) {
        PageHeroSeedStore.record(
            id = albumId,
            title = title,
            subtitle = subtitle,
            thumbnailUrl = thumbnailUrl,
        )
    }
    val currentEntry = currentBackStackEntry
    if (
        currentEntry?.destination?.route == "album/{albumId}" &&
        currentEntry.arguments?.getString("albumId") == albumId
    ) {
        return
    }
    val targetRoute = "album/$albumId"
    if (popBackStack(targetRoute, inclusive = false)) {
        return
    }
    navigate(targetRoute)
}

fun NavController.navigateToAlbum(album: AlbumItem) = navigateToAlbum(
    albumId = album.browseId,
    title = album.title,
    subtitle = album.artists?.joinToString(", ") { it.name },
    thumbnailUrl = album.thumbnail,
)

fun NavController.navigateToOnlinePlaylist(playlist: PlaylistItem) {
    val playlistId = playlist.id.removePrefix("VL")
    if (playlistId.isBlank()) return
    PageHeroSeedStore.record(
        id = playlistId,
        title = playlist.title,
        subtitle = playlist.author?.name,
        thumbnailUrl = playlist.thumbnail,
    )
    navigate("online_playlist/$playlistId")
}
