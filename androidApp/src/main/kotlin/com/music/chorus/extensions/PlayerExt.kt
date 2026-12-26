package pushkar.chorus.music.extensions

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import pushkar.chorus.music.models.MediaMetadata
import java.util.ArrayDeque

fun Player.togglePlayPause() {
    if (!playWhenReady && playbackState == Player.STATE_IDLE) {
        prepare()
    }
    playWhenReady = !playWhenReady
}

fun Player.toggleRepeatMode() {
    repeatMode =
        when (repeatMode) {
            REPEAT_MODE_OFF -> REPEAT_MODE_ALL
            REPEAT_MODE_ALL -> REPEAT_MODE_ONE
            REPEAT_MODE_ONE -> REPEAT_MODE_OFF
            else -> throw IllegalStateException()
        }
}

fun Player.getQueueWindows(): List<Timeline.Window> {
    val timeline = currentTimeline
    if (timeline.isEmpty) {
        return emptyList()
    }
    val currentMediaItemIndex: Int = currentMediaItemIndex
    if (currentMediaItemIndex == C.INDEX_UNSET || currentMediaItemIndex < 0 || currentMediaItemIndex >= timeline.windowCount) {
        return emptyList()
    }

    val queue = ArrayDeque<Timeline.Window>()
    val queueSize = timeline.windowCount

    queue.add(timeline.getWindow(currentMediaItemIndex, Timeline.Window()))

    var firstMediaItemIndex = currentMediaItemIndex
    var lastMediaItemIndex = currentMediaItemIndex
    val shuffleModeEnabled = shuffleModeEnabled
    while ((firstMediaItemIndex != C.INDEX_UNSET || lastMediaItemIndex != C.INDEX_UNSET) && queue.size < queueSize) {
        if (lastMediaItemIndex != C.INDEX_UNSET) {
            lastMediaItemIndex =
                timeline.getNextWindowIndex(lastMediaItemIndex, REPEAT_MODE_OFF, shuffleModeEnabled)
            if (lastMediaItemIndex != C.INDEX_UNSET) {
                queue.add(timeline.getWindow(lastMediaItemIndex, Timeline.Window()))
            }
        }
        if (firstMediaItemIndex != C.INDEX_UNSET && queue.size < queueSize) {
            firstMediaItemIndex = timeline.getPreviousWindowIndex(
                firstMediaItemIndex,
                REPEAT_MODE_OFF,
                shuffleModeEnabled
            )
            if (firstMediaItemIndex != C.INDEX_UNSET) {
                queue.addFirst(timeline.getWindow(firstMediaItemIndex, Timeline.Window()))
            }
        }
    }
    return queue.toList()
}

fun Player.getCurrentQueueIndex(): Int {
    if (currentTimeline.isEmpty) {
        return -1
    }
    var currentMediaItemIndex = currentMediaItemIndex
    if (currentMediaItemIndex == C.INDEX_UNSET || currentMediaItemIndex < 0 || currentMediaItemIndex >= currentTimeline.windowCount) {
        return -1
    }

    var index = 0
    while (currentMediaItemIndex != C.INDEX_UNSET) {
        currentMediaItemIndex = currentTimeline.getPreviousWindowIndex(
            currentMediaItemIndex,
            REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (currentMediaItemIndex != C.INDEX_UNSET) {
            index++
        }
    }
    return index
}

fun MediaItem.resolvedMetadata(): MediaMetadata? {
    val tagged = metadata
    val mm = mediaMetadata
    val fallbackArtistText = mm.artist?.toString()?.takeIf { it.isNotBlank() }
        ?: mm.subtitle?.toString()?.takeIf { it.isNotBlank() }
        ?: mm.albumArtist?.toString()?.takeIf { it.isNotBlank() }
    val fallbackArtists = fallbackArtistText
        ?.split(Regex("\\s*,\\s*"))
        ?.map { it.trim() }
        ?.filter { it.isNotBlank() }
        ?.distinct()
        ?.map { MediaMetadata.Artist(id = null, name = it) }
        .orEmpty()

    if (tagged != null) {
        return if (tagged.artists.any { it.name.isNotBlank() } || fallbackArtists.isEmpty()) {
            tagged
        } else {
            tagged.copy(artists = fallbackArtists)
        }
    }

    val title = (mm.title ?: mm.displayTitle)?.toString()?.takeIf { it.isNotBlank() } ?: return null
    val albumTitle = mm.albumTitle?.toString()?.takeIf { it.isNotBlank() }
    return MediaMetadata(
        id = mediaId,
        title = title,
        artists = fallbackArtists,
        duration = -1,
        thumbnailUrl = mm.artworkUri?.toString(),
        album = albumTitle?.let { MediaMetadata.Album(id = "", title = it) },
    )
}

val Player.currentMetadata: MediaMetadata?
    get() = currentMediaItem?.resolvedMetadata()

val Player.mediaItems: List<MediaItem>
    get() =
        object : AbstractList<MediaItem>() {
            override val size: Int
                get() = mediaItemCount

            override fun get(index: Int): MediaItem = getMediaItemAt(index)
        }

fun Player.findNextMediaItemById(mediaId: String): MediaItem? {
    val start = currentMediaItemIndex.coerceAtLeast(0)
    for (i in start until mediaItemCount) {
        val item = getMediaItemAt(i)
        if (item.mediaId == mediaId) {
            return item
        }
    }
    return null
}

fun Player.setOffloadEnabled(enabled: Boolean) {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setAudioOffloadPreferences(
            TrackSelectionParameters.AudioOffloadPreferences
                .Builder()
                .setAudioOffloadMode(
                    if (enabled) {
                        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                    } else {
                        TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_DISABLED
                    }
                )
                .build()
        ).build()
}
