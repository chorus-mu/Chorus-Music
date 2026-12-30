@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.delay
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference

private const val VIDEO_CONTROLS_IDLE_MS = 3_500L

@Composable
internal fun VideoCornerControls(
    fullscreen: Boolean,
    onToggleFullscreen: () -> Unit,
    onOpenQuality: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val quality by MusicVideoEngine.quality.collectAsState()
    val selectedHeight = if (quality.held == null || quality.held !in quality.heights) {
        quality.activeHeight
    } else {
        quality.held
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (quality.heights.size >= 2) {
            val label = selectedHeight?.let(::videoQualityLabel) ?: "Auto"
            Box(
                modifier = Modifier
                    .height(30.dp)
                    .widthIn(min = 44.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color.Black.copy(alpha = 0.44f))
                    .clickable(onClick = onOpenQuality)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedContent(
                    targetState = label,
                    transitionSpec = {
                        val ms = if (ChorusMotion.isThermalSafe) 120 else 220
                        fadeIn(tween(ms, easing = ChorusMotion.EaseGlide)) togetherWith
                            fadeOut(tween(ms, easing = ChorusMotion.EaseGlide))
                    },
                    label = "videoQualityLabel",
                ) { text ->
                    Text(
                        text = text,
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.4.sp,
                        maxLines = 1,
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.44f))
                .clickable(onClick = onToggleFullscreen),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (fullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun VideoQualitySheet(
    onDismiss: () -> Unit,
) {
    val quality by MusicVideoEngine.quality.collectAsState()
    val sheetState = pushkar.chorus.music.ui.component.rememberExpandedSheetState()
    val selected = if (quality.held == null || quality.held !in quality.heights) {
        quality.activeHeight
    } else {
        quality.held
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Video Quality",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 4.dp)
            )
            VideoQualityRow(
                title = "Auto",
                detail = if (quality.held == null) selected?.let(::videoQualityLabel) else null,
                selected = quality.held == null,
                onClick = {
                    MusicVideoEngine.setQuality(null)
                    onDismiss()
                }
            )
            quality.heights.forEach { height ->
                VideoQualityRow(
                    title = videoQualityLabel(height),
                    detail = "${height}p",
                    selected = quality.held != null && selected == height,
                    onClick = {
                        MusicVideoEngine.setQuality(height)
                        onDismiss()
                    }
                )
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun VideoQualityRow(
    title: String,
    detail: String?,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.weight(1f)
            )
            if (detail != null) {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(end = 10.dp)
                )
            }
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FullscreenVideoPlayer(
    videoId: String,
    title: String,
    artist: String,
    isPlaying: Boolean,
    isBuffering: Boolean = false,
    canSkipPrevious: Boolean = true,
    canSkipNext: Boolean = true,
    positionMs: Long,
    durationMs: Long,
    onTogglePlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onExitFullscreen: () -> Unit,
    onOpenQuality: () -> Unit,
    modifier: Modifier = Modifier,
    manageOrientation: Boolean = true,
    subtitleLines: List<VideoSubtitleLine> = emptyList(),
    isLiked: Boolean = false,
    onToggleLike: (() -> Unit)? = null,
    onShare: (() -> Unit)? = null,
    isShuffled: Boolean = false,
    onToggleShuffle: (() -> Unit)? = null,
    repeatMode: Int = 0,
    onCycleRepeat: (() -> Unit)? = null,
    onOpenQueue: (() -> Unit)? = null,
    onOpenLyrics: (() -> Unit)? = null,
    onSwitchToAudio: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val videoAspect by MusicVideoEngine.aspect.collectAsState()
    val subtitlesEnabled by MusicVideoEngine.subtitlesEnabled.collectAsState()
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, true)

    var controlsShown by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    var scrubbingPositionMs by remember { mutableStateOf<Long?>(null) }
    var subtitleOffset by remember { mutableStateOf(IntOffset.Zero) }

    BackHandler(onBack = onExitFullscreen)

    androidx.compose.runtime.DisposableEffect(manageOrientation, videoAspect >= 1f) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>()
            .firstOrNull()
        val prevOrientation = activity?.requestedOrientation
        if (manageOrientation && activity != null && (videoAspect <= 0f || videoAspect >= 1f)) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        val window = activity?.window
        val insetsController = window?.let { WindowInsetsControllerCompat(it, it.decorView) }
        insetsController?.apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        onDispose {
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            if (manageOrientation && activity != null) {
                activity.requestedOrientation = prevOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    LaunchedEffect(controlsShown, isPlaying, touches, scrubbingPositionMs) {
        if (controlsShown && isPlaying && scrubbingPositionMs == null) {
            delay(VIDEO_CONTROLS_IDLE_MS)
            controlsShown = false
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) { controlsShown = !controlsShown }
    ) {
        MusicVideoSurface(
            videoId = videoId,
            priority = 2,
            modifier = Modifier.fillMaxSize(),
        )

        if (subtitlesEnabled && subtitleLines.isNotEmpty()) {
            val subtitleBottomPadding by animateDpAsState(
                targetValue = if (controlsShown) 96.dp else 32.dp,
                animationSpec = ChorusMotion.SheetSpring,
                label = "videoSubtitleBottomPadding",
            )
            VideoSubtitleOverlay(
                lines = subtitleLines,
                positionMs = scrubbingPositionMs ?: positionMs,
                offset = subtitleOffset,
                onOffsetChange = { subtitleOffset = it },
                bottomPadding = subtitleBottomPadding,
            )
        }

        AnimatedVisibility(
            visible = controlsShown,
            enter = fadeIn(tween(if (ChorusMotion.isThermalSafe) 120 else 200, easing = ChorusMotion.EaseGlide)),
            exit = fadeOut(tween(if (ChorusMotion.isThermalSafe) 160 else 300, easing = ChorusMotion.EaseGlide)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.65f),
                            0.30f to Color.Transparent,
                            0.55f to Color.Transparent,
                            1f to Color.Black.copy(alpha = 0.80f),
                        )
                    )
                    .pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                touches++
                            }
                        }
                    }
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(horizontal = 24.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = artist,
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (onToggleLike != null) {
                            IconButton(onClick = onToggleLike, modifier = Modifier.size(36.dp)) {
                                pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                    liked = isLiked,
                                    iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                                    iconSize = 20.dp,
                                    unlikedTint = Color.White,
                                )
                            }
                        }
                        if (onShare != null) {
                            IconButton(onClick = onShare, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (onSwitchToAudio != null) {
                            IconButton(onClick = onSwitchToAudio, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = { MusicVideoEngine.toggleSubtitles() },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = if (subtitlesEnabled) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionOff,
                                contentDescription = null,
                                tint = if (subtitlesEnabled) MaterialTheme.colorScheme.primary else Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        if (onOpenLyrics != null) {
                            IconButton(onClick = onOpenLyrics, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Lyrics,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (onOpenQueue != null) {
                            IconButton(onClick = onOpenQueue, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (onToggleShuffle != null) {
                            IconButton(onClick = onToggleShuffle, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = Icons.Rounded.Shuffle,
                                    contentDescription = null,
                                    tint = if (isShuffled) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                        if (onCycleRepeat != null) {
                            IconButton(onClick = onCycleRepeat, modifier = Modifier.size(36.dp)) {
                                Icon(
                                    imageVector = if (repeatMode == 1) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                    contentDescription = null,
                                    tint = if (repeatMode != 0) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    VideoCornerControls(
                        fullscreen = true,
                        onToggleFullscreen = onExitFullscreen,
                        onOpenQuality = onOpenQuality,
                    )
                }

                val backInteractionSource = remember { MutableInteractionSource() }
                val playPauseInteractionSource = remember { MutableInteractionSource() }
                val nextInteractionSource = remember { MutableInteractionSource() }
                val isBackPressed by backInteractionSource.collectIsPressedAsState()
                val isNextPressed by nextInteractionSource.collectIsPressedAsState()
                val backButtonScale by animateFloatAsState(
                    targetValue = if (isBackPressed) 0.85f else 1f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "videoBackScale"
                )
                val nextButtonScale by animateFloatAsState(
                    targetValue = if (isNextPressed) 0.85f else 1f,
                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
                    label = "videoNextScale"
                )

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = onPrevious,
                        enabled = canSkipPrevious,
                        interactionSource = backInteractionSource,
                        modifier = Modifier
                            .size(64.dp)
                            .graphicsLayer { scaleX = backButtonScale; scaleY = backButtonScale }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_previous),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = if (canSkipPrevious) 1f else 0.4f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                    DefaultPlayPauseButton(
                        effectiveIsPlaying = isPlaying,
                        isBuffering = isBuffering,
                        interactionSource = playPauseInteractionSource,
                        onClick = onTogglePlayPause,
                    )
                    IconButton(
                        onClick = onNext,
                        enabled = canSkipNext,
                        interactionSource = nextInteractionSource,
                        modifier = Modifier
                            .size(64.dp)
                            .graphicsLayer { scaleX = nextButtonScale; scaleY = nextButtonScale }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.skip_next),
                            contentDescription = null,
                            tint = Color.White.copy(alpha = if (canSkipNext) 1f else 0.4f),
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                ) {
                    val safeDuration = durationMs.coerceAtLeast(1L).toFloat()
                    val displayPositionMs = (scrubbingPositionMs ?: positionMs).coerceIn(0L, durationMs.coerceAtLeast(1L))
                    val seekValue = displayPositionMs.toFloat()
                    val seekRange = 0f..safeDuration
                    val seekColors = PlayerSliderColors.getSliderColors(
                        activeColor = Color.White,
                        playerBackground = PlayerBackgroundStyle.DEFAULT,
                        useDarkTheme = true,
                    )
                    val onSeekChange: (Float) -> Unit = { scrubbingPositionMs = it.toLong() }
                    val onSeekFinished: () -> Unit = {
                        scrubbingPositionMs?.let(onSeek)
                        scrubbingPositionMs = null
                    }

                    if (MaterialTheme.isNothingTheme) {
                        NothingDottedSeekbar(
                            value = seekValue,
                            valueRange = seekRange,
                            onValueChange = onSeekChange,
                            onValueChangeFinished = onSeekFinished,
                            activeColor = Color.White,
                            inactiveColor = Color.White.copy(alpha = 0.35f),
                            thumbColor = pushkar.chorus.music.ui.theme.NothingRed,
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
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                thumb = {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(Color.White, CircleShape)
                                    )
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                ),
                                track = { sliderState ->
                                    PlayerSliderTrack(
                                        sliderState = sliderState,
                                        trackHeight = 10.dp,
                                        colors = seekColors
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            )
                        }

                        SliderStyle.WAVY -> {
                            if (squigglySlider) {
                                SquigglySlider(
                                    value = seekValue,
                                    valueRange = seekRange,
                                    onValueChange = onSeekChange,
                                    onValueChangeFinished = onSeekFinished,
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = seekColors,
                                    isPlaying = isPlaying,
                                )
                            } else {
                                WavySlider(
                                    value = seekValue,
                                    valueRange = seekRange,
                                    onValueChange = onSeekChange,
                                    onValueChangeFinished = onSeekFinished,
                                    colors = seekColors,
                                    modifier = Modifier.fillMaxWidth(),
                                    isPlaying = isPlaying,
                                )
                            }
                        }

                        SliderStyle.SLIM -> {
                            val trackInteractionSource = remember { MutableInteractionSource() }
                            val isTrackDragged by trackInteractionSource.collectIsDraggedAsState()
                            val isTrackPressed by trackInteractionSource.collectIsPressedAsState()
                            val trackHeight by animateDpAsState(
                                targetValue = if (isTrackDragged || isTrackPressed) 10.dp else 6.dp,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "videoTrackHeight"
                            )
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
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                interactionSource = trackInteractionSource,
                                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                                colors = SliderDefaults.colors(
                                    thumbColor = Color.White,
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                                ),
                                track = { sliderState ->
                                    PlayerSliderTrack(
                                        sliderState = sliderState,
                                        trackHeight = trackHeight,
                                        colors = seekColors
                                    )
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        SliderStyle.CAPSULE -> {
                            CapsuleSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        SliderStyle.WAVEFORM -> {
                            WaveformSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        SliderStyle.DOT_MATRIX -> {
                            DotMatrixSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }

                        SliderStyle.MINIMAL -> {
                            MinimalSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = makeTimeString(displayPositionMs.coerceAtLeast(0L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                        Text(
                            text = makeTimeString(durationMs.coerceAtLeast(0L)),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }
    }
}
