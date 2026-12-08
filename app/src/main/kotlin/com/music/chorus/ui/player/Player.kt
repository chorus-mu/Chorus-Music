package pushkar.chorus.music.ui.player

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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.toArgb
import coil3.size.Size as CoilSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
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
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AudioQuality
import pushkar.chorus.music.constants.AudioQualityKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.HidePlayerThumbnailKey
import pushkar.chorus.music.constants.HideStatusBarOnFullscreenKey
import pushkar.chorus.music.constants.EnableLyricsThumbnailPlayPauseKey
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
import pushkar.chorus.music.constants.SwipeLyricsKey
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
import pushkar.chorus.music.ui.player.MeshGradientBackground
import pushkar.chorus.music.ui.player.rememberArtworkMeshPalette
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
import pushkar.chorus.music.ui.menu.OldPlayerMenu
import pushkar.chorus.music.ui.menu.PlayerMenu
import pushkar.chorus.music.ui.component.VolumeSlider
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.PlayerColorExtractor
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.ui.utils.ShowOffsetDialog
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
import pushkar.chorus.music.applecanvas.AppleMusicCanvasProvider
import pushkar.chorus.music.canvas.CanvasArtwork
import pushkar.chorus.music.canvas.TidalCanvasProvider
import pushkar.chorus.music.constants.CanvasThumbnailAnimationKey
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.ui.player.CanvasArtworkPlaybackCache
import pushkar.chorus.music.ui.player.normalizeCanvasArtistName
import pushkar.chorus.music.ui.player.normalizeCanvasSongTitle
import pushkar.chorus.music.chorusmusiccanvas.chorusmusicCanvasProvider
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
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val clipboardManager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val showCodecOnPlayer by rememberPreference(pushkar.chorus.music.constants.ShowCodecOnPlayerKey, false)
    val hidePlayerSlider by rememberPreference(pushkar.chorus.music.constants.HidePlayerSliderKey, false)
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) = rememberPreference(HidePlayerThumbnailKey, false)
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, true)
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val trackChoreography = rememberTrackChoreography(mediaMetadata)
    val textMetadata = trackChoreography.text.value ?: mediaMetadata
    val artworkMetadata = trackChoreography.artwork.value ?: mediaMetadata
    val detailMetadata = trackChoreography.detail.value ?: mediaMetadata
    val ambientMetadata = trackChoreography.ambient.value ?: mediaMetadata

    val isLocalMedia = mediaMetadata?.id?.isLocalMediaId() == true

    val playerBackgroundPref by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GRADIENT
    )
    val playerBackground = if (isLocalMedia) PlayerBackgroundStyle.DEFAULT else playerBackgroundPref
    val staticColor by rememberPreference(PlayerStaticColorKey, defaultValue = 0xFF1A1A1A.toInt())
    val gradientStopsRaw by rememberPreference(PlayerGradientStopsKey, defaultValue = "")
    val gradientStops = remember(gradientStopsRaw) { decodeGradientStops(gradientStopsRaw) }
    val gradientAngle by rememberPreference(PlayerGradientAngleKey, defaultValue = 90f)
    var liveCanvasFrame by remember { mutableStateOf<Bitmap?>(null) }
    LaunchedEffect(mediaMetadata?.id) {
        liveCanvasFrame = null
    }

    val playerStyle by rememberEnumPreference(
        key = PlayerStyleKey,
        defaultValue = PlayerStyle.DEFAULT
    )
    val defaultPlayerTheme by rememberEnumPreference(
        key = pushkar.chorus.music.constants.DefaultPlayerThemeKey,
        defaultValue = pushkar.chorus.music.constants.DefaultPlayerTheme.MESH
    )
    val defaultFullBleedArt by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultFullBleedArtKey,
        defaultValue = false
    )
    val defaultMeshIntensity by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultMeshIntensityKey,
        defaultValue = 1.0f
    )
    val defaultLyricsQueueBlur by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey,
        defaultValue = true
    )
    val defaultBackdropCrossfadeMs by rememberPreference(
        key = pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey,
        defaultValue = 900
    )
    val reduceDynamicBlur by rememberPreference(
        key = pushkar.chorus.music.constants.ReduceDynamicBlurKey,
        defaultValue = false
    )
    val playerButtonsStyle by rememberEnumPreference(
        key = PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.DEFAULT
    )

    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }

    val dataSaverEnabled by rememberPreference(
        key = pushkar.chorus.music.constants.DataSaverEnabledKey,
        defaultValue = false
    )
    val enableCanvasPref by rememberPreference(CanvasThumbnailAnimationKey, true)
    val enableCanvas = if (dataSaverEnabled) false else enableCanvasPref

    val shouldUseDarkButtonColors = remember(playerBackground, useDarkTheme) {
        when (playerBackground) {
            PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED,
            PlayerBackgroundStyle.LIVE_MESH, PlayerBackgroundStyle.FLUID_MESH,
            PlayerBackgroundStyle.STATIC, PlayerBackgroundStyle.CUSTOM_GRADIENT -> true
            PlayerBackgroundStyle.DEFAULT -> useDarkTheme
        }
    }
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
    val swipeLyrics by rememberPreference(SwipeLyricsKey, false)
    val enableLyricsThumbnailPlayPause by rememberPreference(EnableLyricsThumbnailPlayPauseKey, false)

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
                    currentLyricsTopLevel?.lyrics.orEmpty(),
                    currentSong?.title ?: ""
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
    val gradientColorsCache = remember { mutableMapOf<String, List<Color>>() }

    if (!canSkipNext && automix.isNotEmpty()) {
        playerConnection.service.addToQueueAutomix(automix[0], 0)
    }

    val bluetoothDeviceName by produceState<String?>(initialValue = getConnectedBluetoothDeviceName(context)) {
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
    val systemVolume by produceState(
        initialValue = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxSystemVolume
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
    val fallbackColor = MaterialTheme.colorScheme.surface.toArgb()

    LaunchedEffect(mediaMetadata?.id, playerBackground, playerStyle) {
        if (playerStyle == PlayerStyle.DEFAULT || playerBackground == PlayerBackgroundStyle.GRADIENT || playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
            val currentMetadata = mediaMetadata
            if (currentMetadata != null && currentMetadata.thumbnailUrl != null) {
                val cachedColors = gradientColorsCache[currentMetadata.id]
                if (cachedColors != null) {
                    gradientColors = cachedColors
                    return@LaunchedEffect
                }
                withContext(Dispatchers.IO) {
                    val request = ImageRequest.Builder(context)
                        .data(currentMetadata.thumbnailUrl)
                        .size(100, 100)
                        .allowHardware(false)
                        .memoryCacheKey("gradient_${currentMetadata.id}")
                        .build()

                    val result = runCatching { context.imageLoader.execute(request) }.getOrNull()
                    if (result != null) {
                        val bitmap = result.image?.toBitmap()
                        if (bitmap != null) {
                            val palette = withContext(Dispatchers.Default) {
                                Palette.from(bitmap)
                                    .maximumColorCount(8)
                                    .resizeBitmapArea(100 * 100)
                                    .generate()
                            }
                            val extractedColors = if (playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
                                listOfNotNull(
                                    palette.getVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getLightVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getDarkVibrantColor(fallbackColor).let { Color(it) },
                                    palette.getMutedColor(fallbackColor).let { Color(it) },
                                    palette.getLightMutedColor(fallbackColor).let { Color(it) },
                                    palette.getDarkMutedColor(fallbackColor).let { Color(it) }
                                ).distinct()
                            } else {
                                PlayerColorExtractor.extractGradientColors(
                                    palette = palette,
                                    fallbackColor = fallbackColor
                                )
                            }
                            gradientColorsCache[currentMetadata.id] = extractedColors
                            withContext(Dispatchers.Main) { gradientColors = extractedColors }
                        }
                    }
                }
            }
        } else {
            gradientColors = emptyList()
        }
    }

    val TextBackgroundColor by animateColorAsState(
        targetValue = when {
            isLocalMedia -> Color.White
            playerStyle == PlayerStyle.DEFAULT -> Color.White
            playerBackground == PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
            else -> Color.White
        },
        label = "TextBackgroundColor"
    )

    val icBackgroundColor by animateColorAsState(
        targetValue = when {
            isLocalMedia -> Color.Black
            playerStyle == PlayerStyle.DEFAULT -> Color.Black
            playerBackground == PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.surface
            else -> Color.Black
        },
        label = "icBackgroundColor"
    )

    val (textButtonColor, iconButtonColor) = when {
        isLocalMedia ||
                playerBackground == PlayerBackgroundStyle.BLUR ||
                playerBackground == PlayerBackgroundStyle.GRADIENT ||
                playerBackground == PlayerBackgroundStyle.GLOW_ANIMATED ||
                playerBackground == PlayerBackgroundStyle.LIVE_MESH -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT -> Pair(Color.White, Color.Black)
                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary
                )

                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    MaterialTheme.colorScheme.onTertiary
                )
            }
        }

        else -> {
            when (playerButtonsStyle) {
                PlayerButtonsStyle.DEFAULT ->
                    if (useDarkTheme) Pair(Color.White, Color.Black)
                    else Pair(Color.Black, Color.White)

                PlayerButtonsStyle.PRIMARY -> Pair(
                    MaterialTheme.colorScheme.primary,
                    MaterialTheme.colorScheme.onPrimary
                )

                PlayerButtonsStyle.TERTIARY -> Pair(
                    MaterialTheme.colorScheme.tertiary,
                    MaterialTheme.colorScheme.onTertiary
                )
            }
        }
    }

    val (sideButtonContainerColor, sideButtonContentColor) = when (playerButtonsStyle) {
        PlayerButtonsStyle.DEFAULT -> Pair(
            Color.White.copy(alpha = 0.2f),
            Color.White
        )

        PlayerButtonsStyle.PRIMARY -> Pair(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.onPrimaryContainer
        )

        PlayerButtonsStyle.TERTIARY -> Pair(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.onTertiaryContainer
        )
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

    LaunchedEffect(sleepTimerEnabled) {
        if (sleepTimerEnabled) {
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
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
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

                    OutlinedIconButton(
                        onClick = {
                            showSleepTimerDialog = false
                            playerConnection.service.sleepTimer.start(-1)
                        },
                    ) {
                        Text(stringResource(R.string.end_of_song))
                    }
                }
            },
        )
    }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showInlineLyrics by rememberSaveable {
        mutableStateOf(false)
    }
    var showInlineQueue by rememberSaveable {
        mutableStateOf(false)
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

    val hideStatusBarOnFullscreen by rememberPreference(HideStatusBarOnFullscreenKey, defaultValue = false)

    DisposableEffect(isFullScreen, hideStatusBarOnFullscreen) {
        val window = (context as? android.app.Activity)?.window
        if (window != null) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullScreen && hideStatusBarOnFullscreen) {
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            } else {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }

        onDispose {
            if (window != null) {
                val insetsController = WindowCompat.getInsetsController(window, window.decorView)
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }
    }

    LaunchedEffect(isPlaying, isCasting) {
        if (!isCasting && isPlaying) {
            while (isActive) {
                delay(100)
                if (sliderPosition == null) {
                    position = playerConnection.player.currentPosition
                    duration = playerConnection.player.duration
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

    val bottomSheetBackgroundColor = when {
        isLocalMedia -> Color.Black
        playerStyle == PlayerStyle.DEFAULT -> Color.Transparent
        playerBackground in listOf(
            PlayerBackgroundStyle.BLUR,
            PlayerBackgroundStyle.GRADIENT,
            PlayerBackgroundStyle.GLOW_ANIMATED
        ) ->
            MaterialTheme.colorScheme.surfaceContainer

        playerBackground == PlayerBackgroundStyle.LIVE_MESH -> Color.Black
        else ->
            if (useBlackBackground) Color.Black
            else MaterialTheme.colorScheme.surfaceContainer
    }

    val backgroundAlpha = state.progress.coerceIn(0f, 1f)
    val isDefaultOverlayOpen = showInlineLyrics || showInlineQueue
    var restingUpperBoxHeightPx by remember { mutableIntStateOf(0) }

    val queueSlide = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var queueDragging by remember { mutableStateOf(false) }
    var queueReleased by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    var deckControlsOpen by remember { mutableStateOf(true) }
    val fullScreenLyrics by rememberPreference(FullScreenLyricsKey, true)

    val overlayEasing = remember { androidx.compose.animation.core.CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f) }
    val animatedOverlayCollapse = animateFloatAsState(
        targetValue = if (showInlineLyrics || showInlineQueue) 1f else 0f,
        animationSpec = tween(durationMillis = 380, easing = overlayEasing),
        label = "overlayCollapseFlight"
    )
    LaunchedEffect(showInlineQueue, queueDragging, queueReleased) {
        if (queueDragging) return@LaunchedEffect
        val target = if (showInlineQueue && !showInlineLyrics) 1f else 0f
        val from = queueSlide.floatValue
        if (kotlin.math.abs(target - from) < 0.001f) {
            queueSlide.floatValue = target
            return@LaunchedEffect
        }
        val duration = (380f * kotlin.math.abs(target - from)).toInt().coerceAtLeast(80)
        androidx.compose.animation.core.animate(
            initialValue = from,
            targetValue = target,
            animationSpec = tween(durationMillis = duration, easing = overlayEasing),
        ) { value, _ ->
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
            showInlineLyrics = false
            showInlineQueue = false
            deckControlsOpen = true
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
            maxOf(queueSlide.floatValue, animatedOverlayCollapse.value)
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
    val overlayPanelReady by remember(isDefaultOverlayOpen) {
        derivedStateOf {
            (isDefaultOverlayOpen &&
                (animatedOverlayCollapse.value >= 0.90f || queueSlide.floatValue >= 0.90f)) ||
                (queueDragging && queueSlide.floatValue >= 0.15f)
        }
    }

    val enableMusicVideoPref by rememberPreference(
        key = pushkar.chorus.music.constants.EnableMusicVideoKey,
        defaultValue = false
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
    var showVideoQualitySheet by remember { mutableStateOf(false) }

    LaunchedEffect(playerConnection.player, enableMusicVideoPref, dataSaverEnabled) {
        MusicVideoEngine.attach(playerConnection.player)
        MusicVideoEngine.setEnabled(enableMusicVideoPref && !dataSaverEnabled)
    }

    BottomSheet(
        state = state,
        modifier = modifier,
        background = {
            val backgroundThumbnailUrl = mediaMetadata?.thumbnailUrl
                ?: playerConnection.player.currentMediaItem?.mediaMetadata?.artworkUri?.toString()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bottomSheetBackgroundColor)
            ) {
                if (playerStyle == PlayerStyle.DEFAULT) {
                    val density = LocalDensity.current
                    val isBgLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
                    val defaultHeroMode = defaultFullBleedArt && !isBgLandscape && !videoMode
                    val statusTopPx = with(density) { WindowInsets.systemBars.getTop(density).toFloat() }
                    val heroHeightPx = statusTopPx + (restingUpperBoxHeightPx.takeIf { it > 0 }?.toFloat() ?: 900f) * 0.92f
                    DefaultPlayerBackdrop(
                        artworkUrl = backgroundThumbnailUrl,
                        gradientColors = gradientColors,
                        p = defaultCollapseProgress,
                        theme = defaultPlayerTheme,
                        seamY = {
                            if (defaultHeroMode) {
                                // Start the 2D mesh inside the middle of the hero bottom fade
                                // so Row-0 never meets the mesh at a visible horizontal line.
                                heroHeightPx * (1f - HERO_FADE_FRACTION * 0.55f)
                            } else {
                                // Card mode: full 2D mesh fills the entire backdrop with no seam line.
                                0f
                            }
                        },
                        overlayOpen = isDefaultOverlayOpen,
                        blurOnOverlay = defaultLyricsQueueBlur,
                        vibranceMultiplier = defaultMeshIntensity,
                        fadeDurationMs = defaultBackdropCrossfadeMs,
                        reduceMotion = reduceDynamicBlur,
                        trackKey = mediaMetadata?.id,
                        canvasFrame = liveCanvasFrame,
                        modifier = Modifier
                    )
                    if (defaultHeroMode && backgroundThumbnailUrl != null && backgroundAlpha > 0.01f) {
                        val heroAlpha = (1f - defaultCollapseProgress() * 1.4f).coerceIn(0f, 1f)
                        if (heroAlpha > 0.01f) {
                            val heroCanvasSource by rememberEnumPreference(
                                pushkar.chorus.music.constants.CanvasSourceKey,
                                pushkar.chorus.music.constants.CanvasSource.APPLE_MUSIC,
                            )
                            val heroCanvas = rememberTrackCanvasArtwork(
                                mediaId = mediaMetadata?.id,
                                songTitle = mediaMetadata?.title,
                                artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
                                albumName = mediaMetadata?.album?.title,
                                canvasSource = heroCanvasSource,
                                enabled = enableCanvasPref,
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(with(density) { heroHeightPx.toDp() })
                                    .graphicsLayer { alpha = heroAlpha }
                                    .artworkBottomFade { HERO_FADE_FRACTION }
                            ) {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(backgroundThumbnailUrl)
                                        .size(CoilSize.ORIGINAL)
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                if (heroCanvas != null) {
                                    CanvasArtworkPlayer(
                                        primaryUrl = heroCanvas.animated,
                                        fallbackUrl = heroCanvas.videoUrl,
                                        isPlaying = isPlaying,
                                        onFrameSampled = { liveCanvasFrame = it },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }
                    }
                } else {
                when (playerBackground) {
                    PlayerBackgroundStyle.BLUR -> {
                        AnimatedContent(
                            targetState = backgroundThumbnailUrl,
                            transitionSpec = {
                                fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                            },
                            label = "blurBackground"
                        ) { thumbnailUrl ->
                            if (thumbnailUrl != null) {
                                Box(modifier = Modifier.alpha(backgroundAlpha)) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(thumbnailUrl)
                                            .size(100, 100)
                                            .allowHardware(false)
                                            .build(),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .blur(if (useDarkTheme) 150.dp else 100.dp)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(Color.Black.copy(alpha = 0.3f))
                                    )
                                }
                            }
                        }
                    }

                    PlayerBackgroundStyle.GRADIENT -> {
                        AnimatedContent(
                            targetState = gradientColors,
                            transitionSpec = {
                                fadeIn(tween(800)).togetherWith(fadeOut(tween(800)))
                            },
                            label = "gradientBackground"
                        ) { colors ->
                            if (colors.isNotEmpty()) {
                                val gradientColorStops = if (colors.size >= 3) {
                                    arrayOf(
                                        0.0f to colors[0],
                                        0.5f to colors[1],
                                        1.0f to colors[2]
                                    )
                                } else {
                                    val secondColor = if (colors.size > 1) colors[1] else colors[0].copy(alpha = 0.75f)
                                    arrayOf(
                                        0.0f to colors[0],
                                        0.55f to secondColor,
                                        1.0f to Color.Black
                                    )
                                }
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .alpha(backgroundAlpha)
                                        .background(Brush.verticalGradient(colorStops = gradientColorStops))
                                        .background(Color.Black.copy(alpha = 0.2f))
                                )
                            }
                        }
                    }

                    PlayerBackgroundStyle.GLOW_ANIMATED -> {
                        AnimatedContent(
                            targetState = gradientColors,
                            transitionSpec = {
                                fadeIn(tween(1200)) togetherWith fadeOut(tween(1200))
                            },
                            label = "GlowAnimatedContent"
                        ) { colors ->
                            if (colors.isNotEmpty()) {
                                val infiniteTransition =
                                    rememberInfiniteTransition(label = "GlowAnimation")

                                val progress by infiniteTransition.animateFloat(
                                    initialValue = 0f,
                                    targetValue = 1f,
                                    animationSpec = infiniteRepeatable(
                                        animation = tween(20000, easing = LinearEasing),
                                        repeatMode = RepeatMode.Restart
                                    ),
                                    label = "glowProgress"
                                )

                                fun rotatedColorAt(index: Int): Color {
                                    val size = colors.size
                                    val idx = index.toFloat() + progress * size
                                    val a = kotlin.math.floor(idx).toInt() % size
                                    val b = (a + 1) % size
                                    val frac = idx - kotlin.math.floor(idx)
                                    return androidx.compose.ui.graphics.lerp(
                                        colors.getOrElse(a) { Color.DarkGray },
                                        colors.getOrElse(b) { Color.DarkGray },
                                        frac
                                    )
                                }

                                fun oscillate(
                                    min: Float,
                                    max: Float,
                                    phase: Float,
                                    speed: Float = 1f
                                ): Float {
                                    val v = kotlin.math.sin(
                                        2f * kotlin.math.PI.toFloat() * (progress * speed + phase)
                                    )
                                    return min + (max - min) * ((v + 1f) * 0.5f)
                                }

                                val color1 = rotatedColorAt(0)
                                val color2 = rotatedColorAt(1)
                                val color3 = rotatedColorAt(2)
                                val color4 = rotatedColorAt(3)
                                val color5 = rotatedColorAt(4)
                                val color6 = rotatedColorAt(5)

                                val o1x = oscillate(0.0f, 1.0f, 0.00f, 1.0f)
                                val o1y = oscillate(0.0f, 0.5f, 0.07f, 1.0f)
                                val r1 = oscillate(0.8f, 1.6f, 0.12f, 1.0f)

                                val o2x = oscillate(1.0f, 0.0f, 0.2f, 1.0f)
                                val o2y = oscillate(0.5f, 1.0f, 0.25f, 1.0f)
                                val r2 = oscillate(0.7f, 1.5f, 0.18f, 1.0f)

                                val o3x = oscillate(0.2f, 0.8f, 0.33f, 1.0f)
                                val o3y = oscillate(0.8f, 0.2f, 0.36f, 1.0f)
                                val r3 = oscillate(0.6f, 1.4f, 0.29f, 1.0f)

                                val o4x = oscillate(0.3f, 0.7f, 0.44f, 1.0f)
                                val o4y = oscillate(0.2f, 0.8f, 0.41f, 1.0f)
                                val r4 = oscillate(0.9f, 1.7f, 0.47f, 1.0f)

                                val o5x = oscillate(0.4f, 0.6f, 0.55f, 1.0f)
                                val o5y = oscillate(0.0f, 1.0f, 0.51f, 1.0f)
                                val r5 = oscillate(0.7f, 1.5f, 0.58f, 1.0f)

                                val o6x = oscillate(0.0f, 1.0f, 0.66f, 1.0f)
                                val o6y = oscillate(0.5f, 0.7f, 0.62f, 1.0f)
                                val r6 = oscillate(0.8f, 1.8f, 0.69f, 1.0f)

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .alpha(backgroundAlpha)
                                        .drawWithCache {
                                            val width = size.width
                                            val height = size.height
                                            val baseColor = Color(0xFF050505)

                                            val brush1 = Brush.radialGradient(
                                                colors = listOf(
                                                    color1.copy(alpha = 0.85f),
                                                    color1.copy(alpha = 0.5f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o1x, height * o1y),
                                                radius = width * r1
                                            )
                                            val brush2 = Brush.radialGradient(
                                                colors = listOf(
                                                    color2.copy(alpha = 0.8f),
                                                    color2.copy(alpha = 0.45f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o2x, height * o2y),
                                                radius = width * r2
                                            )
                                            val brush3 = Brush.radialGradient(
                                                colors = listOf(
                                                    color3.copy(alpha = 0.75f),
                                                    color3.copy(alpha = 0.4f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o3x, height * o3y),
                                                radius = width * r3
                                            )
                                            val brush4 = Brush.radialGradient(
                                                colors = listOf(
                                                    color4.copy(alpha = 0.7f),
                                                    color4.copy(alpha = 0.35f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o4x, height * o4y),
                                                radius = width * r4
                                            )
                                            val brush5 = Brush.radialGradient(
                                                colors = listOf(
                                                    color5.copy(alpha = 0.65f),
                                                    color5.copy(alpha = 0.3f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o5x, height * o5y),
                                                radius = width * r5
                                            )
                                            val brush6 = Brush.radialGradient(
                                                colors = listOf(
                                                    color6.copy(alpha = 0.6f),
                                                    color6.copy(alpha = 0.25f),
                                                    Color.Transparent
                                                ),
                                                center = Offset(width * o6x, height * o6y),
                                                radius = width * r6
                                            )

                                            onDrawBehind {
                                                drawRect(color = baseColor)
                                                drawRect(brush = brush1)
                                                drawRect(brush = brush2)
                                                drawRect(brush = brush3)
                                                drawRect(brush = brush4)
                                                drawRect(brush = brush5)
                                                drawRect(brush = brush6)
                                            }
                                        }
                                )
                            }
                        }
                    }

                    PlayerBackgroundStyle.LIVE_MESH -> {
                        val infiniteTransition = rememberInfiniteTransition(label = "playerLiveMesh")
                        val rotation by infiniteTransition.animateFloat(
                            initialValue = 0f,
                            targetValue = 360f,
                            animationSpec = infiniteRepeatable(
                                animation = tween(60000, easing = LinearEasing),
                                repeatMode = RepeatMode.Restart
                            ),
                            label = "playerLiveMeshRotation"
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(backgroundAlpha)
                                .graphicsLayer {
                                    scaleX = 1.5f
                                    scaleY = 1.5f
                                }
                        ) {
                            val matrix = remember { ColorMatrix().apply { setToSaturation(1.6f) } }
                            val activeCanvasFrame = liveCanvasFrame?.takeUnless { it.isRecycled }
                            if (activeCanvasFrame != null) {
                                androidx.compose.foundation.Image(
                                    bitmap = activeCanvasFrame.asImageBitmap(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(matrix),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .blur(40.dp)
                                        .graphicsLayer { rotationZ = rotation }
                                )
                            } else {
                                AsyncImage(
                                    model = ImageRequest.Builder(context)
                                        .data(backgroundThumbnailUrl)
                                        .size(128, 128)
                                        .allowHardware(false)
                                        .build(),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    colorFilter = ColorFilter.colorMatrix(matrix),
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .blur(40.dp)
                                        .graphicsLayer { rotationZ = rotation }
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.3f))
                            )
                        }
                    }

                    PlayerBackgroundStyle.FLUID_MESH -> {
                        val palette = rememberArtworkMeshPalette(
                            imageUrl = backgroundThumbnailUrl,
                            canvasFrame = liveCanvasFrame
                        )
                        MeshGradientBackground(
                            palette = palette,
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(backgroundAlpha),
                            driftMillis = 20_000
                        )
                    }

                    PlayerBackgroundStyle.STATIC -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(backgroundAlpha)
                                .background(Color(staticColor))
                        )
                    }

                    PlayerBackgroundStyle.CUSTOM_GRADIENT -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .alpha(backgroundAlpha)
                                .tiltedGradient(gradientStops, gradientAngle)
                        )
                    }

                    PlayerBackgroundStyle.DEFAULT -> {

                    }
                }
                }
            }
        },
        onDismiss = {
            playerConnection.service.clearAutomix()
            playerConnection.player.stop()
            playerConnection.player.clearMediaItems()
        },
        collapsedContent = {
            MiniPlayer(
                positionState = positionState,
                durationState = durationState
            )
        },
        overlayContent = {
            if (showVideoQualitySheet) {
                VideoQualitySheet(
                    onDismiss = { showVideoQualitySheet = false }
                )
            }
        },
    ) {
    CompositionLocalProvider(
        LocalDefaultChrome provides (playerStyle == PlayerStyle.DEFAULT),
        LocalChromeSoftened provides (
            playerStyle == PlayerStyle.DEFAULT &&
                !isDefaultOverlayOpen &&
                (defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.MESH ||
                    defaultPlayerTheme == pushkar.chorus.music.constants.DefaultPlayerTheme.LEGACY)
            ),
        LocalDefaultGradientColors provides gradientColors,
    ) {
    val isDarkPlayerSurface = playerStyle == PlayerStyle.DEFAULT || playerBackground != PlayerBackgroundStyle.DEFAULT || useDarkTheme
    val dominantPlayerTint = remember(playerStyle, playerBackground, gradientColors, staticColor, gradientStops) {
        when {
            playerStyle == PlayerStyle.DEFAULT -> gradientColors.firstOrNull()
            playerBackground == PlayerBackgroundStyle.STATIC -> Color(staticColor)
            playerBackground == PlayerBackgroundStyle.CUSTOM_GRADIENT -> gradientStops.firstOrNull()
            else -> gradientColors.firstOrNull()
        }
    }
    val popoverSurfaceColor = when {
        playerStyle != PlayerStyle.DEFAULT && playerBackground == PlayerBackgroundStyle.DEFAULT && !useDarkTheme ->
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
        playerStyle != PlayerStyle.DEFAULT && playerBackground == PlayerBackgroundStyle.DEFAULT && pureBlack ->
            Color(0xFF141416).copy(alpha = 0.96f)
        playerStyle != PlayerStyle.DEFAULT && playerBackground == PlayerBackgroundStyle.DEFAULT ->
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f)
        dominantPlayerTint != null ->
            androidx.compose.ui.graphics.lerp(Color(0xFF141418), dominantPlayerTint, 0.42f).copy(alpha = 0.94f)
        else -> Color(0xFF1C1C1E).copy(alpha = 0.92f)
    }
    val popoverContentColor = if (isDarkPlayerSurface) Color.White else MaterialTheme.colorScheme.onSurface
    val popoverBorderColor = if (isDarkPlayerSurface) Color.White.copy(alpha = 0.16f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
    val popoverDividerColor = if (isDarkPlayerSurface) Color.White.copy(alpha = 0.09f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)

    val artScale by animateFloatAsState(
        targetValue = if (!effectiveIsPlaying && !videoMode) 0.86f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        ),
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
                    swipeLyrics = swipeLyrics,
                    hidePlayerThumbnail = hidePlayerThumbnail,
                    cropAlbumArt = cropAlbumArt,
                    enableLyricsThumbnailPlayPause = enableLyricsThumbnailPlayPause,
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
                            val defaultBtnTint = if (isClassicStyle) TextBackgroundColor.copy(alpha = 0.90f) else Color.White
                            val defaultBtnBg = if (isClassicStyle) textButtonColor.copy(alpha = 0.16f) else defaultBtnTint.copy(alpha = 0.18f)
                            Box(modifier = Modifier.fillMaxSize()) {
                                val density = LocalDensity.current
                                val statusBarTopPx = WindowInsets.systemBars.asPaddingValues().calculateTopPadding().let { with(density) { it.toPx() } }
                                val targetCenterX = with(density) { (PlayerHorizontalPadding + if (videoMode) 32.dp else 24.dp).toPx() }
                                val targetCenterY = statusBarTopPx + with(density) { (8.dp + if (videoMode) 18.dp else 24.dp).toPx() }
                                val targetThumbPx = with(density) { (if (videoMode) 64.dp else 48.dp).toPx() }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .graphicsLayer {
                                            val p = defaultCollapseProgress()
                                            val artSide = minOf(size.width, size.height).coerceAtLeast(1f) * 0.88f
                                            val targetScale = (targetThumbPx / artSide).coerceIn(0.12f, 0.35f)
                                            val s = 1f - (1f - targetScale) * p
                                            scaleX = s
                                            scaleY = s
                                            translationX = (targetCenterX - size.width / 2f) * p
                                            translationY = (targetCenterY - size.height / 2f) * p
                                            alpha = if (p < 0.50f) 1f else (1f - ((p - 0.50f) / 0.35f)).coerceIn(0f, 1f)
                                        }
                                ) {
                                    Thumbnail(
                                        sliderPositionProvider = sliderPositionProvider,
                                        modifier = Modifier.fillMaxSize(),
                                        isPlayerExpanded = isExpandedProvider,
                                        isLandscape = true,
                                        onFrameSampled = { liveCanvasFrame = it },
                                        enableMusicVideoSurface = musicVideoEnabled && state.isExpanded,
                                        onToggleVideoFullscreen = { MusicVideoEngine.setFullscreen(true) },
                                        onOpenVideoQuality = { showVideoQualitySheet = true },
                                        artScale = artScale,
                                        trailingHeaderContent = {}
                                    )
                                }
                                if (showOverlayContainer) {
                                    Column(modifier = Modifier.fillMaxSize()) {
                                        mediaMetadata?.let { meta ->
                                            Box(
                                                modifier = Modifier.graphicsLayer {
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
                                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                            val contentState = when {
                                                !overlayPanelReady -> 0
                                                showInlineLyrics -> 1
                                                else -> 2
                                            }
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .graphicsLayer {
                                                        if (queueDragging) {
                                                            val s = queueSlide.floatValue
                                                            alpha = ((s - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                                            translationY = (1f - s) * 26.dp.toPx()
                                                        } else {
                                                            alpha = 1f
                                                            translationY = 0f
                                                        }
                                                    }
                                            ) {
                                            AnimatedContent(
                                                targetState = contentState,
                                                transitionSpec = {
                                                    when {
                                                        targetState == 0 ->
                                                            fadeIn(tween(180, easing = FastOutSlowInEasing)) togetherWith
                                                                (fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                                                                    slideOutVertically(tween(220, easing = FastOutSlowInEasing)) { it / 18 })
                                                        initialState == 0 ->
                                                            (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                                                                slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 16 }) togetherWith
                                                                fadeOut(tween(140, easing = FastOutSlowInEasing))
                                                        else -> {
                                                            val dir = if (targetState > initialState) 1 else -1
                                                            (fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                                                                slideInHorizontally(tween(240, easing = FastOutSlowInEasing)) { dir * it / 8 }) togetherWith
                                                                (fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                                                                    slideOutHorizontally(tween(200, easing = FastOutSlowInEasing)) { -dir * it / 8 })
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
                                                    2 -> DefaultInlineQueue(
                                                        navController = navController,
                                                        playerBottomSheetState = state,
                                                        modifier = Modifier.fillMaxSize(),
                                                        onScrollHideDeck = {
                                                            if (fullScreenLyrics) {
                                                                deckControlsOpen = false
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
                    val deckVisible = !isDefaultOverlayOpen || !fullScreenLyrics || deckControlsOpen
                    val deckReveal = remember { Animatable(1f) }
                    val deckAlpha = remember { Animatable(1f) }
                    LaunchedEffect(deckVisible, isDefaultOverlayOpen) {
                        if (deckVisible) {
                            val returnFade = !isDefaultOverlayOpen && deckReveal.value < 1f
                            if (returnFade) {
                                deckAlpha.snapTo(0f)
                                deckReveal.snapTo(1f)
                                deckAlpha.animateTo(1f, tween(280, easing = LinearEasing))
                            } else {
                                deckAlpha.snapTo(1f)
                                deckReveal.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
                            }
                        } else {
                            deckReveal.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
                        }
                    }

                    val bottomPadding by animateDpAsState(
                        targetValue = if (isFullScreen || playerStyle == PlayerStyle.DEFAULT) 0.dp else queueSheetState.collapsedBound,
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
                            val stripTint = if (playerStyle == PlayerStyle.DEFAULT) Color.White else TextBackgroundColor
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
                                    .drawBehind {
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
                                            shadow = androidx.compose.ui.graphics.Shadow(
                                                color = Color.Black.copy(alpha = 0.55f),
                                                offset = Offset(0f, 1f),
                                                blurRadius = 4f,
                                            ),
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
                                                    navController.navigate("album/$albumId")
                                                    state.collapseSoft()
                                                } else {
                                                    showInlineQueue = true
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
                                .pointerInput(showInlineLyrics, showInlineQueue) {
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
                                },
                        ) {
                            val currentSliderPosition by rememberUpdatedState(sliderPosition)
                            val sliderPositionProvider = remember { { currentSliderPosition } }
                            val isExpandedProvider = remember(state) { { state.isExpanded } }
                            val isClassicStyle = playerStyle != PlayerStyle.DEFAULT
                            val defaultBtnTint = if (isClassicStyle) TextBackgroundColor.copy(alpha = 0.90f) else Color.White
                            val defaultBtnBg = if (isClassicStyle) textButtonColor.copy(alpha = 0.16f) else defaultBtnTint.copy(alpha = 0.18f)
                            var lyricsMounted by remember { mutableStateOf(false) }
                            var queueMounted by remember { mutableStateOf(false) }
                            LaunchedEffect(showInlineLyrics, showInlineQueue, queueDragging) {
                                if (showInlineLyrics) lyricsMounted = true
                                if (showInlineQueue || queueDragging) queueMounted = true
                            }
                            val lyricsVisible = overlayPanelReady && showInlineLyrics
                            val queueVisible = queueDragging || (overlayPanelReady && !showInlineLyrics && showInlineQueue)
                            val lyricsFade by animateFloatAsState(
                                targetValue = if (lyricsVisible) 1f else 0f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                label = "lyricsPanelFade",
                            )
                            val queueFade by animateFloatAsState(
                                targetValue = if (queueVisible) 1f else 0f,
                                animationSpec = tween(220, easing = FastOutSlowInEasing),
                                label = "queuePanelFade",
                            )
                            val returnToArtwork: () -> Unit = {
                                showInlineLyrics = false
                                showInlineQueue = false
                            }

                            var headerRowHeightPx by remember { mutableIntStateOf(0) }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onSizeChanged {
                                        if (restingUpperBoxHeightPx == 0 || (!isDefaultOverlayOpen && deckVisible && deckReveal.value > 0.99f)) {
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
                                val effectiveCardScale = if (videoMode) 1f else artScale + (1f - artScale) * defaultCollapseProgress()
                                val heroHideInResting = playerStyle == PlayerStyle.DEFAULT && defaultFullBleedArt && !videoMode
                                val reservedBottomDp = with(density) { headerRowHeightPx.toDp() } + 14.dp
                                val topPadPx = with(density) { 8.dp.toPx() }
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(
                                            top = 8.dp,
                                            bottom = reservedBottomDp,
                                        )
                                        .graphicsLayer {
                                            val p = defaultCollapseProgress()
                                            val baseH = if (restingUpperBoxHeightPx > 0) restingUpperBoxHeightPx.toFloat() else size.height
                                            val artSide = minOf(size.width, baseH).coerceAtLeast(1f) - with(density) { 40.dp.toPx() }
                                            val targetScale = (targetThumbPx / artSide.coerceAtLeast(1f)).coerceIn(0.12f, if (videoMode) 0.42f else 0.35f)
                                            val s = (1f - (1f - targetScale) * p) * effectiveCardScale
                                            scaleX = s
                                            scaleY = s
                                            translationX = (targetCenterX - size.width / 2f) * p
                                            translationY = (targetCenterY - (topPadPx + size.height / 2f)) * p
                                            if (heroHideInResting) {
                                                alpha = ((p - 0.15f) / 0.45f).coerceIn(0f, 1f)
                                            }
                                        }
                                        .then(
                                            if (isDefaultOverlayOpen) {
                                                Modifier.clickable(
                                                    interactionSource = remember { MutableInteractionSource() },
                                                    indication = null,
                                                    onClick = returnToArtwork,
                                                )
                                            } else {
                                                Modifier
                                            }
                                        )
                                ) {
                                    Thumbnail(
                                        sliderPositionProvider = sliderPositionProvider,
                                        modifier = Modifier.nestedScroll(state.preUpPostDownNestedScrollConnection),
                                        isPlayerExpanded = isExpandedProvider,
                                        onFrameSampled = { liveCanvasFrame = it },
                                        enableMusicVideoSurface = musicVideoEnabled && state.isExpanded,
                                        onToggleVideoFullscreen = { MusicVideoEngine.setFullscreen(true) },
                                        onOpenVideoQuality = { showVideoQualitySheet = true },
                                        artScale = 1f,
                                        horizontalPadding = 20.dp,
                                        trailingHeaderContent = {}
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(top = 60.dp)
                                ) {
                                    if (lyricsMounted || lyricsVisible) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .offset {
                                                    if (lyricsVisible || lyricsFade > 0.01f) IntOffset.Zero else IntOffset(100_000, 0)
                                                }
                                                .graphicsLayer { alpha = lyricsFade }
                                        ) {
                                            InlineLyricsView(
                                                mediaMetadata = mediaMetadata,
                                                showLyrics = lyricsVisible,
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
                                        }
                                    }
                                    if (queueMounted || queueVisible) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .offset {
                                                    if (queueVisible || queueFade > 0.01f) IntOffset.Zero else IntOffset(100_000, 0)
                                                }
                                                .graphicsLayer {
                                                    alpha = if (queueDragging) {
                                                        ((queueSlide.floatValue - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                                    } else {
                                                        queueFade
                                                    }
                                                    translationY = if (queueDragging) {
                                                        (1f - queueSlide.floatValue) * 26.dp.toPx()
                                                    } else {
                                                        0f
                                                    }
                                                }
                                        ) {
                                            DefaultInlineQueue(
                                                navController = navController,
                                                playerBottomSheetState = state,
                                                modifier = Modifier.fillMaxSize(),
                                                onScrollHideDeck = {
                                                    if (fullScreenLyrics) {
                                                        deckControlsOpen = false
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }

                                mediaMetadata?.let { meta ->
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .fillMaxWidth()
                                            .onSizeChanged { headerRowHeightPx = it.height }
                                            .offset {
                                                val p = defaultCollapseProgress()
                                                val restingTop = (restingUpperBoxHeightPx - headerRowHeightPx).coerceAtLeast(0)
                                                val targetTop = 0
                                                val y = (restingTop + (targetTop - restingTop) * p).roundToInt()
                                                IntOffset(0, y)
                                            }
                                            .layout { measurable, constraints ->
                                                val indent = ((thumbWidthDp + 12.dp) * defaultCollapseProgress()).roundToPx()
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
                                        )
                                    }
                                }
                            }
                            }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    alpha = if (deckReveal.value <= 0.001f) 0f else deckAlpha.value
                                    compositingStrategy = CompositingStrategy.ModulateAlpha
                                }
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(constraints.copy(minHeight = 0))
                                    val h = (placeable.height * deckReveal.value).toInt()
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
                exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically(targetOffsetY = { it }) + fadeOut()
            ) {
                Queue(
                    state = queueSheetState,
                    playerBottomSheetState = state,
                    navController = navController,
                    background =
                        if (useBlackBackground) {
                            Color.Black
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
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
