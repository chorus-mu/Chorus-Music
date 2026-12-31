@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package pushkar.chorus.music.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.AspectRatioFrameLayout
import com.music.innertube.SharedHttpClient
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import pushkar.chorus.music.playback.ChunkingDataSourceFactory
import pushkar.chorus.music.ui.theme.ChorusMotion
import java.io.File
import java.util.Locale

/**
 * Single-owner Motion Art priority arbiter.
 * Ensures only the highest-priority visible surface decodes & plays Motion Art at a time,
 * with ONE intentional exception: Album page + collapsed MiniPlayer may play concurrently.
 */
internal object MotionArtFocusArbiter {
    private val lock = Any()
    private var lockscreenActive: Boolean = false
    private var ambientActive: Boolean = false
    private var fullPlayerExpanded: Boolean = false
    private var albumVisible: Boolean = false
    private var playerUsesFullBleed: Boolean = true
    private var playerUsesCanvasStyle: Boolean = true

    private val _allowedTags = MutableStateFlow<Set<String>>(setOf("miniplayer"))
    val allowedTags: StateFlow<Set<String>> = _allowedTags.asStateFlow()

    fun setLockscreenActive(active: Boolean) = update { lockscreenActive = active }
    fun setAmbientActive(active: Boolean) = update { ambientActive = active }
    fun setAlbumVisible(visible: Boolean) = update { albumVisible = visible }
    fun setFullPlayerState(
        expanded: Boolean,
        usesFullBleed: Boolean,
        usesCanvasStyle: Boolean = true,
    ) = update {
        fullPlayerExpanded = expanded
        playerUsesFullBleed = usesFullBleed
        playerUsesCanvasStyle = usesCanvasStyle
    }

    private inline fun update(block: () -> Unit) {
        val next = synchronized(lock) {
            block()
            when {
                // Only true while LockscreenPlayer is actually on-screen (toggle ON + phone locked/sleep).
                // On unlock, onDispose clears lockscreenActive and focus returns seamlessly underneath.
                lockscreenActive -> setOf("lockscreen_hero", "lockscreen_card")
                ambientActive -> setOf(
                    "ambient_immersive_land",
                    "ambient_immersive_port",
                    "ambient_card_land",
                    "ambient_card_port",
                )
                fullPlayerExpanded -> when {
                    !playerUsesCanvasStyle -> emptySet()
                    playerUsesFullBleed -> setOf("player_hero")
                    else -> setOf("player_card")
                }
                albumVisible -> setOf("album", "miniplayer")
                else -> setOf("miniplayer")
            }
        }
        _allowedTags.value = next
    }
}

internal object CanvasVideoEngine {
    private const val CACHE_BYTES = 64L * 1024L * 1024L
    private const val MAX_WARM_PLAYERS = 2

    private class WarmSlot(
        val key: String,
        val url: String,
        val player: ExoPlayer,
        var hasRenderedFirstFrame: Boolean = false,
        var aspectRatio: Float = 1f,
        var activeView: TextureView? = null,
        var attachGeneration: Int = 0,
        var isReleased: Boolean = false,
    )

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var sharedClient: OkHttpClient? = null
    private var sharedCache: SimpleCache? = null
    private var sharedMediaSourceFactory: DefaultMediaSourceFactory? = null
    private val pool = LinkedHashMap<String, WarmSlot>(8, 0.75f, true)

