package pushkar.chorus.music.ui.player

import android.content.res.Configuration
import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.chromeWashBrush
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import coil3.request.allowHardware
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ArtworkMorphEnabledKey
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.ui.utils.RenderQualityController
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.DataSaverEnabledKey
import pushkar.chorus.music.constants.EnableMusicVideoKey
import pushkar.chorus.music.constants.FloatingToolbarHorizontalPadding
import pushkar.chorus.music.constants.MiniPlayerBackgroundStyleKey
import pushkar.chorus.music.constants.MiniPlayerHeight
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.PureBlackMiniPlayerKey
import pushkar.chorus.music.constants.SwipeSensitivityKey
import pushkar.chorus.music.constants.SwipeThumbnailKey
import pushkar.chorus.music.constants.ThumbnailCornerRadius
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.playback.CastConnectionHandler
import pushkar.chorus.music.playback.PlayerConnection
import pushkar.chorus.music.ui.screens.settings.DarkMode

import pushkar.chorus.music.ui.theme.decodeGradientStops
import pushkar.chorus.music.ui.theme.tiltedGradient
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.OfflineArtworkPlaceholder
import pushkar.chorus.music.utils.rememberEmbeddedAudioArtwork
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.utils.isLocalMediaId
import pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt
import pushkar.chorus.music.chorusmusic.isBluetoothHeadphoneConnected
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Speaker
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import kotlin.math.absoluteValue
import kotlin.math.roundToInt
import pushkar.chorus.music.ui.component.Icon as MIcon

import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density

import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.cos
import kotlin.math.sin

private data class PolygonCookieShape(
    val sides: Int,
    val indent: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val path = Path()
        val maxRadius = minOf(size.width, size.height) / 2f
        val cx = size.width / 2f
        val cy = size.height / 2f

        val steps = 120
        for (i in 0..steps) {
            val angle = i * Math.PI * 2 / steps
            val r = maxRadius * (1f - indent + indent * cos(sides * angle))
            val x = cx + r * cos(angle)
            val y = cy + r * sin(angle)
            if (i == 0) path.moveTo(x.toFloat(), y.toFloat())
            else path.lineTo(x.toFloat(), y.toFloat())
        }
        path.close()
        return Outline.Generic(path)
    }
}

@Stable
class ProgressState(
    private val positionState: MutableLongState,
    private val durationState: MutableLongState
) {
    val progress: Float
        get() {
            val duration = durationState.longValue
            return if (duration > 0) (positionState.longValue.toFloat() / duration).coerceIn(0f, 1f) else 0f
        }
}

@Composable
fun MiniPlayer(
    positionState: MutableLongState,
    durationState: MutableLongState,
    modifier: Modifier = Modifier,
    navBarCollapseFraction: Float = 0f,
) {
    val progressState = remember { ProgressState(positionState, durationState) }

    NewMiniPlayer(
        progressState = progressState,
        modifier = modifier,
        navBarCollapseFraction = navBarCollapseFraction,
    )
}

