@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.content.Context
import android.view.TextureView
import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.music.innertube.SharedHttpClient
import com.music.innertube.YouTube
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.playback.ChunkingDataSourceFactory
import pushkar.chorus.music.playback.CounterpartPositionMap
import pushkar.chorus.music.utils.YTPlayerUtils
import pushkar.chorus.music.utils.isLocalMediaId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

data class MusicVideoQualityUi(
    val heights: List<Int> = emptyList(),
    val held: Int? = null,
    val activeHeight: Int? = null,
)

internal enum class DriftAction { IGNORE, NUDGE, SEEK }

internal fun classifyVideoDrift(driftMs: Long): DriftAction {
    val absDrift = abs(driftMs)
    return when {
        absDrift <= 18L -> DriftAction.IGNORE
        absDrift > 350L -> DriftAction.SEEK
        else -> DriftAction.NUDGE
    }
}

internal fun videoQualityLabel(height: Int): String = when {
    height >= 2160 -> "4K"
    height >= 1440 -> "2K"
    height >= 1080 -> "FullHD"
    height >= 720 -> "HD"
    else -> "${height}p"
}

@OptIn(UnstableApi::class)
object MusicVideoEngine {

    private const val SYNC_EVERY_MS = 250L
    private const val FAST_SYNC_EVERY_MS = 100L
    private const val FAST_SYNC_WINDOW_MS = 2_000L
    private const val PRE_REVEAL_DRIFT_MS = 200L
    private const val SEEK_COOLDOWN_MS = 1_500L
    private const val RELEASE_GRACE_MS = 4_000L
    private const val STANDBY_GRACE_MS = 15_000L
    private const val DEFAULT_MAX_HEIGHT = 480
    private const val STREAM_TTL_MS = 60 * 60 * 1000L
    private const val CHUNK_BYTES = 1L * 1024 * 1024

    private val scope = MainScope()

    private class SurfaceSlot(val view: TextureView, val priority: Int)
    private val surfaces = ArrayList<SurfaceSlot>()

    private var controller: Player? = null
    private var videoPlayer: ExoPlayer? = null
    private var loadedId: String? = null
    private var loadJob: Job? = null
    private var syncJob: Job? = null
    private var releaseJob: Job? = null
    private var standbyJob: Job? = null
    private var standbyMode = false
    private var lastSeekAt = 0L
    private var fastSyncUntil = 0L
    private var preRevealRetried = false
    private var enabled = true

    private val _subtitlesEnabled = MutableStateFlow(false)
    val subtitlesEnabled: StateFlow<Boolean> = _subtitlesEnabled.asStateFlow()

    private val _manualVideoIds = MutableStateFlow<Set<String>>(emptySet())
    val manualVideoIds: StateFlow<Set<String>> = _manualVideoIds.asStateFlow()

    private val _manualAudioIds = MutableStateFlow<Set<String>>(emptySet())
    val manualAudioIds: StateFlow<Set<String>> = _manualAudioIds.asStateFlow()

    private val streams = ConcurrentHashMap<String, Triple<YTPlayerUtils.VideoStream, Int, Long>>()
    private val videoIdOverrides = ConcurrentHashMap<String, String>()
    private val positionMaps = ConcurrentHashMap<String, CounterpartPositionMap>()
    private val noPicture: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val stepDown: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val refusedClients = ConcurrentHashMap<String, MutableSet<String>>()
    private var loadedClient: String? = null
    private var loadedCap = DEFAULT_MAX_HEIGHT

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _shownVideoId = MutableStateFlow<String?>(null)
    val shownVideoId: StateFlow<String?> = _shownVideoId.asStateFlow()

    private val _aspect = MutableStateFlow(16f / 9f)
    val aspect: StateFlow<Float> = _aspect.asStateFlow()

    private val _quality = MutableStateFlow(MusicVideoQualityUi())
    val quality: StateFlow<MusicVideoQualityUi> = _quality.asStateFlow()

