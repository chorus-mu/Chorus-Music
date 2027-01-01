package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.C
import androidx.media3.common.Player
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.PlayerArtworkStyleKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.player.MotionArtPlayer
import pushkar.chorus.music.ui.player.DefaultPlayPauseButton
import pushkar.chorus.music.ui.player.DefaultPlayerBackdrop
import pushkar.chorus.music.ui.player.HERO_FADE_FRACTION
import pushkar.chorus.music.ui.player.LocalChromeSoftened
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.PeekingVinylDisc
import pushkar.chorus.music.ui.player.artworkBottomFade
import pushkar.chorus.music.ui.player.coverStyle
import pushkar.chorus.music.ui.player.defaultBrightRowInk
import pushkar.chorus.music.ui.player.defaultDiscFill
import pushkar.chorus.music.ui.player.defaultSliderInk
import pushkar.chorus.music.ui.player.rememberCoverRotation
import pushkar.chorus.music.ui.player.rememberTrackMotionArt
import pushkar.chorus.music.ui.player.rememberVinylAccentColor
import pushkar.chorus.music.ui.player.vibrantChrome
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.SFProDisplay
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.constants.ClockFaceStyle
import pushkar.chorus.music.constants.ClockFaceStyleKey
import pushkar.chorus.music.constants.LockscreenAodColorMode
import pushkar.chorus.music.constants.LockscreenAodColorModeKey
import pushkar.chorus.music.constants.LockscreenAodEnabledKey
import pushkar.chorus.music.constants.LockscreenAodStyle
import pushkar.chorus.music.constants.LockscreenAodStyleKey
import pushkar.chorus.music.constants.LockscreenAodTimeoutSecondsKey
import pushkar.chorus.music.constants.LockscreenArtworkBlurKey
import pushkar.chorus.music.constants.LockscreenArtworkDimKey
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockAlignmentKey
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockColorModeKey
import pushkar.chorus.music.constants.LockscreenClockCustomColorKey
import pushkar.chorus.music.constants.LockscreenClockFaceEnabledKey
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.constants.LockscreenClockFontFamilyKey
import pushkar.chorus.music.constants.LockscreenClockFontStyle
import pushkar.chorus.music.constants.LockscreenClockFontStyleKey
import pushkar.chorus.music.constants.LockscreenClockHeightScaleKey
import pushkar.chorus.music.constants.LockscreenClockLetterSpacingKey
import pushkar.chorus.music.constants.LockscreenClockNumberWidthKey
import pushkar.chorus.music.constants.LockscreenClockScaleKey
import pushkar.chorus.music.constants.LockscreenClockSelectedCustomFontIdKey
import pushkar.chorus.music.constants.LockscreenClockShowDateKey
import pushkar.chorus.music.constants.LockscreenClockShowSecondsKey
import pushkar.chorus.music.constants.LockscreenClockStyle
import pushkar.chorus.music.constants.LockscreenClockStyleKey
import pushkar.chorus.music.constants.LockscreenClockVerticalOffsetKey
import pushkar.chorus.music.constants.LockscreenClockWidthScaleKey
import pushkar.chorus.music.constants.LockscreenImportedFontsJsonKey
import pushkar.chorus.music.constants.LockscreenIosAodDimIntensityKey
import pushkar.chorus.music.constants.LockscreenIosClockHeightScaleKey
import pushkar.chorus.music.constants.LockscreenIosClockNumberWidthKey
import pushkar.chorus.music.constants.LockscreenIosClockScaleKey
import pushkar.chorus.music.constants.LockscreenIosClockSpacingKey
import pushkar.chorus.music.constants.LockscreenIosClockWidthScaleKey
import pushkar.chorus.music.constants.LockscreenPlayerStyle
import pushkar.chorus.music.constants.LockscreenPlayerStyleKey
import pushkar.chorus.music.constants.LockscreenPocketModeKey
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference

