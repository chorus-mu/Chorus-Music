package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

private fun Modifier.seekGestureModifier(
    enabled: Boolean,
    valueRange: ClosedFloatingPointRange<Float>,
    onDragStartFraction: (Float) -> Unit,
    onDragFraction: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onTapFraction: (Float) -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val currentOnDragStart by rememberUpdatedState(onDragStartFraction)
    val currentOnDrag by rememberUpdatedState(onDragFraction)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnTap by rememberUpdatedState(onTapFraction)
    this
        .pointerInput(valueRange) {
            detectTapGestures { offset ->
                val fraction = if (size.width > 0) (offset.x / size.width).coerceIn(0f, 1f) else 0f
                currentOnTap(fraction)
            }
        }
        .pointerInput(valueRange) {
            detectHorizontalDragGestures(
                onDragStart = { offset ->
                    val fraction = if (size.width > 0) (offset.x / size.width).coerceIn(0f, 1f) else 0f
                    currentOnDragStart(fraction)
                },
                onDragEnd = { currentOnDragEnd() },
                onDragCancel = { currentOnDragEnd() },
                onHorizontalDrag = { change, _ ->
                    change.consume()
                    val fraction = if (size.width > 0) (change.position.x / size.width).coerceIn(0f, 1f) else 0f
                    currentOnDrag(fraction)
                },
            )
        }
}

private fun fractionToValue(fraction: Float, range: ClosedFloatingPointRange<Float>): Float =
    range.start + fraction.coerceIn(0f, 1f) * (range.endInclusive - range.start)

private fun valueToFraction(value: Float, range: ClosedFloatingPointRange<Float>): Float {
    val span = range.endInclusive - range.start
    return if (span <= 0f) 0f else ((value - range.start) / span).coerceIn(0f, 1f)
}

/**
 * Apple Music / Glassmorphism-inspired translucent capsule seekbar that expands slightly on touch.
 */