@Composable
private fun NewMiniPlayer(
    progressState: ProgressState,
    modifier: Modifier = Modifier,
    navBarCollapseFraction: Float = 0f,
) {
    val playerConnection = LocalPlayerConnection.current ?: return

    val pureBlack by rememberPreference(PureBlackMiniPlayerKey, defaultValue = false)
    val isSystemInDarkTheme = isSystemInDarkTheme()
    val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
    val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
        if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
    }

    val playerStyle by rememberEnumPreference(
        PlayerStyleKey,
        defaultValue = PlayerStyle.DEFAULT
    )
    val miniPlayerBackground = PlayerBackgroundStyle.DEFAULT
    var gradientColors by remember { mutableStateOf<List<Color>>(emptyList()) }

    val playbackState by playerConnection.playbackState.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    if (mediaMetadata == null) return
    val canSkipNext by playerConnection.canSkipNext.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()

    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }

    val context = LocalContext.current
    val isBluetoothConnected = remember(context) { isBluetoothHeadphoneConnected(context) }
    var showAudioDeviceBottomSheet by remember { mutableStateOf(false) }

    val swipeSensitivity by rememberPreference(SwipeSensitivityKey, 0.73f)
    val swipeThumbnail = true

    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = rememberCoroutineScope()

    val configuration = LocalConfiguration.current
    val isTabletLandscape = remember(configuration.screenWidthDp, configuration.orientation) {
        configuration.screenWidthDp >= 600 && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    }

    val offsetXAnimatable = remember { Animatable(0f) }
    var isTrayPressed by remember { mutableStateOf(false) }
    var dragStartTime by remember { mutableLongStateOf(0L) }
    var totalDragDistance by remember { mutableFloatStateOf(0f) }

    val animationSpec = remember {
        spring<Float>(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow)
    }
    val pressScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isTrayPressed) 0.965f else 1f,
        animationSpec = animationSpec,
        label = "miniPlayerPressScale",
    )

    val autoSwipeThreshold = remember(swipeSensitivity) {
        (600 / (1f + kotlin.math.exp(-(-11.44748 * swipeSensitivity + 9.04945)))).roundToInt()
    }

    val backgroundColor = if (useDarkTheme) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.surface
    }

    MiniPlayerColorExtractor(
        mediaMetadata = mediaMetadata,
        miniPlayerBackground = miniPlayerBackground,
        onGradientColorsChange = { gradientColors = it }
    )

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val isDynamicBackground = false

    val primaryColor = when {
        isNothing -> NothingRed
        isDynamicBackground -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    val onPrimaryColor = when {
        isNothing -> Color.White
        isDynamicBackground -> Color.Black
        else -> MaterialTheme.colorScheme.onPrimary
    }
    val outlineColor = when {
        isNothing -> nothingTokens.border
        isDynamicBackground -> Color.White
        else -> MaterialTheme.colorScheme.outline
    }
    val onSurfaceColor = when {
        isNothing -> nothingTokens.textPrimary
        isDynamicBackground -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val errorColor = MaterialTheme.colorScheme.error

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(MiniPlayerHeight)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
            .padding(horizontal = FloatingToolbarHorizontalPadding)
    ) {
        val miniPlayerShape = CircleShape
        val containerFillColor = if (isNothing) {
            if (nothingTokens.isDark) nothingTokens.canvas else nothingTokens.surface1
        } else {
            backgroundColor
        }
        val containerBorderWidth = if (isNothing) 1.dp else 0.75.dp
        val containerBorderColor = if (isNothing) {
            nothingTokens.border
        } else if (useDarkTheme) {
            Color.White.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
        }

        val clampedCollapse = navBarCollapseFraction.coerceIn(0f, 1f)
        val sideOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
            (MiniPlayerHeight + 8.dp).toPx() * clampedCollapse
        }

        DisposableEffect(Unit) {
            onDispose { pushkar.chorus.music.ui.component.MiniPlayerHitBounds.rect = null }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .widthIn(max = 420.dp)
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val sidePx = sideOffsetPx.roundToInt().coerceIn(0, ((constraints.maxWidth - 1) / 2).coerceAtLeast(0))
                    val targetMaxWidth = (constraints.maxWidth - sidePx * 2).coerceAtLeast(0)
                    val targetMinWidth = (constraints.minWidth - sidePx * 2).coerceIn(0, targetMaxWidth)
                    val placeable = measurable.measure(
                        constraints.copy(minWidth = targetMinWidth, maxWidth = targetMaxWidth)
                    )
                    layout(constraints.maxWidth, placeable.height) {
                        placeable.placeRelative(sidePx, 0)
                    }
                },
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(MiniPlayerHeight)
                    .onGloballyPositioned { coords ->
                        pushkar.chorus.music.ui.component.MiniPlayerHitBounds.rect = coords.boundsInRoot()
                    }
                    .let { pillMod ->
                        if (swipeThumbnail) {
                            pillMod.pointerInput(canSkipPrevious, canSkipNext, swipeSensitivity, layoutDirection) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    isTrayPressed = true
                                    dragStartTime = System.currentTimeMillis()
                                    totalDragDistance = 0f
                                    var initialDelta = 0f
                                    var horizIntent = false
                                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                                        val moved = change.position - down.position
                                        // Only claim horizontal swipe on clear sideways intent so slow vertical
                                        // drags never get stolen by slight horizontal thumb drift.
                                        if (kotlin.math.abs(moved.x) > kotlin.math.abs(moved.y) * 1.15f) {
                                            change.consume()
                                            initialDelta = over
                                            horizIntent = true
                                        }
                                    }
                                    if (slop == null || !horizIntent) {
                                        isTrayPressed = false
                                        return@awaitEachGesture
                                    }

                                    fun applyDrag(rawDelta: Float) {
                                        val adjustedDragAmount =
                                            if (layoutDirection == LayoutDirection.Rtl) -rawDelta else rawDelta
                                        val tryingToSwipeRight = adjustedDragAmount > 0
                                        val tryingToSwipeLeft = adjustedDragAmount < 0
                                        val allowLeft = tryingToSwipeLeft && canSkipNext
                                        val allowRight = tryingToSwipeRight && canSkipPrevious
                                        val canReturnToCenter =
                                            (tryingToSwipeRight && !canSkipPrevious && offsetXAnimatable.value < 0) ||
                                                (tryingToSwipeLeft && !canSkipNext && offsetXAnimatable.value > 0)
                                        val factor = if (allowLeft || allowRight || canReturnToCenter) 1f else 0.25f
                                        val delta = adjustedDragAmount * factor
                                        totalDragDistance += kotlin.math.abs(delta)
                                        coroutineScope.launch {
                                            offsetXAnimatable.snapTo(offsetXAnimatable.value + delta)
                                        }
                                    }

                                    if (initialDelta != 0f) applyDrag(initialDelta)

                                    val completed = horizontalDrag(slop.id) { change ->
                                        val delta = change.positionChange().x
                                        change.consume()
                                        if (delta != 0f) applyDrag(delta)
                                    }
                                    isTrayPressed = false

                                    if (completed) {
                                        val dragDuration = System.currentTimeMillis() - dragStartTime
                                        val velocity = if (dragDuration > 0) totalDragDistance / dragDuration else 0f
                                        val currentOffset = offsetXAnimatable.value
                                        val minDistanceThreshold = 50f
                                        val velocityThreshold = (swipeSensitivity * -8.25f) + 8.5f

                                        val shouldChangeSong =
                                            (kotlin.math.abs(currentOffset) > minDistanceThreshold && velocity > velocityThreshold) ||
                                                (kotlin.math.abs(currentOffset) > autoSwipeThreshold)

                                        if (shouldChangeSong) {
                                            if (currentOffset > 0 && canSkipPrevious) {
                                                playerConnection.seekToPrevious()
                                            } else if (currentOffset < 0 && canSkipNext) {
                                                playerConnection.seekToNext()
                                            }
                                        }
                                    }
                                    coroutineScope.launch {
                                        offsetXAnimatable.animateTo(0f, animationSpec)
                                    }
                                }
                            }
                        } else pillMod
                    }
                    .graphicsLayer {
                        translationX = offsetXAnimatable.value
                        scaleX = pressScale
                        scaleY = pressScale
                        compositingStrategy = CompositingStrategy.Auto
                    }
                    .clip(miniPlayerShape)
                    .then(
                        run {
                            val activeWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
                            val washIntensity = pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current
                            val isDarkMini = androidx.core.graphics.ColorUtils.calculateLuminance(
                                MaterialTheme.colorScheme.surface.let {
                                    android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
                                },
                            ) < 0.5
                            val miniBaseColor = if (isDarkMini) Color.Black else containerFillColor
                            if (activeWash != null && !isDynamicBackground) {
                                Modifier.background(
                                    brush = activeWash.chromeWashBrush(
                                        baseColor = miniBaseColor,
                                        isDark = isDarkMini,
                                        intensity = washIntensity,
                                    ),
                                )
                            } else {
                                Modifier.background(color = containerFillColor)
                            }
                        }
                    )
                    .border(
                        width = containerBorderWidth,
                        color = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
                            ?.primary?.copy(alpha = (pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current * 1.3f).coerceIn(0.18f, 0.44f))
                            ?: containerBorderColor,
                        shape = miniPlayerShape,
                    )
            ) {
                if (isDynamicBackground) {
                    MiniPlayerBackgroundLayer(
                        style = miniPlayerBackground,
                        mediaMetadata = mediaMetadata,
                        gradientColors = gradientColors,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = androidx.compose.ui.unit.lerp(
                                if (playerStyle == PlayerStyle.DEFAULT) 18.dp else 8.dp,
                                10.dp,
                                clampedCollapse,
                            ),
                            end = androidx.compose.ui.unit.lerp(8.dp, 4.dp, clampedCollapse),
                            top = 8.dp,
                            bottom = 8.dp,
                        ),
                ) {

                NewMiniPlayerThumbnail(
                    progressState = progressState,
                    mediaMetadata = mediaMetadata,
                    primaryColor = primaryColor,
                    outlineColor = outlineColor,
                    playerStyle = playerStyle,
                )

                Spacer(
                    modifier = Modifier.width(
                        androidx.compose.ui.unit.lerp(
                            if (playerStyle == PlayerStyle.DEFAULT) 12.dp else 16.dp,
                            8.dp,
                            clampedCollapse,
                        )
                    )
                )

                NewMiniPlayerSongInfo(
                    mediaMetadata = mediaMetadata,
                    onSurfaceColor = onSurfaceColor,
                    errorColor = errorColor,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(4.dp))

                if (isCasting) {
                    Icon(
                        painter = painterResource(R.drawable.cast_connected),
                        contentDescription = "Casting",
                        tint = primaryColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }

                MiniPlayerControls(
                    playerConnection = playerConnection,
                    playbackState = playbackState,
                    isCasting = isCasting,
                    castHandler = castHandler,
                    canSkipPrevious = canSkipPrevious,
                    canSkipNext = canSkipNext,
                    onSurfaceColor = onSurfaceColor,
                    primaryColor = primaryColor,
                    onPrimaryColor = onPrimaryColor,
                    playerStyle = playerStyle,
                    collapseFraction = clampedCollapse,
                )
            }
        }
        }
    }

    if (showAudioDeviceBottomSheet) {
        AudioDeviceBottomSheet(onDismiss = { showAudioDeviceBottomSheet = false })
    }
}