    private val _frameOn = MutableStateFlow<TextureView?>(null)
    val frameOn: StateFlow<TextureView?> = _frameOn.asStateFlow()

    private val _hasVideo = MutableStateFlow(false)
    val hasVideo: StateFlow<Boolean> = _hasVideo.asStateFlow()

    private val controllerListener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
        override fun onIsPlayingChanged(isPlaying: Boolean) = sync()
        override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) = sync()
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            lastSeekAt = 0L
            sync()
        }
    }

    private val videoListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            if (standbyMode) return
            val id = loadedId ?: return
            val exo = videoPlayer
            if (exo != null && !preRevealRetried) {
                val drift = abs(liveTargetPositionMs(id) - exo.currentPosition.coerceAtLeast(0L))
                if (drift > PRE_REVEAL_DRIFT_MS) {
                    // Catch up silently while alpha is still 0f so the first visible frame is locked.
                    preRevealRetried = true
                    val target = liveTargetPositionMs(id)
                    lastSeekAt = System.currentTimeMillis()
                    fastSyncUntil = lastSeekAt + FAST_SYNC_WINDOW_MS
                    exo.seekTo(target)
                    return
                }
            }
            preRevealRetried = false
            _frameOn.value = topSurface()
            _shownVideoId.value = id
            _hasVideo.value = true
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && !standbyMode) {
                sync()
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            val width = videoSize.width * videoSize.pixelWidthHeightRatio
            if (width > 0f && videoSize.height > 0) {
                _aspect.value = width / videoSize.height
                _quality.value = _quality.value.copy(activeHeight = videoSize.height)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            val id = loadedId ?: return
            val streamId = videoIdOverrides[id] ?: id
            streams.remove(streamId)
            val client = loadedClient
            if (client != null) {
                val tried = refusedClients.getOrPut(streamId) { ConcurrentHashMap.newKeySet() }
                if (tried.add(client) && tried.size <= 3) {
                    load(id)
                    return
                }
            }
            if (loadedCap > DEFAULT_MAX_HEIGHT && stepDown.add(id)) {
                load(id)
                return
            }
            noPicture += id
            _isFullscreen.value = false
            unload()
        }
    }

    private fun topSurface(): TextureView? =
        surfaces.lastOrNull { slot -> surfaces.none { it.priority > slot.priority } }?.view

    fun setEnabled(isEnabled: Boolean) {
        if (enabled == isEnabled) return
        enabled = isEnabled
        refresh()
    }

    fun setFullscreen(fullscreen: Boolean) {
        _isFullscreen.value = fullscreen
    }

    fun setSubtitlesEnabled(enabled: Boolean) {
        _subtitlesEnabled.value = enabled
    }

    fun toggleSubtitles() {
        _subtitlesEnabled.value = !_subtitlesEnabled.value
    }

    fun setPositionMap(audioId: String, map: CounterpartPositionMap) {
        if (map.segments.isNotEmpty()) {
            positionMaps[audioId] = map
        }
    }

    private fun liveTargetPositionMs(audioId: String?): Long {
        val rawPos = controller?.currentPosition?.coerceAtLeast(0L) ?: 0L
        val map = audioId?.let { positionMaps[it] } ?: return rawPos
        return map.mapPosition(rawPos)
    }

    fun resolvedVideoId(audioId: String): String = videoIdOverrides[audioId] ?: audioId

    fun allowVideo(audioId: String, targetVideoId: String? = null) {
        if (!targetVideoId.isNullOrBlank() && targetVideoId != audioId) {
            videoIdOverrides[audioId] = targetVideoId
        }
        noPicture.remove(audioId)
        _manualAudioIds.value = _manualAudioIds.value - audioId
        _manualVideoIds.value = _manualVideoIds.value + audioId
        standbyJob?.cancel()
        standbyJob = null
        if (standbyMode && loadedId == audioId && videoPlayer != null) {
            standbyMode = false
            preRevealRetried = false
            val target = liveTargetPositionMs(audioId)
            val exo = videoPlayer!!
            lastSeekAt = System.currentTimeMillis()
            fastSyncUntil = lastSeekAt + FAST_SYNC_WINDOW_MS
            exo.seekTo(target)
            exo.playWhenReady = controller?.isPlaying == true
            startSync()
            return
        }
        standbyMode = false
        refresh()
    }

    fun disallowVideo(audioId: String) {
        _manualVideoIds.value = _manualVideoIds.value - audioId
        _manualAudioIds.value = _manualAudioIds.value + audioId
        _isFullscreen.value = false
        if (_shownVideoId.value == audioId || loadedId == audioId) {
            _hasVideo.value = false
            _frameOn.value = null
            // Keep the muted video player paused in warm standby briefly so rapid
            // Video -> Audio -> Video round-trips resume instantaneously with zero audio cut.
            standbyMode = true
            syncJob?.cancel()
            syncJob = null
            videoPlayer?.playWhenReady = false
            standbyJob?.cancel()
            standbyJob = scope.launch {
                delay(STANDBY_GRACE_MS)
                if (standbyMode && loadedId == audioId) {
                    standbyMode = false
                    unload()
                }
            }
            return
        }
        refresh()
    }

    suspend fun prewarmVideoStream(videoId: String): Boolean {
        val cap = _quality.value.held ?: DEFAULT_MAX_HEIGHT
        val cached = streams[videoId]?.takeIf {
            it.second == cap && (System.currentTimeMillis() - it.third) < STREAM_TTL_MS
        }?.first
        if (cached != null) return true
        val stream = withContext(Dispatchers.IO) {
            YTPlayerUtils.resolveVideoStream(
                videoId = videoId,
                maxHeight = cap,
                skipClients = refusedClients[videoId]?.toSet().orEmpty()
            )
        } ?: return false
        streams[videoId] = Triple(stream, cap, System.currentTimeMillis())
        return true
    }

    fun isVideoAllowed(videoId: String?): Boolean {
        if (videoId.isNullOrBlank() || videoId.isLocalMediaId()) return false
        if (videoId in _manualAudioIds.value) return false
        return enabled || videoId in _manualVideoIds.value
    }

    fun attach(player: Player?) {
        if (controller === player) return
        controller?.removeListener(controllerListener)
        controller = player
        player?.addListener(controllerListener)
        refresh()
    }

    fun setQuality(height: Int?) {
        _quality.value = _quality.value.copy(held = height)
        val id = loadedId ?: return
        streams.remove(id)
        load(id)
    }

    internal fun claim(view: TextureView, priority: Int): () -> Unit {
        releaseJob?.cancel()
        releaseJob = null
        surfaces.removeAll { it.view === view }
        surfaces += SurfaceSlot(view, priority)
        val exo = ensurePlayer(view.context.applicationContext)
        if (topSurface() === view) {
            if (_frameOn.value !== view) {
                _frameOn.value = if (exo.playbackState == Player.STATE_READY && exo.isPlaying) view else null
            }
            exo.setVideoTextureView(view)
            repaint()
        }
        refresh()
        return release@{
            val wasTop = topSurface() === view
            surfaces.removeAll { it.view === view }
            if (_frameOn.value === view) _frameOn.value = null
            if (!wasTop) return@release
            val next = topSurface()
            if (next != null) {
                _frameOn.value = if (exo.playbackState == Player.STATE_READY && exo.isPlaying) next else null
                exo.setVideoTextureView(next)
                repaint()
            } else {
                exo.clearVideoTextureView(view)
                releaseJob = scope.launch {
                    delay(RELEASE_GRACE_MS)
                    if (surfaces.isEmpty()) unload()
                }
            }
        }
    }

    private fun ensurePlayer(context: Context): ExoPlayer = videoPlayer ?: ExoPlayer.Builder(context)
        .setLoadControl(
            DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                    DefaultLoadControl.DEFAULT_MAX_BUFFER_MS,
                    500,
                    1_500,
                )
                .build()
        )
        .build()
        .apply {
            volume = 0f
            videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            addListener(videoListener)
        }
        .also { videoPlayer = it }

    private fun repaint() {
        val exo = videoPlayer ?: return
        if (!exo.playWhenReady && exo.playbackState != Player.STATE_IDLE) {
            exo.seekTo(exo.currentPosition)
        }
    }

    private fun wantedId(): String? {
        val id = controller?.currentMediaItem?.mediaId ?: return null
        if (!isVideoAllowed(id) || id in noPicture) return null
        return id
    }

    private fun refresh() {
        val id = if (surfaces.isEmpty()) null else wantedId()
        if (id == null) {
            if (surfaces.isNotEmpty() || wantedId() != loadedId) unload()
            return
        }
        if (id == loadedId) {
            startSync()
            return
        }
        load(id)
    }

    private fun load(videoId: String) {
        unload()
        loadedId = videoId
        val streamVideoId = videoIdOverrides[videoId] ?: videoId
        val requestedCap = _quality.value.held ?: DEFAULT_MAX_HEIGHT
        val cap = if (videoId in stepDown) minOf(requestedCap, DEFAULT_MAX_HEIGHT) else requestedCap
        loadedCap = cap
        loadJob = scope.launch {
            val cached = streams[streamVideoId]?.takeIf {
                it.second == cap && (System.currentTimeMillis() - it.third) < STREAM_TTL_MS
            }?.first
            var resolveFailed = false
            val stream = cached ?: try {
                withContext(Dispatchers.IO) {
                    YTPlayerUtils.resolveVideoStream(
                        videoId = streamVideoId,
                        maxHeight = cap,
                        skipClients = refusedClients[streamVideoId]?.toSet().orEmpty()
                    )
                }?.also { streams[streamVideoId] = Triple(it, cap, System.currentTimeMillis()) }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Exception) {
                resolveFailed = true
                null
            }
            if (loadedId != videoId) return@launch
            if (stream == null) {
                if (!resolveFailed) noPicture += videoId
                unload()
                return@launch
            }
            val exo = videoPlayer ?: return@launch
            val upstream = OkHttpDataSource.Factory(SharedHttpClient.client).setUserAgent(stream.userAgent)
            val source = ProgressiveMediaSource.Factory(
                ChunkingDataSourceFactory(
                    upstreamFactory = upstream,
                    chunkSize = CHUNK_BYTES,
                    onRefused = YTPlayerUtils::onPlaybackRefused,
                )
            ).createMediaSource(MediaItem.fromUri(stream.url))
            _aspect.value = stream.aspect
            _quality.value = _quality.value.copy(
                heights = stream.availableHeights,
                activeHeight = stream.height
            )
            loadedClient = stream.clientName
            standbyMode = false
            preRevealRetried = false
            // Target the exact live audio timestamp (no blind seekLeadMs overshoot)
            // so switching Audio -> Video never jumps forward or backward.
            val startPos = liveTargetPositionMs(videoId)
            exo.setMediaSource(source, startPos)
            exo.playWhenReady = controller?.isPlaying == true
            exo.prepare()
            lastSeekAt = System.currentTimeMillis()
            fastSyncUntil = lastSeekAt + FAST_SYNC_WINDOW_MS
            startSync()
        }
    }

    private fun startSync() {
        if (syncJob?.isActive == true) return
        syncJob = scope.launch {
            while (isActive && videoPlayer != null && loadedId != null && !standbyMode) {
                sync()
                val interval = if (System.currentTimeMillis() < fastSyncUntil) FAST_SYNC_EVERY_MS else SYNC_EVERY_MS
                delay(interval)
            }
        }
    }

    private fun sync() {
        val audio = controller ?: return
        val video = videoPlayer ?: return
        if (loadedId == null || standbyMode) return

        val playing = audio.isPlaying
        if (video.playWhenReady != playing) {
            video.playWhenReady = playing
        }
        if (video.playbackState == Player.STATE_IDLE ||
            video.playbackState == Player.STATE_BUFFERING ||
            video.playbackState == Player.STATE_ENDED
        ) return

        val audioPos = liveTargetPositionMs(loadedId)
        val videoPos = video.currentPosition.coerceAtLeast(0L)
        val drift = audioPos - videoPos
        val baseSpeed = audio.playbackParameters.speed

        when (classifyVideoDrift(drift)) {
            DriftAction.IGNORE -> {
                if (abs(video.playbackParameters.speed - baseSpeed) > 0.005f) {
                    video.playbackParameters = PlaybackParameters(baseSpeed)
                }
            }
            DriftAction.NUDGE -> {
                val factor = if (drift > 0) 1.03f else 0.97f
                video.playbackParameters = PlaybackParameters((baseSpeed * factor).coerceIn(0.5f, 2f))
            }
            DriftAction.SEEK -> {
                val now = System.currentTimeMillis()
                if (now - lastSeekAt >= SEEK_COOLDOWN_MS) {
                    lastSeekAt = now
                    fastSyncUntil = now + FAST_SYNC_WINDOW_MS
                    video.playbackParameters = PlaybackParameters(baseSpeed)
                    video.seekTo(audioPos)
                }
            }
        }
    }

    private fun unload() {
        standbyJob?.cancel()
        standbyJob = null
        standbyMode = false
        preRevealRetried = false
        loadJob?.cancel()
        loadJob = null
        syncJob?.cancel()
        syncJob = null
        loadedId = null
        loadedClient = null
        _shownVideoId.value = null
        _frameOn.value = null
        _hasVideo.value = false
        _quality.value = _quality.value.copy(heights = emptyList(), activeHeight = null)
        videoPlayer?.let { exo ->
            exo.playWhenReady = false
            exo.stop()
            exo.clearMediaItems()
        }
        while (streams.size > 8) {
            streams.remove(streams.keys.first())
        }
    }
}

