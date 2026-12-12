package pushkar.chorus.music.playback

import com.music.innertube.models.SongItem
import kotlinx.coroutines.flow.StateFlow

enum class PlayerRepeatMode { OFF, ONE, ALL }
enum class PlaybackStatus { IDLE, BUFFERING, READY, ENDED }


interface PlayerController {
    val isPlaying: StateFlow<Boolean>
    val isEffectivelyPlaying: StateFlow<Boolean>
    val playbackStatus: StateFlow<PlaybackStatus>
    val repeatMode: StateFlow<PlayerRepeatMode>
    val shuffleEnabled: StateFlow<Boolean>
    val canSkipNext: StateFlow<Boolean>
    val canSkipPrevious: StateFlow<Boolean>
    val queueTitle: StateFlow<String?>

    val currentIndex: StateFlow<Int>

    val currentMediaId: StateFlow<String?>
    val isMuted: StateFlow<Boolean>

    fun currentPositionMs(): Long
    fun durationMs(): Long?

    fun play()
    fun pause()
    fun togglePlayPause()
    fun seekTo(positionMs: Long)
    fun seekToNext()
    fun seekToPrevious()
    fun setRepeatMode(mode: PlayerRepeatMode)
    fun setShuffleEnabled(enabled: Boolean)
    fun setMuted(muted: Boolean)
    fun toggleMute()

    fun playYouTubeSong(song: SongItem)
}
