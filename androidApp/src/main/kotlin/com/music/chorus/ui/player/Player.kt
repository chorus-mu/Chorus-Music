package pushkar.chorus.music.ui.player

import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.utils.containSheetGestures
import pushkar.chorus.music.ui.utils.navigateToAlbum
import pushkar.chorus.music.ui.utils.revealLyricsControlsOnTap

import androidx.activity.compose.BackHandler
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.WindowManager
import android.widget.Toast
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.IconButton
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.produceState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import coil3.size.Size as CoilSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ArtworkMorphEnabledKey
import pushkar.chorus.music.constants.ImmersiveMotionMorphKey
import pushkar.chorus.music.constants.AudioQuality
import pushkar.chorus.music.constants.AudioQualityKey
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyle
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.FullScreenLyricsKey
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyleKey
import pushkar.chorus.music.constants.PlayerHorizontalPadding
import pushkar.chorus.music.constants.QueuePeekHeight
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.constants.ThumbnailCornerRadius

import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.extensions.SwipeGesture
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.extensions.toggleRepeatMode
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.chorusmusic.getConnectedBluetoothDeviceName
import pushkar.chorus.music.chorusmusic.isBuds
import pushkar.chorus.music.chorusmusic.isSpeaker
import pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet
import android.graphics.Bitmap
import pushkar.chorus.music.constants.PlayerStaticColorKey
import pushkar.chorus.music.constants.PlayerGradientStopsKey
import pushkar.chorus.music.constants.PlayerGradientAngleKey
import pushkar.chorus.music.ui.theme.decodeGradientStops
import pushkar.chorus.music.ui.theme.tiltedGradient
import pushkar.chorus.music.ui.component.BottomSheet
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.CastButton
import pushkar.chorus.music.ui.component.ChorusSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.ResizableIconButton
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.component.rememberBottomSheetState
import pushkar.chorus.music.ui.menu.PlayerMenu
import pushkar.chorus.music.ui.component.VolumeSlider
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.ui.utils.ShowOffsetDialog
import pushkar.chorus.music.ui.utils.rememberIsForeground
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.isLocalMediaId
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt
import pushkar.chorus.music.ui.component.Icon as MIcon
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.DefaultLoadControl
import android.view.TextureView
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import pushkar.chorus.music.applemotionart.AppleMusicMotionArtProvider
import pushkar.chorus.music.motionart.MotionArt
import pushkar.chorus.music.motionart.TidalMotionArtProvider
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.extensions.metadata
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.ui.player.MotionArtPlaybackCache
import pushkar.chorus.music.ui.player.normalizeCanvasArtistName
import pushkar.chorus.music.ui.player.normalizeCanvasSongTitle
import pushkar.chorus.music.chorusmotionart.ChorusMotionArtProvider
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Size