@Composable
fun LockscreenPlayer(
    onUnlock: () -> Unit,
    modifier: Modifier = Modifier,
    isExiting: Boolean = false,
    onAodStateChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return

    DisposableEffect(Unit) {
        pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setLockscreenActive(true)
        onDispose {
            pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setLockscreenActive(false)
        }
    }

    val osConfig = remember { PhoneOsAdapter.getStyleConfig() }

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val shuffleMode by playerConnection.shuffleModeEnabled.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val isLiked = currentSong?.song?.liked == true

    // User preferences from Lock Screen & AOD settings
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, true)
    val rawArtworkStyle by rememberEnumPreference(PlayerArtworkStyleKey, defaultValue = PlayerArtworkStyle.CARD)
    val thumbnailCornerRadius by rememberPreference(ThumbnailCornerRadiusKey, defaultValue = 16f)
    val vinylTonearm by rememberPreference(VinylTonearmKey, defaultValue = true)
    val rawPlayerStyle by rememberEnumPreference(
        LockscreenPlayerStyleKey,
        defaultValue = LockscreenPlayerStyle.ONE_UI
    )
    val playerStyle = rawPlayerStyle.normalizedTemplate()

    val clockStyle by rememberEnumPreference(
        LockscreenClockStyleKey,
        defaultValue = LockscreenClockStyle.IOS
    )
    val clockFaceEnabled by rememberPreference(LockscreenClockFaceEnabledKey, defaultValue = false)
    val clockFaceStyle by rememberEnumPreference(
        ClockFaceStyleKey,
        defaultValue = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF
    )
    val iosHeightScale by rememberPreference(LockscreenIosClockHeightScaleKey, defaultValue = 1.60f)
    val iosWidthScale by rememberPreference(LockscreenIosClockWidthScaleKey, defaultValue = 1.50f)
    val iosSpacingSp by rememberPreference(LockscreenIosClockSpacingKey, defaultValue = -6.0f)
    val iosScale by rememberPreference(LockscreenIosClockScaleKey, defaultValue = 1.0f)
    val iosNumberWidth by rememberPreference(LockscreenIosClockNumberWidthKey, defaultValue = 1.45f)
    val clockFontFamily by rememberEnumPreference(
        LockscreenClockFontFamilyKey,
        defaultValue = LockscreenClockFontFamily.SYSTEM
    )
    val clockFontStyle by rememberEnumPreference(
        LockscreenClockFontStyleKey,
        defaultValue = LockscreenClockFontStyle.BOLD
    )
    val clockScale by rememberPreference(LockscreenClockScaleKey, defaultValue = 1.0f)
    val clockHeightScale by rememberPreference(LockscreenClockHeightScaleKey, defaultValue = 1.0f)
    val clockWidthScale by rememberPreference(LockscreenClockWidthScaleKey, defaultValue = 1.0f)
    val clockLetterSpacing by rememberPreference(LockscreenClockLetterSpacingKey, defaultValue = 0f)
    val clockNumberWidth by rememberPreference(LockscreenClockNumberWidthKey, defaultValue = 1.0f)
    val clockColorMode by rememberEnumPreference(
        LockscreenClockColorModeKey,
        defaultValue = LockscreenClockColorMode.ALBUM_ART_DYNAMIC
    )
    val clockCustomColorInt by rememberPreference(
        LockscreenClockCustomColorKey,
        defaultValue = 0xFFFFFFFF.toInt()
    )
    val clockAlignment by rememberEnumPreference(
        LockscreenClockAlignmentKey,
        defaultValue = LockscreenClockAlignment.CENTER
    )
    val clockVerticalOffset by rememberPreference(LockscreenClockVerticalOffsetKey, defaultValue = 0f)
    val clockShowDate by rememberPreference(LockscreenClockShowDateKey, defaultValue = true)
    val clockShowSeconds by rememberPreference(LockscreenClockShowSecondsKey, defaultValue = false)

    val artworkBlur by rememberPreference(LockscreenArtworkBlurKey, defaultValue = 0.04f)
    val artworkDim by rememberPreference(LockscreenArtworkDimKey, defaultValue = 0.40f)
    val defaultPlayerTheme by rememberEnumPreference(DefaultPlayerThemeKey, DefaultPlayerTheme.MESH)
    val lockscreenThemeOverride by rememberEnumPreference(
        pushkar.chorus.music.constants.LockscreenPlayerThemeKey,
        pushkar.chorus.music.constants.SurfaceBackdropTheme.MATCH_PLAYER,
    )
    val effectiveLockscreenTheme = lockscreenThemeOverride.resolve(defaultPlayerTheme)
    val classicBackgroundStyle by rememberEnumPreference(
        pushkar.chorus.music.constants.PlayerBackgroundStyleKey,
        PlayerBackgroundStyle.GRADIENT
    )
    val classicStaticColor by rememberPreference(pushkar.chorus.music.constants.PlayerStaticColorKey, 0xFF1A1A1A.toInt())
    val classicGradientStopsRaw by rememberPreference(pushkar.chorus.music.constants.PlayerGradientStopsKey, "")
    val classicGradientStops = remember(classicGradientStopsRaw) {
        pushkar.chorus.music.ui.theme.decodeGradientStops(classicGradientStopsRaw)
    }
    val classicGradientAngle by rememberPreference(pushkar.chorus.music.constants.PlayerGradientAngleKey, 90f)
    val defaultMeshIntensity by rememberPreference(DefaultMeshIntensityKey, 1.0f)
    val defaultBackdropCrossfadeMs by rememberPreference(DefaultBackdropCrossfadeMsKey, 900)
    val enableCanvasPref by rememberPreference(MotionArtEnabledKey, false)
    val canvasSource by rememberEnumPreference(MotionArtSourceKey, MotionArtSource.AUTO)
    val songFullBleedMode = rawArtworkStyle == PlayerArtworkStyle.FULL_BLEED

    val aodEnabled by rememberPreference(LockscreenAodEnabledKey, defaultValue = false)
    val aodTimeoutSeconds by rememberPreference(LockscreenAodTimeoutSecondsKey, defaultValue = 30)
    val aodStyle by rememberEnumPreference(
        LockscreenAodStyleKey,
        defaultValue = LockscreenAodStyle.IOS_DIMMED
    )
    val aodColorMode by rememberEnumPreference(
        LockscreenAodColorModeKey,
        defaultValue = LockscreenAodColorMode.ALBUM_COLORED
    )
    val iosAodDimIntensity by rememberPreference(LockscreenIosAodDimIntensityKey, defaultValue = 0.80f)
    val pocketModeEnabled by rememberPreference(LockscreenPocketModeKey, defaultValue = true)
    val importedFontsJson by rememberPreference(LockscreenImportedFontsJsonKey, defaultValue = "")
    val selectedCustomFontId by rememberPreference(LockscreenClockSelectedCustomFontIdKey, defaultValue = "")
    val importedFonts = remember(importedFontsJson) {
        LockscreenCustomFontStore.parseImportedFonts(importedFontsJson)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val isPocketModeActive by rememberProximityPocketState(enabled = pocketModeEnabled)

    var isAodActive by remember { mutableStateOf(false) }
    var isAodSleeping by remember { mutableStateOf(false) }
    var lastInteractionMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                lastInteractionMillis = System.currentTimeMillis()
                isAodSleeping = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var previousTrackId by remember { mutableStateOf<String?>(null) }
    var hasSeenInitialTrack by remember { mutableStateOf(false) }
    LaunchedEffect(mediaMetadata?.id) {
        val currentTrackId = mediaMetadata?.id
        if (!hasSeenInitialTrack) {
            hasSeenInitialTrack = true
            previousTrackId = currentTrackId
        } else if (currentTrackId != previousTrackId) {
            previousTrackId = currentTrackId
            lastInteractionMillis = System.currentTimeMillis()
            isAodSleeping = false
        }
    }

    var wasPocketActive by remember { mutableStateOf(false) }
    LaunchedEffect(isPocketModeActive) {
        if (wasPocketActive && !isPocketModeActive) {
            lastInteractionMillis = System.currentTimeMillis()
            isAodSleeping = false
        }
        wasPocketActive = isPocketModeActive
    }

    LaunchedEffect(isAodActive, aodEnabled, isAodSleeping, isPocketModeActive) {
        if (!aodEnabled && (isAodActive || isAodSleeping)) {
            isAodActive = false
            isAodSleeping = false
        }
        val keepAodWindowAwake = isAodActive && !isAodSleeping && !isPocketModeActive
        onAodStateChanged(keepAodWindowAwake)
    }

    LaunchedEffect(aodEnabled, aodTimeoutSeconds, isAodActive, isPocketModeActive, lastInteractionMillis) {
        if (aodEnabled && aodTimeoutSeconds > 0 && !isAodActive && !isPocketModeActive) {
            delay(aodTimeoutSeconds * 1000L)
            isAodActive = true
        }
    }

    LaunchedEffect(aodEnabled, aodTimeoutSeconds, isAodActive, isAodSleeping, isPocketModeActive, lastInteractionMillis) {
        if (aodEnabled && aodTimeoutSeconds > 0 && isAodActive && !isAodSleeping && !isPocketModeActive) {
            delay(aodTimeoutSeconds * 1000L)
            isAodSleeping = true
        }
    }

    if (isPocketModeActive) {
        PocketModeBlankOverlay(modifier = modifier)
        return
    }

    if (isAodSleeping) {
        AodSleepOverlay(
            onWakeFromSleep = {
                lastInteractionMillis = System.currentTimeMillis()
                isAodSleeping = false
                isAodActive = false
            },
            modifier = modifier,
        )
        return
    }

    val isAmoledAodTarget = isAodActive && aodStyle == LockscreenAodStyle.AMOLED_BLACK
    val isDimmedWallpaperAod = isAodActive && aodStyle == LockscreenAodStyle.IOS_DIMMED
    val aodFadeProgress by animateFloatAsState(
        targetValue = if (isAodActive) 1f else 0f,
        animationSpec = if (isAodActive) {
            tween(durationMillis = 420, easing = FastOutSlowInEasing)
        } else {
            tween(durationMillis = 320, easing = FastOutLinearInEasing)
        },
        label = "lockscreenAodFade",
    )
    val amoledOverlayAlpha = if (aodStyle == LockscreenAodStyle.AMOLED_BLACK) aodFadeProgress else 0f
    val dimmedAodProgress = if (aodStyle == LockscreenAodStyle.IOS_DIMMED) aodFadeProgress else 0f
    val pauseCanvasForAmoled = isAmoledAodTarget && aodFadeProgress >= 0.98f
    val aodClockScale = 1f - 0.04f * aodFadeProgress
    val activeLayerAlpha = 1f - amoledOverlayAlpha * 0.85f
    val activeLayerScale = 1f - 0.03f * amoledOverlayAlpha
    val dimmedBurnInReady = isDimmedWallpaperAod && dimmedAodProgress >= 0.98f
    val amoledBurnInReady = isAmoledAodTarget && amoledOverlayAlpha >= 0.95f

    val palette = rememberLockscreenPalette(
        trackId = mediaMetadata?.id,
        artworkUrl = mediaMetadata?.thumbnailUrl,
        isAodActive = isAmoledAodTarget,
    )

    val trackTitle = mediaMetadata?.title ?: stringResource(R.string.music_player)
    val trackArtist = mediaMetadata?.artists?.joinToString(", ") { it.name }
        ?.takeIf { it.isNotBlank() } ?: ""

    var position by remember { mutableLongStateOf(playerConnection.player.currentPosition) }
    var duration by remember { mutableLongStateOf(playerConnection.player.duration) }
    var dragPosition by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(playerConnection.player, isPlaying, isDimmedWallpaperAod) {
        while (isActive) {
            position = playerConnection.player.currentPosition
            duration = playerConnection.player.duration
            delay(if (isDimmedWallpaperAod) 5_000L else 500L)
        }
    }

    var verticalDragOffset by remember { mutableStateOf(0f) }

    val dimmedSaturationFilter = remember(isDimmedWallpaperAod) {
        if (isDimmedWallpaperAod) {
            ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0.45f) })
        } else {
            null
        }
    }

    val exitAlpha by animateFloatAsState(
        targetValue = if (isExiting) 0f else 1f,
        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
        label = "lockscreenExitAlpha",
    )

    Box(modifier = modifier.fillMaxSize().graphicsLayer { alpha = exitAlpha }) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = activeLayerAlpha
                scaleX = activeLayerScale
                scaleY = activeLayerScale
            }
            .background(
                androidx.compose.ui.graphics.lerp(
                    MaterialTheme.colorScheme.background,
                    Color.Black,
                    aodFadeProgress,
                )
            )
            .pointerInput(aodEnabled, aodTimeoutSeconds) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.changes.any { it.changedToDown() }) {
                            lastInteractionMillis = System.currentTimeMillis()
                        }
                    }
                }
            }
            .then(
                if (isDimmedWallpaperAod) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) {
                        lastInteractionMillis = System.currentTimeMillis()
                        isAodActive = false
                    }
                } else {
                    Modifier
                }
            )
    ) {
        val isCompactHeight = maxHeight < 700.dp
        val lockscreenHaze = remember { HazeState() }

        val (aodImageAlpha, aodScrimAlpha) = remember(iosAodDimIntensity) {
            computeIosAodDimMetrics(iosAodDimIntensity)
        }

        val density = LocalDensity.current
        val heroHeightDp = maxHeight * 0.68f
        val heroHeightPx = with(density) { heroHeightDp.toPx() }
        val seamYProvider: () -> Float = {
            if (songFullBleedMode && mediaMetadata?.thumbnailUrl != null) {
                heroHeightPx * (1f - HERO_FADE_FRACTION * 0.55f)
            } else {
                0f
            }
        }

        val dimmedBgAlpha = 1f - (1f - aodImageAlpha) * dimmedAodProgress
        var motionArtColor by remember(mediaMetadata?.id) {
            mutableStateOf<Color?>(null)
        }
        var motionArtFrame by remember(mediaMetadata?.id) {
            mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null)
        }
        val isLockscreenLivingMesh = !MaterialTheme.isNothingTheme && (
            effectiveLockscreenTheme == DefaultPlayerTheme.LIVING_MESH ||
                effectiveLockscreenTheme == DefaultPlayerTheme.MESH
            ) && !isAodActive
        val lockscreenFrameSampler: ((android.graphics.Bitmap) -> Unit)? = if (isLockscreenLivingMesh) {
            { bmp ->
                val img = bmp.asImageBitmap()
                val pixel = bmp.getPixel(bmp.width / 2, bmp.height / 2)
                motionArtColor = Color(pixel)
                motionArtFrame = img
            }
        } else {
            null
        }
        val animatedMotionArtColor by androidx.compose.animation.animateColorAsState(
            targetValue = motionArtColor ?: Color.Transparent,
            animationSpec = tween(durationMillis = 900, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
            label = "lockscreenMotionArtColorTone",
        )
        Box(modifier = Modifier.fillMaxSize().hazeSource(lockscreenHaze)) {
            val blurRadiusDp = remember(artworkBlur) {
                (artworkBlur.coerceIn(0f, 1f) * 32f).dp
            }
            val bgAlphaModifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = dimmedBgAlpha }
                .clipToBounds()
                .then(
                    if (blurRadiusDp > 0.dp) {
                        Modifier.blur(
                            radius = blurRadiusDp,
                            edgeTreatment = BlurredEdgeTreatment.Rectangle,
                        )
                    } else {
                        Modifier
                    }
                )

            val lockscreenMesh = if (!MaterialTheme.isNothingTheme && effectiveLockscreenTheme == DefaultPlayerTheme.MESH) {
                pushkar.chorus.music.ui.player.rememberArtworkMesh(
                    artworkUrl = mediaMetadata?.thumbnailUrl,
                    vibranceMultiplier = defaultMeshIntensity,
                )
            } else {
                null
            }
            if (!MaterialTheme.isNothingTheme) {
                DefaultPlayerBackdrop(
                    artworkUrl = mediaMetadata?.thumbnailUrl,
                    gradientColors = listOf(palette.dominant, palette.muted, palette.darkBase),
                    p = { 0f },
                    theme = effectiveLockscreenTheme,
                    seamY = seamYProvider,
                    overlayOpen = false,
                    blurOnOverlay = false,
                    vibranceMultiplier = defaultMeshIntensity,
                    fadeDurationMs = maxOf(defaultBackdropCrossfadeMs, 650),
                    reduceMotion = isDimmedWallpaperAod,
                    trackKey = mediaMetadata?.id,
                    canvasActive = enableCanvasPref && !isAodActive && motionArtFrame != null,
                    precomputedMesh = lockscreenMesh,
                    liveFrame = if (isLockscreenLivingMesh) motionArtFrame else null,
                    modifier = bgAlphaModifier,
                )
            }

            val cachedAlbumArtist = mediaMetadata?.album?.id?.let {
                pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
                    ?.album?.artists?.firstOrNull()?.name
            }

            if (songFullBleedMode && mediaMetadata?.thumbnailUrl != null) {
                val heroCanvas = rememberTrackMotionArt(
                    mediaId = mediaMetadata?.id,
                    songTitle = mediaMetadata?.title,
                    artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
                    albumName = mediaMetadata?.album?.title,
                    canvasSource = canvasSource,
                    enabled = enableCanvasPref,
                    albumArtistName = cachedAlbumArtist,
                )
                var isHeroCanvasReady by remember(mediaMetadata?.id, heroCanvas?.animated, heroCanvas?.videoUrl) {
                    mutableStateOf(false)
                }
                val heroStaticArtAlpha by animateFloatAsState(
                    targetValue = if (heroCanvas != null && enableCanvasPref && isHeroCanvasReady) 0f else 1f,
                    animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
                    label = "lockscreenHeroStaticArtAlpha",
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeightDp)
                        .graphicsLayer { alpha = dimmedBgAlpha }
                        .then(
                            if (heroCanvas != null && enableCanvasPref) {
                                Modifier.clipToBounds()
                            } else {
                                Modifier.artworkBottomFade { HERO_FADE_FRACTION }
                            }
                        )
                ) {
                    AsyncImage(
                        model = mediaMetadata?.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        colorFilter = if (isDimmedWallpaperAod) dimmedSaturationFilter else null,
                        modifier = Modifier
                            .fillMaxSize()
                            .clipToBounds()
                            .then(
                                if (blurRadiusDp > 0.dp) {
                                    Modifier.blur(
                                        radius = blurRadiusDp,
                                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                                    )
                                } else {
                                    Modifier
                                }
                            )
                            .graphicsLayer { alpha = heroStaticArtAlpha }
                            .then(
                                if (heroCanvas != null && enableCanvasPref) {
                                    Modifier.artworkBottomFade { 0.52f }
                                } else {
                                    Modifier
                                }
                            )
                    )
                    if (heroCanvas != null && enableCanvasPref) {
                        MotionArtPlayer(
                            primaryUrl = heroCanvas.animated,
                            fallbackUrl = heroCanvas.videoUrl,
                            isPlaying = isPlaying && !pauseCanvasForAmoled,
                            surfaceTag = "lockscreen_hero",
                            fadeBottomFraction = 0.52f,
                            onReadyChanged = { isHeroCanvasReady = it },
                            onFrameSampled = lockscreenFrameSampler,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            val baseDim = artworkDim * 0.45f
            val effectiveDim = baseDim + (aodScrimAlpha - baseDim) * dimmedAodProgress
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = effectiveDim))
            )

            // Top & bottom contrast vignettes (adaptive scrim boosts contrast behind bright covers; untouched in AOD)
            val topBaseAlpha = remember(palette.dominant) {
                val lum = palette.dominant.luminance()
                val brightBoost = ((lum - 0.35f).coerceIn(0f, 0.50f) * 0.46f)
                (0.32f + brightBoost).coerceIn(0.32f, 0.56f)
            }
            val topVignetteTarget = (aodScrimAlpha * 0.85f).coerceIn(0.25f, 0.82f)
            val topVignetteAlpha = topBaseAlpha + (topVignetteTarget - topBaseAlpha) * dimmedAodProgress
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = topVignetteAlpha),
                                Color.Black.copy(alpha = topVignetteAlpha * 0.46f),
                                Color.Transparent
                            )
                        )
                    )
            )
            // Soft upper radial halo behind the clock zone when active (fades smoothly to transparent)
            val clockHaloAlpha = (0.18f + (topBaseAlpha - 0.32f) * 0.6f) * (1f - dimmedAodProgress)
            if (clockHaloAlpha > 0.01f) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = clockHaloAlpha),
                                    Color.Transparent,
                                )
                            )
                        )
                )
            }
            val bottomMidTarget = (aodScrimAlpha * 0.85f).coerceIn(0.30f, 0.85f)
            val bottomEndTarget = (aodScrimAlpha + 0.12f).coerceIn(0.40f, 0.94f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(380.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.36f + (bottomMidTarget - 0.36f) * dimmedAodProgress),
                                Color.Black.copy(alpha = 0.62f + (bottomEndTarget - 0.62f) * dimmedAodProgress),
                            )
                        )
                    )
            )
        }

        // Foreground Content (shifts every 60s when in iOS-Style Dimmed Wallpaper AOD)
        CompositionLocalProvider(
            LocalDefaultChrome provides !isDimmedWallpaperAod,
            LocalChromeSoftened provides (!isDimmedWallpaperAod && defaultPlayerTheme != DefaultPlayerTheme.SIMPLE),
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .burnInProtection(enabled = dimmedBurnInReady)
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 4.dp,
                    bottom = osConfig.bottomFingerprintSafePadding
                )
        ) {
            // Dedicated top-corner AOD trigger band above the clock so stretched/aligned clocks never overlap
            if (aodEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .graphicsLayer { alpha = 1f - aodFadeProgress }
                ) {
                    if (!isAodActive || aodFadeProgress < 0.98f) {
                        Surface(
                            onClick = { isAodActive = true },
                            enabled = !isAodActive,
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f),
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .size(36.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.NightsStay,
                                    contentDescription = "Enter AOD",
                                    tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            Box(modifier = Modifier.fillMaxWidth()) {
                LockscreenClock(
                    clockStyle = clockStyle,
                    palette = palette,
                    iosLiquidGlass = true,
                    iosHeightScale = iosHeightScale,
                    iosWidthScale = iosWidthScale,
                    iosSpacingSp = iosSpacingSp,
                    iosScale = iosScale,
                    iosNumberWidth = iosNumberWidth,
                    customFontFamily = clockFontFamily,
                    customFontStyle = clockFontStyle,
                    customScale = clockScale,
                    customHeightScale = clockHeightScale,
                    customWidthScale = clockWidthScale,
                    customLetterSpacingSp = clockLetterSpacing,
                    customNumberWidth = clockNumberWidth,
                    customSelectedFontId = selectedCustomFontId,
                    importedFonts = importedFonts,
                    customColorMode = clockColorMode,
                    customAccentColor = Color(clockCustomColorInt),
                    customAlignment = clockAlignment,
                    customVerticalOffsetDp = if (aodEnabled) clockVerticalOffset.coerceAtLeast(0f) else clockVerticalOffset,
                    customShowDate = clockShowDate,
                    customShowSeconds = clockShowSeconds,
                    isAodMode = isDimmedWallpaperAod,
                    colorOverride = if (isDimmedWallpaperAod && !clockFaceEnabled) Color.White.copy(alpha = 0.72f) else null,
                    clockFaceEnabled = clockFaceEnabled,
                    clockFaceStyle = clockFaceStyle,
                    applyAodBurnInShift = dimmedBurnInReady,
                    aodTransitionProgress = dimmedAodProgress,
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .graphicsLayer {
                            scaleX = aodClockScale
                            scaleY = aodClockScale
                        },
                )
            }

            // Stretched Middle Artwork following active PlayerArtworkStyle (hidden when full-edge hero art is on)
            if (!songFullBleedMode) {
                BoxWithConstraints(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (mediaMetadata?.thumbnailUrl != null) {
                        val stretchedArtSize = minOf(maxWidth - 20.dp, maxHeight - 8.dp).coerceIn(160.dp, 340.dp)
                        LockscreenStyledArtwork(
                            artworkUrl = mediaMetadata?.thumbnailUrl,
                            artworkStyle = rawArtworkStyle,
                            cornerRadiusDp = thumbnailCornerRadius,
                            vinylTonearm = vinylTonearm,
                            cropAlbumArt = cropAlbumArt,
                            isPlaying = isPlaying && !pauseCanvasForAmoled,
                            canvasSource = canvasSource,
                            enableCanvas = enableCanvasPref,
                            mediaId = mediaMetadata?.id,
                            songTitle = mediaMetadata?.title,
                            artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
                            albumName = mediaMetadata?.album?.title,
                            albumArtistName = mediaMetadata?.album?.id?.let {
                                pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
                                    ?.album?.artists?.firstOrNull()?.name
                            },
                            isDimmedAod = isDimmedWallpaperAod,
                            aodImageAlpha = dimmedBgAlpha,
                            onFrameSampled = lockscreenFrameSampler,
                            dimmedColorFilter = if (isDimmedWallpaperAod) dimmedSaturationFilter else null,
                            artSize = stretchedArtSize,
                        )
                    }
                }
            } else {
                Spacer(Modifier.weight(1f))
            }

            // Rounded Hazed Control Container
            LockscreenPlayerTemplateCard(
                hazeState = lockscreenHaze,
                playerStyle = playerStyle,
                palette = palette,
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                isLiked = isLiked,
                isPlaying = isPlaying,
                shuffleMode = shuffleMode,
                repeatMode = repeatMode,
                position = dragPosition ?: position,
                duration = duration,
                isCompactHeight = isCompactHeight,
                isDimmedAod = isDimmedWallpaperAod,
                onToggleLike = { playerConnection.toggleLike() },
                onSeekChange = { dragPosition = it },
                onSeekFinish = {
                    dragPosition?.let { playerConnection.seekTo(it) }
                    dragPosition = null
                },
                onToggleShuffle = { playerConnection.player.shuffleModeEnabled = !shuffleMode },
                onPrevious = { playerConnection.seekToPrevious() },
                onTogglePlayPause = { playerConnection.togglePlayPause() },
                onNext = { playerConnection.seekToNext() },
                onCycleRepeat = {
                    playerConnection.player.repeatMode = when (repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                },
            )

            Spacer(Modifier.height(if (isCompactHeight) 8.dp else 10.dp))

            // Bottom Area: Unlock Control (unified tap + swipe-up so gestures never swallow each other)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .graphicsLayer { alpha = 1f - 0.45f * dimmedAodProgress }
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .heightIn(min = 56.dp)
                        .widthIn(min = 120.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val startY = down.position.y
                                var triggered = false
                                var maxUpwardDelta = 0f
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        if (!triggered) {
                                            triggered = true
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onUnlock()
                                        }
                                        break
                                    }
                                    val dy = startY - change.position.y
                                    if (dy > maxUpwardDelta) maxUpwardDelta = dy
                                    if (!triggered && maxUpwardDelta > 72f) {
                                        triggered = true
                                        change.consume()
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onUnlock()
                                        break
                                    }
                                }
                            }
                        }
                        .padding(horizontal = 20.dp, vertical = 8.dp)
                ) {
                    val unlockTint = if (isDimmedWallpaperAod) {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.88f)
                    }
                    Icon(
                        painter = painterResource(R.drawable.lock),
                        contentDescription = "Tap to Unlock",
                        tint = unlockTint,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (isDimmedWallpaperAod) "Tap to wake or unlock" else "Tap to Unlock",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = unlockTint.copy(alpha = unlockTint.alpha * 0.82f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
        }
    }

    if (amoledOverlayAlpha > 0.01f) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = amoledOverlayAlpha }
        ) {
            PureAmoledAodOverlay(
                trackTitle = trackTitle,
                trackArtist = trackArtist,
                isPlaying = isPlaying,
                clockStyle = clockStyle,
                palette = palette,
                aodColorMode = aodColorMode,
                iosLiquidGlass = false,
                iosHeightScale = iosHeightScale,
                iosWidthScale = iosWidthScale,
                iosSpacingSp = iosSpacingSp,
                iosScale = iosScale,
                iosNumberWidth = iosNumberWidth,
                customFontFamily = clockFontFamily,
                customFontStyle = clockFontStyle,
                customScale = clockScale,
                customHeightScale = clockHeightScale,
                customWidthScale = clockWidthScale,
                customLetterSpacingSp = clockLetterSpacing,
                customNumberWidth = clockNumberWidth,
                customSelectedFontId = selectedCustomFontId,
                importedFonts = importedFonts,
                customColorMode = clockColorMode,
                customAccentColor = Color(clockCustomColorInt),
                customAlignment = clockAlignment,
                customVerticalOffsetDp = clockVerticalOffset,
                customShowDate = clockShowDate,
                clockFaceEnabled = clockFaceEnabled,
                clockFaceStyle = clockFaceStyle,
                burnInEnabled = amoledBurnInReady,
                onPrevious = {
                    lastInteractionMillis = System.currentTimeMillis()
                    playerConnection.seekToPrevious()
                },
                onTogglePlayPause = {
                    lastInteractionMillis = System.currentTimeMillis()
                    playerConnection.togglePlayPause()
                },
                onNext = {
                    lastInteractionMillis = System.currentTimeMillis()
                    playerConnection.seekToNext()
                },
                onWakeFromAod = {
                    lastInteractionMillis = System.currentTimeMillis()
                    isAodSleeping = false
                    isAodActive = false
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
    }
}

@Composable
internal fun LockscreenStyledArtwork(
    artworkUrl: String?,
    artworkStyle: PlayerArtworkStyle,
    cornerRadiusDp: Float,
    vinylTonearm: Boolean,
    cropAlbumArt: Boolean,
    isPlaying: Boolean,
    canvasSource: MotionArtSource,
    enableCanvas: Boolean,
    mediaId: String?,
    songTitle: String?,
    artistName: String?,
    albumName: String?,
    albumArtistName: String? = null,
    isDimmedAod: Boolean,
    aodImageAlpha: Float,
    dimmedColorFilter: ColorFilter?,
    artSize: androidx.compose.ui.unit.Dp,
    onFrameSampled: ((android.graphics.Bitmap) -> Unit)? = null,
) {
    val coverStyle = artworkStyle.coverStyle()
    val rotation = rememberCoverRotation(coverStyle, isPlaying)
    val vinylAccentColor = rememberVinylAccentColor(
        artworkUri = artworkUrl,
        enabled = artworkStyle == PlayerArtworkStyle.VINYL || artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE,
    )
    val isVinylSleeve = artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE
    val sleeveSize = if (isVinylSleeve) artSize * 0.80f else artSize
    val discOffsetX by animateDpAsState(
        targetValue = if (isVinylSleeve) sleeveSize * if (isPlaying) 0.23f else 0.14f else 0.dp,
        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.SheetSpring,
        label = "lockscreenVinylDiscOffset",
    )
    val sleeveOffsetX by animateDpAsState(
        targetValue = if (isVinylSleeve) -sleeveSize * if (isPlaying) 0.09f else 0.05f else 0.dp,
        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.SheetSpring,
        label = "lockscreenVinylSleeveOffset",
    )

    val canvasArtwork = rememberTrackMotionArt(
        mediaId = mediaId,
        songTitle = songTitle,
        artistName = artistName,
        albumName = albumName,
        canvasSource = canvasSource,
        enabled = enableCanvas && !coverStyle.spins,
        albumArtistName = albumArtistName,
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(artSize)
            .graphicsLayer {
                alpha = if (isDimmedAod) aodImageAlpha else 1f
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto
            },
    ) {
        if (isVinylSleeve) {
            PeekingVinylDisc(
                rotation = rotation.value,
                accentColor = vinylAccentColor,
                modifier = Modifier
                    .offset(x = discOffsetX)
                    .size(sleeveSize * 0.88f),
            )
        }
        val shape = coverStyle.shape(cornerRadiusDp.dp)
        val shapeSpins = artworkStyle != PlayerArtworkStyle.VINYL_SLEEVE
        val isNothing = MaterialTheme.isNothingTheme
        val artContent: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(if (isNothing) (sleeveSize - 12.dp).coerceAtLeast(80.dp) else sleeveSize)
                    .graphicsLayer {
                        rotationZ = if (!shapeSpins || !coverStyle.spins) 0f else rotation.value
                    }
                    .clip(shape)
                    .graphicsLayer {
                        rotationZ = if (coverStyle.artSpinsWithShape || !shapeSpins || !coverStyle.spins) 0f else -rotation.value
                    },
            ) {
                var isCardCanvasReady by remember(artworkUrl, canvasArtwork?.animated, canvasArtwork?.videoUrl) {
                    mutableStateOf(false)
                }
                val cardStaticArtAlpha by animateFloatAsState(
                    targetValue = if (canvasArtwork != null && isCardCanvasReady) 0f else 1f,
                    animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec,
                    label = "lockscreenCardStaticArtAlpha",
                )
                AsyncImage(
                    model = artworkUrl,
                    contentDescription = null,
                    contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                    colorFilter = dimmedColorFilter,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = cardStaticArtAlpha },
                )
                if (canvasArtwork != null) {
                    MotionArtPlayer(
                        primaryUrl = canvasArtwork.animated,
                        fallbackUrl = canvasArtwork.videoUrl,
                        isPlaying = isPlaying,
                        surfaceTag = "lockscreen_card",
                        onReadyChanged = { isCardCanvasReady = it },
                        onFrameSampled = onFrameSampled,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                coverStyle.Decoration(Modifier.fillMaxSize(), accentColor = vinylAccentColor)
            }
        }
        if (isNothing) {
            pushkar.chorus.music.ui.player.NothingArtworkFrame(
                cornerRadius = cornerRadiusDp.dp,
                showInnerBorder = false,
                outset = 6.dp,
                modifier = Modifier.offset(x = sleeveOffsetX),
            ) {
                artContent()
            }
        } else {
            Box(modifier = Modifier.offset(x = sleeveOffsetX)) {
                artContent()
            }
        }
        coverStyle.OverlayDecoration(
            modifier = Modifier.size(sleeveSize),
            accentColor = vinylAccentColor,
            showTonearm = vinylTonearm,
            isPlaying = isPlaying,
        )
    }
}

