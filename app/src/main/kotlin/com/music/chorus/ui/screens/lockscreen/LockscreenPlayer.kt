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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import pushkar.chorus.music.constants.CropAlbumArtKey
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

        // Background Layer: Full-bleed Album Art (or album gradient fallback) with Blur & Dim controls
        Box(modifier = Modifier.fillMaxSize()) {
            val (aodImageAlpha, aodScrimAlpha) = remember(iosAodDimIntensity) {
                computeIosAodDimMetrics(iosAodDimIntensity)
            }
            val blurDp = (artworkBlur * 28f).dp
            val bgModifier = Modifier
                .fillMaxSize()
                .then(if (artworkBlur > 0.02f) Modifier.blur(blurDp) else Modifier)
                .alpha(if (isDimmedWallpaperAod) aodImageAlpha else 1f)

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

            val effectiveDim = if (isDimmedWallpaperAod) aodScrimAlpha else artworkDim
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
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha * 0.85f).coerceIn(0.25f, 0.82f) else 0.55f),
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
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha * 0.85f).coerceIn(0.30f, 0.85f) else 0.50f),
                                Color.Black.copy(alpha = if (isDimmedWallpaperAod) (aodScrimAlpha + 0.12f).coerceIn(0.40f, 0.94f) else 0.82f),
                            )
                        )
                    )
            )
        }

        // Foreground Content (shifts every 60s when in iOS-Style Dimmed Wallpaper AOD)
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
    val colorScheme = MaterialTheme.colorScheme
    val contentAlpha = if (isDimmedAod) 0.72f else 1f
    val accentColor = when (playerStyle) {
        LockscreenPlayerStyle.ONE_UI -> palette.lightVibrant
        LockscreenPlayerStyle.NOTHING_OS -> colorScheme.onSurface
        LockscreenPlayerStyle.FULL_ART -> palette.lightVibrant
        else -> colorScheme.primary
    }

    val containerModifier = when (playerStyle) {
        LockscreenPlayerStyle.IOS -> Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(colorScheme.surfaceContainerHigh.copy(alpha = if (isDimmedAod) 0.50f else 0.85f))
            .border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(26.dp))
            .padding(horizontal = 18.dp, vertical = if (isCompactHeight) 12.dp else 16.dp)

        LockscreenPlayerStyle.ONE_UI -> Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colorScheme.surfaceContainer.copy(alpha = if (isDimmedAod) 0.30f else 0.80f))
            .border(1.dp, palette.lightVibrant.copy(alpha = 0.35f), RoundedCornerShape(28.dp))
            .padding(horizontal = 18.dp, vertical = if (isCompactHeight) 12.dp else 16.dp)

        LockscreenPlayerStyle.NOTHING_OS -> Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(colorScheme.surfaceContainerLowest.copy(alpha = if (isDimmedAod) 0.60f else 0.90f))
            .border(1.2.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            .padding(horizontal = 18.dp, vertical = if (isCompactHeight) 12.dp else 16.dp)

        else -> Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp)
    }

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
                        fontWeight = FontWeight.Bold,
                        fontSize = if (isCompactHeight) 17.sp else 19.sp
                    ),
                    color = colorScheme.onSurface.copy(alpha = contentAlpha),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                )
                if (trackArtist.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = trackArtist,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            fontSize = if (isCompactHeight) 13.sp else 14.sp
                        ),
                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f * contentAlpha),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (isDimmedAod) Modifier else Modifier.basicMarquee(iterations = Int.MAX_VALUE)
                    )
                }
            }

            IconButton(
                onClick = onToggleLike,
                modifier = Modifier.size(42.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (isLiked) R.drawable.favorite else R.drawable.favorite_border
                    ),
                    contentDescription = null,
                    tint = if (isLiked) Color(0xFFFF4081).copy(alpha = contentAlpha) else colorScheme.onSurfaceVariant.copy(alpha = 0.85f * contentAlpha),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        val effectiveDuration = if (duration > 0 && duration != C.TIME_UNSET) duration else 0L
        val effectivePos = position.coerceIn(0L, effectiveDuration)

        ChorusSlider(
            value = effectivePos.toFloat(),
            valueRange = 0f..(if (effectiveDuration > 0) effectiveDuration.toFloat() else 1f),
            onValueChange = { onSeekChange(it.toLong()) },
            onValueChangeFinished = onSeekFinish,
            colors = SliderDefaults.colors(
                thumbColor = accentColor.copy(alpha = contentAlpha),
                activeTrackColor = accentColor.copy(alpha = contentAlpha),
                inactiveTrackColor = colorScheme.outlineVariant.copy(alpha = 0.4f)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(28.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = makeTimeString(effectivePos),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f * contentAlpha)
            )
            Text(
                text = if (effectiveDuration > 0) makeTimeString(effectiveDuration) else "--:--",
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant.copy(alpha = 0.85f * contentAlpha)
            )
        }

        Spacer(Modifier.height(if (isCompactHeight) 8.dp else 12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onToggleShuffle,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painter = painterResource(
                        if (shuffleMode) R.drawable.shuffle_on else R.drawable.shuffle
                    ),
                    contentDescription = null,
                    tint = if (shuffleMode) accentColor.copy(alpha = contentAlpha) else colorScheme.onSurfaceVariant.copy(alpha = 0.6f * contentAlpha),
                    modifier = Modifier.size(22.dp)
                )
            }

            val buttonShape = when (playerStyle) {
                LockscreenPlayerStyle.ONE_UI -> RoundedCornerShape(20.dp)
                else -> CircleShape
            }
            val secondaryContainer = when (playerStyle) {
                LockscreenPlayerStyle.NOTHING_OS -> Color.Transparent
                else -> colorScheme.surfaceContainerHighest.copy(alpha = if (isDimmedAod) 0.45f else 0.75f)
            }
            val nothingBorder = if (playerStyle == LockscreenPlayerStyle.NOTHING_OS) {
                Modifier.border(1.dp, colorScheme.outlineVariant.copy(alpha = 0.45f), buttonShape)
            } else {
                Modifier
            }

            FilledIconButton(
                onClick = onPrevious,
                shape = buttonShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = secondaryContainer,
                    contentColor = colorScheme.onSurface.copy(alpha = contentAlpha)
                ),
                modifier = Modifier
                    .size(if (isCompactHeight) 46.dp else 50.dp)
                    .then(nothingBorder)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = "Previous",
                    modifier = Modifier.size(25.dp)
                )
            }

            val playPauseRoundness by animateDpAsState(
                targetValue = if (isPlaying) 18.dp else 32.dp,
                animationSpec = tween(durationMillis = 120, easing = LinearEasing),
                label = "playPauseRoundness"
            )
            val playBtnBg = when {
                isDimmedAod -> colorScheme.surfaceContainerHighest.copy(alpha = 0.5f)
                playerStyle == LockscreenPlayerStyle.ONE_UI -> palette.lightVibrant
                else -> colorScheme.primary
            }
            val playBtnFg = when {
                isDimmedAod -> colorScheme.onSurface
                playerStyle == LockscreenPlayerStyle.ONE_UI -> palette.dominant
                else -> colorScheme.onPrimary
            }

            FilledIconButton(
                onClick = onTogglePlayPause,
                shape = RoundedCornerShape(playPauseRoundness),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = playBtnBg,
                    contentColor = playBtnFg
                ),
                modifier = Modifier.size(if (isCompactHeight) 56.dp else 62.dp)
            ) {
                Icon(
                    painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(28.dp)
                )
            }

            FilledIconButton(
                onClick = onNext,
                shape = buttonShape,
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = secondaryContainer,
                    contentColor = colorScheme.onSurface.copy(alpha = contentAlpha)
                ),
                modifier = Modifier
                    .size(if (isCompactHeight) 46.dp else 50.dp)
                    .then(nothingBorder)
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = "Next",
                    modifier = Modifier.size(25.dp)
                )
            }

            IconButton(
                onClick = onCycleRepeat,
                modifier = Modifier.size(40.dp)
            ) {
                val (iconRes, iconTint) = when (repeatMode) {
                    Player.REPEAT_MODE_OFF -> R.drawable.repeat to colorScheme.onSurfaceVariant.copy(alpha = 0.6f * contentAlpha)
                    Player.REPEAT_MODE_ONE -> R.drawable.repeat_one_on to accentColor.copy(alpha = contentAlpha)
                    Player.REPEAT_MODE_ALL -> R.drawable.repeat_on to accentColor.copy(alpha = contentAlpha)
                    else -> R.drawable.repeat to colorScheme.onSurfaceVariant.copy(alpha = 0.6f * contentAlpha)
                }
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}