internal data class WavyShape(
    val sides: Int,
    val indent: Float,
    val rotationDegrees: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val maxRadiusX = size.width / 2f
        val maxRadiusY = size.height / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f

        val steps = 120
        val rotationRad = rotationDegrees * Math.PI / 180.0
        for (i in 0..steps) {
            val angle = i * Math.PI * 2 / steps
            val bumpAngle = angle - rotationRad
            val r = 1f - indent + indent * cos(sides * bumpAngle)
            val x = cx + maxRadiusX * r * cos(angle)
            val y = cy + maxRadiusY * r * sin(angle)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat())
            else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Composable
fun BottomSheetPlayer(
    state: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    navBarCollapseFraction: Float = 0f,
    pinnedCollapsedOffsetY: Density.() -> Float = { 0f },
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isForeground = rememberIsForeground()

    val showCodecOnPlayer by rememberPreference(pushkar.chorus.music.constants.ShowCodecOnPlayerKey, false)
    val hidePlayerSlider by rememberPreference(pushkar.chorus.music.constants.HidePlayerSliderKey, false)
    val artworkMorphEnabled by rememberPreference(ArtworkMorphEnabledKey, defaultValue = false)
    val immersiveMotionMorph by rememberPreference(ImmersiveMotionMorphKey, defaultValue = false)
    val activeBlendDurationMs by playerConnection.activeBlendDurationMs.collectAsState()
    val isAutomixBlending = activeBlendDurationMs > 0L
    val artworkCrossfadeMillis = remember(activeBlendDurationMs) {
        activeBlendDurationMs.takeIf { it > 0L }?.coerceIn(450L, 8_000L)?.toInt() ?: 450
    }
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val trackChoreography = rememberTrackChoreography(mediaMetadata)
    val textMetadata = trackChoreography.text.value ?: mediaMetadata
    // During Automix or whenever artwork morphing is enabled, kick off artwork morph immediately
    // on Frame 0 so Next taps and immersive title/artist swipes never lag behind the playing song.
    val artworkMetadata = if (isAutomixBlending || artworkMorphEnabled) {
        mediaMetadata
    } else {
        trackChoreography.artwork.value ?: mediaMetadata
    }
    val detailMetadata = trackChoreography.detail.value ?: mediaMetadata
    val ambientMetadata = if (isAutomixBlending) mediaMetadata else (trackChoreography.ambient.value ?: mediaMetadata)

    val isLocalMedia = mediaMetadata?.id?.isLocalMediaId() == true

    val playerBackgroundPref by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GRADIENT
    )
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val playerBackground = if (isLocalMedia || isNothing) PlayerBackgroundStyle.DEFAULT else playerBackgroundPref
    val staticColor by rememberPreference(PlayerStaticColorKey, defaultValue = 0xFF1A1A1A.toInt())
    val gradientStopsRaw by rememberPreference(PlayerGradientStopsKey, defaultValue = "")
    val gradientStops = remember(gradientStopsRaw) { decodeGradientStops(gradientStopsRaw) }
    val gradientAngle by rememberPreference(PlayerGradientAngleKey, defaultValue = 90f)

    val playerStyle by rememberEnumPreference(
        key = PlayerStyleKey,
        defaultValue = PlayerStyle.DEFAULT
    )
    val defaultPlayerTheme by rememberEnumPreference(
        key = pushkar.chorus.music.constants.DefaultPlayerThemeKey,
        defaultValue = pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
    )
    val rawArtworkStyle by rememberEnumPreference(
        key = pushkar.chorus.music.constants.PlayerArtworkStyleKey,
        defaultValue = pushkar.chorus.music.constants.PlayerArtworkStyle.CARD
    )
    val artworkStyle = if (
        isNothing &&
        rawArtworkStyle != pushkar.chorus.music.constants.PlayerArtworkStyle.CARD &&
        rawArtworkStyle != pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED
    ) {
        pushkar.chorus.music.constants.PlayerArtworkStyle.CARD
    } else {
        rawArtworkStyle
    }
    val defaultMeshIntensity by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultMeshIntensityKey,
        defaultValue = 1.0f
    )
    val defaultLyricsQueueBlur by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey,
        defaultValue = false
    )
    val defaultBackdropCrossfadeMs by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey,
        defaultValue = 900
    )
    val playerButtonsStyle = PlayerButtonsStyle.DEFAULT

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }

    val dataSaverEnabled by rememberPreference(
        key = pushkar.chorus.music.constants.DataSaverEnabledKey,
        defaultValue = false
    )
    val enableCanvasPref by rememberPreference(MotionArtEnabledKey, false)
    val enableCanvas = if (dataSaverEnabled) false else enableCanvasPref
    val globalMotionArtSource by rememberEnumPreference(
        pushkar.chorus.music.constants.MotionArtSourceKey,
        pushkar.chorus.music.constants.MotionArtSource.AUTO,
    )
    val prewarmedAlbumArtist = mediaMetadata?.album?.id?.let {
        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
            ?.album?.artists?.firstOrNull()?.name
    }
    val prewarmedCanvas = rememberTrackMotionArt(
        mediaId = mediaMetadata?.id,
        songTitle = mediaMetadata?.title,
        artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
        albumName = mediaMetadata?.album?.title,
        canvasSource = globalMotionArtSource,
        enabled = enableCanvas,
        albumArtistName = prewarmedAlbumArtist,
    )
    val isPlayerExpandedForArbiter = !state.isCollapsed && !state.isDismissed
    val isFullBleedForArbiter = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED ||
        (immersiveMotionMorph && artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD)
    val isCanvasStyleForArbiter = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD ||
        artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED
    LaunchedEffect(isPlayerExpandedForArbiter, isFullBleedForArbiter, isCanvasStyleForArbiter) {
        MotionArtFocusArbiter.setFullPlayerState(
            expanded = isPlayerExpandedForArbiter,
            usesFullBleed = isFullBleedForArbiter,
            usesCanvasStyle = isCanvasStyleForArbiter,
        )
    }
    DisposableEffect(Unit) {
        onDispose {
            MotionArtFocusArbiter.setFullPlayerState(expanded = false, usesFullBleed = true)
        }
    }
    LaunchedEffect(prewarmedCanvas?.animated, prewarmedCanvas?.videoUrl, enableCanvas, artworkStyle, isPlayerExpandedForArbiter) {
        val isCanvasStyle = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD ||
            artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED
        if (!enableCanvas || !isCanvasStyle) return@LaunchedEffect
        val primary = prewarmedCanvas?.animated?.takeIf { it.isNotBlank() }
        val fallback = prewarmedCanvas?.videoUrl?.takeIf { it.isNotBlank() }
        val url = primary ?: fallback ?: return@LaunchedEffect
        val isPrimary = primary != null && url == primary
        val isFallback = fallback != null && url == fallback
        val activeTag = when {
            !isPlayerExpandedForArbiter -> "miniplayer"
            isFullBleedForArbiter -> "player_hero"
            else -> "player_card"
        }
        CanvasVideoEngine.prewarm(
            context = context,
            url = url,
            isPrimary = isPrimary,
            isFallback = isFallback,
            surfaceTag = activeTag,
        )
    }
    LaunchedEffect(mediaMetadata?.id, enableCanvas, globalMotionArtSource, artworkStyle, isPlayerExpandedForArbiter) {
        val isCanvasStyle = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD ||
            artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED
        if (!enableCanvas || !isCanvasStyle) return@LaunchedEffect
        val player = playerConnection.player
        val currentIdx = player.currentMediaItemIndex
        val count = player.mediaItemCount
        if (currentIdx < 0 || count <= 0) return@LaunchedEffect
        val activeTag = when {
            !isPlayerExpandedForArbiter -> "miniplayer"
            isFullBleedForArbiter -> "player_hero"
            else -> "player_card"
        }
        val neighborMetas = listOf(currentIdx + 1)
            .filter { it in 0 until count }
            .mapNotNull { idx -> runCatching { player.getMediaItemAt(idx).metadata }.getOrNull() }
        for (meta in neighborMetas) {
            val neighborAlbumArtist = meta.album?.id?.let {
                pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
                    ?.album?.artists?.firstOrNull()?.name
            }
            val resolved = MotionArtResolver.resolveTrackCanvas(
                mediaId = meta.id,
                songTitle = meta.title,
                artistName = meta.artists.joinToString(", ") { it.name },
                albumName = meta.album?.title,
                albumArtistName = neighborAlbumArtist,
                canvasSource = globalMotionArtSource,
            )
            val primary = resolved?.animated?.takeIf { it.isNotBlank() }
            val fallback = resolved?.videoUrl?.takeIf { it.isNotBlank() }
            val url = primary ?: fallback
            if (url != null) {
                val isPrimary = primary != null && url == primary
                val isFallback = fallback != null && url == fallback
                CanvasVideoEngine.prewarm(
                    context = context,
                    url = url,
                    isPrimary = isPrimary,
                    isFallback = isFallback,
                    surfaceTag = activeTag,
                )
            }
        }
    }

    val shouldUseDarkButtonColors = true
    val isPlaying by playerConnection.isPlaying.collectAsState()

    var currentAudioFormat by remember { mutableStateOf<androidx.media3.common.Format?>(null) }
    DisposableEffect(playerConnection) {
        val playerToListen = playerConnection.player
        val listener = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                val audioTrack = tracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }
                currentAudioFormat = audioTrack?.getTrackFormat(0)
            }
        }
        playerToListen.addListener(listener)
        currentAudioFormat =
            playerToListen.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_AUDIO }?.getTrackFormat(0)
        onDispose {
            playerToListen.removeListener(listener)
        }
    }

    DisposableEffect(playerBackground, state.isExpanded, useDarkTheme, mediaMetadata?.id) {
        val window = (context as? android.app.Activity)?.window
        if (window != null && state.isExpanded) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)

            val isLocal = mediaMetadata?.id?.isLocalMediaId() == true
            if (isLocal || playerBackground in listOf(
                    PlayerBackgroundStyle.BLUR,
                    PlayerBackgroundStyle.GRADIENT,
                    PlayerBackgroundStyle.GLOW_ANIMATED,
                    PlayerBackgroundStyle.LIVE_MESH
                )
            ) {
                insetsController.isAppearanceLightStatusBars = false
            } else {
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
            }
        }

        onDispose {
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.isAppearanceLightStatusBars = !useDarkTheme
            }
        }
    }
    val onBackgroundColor = when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.secondary
        else -> MaterialTheme.colorScheme.onSurface
    }
    val useBlackBackground =
        remember(isSystemInDarkTheme, darkTheme, pureBlack) {
            val useDarkTheme =
                if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
            useDarkTheme
        }

    val playbackState by playerConnection.playbackState.collectAsState()
    val currentFormatEntity by database.format(mediaMetadata?.id).collectAsState(initial = null)
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val automix by playerConnection.service.automixItems.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val isMuted by playerConnection.isMuted.collectAsState()
    val playerVolume by playerConnection.service.playerVolume.collectAsState()
    val currentLyricsTopLevel by playerConnection.currentLyrics.collectAsState(initial = null)
    val lyricsAvailability by playerConnection.lyricsAvailability.collectAsState()
    val hasLyrics = when (lyricsAvailability) {
        is pushkar.chorus.music.playback.LyricsAvailability.Available -> true
        is pushkar.chorus.music.playback.LyricsAvailability.Checking -> true
        else -> currentLyricsTopLevel?.lyrics != null &&
                currentLyricsTopLevel?.lyrics != LyricsEntity.LYRICS_NOT_FOUND &&
                pushkar.chorus.music.lyrics.LyricsUtils.isValidLyrics(
                    lyrics = currentLyricsTopLevel?.lyrics.orEmpty(),
                    expectedTitle = currentSong?.title.orEmpty(),
                    expectedArtist = currentSong?.artists?.joinToString(", ") { it.name }.orEmpty(),
                    expectedDurationSec = currentSong?.song?.duration ?: 0,
                )
    }

    val (audioQuality) = rememberEnumPreference(
        AudioQualityKey,
        defaultValue = AudioQuality.AUTO
    )
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, defaultValue = false)

    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castPosition by castHandler?.castPosition?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castDuration by castHandler?.castDuration?.collectAsState() ?: remember { mutableLongStateOf(0L) }
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }

    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying

    val positionState = remember { mutableLongStateOf(0L) }
    val durationState = remember { mutableLongStateOf(0L) }

    var position by positionState
    var duration by durationState

    val effectivePosition by remember {
        derivedStateOf {
            if (isCasting) {
                castPosition
            } else {
                position
            }
        }
    }

    var sliderPosition by remember {
        mutableStateOf<Long?>(null)
    }

    var lastManualSeekTime by remember { mutableLongStateOf(0L) }

    var gradientColors by remember {
        mutableStateOf<List<Color>>(emptyList())
    }

    if (!canSkipNext && automix.isNotEmpty()) {
        playerConnection.service.addToQueueAutomix(automix[0], 0)
    }

    val initialBtDeviceName = remember(context) { getConnectedBluetoothDeviceName(context) }
    val bluetoothDeviceName by produceState<String?>(initialValue = initialBtDeviceName) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                value = getConnectedBluetoothDeviceName(context)
            }
        }

        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = getConnectedBluetoothDeviceName(context)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = getConnectedBluetoothDeviceName(context)
                }
            }
        } else null

        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.media.AUDIO_BECOMING_NOISY")
        }

        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }

        awaitDispose {
            context.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxSystemVolume = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat() }
    val initialSystemVolume = remember(audioManager, maxSystemVolume) {
        audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume
    }
    val systemVolume by produceState(
        initialValue = initialSystemVolume
    ) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    value = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume
                }
            }
        }
        val filter = IntentFilter("android.media.VOLUME_CHANGED_ACTION")
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        awaitDispose {
            context.unregisterReceiver(receiver)
        }
    }

    val defaultGradientColors = listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.surfaceVariant)
    val fallbackColor = MaterialTheme.colorScheme.surface

    LaunchedEffect(mediaMetadata?.id, defaultPlayerTheme, playerStyle) {
        val url = mediaMetadata?.thumbnailUrl
        if (url != null) {
            val palette = AlbumThemeRepository.getCached(url)
                ?: AlbumThemeRepository.getPalette(context, url)
            gradientColors = palette.toGradientColors(fallbackColor)
        } else {
            gradientColors = emptyList()
        }
    }

    val TextBackgroundColor by animateColorAsState(
        targetValue = if (isNothing) nothingTokens.textPrimary else Color.White,
        label = "TextBackgroundColor"
    )

    val icBackgroundColor by animateColorAsState(
        targetValue = if (isNothing) nothingTokens.canvas else Color.Black,
        label = "icBackgroundColor"
    )

    val isFluidPlayer = playerStyle == PlayerStyle.DEFAULT && !isNothing
    val meshHighlight = remember(gradientColors) {
        val base = gradientColors.firstOrNull() ?: return@remember Color.White
        androidx.compose.ui.graphics.lerp(base, Color.White, 0.72f)
    }
    val meshSecondary = remember(gradientColors, meshHighlight) {
        val base = gradientColors.getOrNull(1) ?: return@remember meshHighlight
        androidx.compose.ui.graphics.lerp(base, Color.White, 0.68f)
    }

    val (textButtonColor, iconButtonColor) = when {
        isFluidPlayer && gradientColors.isNotEmpty() -> Pair(
            meshHighlight,
            androidx.compose.ui.graphics.lerp(gradientColors.first(), Color.Black, 0.78f),
        )
        playerStyle == PlayerStyle.CLASSIC && !isNothing -> when (playerButtonsStyle) {
            PlayerButtonsStyle.TERTIARY -> Pair(
                MaterialTheme.colorScheme.tertiary,
                MaterialTheme.colorScheme.onTertiary,
            )
            else -> Pair(
                MaterialTheme.colorScheme.primary,
                MaterialTheme.colorScheme.onPrimary,
            )
        }
        playerButtonsStyle == PlayerButtonsStyle.PRIMARY -> Pair(
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary,
        )
        playerButtonsStyle == PlayerButtonsStyle.TERTIARY -> Pair(
            MaterialTheme.colorScheme.tertiary,
            MaterialTheme.colorScheme.onTertiary,
        )
        else -> Pair(Color.White, Color.Black)
    }

    val (sideButtonContainerColor, sideButtonContentColor) = when {
        isFluidPlayer && gradientColors.isNotEmpty() -> Pair(
            meshSecondary.copy(alpha = 0.22f),
            meshSecondary,
        )
        playerStyle == PlayerStyle.CLASSIC && !isNothing -> when (playerButtonsStyle) {
            PlayerButtonsStyle.TERTIARY -> Pair(
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
            else -> Pair(
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        playerButtonsStyle == PlayerButtonsStyle.PRIMARY -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer,
        )
        playerButtonsStyle == PlayerButtonsStyle.TERTIARY -> Pair(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer,
        )
        else -> Pair(Color.White.copy(alpha = 0.2f), Color.White)
    }

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata?.id ?: "")
        .collectAsState(initial = null)

    val sleepTimerEnabled =
        remember(
            playerConnection.service.sleepTimer.triggerTime,
            playerConnection.service.sleepTimer.pauseWhenSongEnd
        ) {
            playerConnection.service.sleepTimer.isActive
        }

    var sleepTimerTimeLeft by remember {
        mutableLongStateOf(0L)
    }

    LaunchedEffect(sleepTimerEnabled, isForeground) {
        if (sleepTimerEnabled && isForeground) {
            while (isActive) {
                sleepTimerTimeLeft =
                    if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                        playerConnection.player.duration - playerConnection.player.currentPosition
                    } else {
                        playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                    }
                delay(1000L)
            }
        }
    }

    var showSleepTimerDialog by remember {
        mutableStateOf(false)
    }

    var sleepTimerValue by remember {
        mutableFloatStateOf(30f)
    }
    if (showSleepTimerDialog) {
        AlertDialog(
            properties = DialogProperties(usePlatformDefaultWidth = false),
            onDismissRequest = { showSleepTimerDialog = false },
            icon = {
                Icon(
                    painter = painterResource(R.drawable.bedtime),
                    contentDescription = null
                )
            },
            title = { Text(stringResource(R.string.sleep_timer)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSleepTimerDialog = false
                        playerConnection.service.sleepTimer.start(sleepTimerValue.roundToInt())
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showSleepTimerDialog = false },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = pluralStringResource(
                            R.plurals.minute,
                            sleepTimerValue.roundToInt(),
                            sleepTimerValue.roundToInt()
                        ),
                        style = MaterialTheme.typography.bodyLarge,
                    )

                    ChorusSlider(
                        value = sleepTimerValue,
                        onValueChange = { sleepTimerValue = it },
                        valueRange = 5f..120f,
                        steps = (120 - 5) / 5 - 1,
                    )

                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            showSleepTimerDialog = false
                            playerConnection.service.sleepTimer.start(-1)
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.border
                            else MaterialTheme.colorScheme.outline,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = stringResource(R.string.end_of_song),
                            maxLines = 1,
                            color = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary
                            else MaterialTheme.colorScheme.onSurface,
                        )
                    }

                    if (sleepTimerEnabled) {
                        TextButton(
                            onClick = {
                                showSleepTimerDialog = false
                                playerConnection.service.sleepTimer.clear()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Reset timer",
                                color = if (MaterialTheme.isNothingTheme) NothingRed
                                else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            },
        )
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val (lastPlayerScreenRaw, onLastPlayerScreenChange) = rememberPreference(
        pushkar.chorus.music.constants.LastPlayerScreenKey,
        defaultValue = "MAIN",
    )
    var showInlineLyrics by rememberSaveable {
        mutableStateOf(lastPlayerScreenRaw == "LYRICS")
    }
    var showInlineQueue by rememberSaveable {
        mutableStateOf(lastPlayerScreenRaw == "QUEUE")
    }
    LaunchedEffect(showInlineLyrics, showInlineQueue) {
        val next = when {
            showInlineLyrics -> "LYRICS"
            showInlineQueue -> "QUEUE"
            else -> "MAIN"
        }
        if (next != lastPlayerScreenRaw) {
            onLastPlayerScreenChange(next)
        }
    }
    var showAudioDeviceBottomSheet by remember {
        mutableStateOf(false)
    }

    var isFullScreen by rememberSaveable {
        mutableStateOf(false)
    }
    LaunchedEffect(showInlineLyrics) {
        if (!showInlineLyrics) {
            isFullScreen = false
        }
    }

    val isSheetExpandedForPoll by remember {
        derivedStateOf { !state.isCollapsed && !state.isDismissed }
    }
    LaunchedEffect(isPlaying, isCasting, isForeground, isSheetExpandedForPoll) {
        if (!isCasting && isForeground) {
            if (sliderPosition == null) {
                position = playerConnection.player.currentPosition
                duration = playerConnection.player.duration
            }
            if (isPlaying && isSheetExpandedForPoll) {
                while (isActive) {
                    delay(100)
                    if (sliderPosition == null) {
                        position = playerConnection.player.currentPosition
                        duration = playerConnection.player.duration
                    }
                }
            } else if (isPlaying) {
                while (isActive) {
                    delay(500)
                    if (sliderPosition == null) {
                        position = playerConnection.player.currentPosition
                        duration = playerConnection.player.duration
                    }
                }
            }
        }
    }

    LaunchedEffect(playbackState, mediaMetadata?.id) {
        if (!isCasting) {
            position = playerConnection.player.currentPosition
            duration = playerConnection.player.duration
        }
    }

    LaunchedEffect(isCasting, castPosition, castDuration) {
        if (isCasting && sliderPosition == null) {
            val timeSinceManualSeek = System.currentTimeMillis() - lastManualSeekTime
            if (timeSinceManualSeek > 1500) {

                position = castPosition
                if (castDuration > 0) duration = castDuration
            }
        }
    }

    val dismissedBound = QueuePeekHeight + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

    val queueSheetState = rememberBottomSheetState(
        dismissedBound = dismissedBound,
        expandedBound = state.expandedBound,
        collapsedBound = dismissedBound + 1.dp,
        initialAnchor = 1
    )

    val bottomSheetBackgroundColor = Color.Transparent

    val isDefaultOverlayOpen = showInlineLyrics ||
        showInlineQueue ||
        (playerStyle == PlayerStyle.CLASSIC && !queueSheetState.isCollapsed && !queueSheetState.isDismissed && queueSheetState.progress > 0.1f)
    var restingUpperBoxHeightPx by remember { mutableIntStateOf(0) }

    val initialQueue = if (showInlineQueue && !showInlineLyrics) 1f else 0f
    val queueSlide = remember { androidx.compose.runtime.mutableFloatStateOf(initialQueue) }
    var queueDragging by remember { mutableStateOf(false) }
    var queueReleased by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var deckControlsOpen by remember { mutableStateOf(true) }
    val fullScreenLyrics by rememberPreference(FullScreenLyricsKey, true)

    val dockSpringSpec = pushkar.chorus.music.ui.theme.ChorusMotion.dockSpringSpec()
    val dockFadeSpec = pushkar.chorus.music.ui.theme.ChorusMotion.dockFadeSpec()
    val initialOverlay = if (showInlineLyrics || showInlineQueue) 1f else 0f
    val overlayAnimatable = remember { androidx.compose.animation.core.Animatable(initialOverlay) }
    val queueSlideAnimatable = remember { androidx.compose.animation.core.Animatable(initialQueue) }
    val animatedOverlayCollapse = overlayAnimatable.asState()
    LaunchedEffect(showInlineLyrics, showInlineQueue) {
        val target = if (showInlineLyrics || showInlineQueue) 1f else 0f
        if (queueDragging) {
            overlayAnimatable.snapTo(queueSlide.floatValue)
        }
        overlayAnimatable.animateTo(
            targetValue = target,
            animationSpec = dockSpringSpec,
            initialVelocity = overlayAnimatable.velocity,
        )
    }
    LaunchedEffect(showInlineQueue, queueDragging, queueReleased) {
        if (queueDragging) return@LaunchedEffect
        val target = if (showInlineQueue && !showInlineLyrics) 1f else 0f
        if (kotlin.math.abs(target - queueSlide.floatValue) < 0.0005f) {
            queueSlide.floatValue = target
            queueSlideAnimatable.snapTo(target)
            return@LaunchedEffect
        }
        val startVelocity = queueSlideAnimatable.velocity
        if (kotlin.math.abs(queueSlideAnimatable.value - queueSlide.floatValue) > 0.002f) {
            queueSlideAnimatable.snapTo(queueSlide.floatValue)
        }
        queueSlideAnimatable.animateTo(
            targetValue = target,
            animationSpec = dockSpringSpec,
            initialVelocity = startVelocity,
        ) {
            queueSlide.floatValue = value
        }
    }
    LaunchedEffect(showInlineLyrics, showInlineQueue) {
        if (showInlineLyrics || showInlineQueue) {
            deckControlsOpen = true
        } else {
            deckControlsOpen = true
        }
    }
    LaunchedEffect(state.isCollapsed) {
        if (state.isCollapsed) {
            // Preserve showInlineLyrics / showInlineQueue so reopening restores the exact view.
            deckControlsOpen = true
        }
    }
    LaunchedEffect(playerStyle) {
        if (playerStyle != PlayerStyle.DEFAULT) {
            showInlineQueue = false
            queueDragging = false
        }
    }
    LaunchedEffect(fullScreenLyrics) {
        if (!fullScreenLyrics) {
            deckControlsOpen = true
        }
    }
    LaunchedEffect(showInlineLyrics, deckControlsOpen, sliderPosition, fullScreenLyrics) {
        if (fullScreenLyrics && showInlineLyrics && deckControlsOpen && sliderPosition == null) {
            delay(5_000L)
            deckControlsOpen = false
        }
    }

    val defaultCollapseProgress: () -> Float = remember(animatedOverlayCollapse) {
        {
            maxOf(queueSlide.floatValue, animatedOverlayCollapse.value).coerceIn(0f, 1f)
        }
    }
    val showOverlayContainer by remember(isDefaultOverlayOpen) {
        derivedStateOf {
            isDefaultOverlayOpen ||
                queueDragging ||
                queueSlide.floatValue > 0.002f ||
                animatedOverlayCollapse.value > 0.002f
        }
    }
    val overlayPanelReady by remember {
        derivedStateOf {
            animatedOverlayCollapse.value >= 0.15f || queueSlide.floatValue >= 0.15f
        }
    }
    val overlayActiveForVisuals by remember(isDefaultOverlayOpen) {
        derivedStateOf {
            isDefaultOverlayOpen ||
                queueDragging ||
                queueSlide.floatValue > 0.02f ||
                animatedOverlayCollapse.value > 0.02f
        }
    }

    val enableMusicVideoPref by rememberPreference(
        key = pushkar.chorus.music.constants.EnableMusicVideoKey,
        defaultValue = true
    )
    val manualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
    val manualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
    val currentMediaId = mediaMetadata?.id
    val isSwitchingVideo by playerConnection.isSwitchingVideo.collectAsState()
    val musicVideoEnabled = !dataSaverEnabled &&
        currentMediaId != null &&
        currentMediaId !in manualAudioIds &&
        (enableMusicVideoPref || currentMediaId in manualVideoIds)
    val hasMusicVideo by MusicVideoEngine.hasVideo.collectAsState()
    val videoMode = musicVideoEnabled && hasMusicVideo
    val showVideoFullscreen by MusicVideoEngine.isFullscreen.collectAsState()
    BackHandler(enabled = showVideoFullscreen && !state.isCollapsed && !state.isDismissed) {
        MusicVideoEngine.setFullscreen(false)
    }
    BackHandler(
        enabled = playerStyle == PlayerStyle.DEFAULT &&
            showInlineQueue &&
            !showVideoFullscreen &&
            !state.isCollapsed &&
            !state.isDismissed,
    ) {
        showInlineQueue = false
    }
    var showVideoQualitySheet by remember { mutableStateOf(false) }

    LaunchedEffect(playerConnection.player, enableMusicVideoPref, dataSaverEnabled) {
        MusicVideoEngine.attach(playerConnection.player)
        MusicVideoEngine.setEnabled(enableMusicVideoPref && !dataSaverEnabled)
    }

    val backgroundThumbnailUrl = mediaMetadata?.thumbnailUrl
        ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()
    val heroDensity = LocalDensity.current
    val isBgLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val songHasMotionArt = enableCanvas && prewarmedCanvas != null
    val canImmersiveMorph = immersiveMotionMorph && songHasMotionArt && !isBgLandscape && !videoMode && !isNothing
    val activeFullBleedArt = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.FULL_BLEED ||
        (canImmersiveMorph && artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD)
    val songFullBleedMode = activeFullBleedArt && !isBgLandscape && !videoMode
    var isHeroCardMorphed by remember(mediaMetadata?.id, artworkStyle) {
        mutableStateOf(artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD)
    }
    LaunchedEffect(canImmersiveMorph, songFullBleedMode, artworkStyle) {
        if (!canImmersiveMorph || !songFullBleedMode) {
            isHeroCardMorphed = artworkStyle == pushkar.chorus.music.constants.PlayerArtworkStyle.CARD
        }
    }
    val cardMorphProgress by animateFloatAsState(
        targetValue = if (canImmersiveMorph && !isDefaultOverlayOpen && isHeroCardMorphed) 1f else 0f,
        animationSpec = if (ChorusMotion.isThermalSafe) {
            tween(durationMillis = 1_000, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f))
        } else {
            tween(durationMillis = 3_600, easing = androidx.compose.animation.core.CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f))
        },
        label = "heroCardMorphProgress",
    )
    // Fire PaperBurnMorphOverlay ONLY on an actual Immersive <-> Card long-press toggle —
    // never when opening, closing, or switching between Lyrics and Queue.
    var burnTransitionActive by remember(mediaMetadata?.id) { mutableStateOf(false) }
    var lastMorphedState by remember(mediaMetadata?.id) { mutableStateOf(isHeroCardMorphed) }
    LaunchedEffect(isHeroCardMorphed) {
        if (isHeroCardMorphed != lastMorphedState) {
            lastMorphedState = isHeroCardMorphed
            burnTransitionActive = canImmersiveMorph && !isDefaultOverlayOpen
        }
    }
    LaunchedEffect(cardMorphProgress, isDefaultOverlayOpen, isHeroCardMorphed) {
        if (isDefaultOverlayOpen) {
            burnTransitionActive = false
        } else if (isHeroCardMorphed && cardMorphProgress >= 0.998f) {
            burnTransitionActive = false
        } else if (!isHeroCardMorphed && cardMorphProgress <= 0.002f) {
            burnTransitionActive = false
        }
    }
    val heroLongPressHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val fullBleedCardProgress = if (songFullBleedMode) {
        defaultCollapseProgress().coerceIn(0f, 1f)
    } else {
        0f
    }
    LaunchedEffect(videoMode, enableCanvas) {
        // Clear stale canvas frame if shifting modes
    }
    val statusTopPx = with(heroDensity) { WindowInsets.systemBars.getTop(heroDensity).toFloat() }
    val heroHeightPx = statusTopPx + (restingUpperBoxHeightPx.takeIf { it > 0 }?.toFloat() ?: 900f) * 0.92f
    val useFullBleedDockTarget =
        songFullBleedMode &&
            fullBleedCardProgress < 0.5f &&
            (!canImmersiveMorph || cardMorphProgress < 0.5f) &&
            !backgroundThumbnailUrl.isNullOrBlank()
    val artworkDock = remember(state, heroDensity) {
        PlayerArtworkDock(
            progress = { state.progress },
            sheetOffsetPx = {
                with(heroDensity) { (state.expandedBound - state.value).toPx() }
            },
            density = heroDensity,
        )
    }
    SideEffect {
        artworkDock.updateFullBleedTarget(useFullBleedDockTarget)
    }

    var burnRootSize by remember { mutableStateOf(androidx.compose.ui.geometry.Size.Zero) }
    var thumbOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    val burnProgress = if (isHeroCardMorphed) cardMorphProgress else (1f - cardMorphProgress)
    val isBurnRendering = burnTransitionActive && canImmersiveMorph && !isDefaultOverlayOpen && !queueDragging &&
        burnProgress < 0.998f
    val precomputedMesh = if (!isNothing && (defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.MESH || canImmersiveMorph)) {
        rememberArtworkMesh(
            artworkUrl = ambientMetadata?.thumbnailUrl,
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
        overlayActiveForVisuals,
        defaultLyricsQueueBlur,
    ) {
        val baseLuma = when (defaultPlayerTheme) {
            pushkar.chorus.music.constants.DefaultPlayerTheme.MESH,
            pushkar.chorus.music.constants.DefaultPlayerTheme.LIVING_MESH ->
                meshLuminance ?: computeGradientLuminance(gradientColors)
            pushkar.chorus.music.constants.DefaultPlayerTheme.LEGACY,
            pushkar.chorus.music.constants.DefaultPlayerTheme.SIMPLE ->
                computeGradientLuminance(gradientColors)
        }
        val usesBlurScrim = when (defaultPlayerTheme) {
            pushkar.chorus.music.constants.DefaultPlayerTheme.MESH,
            pushkar.chorus.music.constants.DefaultPlayerTheme.LIVING_MESH ->
                overlayActiveForVisuals && defaultLyricsQueueBlur
            pushkar.chorus.music.constants.DefaultPlayerTheme.SIMPLE -> true
            pushkar.chorus.music.constants.DefaultPlayerTheme.LEGACY -> false
        }
        if (usesBlurScrim) baseLuma * 0.52f else baseLuma
    }
    val backdropLuminance by animateFloatAsState(
        targetValue = rawBackdropLuminance,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 220 else 500,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "backdropLuminance",
    )

    val playerMenuHaze = remember { HazeState() }
    var motionArtColor by remember(mediaMetadata?.id) {
        mutableStateOf<Color?>(null)
    }
    var motionArtFrame by remember(mediaMetadata?.id) {
        mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
    }
    val animatedMotionArtColor by animateColorAsState(
        targetValue = motionArtColor ?: Color.Transparent,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 300 else 900,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "motionArtColorTone",
    )
    CompositionLocalProvider(
        LocalPlayerArtworkDock provides artworkDock,
        LocalPlayerMenuHazeState provides (if (isNothing) null else playerMenuHaze),
    ) {
    BottomSheet(
        state = state,
        modifier = modifier,
        background = {
            val isMorphImmersiveState = canImmersiveMorph && !isHeroCardMorphed
            val effectiveBackdropTheme = if (isMorphImmersiveState) {
                pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
            } else {
                defaultPlayerTheme
            }
            val backdropConfig = remember(
                isNothing,
                nothingTokens.canvas,
                bottomSheetBackgroundColor,
                ambientMetadata?.thumbnailUrl,
                gradientColors,
                effectiveBackdropTheme,
                overlayActiveForVisuals,
                defaultLyricsQueueBlur,
                defaultMeshIntensity,
                videoMode,
                defaultBackdropCrossfadeMs,
                activeBlendDurationMs,
                state.isCollapsed,
                mediaMetadata?.id,
                enableCanvas,
                prewarmedCanvas,
                canImmersiveMorph,
                songFullBleedMode,
                isHeroCardMorphed,
                playerStyle,
            ) {
                PlayerBackdropConfig(
                    isNothing = isNothing,
                    nothingCanvasColor = nothingTokens.canvas,
                    fallbackBackgroundColor = bottomSheetBackgroundColor,
                    artworkUrl = ambientMetadata?.thumbnailUrl,
                    gradientColors = gradientColors,
                    theme = effectiveBackdropTheme,
                    overlayOpen = overlayActiveForVisuals,
                    blurOnOverlay = defaultLyricsQueueBlur,
                    vibranceMultiplier = defaultMeshIntensity,
                    fadeDurationMs = when {
                        videoMode -> minOf(defaultBackdropCrossfadeMs, 260)
                        canImmersiveMorph -> 1_200
                        activeBlendDurationMs > 0L -> activeBlendDurationMs.coerceIn(900L, 8_000L).toInt()
                        else -> defaultBackdropCrossfadeMs
                    },
                    reduceMotion = state.isCollapsed,
                    trackKey = mediaMetadata?.id,
                    canvasActive = true,
                    isDefaultStyle = playerStyle == PlayerStyle.DEFAULT,
                )
            }
            val liveFrameForBackdrop = if (!isNothing && (
                    defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.LIVING_MESH ||
                        defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
                    )
            ) {
                motionArtFrame
            } else {
                null
            }
            val seamYProvider: () -> Float = {
                if (songFullBleedMode) {
                    heroHeightPx * (1f - HERO_FADE_FRACTION * 0.55f)
                } else {
                    0f
                }
            }
            if (isBurnRendering) {
                val outgoingTheme = if (isHeroCardMorphed) {
                    pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
                } else {
                    defaultPlayerTheme
                }
                val incomingTheme = if (isHeroCardMorphed) {
                    defaultPlayerTheme
                } else {
                    pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { coords ->
                            burnRootSize = androidx.compose.ui.geometry.Size(
                                coords.size.width.toFloat(),
                                coords.size.height.toFloat(),
                            )
                        },
                ) {
                    PlayerBackdropHost(
                        config = backdropConfig.copy(theme = outgoingTheme, fadeDurationMs = 0),
                        menuHazeState = playerMenuHaze,
                        sheetProgress = { state.progress },
                        collapseProgress = defaultCollapseProgress,
                        seamY = seamYProvider,
                        precomputedMesh = precomputedMesh,
                        liveFrame = if (outgoingTheme == defaultPlayerTheme) liveFrameForBackdrop else null,
                    )
                    PlayerBackdropHost(
                        config = backdropConfig.copy(theme = incomingTheme, fadeDurationMs = 0),
                        menuHazeState = playerMenuHaze,
                        sheetProgress = { state.progress },
                        collapseProgress = defaultCollapseProgress,
                        seamY = seamYProvider,
                        precomputedMesh = precomputedMesh,
                        liveFrame = if (incomingTheme == defaultPlayerTheme) liveFrameForBackdrop else null,
                        modifier = Modifier.paperBurnRevealClip(
                            active = true,
                            progress = { burnProgress },
                        ),
                    )
                }
            } else {
                PlayerBackdropHost(
                    config = backdropConfig,
                    menuHazeState = playerMenuHaze,
                    sheetProgress = { state.progress },
                    collapseProgress = defaultCollapseProgress,
                    seamY = seamYProvider,
                    precomputedMesh = precomputedMesh,
                    liveFrame = liveFrameForBackdrop,
                    modifier = Modifier.onGloballyPositioned { coords ->
                        burnRootSize = androidx.compose.ui.geometry.Size(
                            coords.size.width.toFloat(),
                            coords.size.height.toFloat(),
                        )
                    },
                )
            }
        },
        onDismiss = {
            playerConnection.service.clearAutomix()
            playerConnection.player.stop()
            playerConnection.player.clearMediaItems()
            com.music.chorus.sync.ChorusSyncManager.notifyHostClearedPlayer()
        },
        collapsedContent = {
        },
        pinnedCollapsedContent = {
            MiniPlayer(
                positionState = positionState,
                durationState = durationState,
                navBarCollapseFraction = navBarCollapseFraction,
            )
        },
        pinnedCollapsedOffsetY = pinnedCollapsedOffsetY,
        overlayContent = {
            PlayerArtworkDockOverlay(
                dock = artworkDock,
                artworkUrl = backgroundThumbnailUrl,
                localMediaId = mediaMetadata?.id,
                cropArtwork = true,
                artworkStyle = artworkStyle,
                isPlaying = effectiveIsPlaying,
                isVideo = videoMode,
            )
            if (showVideoQualitySheet) {
                VideoQualitySheet(
                    onDismiss = { showVideoQualitySheet = false }
                )
            }
        },
    ) {
    CompositionLocalProvider(
        LocalDefaultChrome provides false,
        LocalChromeSoftened provides false,
        LocalDefaultGradientColors provides gradientColors,
        LocalBackdropLuminance provides backdropLuminance,
    ) {
    val isDarkPlayerSurface = true
    val dominantPlayerTint = remember(gradientColors) {
        gradientColors.firstOrNull()
    }
    val popoverSurfaceColor = when {
        isNothing -> nothingTokens.surface1
        dominantPlayerTint != null ->
            androidx.compose.ui.graphics.lerp(Color(0xFF141418), dominantPlayerTint, 0.42f).copy(alpha = 0.94f)
        else -> Color(0xFF1C1C1E).copy(alpha = 0.92f)
    }
    val popoverContentColor = when {
        isNothing -> nothingTokens.textPrimary
        isDarkPlayerSurface -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val popoverBorderColor = when {
        isNothing -> nothingTokens.border
        isDarkPlayerSurface -> Color.White.copy(alpha = 0.16f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    }
    val popoverDividerColor = when {
        isNothing -> nothingTokens.border.copy(alpha = 0.6f)
        isDarkPlayerSurface -> Color.White.copy(alpha = 0.09f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
    }

    var isArtworkMorphActive by remember { mutableStateOf(false) }
    val targetArtScale = if (!effectiveIsPlaying && !videoMode) 0.94f else 1f
    var frozenMorphArtScale by remember { mutableFloatStateOf(targetArtScale) }
    SideEffect {
        if (!isArtworkMorphActive) frozenMorphArtScale = targetArtScale
    }
    val artScale by animateFloatAsState(
        targetValue = if (isArtworkMorphActive) frozenMorphArtScale else targetArtScale,
        animationSpec = dockSpringSpec,
        label = "defaultArtPauseScale"
    )

    val controlsContent: @Composable ColumnScope.(MediaMetadata) -> Unit = { meta ->
                PlayerControls(
                    mediaMetadata = meta,
                    navController = navController,
                    state = state,
                    playerStyle = playerStyle,
                    sliderStyle = sliderStyle,
                    squigglySlider = squigglySlider,
                    playerBackground = playerBackground,
                    useDarkTheme = useDarkTheme,
                    popoverSurfaceColor = popoverSurfaceColor,
                    popoverContentColor = popoverContentColor,
                    popoverBorderColor = popoverBorderColor,
                    popoverDividerColor = popoverDividerColor,
                    showCodecOnPlayer = showCodecOnPlayer,
                    TextBackgroundColor = TextBackgroundColor,
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    sideButtonContainerColor = sideButtonContainerColor,
                    sideButtonContentColor = sideButtonContentColor,
                    playbackState = playbackState,
                    isPlaying = isPlaying,
                    effectiveIsPlaying = effectiveIsPlaying,
                    isCasting = isCasting,
                    castIsPlaying = castIsPlaying,
                    castHandler = castHandler,
                    canSkipPrevious = canSkipPrevious,
                    canSkipNext = canSkipNext,
                    repeatMode = repeatMode,
                    position = position,
                    onPositionChange = { position = it },
                    effectivePosition = effectivePosition,
                    duration = duration,
                    sliderPosition = sliderPosition,
                    onSliderPositionChange = { sliderPosition = it },
                    onLastManualSeekTimeChange = { lastManualSeekTime = it },
                    currentSong = currentSong,
                    download = download,
                    currentFormatEntity = currentFormatEntity,
                    currentAudioFormat = currentAudioFormat,
                    isFullScreen = isFullScreen,
                    onToggleFullScreen = { isFullScreen = !isFullScreen },
                    isSwitchingVideo = isSwitchingVideo,
                    showInlineLyrics = showInlineLyrics,
                    onToggleInlineLyrics = { showInlineQueue = false; showInlineLyrics = !showInlineLyrics },
                    showInlineQueue = showInlineQueue,
                    onToggleInlineQueue = { showInlineLyrics = false; showInlineQueue = !showInlineQueue },
                    onOpenAudioOutput = { showAudioDeviceBottomSheet = true },
                    sleepTimerEnabled = sleepTimerEnabled,
                    sleepTimerTimeLeft = sleepTimerTimeLeft,
                    onOpenSleepTimer = { showSleepTimerDialog = true },
                    defaultCollapseProgress = defaultCollapseProgress,
                    showHeaderRow = LocalConfiguration.current.orientation != Configuration.ORIENTATION_PORTRAIT,
                )
            }

            when (LocalConfiguration.current.orientation) {
                Configuration.ORIENTATION_LANDSCAPE -> {

                    val density = LocalDensity.current
                    val verticalPadding = max(
                        WindowInsets.systemBars.getTop(density),
                        WindowInsets.systemBars.getBottom(density)
                    )
                    val verticalPaddingDp = with(density) { verticalPadding.toDp() }
                    val verticalWindowInsets =
                        WindowInsets(left = 0.dp, top = verticalPaddingDp, right = 0.dp, bottom = verticalPaddingDp)

                    val landscapeCurve = remember { androidx.compose.animation.core.CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f) }
                    val controlsWeight by animateFloatAsState(
                        targetValue = if (showInlineLyrics) 0.65f else 1f,
                        animationSpec = tween(durationMillis = 320, easing = landscapeCurve),
                        label = "landscapeControlsWeight"
                    )

                    Row(
                        modifier = Modifier
                            .windowInsetsPadding(
                                WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).add(verticalWindowInsets)
                            )
                            .padding(bottom = 24.dp)
                            .fillMaxSize()
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .nestedScroll(state.preUpPostDownNestedScrollConnection)
                        ) {
                            val currentSliderPosition by rememberUpdatedState(sliderPosition)
                            val sliderPositionProvider = remember { { currentSliderPosition } }
                            val isExpandedProvider = remember(state) { { state.isExpanded } }
                            val isClassicStyle = playerStyle != PlayerStyle.DEFAULT
                            val defaultBtnTint = when {
                                isNothing -> nothingTokens.textPrimary
                                isClassicStyle -> TextBackgroundColor.copy(alpha = 0.90f)
                                else -> Color.White
                            }
                            val defaultBtnBg = when {
                                isNothing -> nothingTokens.surface1
                                isClassicStyle -> textButtonColor.copy(alpha = 0.16f)
                                else -> defaultBtnTint.copy(alpha = 0.18f)
                            }
                            Box(modifier = Modifier.fillMaxSize()) {
                                val density = LocalDensity.current
                                val statusBarTopPx = WindowInsets.systemBars.asPaddingValues().calculateTopPadding().let { with(density) { it.toPx() } }
                                val targetCenterX = with(density) { (PlayerHorizontalPadding + if (videoMode) 32.dp else 24.dp).toPx() }
                                val targetCenterY = statusBarTopPx + with(density) { (8.dp + if (videoMode) 18.dp else 24.dp).toPx() }
                                val targetThumbPx = with(density) { (if (videoMode) 64.dp else 48.dp).toPx() }
                                var artCenterFractionY by remember { mutableFloatStateOf(0.34f) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val p = defaultCollapseProgress()
                                            val artSide = minOf(size.width, size.height).coerceAtLeast(1f) * 0.88f
                                            val targetScale = (targetThumbPx / artSide).coerceIn(0.12f, 0.35f)
                                            val s = 1f - (1f - targetScale) * p
                                            val originY = artCenterFractionY.coerceIn(0.20f, 0.55f)
                                            val srcCenterY = size.height * originY
                                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, originY)
                                            scaleX = s
                                            scaleY = s
                                            translationX = (targetCenterX - size.width / 2f) * p
                                            translationY = (targetCenterY - srcCenterY) * p
                                            alpha = if (p < 0.50f) 1f else (1f - ((p - 0.50f) / 0.35f)).coerceIn(0f, 1f)
                                        }
                                ) {
                                    Thumbnail(
                                        sliderPositionProvider = sliderPositionProvider,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .onGloballyPositioned { coords ->
                                                val h = coords.size.height
                                                if (h > 0 && defaultCollapseProgress() < 0.02f) {
                                                    val nextOrigin = (coords.boundsInParent().center.y / h).coerceIn(0.20f, 0.55f)
                                                    if (kotlin.math.abs(nextOrigin - artCenterFractionY) > 0.01f) {
                                                        artCenterFractionY = nextOrigin
                                                    }
                                                }
                                            },
                                        isPlayerExpanded = isExpandedProvider,
                                        isLandscape = true,
                                        enableMusicVideoSurface = musicVideoEnabled && !state.isDismissed,
                                        onToggleVideoFullscreen = { MusicVideoEngine.setFullscreen(true) },
                                        onOpenVideoQuality = { showVideoQualitySheet = true },
                                        artScale = artScale,
                                        artworkMorphEnabled = artworkMorphEnabled && (!songFullBleedMode || fullBleedCardProgress > 0.5f || (canImmersiveMorph && cardMorphProgress >= 0.5f)),
                                        crossfadeMillis = artworkCrossfadeMillis,
                                        artworkMetadataOverride = artworkMetadata,
                                        onMorphActiveChange = { isArtworkMorphActive = it },
                                        trailingHeaderContent = {}
                                    )
                                }
                                if (showOverlayContainer) {
                                    // Track which overlay was last active so closing/dragging lyrics
                                    // never falls through to the queue panel (state 2).
                                    var lastActiveOverlayPanel by remember { mutableIntStateOf(if (showInlineLyrics) 1 else 2) }
                                    LaunchedEffect(showInlineLyrics, showInlineQueue) {
                                        when {
                                            showInlineLyrics -> lastActiveOverlayPanel = 1
                                            showInlineQueue -> lastActiveOverlayPanel = 2
                                        }
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .containSheetGestures()
                                    ) {
                                        mediaMetadata?.let { meta ->
                                            Box(
                                                modifier = Modifier.graphicsLayer {
                                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                                    val p = defaultCollapseProgress()
                                                    alpha = ((p - 0.28f) / 0.52f).coerceIn(0f, 1f)
                                                    translationY = (1f - p) * -12.dp.toPx()
                                                }
                                            ) {
                                                MorphingTrackHeaderRow(
                                                    mediaMetadata = meta,
                                                    currentSong = currentSong,
                                                    navController = navController,
                                                    state = state,
                                                    textColor = TextBackgroundColor,
                                                    buttonBg = defaultBtnBg,
                                                    buttonTint = defaultBtnTint,
                                                    popoverSurfaceColor = popoverSurfaceColor,
                                                    popoverContentColor = popoverContentColor,
                                                    popoverBorderColor = popoverBorderColor,
                                                    popoverDividerColor = popoverDividerColor,
                                                    onReturnToArtwork = {
                                                        showInlineLyrics = false
                                                        showInlineQueue = false
                                                    },
                                                    showThumbnail = true,
                                                    isVideo = videoMode,
                                                    isClassic = isClassicStyle,
                                                )
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxWidth()
                                                .revealLyricsControlsOnTap(
                                                    enabled = fullScreenLyrics && showInlineLyrics && !deckControlsOpen,
                                                    onReveal = { deckControlsOpen = true },
                                                )
                                        ) {
                                            val contentState = when {
                                                !overlayPanelReady -> 0
                                                showInlineLyrics -> 1
                                                showInlineQueue -> 2
                                                else -> lastActiveOverlayPanel
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        compositingStrategy = CompositingStrategy.ModulateAlpha
                                                        // Always tie overlay alpha and slide to the live collapse/drag progress
                                                        // so releasing or cancelling a drag never snaps the Queue back to alpha = 1f.
                                                        val s = defaultCollapseProgress().coerceIn(0f, 1f)
                                                        alpha = ((s - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                                        translationY = (1f - s) * 26.dp.toPx()
                                                    }
                                            ) {
                                            AnimatedContent(
                                                targetState = contentState,
                                                transitionSpec = {
                                                    when {
                                                        targetState == 0 ->
                                                            fadeIn(tween(if (ChorusMotion.isThermalSafe) 180 else 420, easing = ChorusMotion.EaseGlide)) togetherWith
                                                                (fadeOut(tween(if (ChorusMotion.isThermalSafe) 180 else 420, easing = ChorusMotion.EaseGlide)) +
                                                                    slideOutVertically(tween(if (ChorusMotion.isThermalSafe) 200 else 480, easing = ChorusMotion.EaseGlide)) { it / 16 })
                                                        initialState == 0 ->
                                                            (fadeIn(tween(if (ChorusMotion.isThermalSafe) 180 else 460, easing = ChorusMotion.EaseGlide)) +
                                                                slideInVertically(tween(if (ChorusMotion.isThermalSafe) 200 else 520, easing = ChorusMotion.EaseGlide)) { it / 14 }) togetherWith
                                                                fadeOut(tween(if (ChorusMotion.isThermalSafe) 140 else 300, easing = ChorusMotion.EaseGlide))
                                                        else -> {
                                                            val dir = if (targetState > initialState) 1 else -1
                                                            (fadeIn(tween(if (ChorusMotion.isThermalSafe) 180 else 420, easing = ChorusMotion.EaseGlide)) +
                                                                slideInHorizontally(tween(if (ChorusMotion.isThermalSafe) 200 else 480, easing = ChorusMotion.EaseGlide)) { dir * it / 8 }) togetherWith
                                                                (fadeOut(tween(if (ChorusMotion.isThermalSafe) 140 else 320, easing = ChorusMotion.EaseGlide)) +
                                                                    slideOutHorizontally(tween(if (ChorusMotion.isThermalSafe) 180 else 400, easing = ChorusMotion.EaseGlide)) { -dir * it / 8 })
                                                        }
                                                    }
                                                },
                                                label = "InlinePanelTransition",
                                                modifier = Modifier.fillMaxSize(),
                                            ) { stateVal ->
                                                when (stateVal) {
                                                    1 -> InlineLyricsView(
                                                        mediaMetadata = mediaMetadata,
                                                        showLyrics = true,
                                                        positionProvider = { effectivePosition },
                                                        onRevealControls = { deckControlsOpen = true },
                                                        onHideControls = {
                                                            if (fullScreenLyrics) {
                                                                deckControlsOpen = !deckControlsOpen
                                                            }
                                                        },
                                                        controlsOpen = deckControlsOpen,
                                                        onSetControlsOpen = { deckControlsOpen = it },
                                                    )
                                                    2 -> Queue(
                                                        state = state,
                                                        playerBottomSheetState = state,
                                                        navController = navController,
                                                        modifier = Modifier.fillMaxSize(),
                                                        background = Color.Transparent,
                                                        onBackgroundColor = defaultBtnTint,
                                                        TextBackgroundColor = defaultBtnTint,
                                                        textButtonColor = defaultBtnBg,
                                                        iconButtonColor = defaultBtnTint,
                                                        pureBlack = pureBlack,
                                                        showInlineLyrics = false,
                                                        hasLyrics = hasLyrics,
                                                        playerBackground = playerBackground,
                                                        isInlineFluid = true,
                                                        onScrollHideDeck = {
                                                            if (showInlineQueue || fullScreenLyrics) {
                                                                deckControlsOpen = false
                                                            }
                                                        },
                                                        onScrollRevealDeck = {
                                                            if (showInlineQueue) {
                                                                deckControlsOpen = true
                                                            }
                                                        },
                                                    )
                                                }
                                            }
                                            }
                                        }
                                    }
                                }
                            }
                            }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(controlsWeight, false)
                                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                        ) {
                            Spacer(Modifier.weight(1f))

                            mediaMetadata?.let {
                                controlsContent(it)
                            }

                            Spacer(Modifier.weight(1f))
                        }
                    }
                }

                else -> {
                    val deckVisible = !isDefaultOverlayOpen || (!fullScreenLyrics && !showInlineQueue) || deckControlsOpen
                    val deckReveal = remember { Animatable(1f) }
                    val deckAlpha = remember { Animatable(1f) }
                    LaunchedEffect(deckVisible, isDefaultOverlayOpen) {
                        kotlinx.coroutines.coroutineScope {
                            if (deckVisible) {
                                // Animate reveal & alpha together on the same spring as the returning card
                                // so the upper artwork Box never snaps height on frame 0.
                                launch {
                                    deckReveal.animateTo(
                                        targetValue = 1f,
                                        animationSpec = dockSpringSpec,
                                        initialVelocity = deckReveal.velocity,
                                    )
                                }
                                launch {
                                    deckAlpha.animateTo(
                                        targetValue = 1f,
                                        animationSpec = dockFadeSpec,
                                        initialVelocity = deckAlpha.velocity,
                                    )
                                }
                            } else {
                                launch {
                                    deckReveal.animateTo(
                                        targetValue = 0f,
                                        animationSpec = dockSpringSpec,
                                        initialVelocity = deckReveal.velocity,
                                    )
                                }
                                launch {
                                    deckAlpha.animateTo(
                                        targetValue = 0f,
                                        animationSpec = dockFadeSpec,
                                        initialVelocity = deckAlpha.velocity,
                                    )
                                }
                            }
                        }
                    }

                    if (songFullBleedMode && backgroundThumbnailUrl != null && !state.isDismissed) {
                        val heroCanvas = if (enableCanvas) prewarmedCanvas else null
                        val heroReturnToArtwork: () -> Unit = {
                            showInlineLyrics = false
                            showInlineQueue = false
                        }
                        val heroHaptic = androidx.compose.ui.platform.LocalHapticFeedback.current
                        val heroBottomFadeFraction = 0.52f * (1f - defaultCollapseProgress()) * (1f - cardMorphProgress)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .layout { measurable, constraints ->
                                    val p = defaultCollapseProgress()
                                    val cm = cardMorphProgress.coerceIn(0f, 1f)
                                    val rawFullW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
                                    val rawFullH = heroHeightPx.coerceAtLeast(1f)
                                    val cardSizePx = (rawFullW - (pushkar.chorus.music.constants.PlayerCardHorizontalPadding * 2).toPx()).coerceAtLeast(180.dp.toPx())
                                    val cardLeftPx = (rawFullW - cardSizePx) / 2f
                                    val cardTopPx = statusTopPx + 56.dp.toPx()

                                    // Zero-resize morph: keep the hero bounds fixed at full-bleed so PaperBurnMorphOverlay
                                    // drives the entire transition cleanly without resizing the card.
                                    val geomCm = if (canImmersiveMorph) 0f else cm
                                    val baseW = androidx.compose.ui.util.lerp(rawFullW, cardSizePx, geomCm)
                                    val baseH = androidx.compose.ui.util.lerp(rawFullH, cardSizePx, geomCm)
                                    val baseX = androidx.compose.ui.util.lerp(0f, cardLeftPx, geomCm)
                                    val baseY = androidx.compose.ui.util.lerp(0f, cardTopPx, geomCm)

                                    val thumbSizePx = 48.dp.toPx()
                                    val targetLeft = 30.dp.toPx()
                                    val targetTop = statusTopPx + 32.dp.toPx() + 6.dp.toPx()

                                    val w = androidx.compose.ui.util.lerp(baseW, thumbSizePx, p).roundToInt().coerceAtLeast(1)
                                    val h = androidx.compose.ui.util.lerp(baseH, thumbSizePx, p).roundToInt().coerceAtLeast(1)
                                    val x = androidx.compose.ui.util.lerp(baseX, targetLeft, p).roundToInt()
                                    val y = androidx.compose.ui.util.lerp(baseY, targetTop, p).roundToInt()

                                    val placeable = measurable.measure(
                                        constraints.copy(minWidth = w, maxWidth = w, minHeight = h, maxHeight = h)
                                    )
                                    layout(constraints.maxWidth, 0) {
                                        placeable.placeRelative(x, y)
                                    }
                                }
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = defaultCollapseProgress().coerceIn(0f, 1f)
                                        val cm = cardMorphProgress.coerceIn(0f, 1f)
                                        // Real-time per-dot reveal: Hero stays 100% visible underneath during the burn
                                        // while Thumbnail above clips to dots (Immersive -> Card) or punches holes
                                        // (Card -> Immersive). Zero 50% midpoint pop!
                                        val heroVisible = if (canImmersiveMorph && !isBurnRendering && isHeroCardMorphed) 0f else 1f
                                        alpha = state.progress.coerceIn(0f, 1f) * heroVisible
                                        val swipeCorner = androidx.compose.ui.unit.lerp(
                                            0.dp,
                                            pushkar.chorus.music.constants.PlayerCardCornerRadius,
                                            ((1f - state.progress.coerceIn(0f, 1f)) * 2.5f).coerceIn(0f, 1f),
                                        )
                                        val baseCorner = androidx.compose.ui.unit.lerp(
                                            swipeCorner,
                                            pushkar.chorus.music.constants.PlayerCardCornerRadius,
                                            cm,
                                        )
                                        val corner = androidx.compose.ui.unit.lerp(baseCorner, 10.dp, p).toPx().coerceAtLeast(0f)
                                        shape = RoundedCornerShape(corner)
                                        clip = true
                                    }
                                    .then(
                                        // Avoid CompositingStrategy.Offscreen + BlendMode.DstIn over TextureView:
                                        // hardware video surfaces can render blank/stale inside offscreen mask layers.
                                        if (heroCanvas != null) {
                                            Modifier.clipToBounds()
                                        } else {
                                            Modifier.artworkBottomFade { heroBottomFadeFraction }
                                        }
                                    )
                                    .then(
                                        if (isDefaultOverlayOpen) {
                                            Modifier.clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                onClick = heroReturnToArtwork,
                                            )
                                        } else if (canImmersiveMorph) {
                                            Modifier.pointerInput(mediaMetadata?.id, canImmersiveMorph) {
                                                detectTapGestures(
                                                    onLongPress = {
                                                        heroHaptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                        burnTransitionActive = true
                                                        isHeroCardMorphed = !isHeroCardMorphed
                                                    },
                                                )
                                            }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .playerArtworkDockTarget(
                                        dock = artworkDock,
                                        fullBleed = cardMorphProgress < 0.5f,
                                        cornerRadius = androidx.compose.ui.unit.lerp(
                                            0.dp,
                                            pushkar.chorus.music.constants.PlayerCardCornerRadius,
                                            cardMorphProgress.coerceIn(0f, 1f),
                                        ),
                                    )
                            ) {
                            val heroArtRequest = remember(backgroundThumbnailUrl, context) {
                                val raw = backgroundThumbnailUrl
                                val memoryCache = coil3.SingletonImageLoader.get(context).memoryCache
                                val placeholderKey = if (!raw.isNullOrBlank()) {
                                    memoryCache?.keys?.firstOrNull {
                                        it.key == raw || it.key.startsWith(raw.substringBefore("="))
                                    }
                                } else null
                                ImageRequest.Builder(context)
                                    .data(raw)
                                    .size(720)
                                    .crossfade(false)
                                    .apply {
                                        if (placeholderKey != null) {
                                            placeholderMemoryCacheKey(placeholderKey)
                                        }
                                    }
                                    .build()
                            }
                            var isHeroCanvasReady by remember(mediaMetadata?.id, heroCanvas?.animated, heroCanvas?.videoUrl) {
                                mutableStateOf(false)
                            }
                            val showHeroCanvas by remember(heroCanvas, state) {
                                derivedStateOf {
                                    // Keep canvas mounted while player sheet is open so opening/closing
                                    // Lyrics or Queue never triggers a cold decoder rebuild.
                                    heroCanvas != null && !state.isCollapsed && !state.isDismissed
                                }
                            }
                            val heroStaticArtAlpha by animateFloatAsState(
                                targetValue = if (showHeroCanvas && isHeroCanvasReady && (!canImmersiveMorph || isBurnRendering || !isHeroCardMorphed)) 0f else 1f,
                                animationSpec = tween(
                                    durationMillis = if (ChorusMotion.isThermalSafe) 120 else 360,
                                    easing = ChorusMotion.EaseGlide,
                                ),
                                label = "heroStaticArtAlpha",
                            )
                            val heroTier = pushkar.chorus.music.ui.utils.RenderQualityController.tier.value
                            val useHeroTrackMorph = artworkMorphEnabled
                            val heroMeltAnim = remember { Animatable(0f) }
                            LaunchedEffect(mediaMetadata?.id, useHeroTrackMorph, artworkCrossfadeMillis) {
                                if (useHeroTrackMorph && !state.isCollapsed && !state.isDismissed) {
                                    val meltDurationMs = if (isAutomixBlending) {
                                        artworkCrossfadeMillis.coerceIn(900, 8_000)
                                    } else {
                                        900
                                    }
                                    heroMeltAnim.snapTo(0f)
                                    heroMeltAnim.animateTo(
                                        targetValue = 1f,
                                        animationSpec = tween(durationMillis = meltDurationMs, easing = ArtworkMorphEasing),
                                    )
                                    heroMeltAnim.snapTo(0f)
                                } else {
                                    heroMeltAnim.snapTo(0f)
                                }
                            }
                            val meltWave = kotlin.math.sin(heroMeltAnim.value * Math.PI).toFloat().coerceIn(0f, 1f)
                            val meltZoom = if (useHeroTrackMorph) 1f + meltWave * 0.08f else 1f
                            val meltBlurPx = if (useHeroTrackMorph) meltWave * 12f else 0f

                            AsyncImage(
                                model = heroArtRequest,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        alpha = heroStaticArtAlpha
                                        if (useHeroTrackMorph && meltWave > 0.01f) {
                                            scaleX = meltZoom
                                            scaleY = meltZoom
                                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && meltBlurPx > 0.5f) {
                                                renderEffect = android.graphics.RenderEffect.createBlurEffect(
                                                    meltBlurPx,
                                                    meltBlurPx,
                                                    android.graphics.Shader.TileMode.CLAMP,
                                                ).asComposeRenderEffect()
                                            }
                                        }
                                    }
                                    .then(
                                        if (heroCanvas != null) {
                                            Modifier.artworkBottomFade { heroBottomFadeFraction }
                                        } else {
                                            Modifier
                                        }
                                    )
                            )
                            val playHeroCanvas by remember(isPlaying, state, queueDragging) {
                                derivedStateOf {
                                    isPlaying && !state.isCollapsed && !queueDragging
                                }
                            }
                            val showMotionInHero = showHeroCanvas && heroCanvas != null && (!canImmersiveMorph || isBurnRendering || !isHeroCardMorphed)
                            if (showMotionInHero) {
                                MotionArtPlayer(
                                    primaryUrl = heroCanvas.animated,
                                    fallbackUrl = heroCanvas.videoUrl,
                                    isPlaying = playHeroCanvas && (!canImmersiveMorph || isBurnRendering || !isHeroCardMorphed),
                                    surfaceTag = "player_hero",
                                    fadeBottomFraction = heroBottomFadeFraction,
                                    onReadyChanged = { isHeroCanvasReady = it },
                                    modifier = Modifier.fillMaxSize().graphicsLayer {
                                        alpha = if (canImmersiveMorph && !isBurnRendering && isHeroCardMorphed) 0f else 1f
                                        if (useHeroTrackMorph && meltWave > 0.01f) {
                                            scaleX = meltZoom
                                            scaleY = meltZoom
                                        }
                                    },
                                    onFrameSampled = if (!isNothing && (
                                        defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.LIVING_MESH ||
                                            defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
                                        )
                                ) {
                                        { bmp ->
                                            val img = bmp.asImageBitmap()
                                            val sampled = computeImageLuminance(img)
                                            val pixel = bmp.getPixel(bmp.width / 2, bmp.height / 2)
                                            if (sampled != null) {
                                                motionArtColor = Color(pixel)
                                                motionArtFrame = img
                                            } else {
                                                bmp.recycle()
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                )
                            }

                            val heroRenderTier by pushkar.chorus.music.ui.utils.RenderQualityController.tier.collectAsState()
                            val heroPreloadUrls = remember(mediaMetadata?.id) {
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
                            if (artworkMorphEnabled) {
                                ArtworkMorphHost(
                                    contentKey = artworkMetadata?.id,
                                    artworkUrl = artworkMetadata?.thumbnailUrl?.resize(1200, 1200),
                                    enabled = true,
                                    tier = heroRenderTier,
                                    crossfadeMillis = artworkCrossfadeMillis,
                                    preloadUrls = heroPreloadUrls,
                                    aberration = if (isNothing) 0f else 0.35f,
                                    onMorphActiveChange = { isArtworkMorphActive = it },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .then(
                                            if (heroCanvas != null) {
                                                Modifier.artworkBottomFade { 0.52f * (1f - defaultCollapseProgress()) }
                                            } else {
                                                Modifier
                                            }
                                        ),
                                )
                            }
                        }
                    }
                    }

                    // Full-screen Paper Burn Morph behind all player controls (title, buttons, seek bar stay crisp on top)
                    // and covering the entire mesh + full-bleed hero edge-to-edge. Strictly disabled in Queue/Lyrics.
                    if (isBurnRendering && burnProgress > 0.002f) {
                        PaperBurnMorphOverlay(
                            progress = { burnProgress },
                            reverse = false,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    val bottomPadding by animateDpAsState(
                        targetValue = if (isFullScreen || playerStyle == PlayerStyle.DEFAULT) 0.dp else queueSheetState.collapsedBound,
                        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.fullscreenDpSpec(),
                        label = "bottomPadding"
                    )
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier =
                            Modifier
                                .windowInsetsPadding(
                                    WindowInsets.systemBars.only(
                                        if (playerStyle == PlayerStyle.DEFAULT) {
                                            WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                                        } else {
                                            WindowInsetsSides.Horizontal
                                        }
                                    )
                                )
                                .padding(bottom = bottomPadding),
                    ) {
                        run {
                            val topStripHeight = 32.dp
                            val stripTint = if (isNothing) nothingTokens.textPrimary else Color.White
                            val useDarkScrim = !isNothing || nothingTokens.isDark
                            val queueTitle by playerConnection.queueTitle.collectAsState()
                            val originText = mediaMetadata?.let { meta ->
                                val source = queueTitle?.takeIf { it.isNotBlank() }
                                    ?: meta.album?.title?.takeIf { it.isNotBlank() }
                                    ?: "Queue"
                                "Playing from $source"
                            }.orEmpty()
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .statusBarsPadding()
                                    .height(topStripHeight)
                                    .graphicsLayer {
                                        // Smoothly fade the top pill + "Playing from..." together with the backdrop on swipe-down.
                                        alpha = state.progress.coerceIn(0f, 1f)
                                    }
                                    .drawBehind {
                                        if (useDarkScrim) {
                                            val above = 80.dp.toPx()
                                            translate(top = -above) {
                                                drawRect(
                                                    brush = Brush.verticalGradient(
                                                        0f to Color.Black.copy(alpha = 0.28f),
                                                        1f to Color.Transparent,
                                                    ),
                                                    size = androidx.compose.ui.geometry.Size(size.width, size.height + above),
                                                )
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .offset {
                                            val yPx = androidx.compose.ui.unit.lerp(
                                                6.dp,
                                                (topStripHeight - 5.dp).coerceAtLeast(0.dp) / 2,
                                                defaultCollapseProgress(),
                                            ).roundToPx()
                                            IntOffset(0, yPx)
                                        }
                                        .width(38.dp)
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(stripTint.copy(alpha = 0.70f)),
                                )
                                if (originText.isNotEmpty() && defaultCollapseProgress() < 0.98f) {
                                    Text(
                                        text = originText,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = FontWeight.Medium,
                                            shadow = if (useDarkScrim) {
                                                androidx.compose.ui.graphics.Shadow(
                                                    color = Color.Black.copy(alpha = 0.55f),
                                                    offset = Offset(0f, 1f),
                                                    blurRadius = 4f,
                                                )
                                            } else {
                                                null
                                            },
                                        ),
                                        color = stripTint.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .graphicsLayer { alpha = (1f - defaultCollapseProgress()).coerceIn(0f, 1f) }
                                            .clickable(enabled = defaultCollapseProgress() < 0.1f) {
                                                val albumId = mediaMetadata?.album?.id
                                                if (!albumId.isNullOrBlank()) {
                                                    navController.navigateToAlbum(
                                                        albumId = albumId,
                                                        title = mediaMetadata?.album?.title ?: mediaMetadata?.title,
                                                        subtitle = mediaMetadata?.artists?.joinToString(", ") { it.name },
                                                        thumbnailUrl = mediaMetadata?.thumbnailUrl,
                                                    )
                                                    state.collapseSoft()
                                                } else if (playerStyle == PlayerStyle.DEFAULT) {
                                                    showInlineQueue = true
                                                } else {
                                                    queueSheetState.expandSoft()
                                                }
                                            }
                                            .padding(horizontal = 30.dp, vertical = 1.dp),
                                    )
                                }
                            }
                        }
                        var artworkBoxHeightPx by remember { mutableFloatStateOf(1f) }
                        Box(
                            contentAlignment = Alignment.TopCenter,
                            modifier = Modifier
                                .weight(1f)
                                .onSizeChanged { artworkBoxHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                                .then(
                                    if (playerStyle == PlayerStyle.DEFAULT) {
                                        Modifier.pointerInput(showInlineLyrics, showInlineQueue) {
                                            awaitEachGesture {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                if (showInlineLyrics || showInlineQueue || queueSlide.floatValue > 0.01f) {
                                                    return@awaitEachGesture
                                                }
                                                val travel = (artworkBoxHeightPx * 0.55f).coerceAtLeast(1f)
                                                var pulled = 0f
                                                val drag = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                                                    if (overSlop < 0f) {
                                                        pulled = -overSlop
                                                        change.consume()
                                                    }
                                                }
                                                if (drag == null || pulled <= 0f) return@awaitEachGesture
                                                queueDragging = true
                                                val velocity = VelocityTracker()
                                                velocity.addPosition(drag.uptimeMillis, drag.position)
                                                queueSlide.floatValue = (pulled / travel).coerceIn(0f, 1f)
                                                verticalDrag(drag.id) { change ->
                                                    pulled = (pulled - change.positionChange().y).coerceAtLeast(0f)
                                                    velocity.addPosition(change.uptimeMillis, change.position)
                                                    queueSlide.floatValue = (pulled / travel).coerceIn(0f, 1f)
                                                    change.consume()
                                                }
                                                val flick = -velocity.calculateVelocity().y
                                                val shouldOpen = when {
                                                    flick >= 450f -> true
                                                    flick <= -450f -> false
                                                    else -> queueSlide.floatValue >= 0.30f
                                                }
                                                queueDragging = false
                                                if (shouldOpen) {
                                                    deckControlsOpen = true
                                                }
                                                showInlineQueue = shouldOpen
                                                queueReleased++
                                            }
                                        }
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            val currentSliderPosition by rememberUpdatedState(sliderPosition)
                            val sliderPositionProvider = remember { { currentSliderPosition } }
                            val isExpandedProvider = remember(state) { { state.isExpanded } }
                            val isClassicStyle = playerStyle != PlayerStyle.DEFAULT
                            val defaultBtnTint = when {
                                isNothing -> nothingTokens.textPrimary
                                isClassicStyle -> TextBackgroundColor.copy(alpha = 0.90f)
                                else -> Color.White
                            }
                            val defaultBtnBg = when {
                                isNothing -> nothingTokens.surface1
                                isClassicStyle -> textButtonColor.copy(alpha = 0.16f)
                                else -> defaultBtnTint.copy(alpha = 0.18f)
                            }
                            var lyricsMounted by remember { mutableStateOf(false) }
                            var queueMounted by remember { mutableStateOf(false) }
                            LaunchedEffect(showInlineLyrics, showInlineQueue, queueDragging) {
                                if (showInlineLyrics) lyricsMounted = true
                                if (showInlineQueue || queueDragging) queueMounted = true
                            }

                            LaunchedEffect(state.isExpanded, mediaMetadata?.id) {
                                if (state.isExpanded && mediaMetadata != null) {
                                    delay(90L)
                                    if (!lyricsMounted) lyricsMounted = true
                                    delay(120L)
                                    if (!queueMounted) queueMounted = true
                                }
                            }
                            val overlayProgressNow = maxOf(queueSlide.floatValue, animatedOverlayCollapse.value)
                            val lyricsVisible = showInlineLyrics && overlayProgressNow >= 0.02f
                            val queueVisible = !showInlineLyrics && (
                                (showInlineQueue && overlayProgressNow >= 0.02f) ||
                                    (queueDragging && queueSlide.floatValue >= 0.02f)
                                )
                            var lastPortraitPanel by remember { mutableIntStateOf(if (showInlineLyrics) 1 else 2) }
                            LaunchedEffect(showInlineLyrics, showInlineQueue, queueDragging) {
                                when {
                                    showInlineLyrics -> lastPortraitPanel = 1
                                    showInlineQueue || queueDragging -> lastPortraitPanel = 2
                                }
                            }
                            val lyricsFade = when {
                                showInlineLyrics -> ((overlayProgressNow - 0.12f) / 0.72f).coerceIn(0f, 1f)
                                showInlineQueue || queueDragging -> 0f
                                lastPortraitPanel == 1 -> ((overlayProgressNow - 0.30f) / 0.50f).coerceIn(0f, 1f)
                                else -> 0f
                            }
                            val queueFade = when {
                                !showInlineLyrics && (showInlineQueue || queueDragging) ->
                                    ((overlayProgressNow - 0.12f) / 0.72f).coerceIn(0f, 1f)
                                showInlineLyrics -> 0f
                                lastPortraitPanel == 2 -> ((overlayProgressNow - 0.30f) / 0.50f).coerceIn(0f, 1f)
                                else -> 0f
                            }
                            val returnToArtwork: () -> Unit = {
                                showInlineLyrics = false
                                showInlineQueue = false
                            }

                            var headerRowHeightPx by remember { mutableIntStateOf(0) }
                            var liveUpperBoxHeightPx by remember { mutableIntStateOf(0) }
                            LaunchedEffect(
                                deckVisible,
                                deckReveal.value > 0.99f,
                                isDefaultOverlayOpen,
                                queueDragging,
                                liveUpperBoxHeightPx,
                            ) {
                                if (liveUpperBoxHeightPx > 0 &&
                                    !isDefaultOverlayOpen &&
                                    !queueDragging &&
                                    defaultCollapseProgress() < 0.001f &&
                                    deckVisible &&
                                    deckReveal.value > 0.99f
                                ) {
                                    restingUpperBoxHeightPx = liveUpperBoxHeightPx
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged {
                                        liveUpperBoxHeightPx = it.height
                                        if (restingUpperBoxHeightPx == 0 ||
                                            (!isDefaultOverlayOpen && !queueDragging && defaultCollapseProgress() < 0.001f && deckVisible && deckReveal.value > 0.99f)
                                        ) {
                                            restingUpperBoxHeightPx = it.height
                                        }
                                    }
                            ) {
                                val density = LocalDensity.current
                                val headerHeightPx = with(density) { 60.dp.toPx() }
                                val thumbWidthDp = if (videoMode) (48.dp * (16f / 9f)) else 48.dp
                                val targetCenterX = with(density) { (30.dp + thumbWidthDp / 2).toPx() }
                                val targetCenterY = with(density) { (6.dp + 24.dp).toPx() }
                                val targetThumbPx = with(density) { (if (videoMode) thumbWidthDp else 48.dp).toPx() }
                                val startScale = if (videoMode) 1f else artScale
                                val immersiveCardReady = songFullBleedMode && fullBleedCardProgress >= 0.99f
                                val reservedBottomDp = with(density) { headerRowHeightPx.toDp() } + 14.dp
                                val reservedBottomPx = with(density) { reservedBottomDp.toPx() }
                                val topPadPx = with(density) { 8.dp.toPx() }
                                val liveHeaderCornerDp = remember(restingUpperBoxHeightPx, topPadPx, reservedBottomPx, targetThumbPx, startScale, liveUpperBoxHeightPx) {
                                    {
                                        val p = defaultCollapseProgress()
                                        if (p <= 0.001f) {
                                            12f
                                        } else {
                                            val visualCorner = androidx.compose.ui.util.lerp(12f, 10f, p)
                                            val baseH = if (restingUpperBoxHeightPx > 0) {
                                                restingUpperBoxHeightPx.toFloat()
                                            } else {
                                                liveUpperBoxHeightPx.toFloat().coerceAtLeast(1f)
                                            }
                                            val approxArtSide = (baseH - with(density) { 28.dp.toPx() }).coerceAtLeast(1f)
                                            val targetScale = (targetThumbPx / approxArtSide).coerceIn(0.10f, 0.50f)
                                            val actualScale = startScale + (targetScale - startScale) * p
                                            (visualCorner / actualScale.coerceAtLeast(0.05f))
                                        }
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            top = 8.dp,
                                            bottom = reservedBottomDp,
                                        )
                                        .onGloballyPositioned { coords ->
                                            thumbOriginInRoot = coords.localToRoot(Offset.Zero)
                                        }
                                        .paperBurnRevealClip(
                                            active = isBurnRendering && songFullBleedMode && canImmersiveMorph,
                                            progress = { burnProgress },
                                            invert = !isHeroCardMorphed,
                                            rootSize = { burnRootSize },
                                            offsetInRoot = { thumbOriginInRoot },
                                        )
                                        .graphicsLayer {
                                            val p = defaultCollapseProgress()
                                            val baseH = if (restingUpperBoxHeightPx > 0) {
                                                restingUpperBoxHeightPx.toFloat()
                                            } else {
                                                size.height + topPadPx + reservedBottomPx
                                            }
                                            val restingCardH = (baseH - topPadPx - reservedBottomPx).coerceAtLeast(1f)
                                            val artSide = (minOf(size.width, baseH) - with(density) { 28.dp.toPx() }).coerceAtLeast(1f)
                                            val targetScale = (targetThumbPx / artSide).coerceIn(0.10f, 0.50f)
                                            val s = startScale + (targetScale - startScale) * p
                                            val srcCenterY = topPadPx + restingCardH / 2f
                                            val curCenterY = topPadPx + size.height / 2f
                                            val restingDeltaY = srcCenterY - curCenterY
                                            scaleX = s
                                            scaleY = s
                                            translationX = (targetCenterX - size.width / 2f) * p
                                            translationY = restingDeltaY * (1f - p) + (targetCenterY - curCenterY) * p
                                            alpha = if (songFullBleedMode && !canImmersiveMorph) {
                                                0f
                                            } else if (songFullBleedMode && canImmersiveMorph) {
                                                // During burn, PaperBurnRevealShape clips Thumbnail in real time from Frame 1.
                                                if (isBurnRendering || isHeroCardMorphed) 1f else 0f
                                            } else {
                                                1f
                                            }
                                        }
                                        .then(
                                            if (isDefaultOverlayOpen && !songFullBleedMode) {
                                                Modifier.clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = returnToArtwork,
                                                )
                                            } else if (songFullBleedMode && canImmersiveMorph && !isDefaultOverlayOpen) {
                                                Modifier.pointerInput(mediaMetadata?.id, canImmersiveMorph) {
                                                    detectTapGestures(
                                                        onLongPress = {
                                                            heroLongPressHaptic.performHapticFeedback(
                                                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress,
                                                            )
                                                            burnTransitionActive = true
                                                            isHeroCardMorphed = !isHeroCardMorphed
                                                        },
                                                    )
                                                }
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Thumbnail(
                                        sliderPositionProvider = sliderPositionProvider,
                                        modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                                        isPlayerExpanded = isExpandedProvider,
                                        enableMusicVideoSurface = musicVideoEnabled && !state.isDismissed,
                                        onToggleVideoFullscreen = { MusicVideoEngine.setFullscreen(true) },
                                        onOpenVideoQuality = { showVideoQualitySheet = true },
                                        artScale = 1f,
                                        horizontalPadding = pushkar.chorus.music.constants.PlayerCardHorizontalPadding,
                                        suppressCanvas = songFullBleedMode && enableCanvas && prewarmedCanvas != null && !overlayActiveForVisuals,
                                        canvasArtworkOverride = if (enableCanvas) prewarmedCanvas else null,
                                        swipeEnabled = !songFullBleedMode && !overlayActiveForVisuals,
                                        collapseCornerRadiusDp = liveHeaderCornerDp,
                                        artworkMorphEnabled = artworkMorphEnabled && (!songFullBleedMode || fullBleedCardProgress > 0.5f || (canImmersiveMorph && cardMorphProgress >= 0.5f)),
                                        crossfadeMillis = artworkCrossfadeMillis,
                                        artworkMetadataOverride = artworkMetadata,
                                        onMorphActiveChange = { isArtworkMorphActive = it },
                                        onFrameSampled = if (!isNothing && (
                                        defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.LIVING_MESH ||
                                            defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
                                        )
                                ) {
                                            { bmp ->
                                                val img = bmp.asImageBitmap()
                                                val sampled = computeImageLuminance(img)
                                                val pixel = bmp.getPixel(bmp.width / 2, bmp.height / 2)
                                                if (sampled != null) {
                                                    motionArtColor = Color(pixel)
                                                    motionArtFrame = img
                                                } else {
                                                    bmp.recycle()
                                                }
                                            }
                                        } else {
                                            null
                                        },
                                        trailingHeaderContent = {}
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 60.dp)
                                ) {
                                    PlayerLyricsOverlayHost(
                                        mounted = lyricsMounted,
                                        showInlineLyrics = showInlineLyrics,
                                        lyricsVisible = lyricsVisible,
                                        lyricsFade = { lyricsFade },
                                        mediaMetadata = mediaMetadata,
                                        positionProvider = { effectivePosition },
                                        fullScreenLyrics = fullScreenLyrics,
                                        controlsOpen = deckControlsOpen,
                                        onRevealControls = { deckControlsOpen = true },
                                        onToggleControls = { deckControlsOpen = !deckControlsOpen },
                                        onSetControlsOpen = { deckControlsOpen = it },
                                    )
                                    PlayerQueueOverlayHost(
                                        mounted = queueMounted,
                                        queueVisible = queueVisible,
                                        queueDragging = queueDragging,
                                        queueSlide = { queueSlide.floatValue },
                                        queueFade = { queueFade },
                                        state = state,
                                        navController = navController,
                                        pureBlack = pureBlack,
                                        hasLyrics = hasLyrics,
                                        playerBackground = playerBackground,
                                        onScrollHideDeck = {
                                            if (showInlineQueue || fullScreenLyrics) {
                                                deckControlsOpen = false
                                            }
                                        },
                                        onScrollRevealDeck = {
                                            if (showInlineQueue) {
                                                deckControlsOpen = true
                                            }
                                        },
                                    )
                                }

                                mediaMetadata?.let { meta ->
                                    val showBestPart by rememberPreference(
                                        pushkar.chorus.music.constants.ShowBestPartKey,
                                        defaultValue = true,
                                    )
                                    val lyricsForBestPart by playerConnection.currentLyrics.collectAsState(initial = null)
                                    val isCrossmixTransitioning by playerConnection.isCrossmixTransitioning.collectAsState()
                                    val bestPartStartMs = rememberBestPartStartMs(
                                        songId = meta.id,
                                        durationMs = duration,
                                        lyricsRaw = lyricsForBestPart?.lyrics,
                                        enabled = showBestPart,
                                    )
                                    val headerIndentPx = with(density) { (thumbWidthDp + 12.dp).toPx() }
                                    val bestPartOffsetPx = with(density) { 26.dp.toPx() }
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .align(Alignment.TopCenter)
                                            .fillMaxWidth()
                                            .height(34.dp)
                                            .graphicsLayer {
                                                val p = defaultCollapseProgress()
                                                val effectiveUpperHeight = when {
                                                    !isDefaultOverlayOpen && !queueDragging && p < 0.001f && liveUpperBoxHeightPx > 0 ->
                                                        liveUpperBoxHeightPx
                                                    liveUpperBoxHeightPx > 0 && restingUpperBoxHeightPx > 0 ->
                                                        minOf(restingUpperBoxHeightPx, liveUpperBoxHeightPx)
                                                    else ->
                                                        restingUpperBoxHeightPx.takeIf { it > 0 } ?: liveUpperBoxHeightPx
                                                }
                                                val restingTop = (effectiveUpperHeight - headerRowHeightPx).coerceAtLeast(0)
                                                translationY = restingTop - bestPartOffsetPx
                                                alpha = ((0.18f - p) / 0.18f).coerceIn(0f, 1f)
                                            },
                                    ) {
                                        BestPartPill(
                                            songId = meta.id,
                                            bestPartMs = bestPartStartMs,
                                            enabled = showBestPart,
                                            isMixing = isCrossmixTransitioning,
                                            isActive = !state.isCollapsed && !state.isDismissed && !isDefaultOverlayOpen,
                                            contentColor = TextBackgroundColor,
                                            positionProvider = { sliderPosition ?: effectivePosition },
                                            onSeek = { targetMs ->
                                                lastManualSeekTime = System.currentTimeMillis()
                                                position = targetMs
                                                if (isCasting) {
                                                    castHandler?.seekTo(targetMs)
                                                } else {
                                                    playerConnection.player.seekTo(targetMs)
                                                }
                                            },
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .fillMaxWidth()
                                            .onSizeChanged {
                                                if (headerRowHeightPx == 0 || defaultCollapseProgress() < 0.001f) {
                                                    headerRowHeightPx = it.height
                                                }
                                            }
                                            .graphicsLayer {
                                                compositingStrategy = CompositingStrategy.ModulateAlpha
                                                val p = defaultCollapseProgress()
                                                val effectiveUpperHeight = when {
                                                    !isDefaultOverlayOpen && !queueDragging && p < 0.001f && liveUpperBoxHeightPx > 0 ->
                                                        liveUpperBoxHeightPx
                                                    liveUpperBoxHeightPx > 0 && restingUpperBoxHeightPx > 0 ->
                                                        minOf(restingUpperBoxHeightPx, liveUpperBoxHeightPx)
                                                    else ->
                                                        restingUpperBoxHeightPx.takeIf { it > 0 } ?: liveUpperBoxHeightPx
                                                }
                                                val restingTop = (effectiveUpperHeight - headerRowHeightPx).coerceAtLeast(0)
                                                translationY = restingTop * (1f - p)
                                            }
                                            .layout { measurable, constraints ->
                                                val indent = (headerIndentPx * defaultCollapseProgress()).roundToInt()
                                                val placeable = measurable.measure(constraints.offset(horizontal = -indent))
                                                layout(
                                                    constraints.constrainWidth(placeable.width + indent),
                                                    constraints.constrainHeight(placeable.height),
                                                ) {
                                                    placeable.placeRelative(indent, 0)
                                                }
                                            }
                                    ) {
                                        MorphingTrackHeaderRow(
                                            mediaMetadata = meta,
                                            currentSong = currentSong,
                                            navController = navController,
                                            state = state,
                                            textColor = TextBackgroundColor,
                                            buttonBg = defaultBtnBg,
                                            buttonTint = defaultBtnTint,
                                            popoverSurfaceColor = popoverSurfaceColor,
                                            popoverContentColor = popoverContentColor,
                                            popoverBorderColor = popoverBorderColor,
                                            popoverDividerColor = popoverDividerColor,
                                            onReturnToArtwork = returnToArtwork,
                                            collapseProgress = defaultCollapseProgress,
                                            showThumbnail = false,
                                            isVideo = videoMode,
                                            isClassic = isClassicStyle,
                                            fullBleedSwipeEnabled = songFullBleedMode,
                                            canSkipPrevious = canSkipPrevious,
                                            canSkipNext = canSkipNext,
                                        )
                                    }
                                }
                            }
                            }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = if (deckReveal.value <= 0.001f) 0f else deckAlpha.value.coerceIn(0f, 1f)
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                                    val h = (placeable.height * deckReveal.value.coerceIn(0f, 1f)).toInt()
                                        .coerceIn(constraints.minHeight, constraints.maxHeight)
                                    layout(placeable.width, h) {
                                        if (h > 0) {
                                            placeable.placeRelative(0, 0)
                                        }
                                    }
                                }
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                mediaMetadata?.let {
                                    controlsContent(it)
                                }
                                Spacer(Modifier.height(if (playerStyle == PlayerStyle.DEFAULT) 12.dp else 30.dp))
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !isFullScreen && playerStyle == PlayerStyle.CLASSIC,
                enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically(targetOffsetY = { it }) + fadeOut(),
                modifier = Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Auto },
            ) {
                Queue(
                    state = queueSheetState,
                    playerBottomSheetState = state,
                    navController = navController,
                    background = if (useBlackBackground) Color.Black else MaterialTheme.colorScheme.surface,
                    onBackgroundColor = onBackgroundColor,
                    TextBackgroundColor = TextBackgroundColor,
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    pureBlack = pureBlack,
                    showInlineLyrics = showInlineLyrics,
                    hasLyrics = hasLyrics,
                    playerBackground = playerBackground,
                    onToggleLyrics = {
                        showInlineLyrics = !showInlineLyrics
                    },
                )
            }

            if (showAudioDeviceBottomSheet) {
                pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet(
                    onDismiss = { showAudioDeviceBottomSheet = false }
                )
            }
    }
    }
    }
}
