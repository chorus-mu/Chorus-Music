package pushkar.chorus.music.utils

interface LibrarySync {
    fun syncSavedPlaylists()

    fun syncLikedSongs()

    fun syncUploadedSongs()

    suspend fun syncLikedSongsSuspend()

    suspend fun syncUploadedSongsSuspend()

    fun syncLibrarySongs()

    fun syncArtistsSubscriptions()

    fun syncLikedAlbums()

    fun tryAutoSync()

    suspend fun performFullSyncSuspend()
}
