package pushkar.chorus.music.playback.queues

import androidx.media3.common.MediaItem
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.models.MediaMetadata

interface Queue {
    val preloadItem: MediaMetadata?

    suspend fun getInitialStatus(): Status

    fun hasNextPage(): Boolean

    suspend fun nextPage(): List<MediaItem>

    data class Status(
        val title: String?,
        val items: List<MediaItem>,
        val mediaItemIndex: Int,
        val position: Long = 0L,
    ) {
        fun filterExplicit(enabled: Boolean = true) =
            if (enabled) {
                remapAfterFilter(items.filterExplicit())
            } else {
                this
            }

        fun filterVideoSongs(disableVideos: Boolean = false) =
            if (disableVideos) {
                remapAfterFilter(items.filterVideoSongs(true))
            } else {
                this
            }

        private fun remapAfterFilter(filtered: List<MediaItem>): Status {
            val targetMediaId = items.getOrNull(mediaItemIndex)?.mediaId
            val mappedIndex = if (!targetMediaId.isNullOrEmpty()) {
                filtered.indexOfFirst { it.mediaId == targetMediaId }
            } else {
                -1
            }
            val safeMappedIndex = if (mappedIndex >= 0) {
                mappedIndex
            } else {
                mediaItemIndex.coerceIn(0, (filtered.size - 1).coerceAtLeast(0))
            }
            return copy(
                items = filtered,
                mediaItemIndex = safeMappedIndex,
            )
        }
    }
}

fun List<MediaItem>.filterExplicit(enabled: Boolean = true) =
    if (enabled) {
        filterNot {
            it.metadata?.explicit == true
        }
    } else {
        this
    }

fun List<MediaItem>.filterVideoSongs(disableVideos: Boolean = false) =
    if (disableVideos) {
        filterNot { it.metadata?.isVideoSong == true }
    } else {
        this
    }
