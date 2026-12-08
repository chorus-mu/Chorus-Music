package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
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
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.CanvasSource
import pushkar.chorus.music.constants.CanvasSourceKey
import pushkar.chorus.music.constants.CanvasThumbnailAnimationKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultFullBleedArtKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.ReduceDynamicBlurKey
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.player.CanvasArtworkPlaybackCache
import pushkar.chorus.music.ui.player.CanvasArtworkPlayer
import pushkar.chorus.music.ui.player.DefaultPlayPauseButton
import pushkar.chorus.music.ui.player.DefaultPlayerBackdrop
import pushkar.chorus.music.ui.player.HERO_FADE_FRACTION
import pushkar.chorus.music.ui.player.LocalChromeSoftened
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.additiveChrome
import pushkar.chorus.music.ui.player.artworkBottomFade
import pushkar.chorus.music.ui.player.defaultBrightRowInk
import pushkar.chorus.music.ui.player.defaultChromeWhite
import pushkar.chorus.music.ui.player.defaultDiscFill
import pushkar.chorus.music.ui.player.defaultSliderInk
import pushkar.chorus.music.ui.player.rememberTrackCanvasArtwork
import pushkar.chorus.music.ui.player.vibrantChrome
import pushkar.chorus.music.ui.theme.SFProDisplay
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
    onAodStateChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val osConfig = remember { PhoneOsAdapter.getStyleConfig() }

    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val shuffleMode by playerConnection.shuffleModeEnabled.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()
    val isLiked = currentSong?.song?.liked == true

    // User preferences from Lock Screen & AOD settings
    val cropAlbumArt by rememberPreference(CropAlbumArtKey, true)
    val rawPlayerStyle by rememberEnumPreference(
        LockscreenPlayerStyleKey,
        defaultValue = LockscreenPlayerStyle.ONE_UI
    )
    val playerStyle = rawPlayerStyle.normalizedTemplate()

    val clockStyle by rememberEnumPreference(
        LockscreenClockStyleKey,
        defaultValue = LockscreenClockStyle.IOS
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
        defaultValue = LockscreenClockColorMode.ALBUM_ADAPTIVE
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
    val defaultFullBleedArt by rememberPreference(DefaultFullBleedArtKey, false)
    val defaultMeshIntensity by rememberPreference(DefaultMeshIntensityKey, 1.0f)
    val defaultBackdropCrossfadeMs by rememberPreference(DefaultBackdropCrossfadeMsKey, 900)
    val reduceDynamicBlur by rememberPreference(ReduceDynamicBlurKey, false)
    val enableCanvasPref by rememberPreference(CanvasThumbnailAnimationKey, true)
    val canvasSource by rememberEnumPreference(CanvasSourceKey, CanvasSource.APPLE_MUSIC)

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

    // Wake from AOD Sleep when the activity resumes / screen wakes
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

    // Wake from AOD Sleep cleanly when media track changes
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

    // Exiting Pocket Mode wakes sleep and resets idle countdown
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

    // Idle auto-entry into AOD mode
    LaunchedEffect(aodEnabled, aodTimeoutSeconds, isAodActive, isPocketModeActive, lastInteractionMillis) {
        if (aodEnabled && aodTimeoutSeconds > 0 && !isAodActive && !isPocketModeActive) {
            delay(aodTimeoutSeconds * 1000L)
            isAodActive = true
        }
    }

    // AOD -> Low-power Sleep transition after the configured idle timeout
    LaunchedEffect(aodEnabled, aodTimeoutSeconds, isAodActive, isAodSleeping, isPocketModeActive, lastInteractionMillis) {
        if (aodEnabled && aodTimeoutSeconds > 0 && isAodActive && !isAodSleeping && !isPocketModeActive) {
            delay(aodTimeoutSeconds * 1000L)
            isAodSleeping = true
        }
    }

    // Pocket Mode blank overlay: blocks accidental touches and halts AOD/clock rendering
    if (isPocketModeActive) {
        PocketModeBlankOverlay(modifier = modifier)
        return
    }

    // AOD Sleep blank overlay: suppresses active AOD drawing, shift ticks, and animations until interaction/wake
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

    val palette = rememberLockscreenPalette(
        trackId = mediaMetadata?.id,
        artworkUrl = mediaMetadata?.thumbnailUrl,
        isAodActive = isAodActive,
    )

    val trackTitle = mediaMetadata?.title ?: stringResource(R.string.music_player)
    val trackArtist = mediaMetadata?.artists?.joinToString(", ") { it.name }
        ?.takeIf { it.isNotBlank() } ?: ""

    // Pure AMOLED Black AOD mode: strictly 4 elements + 60s burn-in protection
    if (isAodActive && aodStyle == LockscreenAodStyle.AMOLED_BLACK) {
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
            modifier = modifier,
        )
        return
    }

    val isDimmedWallpaperAod = isAodActive && aodStyle == LockscreenAodStyle.IOS_DIMMED

    // Position updates (coarse ticks in dimmed AOD to save battery)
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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(if (isDimmedWallpaperAod) Color.Black else MaterialTheme.colorScheme.background)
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
        val density = LocalDensity.current
        // Universal iOS 26-style full-bleed artwork length (~68% of screen height)
        val heroHeightPx = with(density) { (maxHeight * 0.68f).toPx() }
        val heroSeamPx = heroHeightPx * (1f - 0.45f * 0.55f)
        var liveCanvasFrame by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
        LaunchedEffect(mediaMetadata?.id, enableCanvasPref) {
            liveCanvasFrame = null
        }

        // Background Layer: Universal full-bleed artwork + progressive bottom dissolve into color-matched mesh
        Box(modifier = Modifier.fillMaxSize()) {
            val (aodImageAlpha, aodScrimAlpha) = remember(iosAodDimIntensity) {
                computeIosAodDimMetrics(iosAodDimIntensity)
            }
            if (!isDimmedWallpaperAod) {
                DefaultPlayerBackdrop(
                    artworkUrl = mediaMetadata?.thumbnailUrl,
                    gradientColors = listOf(palette.dominant, palette.muted, palette.darkBase),
                    p = { 0f },
                    theme = defaultPlayerTheme,
                    seamY = { heroSeamPx },
                    overlayOpen = false,
                    blurOnOverlay = false,
                    vibranceMultiplier = defaultMeshIntensity,
                    fadeDurationMs = defaultBackdropCrossfadeMs,
                    reduceMotion = reduceDynamicBlur,
                    trackKey = mediaMetadata?.id,
                    canvasFrame = liveCanvasFrame,
                    modifier = Modifier.fillMaxSize(),
                )
                if (mediaMetadata?.thumbnailUrl != null) {
                    val heroCanvas = rememberTrackCanvasArtwork(
                        mediaId = mediaMetadata?.id,
                        songTitle = mediaMetadata?.title,
                        artistName = mediaMetadata?.artists?.joinToString(", ") { it.name },
                        albumName = mediaMetadata?.album?.title,
                        canvasSource = canvasSource,
                        enabled = enableCanvasPref,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(with(density) { heroHeightPx.toDp() })
                            .then(if (artworkBlur > 0.02f) Modifier.blur((artworkBlur * 28f).dp) else Modifier)
                            .artworkBottomFade { 0.45f }
                    ) {
                        AsyncImage(
                            model = mediaMetadata?.thumbnailUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // iOS 26 progressive bottom blur band: softens the lower dissolve zone
                        // before it meets the atmospheric mesh below.
                        if (artworkBlur <= 0.02f && !reduceDynamicBlur) {
                            AsyncImage(
                                model = mediaMetadata?.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .blur(22.dp)
                                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                                    .drawWithContent {
                                        drawContent()
                                        drawRect(
                                            brush = Brush.verticalGradient(
                                                0f to Color.Transparent,
                                                0.48f to Color.Transparent,
                                                0.72f to Color.Black.copy(alpha = 0.85f),
                                                0.90f to Color.Black.copy(alpha = 0.45f),
                                                1f to Color.Transparent,
                                            ),
                                            blendMode = BlendMode.DstIn,
                                        )
                                    }
                            )
                        }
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
            } else {
                val blurDp = (artworkBlur * 28f).dp
                val bgModifier = Modifier
                    .fillMaxSize()
                    .then(if (artworkBlur > 0.02f) Modifier.blur(blurDp) else Modifier)
                    .alpha(aodImageAlpha)

                if (mediaMetadata?.thumbnailUrl != null) {
                    AsyncImage(
                        model = mediaMetadata?.thumbnailUrl,
                        contentDescription = null,
                        contentScale = if (cropAlbumArt) ContentScale.Crop else ContentScale.Fit,
                        colorFilter = dimmedSaturationFilter,
                        modifier = bgModifier
                    )
                } else {
                    Box(
                        modifier = bgModifier.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    palette.dominant,
                                    palette.muted,
                                    palette.darkBase,
                                )
                            )
                        )
                    )
                }
            }

            val effectiveDim = if (isDimmedWallpaperAod) aodScrimAlpha else (artworkDim * 0.45f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = effectiveDim))
            )

            // Top & bottom contrast vignettes
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .height(220.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha * 0.85f).coerceIn(0.25f, 0.82f) else 0.35f),
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha * 0.85f).coerceIn(0.25f, 0.82f) else 0.26f),
                                Color.Transparent
                            )
                        )
                    )
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(380.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha * 0.85f).coerceIn(0.30f, 0.85f) else 0.36f),
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha + 0.12f).coerceIn(0.40f, 0.94f) else 0.62f),
                            )
                        )
                    )
            )
        }

        // Foreground Content (shifts every 60s when in iOS-Style Dimmed Wallpaper AOD)
        CompositionLocalProvider(
            LocalDefaultChrome provides !isDimmedWallpaperAod,
            LocalChromeSoftened provides true,
        ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxSize()
                .burnInProtection(enabled = isDimmedWallpaperAod)
                .displayCutoutPadding()
                .navigationBarsPadding()
                .padding(
                    start = 24.dp,
                    end = 24.dp,
                    top = 12.dp,
                    bottom = osConfig.bottomFingerprintSafePadding
                )
        ) {
            // Top bar with optional manual AOD trigger
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (aodEnabled && !isAodActive) {
                    IconButton(
                        onClick = { isAodActive = true },
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.65f))
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NightsStay,
                            contentDescription = "Enter AOD",
                            tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.86f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.height(38.dp))
                }
            }

            // Shared Modular Clock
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
                customVerticalOffsetDp = clockVerticalOffset,
                customShowDate = clockShowDate,
                customShowSeconds = clockShowSeconds,
                isAodMode = isDimmedWallpaperAod,
                colorOverride = if (isDimmedWallpaperAod) Color.White.copy(alpha = 0.72f) else null,
            )

            Spacer(Modifier.weight(1f))

            // Player Template Card / Floating Controls
            LockscreenPlayerTemplateCard(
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

            Spacer(Modifier.height(if (isCompactHeight) 14.dp else 20.dp))

            // Bottom Area: Unlock Control
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
                    .alpha(if (isDimmedWallpaperAod) 0.55f else 1f)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .clip(RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { verticalDragOffset = 0f },
                                onDragEnd = {
                                    if (verticalDragOffset < -30f) {
                                        onUnlock()
                                    }
                                    verticalDragOffset = 0f
                                },
                                onDragCancel = { verticalDragOffset = 0f },
                                onVerticalDrag = { _, dragAmount ->
                                    verticalDragOffset += dragAmount
                                }
                            )
                        }
                        .clickable { onUnlock() }
                        .padding(horizontal = 16.dp, vertical = 6.dp)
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
}

