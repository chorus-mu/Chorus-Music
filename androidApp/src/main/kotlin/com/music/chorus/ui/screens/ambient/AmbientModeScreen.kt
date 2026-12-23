package pushkar.chorus.music.ui.screens.ambient

import android.app.Activity
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.LockscreenAodColorMode
import pushkar.chorus.music.constants.LockscreenAodColorModeKey
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockAlignmentKey
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockColorModeKey
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontFamilyKey
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import pushkar.chorus.music.constants.LockscreenClockFontStyleKey
import pushkar.chorus.music.constants.LockscreenClockStyle
import pushkar.chorus.music.constants.LockscreenClockStyleKey
import pushkar.chorus.music.constants.ReduceDynamicBlurKey
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.ui.player.DefaultPlayerBackdrop
import pushkar.chorus.music.ui.player.FallbackBackdropColor
import pushkar.chorus.music.ui.player.InlineLyricsView
import pushkar.chorus.music.ui.player.LocalBackdropLuminance
import pushkar.chorus.music.ui.player.LocalChromeSoftened
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.LocalDefaultGradientColors
import pushkar.chorus.music.ui.player.computeGradientLuminance
import pushkar.chorus.music.ui.player.computeImageLuminance
import pushkar.chorus.music.ui.player.rememberArtworkMesh
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenClock
import pushkar.chorus.music.ui.screens.lockscreen.burnInProtection
import pushkar.chorus.music.ui.screens.lockscreen.rememberLockscreenPalette
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.abs

@Composable
fun AmbientModeScreen(navController: NavController) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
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

    DisposableEffect(Unit) {
        val activity = context as? Activity
        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        val window = activity?.window
        var windowInsetsController: WindowInsetsControllerCompat? = null
        if (window != null) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            windowInsetsController = WindowInsetsControllerCompat(window, window.decorView)
            windowInsetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())
        }

        onDispose {
            activity?.requestedOrientation = originalOrientation
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                windowInsetsController?.show(WindowInsetsCompat.Type.systemBars())
            }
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
        defaultValue = true,
    )
    val defaultBackdropCrossfadeMs by rememberPreference(
        key = DefaultBackdropCrossfadeMsKey,
        defaultValue = 900,
    )
    val reduceDynamicBlur by rememberPreference(
        key = ReduceDynamicBlurKey,
        defaultValue = false,
    )

    val clockStyle by rememberEnumPreference(LockscreenClockStyleKey, defaultValue = LockscreenClockStyle.IOS)
    val aodColorMode by rememberEnumPreference(LockscreenAodColorModeKey, defaultValue = LockscreenAodColorMode.ALBUM_COLORED)
    val clockFontFamily by rememberEnumPreference(LockscreenClockFontFamilyKey, defaultValue = LockscreenClockFontFamily.SYSTEM)
    val clockFontStyle by rememberEnumPreference(LockscreenClockFontStyleKey, defaultValue = LockscreenClockFontStyle.BOLD)
    val clockColorMode by rememberEnumPreference(LockscreenClockColorModeKey, defaultValue = LockscreenClockColorMode.ALBUM_ADAPTIVE)
    val clockAlignment by rememberEnumPreference(LockscreenClockAlignmentKey, defaultValue = LockscreenClockAlignment.CENTER)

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

    val precomputedMesh = if (!isNothing && defaultPlayerTheme == DefaultPlayerTheme.MESH) {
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
        defaultPlayerTheme,
        defaultLyricsQueueBlur,
        isNothing,
    ) {
        if (isNothing) {
            0.08f
        } else {
            val baseLuma = when (defaultPlayerTheme) {
                DefaultPlayerTheme.MESH -> meshLuminance ?: computeGradientLuminance(gradientColors)
                DefaultPlayerTheme.LEGACY,
                DefaultPlayerTheme.SIMPLE -> computeGradientLuminance(gradientColors)
            }
            val usesBlurScrim = when (defaultPlayerTheme) {
                DefaultPlayerTheme.MESH -> false
                DefaultPlayerTheme.SIMPLE -> true
                DefaultPlayerTheme.LEGACY -> false
            }
            if (usesBlurScrim) baseLuma * 0.52f else baseLuma
        }
    }
    val backdropLuminance by animateFloatAsState(
        targetValue = rawBackdropLuminance,
        animationSpec = tween(durationMillis = 500, easing = FastOutSlowInEasing),
        label = "ambientBackdropLuminance",
    )

    val palette = rememberLockscreenPalette(
        trackId = mediaMetadata?.id,
        artworkUrl = backgroundThumbnailUrl,
        isAodActive = isNothing,
    )

    val primaryTextColor = if (isNothing) nothingTokens.textPrimary else Color.White.copy(alpha = 0.92f)
    val secondaryTextColor = when {
        isNothing && effectiveIsPlaying -> NothingRed
        isNothing -> nothingTokens.textSecondary
        else -> Color.White.copy(alpha = 0.72f)
    }
    val clockColorOverride = when {
        isNothing -> nothingTokens.textPrimary.copy(alpha = 0.88f)
        aodColorMode == LockscreenAodColorMode.WHITE -> Color.White
        else -> null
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
                DefaultPlayerBackdrop(
                    artworkUrl = backgroundThumbnailUrl,
                    gradientColors = gradientColors,
                    p = { 1f },
                    theme = defaultPlayerTheme,
                    seamY = { 0f },
                    overlayOpen = true,
                    blurOnOverlay = defaultLyricsQueueBlur && defaultPlayerTheme != DefaultPlayerTheme.MESH,
                    vibranceMultiplier = defaultMeshIntensity,
                    fadeDurationMs = defaultBackdropCrossfadeMs,
                    reduceMotion = reduceDynamicBlur,
                    trackKey = mediaMetadata?.id,
                    precomputedMesh = precomputedMesh,
                    modifier = Modifier.fillMaxSize(),
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .burnInProtection(enabled = true)
                    .safeDrawingPadding(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 32.dp, vertical = 12.dp)
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onTap = { controlsOpen = !controlsOpen },
                                onDoubleTap = { playerConnection.togglePlayPause() },
                            )
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    LockscreenClock(
                        clockStyle = clockStyle,
                        palette = palette,
                        customFontFamily = clockFontFamily,
                        customFontStyle = clockFontStyle,
                        customColorMode = clockColorMode,
                        customAlignment = clockAlignment,
                        customShowSeconds = false,
                        colorOverride = clockColorOverride,
                        isAodMode = true,
                        previewScaleFactor = 0.56f,
                    )
                    Spacer(Modifier.height(8.dp))
                    AsyncImage(
                        model = backgroundThumbnailUrl,
                        contentDescription = "Album Art",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxHeight(0.62f)
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(18.dp))
                    )
                    Spacer(Modifier.height(8.dp))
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
                    val artistLine = mediaMetadata?.artists?.joinToString(", ") { it.name }.orEmpty()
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

            AnimatedVisibility(
                visible = controlsOpen,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(180)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .safeDrawingPadding()
                    .padding(12.dp),
            ) {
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
