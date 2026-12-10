package pushkar.chorus.music.ui.utils

import androidx.navigation.NavController

fun NavController.navigateToArtist(artistId: String?) {
    if (artistId.isNullOrBlank()) return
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
    navigate(targetRoute) {
        launchSingleTop = true
    }
}

fun NavController.navigateToAlbum(albumId: String?) {
    if (albumId.isNullOrBlank()) return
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
    navigate(targetRoute) {
        launchSingleTop = true
    }
}