    private fun getMediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        synchronized(lock) {
            sharedMediaSourceFactory?.let { return it }
            val appContext = context.applicationContext
            val client = sharedClient ?: SharedHttpClient.client.newBuilder()
                .addInterceptor { chain ->
                    val request = chain.request()
                    val host = request.url.host
                    val isYouTubeMediaHost =
                        host.endsWith("googlevideo.com") ||
                            host.endsWith("googleusercontent.com") ||
                            host.endsWith("youtube.com") ||
                            host.endsWith("youtube-nocookie.com") ||
                            host.endsWith("ytimg.com")
                    if (!isYouTubeMediaHost) return@addInterceptor chain.proceed(request)

                    val clientParam = request.url.queryParameter("c")?.trim().orEmpty()
                    val isWeb =
                        clientParam.startsWith("WEB", ignoreCase = true) ||
                            clientParam.startsWith("WEB_REMIX", ignoreCase = true) ||
                            request.url.toString().contains("c=WEB", ignoreCase = true)

                    val userAgent = when {
                        clientParam.startsWith("WEB", ignoreCase = true) ||
                            clientParam.startsWith("WEB_REMIX", ignoreCase = true) -> YouTubeClient.USER_AGENT_WEB
                        clientParam.startsWith("IOS", ignoreCase = true) -> YouTubeClient.IOS.userAgent
                        clientParam.startsWith("ANDROID_VR", ignoreCase = true) -> YouTubeClient.ANDROID_VR_NO_AUTH.userAgent
                        clientParam.startsWith("ANDROID", ignoreCase = true) -> YouTubeClient.MOBILE.userAgent
                        else -> YouTubeClient.USER_AGENT_WEB
                    }

                    val builder = request.newBuilder().header("User-Agent", userAgent)
                    if (isWeb) {
                        builder.header("Origin", YouTubeClient.ORIGIN_YOUTUBE_MUSIC)
                        builder.header("Referer", YouTubeClient.REFERER_YOUTUBE_MUSIC)
                    }
                    chain.proceed(builder.build())
                }
                .build()
                .also { sharedClient = it }

            val legacyCacheDir = File(appContext.cacheDir, "canvas_video_cache")
            val cacheDir = File(appContext.cacheDir, "motion_art_cache")
            if (legacyCacheDir.exists() && !cacheDir.exists()) {
                legacyCacheDir.renameTo(cacheDir)
            }
            val cache = sharedCache ?: SimpleCache(
                cacheDir,
                LeastRecentlyUsedCacheEvictor(CACHE_BYTES),
                StandaloneDatabaseProvider(appContext),
            ).also { sharedCache = it }

            val upstreamFactory = DefaultDataSource.Factory(
                appContext,
                ChunkingDataSourceFactory(OkHttpDataSource.Factory(client), 1L * 1024 * 1024),
            )
            val cacheFactory = CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstreamFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)

