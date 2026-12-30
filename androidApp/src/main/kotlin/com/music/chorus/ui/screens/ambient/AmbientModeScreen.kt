package pushkar.chorus.music.ui.screens.ambient

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AmbientLayoutStyle
import pushkar.chorus.music.constants.AmbientLayoutStyleKey
import pushkar.chorus.music.constants.AmbientOrientationMode
import pushkar.chorus.music.constants.AmbientOrientationModeKey
import pushkar.chorus.music.constants.ArtworkMorphEnabledKey
import pushkar.chorus.music.ui.player.artworkBottomFade
import pushkar.chorus.music.ui.player.artworkRightFade
import pushkar.chorus.music.ui.player.ArtworkMorphHost
import pushkar.chorus.music.ui.utils.RenderQualityController
import pushkar.chorus.music.ui.utils.resize
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ScreenRotation
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.constants.DataSaverEnabledKey
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.ui.player.MotionArtPlayer
import pushkar.chorus.music.ui.player.DefaultPlayerBackdrop
import pushkar.chorus.music.ui.player.FallbackBackdropColor
import pushkar.chorus.music.ui.player.InlineLyricsView
import pushkar.chorus.music.ui.player.LocalBackdropLuminance
import pushkar.chorus.music.ui.player.LocalChromeSoftened
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.LocalDefaultGradientColors
import pushkar.chorus.music.ui.player.PaperBurnMorphOverlay
import pushkar.chorus.music.ui.player.paperBurnRevealClip
import pushkar.chorus.music.ui.player.computeGradientLuminance
import pushkar.chorus.music.ui.player.computeImageLuminance
import pushkar.chorus.music.ui.player.rememberArtworkMesh
import pushkar.chorus.music.ui.player.rememberTrackMotionArt
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.abs