@Composable
private fun NewMiniPlayerThumbnail(
    progressState: ProgressState,
    mediaMetadata: MediaMetadata?,
    primaryColor: Color,
    outlineColor: Color,
    playerStyle: PlayerStyle,
) {
    val trackColor = outlineColor.copy(alpha = 0.2f)
    val dotColor = if (MaterialTheme.nothing.isDark) Color.White else Color.Black
    val strokeWidth = 3.dp
    val isDefaultStyle = playerStyle == PlayerStyle.DEFAULT
    val enableMusicVideo by rememberPreference(EnableMusicVideoKey, false)
    val dataSaver by rememberPreference(DataSaverEnabledKey, false)
    val enableCanvasPref by rememberPreference(MotionArtEnabledKey, false)
    val canvasSource by rememberEnumPreference(MotionArtSourceKey, defaultValue = MotionArtSource.AUTO)
    val artworkMorphEnabled by rememberPreference(ArtworkMorphEnabledKey, defaultValue = false)
    val miniRenderTier by RenderQualityController.tier.collectAsState()
    val manualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
    val manualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
    val mediaId = mediaMetadata?.id
    val videoMode = !dataSaver &&
        mediaId != null &&
        !mediaId.isLocalMediaId() &&
        mediaId !in manualAudioIds &&
        (enableMusicVideo || mediaId in manualVideoIds)
    val artShape = if (videoMode || isDefaultStyle) RoundedCornerShape(10.dp) else CircleShape
    val artworkDock = LocalPlayerArtworkDock.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .then(
                if (videoMode) Modifier.size(width = 68.dp, height = 38.dp)
                else Modifier.size(if (isDefaultStyle) 40.dp else 48.dp)
            )
            .then(
                if (videoMode || isDefaultStyle) {
                    Modifier
                } else {
                    Modifier.drawWithContent {
                        drawContent()

                        val progress = progressState.progress
                        val stroke = Stroke(width = strokeWidth.toPx(), cap = StrokeCap.Round)
                        val startAngle = -90f
                        val sweepAngle = 360f * progress
                        val diameter = size.minDimension
                        val topLeft = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)

                        drawArc(
                            color = trackColor,
                            startAngle = 0f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = stroke
                        )

                        drawArc(
                            color = primaryColor,
                            startAngle = startAngle,
                            sweepAngle = sweepAngle,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = stroke
                        )

                        val endAngleRad = Math.toRadians((startAngle + sweepAngle).toDouble())
                        val radius = diameter / 2f
                        val cx = topLeft.x + radius
                        val cy = topLeft.y + radius
                        val dotCenter = Offset(
                            x = cx + (radius * kotlin.math.cos(endAngleRad)).toFloat(),
                            y = cy + (radius * kotlin.math.sin(endAngleRad)).toFloat(),
                        )
                        drawCircle(
                            color = dotColor,
                            radius = strokeWidth.toPx() * 1.15f,
                            center = dotCenter,
                        )
                    }
                }
            )
    ) {

        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .then(
                    if (videoMode) Modifier.size(width = 68.dp, height = 38.dp)
                    else Modifier.size(40.dp)
                )
                    .playerArtworkDockSource(
                        dock = artworkDock,
                        circular = !isDefaultStyle && !videoMode,
                    )
                .clip(artShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .then(
                    if (videoMode || isDefaultStyle) Modifier
                    else Modifier.border(
                        width = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.borderWidth else 1.dp,
                        color = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.border else outlineColor.copy(alpha = 0.3f),
                        shape = artShape,
                    )
                )
        ) {
            if (mediaMetadata != null) {
                var loadFailed by remember(mediaMetadata.id, mediaMetadata.thumbnailUrl) {
                    mutableStateOf(false)
                }
                val embeddedArtwork = rememberEmbeddedAudioArtwork(
                    audioUriString = if (mediaMetadata.id.startsWith("content://")) mediaMetadata.id else null,
                    enabled = mediaMetadata.thumbnailUrl.isNullOrBlank() || loadFailed,
                )
                if (!mediaMetadata.thumbnailUrl.isNullOrBlank() && !loadFailed) {
                    val artContext = LocalContext.current
                    // Pre-warm Full Player artwork (720px hero + 1200px album art) into RAM cache
                    // every time a NEW track appears in the MiniPlayer so the very first drag/expand is butter-smooth.
                    LaunchedEffect(mediaMetadata.thumbnailUrl) {
                        val rawUrl = mediaMetadata.thumbnailUrl.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
                        // Defer Full Player 720px/1200px pre-warm until after the MiniPlayer slide-in
                        // animation settles so JPEG decoding never competes for CPU/RAM during appear.
                        kotlinx.coroutines.delay(500L)
                        val loader = coil3.SingletonImageLoader.get(artContext)
                        loader.enqueue(
                            ImageRequest.Builder(artContext)
                                .data(rawUrl)
                                .size(720)
                                .crossfade(false)
                                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                                .build(),
                        )
                        loader.enqueue(
                            ImageRequest.Builder(artContext)
                                .data(rawUrl)
                                .size(1200)
                                .memoryCacheKeyExtra("chorus_player_art_px", "1200")
                                .crossfade(false)
                                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                                .build(),
                        )
                    }
                    val artRequest = remember(mediaMetadata.thumbnailUrl, artContext) {
                        val rawUrl = mediaMetadata.thumbnailUrl
                        val sizedUrl = rawUrl.resize(256, 256)
                        val memoryCache = coil3.SingletonImageLoader.get(artContext).memoryCache
                        val placeholderKey = memoryCache?.keys?.firstOrNull {
                            it.key == sizedUrl || it.key == rawUrl || (rawUrl.isNotBlank() && it.key.startsWith(rawUrl.substringBefore("=")))
                        }
                        ImageRequest.Builder(artContext)
                            .data(sizedUrl)
                            .size(256, 256)
                            .crossfade(false)
                            .apply {
                                if (placeholderKey != null) {
                                    placeholderMemoryCacheKey(placeholderKey)
                                }
                            }
                            .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                            .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                            .networkCachePolicy(coil3.request.CachePolicy.ENABLED)
                            .build()
                    }
                    val miniCanvas = if (!dataSaver && enableCanvasPref && !videoMode) {
                        val miniAlbumArtist = mediaMetadata.album?.id?.let {
                            pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
                                ?.album?.artists?.firstOrNull()?.name
                        }
                        rememberTrackMotionArt(
                            mediaId = mediaMetadata.id,
                            songTitle = mediaMetadata.title,
                            artistName = mediaMetadata.artists.joinToString(", ") { it.name },
                            albumName = mediaMetadata.album?.title,
                            canvasSource = canvasSource,
                            enabled = true,
                            albumArtistName = miniAlbumArtist,
                        )
                    } else {
                        null
                    }
                    var isMiniCanvasReady by remember(mediaMetadata.id, miniCanvas?.animated, miniCanvas?.videoUrl) {
                        mutableStateOf(false)
                    }
                    val miniStaticArtAlpha by animateFloatAsState(
                        targetValue = if (miniCanvas != null && isMiniCanvasReady) 0f else 1f,
                        animationSpec = tween(
                            durationMillis = if (ChorusMotion.isThermalSafe) 120 else 220,
                            easing = ChorusMotion.EaseGlide,
                        ),
                        label = "miniStaticArtAlpha",
                    )
                    AsyncImage(
                        model = artRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        onSuccess = { loadFailed = false },
                        onError = { loadFailed = true },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = miniStaticArtAlpha }
                            .clip(artShape)
                    )
                    var allowMiniCanvasMount by remember(mediaMetadata.id) { mutableStateOf(false) }
                    val miniIsPlaying = LocalPlayerConnection.current?.isPlaying?.collectAsState()?.value ?: false
                    LaunchedEffect(mediaMetadata.id, miniCanvas != null, miniIsPlaying) {
                        if (miniCanvas != null && miniIsPlaying) {
                            // Wait until MiniPlayer slide/settle finishes before allocating a MediaCodec decoder,
                            // avoiding churn and dead-thread errors during rapid Play/Dismiss or track skipping.
                            kotlinx.coroutines.delay(650L)
                            allowMiniCanvasMount = true
                        } else if (miniCanvas == null) {
                            allowMiniCanvasMount = false
                        }
                    }
                    if (miniCanvas != null && allowMiniCanvasMount) {
                        MotionArtPlayer(
                            primaryUrl = miniCanvas.animated,
                            fallbackUrl = miniCanvas.videoUrl,
                            isPlaying = miniIsPlaying,
                            surfaceTag = "miniplayer",
                            onReadyChanged = { isMiniCanvasReady = it },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(artShape),
                        )
                    }
                    if (artworkMorphEnabled && !videoMode && miniCanvas == null) {
                        ArtworkMorphHost(
                            contentKey = mediaMetadata.id,
                            artworkUrl = mediaMetadata.thumbnailUrl.resize(512, 512),
                            enabled = true,
                            tier = miniRenderTier,
                            crossfadeMillis = 450,
                            aberration = if (MaterialTheme.isNothingTheme) 0f else 0.25f,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { alpha = miniStaticArtAlpha }
                                .clip(artShape),
                        )
                    }
                } else if (embeddedArtwork != null) {
                    Image(
                        bitmap = embeddedArtwork,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(artShape)
                    )
                } else {
                    OfflineArtworkPlaceholder(
                        shape = artShape,
                        iconRes = R.drawable.music_note,
                        iconSize = 18.dp,
                    )
                }
            }
        }
    }
}