            return DefaultMediaSourceFactory(cacheFactory).also { sharedMediaSourceFactory = it }
        }
    }

    private fun buildPlayer(context: Context): ExoPlayer {
        val appContext = context.applicationContext
        val trackSelector = androidx.media3.exoplayer.trackselection.DefaultTrackSelector(appContext).apply {
            parameters = buildUponParameters()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .setForceHighestSupportedBitrate(true)
                .setMaxVideoSize(4096, 4096)
                .build()
        }
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(2_500, 12_000, 100, 250)
            .build()
        return ExoPlayer.Builder(appContext)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(getMediaSourceFactory(appContext))
            .setLoadControl(loadControl)
            .build()
            .apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    false,
                )
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT
                videoChangeFrameRateStrategy = C.VIDEO_CHANGE_FRAME_RATE_STRATEGY_OFF
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
            }
    }

    private fun resolveMimeType(normalized: String, isPrimary: Boolean, isFallback: Boolean): String = when {
        normalized.contains(".m3u8", ignoreCase = true) ||
            normalized.lowercase(Locale.ROOT).split('?').first().endsWith(".m3u8") -> MimeTypes.APPLICATION_M3U8
        normalized.lowercase(Locale.ROOT).contains(".mp4") -> MimeTypes.VIDEO_MP4
        isPrimary -> if (normalized.contains("apple.com") || normalized.contains("music.apple") || !normalized.contains(".mp4")) {
            MimeTypes.APPLICATION_M3U8
        } else {
            MimeTypes.VIDEO_MP4
        }
        isFallback -> MimeTypes.VIDEO_MP4
        else -> MimeTypes.APPLICATION_M3U8
    }

    private fun slotKey(url: String, surfaceTag: String): String = "$surfaceTag::${url.trim()}"

    fun acquire(
        context: Context,
        url: String,
        isPrimary: Boolean,
        isFallback: Boolean,
        surfaceTag: String = "default",
    ): Pair<ExoPlayer, Boolean> {
        val normalized = url.trim()
        val slotKey = slotKey(normalized, surfaceTag)
        synchronized(lock) {
            pool[slotKey]?.takeIf { !it.isReleased }?.let { existing ->
                val ready = existing.hasRenderedFirstFrame &&
                    existing.player.playbackState == Player.STATE_READY
                return existing.player to ready
            }
            while (pool.size >= MAX_WARM_PLAYERS) {
                // Only evict idle slots with no attached TextureView so an active player is never killed.
                val eldestKey = pool.entries.firstOrNull { it.value.activeView == null }?.key
                    ?: break
                val evicted = pool.remove(eldestKey)
                if (evicted != null) {
                    evicted.isReleased = true
                    if (Looper.myLooper() == Looper.getMainLooper()) {
                        evicted.player.release()
                    } else {
                        mainHandler.post { evicted.player.release() }
                    }
                }
            }
            val player = buildPlayer(context)
            val slot = WarmSlot(key = slotKey, url = normalized, player = player)
            pool[slotKey] = slot

            val mediaItem = MediaItem.Builder()
                .setUri(normalized)
                .setMimeType(resolveMimeType(normalized, isPrimary, isFallback))
                .build()
            player.setMediaItem(mediaItem)
            player.prepare()
            return player to false
        }
    }

    fun isPlayerAlive(url: String, player: ExoPlayer, surfaceTag: String = "default"): Boolean {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            val slot = pool[key] ?: return false
            return !slot.isReleased && slot.player === player
        }
    }

    fun prewarm(
        context: Context,
        url: String,
        isPrimary: Boolean,
        isFallback: Boolean,
        surfaceTag: String = "default",
    ) {
        val normalized = url.trim()
        if (normalized.isBlank()) return
        val appContext = context.applicationContext
        if (Looper.myLooper() == Looper.getMainLooper()) {
            acquire(appContext, normalized, isPrimary, isFallback, surfaceTag)
        } else {
            mainHandler.post {
                acquire(appContext, normalized, isPrimary, isFallback, surfaceTag)
            }
        }
    }

    fun markFirstFrame(url: String, aspectRatio: Float?, surfaceTag: String = "default") {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            pool[key]?.let { slot ->
                slot.hasRenderedFirstFrame = true
                if (aspectRatio != null && aspectRatio > 0f) {
                    slot.aspectRatio = aspectRatio
                }
            }
        }
    }

    fun cachedAspectRatio(url: String, surfaceTag: String = "default"): Float {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            return pool[key]?.aspectRatio ?: 1f
        }
    }

    fun attachView(url: String, textureView: TextureView, surfaceTag: String = "default") {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            pool[key]?.takeIf { !it.isReleased }?.let { slot ->
                if (slot.activeView !== textureView) {
                    slot.attachGeneration += 1
                    slot.activeView = textureView
                    slot.player.setVideoTextureView(textureView)
                }
            }
        }
    }

    fun detachView(url: String, textureView: TextureView?, surfaceTag: String = "default") {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            pool[key]?.takeIf { !it.isReleased }?.let { slot ->
                if (textureView == null || slot.activeView === textureView) {
                    val detachGen = slot.attachGeneration
                    slot.activeView = null
                    mainHandler.postDelayed({
                        synchronized(lock) {
                            if (!slot.isReleased && slot.activeView == null && slot.attachGeneration == detachGen) {
                                slot.player.playWhenReady = false
                                slot.player.clearVideoTextureView(textureView)
                            }
                        }
                    }, 120L)
                }
            }
        }
    }
}

