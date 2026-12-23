package pushkar.chorus.music.blend

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.utils.YTPlayerUtils

/**
 * Lightweight, disposable audio preview controller strictly scoped to the Chorus Blend Story page.
 * Plays preview snippets in the background WITHOUT touching `MusicService`, the main queue, or MiniPlayer.
 */
class BlendStoryPreviewPlayer(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ false,
        )
        .build()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeTrackId = MutableStateFlow<String?>(null)
    val activeTrackId: StateFlow<String?> = _activeTrackId.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private var loadJob: Job? = null
    private var fadeJob: Job? = null

    init {
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    _isPlaying.value = isPlaying
                }
            },
        )
    }

    fun playPreview(trackId: String, startOffsetMs: Long? = null) {
        if (trackId.isBlank()) return
        if (_activeTrackId.value == trackId && (player.isPlaying || _isLoading.value)) {
            return
        }
        loadJob?.cancel()
        fadeJob?.cancel()
        _activeTrackId.value = trackId
        _isLoading.value = true

        loadJob = scope.launch {
            val resolved = withContext(Dispatchers.IO) {
                runCatching {
                    YTPlayerUtils.playerResponseForPlayback(
                        videoId = trackId,
                        playlistId = null,
                        audioQuality = pushkar.chorus.music.constants.AudioQuality.LOW,
                        connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager,
                    ).getOrNull()
                }.getOrNull()
            }
            val url = resolved?.streamUrl?.takeIf { it.isNotBlank() }
            if (url == null) {
                _isLoading.value = false
                return@launch
            }
            val durationSec = resolved.videoDetails?.lengthSeconds?.toLongOrNull() ?: 0L
            val offsetMs = startOffsetMs ?: if (durationSec > 90L) 25_000L else 0L

            player.stop()
            player.clearMediaItems()
            player.setMediaItem(MediaItem.fromUri(url))
            player.volume = if (_isMuted.value) 0f else 0.05f
            player.prepare()
            if (offsetMs > 0L) player.seekTo(offsetMs)
            player.playWhenReady = true
            player.play()
            _isLoading.value = false

            if (!_isMuted.value) {
                fadeTo(targetVolume = 0.85f, durationMs = 450L)
            }
        }
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        fadeJob?.cancel()
        player.volume = if (muted) 0f else 0.85f
    }

    fun pause() {
        player.playWhenReady = false
        player.pause()
    }

    fun resume() {
        if (_activeTrackId.value != null && player.playbackState != Player.STATE_IDLE) {
            player.playWhenReady = true
            player.play()
        }
    }

    fun stop() {
        loadJob?.cancel()
        fadeJob?.cancel()
        _activeTrackId.value = null
        _isLoading.value = false
        player.stop()
        player.clearMediaItems()
    }

    fun release() {
        stop()
        player.release()
        scope.cancel()
    }

    private fun fadeTo(targetVolume: Float, durationMs: Long) {
        fadeJob?.cancel()
        fadeJob = scope.launch {
            val steps = 10
            val stepMs = (durationMs / steps).coerceAtLeast(16L)
            val start = player.volume
            for (i in 1..steps) {
                if (_isMuted.value) {
                    player.volume = 0f
                    return@launch
                }
                val t = i.toFloat() / steps.toFloat()
                player.volume = start + (targetVolume - start) * t
                delay(stepMs)
            }
        }
    }
}