@OptIn(ExperimentalHazeApi::class)
@Composable
internal fun LockscreenPlayerTemplateCard(
    hazeState: HazeState,
    playerStyle: LockscreenPlayerStyle,
    palette: LockscreenArtworkPalette,
    trackTitle: String,
    trackArtist: String,
    isLiked: Boolean,
    isPlaying: Boolean,
    shuffleMode: Boolean,
    repeatMode: Int,
    position: Long,
    duration: Long,
    isCompactHeight: Boolean,
    isDimmedAod: Boolean,
    onToggleLike: () -> Unit,
    onSeekChange: (Long) -> Unit,
    onSeekFinish: () -> Unit,
    onToggleShuffle: () -> Unit,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    compactPreview: Boolean = false,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val useChrome = !isDimmedAod && !isNothing
    val contentAlpha = if (isDimmedAod) 0.72f else 1f
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, true)
    val chromeTint = when {
        isNothing && !isDimmedAod -> nothingTokens.textPrimary
        isNothing -> Color.White.copy(alpha = contentAlpha)
        useChrome -> defaultSliderInk()
        else -> Color.White.copy(alpha = contentAlpha)
    }
    val rowInk = when {
        isNothing && !isDimmedAod -> nothingTokens.textPrimary
        isNothing -> Color.White.copy(alpha = contentAlpha)
        useChrome -> defaultBrightRowInk()
        else -> Color.White.copy(alpha = contentAlpha)
    }
    val timeColor = when {
        isNothing && !isDimmedAod -> nothingTokens.textSecondary
        isNothing -> Color.White.copy(alpha = 0.75f * contentAlpha)
        useChrome -> defaultBrightRowInk()
        else -> Color.White.copy(alpha = 0.75f * contentAlpha)
    }

    val containerModifier = if (isNothing && !isDimmedAod) {
        val cardShape = RoundedCornerShape(12.dp)
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(cardShape)
            .background(nothingTokens.surface1)
            .border(
                width = 1.dp,
                color = nothingTokens.border,
                shape = cardShape,
            )
            .padding(
                horizontal = if (compactPreview) 12.dp else 16.dp,
                vertical = if (compactPreview) 10.dp else 14.dp,
            )
    } else if (!isDimmedAod) {
        val cardShape = RoundedCornerShape(24.dp)
        val glassTintBase = androidx.compose.ui.graphics.lerp(Color(0xFF141418), palette.dominant, 0.28f)
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .clip(cardShape)
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeBlurStyle {
                    backgroundColor(Color.Transparent)
                    colorEffects(listOf(HazeColorEffect.tint(glassTintBase.copy(alpha = 0.22f))))
                    blurRadius(28.dp)
                    noiseFactor(0f)
                },
            )
            .border(
                width = 0.8.dp,
                brush = Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.34f),
                    1f to Color.White.copy(alpha = 0.10f),
                ),
                shape = cardShape,
            )
            .padding(
                horizontal = if (compactPreview) 10.dp else 14.dp,
                vertical = if (compactPreview) 6.dp else 10.dp,
            )
    } else {
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp)
    }

    val titleFontSize = when {
        compactPreview -> 15.sp
        isCompactHeight -> 16.sp
        else -> 17.sp
    }
    val artistFontSize = when {
        compactPreview -> 11.5.sp
        isCompactHeight -> 12.sp
        else -> 13.sp
    }
    val starBoxSize = if (compactPreview) 30.dp else 34.dp
    val starIconSize = if (compactPreview) 16.dp else 19.dp
    val secondaryActionSize = if (compactPreview) 30.dp else 34.dp
    val secondaryActionIconSize = if (compactPreview) 16.dp else 18.dp
    val skipButtonSize = if (compactPreview) 38.dp else 44.dp
    val skipIconSize = if (compactPreview) 22.dp else 26.dp
    val playPauseButtonSize = when {
        compactPreview -> 44.dp
        isCompactHeight -> 48.dp
        else -> 54.dp
    }

    Column(modifier = containerModifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = if (MaterialTheme.isNothingTheme) NothingFonts.DotMatrix else SFProDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = titleFontSize
                    ),
                    color = rowInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                if (trackArtist.isNotEmpty()) {
                    Spacer(Modifier.height(1.dp))
                    Text(
                        text = trackArtist,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = if (MaterialTheme.isNothingTheme) NothingFonts.Sans else SFProDisplay,
                            fontSize = artistFontSize
                        ),
                        color = if (isNothing && !isDimmedAod) nothingTokens.textSecondary else Color.White.copy(alpha = 0.74f * contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(starBoxSize)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleLike),
            ) {
                if (isNothing && !isDimmedAod) {
                    val likedRed = pushkar.chorus.music.ui.theme.NothingRed
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(if (isLiked) likedRed.copy(alpha = 0.14f) else nothingTokens.surface2),
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .border(
                                width = 1.dp,
                                color = if (isLiked) likedRed else nothingTokens.border,
                                shape = CircleShape,
                            ),
                    )
                    pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                        liked = isLiked,
                        iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.STAR,
                        iconSize = starIconSize,
                        likedTint = likedRed,
                        unlikedTint = nothingTokens.textPrimary,
                    )
                } else {
                    Box(
                        Modifier
                            .matchParentSize()
                            .vibrantChrome(useChrome)
                            .background(defaultDiscFill(useChrome, if (isLiked) 0.34f else 0.18f)),
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .border(0.5.dp, Color.White.copy(alpha = if (useChrome) 0.18f else 0.10f), CircleShape),
                    )
                    pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                        liked = isLiked,
                        iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.STAR,
                        iconSize = starIconSize,
                        likedTint = null,
                        unlikedTint = Color.White.copy(alpha = contentAlpha),
                    )
                }
            }
        }

        Spacer(Modifier.height(if (compactPreview) 3.dp else 4.dp))

        val effectiveDuration = if (duration > 0 && duration != C.TIME_UNSET) duration else 0L
        val effectivePos = position.coerceIn(0L, effectiveDuration)
        val seekValue = effectivePos.toFloat()
        val seekRange = 0f..(if (effectiveDuration > 0) effectiveDuration.toFloat() else 1f)
        val seekColors = PlayerSliderColors.getSliderColors(
            activeColor = chromeTint,
            playerBackground = PlayerBackgroundStyle.GRADIENT,
            useDarkTheme = true,
        )
        val onValueChangeFloat: (Float) -> Unit = { onSeekChange(it.toLong()) }

        Box(modifier = Modifier.vibrantChrome(useChrome)) {
            if (isNothing) {
                pushkar.chorus.music.ui.player.NothingDottedSeekbar(
                    value = seekValue,
                    valueRange = seekRange,
                    onValueChange = onValueChangeFloat,
                    onValueChangeFinished = onSeekFinish,
                    activeColor = if (isDimmedAod) Color.White else nothingTokens.textPrimary,
                    inactiveColor = if (isDimmedAod) Color.White.copy(alpha = 0.4f) else nothingTokens.textMuted,
                    thumbColor = pushkar.chorus.music.ui.theme.NothingRed,
                    trackHeight = 24.dp,
                )
            } else when (sliderStyle) {
                SliderStyle.DEFAULT -> {
                    val defaultSliderState = remember(seekRange) {
                        SliderState(
                            value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive),
                            trackRange = seekRange,
                        )
                    }
                    if (!defaultSliderState.isDragging) {
                        defaultSliderState.value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive)
                    }
                    Slider(
                        state = defaultSliderState,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        thumb = {
                            Box(
                                modifier = Modifier
                                    .size(14.dp)
                                    .background(chromeTint, CircleShape)
                            )
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = chromeTint,
                            activeTrackColor = chromeTint,
                            inactiveTrackColor = chromeTint.copy(alpha = 0.2f),
                        ),
                        track = { sliderState ->
                            PlayerSliderTrack(
                                sliderState = sliderState,
                                trackHeight = 8.dp,
                                colors = seekColors,
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(if (compactPreview) 24.dp else 28.dp),
                    )
                }
                SliderStyle.WAVY -> {
                    if (squigglySlider) {
                        SquigglySlider(
                            value = seekValue,
                            valueRange = seekRange,
                            onValueChange = onValueChangeFloat,
                            onValueChangeFinished = onSeekFinish,
                            colors = seekColors,
                            isPlaying = isPlaying && !isDimmedAod,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        WavySlider(
                            value = seekValue,
                            valueRange = seekRange,
                            onValueChange = onValueChangeFloat,
                            onValueChangeFinished = onSeekFinish,
                            colors = seekColors,
                            isPlaying = isPlaying && !isDimmedAod,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
                SliderStyle.SLIM -> {
                    val slimSliderState = remember(seekRange) {
                        SliderState(
                            value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive),
                            trackRange = seekRange,
                        )
                    }
                    if (!slimSliderState.isDragging) {
                        slimSliderState.value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive)
                    }
                    Slider(
                        state = slimSliderState,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                        colors = SliderDefaults.colors(
                            thumbColor = chromeTint,
                            activeTrackColor = chromeTint,
                            inactiveTrackColor = chromeTint.copy(alpha = 0.2f),
                        ),
                        track = { sliderState ->
                            PlayerSliderTrack(
                                sliderState = sliderState,
                                trackHeight = 6.dp,
                                colors = seekColors,
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SliderStyle.CAPSULE -> {
                    CapsuleSlider(
                        value = seekValue,
                        valueRange = seekRange,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        colors = seekColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SliderStyle.WAVEFORM -> {
                    WaveformSlider(
                        value = seekValue,
                        valueRange = seekRange,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        colors = seekColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SliderStyle.DOT_MATRIX -> {
                    DotMatrixSlider(
                        value = seekValue,
                        valueRange = seekRange,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        colors = seekColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                SliderStyle.MINIMAL -> {
                    MinimalSlider(
                        value = seekValue,
                        valueRange = seekRange,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        colors = seekColors,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
                .vibrantChrome(useChrome),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = makeTimeString(effectivePos),
                style = MaterialTheme.typography.labelMedium,
                color = timeColor,
            )
            Text(
                text = if (effectiveDuration > 0) makeTimeString(effectiveDuration) else "--:--",
                style = MaterialTheme.typography.labelMedium,
                color = timeColor,
            )
        }

        Spacer(Modifier.height(when {
            compactPreview -> 2.dp
            isCompactHeight -> 4.dp
            else -> 6.dp
        }))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(secondaryActionSize)
                    .vibrantChrome(useChrome)
            ) {
                Icon(
                    painter = painterResource(
                        if (shuffleMode) R.drawable.shuffle_on else R.drawable.shuffle
                    ),
                    contentDescription = null,
                    tint = if (shuffleMode) rowInk else rowInk.copy(alpha = 0.55f),
                    modifier = Modifier.size(secondaryActionIconSize)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(skipButtonSize)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = "Previous",
                    tint = rowInk,
                    modifier = Modifier.size(skipIconSize)
                )
            }

            val playPauseInteractionSource = remember { MutableInteractionSource() }
            DefaultPlayPauseButton(
                effectiveIsPlaying = isPlaying,
                isBuffering = false,
                interactionSource = playPauseInteractionSource,
                onClick = onTogglePlayPause,
                modifier = Modifier.size(playPauseButtonSize)
            )

            IconButton(
                onClick = onNext,
                modifier = Modifier.size(skipButtonSize)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = "Next",
                    tint = rowInk,
                    modifier = Modifier.size(skipIconSize)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier
                    .size(secondaryActionSize)
                    .vibrantChrome(useChrome)
            ) {
                val (iconRes, active) = when (repeatMode) {
                    Player.REPEAT_MODE_ONE -> R.drawable.repeat_one_on to true
                    Player.REPEAT_MODE_ALL -> R.drawable.repeat_on to true
                    else -> R.drawable.repeat to false
                }
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = if (active) rowInk else rowInk.copy(alpha = 0.55f),
                    modifier = Modifier.size(secondaryActionIconSize)
                )
            }
        }
    }
}