private fun computeDisplayAspect(videoSize: androidx.media3.common.VideoSize): Float? {
    if (videoSize.width <= 0 || videoSize.height <= 0) return null
    val par = if (videoSize.pixelWidthHeightRatio > 0f && videoSize.pixelWidthHeightRatio.isFinite()) {
        videoSize.pixelWidthHeightRatio
    } else {
        1f
    }
    val raw = (videoSize.width.toFloat() * par) / videoSize.height.toFloat()
    return raw.takeIf { it > 0.05f && it.isFinite() }
}

private class FadingAspectRatioFrameLayout(context: Context) : android.widget.FrameLayout(context) {
    var textureView: TextureView? = null
    private var videoAspectRatio: Float = 1f
    private var lastAppliedW: Float = -1f
    private var lastAppliedH: Float = -1f
    private var lastAppliedAspect: Float = -1f
    private val transformMatrix = android.graphics.Matrix()
    private val maskPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
    }

    fun setAspectRatio(aspectRatio: Float) {
        val safe = if (aspectRatio > 0.05f && aspectRatio.isFinite()) aspectRatio else 1f
        if (kotlin.math.abs(videoAspectRatio - safe) > 0.001f) {
            videoAspectRatio = safe
            applyCenteredCoverMatrix(force = true)
        }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        applyCenteredCoverMatrix(force = true)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        applyCenteredCoverMatrix(force = changed)
    }

    /**
     * Exact dead-center full-bleed cover transform on [TextureView]:
     * guarantees 100% edge-to-edge coverage and perfect centering for every
     * aspect ratio (9:16 Spotify Canvas, 1:1 Apple Motion, 3:4, 16:9) in every slot,
     * including paused frames and orientation changes.
     */
    fun applyCenteredCoverMatrix(force: Boolean = false) {
        val tv = textureView ?: return
        val viewW = tv.width.toFloat().takeIf { it > 0f } ?: width.toFloat()
        val viewH = tv.height.toFloat().takeIf { it > 0f } ?: height.toFloat()
        if (viewW <= 0f || viewH <= 0f) return
        val vidAspect = videoAspectRatio.coerceAtLeast(0.05f)
        if (!force &&
            kotlin.math.abs(viewW - lastAppliedW) < 0.5f &&
            kotlin.math.abs(viewH - lastAppliedH) < 0.5f &&
            kotlin.math.abs(vidAspect - lastAppliedAspect) < 0.001f
        ) {
            return
        }
        val viewAspect = viewW / viewH
        val scaleX: Float
        val scaleY: Float
        if (vidAspect > viewAspect) {
            scaleX = vidAspect / viewAspect
            scaleY = 1f
        } else {
            scaleX = 1f
            scaleY = viewAspect / vidAspect
        }
        transformMatrix.reset()
        transformMatrix.setScale(scaleX, scaleY, viewW * 0.5f, viewH * 0.5f)
        tv.setTransform(transformMatrix)
        tv.invalidate()
        lastAppliedW = viewW
        lastAppliedH = viewH
        lastAppliedAspect = vidAspect
    }
    var fadeBottomFraction: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 0.9f)
            if (field != v) {
                field = v
                updateLayerType()
                invalidate()
            }
        }
    var fadeRightFraction: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 0.9f)
            if (field != v) {
                field = v
                updateLayerType()
                invalidate()
            }
        }

    init {
        clipChildren = true
        clipToPadding = true
        clipToOutline = true
        updateLayerType()
    }

    private fun updateLayerType() {
        val needsMask = fadeBottomFraction > 0.001f || fadeRightFraction > 0.001f
        val desired = if (needsMask) android.view.View.LAYER_TYPE_HARDWARE else android.view.View.LAYER_TYPE_NONE
        if (layerType != desired) {
            setLayerType(desired, null)
        }
    }

    override fun dispatchDraw(canvas: android.graphics.Canvas) {
        super.dispatchDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (fadeBottomFraction > 0.001f) {
            val startY = h * (1f - fadeBottomFraction)
            maskPaint.shader = android.graphics.LinearGradient(
                0f, startY, 0f, h,
                SMOOTHSTEP_FADE_COLORS,
                SMOOTHSTEP_FADE_POSITIONS,
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(0f, startY, w, h, maskPaint)
        }
        if (fadeRightFraction > 0.001f) {
            val startX = w * (1f - fadeRightFraction)
            maskPaint.shader = android.graphics.LinearGradient(
                startX, 0f, w, 0f,
                SMOOTHSTEP_FADE_COLORS,
                SMOOTHSTEP_FADE_POSITIONS,
                android.graphics.Shader.TileMode.CLAMP,
            )
            canvas.drawRect(startX, 0f, w, h, maskPaint)
        }
    }

    companion object {
        private val SMOOTHSTEP_FADE_POSITIONS = floatArrayOf(0.00f, 0.18f, 0.36f, 0.54f, 0.72f, 0.88f, 1.00f)
        private val SMOOTHSTEP_FADE_COLORS = intArrayOf(
            android.graphics.Color.argb(255, 0, 0, 0),
            android.graphics.Color.argb(240, 0, 0, 0),
            android.graphics.Color.argb(194, 0, 0, 0),
            android.graphics.Color.argb(122, 0, 0, 0),
            android.graphics.Color.argb(56, 0, 0, 0),
            android.graphics.Color.argb(13, 0, 0, 0),
            android.graphics.Color.argb(0, 0, 0, 0),
        )
    }
}