@Composable
internal fun MusicVideoSurface(
    videoId: String,
    priority: Int = 1,
    modifier: Modifier = Modifier,
    onFrameSampled: ((android.graphics.Bitmap) -> Unit)? = null,
) {
    val shownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
    val frameOn by MusicVideoEngine.frameOn.collectAsState()
    val videoAspect by MusicVideoEngine.aspect.collectAsState()
    var view by remember { mutableStateOf<TextureView?>(null) }
    val rendered = view != null && frameOn === view && shownVideoId == videoId
    val safeAspect = videoAspect.coerceIn(0.4f, 3.0f)
    val currentOnFrameSampled by rememberUpdatedState(onFrameSampled)

    LaunchedEffect(rendered, videoId, view, currentOnFrameSampled != null) {
        val targetView = view ?: return@LaunchedEffect
        val callback = currentOnFrameSampled ?: return@LaunchedEffect
        if (!rendered) return@LaunchedEffect
        var waits = 0
        while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true &&
            !targetView.isAvailable && waits < 16
        ) {
            kotlinx.coroutines.delay(32L)
            waits++
        }
        if (targetView.isAvailable) {
            targetView.getBitmap(96, 96)?.let(callback)
        }
        while (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == true) {
            kotlinx.coroutines.delay(350L)
            if (targetView.isAvailable) {
                targetView.getBitmap(96, 96)?.let(callback)
            }
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (rendered) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 120 else 220,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "musicVideoFade",
    )

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val containerAspect = if (maxHeight > 0.dp) maxWidth / maxHeight else safeAspect
        val videoModifier = if (containerAspect > safeAspect) {
            Modifier.fillMaxHeight().aspectRatio(safeAspect)
        } else {
            Modifier.fillMaxWidth().aspectRatio(safeAspect)
        }
        AndroidView(
            factory = { ctx ->
                TextureView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    isOpaque = false
                    view = this
                }
            },
            update = { if (view !== it) view = it },
            onRelease = { if (view === it) view = null },
            modifier = videoModifier.graphicsLayer { alpha = videoAlpha },
        )
        DisposableEffect(view, priority) {
            val target = view
            val release = target?.let { MusicVideoEngine.claim(it, priority) }
            onDispose { release?.invoke() }
        }
    }
}
