package pushkar.chorus.music.navigation

interface AppNavigator {
    /** Album page. Blank or null ids are ignored (as the Android helper does). */
    fun openAlbum(albumId: String?)

    /** Artist page. Blank or null ids are ignored (as the Android helper does). */
    fun openArtist(artistId: String?)

    fun openArtistSongs(artistId: String)
    fun openArtistAlbums(artistId: String)
    fun openArtistItems(artistId: String, browseId: String?, params: String?)

    fun openOnlinePlaylist(playlistId: String)
    fun openLocalPlaylist(playlistId: String)

    fun openBrowse(browseId: String)
    fun openYouTubeBrowse(browseId: String?, params: String?)

    /** Search results for [query]; the implementation encodes it for the route. */
    fun openSearch(query: String)

    /** Settings home when [page] is null, else that page (e.g. "appearance", "content/romanization"). */
    fun openSettings(page: String? = null)

    /** Any other destination by its route string, while routes are still strings. */
    fun navigate(route: String)

    /** Up one screen. */
    fun back()

    /** Back to the last main tab (Home if none). */
    fun backToMain()
}