@Composable
fun MotionArtPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    surfaceTag: String = "player",
    fadeBottomFraction: Float = 0f,
    fadeRightFraction: Float = 0f,
    onReadyChanged: ((Boolean) -> Unit)? = null,
    onFrameSampled: ((Bitmap) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback ?: return
    var currentUrl by remember(initial, primary, fallback) { mutableStateOf(initial) }
    var textureViewRef by remember(currentUrl) { mutableStateOf<TextureView?>(null) }
    var reacquireEpoch by remember(currentUrl, surfaceTag) { mutableStateOf(0) }
    var isAppForeground by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> isAppForeground = true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> isAppForeground = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val (exoPlayer, initiallyReady) = remember(currentUrl, surfaceTag, reacquireEpoch) {
        CanvasVideoEngine.acquire(
            context = context,
            url = currentUrl,
            isPrimary = primary != null && currentUrl == primary,
            isFallback = fallback != null && currentUrl == fallback,
            surfaceTag = surfaceTag,
        )
    }
    var isVideoReady by remember(currentUrl, surfaceTag, reacquireEpoch) {
        mutableStateOf(
            initiallyReady ||
                (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.videoSize.width > 0)
        )
    }
    var videoAspectRatio by remember(currentUrl, surfaceTag) {
        mutableFloatStateOf(CanvasVideoEngine.cachedAspectRatio(currentUrl, surfaceTag))
    }

    val allowedTags by MotionArtFocusArbiter.allowedTags.collectAsState()
    val hasFocus = surfaceTag in allowedTags

    LaunchedEffect(exoPlayer, currentUrl, surfaceTag, isPlaying, isAppForeground, hasFocus, textureViewRef) {
        if (!CanvasVideoEngine.isPlayerAlive(currentUrl, exoPlayer, surfaceTag)) {
            reacquireEpoch += 1
            return@LaunchedEffect
        }
        val shouldPlay = isPlaying && isAppForeground && hasFocus
        textureViewRef?.let { tv ->
            if (hasFocus && tv.isAvailable) {
                CanvasVideoEngine.attachView(currentUrl, tv, surfaceTag)
            } else if (!hasFocus) {
                CanvasVideoEngine.detachView(currentUrl, tv, surfaceTag)
            }
        }
        if (exoPlayer.playWhenReady != shouldPlay) {
            exoPlayer.playWhenReady = shouldPlay
        }
        if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
            exoPlayer.play()
        } else if (shouldPlay && exoPlayer.playbackState == Player.STATE_IDLE) {
            exoPlayer.prepare()
            exoPlayer.play()
        }
        if (!isVideoReady && exoPlayer.playbackState == Player.STATE_READY && exoPlayer.videoSize.width > 0) {
            isVideoReady = true
        }
    }

    DisposableEffect(exoPlayer, currentUrl, surfaceTag, primary, fallback) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val next = if (currentUrl == primary) fallback else null
                if (!next.isNullOrBlank()) {
                    currentUrl = next
                    isVideoReady = false
                } else if (isPlaying && isAppForeground) {
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val shouldPlay = isPlaying && isAppForeground
                // Let REPEAT_MODE_ONE wrap seamlessly without a competing seekTo(0L) flush.
                if (shouldPlay && playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
            }

            override fun onRenderedFirstFrame() {
                isVideoReady = true
                computeDisplayAspect(exoPlayer.videoSize)?.let { ar ->
                    videoAspectRatio = ar
                    CanvasVideoEngine.markFirstFrame(currentUrl, ar, surfaceTag)
                } ?: CanvasVideoEngine.markFirstFrame(currentUrl, videoAspectRatio, surfaceTag)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                computeDisplayAspect(videoSize)?.let { ar ->
                    videoAspectRatio = ar
                    CanvasVideoEngine.markFirstFrame(currentUrl, ar, surfaceTag)
                }
            }
        }
        exoPlayer.addListener(listener)
        computeDisplayAspect(exoPlayer.videoSize)?.let { ar ->
            videoAspectRatio = ar
        }
        val liveHasFocus = surfaceTag in MotionArtFocusArbiter.allowedTags.value
        val shouldPlay = isPlaying && isAppForeground && liveHasFocus
        exoPlayer.playWhenReady = shouldPlay
        if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
            exoPlayer.play()
        }
        if (liveHasFocus) {
            textureViewRef?.let { tv ->
                if (tv.isAvailable) CanvasVideoEngine.attachView(currentUrl, tv, surfaceTag)
            }
        }
        onDispose {
            exoPlayer.removeListener(listener)
            CanvasVideoEngine.detachView(currentUrl, textureViewRef, surfaceTag)
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(
            durationMillis = when {
                initiallyReady -> 0
                ChorusMotion.isThermalSafe -> 120
                else -> 220
            },
            easing = ChorusMotion.EaseGlide,
        ),
        label = "canvasAlpha"
    )
    LaunchedEffect(isVideoReady, onReadyChanged) {
        onReadyChanged?.invoke(isVideoReady)
    }
    DisposableEffect(currentUrl, surfaceTag) {
        onDispose { onReadyChanged?.invoke(false) }
    }

    // Auto-recovery watchdog: guarantees an active Motion Art never stays permanently
    // frozen after a transient error, surface detach, or pool eviction.
    LaunchedEffect(exoPlayer, currentUrl, surfaceTag, isPlaying, isAppForeground) {
        if (!isPlaying || !isAppForeground) return@LaunchedEffect
        while (isActive) {
            delay(2_000L)
            if (!CanvasVideoEngine.isPlayerAlive(currentUrl, exoPlayer, surfaceTag)) {
                reacquireEpoch += 1
                return@LaunchedEffect
            }
            when (exoPlayer.playbackState) {
                Player.STATE_IDLE -> {
                    exoPlayer.prepare()
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
                Player.STATE_ENDED -> {
                    exoPlayer.seekTo(0L)
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
                Player.STATE_READY -> {
                    if (!exoPlayer.isPlaying) {
                        exoPlayer.playWhenReady = true
                        exoPlayer.play()
                    }
                    if (!isVideoReady && exoPlayer.videoSize.width > 0) {
                        isVideoReady = true
                    }
                }
                else -> Unit
            }
        }
    }

    // Sample a tiny 16x16 frame every ~150 ms while visible so Mesh / Living Mesh tracks
    // live video colors continuously with zero freeze gap (overlapped by MESH_LIVE_FADE_MS = 200 ms
    // and LIVING_LIVE_FADE_MS = 220 ms).
    LaunchedEffect(isVideoReady, isPlaying, isAppForeground, textureViewRef, onFrameSampled) {
        val callback = onFrameSampled ?: return@LaunchedEffect
        val tv = textureViewRef ?: return@LaunchedEffect
        if (!isVideoReady || !isPlaying || !isAppForeground) return@LaunchedEffect
        while (isActive) {
            if (tv.isAvailable) {
                val _ = runCatching { tv.getBitmap(16, 16)?.let(callback) }
            }
            delay(150L)
        }
    }

    AndroidView(
        factory = { viewContext ->
            FadingAspectRatioFrameLayout(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                isClickable = false
                isFocusable = false
                this.fadeBottomFraction = fadeBottomFraction
                this.fadeRightFraction = fadeRightFraction

                val textureView = TextureView(viewContext).apply {
                    layoutParams = android.widget.FrameLayout.LayoutParams(
                        MATCH_PARENT,
                        MATCH_PARENT,
                        android.view.Gravity.CENTER,
                    )
                    isClickable = false
                    isFocusable = false
                    val tv = this
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(
                            surface: android.graphics.SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            computeDisplayAspect(exoPlayer.videoSize)?.let { ar ->
                                videoAspectRatio = ar
                                setAspectRatio(ar)
                            }
                            applyCenteredCoverMatrix(force = true)
                            val liveHasFocus = surfaceTag in MotionArtFocusArbiter.allowedTags.value
                            if (!liveHasFocus) return
                            CanvasVideoEngine.attachView(currentUrl, tv, surfaceTag)
                            val shouldPlay = isPlaying && isAppForeground && liveHasFocus
                            if (CanvasVideoEngine.isPlayerAlive(currentUrl, exoPlayer, surfaceTag)) {
                                exoPlayer.playWhenReady = shouldPlay
                                if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                                    exoPlayer.play()
                                }
                                if (!isVideoReady && exoPlayer.playbackState == Player.STATE_READY && exoPlayer.videoSize.width > 0) {
                                    isVideoReady = true
                                }
                            } else {
                                reacquireEpoch += 1
                            }
                        }

                        override fun onSurfaceTextureSizeChanged(
                            surface: android.graphics.SurfaceTexture,
                            width: Int,
                            height: Int,
                        ) {
                            computeDisplayAspect(exoPlayer.videoSize)?.let { ar ->
                                videoAspectRatio = ar
                                setAspectRatio(ar)
                            }
                            applyCenteredCoverMatrix(force = true)
                        }

                        override fun onSurfaceTextureDestroyed(
                            surface: android.graphics.SurfaceTexture,
                        ): Boolean = true

                        override fun onSurfaceTextureUpdated(
                            surface: android.graphics.SurfaceTexture,
                        ) {
                            computeDisplayAspect(exoPlayer.videoSize)?.let { ar ->
                                if (kotlin.math.abs(ar - videoAspectRatio) > 0.002f) {
                                    videoAspectRatio = ar
                                    setAspectRatio(ar)
                                }
                            }
                            if (!isVideoReady) {
                                isVideoReady = true
                            }
                        }
                    }
                }
                textureViewRef = textureView
                this.textureView = textureView
                addView(textureView)
                applyCenteredCoverMatrix()
                val liveHasFocus = surfaceTag in MotionArtFocusArbiter.allowedTags.value
                if (liveHasFocus && textureView.isAvailable) {
                    CanvasVideoEngine.attachView(currentUrl, textureView, surfaceTag)
                }
                val shouldPlay = isPlaying && isAppForeground && liveHasFocus
                exoPlayer.playWhenReady = shouldPlay
                if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                    exoPlayer.play()
                }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { view ->
            val liveAspect = computeDisplayAspect(exoPlayer.videoSize) ?: videoAspectRatio
            if (kotlin.math.abs(liveAspect - videoAspectRatio) > 0.002f) {
                videoAspectRatio = liveAspect
            }
            view.setAspectRatio(liveAspect)
            view.applyCenteredCoverMatrix()
            view.fadeBottomFraction = fadeBottomFraction
            view.fadeRightFraction = fadeRightFraction
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha },
    )
}
