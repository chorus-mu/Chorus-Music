package pushkar.chorus.music.utils

class SyncUtilsLibrarySync(
    private val syncUtils: SyncUtils,
) : LibrarySync {
    override fun syncSavedPlaylists() = syncUtils.syncSavedPlaylists()

    override fun syncLikedSongs() = syncUtils.syncLikedSongs()

    override fun syncUploadedSongs() = syncUtils.syncUploadedSongs()

    override suspend fun syncLikedSongsSuspend() = syncUtils.syncLikedSongsSuspend()

    override suspend fun syncUploadedSongsSuspend() = syncUtils.syncUploadedSongsSuspend()

    override fun syncLibrarySongs() = syncUtils.syncLibrarySongs()

    override fun syncArtistsSubscriptions() = syncUtils.syncArtistsSubscriptions()

    override fun syncLikedAlbums() = syncUtils.syncLikedAlbums()

    override fun tryAutoSync() = syncUtils.tryAutoSync()

    override suspend fun performFullSyncSuspend() = syncUtils.performFullSyncSuspend()
}