@Composable
private fun LockscreenPlayerTemplateCard(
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
) {
    val useChrome = !isDimmedAod
    val contentAlpha = if (isDimmedAod) 0.72f else 1f
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, true)
    val chromeTint = if (useChrome) defaultSliderInk() else Color.White.copy(alpha = contentAlpha)
    val rowInk = if (useChrome) defaultBrightRowInk() else Color.White.copy(alpha = contentAlpha)
    val timeColor = if (useChrome) defaultBrightRowInk() else Color.White.copy(alpha = 0.75f * contentAlpha)

    val containerModifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 6.dp)

    Column(modifier = containerModifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = trackTitle,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = SFProDisplay,
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactHeight) 18.sp else 20.sp
                    ),
                    color = Color.White.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                if (trackArtist.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = trackArtist,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontFamily = SFProDisplay,
                            fontSize = if (isCompactHeight) 14.sp else 15.sp
                        ),
                        color = Color.White.copy(alpha = 0.74f * contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                    )
                }
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onToggleLike),
            ) {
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
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = contentAlpha),
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        Spacer(Modifier.height(8.dp))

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
            when (sliderStyle) {
                SliderStyle.DEFAULT -> {
                    Slider(
                        value = seekValue,
                        valueRange = seekRange,
                        onValueChange = onValueChangeFloat,
                        onValueChangeFinished = onSeekFinish,
                        thumb = {
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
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
                                trackHeight = 10.dp,
                                colors = seekColors,
                            )
                        },
                        modifier = Modifier.fillMaxWidth().height(40.dp),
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
                    Slider(
                        value = seekValue,
                        valueRange = seekRange,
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

        Spacer(Modifier.height(if (isCompactHeight) 8.dp else 14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier
                    .size(40.dp)
                    .vibrantChrome(useChrome)
            ) {
                Icon(
                    painter = painterResource(
                        if (shuffleMode) R.drawable.shuffle_on else R.drawable.shuffle
                    ),
                    contentDescription = null,
                    tint = if (shuffleMode) rowInk else rowInk.copy(alpha = 0.55f),
                    modifier = Modifier.size(22.dp)
                )
            }

            IconButton(
                onClick = onPrevious,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = "Previous",
                    tint = Color.White.copy(alpha = contentAlpha),
                    modifier = Modifier.size(32.dp)
                )
            }

            val playPauseInteractionSource = remember { MutableInteractionSource() }
            DefaultPlayPauseButton(
                effectiveIsPlaying = isPlaying,
                isBuffering = false,
                interactionSource = playPauseInteractionSource,
                onClick = onTogglePlayPause,
                modifier = Modifier.size(if (isCompactHeight) 68.dp else 78.dp)
            )

            IconButton(
                onClick = onNext,
                modifier = Modifier.size(56.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = "Next",
                    tint = Color.White.copy(alpha = contentAlpha),
                    modifier = Modifier.size(32.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier
                    .size(40.dp)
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
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
