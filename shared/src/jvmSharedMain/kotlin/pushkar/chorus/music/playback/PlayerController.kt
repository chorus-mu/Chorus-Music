package pushkar.chorus.music.playback

import com.music.innertube.models.SongItem
import kotlinx.coroutines.flow.StateFlow
import pushkar.chorus.music.db.entities.AlbumWithSongs
import pushkar.chorus.music.db.entities.Song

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

    val queue: StateFlow<List<QueueEntry>>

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

    /** Plays [songs] as a list queue starting at [startIndex] (`ListQueue`). */
    fun playSongs(songs: List<Song>, startIndex: Int = 0, title: String? = null, positionMs: Long = 0L)

    /** Radio from a library album (`LocalAlbumRadio`). */
    fun playAlbumRadio(album: AlbumWithSongs, startIndex: Int = 0)

    /** Radio from a YouTube album playlist id (`YouTubeAlbumRadio`). */
    fun playYouTubeAlbum(playlistId: String)

    /** A YouTube playlist, continuing past [initialSongs] with [continuation] (`YouTubePlaylistQueue`). */
    fun playYouTubePlaylist(
        playlistId: String,
        title: String?,
        initialSongs: List<SongItem>,
        continuation: String?,
        startIndex: Int = 0,
    )

    fun playNext(song: Song)
    fun playNextSongs(songs: List<Song>)
    fun addToQueue(song: Song)
    fun addSongsToQueue(songs: List<Song>)

    fun playNextYouTube(song: SongItem)
    fun playNextYouTubeSongs(songs: List<SongItem>)
    fun addYouTubeToQueue(song: SongItem)
    fun addYouTubeSongsToQueue(songs: List<SongItem>)
}
