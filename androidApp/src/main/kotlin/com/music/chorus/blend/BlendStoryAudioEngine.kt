package pushkar.chorus.music.blend

import android.content.Context
import android.net.ConnectivityManager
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
import pushkar.chorus.music.constants.AudioQuality
import pushkar.chorus.music.utils.YTPlayerUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dual-deck equal-power crossfade audio engine strictly scoped to `BlendStoryViewer`.
 * - Plays multiple tracks mapped to story slides (`BlendStoryCue`) with smooth 1000ms crossfades.
 * - Preloads the next cue on the idle deck while the current slide plays.
 * - Completely isolated from `MusicService`, the main queue, and MiniPlayer.
 */
class BlendStoryAudioEngine(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun buildDeck(): ExoPlayer = ExoPlayer.Builder(appContext)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(),
            /* handleAudioFocus = */ false,
        )
        .build()

    private val deckA = buildDeck()
    private val deckB = buildDeck()
    private var activeDeck: ExoPlayer = deckA
    private var standbyDeck: ExoPlayer = deckB

    private val resolvedUrlCache = LinkedHashMap<String, Pair<String, Long>>()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeTrackId = MutableStateFlow<String?>(null)
    val activeTrackId: StateFlow<String?> = _activeTrackId.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private var switchJob: Job? = null
    private var crossfadeJob: Job? = null
    private var preloadJob: Job? = null

    init {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = deckA.isPlaying || deckB.isPlaying
            }
        }
        deckA.addListener(listener)
        deckB.addListener(listener)
    }

    fun playCue(cue: BlendStoryCue, nextCue: BlendStoryCue? = null) {
        if (cue.trackId.isBlank()) return
        if (_activeTrackId.value == cue.trackId && (activeDeck.isPlaying || _isLoading.value)) {
            if (nextCue != null && nextCue.trackId != cue.trackId) {
                preload(nextCue)
            }
            return
        }
        switchJob?.cancel()
        _activeTrackId.value = cue.trackId
        _isLoading.value = true

        switchJob = scope.launch {
            val resolved = resolveStream(cue.trackId, cue.startOffsetMs)
            if (resolved == null) {
                _isLoading.value = false
                return@launch
            }
            val (url, offsetMs) = resolved
            val outgoing = activeDeck
            val incoming = standbyDeck

            incoming.stop()
            incoming.clearMediaItems()
            incoming.setMediaItem(MediaItem.fromUri(url))
            incoming.volume = 0f
            incoming.prepare()
            if (offsetMs > 0L) incoming.seekTo(offsetMs)
            incoming.playWhenReady = true
            incoming.play()

            activeDeck = incoming
            standbyDeck = outgoing
            _isLoading.value = false

            crossfade(outgoing = outgoing, incoming = incoming, durationMs = CROSSFADE_MS)

            if (nextCue != null && nextCue.trackId != cue.trackId) {
                preload(nextCue)
            }
        }
    }

    fun preload(cue: BlendStoryCue) {
        if (cue.trackId.isBlank() || resolvedUrlCache.containsKey(cue.trackId)) return
        preloadJob?.cancel()
        preloadJob = scope.launch {
            resolveStream(cue.trackId, cue.startOffsetMs)
        }
    }

    fun setMuted(muted: Boolean) {
        _isMuted.value = muted
        crossfadeJob?.cancel()
        activeDeck.volume = if (muted) 0f else TARGET_VOLUME
        standbyDeck.volume = 0f
    }

    fun pause() {
        activeDeck.playWhenReady = false
        activeDeck.pause()
        standbyDeck.playWhenReady = false
        standbyDeck.pause()
    }

    fun resume() {
        if (_activeTrackId.value != null && activeDeck.playbackState != Player.STATE_IDLE) {
            activeDeck.playWhenReady = true
            activeDeck.play()
        }
    }

    fun stop() {
        switchJob?.cancel()
        crossfadeJob?.cancel()
        preloadJob?.cancel()
        _activeTrackId.value = null
        _isLoading.value = false
        deckA.stop()
        deckA.clearMediaItems()
        deckB.stop()
        deckB.clearMediaItems()
    }

    fun release() {
        stop()
        deckA.release()
        deckB.release()
        scope.cancel()
    }

    private suspend fun resolveStream(trackId: String, desiredOffsetMs: Long): Pair<String, Long>? {
        resolvedUrlCache[trackId]?.let { return it }
        val resolved = withContext(Dispatchers.IO) {
            runCatching {
                YTPlayerUtils.playerResponseForPlayback(
                    videoId = trackId,
                    playlistId = null,
                    audioQuality = AudioQuality.LOW,
                    connectivityManager = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager,
                ).getOrNull()
            }.getOrNull()
        }
        val url = resolved?.streamUrl?.takeIf { it.isNotBlank() } ?: return null
        val durationSec = resolved.videoDetails?.lengthSeconds?.toLongOrNull() ?: 0L
        val safeOffset = if (durationSec > 60L) desiredOffsetMs.coerceAtMost((durationSec - 25L) * 1000L) else 0L
        val pair = url to safeOffset
        resolvedUrlCache[trackId] = pair
        return pair
    }

    private fun crossfade(outgoing: ExoPlayer, incoming: ExoPlayer, durationMs: Long) {
        crossfadeJob?.cancel()
        crossfadeJob = scope.launch {
            val steps = 18
            val stepMs = (durationMs / steps).coerceAtLeast(16L)
            val outgoingStart = outgoing.volume.coerceIn(0f, TARGET_VOLUME)
            for (i in 1..steps) {
                val t = i.toFloat() / steps.toFloat()
                if (_isMuted.value) {
                    outgoing.volume = 0f
                    incoming.volume = 0f
                } else {
                    // Equal-power crossfade curve
                    val angle = t * (PI / 2.0)
                    outgoing.volume = (outgoingStart * cos(angle)).toFloat()
                    incoming.volume = (TARGET_VOLUME * sin(angle)).toFloat()
                }
                delay(stepMs)
            }
            outgoing.volume = 0f
            outgoing.stop()
            outgoing.clearMediaItems()
            incoming.volume = if (_isMuted.value) 0f else TARGET_VOLUME
        }
    }

    companion object {
        private const val TARGET_VOLUME = 0.85f
        private const val CROSSFADE_MS = 1_000L
    }
}
