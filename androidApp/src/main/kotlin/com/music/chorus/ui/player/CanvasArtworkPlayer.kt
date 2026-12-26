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
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import pushkar.chorus.music.playback.ChunkingDataSourceFactory
import java.io.File
import java.util.Locale

internal object CanvasVideoEngine {
    private const val CACHE_BYTES = 64L * 1024L * 1024L
    private const val MAX_WARM_PLAYERS = 3

    private class WarmSlot(
        val key: String,
        val url: String,
        val player: ExoPlayer,
        var hasRenderedFirstFrame: Boolean = false,
        var aspectRatio: Float = 1f,
        var activeView: TextureView? = null,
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

            val cacheDir = File(appContext.cacheDir, "canvas_video_cache")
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
            .setBufferDurationsMs(1_500, 8_000, 50, 150)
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
            pool[slotKey]?.let { existing ->
                val ready = existing.hasRenderedFirstFrame &&
                    existing.player.playbackState == Player.STATE_READY
                return existing.player to ready
            }
            while (pool.size >= MAX_WARM_PLAYERS) {
                val eldestKey = pool.entries.firstOrNull { it.value.activeView == null }?.key
                    ?: pool.entries.firstOrNull()?.key
                    ?: break
                val evicted = pool.remove(eldestKey)
                if (evicted != null) {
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
            pool[key]?.let { slot ->
                if (slot.activeView !== textureView) {
                    slot.activeView = textureView
                    slot.player.setVideoTextureView(textureView)
                }
            }
        }
    }

    fun detachView(url: String, textureView: TextureView?, surfaceTag: String = "default") {
        val key = slotKey(url, surfaceTag)
        synchronized(lock) {
            pool[key]?.let { slot ->
                if (textureView == null || slot.activeView === textureView) {
                    // Pause first and clear asynchronously to avoid blocking the main thread
                    // waiting for the hardware video decoder during sheet collapse/transitions.
                    slot.player.playWhenReady = false
                    slot.activeView = null
                    mainHandler.post {
                        if (slot.activeView == null) {
                            slot.player.clearVideoTextureView(textureView)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun CanvasArtworkPlayer(
    primaryUrl: String?,
    fallbackUrl: String?,
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    surfaceTag: String = "player",
    onFrameSampled: ((Bitmap) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback ?: return
    var currentUrl by remember(initial) { mutableStateOf(initial) }
    var textureViewRef by remember(currentUrl) { mutableStateOf<TextureView?>(null) }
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

    val (exoPlayer, initiallyReady) = remember(currentUrl, surfaceTag) {
        CanvasVideoEngine.acquire(
            context = context,
            url = currentUrl,
            isPrimary = primary != null && currentUrl == primary,
            isFallback = fallback != null && currentUrl == fallback,
            surfaceTag = surfaceTag,
        )
    }
    var isVideoReady by remember(currentUrl, surfaceTag) {
        mutableStateOf(
            initiallyReady ||
                (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.videoSize.width > 0)
        )
    }
    var videoAspectRatio by remember(currentUrl, surfaceTag) {
        mutableFloatStateOf(CanvasVideoEngine.cachedAspectRatio(currentUrl, surfaceTag))
    }

    LaunchedEffect(exoPlayer, currentUrl, surfaceTag, isPlaying, isAppForeground, textureViewRef) {
        val shouldPlay = isPlaying && isAppForeground
        textureViewRef?.let { tv ->
            CanvasVideoEngine.attachView(currentUrl, tv, surfaceTag)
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
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val shouldPlay = isPlaying && isAppForeground
                if (shouldPlay && playbackState == Player.STATE_ENDED) {
                    exoPlayer.seekTo(0L)
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                } else if (shouldPlay && playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                    exoPlayer.playWhenReady = true
                    exoPlayer.play()
                }
            }

            override fun onRenderedFirstFrame() {
                isVideoReady = true
                CanvasVideoEngine.markFirstFrame(currentUrl, videoAspectRatio, surfaceTag)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ar = videoSize.width.toFloat() / videoSize.height
                    videoAspectRatio = ar
                    CanvasVideoEngine.markFirstFrame(currentUrl, ar, surfaceTag)
                }
            }
        }
        exoPlayer.addListener(listener)
        val shouldPlay = isPlaying && isAppForeground
        exoPlayer.playWhenReady = shouldPlay
        if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
            exoPlayer.play()
        }
        textureViewRef?.let { CanvasVideoEngine.attachView(currentUrl, it, surfaceTag) }
        onDispose {
            exoPlayer.removeListener(listener)
            CanvasVideoEngine.detachView(currentUrl, textureViewRef, surfaceTag)
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = if (initiallyReady) 0 else 180),
        label = "canvasAlpha"
    )

    // Sample a tiny 32x32 frame periodically while visible so callers can gently
    // re-tint the full-player backdrop color tone with minimal GPU cost.
    LaunchedEffect(isVideoReady, isPlaying, isAppForeground, textureViewRef, onFrameSampled) {
        val callback = onFrameSampled ?: return@LaunchedEffect
        val tv = textureViewRef ?: return@LaunchedEffect
        if (!isVideoReady || !isPlaying || !isAppForeground) return@LaunchedEffect
        while (isActive) {
            if (tv.isAvailable) {
                val _ = runCatching { tv.getBitmap(32, 32)?.let(callback) }
            }
            delay(1_200L)
        }
    }

    AndroidView(
        factory = { viewContext ->
            AspectRatioFrameLayout(viewContext).apply {
                layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                isClickable = false
                isFocusable = false

                val textureView = TextureView(viewContext).apply {
                    layoutParams = ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT)
                    isClickable = false
                    isFocusable = false
                }
                textureViewRef = textureView
                addView(textureView)
                CanvasVideoEngine.attachView(currentUrl, textureView, surfaceTag)
                val shouldPlay = isPlaying && isAppForeground
                exoPlayer.playWhenReady = shouldPlay
                if (shouldPlay && exoPlayer.playbackState == Player.STATE_READY && !exoPlayer.isPlaying) {
                    exoPlayer.play()
                }
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { view ->
            view.setAspectRatio(videoAspectRatio)
        },
        modifier = modifier.graphicsLayer { this.alpha = alpha },
    )
}
