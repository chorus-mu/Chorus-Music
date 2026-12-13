package pushkar.chorus.music.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.models.MediaMetadata
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.db.entities.AlbumWithSongs
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.playback.queues.LocalAlbumRadio
import pushkar.chorus.music.playback.queues.YouTubeAlbumRadio
import pushkar.chorus.music.playback.queues.YouTubePlaylistQueue
import pushkar.chorus.music.playback.queues.YouTubeQueue
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn


class PlayerConnectionController(
    private val connection: PlayerConnection,
) : PlayerController {
    override val isPlaying: StateFlow<Boolean> = connection.isPlaying
    override val isEffectivelyPlaying: StateFlow<Boolean> = connection.isEffectivelyPlaying

    override val playbackStatus: StateFlow<PlaybackStatus> by lazy {
        connection.playbackState
            .map { it.toPlaybackStatus() }
            .stateIn(connection.scope, SharingStarted.Eagerly, connection.playbackState.value.toPlaybackStatus())
    }

    override val repeatMode: StateFlow<PlayerRepeatMode> by lazy {
        connection.repeatMode
            .map { it.toPlayerRepeatMode() }
            .stateIn(connection.scope, SharingStarted.Eagerly, connection.repeatMode.value.toPlayerRepeatMode())
    }

    override val shuffleEnabled: StateFlow<Boolean> = connection.shuffleModeEnabled
    override val canSkipNext: StateFlow<Boolean> = connection.canSkipNext
    override val canSkipPrevious: StateFlow<Boolean> = connection.canSkipPrevious
    override val queueTitle: StateFlow<String?> = connection.queueTitle
    override val currentIndex: StateFlow<Int> = connection.currentMediaItemIndex

    override val currentMediaId: StateFlow<String?> by lazy {
        connection.mediaMetadata
            .map { it?.id }
            .stateIn(connection.scope, SharingStarted.Eagerly, connection.mediaMetadata.value?.id)
    }

    // D7c: built from PlayerConnection.queueWindows and the MediaMetadata each item carries
    // (the same `mediaItem.metadata` the queue screen reads). Lazy like the other converted flows.
    override val queue: StateFlow<List<QueueEntry>> by lazy {
        connection.queueWindows
            .map { it.toQueueEntries() }
            .stateIn(connection.scope, SharingStarted.Eagerly, connection.queueWindows.value.toQueueEntries())
    }

    override val isMuted: StateFlow<Boolean> = connection.isMuted

    override fun currentPositionMs(): Long = connection.player.currentPosition

    override fun durationMs(): Long? = connection.player.duration.takeIf { it != C.TIME_UNSET }

    override fun play() = connection.play()

    override fun pause() = connection.pause()

    override fun togglePlayPause() = connection.togglePlayPause()

    override fun seekTo(positionMs: Long) = connection.seekTo(positionMs)

    override fun seekToNext() = connection.seekToNext()

    override fun seekToPrevious() = connection.seekToPrevious()

    override fun setRepeatMode(mode: PlayerRepeatMode) {
        connection.player.repeatMode = mode.toMedia3()
    }

    override fun setShuffleEnabled(enabled: Boolean) {
        connection.player.shuffleModeEnabled = enabled
    }

    override fun setMuted(muted: Boolean) = connection.setMuted(muted)

    override fun toggleMute() = connection.toggleMute()

    override fun playYouTubeSong(song: SongItem) =
        connection.playQueue(
            YouTubeQueue(
                WatchEndpoint(videoId = song.id),
                song.toMediaMetadata(),
            )
        )

    override fun playSongs(songs: List<Song>, startIndex: Int, title: String?, positionMs: Long) =
        connection.playQueue(
            ListQueue(
                title = title,
                items = songs.map { it.toMediaItem() },
                startIndex = startIndex,
                position = positionMs,
            )
        )

    override fun playAlbumRadio(album: AlbumWithSongs, startIndex: Int) =
        connection.playQueue(LocalAlbumRadio(album, startIndex))

    override fun playYouTubeAlbum(playlistId: String) =
        connection.playQueue(YouTubeAlbumRadio(playlistId))

    override fun playYouTubePlaylist(
        playlistId: String,
        title: String?,
        initialSongs: List<SongItem>,
        continuation: String?,
        startIndex: Int,
    ) = connection.playQueue(
        YouTubePlaylistQueue(
            playlistId = playlistId,
            playlistTitle = title,
            initialSongs = initialSongs,
            initialContinuation = continuation,
            startIndex = startIndex,
        )
    )

    override fun playNext(song: Song) = connection.playNext(song.toMediaItem())

    override fun playNextSongs(songs: List<Song>) = connection.playNext(songs.map { it.toMediaItem() })

    override fun addToQueue(song: Song) = connection.addToQueue(song.toMediaItem())

    override fun addSongsToQueue(songs: List<Song>) = connection.addToQueue(songs.map { it.toMediaItem() })

    override fun playNextYouTube(song: SongItem) = connection.playNext(song.toMediaItem())

    override fun playNextYouTubeSongs(songs: List<SongItem>) = connection.playNext(songs.map { it.toMediaItem() })

    override fun addYouTubeToQueue(song: SongItem) = connection.addToQueue(song.toMediaItem())

    override fun addYouTubeSongsToQueue(songs: List<SongItem>) = connection.addToQueue(songs.map { it.toMediaItem() })
}

internal fun List<Timeline.Window>.toQueueEntries(): List<QueueEntry> =
    mapIndexedNotNull { index, window -> window.mediaItem.metadata?.toQueueEntry(index) }

internal fun MediaMetadata.toQueueEntry(index: Int): QueueEntry =
    QueueEntry(
        index = index,
        id = id,
        title = title,
        artists = artists.map { QueueEntryArtist(id = it.id, name = it.name) },
        albumId = album?.id,
        albumTitle = album?.title,
        thumbnailUrl = thumbnailUrl,
        durationSeconds = duration.takeIf { it >= 0 },
        explicit = explicit,
        isVideoSong = isVideoSong,
    )

internal fun Int.toPlaybackStatus(): PlaybackStatus =
    when (this) {
        Player.STATE_BUFFERING -> PlaybackStatus.BUFFERING
        Player.STATE_READY -> PlaybackStatus.READY
        Player.STATE_ENDED -> PlaybackStatus.ENDED
        else -> PlaybackStatus.IDLE
    }

internal fun Int.toPlayerRepeatMode(): PlayerRepeatMode =
    when (this) {
        Player.REPEAT_MODE_ONE -> PlayerRepeatMode.ONE
        Player.REPEAT_MODE_ALL -> PlayerRepeatMode.ALL
        else -> PlayerRepeatMode.OFF
    }

internal fun PlayerRepeatMode.toMedia3(): Int =
    when (this) {
        PlayerRepeatMode.OFF -> Player.REPEAT_MODE_OFF
        PlayerRepeatMode.ONE -> Player.REPEAT_MODE_ONE
        PlayerRepeatMode.ALL -> Player.REPEAT_MODE_ALL
    }