@Composable
fun CapsuleSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    enabled: Boolean = true,
    containerHeight: Dp = 36.dp,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(valueToFraction(value, valueRange)) }
    val displayFraction = if (isDragging) dragFraction else valueToFraction(value, valueRange)

    val pillHeight by animateDpAsState(
        targetValue = if (isDragging) 18.dp else 13.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "capsuleHeight",
    )

    val activeColor = colors.activeTrackColor
    val inactiveColor = colors.inactiveTrackColor

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .seekGestureModifier(
                enabled = enabled,
                valueRange = valueRange,
                onDragStartFraction = { f ->
                    isDragging = true
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragFraction = { f ->
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragEnd = {
                    isDragging = false
                    onValueChangeFinished?.invoke()
                },
                onTapFraction = { f ->
                    onValueChange(fractionToValue(f, valueRange))
                    onValueChangeFinished?.invoke()
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = pillHeight.toPx()
            val top = (size.height - h) / 2f
            val radius = h / 2f

            // Outer translucent pill track
            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(radius, radius),
            )

            // Subtle glass rim
            drawRoundRect(
                color = activeColor.copy(alpha = 0.25f),
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(radius, radius),
                style = Stroke(width = 1.dp.toPx()),
            )

            // Inner glowing progress fill
            val fillWidth = (size.width * displayFraction).coerceAtLeast(if (displayFraction > 0f) h else 0f)
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(fillWidth.coerceAtMost(size.width), h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        }
    }
}

/**
 * SoundCloud-inspired vertical equalizer waveform seekbar.
 */
@Composable
fun WaveformSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    enabled: Boolean = true,
    barCount: Int = 38,
    containerHeight: Dp = 36.dp,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(valueToFraction(value, valueRange)) }
    val displayFraction = if (isDragging) dragFraction else valueToFraction(value, valueRange)

    val activeColor = colors.activeTrackColor
    val inactiveColor = colors.inactiveTrackColor

    val barHeights = remember(barCount) {
        FloatArray(barCount) { i ->
            val t = i.toFloat()
            val raw = 0.35f + 0.35f * abs(sin(t * 0.72f)) + 0.30f * abs(sin(t * 1.45f + 1.1f))
            raw.coerceIn(0.24f, 1.0f)
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .seekGestureModifier(
                enabled = enabled,
                valueRange = valueRange,
                onDragStartFraction = { f ->
                    isDragging = true
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragFraction = { f ->
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragEnd = {
                    isDragging = false
                    onValueChangeFinished?.invoke()
                },
                onTapFraction = { f ->
                    onValueChange(fractionToValue(f, valueRange))
                    onValueChangeFinished?.invoke()
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val totalBars = barHeights.size
            val slotWidth = size.width / totalBars
            val barWidth = (slotWidth * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
            val maxBarHeight = size.height * 0.72f
            val progressX = size.width * displayFraction

            for (i in 0 until totalBars) {
                val centerX = slotWidth * i + slotWidth / 2f
                val isPlayed = centerX <= progressX
                val isScrubBar = isDragging && abs(centerX - progressX) <= slotWidth * 0.6f
                val heightScale = if (isScrubBar) (barHeights[i] * 1.18f).coerceAtMost(1.0f) else barHeights[i]
                val barH = maxBarHeight * heightScale
                val top = (size.height - barH) / 2f
                val left = centerX - barWidth / 2f
                val radius = barWidth / 2f

                drawRoundRect(
                    color = if (isPlayed) activeColor else inactiveColor,
                    topLeft = Offset(left, top),
                    size = Size(barWidth, barH),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }
        }
    }
}

/**
 * Nothing OS-inspired segmented dot-matrix LED seekbar with a crisp circular dot thumb.
 */
@Composable
fun DotMatrixSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    enabled: Boolean = true,
    dotCount: Int = 24,
    containerHeight: Dp = 36.dp,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(valueToFraction(value, valueRange)) }
    val displayFraction = if (isDragging) dragFraction else valueToFraction(value, valueRange)

    val activeColor = colors.activeTrackColor
    val inactiveColor = colors.inactiveTrackColor
    val thumbColor = colors.thumbColor

    val thumbRadius by animateDpAsState(
        targetValue = if (isDragging) 9.dp else 7.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "dotMatrixThumb",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .seekGestureModifier(
                enabled = enabled,
                valueRange = valueRange,
                onDragStartFraction = { f ->
                    isDragging = true
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragFraction = { f ->
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragEnd = {
                    isDragging = false
                    onValueChangeFinished?.invoke()
                },
                onTapFraction = { f ->
                    onValueChange(fractionToValue(f, valueRange))
                    onValueChangeFinished?.invoke()
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val paddingX = thumbRadius.toPx()
            val usableWidth = (size.width - paddingX * 2).coerceAtLeast(1f)
            val progressX = paddingX + usableWidth * displayFraction
            val dotRadius = 2.4.dp.toPx()

            for (i in 0 until dotCount) {
                val frac = if (dotCount <= 1) 0f else i.toFloat() / (dotCount - 1)
                val cx = paddingX + usableWidth * frac
                drawCircle(
                    color = if (cx <= progressX) activeColor else inactiveColor,
                    radius = dotRadius,
                    center = Offset(cx, center.y),
                )
            }

            drawCircle(
                color = thumbColor,
                radius = thumbRadius.toPx(),
                center = Offset(progressX, center.y),
            )
        }
    }
}

/**
 * Spotify-inspired ultra-minimal thin track that thickens and reveals a circular dot on touch/drag.
 */
@Composable
fun MinimalSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
    enabled: Boolean = true,
    showThumbAlways: Boolean = false,
    containerHeight: Dp = 36.dp,
) {
    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(valueToFraction(value, valueRange)) }
    val displayFraction = if (isDragging) dragFraction else valueToFraction(value, valueRange)

    val trackThickness by animateDpAsState(
        targetValue = if (isDragging) 5.dp else 3.dp,
        animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium),
        label = "minimalTrackThickness",
    )
    val thumbScale by animateFloatAsState(
        targetValue = if (isDragging || showThumbAlways) 1f else 0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "minimalThumbScale",
    )

    val activeColor = colors.activeTrackColor
    val inactiveColor = colors.inactiveTrackColor
    val thumbColor = colors.thumbColor

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(containerHeight)
            .seekGestureModifier(
                enabled = enabled,
                valueRange = valueRange,
                onDragStartFraction = { f ->
                    isDragging = true
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragFraction = { f ->
                    dragFraction = f
                    onValueChange(fractionToValue(f, valueRange))
                },
                onDragEnd = {
                    isDragging = false
                    onValueChangeFinished?.invoke()
                },
                onTapFraction = { f ->
                    onValueChange(fractionToValue(f, valueRange))
                    onValueChangeFinished?.invoke()
                },
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val h = trackThickness.toPx()
            val top = (size.height - h) / 2f
            val radius = h / 2f
            val progressX = size.width * displayFraction

            drawRoundRect(
                color = inactiveColor,
                topLeft = Offset(0f, top),
                size = Size(size.width, h),
                cornerRadius = CornerRadius(radius, radius),
            )

            if (progressX > 0f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, top),
                    size = Size(progressX, h),
                    cornerRadius = CornerRadius(radius, radius),
                )
            }

            if (thumbScale > 0.02f) {
                val maxThumbR = 6.dp.toPx()
                drawCircle(
                    color = thumbColor,
                    radius = maxThumbR * thumbScale,
                    center = Offset(progressX.coerceIn(maxThumbR, (size.width - maxThumbR).coerceAtLeast(maxThumbR)), center.y),
                )
            }
        }
    }
}
