package pushkar.chorus.music.playback

data class QueueEntry(
    val index: Int,
    val id: String,
    val title: String,
    val artists: List<QueueEntryArtist>,
    val albumId: String?,
    val albumTitle: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Int?,
    val explicit: Boolean,
    val isVideoSong: Boolean,
)

data class QueueEntryArtist(
    val id: String?,
    val name: String,
)
