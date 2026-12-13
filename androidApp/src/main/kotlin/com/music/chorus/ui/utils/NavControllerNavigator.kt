package pushkar.chorus.music.ui.utils

import androidx.navigation.NavController
import pushkar.chorus.music.navigation.AppNavigator
import java.net.URLEncoder

/**
 * Android implementation of the shared [AppNavigator] (D8a). Adds no behavior: it calls the
 * existing helpers and builds the same route strings the call sites build today, including
 * the `artist/{id}/items?browseId=..?params=..` form and `search/` with
 * `URLEncoder.encode(query, "UTF-8")` (the encoding 4 of the 6 search call sites use).
 * Not used anywhere yet; screens switch to it when they move to :shared (D9).
 */
class NavControllerNavigator(
    private val navController: NavController,
) : AppNavigator {
    override fun openAlbum(albumId: String?) = navController.navigateToAlbum(albumId)

    override fun openArtist(artistId: String?) = navController.navigateToArtist(artistId)

    override fun openArtistSongs(artistId: String) = navController.navigate("artist/$artistId/songs")

    override fun openArtistAlbums(artistId: String) = navController.navigate("artist/$artistId/albums")

    override fun openArtistItems(artistId: String, browseId: String?, params: String?) =
        navController.navigate("artist/$artistId/items?browseId=$browseId?params=$params")

    override fun openOnlinePlaylist(playlistId: String) = navController.navigate("online_playlist/$playlistId")

    override fun openLocalPlaylist(playlistId: String) = navController.navigate("local_playlist/$playlistId")

    override fun openBrowse(browseId: String) = navController.navigate("browse/$browseId")

    override fun openYouTubeBrowse(browseId: String?, params: String?) =
        navController.navigate("youtube_browse/$browseId?params=$params")

    override fun openSearch(query: String) =
        navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}")

    override fun openSettings(page: String?) =
        navController.navigate(if (page == null) "settings" else "settings/$page")

    override fun navigate(route: String) = navController.navigate(route)

    override fun back() {
        navController.navigateUp()
    }

    override fun backToMain() = navController.backToMain()
}