@OptIn(ExperimentalHazeApi::class)
@Composable
fun AmbientModeScreen(navController: NavController) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return

    DisposableEffect(Unit) {
        pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setAmbientActive(true)
        onDispose {
            pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setAmbientActive(false)
        }
    }
    val (immersiveMotionMorph) = rememberPreference(
        pushkar.chorus.music.constants.ImmersiveMotionMorphKey,
        defaultValue = false,
    )
    var ambientCardMorphed by remember(playerConnection.mediaMetadata.collectAsState().value?.id) { mutableStateOf(false) }
    val ambientCardMorphProgress by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (immersiveMotionMorph && ambientCardMorphed) 1f else 0f,
        animationSpec = if (pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe) {
            androidx.compose.animation.core.tween(1_000, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f))
        } else {
            androidx.compose.animation.core.tween(3_600, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f))
        },
        label = "ambientCardMorphProgress",
    )
    var ambientBurnActive by remember(playerConnection.mediaMetadata.collectAsState().value?.id) { mutableStateOf(false) }
    var lastAmbientMorphed by remember(playerConnection.mediaMetadata.collectAsState().value?.id) { mutableStateOf(ambientCardMorphed) }
    LaunchedEffect(ambientCardMorphed) {
        if (ambientCardMorphed != lastAmbientMorphed) {
            lastAmbientMorphed = ambientCardMorphed
            ambientBurnActive = immersiveMotionMorph
        }
    }
    LaunchedEffect(ambientCardMorphProgress, ambientCardMorphed) {
        if (ambientCardMorphed && ambientCardMorphProgress >= 0.998f) {
            ambientBurnActive = false
        } else if (!ambientCardMorphed && ambientCardMorphProgress <= 0.002f) {
            ambientBurnActive = false
        }
    }
    val ambientFadeFraction = 0.52f * (1f - ambientCardMorphProgress.coerceIn(0f, 1f))
    val ambientHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val castHandler = remember(playerConnection) {
        runCatching { playerConnection.service.castConnectionHandler }.getOrNull()
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castPosition by castHandler?.castPosition?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying

    val positionState = remember { mutableLongStateOf(playerConnection.player.currentPosition.coerceAtLeast(0L)) }
    LaunchedEffect(mediaMetadata?.id, isPlaying, isCasting) {
        if (!isCasting) {
            positionState.longValue = playerConnection.player.currentPosition.coerceAtLeast(0L)
            while (isActive && isPlaying) {
                positionState.longValue = playerConnection.player.currentPosition.coerceAtLeast(0L)
                delay(250L)
            }
        }
    }
    val effectivePosition by remember {
        derivedStateOf {
            if (isCasting) castPosition else positionState.longValue
        }
    }

    val (ambientOrientationMode, onAmbientOrientationModeChange) = rememberEnumPreference(
        key = AmbientOrientationModeKey,
        defaultValue = AmbientOrientationMode.LANDSCAPE,
    )
    val artworkMorphEnabled by rememberPreference(ArtworkMorphEnabledKey, defaultValue = false)
    val activeBlendDurationMs by playerConnection.activeBlendDurationMs.collectAsState()
    val ambientCrossfadeMillis = remember(activeBlendDurationMs) {
        activeBlendDurationMs.takeIf { it > 0L }?.coerceIn(450L, 8_000L)?.toInt() ?: 450
    }
    val ambientRenderTier by RenderQualityController.tier.collectAsState()
    val ambientPreloadUrls = remember(mediaMetadata?.id) {
        val p = playerConnection.player
        val timeline = p.currentTimeline
        val idx = p.currentMediaItemIndex
        if (timeline.isEmpty || idx == androidx.media3.common.C.INDEX_UNSET) {
            emptyList()
        } else {
            val prevIdx = timeline.getPreviousWindowIndex(idx, androidx.media3.common.Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            val nextIdx = timeline.getNextWindowIndex(idx, androidx.media3.common.Player.REPEAT_MODE_OFF, p.shuffleModeEnabled)
            listOfNotNull(
                prevIdx.takeIf { it != androidx.media3.common.C.INDEX_UNSET }
                    ?.let { runCatching { p.getMediaItemAt(it).mediaMetadata.artworkUri?.toString()?.resize(1200, 1200) }.getOrNull() },
                nextIdx.takeIf { it != androidx.media3.common.C.INDEX_UNSET }
                    ?.let { runCatching { p.getMediaItemAt(it).mediaMetadata.artworkUri?.toString()?.resize(1200, 1200) }.getOrNull() },
            ).distinct()
        }
    }

    // Capture the phone's orientation ONCE on entering Ambient Mode so toggling between
    // Landscape and Portrait inside Ambient Mode always restores the original orientation on exit.
    val entryOrientation = remember {
        (context as? Activity)?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }
    DisposableEffect(Unit) {
        val activity = context as? Activity
        val window = activity?.window
        var windowInsetsController: WindowInsetsControllerCompat? = null
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
            windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            activity?.requestedOrientation = entryOrientation
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                windowInsetsController?.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(ambientOrientationMode) {
        val activity = context as? Activity
        activity?.requestedOrientation = if (ambientOrientationMode == AmbientOrientationMode.PORTRAIT) {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    BackHandler {
        navController.popBackStack()
    }

    var swipeThresholdX by remember { mutableStateOf(0f) }
    var swipeThresholdY by remember { mutableStateOf(0f) }
    var controlsOpen by remember { mutableStateOf(false) }
    val audioManager = remember(context) {
        context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager
    }

    LaunchedEffect(controlsOpen) {
        if (controlsOpen) {
            delay(4000L)
            controlsOpen = false
        }
    }

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val defaultPlayerTheme by rememberEnumPreference(
        key = DefaultPlayerThemeKey,
        defaultValue = DefaultPlayerTheme.MESH,
    )
    val defaultMeshIntensity by rememberPreference(
        key = DefaultMeshIntensityKey,
        defaultValue = 1.0f,
    )
    val defaultLyricsQueueBlur by rememberPreference(
        key = DefaultLyricsQueueBlurKey,
        defaultValue = false,
    )
    val defaultBackdropCrossfadeMs by rememberPreference(
        key = DefaultBackdropCrossfadeMsKey,
        defaultValue = 900,
    )

    val backgroundThumbnailUrl = mediaMetadata?.thumbnailUrl
        ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()

    val fallbackSurfaceColor = MaterialTheme.colorScheme.surface
    var gradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }
    LaunchedEffect(mediaMetadata?.id, backgroundThumbnailUrl, defaultPlayerTheme) {
        val url = backgroundThumbnailUrl
        if (!url.isNullOrBlank()) {
            val coverPalette = AlbumThemeRepository.getCached(url)
                ?: AlbumThemeRepository.getPalette(context, url)
            gradientColors = coverPalette.toGradientColors(fallbackSurfaceColor)
        } else {
            gradientColors = emptyList()
        }
    }

    val (ambientLayoutStyle, onAmbientLayoutStyleChange) = rememberEnumPreference(
        key = AmbientLayoutStyleKey,
        defaultValue = AmbientLayoutStyle.CARD,
    )
    // Always match the Full Player's backdrop/mesh theme automatically.
    val effectiveAmbientTheme = defaultPlayerTheme

    val isAmbientLivingMesh = !isNothing && (
        effectiveAmbientTheme == DefaultPlayerTheme.LIVING_MESH ||
            effectiveAmbientTheme == DefaultPlayerTheme.MESH
        )
    var motionArtFrame by remember(mediaMetadata?.id) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    val ambientFrameSampler: ((android.graphics.Bitmap) -> Unit)? = if (isAmbientLivingMesh) {
        { bmp ->
            val img = bmp.asImageBitmap()
            motionArtFrame = img
        }
    } else {
        null
    }

    val dataSaverEnabled by rememberPreference(
        key = DataSaverEnabledKey,
        defaultValue = false,
    )
    val enableCanvasPref by rememberPreference(
        key = MotionArtEnabledKey,
        defaultValue = false,
    )
    val enableCanvas = if (dataSaverEnabled) false else enableCanvasPref
    val canvasSource by rememberEnumPreference(
        key = MotionArtSourceKey,
        defaultValue = MotionArtSource.AUTO,
    )
    val ambientAlbumArtist = mediaMetadata?.album?.id?.let {
        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
            ?.album?.artists?.firstOrNull()?.name
    }
    val ambientCanvas = rememberTrackMotionArt(
        mediaId = mediaMetadata?.id,
        songTitle = mediaMetadata?.title,
        artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
        albumName = mediaMetadata?.album?.title,
        canvasSource = canvasSource,
        enabled = enableCanvas,
        albumArtistName = ambientAlbumArtist,
    )
    var isAmbientCanvasReady by remember(mediaMetadata?.id, ambientCanvas?.animated, ambientCanvas?.videoUrl) {
        mutableStateOf(false)
    }
    val ambientStaticArtAlpha by animateFloatAsState(
        targetValue = if (enableCanvas && ambientCanvas != null && isAmbientCanvasReady) 0f else 1f,
        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
        label = "ambientStaticArtAlpha",
    )
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val artistLine = remember(mediaMetadata?.artists) {
        mediaMetadata?.artists?.joinToString(", ") { it.name }.orEmpty()
    }

    val hasAmbientMorph = immersiveMotionMorph && enableCanvas && ambientCanvas != null && !isNothing
    val ambientBurnProgress = if (ambientCardMorphed) ambientCardMorphProgress else (1f - ambientCardMorphProgress)
    val isAmbientBurnRendering = ambientBurnActive && hasAmbientMorph &&
        ambientBurnProgress < 0.998f
    val precomputedMesh = if (!isNothing && (effectiveAmbientTheme == DefaultPlayerTheme.MESH || hasAmbientMorph)) {
        rememberArtworkMesh(
            artworkUrl = backgroundThumbnailUrl,
            vibranceMultiplier = defaultMeshIntensity,
        )
    } else {
        null
    }
    val meshLuminance = remember(precomputedMesh) {
        computeImageLuminance(precomputedMesh)
    }
    val rawBackdropLuminance = remember(
        meshLuminance,
        gradientColors,
        effectiveAmbientTheme,
        defaultLyricsQueueBlur,
        isNothing,
    ) {
        if (isNothing) {
            0.08f
        } else {
            val baseLuma = when (effectiveAmbientTheme) {
                DefaultPlayerTheme.MESH,
                DefaultPlayerTheme.LIVING_MESH -> meshLuminance ?: computeGradientLuminance(gradientColors)
                DefaultPlayerTheme.LEGACY,
                DefaultPlayerTheme.SIMPLE -> computeGradientLuminance(gradientColors)
            }
            val usesBlurScrim = when (effectiveAmbientTheme) {
                DefaultPlayerTheme.MESH,
                DefaultPlayerTheme.LIVING_MESH -> false
                DefaultPlayerTheme.SIMPLE -> true
                DefaultPlayerTheme.LEGACY -> false
            }
            if (usesBlurScrim) baseLuma * 0.52f else baseLuma
        }
    }
    val backdropLuminance by animateFloatAsState(
        targetValue = rawBackdropLuminance,
        animationSpec = tween(durationMillis = 500, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
        label = "ambientBackdropLuminance",
    )

    val primaryTextColor = if (isNothing) nothingTokens.textPrimary else Color.White.copy(alpha = 0.92f)
    val secondaryTextColor = when {
        isNothing && effectiveIsPlaying -> NothingRed
        isNothing -> nothingTokens.textSecondary
        else -> Color.White.copy(alpha = 0.72f)
    }

    CompositionLocalProvider(
        LocalDefaultChrome provides false,
        LocalChromeSoftened provides false,
        LocalDefaultGradientColors provides gradientColors,
        LocalBackdropLuminance provides backdropLuminance,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isNothing) nothingTokens.canvas else FallbackBackdropColor)
                .pointerInput(canSkipPrevious, canSkipNext) {
                    detectDragGestures(
                        onDragEnd = {
                            if (abs(swipeThresholdX) > 150f && abs(swipeThresholdX) > abs(swipeThresholdY)) {
                                if (swipeThresholdX > 0 && canSkipPrevious) {
                                    playerConnection.player.seekToPreviousMediaItem()
                                } else if (swipeThresholdX < 0 && canSkipNext) {
                                    playerConnection.player.seekToNext()
                                }
                            }
                            swipeThresholdX = 0f
                            swipeThresholdY = 0f
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            swipeThresholdX += dragAmount.x
                            swipeThresholdY += dragAmount.y

                            if (abs(dragAmount.y) > 10f && abs(dragAmount.y) > abs(dragAmount.x)) {
                                val currentVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                if (dragAmount.y < 0 && currentVolume < maxVolume) {
                                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                                } else if (dragAmount.y > 0 && currentVolume > 0) {
                                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                                }
                                swipeThresholdY = 0f
                            }
                        }
                    )
                }
        ) {
            if (!isNothing) {
                val isAmbientMorphImmersive = hasAmbientMorph && !ambientCardMorphed
                val ambientBackdropTheme = if (isAmbientMorphImmersive) {
                    DefaultPlayerTheme.MESH
                } else {
                    effectiveAmbientTheme
                }
                if (isAmbientBurnRendering) {
                    val outgoingTheme = if (ambientCardMorphed) DefaultPlayerTheme.MESH else effectiveAmbientTheme
                    val incomingTheme = if (ambientCardMorphed) effectiveAmbientTheme else DefaultPlayerTheme.MESH
                    DefaultPlayerBackdrop(
                        artworkUrl = backgroundThumbnailUrl,
                        gradientColors = gradientColors,
                        p = { 1f },
                        theme = outgoingTheme,
                        seamY = { 0f },
                        overlayOpen = true,
                        blurOnOverlay = defaultLyricsQueueBlur &&
                            outgoingTheme != DefaultPlayerTheme.MESH &&
                            outgoingTheme != DefaultPlayerTheme.LIVING_MESH,
                        vibranceMultiplier = defaultMeshIntensity,
                        fadeDurationMs = 0,
                        reduceMotion = false,
                        trackKey = mediaMetadata?.id,
                        canvasActive = true,
                        precomputedMesh = precomputedMesh,
                        liveFrame = if (outgoingTheme == effectiveAmbientTheme && isAmbientLivingMesh) motionArtFrame else null,
                        modifier = Modifier.fillMaxSize(),
                    )
                    DefaultPlayerBackdrop(
                        artworkUrl = backgroundThumbnailUrl,
                        gradientColors = gradientColors,
                        p = { 1f },
                        theme = incomingTheme,
                        seamY = { 0f },
                        overlayOpen = true,
                        blurOnOverlay = defaultLyricsQueueBlur &&
                            incomingTheme != DefaultPlayerTheme.MESH &&
                            incomingTheme != DefaultPlayerTheme.LIVING_MESH,
                        vibranceMultiplier = defaultMeshIntensity,
                        fadeDurationMs = 0,
                        reduceMotion = false,
                        trackKey = mediaMetadata?.id,
                        canvasActive = true,
                        precomputedMesh = precomputedMesh,
                        liveFrame = if (incomingTheme == effectiveAmbientTheme && isAmbientLivingMesh) motionArtFrame else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .paperBurnRevealClip(
                                active = true,
                                progress = { ambientBurnProgress },
                            ),
                    )
                } else {
                    DefaultPlayerBackdrop(
                        artworkUrl = backgroundThumbnailUrl,
                        gradientColors = gradientColors,
                        p = { 1f },
                        theme = ambientBackdropTheme,
                        seamY = { 0f },
                        overlayOpen = true,
                        blurOnOverlay = defaultLyricsQueueBlur &&
                            ambientBackdropTheme != DefaultPlayerTheme.MESH &&
                            ambientBackdropTheme != DefaultPlayerTheme.LIVING_MESH,
                        vibranceMultiplier = defaultMeshIntensity,
                        fadeDurationMs = if (hasAmbientMorph) 1_200 else defaultBackdropCrossfadeMs,
                        reduceMotion = false,
                        trackKey = mediaMetadata?.id,
                        canvasActive = true,
                        precomputedMesh = precomputedMesh,
                        liveFrame = if (isAmbientLivingMesh) motionArtFrame else null,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            val effectiveAmbientLayout = if (hasAmbientMorph) {
                if (ambientCardMorphed) AmbientLayoutStyle.CARD else AmbientLayoutStyle.IMMERSIVE
            } else {
                ambientLayoutStyle
            }
            val renderAmbientLayout: @Composable (AmbientLayoutStyle, Modifier) -> Unit = { layoutStyle, layerMod ->
                Box(modifier = layerMod.fillMaxSize()) {
                    if (layoutStyle == AmbientLayoutStyle.IMMERSIVE) {
                // Immersive (Ambient) mode: edge-to-edge artwork + Motion Art + progressive Haze blur
                // paired simultaneously with synced InlineLyricsView.
                val ambientHazeState = remember { HazeState() }
                val fadeBaseColor = if (isNothing) {
                    nothingTokens.canvas
                } else {
                    gradientColors.firstOrNull()?.copy(alpha = 1f) ?: FallbackBackdropColor
                }

                if (isLandscape) {
                    // Landscape: Artwork on the left fading smoothly via true alpha mask directly into
                    // the live animated backdrop mesh (MESH / LIVING_MESH / GRADIENT) underneath.
                    Box(modifier = Modifier.fillMaxSize()) {
                        val hasAmbientCanvas = enableCanvas && ambientCanvas != null
                        Box(
                            modifier = Modifier
                                .fillMaxHeight(1f)
                                .fillMaxWidth(0.58f)
                                .align(Alignment.CenterStart)
                                .graphicsLayer {
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(
                                        (12f * if (ambientCardMorphProgress >= 0.5f && immersiveMotionMorph && hasAmbientCanvas) 1f else 0f).dp,
                                    )
                                    clip = true
                                }
                                .then(
                                    if (!hasAmbientCanvas) {
                                        Modifier.artworkRightFade { ambientFadeFraction }
                                    } else {
                                        Modifier
                                    }
                                )
                                .hazeSource(state = ambientHazeState)
                                .pointerInput(immersiveMotionMorph, hasAmbientCanvas) {
                                    detectTapGestures(
                                        onTap = { controlsOpen = !controlsOpen },
                                        onDoubleTap = { playerConnection.togglePlayPause() },
                                        onLongPress = {
                                            if (immersiveMotionMorph && hasAmbientCanvas) {
                                                ambientHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                ambientBurnActive = true
                                                ambientCardMorphed = !ambientCardMorphed
                                            }
                                        },
                                    )
                                }
                            ) {
                                AsyncImage(
                                    model = backgroundThumbnailUrl,
                                    contentDescription = "Album Art",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = ambientStaticArtAlpha }
                                        .then(
                                            if (hasAmbientCanvas) {
                                                Modifier.artworkRightFade { ambientFadeFraction }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                )
                                if (hasAmbientCanvas && (!immersiveMotionMorph || ambientCardMorphProgress < 0.5f)) {
                                    MotionArtPlayer(
                                        primaryUrl = ambientCanvas.animated,
                                        fallbackUrl = ambientCanvas.videoUrl,
                                        isPlaying = effectiveIsPlaying && (!immersiveMotionMorph || ambientCardMorphProgress < 0.5f),
                                        surfaceTag = "ambient_immersive_land",
                                        fadeRightFraction = ambientFadeFraction,
                                        onReadyChanged = { isAmbientCanvasReady = it },
                                        onFrameSampled = ambientFrameSampler,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            if (artworkMorphEnabled) {
                                ArtworkMorphHost(
                                    contentKey = mediaMetadata?.id,
                                    artworkUrl = backgroundThumbnailUrl?.resize(1200, 1200),
                                    enabled = true,
                                    tier = ambientRenderTier,
                                    crossfadeMillis = ambientCrossfadeMillis,
                                    preloadUrls = ambientPreloadUrls,
                                    aberration = if (isNothing) 0f else 0.35f,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = ambientStaticArtAlpha }
                                        .then(
                                            if (hasAmbientCanvas) {
                                                Modifier.artworkRightFade { ambientFadeFraction }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                )
                            }
                        }

                        // Subtle translucent scrim for lyrics readability without blocking Living Mesh / Mesh.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0.0f to Color.Transparent,
                                        0.42f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.24f),
                                    )
                                )
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .safeDrawingPadding(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(0.46f)
                                    .fillMaxHeight()
                                    .padding(horizontal = 28.dp, vertical = 24.dp)
                                    .pointerInput(Unit) {
                                        detectTapGestures(
                                            onTap = { controlsOpen = !controlsOpen },
                                            onDoubleTap = { playerConnection.togglePlayPause() },
                                        )
                                    },
                                contentAlignment = Alignment.BottomStart,
                            ) {
                                val softShadow = Shadow(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 10f,
                                )
                                Column(
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = mediaMetadata?.title ?: "Nothing playing",
                                        style = (if (isNothing) {
                                            MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = NothingFonts.DotMatrix,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        } else {
                                            MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                        }).copy(shadow = if (isNothing) null else softShadow),
                                        color = primaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    if (artistLine.isNotBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = artistLine,
                                            style = (if (isNothing) {
                                                MaterialTheme.typography.bodyMedium.copy(fontFamily = NothingFonts.Sans)
                                            } else {
                                                MaterialTheme.typography.bodyMedium
                                            }).copy(shadow = if (isNothing) null else softShadow),
                                            color = secondaryTextColor,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .weight(0.54f)
                                    .fillMaxHeight()
                                    .padding(start = 12.dp, end = 28.dp, top = 24.dp, bottom = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                InlineLyricsView(
                                    mediaMetadata = mediaMetadata,
                                    showLyrics = true,
                                    positionProvider = { effectivePosition },
                                    onRevealControls = { controlsOpen = true },
                                    onHideControls = { controlsOpen = !controlsOpen },
                                    controlsOpen = controlsOpen,
                                    onSetControlsOpen = { controlsOpen = it },
                                    showActionButtons = false,
                                )
                            }
                        }
                    }
                } else {
                    // Portrait: Full-width artwork on top fading smoothly via true alpha mask directly into
                    // the live animated backdrop mesh (MESH / LIVING_MESH / GRADIENT) underneath.
                    Box(modifier = Modifier.fillMaxSize()) {
                        val hasAmbientCanvas = enableCanvas && ambientCanvas != null
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .fillMaxHeight(0.56f)
                                .align(Alignment.TopCenter)
                                .graphicsLayer {
                                    shape = androidx.compose.foundation.shape.RoundedCornerShape(
                                        (12f * if (ambientCardMorphProgress >= 0.5f && immersiveMotionMorph && hasAmbientCanvas) 1f else 0f).dp,
                                    )
                                    clip = true
                                }
                                .then(
                                    if (!hasAmbientCanvas) {
                                        Modifier.artworkBottomFade { ambientFadeFraction }
                                    } else {
                                        Modifier
                                    }
                                )
                                .hazeSource(state = ambientHazeState)
                                .pointerInput(immersiveMotionMorph, hasAmbientCanvas) {
                                    detectTapGestures(
                                        onTap = { controlsOpen = !controlsOpen },
                                        onDoubleTap = { playerConnection.togglePlayPause() },
                                        onLongPress = {
                                            if (immersiveMotionMorph && hasAmbientCanvas) {
                                                ambientHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                ambientBurnActive = true
                                                ambientCardMorphed = !ambientCardMorphed
                                            }
                                        },
                                    )
                                }
                        ) {
                            AsyncImage(
                                model = backgroundThumbnailUrl,
                                contentDescription = "Album Art",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = ambientStaticArtAlpha }
                                    .then(
                                        if (hasAmbientCanvas) {
                                            Modifier.artworkBottomFade { ambientFadeFraction }
                                        } else {
                                            Modifier
                                        }
                                    ),
                            )
                            if (hasAmbientCanvas && (!immersiveMotionMorph || ambientCardMorphProgress < 0.5f)) {
                                MotionArtPlayer(
                                    primaryUrl = ambientCanvas.animated,
                                    fallbackUrl = ambientCanvas.videoUrl,
                                    isPlaying = effectiveIsPlaying && (!immersiveMotionMorph || ambientCardMorphProgress < 0.5f),
                                    surfaceTag = "ambient_immersive_port",
                                    fadeBottomFraction = ambientFadeFraction,
                                    onReadyChanged = { isAmbientCanvasReady = it },
                                    onFrameSampled = ambientFrameSampler,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (artworkMorphEnabled) {
                                ArtworkMorphHost(
                                    contentKey = mediaMetadata?.id,
                                    artworkUrl = backgroundThumbnailUrl?.resize(1200, 1200),
                                    enabled = true,
                                    tier = ambientRenderTier,
                                    crossfadeMillis = ambientCrossfadeMillis,
                                    preloadUrls = ambientPreloadUrls,
                                    aberration = if (isNothing) 0f else 0.35f,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer { alpha = ambientStaticArtAlpha }
                                        .then(
                                            if (hasAmbientCanvas) {
                                                Modifier.artworkBottomFade { ambientFadeFraction }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                )
                            }
                        }

                        // Subtle translucent scrim for lyrics readability without blocking Living Mesh / Mesh.
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.40f to Color.Transparent,
                                        1.0f to Color.Black.copy(alpha = 0.28f),
                                    )
                                )
                        )

                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .safeDrawingPadding()
                                .padding(horizontal = 24.dp, vertical = 16.dp),
                        ) {
                            Spacer(modifier = Modifier.weight(0.40f))
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = mediaMetadata?.title ?: "Nothing playing",
                                    style = if (isNothing) {
                                        MaterialTheme.typography.titleLarge.copy(
                                            fontFamily = NothingFonts.DotMatrix,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    } else {
                                        MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                                    },
                                    color = primaryTextColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                                if (artistLine.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = artistLine,
                                        style = if (isNothing) {
                                            MaterialTheme.typography.bodyMedium.copy(fontFamily = NothingFonts.Sans)
                                        } else {
                                            MaterialTheme.typography.bodyMedium
                                        },
                                        color = secondaryTextColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Box(
                                modifier = Modifier
                                    .weight(0.60f)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                InlineLyricsView(
                                    mediaMetadata = mediaMetadata,
                                    showLyrics = true,
                                    positionProvider = { effectivePosition },
                                    onRevealControls = { controlsOpen = true },
                                    onHideControls = { controlsOpen = !controlsOpen },
                                    controlsOpen = controlsOpen,
                                    onSetControlsOpen = { controlsOpen = it },
                                    showActionButtons = false,
                                )
                            }
                        }
                    }
                }
            } else if (isLandscape) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(horizontal = 32.dp, vertical = 20.dp)
                                .pointerInput(hasAmbientMorph) {
                                    detectTapGestures(
                                        onTap = { controlsOpen = !controlsOpen },
                                        onDoubleTap = { playerConnection.togglePlayPause() },
                                        onLongPress = {
                                            if (hasAmbientMorph) {
                                                ambientHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                ambientBurnActive = true
                                                ambientCardMorphed = !ambientCardMorphed
                                            }
                                        },
                                    )
                                },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight(0.84f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(20.dp))
                        ) {
                            AsyncImage(
                                model = backgroundThumbnailUrl,
                                contentDescription = "Album Art",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = ambientStaticArtAlpha },
                            )
                            if (enableCanvas && ambientCanvas != null) {
                                MotionArtPlayer(
                                    primaryUrl = ambientCanvas.animated,
                                    fallbackUrl = ambientCanvas.videoUrl,
                                    isPlaying = effectiveIsPlaying,
                                    surfaceTag = "ambient_card_land",
                                    onReadyChanged = { isAmbientCanvasReady = it },
                                    onFrameSampled = ambientFrameSampler,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (artworkMorphEnabled) {
                                ArtworkMorphHost(
                                    contentKey = mediaMetadata?.id,
                                    artworkUrl = backgroundThumbnailUrl?.resize(1200, 1200),
                                    enabled = true,
                                    tier = ambientRenderTier,
                                    crossfadeMillis = ambientCrossfadeMillis,
                                    preloadUrls = ambientPreloadUrls,
                                    aberration = if (isNothing) 0f else 0.35f,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = mediaMetadata?.title ?: "Nothing playing",
                            style = if (isNothing) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = NothingFonts.DotMatrix,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (artistLine.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = artistLine,
                                style = if (isNothing) {
                                    MaterialTheme.typography.bodySmall.copy(fontFamily = NothingFonts.Sans)
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = 16.dp, end = 32.dp, top = 28.dp, bottom = 28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        InlineLyricsView(
                            mediaMetadata = mediaMetadata,
                            showLyrics = true,
                            positionProvider = { effectivePosition },
                            onRevealControls = { controlsOpen = true },
                            onHideControls = { controlsOpen = !controlsOpen },
                            controlsOpen = controlsOpen,
                            onSetControlsOpen = { controlsOpen = it },
                            showActionButtons = false,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding()
                        .padding(horizontal = 24.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.48f)
                            .fillMaxWidth()
                                .pointerInput(hasAmbientMorph) {
                                    detectTapGestures(
                                        onTap = { controlsOpen = !controlsOpen },
                                        onDoubleTap = { playerConnection.togglePlayPause() },
                                        onLongPress = {
                                            if (hasAmbientMorph) {
                                                ambientHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                ambientBurnActive = true
                                                ambientCardMorphed = !ambientCardMorphed
                                            }
                                        },
                                    )
                                },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.88f)
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(20.dp))
                        ) {
                            AsyncImage(
                                model = backgroundThumbnailUrl,
                                contentDescription = "Album Art",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer { alpha = ambientStaticArtAlpha },
                            )
                            if (enableCanvas && ambientCanvas != null) {
                                MotionArtPlayer(
                                    primaryUrl = ambientCanvas.animated,
                                    fallbackUrl = ambientCanvas.videoUrl,
                                    isPlaying = effectiveIsPlaying,
                                    surfaceTag = "ambient_card_port",
                                    onReadyChanged = { isAmbientCanvasReady = it },
                                    onFrameSampled = ambientFrameSampler,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            if (artworkMorphEnabled) {
                                ArtworkMorphHost(
                                    contentKey = mediaMetadata?.id,
                                    artworkUrl = backgroundThumbnailUrl?.resize(1200, 1200),
                                    enabled = true,
                                    tier = ambientRenderTier,
                                    crossfadeMillis = ambientCrossfadeMillis,
                                    preloadUrls = ambientPreloadUrls,
                                    aberration = if (isNothing) 0f else 0.35f,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Text(
                            text = mediaMetadata?.title ?: "Nothing playing",
                            style = if (isNothing) {
                                MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = NothingFonts.DotMatrix,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            } else {
                                MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                            },
                            color = primaryTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (artistLine.isNotBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = artistLine,
                                style = if (isNothing) {
                                    MaterialTheme.typography.bodySmall.copy(fontFamily = NothingFonts.Sans)
                                } else {
                                    MaterialTheme.typography.bodySmall
                                },
                                color = secondaryTextColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(0.52f)
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        InlineLyricsView(
                            mediaMetadata = mediaMetadata,
                            showLyrics = true,
                            positionProvider = { effectivePosition },
                            onRevealControls = { controlsOpen = true },
                            onHideControls = { controlsOpen = !controlsOpen },
                            controlsOpen = controlsOpen,
                            onSetControlsOpen = { controlsOpen = it },
                            showActionButtons = false,
                        )
                    }
                }
            }
                }
            }

            if (isAmbientBurnRendering) {
                val outgoingLayout = if (ambientCardMorphed) AmbientLayoutStyle.IMMERSIVE else AmbientLayoutStyle.CARD
                val incomingLayout = if (ambientCardMorphed) AmbientLayoutStyle.CARD else AmbientLayoutStyle.IMMERSIVE
                renderAmbientLayout(outgoingLayout, Modifier)
                renderAmbientLayout(
                    incomingLayout,
                    Modifier.paperBurnRevealClip(
                        active = true,
                        progress = { ambientBurnProgress },
                    ),
                )
                if (ambientBurnProgress > 0.002f) {
                    PaperBurnMorphOverlay(
                        progress = { ambientBurnProgress },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            } else {
                renderAmbientLayout(effectiveAmbientLayout, Modifier)
            }

            AnimatedVisibility(
                visible = controlsOpen,
                enter = fadeIn(pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec),
                exit = fadeOut(pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(12.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (!isNothing) {
                        IconButton(
                            onClick = {
                                val nextStyle = if (ambientLayoutStyle == AmbientLayoutStyle.CARD) {
                                    AmbientLayoutStyle.IMMERSIVE
                                } else {
                                    AmbientLayoutStyle.CARD
                                }
                                onAmbientLayoutStyleChange(nextStyle)
                                if (hasAmbientMorph) {
                                    ambientBurnActive = true
                                    ambientCardMorphed = nextStyle == AmbientLayoutStyle.CARD
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(
                                    if (effectiveAmbientLayout == AmbientLayoutStyle.IMMERSIVE) {
                                        R.drawable.album
                                    } else {
                                        R.drawable.fullscreen
                                    }
                                ),
                                contentDescription = "Toggle Ambient layout",
                                tint = primaryTextColor,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            val next = if (ambientOrientationMode == AmbientOrientationMode.PORTRAIT) {
                                AmbientOrientationMode.LANDSCAPE
                            } else {
                                AmbientOrientationMode.PORTRAIT
                            }
                            onAmbientOrientationModeChange(next)
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ScreenRotation,
                            contentDescription = if (ambientOrientationMode == AmbientOrientationMode.PORTRAIT) {
                                "Switch Ambient Mode to Landscape"
                            } else {
                                "Switch Ambient Mode to Portrait"
                            },
                            tint = primaryTextColor,
                        )
                    }
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = "Exit Ambient Mode",
                            tint = primaryTextColor,
                        )
                    }
                }
            }

        }
    }
}
