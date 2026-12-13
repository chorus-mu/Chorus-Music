package pushkar.chorus.music.playback

/**
 * One item of the play queue, for display (D7c). Plain Kotlin, no Media3 and no app
 * `MediaMetadata`. Android builds it from the `MediaMetadata` each queue item carries.
 *
 * [index] is the item's position in the queue as the player reports it (the same order as
 * PlayerConnection.queueWindows), so it can be used with seek / move / remove later.
 */
data class QueueEntry(
    val index: Int,
    val id: String,
    val title: String,
    val artists: List<QueueEntryArtist>,
    val albumId: String?,
    val albumTitle: String?,
    val thumbnailUrl: String?,
    /** Length in seconds, null while unknown (the app stores -1 for that). */
    val durationSeconds: Int?,
    val explicit: Boolean,
    val isVideoSong: Boolean,
)

data class QueueEntryArtist(
    val id: String?,
    val name: String,
)