@Composable
private fun NewMiniPlayerSongInfo(
    mediaMetadata: MediaMetadata?,
    onSurfaceColor: Color,
    errorColor: Color,
    modifier: Modifier = Modifier
) {
    val playerConnection = LocalPlayerConnection.current
    val error by playerConnection?.error?.collectAsState() ?: remember { mutableStateOf(null) }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center
    ) {
        mediaMetadata?.let { metadata ->
            val currentSong by playerConnection?.currentSong?.collectAsState(initial = null)
                ?: remember { mutableStateOf(null) }
            val exoArtistFallback = playerConnection?.player?.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
            val artistDisplay = remember(metadata.artists, currentSong?.artists, exoArtistFallback) {
                val fromMeta = metadata.artists.filter { it.name.isNotBlank() }.joinToString { it.name }
                when {
                    fromMeta.isNotBlank() -> fromMeta
                    exoArtistFallback.isNotBlank() -> exoArtistFallback
                    else -> currentSong?.artists.orEmpty().filter { it.name.isNotBlank() }.joinToString { it.name }
                }
            }
            Text(
                text = metadata.title,
                style = MaterialTheme.typography.titleMedium,
                color = onSurfaceColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.basicMarquee(iterations = 2, initialDelayMillis = 2000, velocity = 30.dp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (metadata.explicit) MIcon.Explicit()
                if (artistDisplay.isNotBlank()) {
                    Text(
                        text = artistDisplay,
                        color = onSurfaceColor.copy(alpha = 0.7f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .basicMarquee(iterations = 2, initialDelayMillis = 2000, velocity = 30.dp),
                    )
                }
            }

            AnimatedVisibility(visible = error != null, enter = fadeIn(), exit = fadeOut()) {
                Text(
                    text = stringResource(R.string.error_playing),
                    color = errorColor,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun FavoriteButton(
    songId: String,
    onSurfaceColor: Color,
    errorColor: Color,
    outlineColor: Color
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val librarySong by database.song(songId).collectAsState(initial = null)
    val isLiked = librarySong?.song?.liked == true

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .border(
                width = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.borderWidth else 1.dp,
                color = when {
                    isLiked -> errorColor.copy(alpha = 0.5f)
                    MaterialTheme.isNothingTheme -> MaterialTheme.nothing.border
                    else -> outlineColor.copy(alpha = 0.3f)
                },
                shape = CircleShape
            )
            .background(
                color = if (isLiked) errorColor.copy(alpha = 0.1f) else Color.Transparent,
                shape = CircleShape
            )
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
            ) { playerConnection.service.toggleLike() }
    ) {
        pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
            liked = isLiked,
            iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
            iconSize = 20.dp,
            unlikedTint = onSurfaceColor.copy(alpha = 0.7f),
        )
    }
}

@Composable
private fun MiniPlayerControls(
    playerConnection: PlayerConnection,
    playbackState: Int,
    isCasting: Boolean,
    castHandler: CastConnectionHandler?,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    onSurfaceColor: Color,
    primaryColor: Color,
    onPrimaryColor: Color,
    playerStyle: PlayerStyle,
    collapseFraction: Float = 0f,
) {
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }
    val effectiveIsPlaying = if (isCasting) castIsPlaying else isPlaying
    val isMuted by playerConnection.isMuted.collectAsState()

    val secondaryChromeTint = onSurfaceColor
    val sideControlsFactor = (1f - collapseFraction.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    Row(verticalAlignment = Alignment.CenterVertically) {
        if (sideControlsFactor > 0.02f) {
            IconButton(
                enabled = canSkipPrevious && sideControlsFactor > 0.5f,
                onClick = { playerConnection.player.seekToPreviousMediaItem() },
                modifier = Modifier
                    .size(width = 32.dp * sideControlsFactor, height = 32.dp)
                    .graphicsLayer {
                        alpha = sideControlsFactor
                        scaleX = 0.7f + 0.3f * sideControlsFactor
                        scaleY = 0.7f + 0.3f * sideControlsFactor
                    }
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_previous),
                    contentDescription = null,
                    tint = secondaryChromeTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(12.dp * sideControlsFactor))
        }

        val cookieIndent by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (effectiveIsPlaying) 0.08f else 0f,
            animationSpec = androidx.compose.animation.core.tween(
                durationMillis = 300,
                easing = androidx.compose.animation.core.LinearEasing
            ),
            label = "cookieIndent",
        )

        val playPauseAction: () -> Unit = {
            if (isCasting) {
                if (castIsPlaying) castHandler?.pause() else castHandler?.play()
            } else if (playbackState == Player.STATE_ENDED) {
                playerConnection.player.seekTo(0, 0)
                playerConnection.player.playWhenReady = true
            } else {
                playerConnection.togglePlayPause()
            }
        }

        if (playerStyle == PlayerStyle.DEFAULT) {
            val morphPhase = remember { Animatable(if (effectiveIsPlaying) 1f else 0f, visibilityThreshold = 0.0001f) }
            androidx.compose.runtime.LaunchedEffect(effectiveIsPlaying) {
                morphPhase.animateTo(
                    targetValue = if (effectiveIsPlaying) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.68f,
                        stiffness = 170f,
                        visibilityThreshold = 0.0001f
                    )
                )
            }
            val interactionSource = remember { MutableInteractionSource() }
            val isPressed by interactionSource.collectIsPressedAsState()
            val pressScale by androidx.compose.animation.core.animateFloatAsState(
                targetValue = if (isPressed) 0.90f else 1f,
                animationSpec = tween(durationMillis = 100),
                label = "miniDefaultPlayPausePress"
            )
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        scaleX = pressScale
                        scaleY = pressScale
                    }
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = playPauseAction
                    )
            ) {
                if (playbackState == Player.STATE_BUFFERING && effectiveIsPlaying) {
                    androidx.compose.material3.CircularProgressIndicator(
                        color = onSurfaceColor,
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    val p = morphPhase.value.coerceIn(0f, 1f)
                    for (isPauseIcon in listOf(false, true)) {
                        val w = if (isPauseIcon) p else 1f - p
                        val smoothAlpha = w * w * (3f - 2f * w)
                        val iconScale = w.coerceIn(0.35f, 1.08f)
                        if (smoothAlpha > 0.01f) {
                            Icon(
                                painter = painterResource(
                                    if (isPauseIcon) R.drawable.pause else R.drawable.play
                                ),
                                contentDescription = null,
                                tint = onSurfaceColor,
                                modifier = Modifier
                                    .size(26.dp)
                                    .graphicsLayer {
                                        alpha = smoothAlpha
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    }
                            )
                        }
                    }
                }
            }
        } else {
        val rotationState = if (effectiveIsPlaying) {
            val infiniteTransition = androidx.compose.animation.core.rememberInfiniteTransition(label = "rotation")
            infiniteTransition.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = androidx.compose.animation.core.infiniteRepeatable(
                    animation = androidx.compose.animation.core.tween(
                        8000,
                        easing = androidx.compose.animation.core.LinearEasing
                    ),
                    repeatMode = androidx.compose.animation.core.RepeatMode.Restart
                ),
                label = "rotation"
            )
        } else {
            null
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(onClick = playPauseAction)
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        rotationZ = rotationState?.value ?: 0f
                        clip = true
                        shape = PolygonCookieShape(sides = 9, indent = cookieIndent)
                    }
                    .background(primaryColor)
            )

            if (playbackState == Player.STATE_BUFFERING && effectiveIsPlaying) {
                androidx.compose.material3.CircularProgressIndicator(
                    color = onPrimaryColor,
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.dp
                )
            } else {
                Icon(
                    painter = painterResource(
                        when {
                            playbackState == Player.STATE_ENDED -> R.drawable.replay
                            effectiveIsPlaying -> R.drawable.pause
                            else -> R.drawable.play
                        }
                    ),
                    contentDescription = null,
                    tint = onPrimaryColor,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        }

        if (sideControlsFactor > 0.02f) {
            Spacer(modifier = Modifier.width(12.dp * sideControlsFactor))

            IconButton(
                enabled = canSkipNext && sideControlsFactor > 0.5f,
                onClick = { playerConnection.player.seekToNext() },
                modifier = Modifier
                    .size(width = 32.dp * sideControlsFactor, height = 32.dp)
                    .graphicsLayer {
                        alpha = sideControlsFactor
                        scaleX = 0.7f + 0.3f * sideControlsFactor
                        scaleY = 0.7f + 0.3f * sideControlsFactor
                    }
            ) {
                Icon(
                    painter = painterResource(R.drawable.skip_next),
                    contentDescription = null,
                    tint = onSurfaceColor,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@Composable
private fun MiniPlayerColorExtractor(
    mediaMetadata: MediaMetadata?,
    miniPlayerBackground: PlayerBackgroundStyle,
    onGradientColorsChange: (List<Color>) -> Unit
) {
    val context = LocalContext.current
    val fallbackColor = MaterialTheme.colorScheme.surface

    LaunchedEffect(mediaMetadata?.id, miniPlayerBackground) {
        if (miniPlayerBackground == PlayerBackgroundStyle.GRADIENT || miniPlayerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
            val url = mediaMetadata?.thumbnailUrl
            if (url != null) {
                val palette = AlbumThemeRepository.getCached(url)
                    ?: AlbumThemeRepository.getPalette(context, url)
                val extractedColors = if (miniPlayerBackground == PlayerBackgroundStyle.GLOW_ANIMATED) {
                    palette.toAmbientColors(fallbackColor)
                } else {
                    palette.toGradientColors(fallbackColor)
                }
                onGradientColorsChange(extractedColors)
            }
        } else {
            onGradientColorsChange(emptyList())
        }
    }
}

@Composable
private fun MiniPlayerBackgroundLayer(
    style: PlayerBackgroundStyle,
    mediaMetadata: MediaMetadata?,
    gradientColors: List<Color>
) {
    if (MaterialTheme.isNothingTheme) return
    val context = LocalContext.current

    when (style) {
        PlayerBackgroundStyle.BLUR -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(mediaMetadata?.thumbnailUrl)
                        .size(128, 128)
                        .allowHardware(false)
                        .build(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Auto }
                        .blur(30.dp)
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.45f))
                )
            }
        }

        PlayerBackgroundStyle.GRADIENT -> {
            if (gradientColors.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Brush.verticalGradient(gradientColors))
                        .background(Color.Black.copy(alpha = 0.2f))
                )
            }
        }

        PlayerBackgroundStyle.GLOW_ANIMATED -> {
            if (gradientColors.isNotEmpty()) {
                val infiniteTransition = rememberInfiniteTransition(label = "GlowAnimation")
                val progress = infiniteTransition.animateFloat(
                    initialValue = 0f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(20000, easing = LinearEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "glowProgress"
                )

                val colors = gradientColors
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawBehind {
                            val p = progress.value
                            val width = size.width
                            val height = size.height

                            fun rotatedColorAt(index: Int): Color {
                                val size = colors.size
                                val idx = index.toFloat() + p * size
                                val a = kotlin.math.floor(idx).toInt() % size
                                val b = (a + 1) % size
                                val frac = idx - kotlin.math.floor(idx)
                                return lerp(colors[a], colors[b], frac)
                            }

                            fun oscillate(min: Float, max: Float, phase: Float): Float {
                                val v = kotlin.math.sin(2f * kotlin.math.PI.toFloat() * (p + phase))
                                return min + (max - min) * ((v + 1f) * 0.5f)
                            }

                            val c1 = rotatedColorAt(0)
                            val c2 = rotatedColorAt(1)

                            val o1x = oscillate(0.0f, 1.0f, 0.0f)
                            val o1y = oscillate(0.0f, 0.5f, 0.1f)
                            val o2x = oscillate(1.0f, 0.0f, 0.2f)
                            val o2y = oscillate(0.5f, 1.0f, 0.3f)

                            val b1 = Brush.radialGradient(
                                colors = listOf(c1.copy(alpha = 0.8f), Color.Transparent),
                                center = Offset(width * o1x, height * o1y),
                                radius = width * 1.2f
                            )
                            val b2 = Brush.radialGradient(
                                colors = listOf(c2.copy(alpha = 0.7f), Color.Transparent),
                                center = Offset(width * o2x, height * o2y),
                                radius = width * 1.0f
                            )

                            drawRect(Color(0xFF050505))
                            drawRect(b1)
                            drawRect(b2)
                        }
                )
            }
        }

        else -> {}
    }
}
