package pushkar.chorus.music.playback

import androidx.media3.common.C
import androidx.media3.common.Player
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.models.toMediaMetadata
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
}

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
