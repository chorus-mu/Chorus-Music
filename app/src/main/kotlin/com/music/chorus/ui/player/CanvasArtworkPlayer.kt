@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package pushkar.chorus.music.ui.player

import android.content.Context
import android.graphics.Bitmap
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
import androidx.compose.ui.draw.alpha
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
import com.music.innertube.YouTube
import com.music.innertube.models.YouTubeClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import okhttp3.OkHttpClient
import java.io.File
import java.util.Locale

internal object CanvasVideoEngine {
    private const val CACHE_BYTES = 64L * 1024L * 1024L
    private const val MAX_WARM_PLAYERS = 2

    private class WarmSlot(
        val url: String,
        val player: ExoPlayer,
        var hasRenderedFirstFrame: Boolean = false,
        var aspectRatio: Float = 1f,
        var activeView: TextureView? = null,
    )

    private val lock = Any()
    private var sharedClient: OkHttpClient? = null
    private var sharedCache: SimpleCache? = null
    private var sharedMediaSourceFactory: DefaultMediaSourceFactory? = null
    private val pool = LinkedHashMap<String, WarmSlot>(4, 0.75f, true)

    private fun getMediaSourceFactory(context: Context): DefaultMediaSourceFactory {
        synchronized(lock) {
            sharedMediaSourceFactory?.let { return it }
            val appContext = context.applicationContext
            val client = sharedClient ?: OkHttpClient.Builder()
                .proxy(YouTube.proxy)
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
                OkHttpDataSource.Factory(client),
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
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(1_500, 8_000, 250, 500)
            .build()
        return ExoPlayer.Builder(appContext)
            .setMediaSourceFactory(getMediaSourceFactory(appContext))
            .setLoadControl(loadControl)
            .build()
            .apply {
                trackSelectionParameters = trackSelectionParameters
                    .buildUpon()
                    .setMaxVideoFrameRate(60)
                    .setMaxVideoBitrate(8_000_000)
                    .build()
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    false,
                )
                videoScalingMode = C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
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

    fun acquire(
        context: Context,
        url: String,
        isPrimary: Boolean,
        isFallback: Boolean,
    ): Pair<ExoPlayer, Boolean> {
        val normalized = url.trim()
        synchronized(lock) {
            pool[normalized]?.let { existing ->
                val ready = existing.hasRenderedFirstFrame &&
                    existing.player.playbackState == Player.STATE_READY
                return existing.player to ready
            }
            while (pool.size >= MAX_WARM_PLAYERS) {
                val eldestKey = pool.keys.firstOrNull() ?: break
                val evicted = pool.remove(eldestKey)
                evicted?.player?.release()
            }
            val player = buildPlayer(context)
            val slot = WarmSlot(url = normalized, player = player)
            pool[normalized] = slot

            val mediaItem = MediaItem.Builder()
                .setUri(normalized)
                .setMimeType(resolveMimeType(normalized, isPrimary, isFallback))
                .build()
            player.setMediaItem(mediaItem)
            player.prepare()
            return player to false
        }
    }

    fun markFirstFrame(url: String, aspectRatio: Float?) {
        synchronized(lock) {
            pool[url.trim()]?.let { slot ->
                slot.hasRenderedFirstFrame = true
                if (aspectRatio != null && aspectRatio > 0f) {
                    slot.aspectRatio = aspectRatio
                }
            }
        }
    }

    fun cachedAspectRatio(url: String): Float {
        synchronized(lock) {
            return pool[url.trim()]?.aspectRatio ?: 1f
        }
    }

    fun attachView(url: String, textureView: TextureView) {
        synchronized(lock) {
            pool[url.trim()]?.let { slot ->
                slot.activeView = textureView
                slot.player.setVideoTextureView(textureView)
            }
        }
    }

    fun detachView(url: String, textureView: TextureView?) {
        synchronized(lock) {
            pool[url.trim()]?.let { slot ->
                if (textureView == null || slot.activeView === textureView) {
                    slot.player.clearVideoTextureView(textureView)
                    slot.activeView = null
                    slot.player.playWhenReady = false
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
    onFrameSampled: ((Bitmap) -> Unit)? = null,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primary = primaryUrl?.takeIf { it.isNotBlank() }
    val fallback = fallbackUrl?.takeIf { it.isNotBlank() }
    val initial = primary ?: fallback ?: return
    var currentUrl by remember(initial) { mutableStateOf(initial) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }
    var isAppForeground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isAppForeground = event == Lifecycle.Event.ON_RESUME || event == Lifecycle.Event.ON_START
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val (exoPlayer, initiallyReady) = remember(currentUrl) {
        CanvasVideoEngine.acquire(
            context = context,
            url = currentUrl,
            isPrimary = primary != null && currentUrl == primary,
            isFallback = fallback != null && currentUrl == fallback,
        )
    }
    var isVideoReady by remember(currentUrl) { mutableStateOf(initiallyReady) }
    var videoAspectRatio by remember(currentUrl) {
        mutableFloatStateOf(CanvasVideoEngine.cachedAspectRatio(currentUrl))
    }

    LaunchedEffect(exoPlayer, isPlaying, isAppForeground) {
        val shouldPlay = isPlaying && isAppForeground
        if (exoPlayer.playWhenReady != shouldPlay) {
            exoPlayer.playWhenReady = shouldPlay
        }
    }

    // Immediate first sample + periodic live frame palette sampling
    LaunchedEffect(isVideoReady, isPlaying, isAppForeground, onFrameSampled) {
        if (!isVideoReady || !isPlaying || !isAppForeground || onFrameSampled == null) return@LaunchedEffect
        textureViewRef?.let { tv ->
            if (tv.isAvailable) {
                tv.getBitmap(96, 96)?.let(onFrameSampled)
            }
        }
        while (isActive) {
            delay(2000L)
            textureViewRef?.let { tv ->
                if (tv.isAvailable) {
                    val frame = tv.getBitmap(96, 96)
                    if (frame != null) {
                        onFrameSampled(frame)
                    }
                }
            }
        }
    }

    DisposableEffect(exoPlayer, currentUrl, primary, fallback) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val next = if (currentUrl == primary) fallback else null
                if (!next.isNullOrBlank()) {
                    currentUrl = next
                    isVideoReady = false
                }
            }

            override fun onRenderedFirstFrame() {
                isVideoReady = true
                CanvasVideoEngine.markFirstFrame(currentUrl, videoAspectRatio)
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ar = videoSize.width.toFloat() / videoSize.height
                    videoAspectRatio = ar
                    CanvasVideoEngine.markFirstFrame(currentUrl, ar)
                }
            }
        }
        exoPlayer.addListener(listener)
        exoPlayer.playWhenReady = isPlaying && isAppForeground
        textureViewRef?.let { CanvasVideoEngine.attachView(currentUrl, it) }
        onDispose {
            exoPlayer.removeListener(listener)
            CanvasVideoEngine.detachView(currentUrl, textureViewRef)
        }
    }

    val alpha by animateFloatAsState(
        targetValue = if (isVideoReady) 1f else 0f,
        animationSpec = tween(durationMillis = if (initiallyReady) 0 else 180),
        label = "canvasAlpha"
    )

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
                CanvasVideoEngine.attachView(currentUrl, textureView)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { view ->
            view.setAspectRatio(videoAspectRatio)
        },
        modifier = modifier.alpha(alpha),
    )
}
