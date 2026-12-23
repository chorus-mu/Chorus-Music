package pushkar.chorus.music.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.nothing
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Hardware-style seekbar exclusive to Nothing OS:
 * solid elapsed line, Nothing Red thumb, and dotted remaining track (`─────────● · · · · ·`).
 * Never rendered when Nothing OS is turned off.
 */
@Composable
fun NothingDottedSeekbar(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    dotCount: Int = 46,
    trackHeight: Dp = 28.dp,
    lineStrokeWidth: Dp = 2.8.dp,
    dotRadius: Dp = 1.35.dp,
    restThumbRadius: Dp = 6.dp,
    dragThumbRadius: Dp = 8.dp,
    interactionSource: MutableInteractionSource? = null,
    activeColor: Color = MaterialTheme.nothing.textPrimary,
    inactiveColor: Color = MaterialTheme.nothing.textMuted,
    thumbColor: Color = NothingRed,
) {
    val rawSpan = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0f)
    val externalFraction =
        if (rawSpan > 0f) ((value - valueRange.start) / rawSpan).coerceIn(0f, 1f) else 0f

    var isDragging by remember { mutableStateOf(false) }
    var localFraction by remember { mutableFloatStateOf(externalFraction) }
    val displayFraction = if (isDragging) localFraction else externalFraction

    val thumbRadiusDp by animateDpAsState(
        targetValue = if (isDragging) dragThumbRadius else restThumbRadius,
        animationSpec = tween(durationMillis = 120),
        label = "nothingSeekbarThumb",
    )

    val coroutineScope = rememberCoroutineScope()
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val latestRange by rememberUpdatedState(valueRange)
    val latestSpan by rememberUpdatedState(rawSpan)
    val latestInteractionSource by rememberUpdatedState(interactionSource)

    fun fractionToValue(fraction: Float): Float {
        val clamped = fraction.coerceIn(0f, 1f)
        return latestRange.start + clamped * latestSpan
    }

    fun offsetToFraction(x: Float, widthPx: Float, padPx: Float): Float {
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        return ((x - padPx) / usable).coerceIn(0f, 1f)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight)
            .pointerInput(enabled, dragThumbRadius) {
                if (!enabled) return@pointerInput
                val padPx = dragThumbRadius.coerceAtLeast(6.dp).toPx()
                detectTapGestures(
                    onPress = { offset ->
                        val press = PressInteraction.Press(offset)
                        latestInteractionSource?.let { source ->
                            coroutineScope.launch { source.emit(press) }
                        }
                        val released = tryAwaitRelease()
                        latestInteractionSource?.let { source ->
                            coroutineScope.launch {
                                source.emit(
                                    if (released) PressInteraction.Release(press)
                                    else PressInteraction.Cancel(press),
                                )
                            }
                        }
                    },
                    onTap = { offset ->
                        val f = offsetToFraction(offset.x, size.width.toFloat(), padPx)
                        localFraction = f
                        latestOnValueChange(fractionToValue(f))
                        latestOnFinished?.invoke()
                    },
                )
            }
            .pointerInput(enabled, dragThumbRadius) {
                if (!enabled) return@pointerInput
                val padPx = dragThumbRadius.coerceAtLeast(6.dp).toPx()
                var activeDrag: DragInteraction.Start? = null
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        activeDrag = DragInteraction.Start().also { drag ->
                            latestInteractionSource?.let { source ->
                                coroutineScope.launch { source.emit(drag) }
                            }
                        }
                        val f = offsetToFraction(offset.x, size.width.toFloat(), padPx)
                        localFraction = f
                        latestOnValueChange(fractionToValue(f))
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val f = offsetToFraction(change.position.x, size.width.toFloat(), padPx)
                        localFraction = f
                        latestOnValueChange(fractionToValue(f))
                    },
                    onDragEnd = {
                        isDragging = false
                        activeDrag?.let { drag ->
                            latestInteractionSource?.let { source ->
                                coroutineScope.launch { source.emit(DragInteraction.Stop(drag)) }
                            }
                        }
                        activeDrag = null
                        latestOnFinished?.invoke()
                    },
                    onDragCancel = {
                        isDragging = false
                        activeDrag?.let { drag ->
                            latestInteractionSource?.let { source ->
                                coroutineScope.launch { source.emit(DragInteraction.Cancel(drag)) }
                            }
                        }
                        activeDrag = null
                        latestOnFinished?.invoke()
                    },
                )
            },
    ) {
        val centerY = size.height / 2f
        val padPx = dragThumbRadius.coerceAtLeast(6.dp).toPx()
        val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
        val thumbX = padPx + usableWidth * displayFraction
        val strokePx = lineStrokeWidth.toPx()
        val dotRadPx = dotRadius.toPx()
        val thumbRadPx = thumbRadiusDp.toPx()
        val alpha = if (enabled) 1f else 0.4f

        // Dotted remaining track
        val safeDots = dotCount.coerceAtLeast(8)
        for (i in 0 until safeDots) {
            val f = i.toFloat() / (safeDots - 1).toFloat()
            val dx = padPx + usableWidth * f
            if (dx > thumbX + thumbRadPx + dotRadPx * 1.6f) {
                drawCircle(
                    color = inactiveColor.copy(alpha = 0.55f * alpha),
                    radius = dotRadPx,
                    center = Offset(dx, centerY),
                )
            }
        }

        // Solid elapsed track line
        val lineEndX = (thumbX - thumbRadPx * 0.6f).coerceAtLeast(padPx)
        if (displayFraction > 0.002f) {
            drawLine(
                color = activeColor.copy(alpha = alpha),
                start = Offset(padPx, centerY),
                end = Offset(lineEndX, centerY),
                strokeWidth = strokePx,
                cap = StrokeCap.Round,
            )
        }

        // Crisp Nothing Red thumb
        drawCircle(
            color = thumbColor.copy(alpha = alpha),
            radius = thumbRadPx,
            center = Offset(thumbX, centerY),
        )
    }
}

/** Compact 4x4 animated dot-matrix equalizer with Nothing Red peak dot. */
@Composable
fun NothingDotEqualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    columns: Int = 4,
    rows: Int = 4,
    dotSize: Dp = 3.dp,
    dotSpacing: Dp = 2.dp,
    activeColor: Color = MaterialTheme.nothing.textPrimary,
    inactiveColor: Color = MaterialTheme.nothing.textMuted.copy(alpha = 0.35f),
    peakColor: Color = NothingRed,
) {
    val levels = remember(columns) { List(columns) { Animatable(if (isPlaying) 0.5f else 0.25f) } }

    LaunchedEffect(isPlaying, columns) {
        if (!isPlaying) {
            levels.forEachIndexed { idx, anim ->
                launch {
                    anim.animateTo(
                        targetValue = if (idx % 2 == 0) 0.35f else 0.2f,
                        animationSpec = tween(durationMillis = 160),
                    )
                }
            }
            return@LaunchedEffect
        }
        levels.forEachIndexed { idx, anim ->
            launch {
                delay(idx * 35L)
                while (true) {
                    anim.animateTo(
                        targetValue = 0.25f + Random.nextFloat() * 0.75f,
                        animationSpec = tween(durationMillis = 120),
                    )
                    delay(45L)
                }
            }
        }
    }

    val totalWidth = dotSize * columns + dotSpacing * (columns - 1)
    val totalHeight = dotSize * rows + dotSpacing * (rows - 1)

    Canvas(modifier = modifier.size(width = totalWidth, height = totalHeight)) {
        val dPx = dotSize.toPx()
        val sPx = dotSpacing.toPx()
        val radius = dPx / 2f

        for (col in 0 until columns) {
            val activeRows = (levels[col].value * rows).roundToInt().coerceIn(if (isPlaying) 1 else 0, rows)
            for (rowFromBottom in 0 until rows) {
                val rowFromTop = rows - 1 - rowFromBottom
                val cx = col * (dPx + sPx) + radius
                val cy = rowFromTop * (dPx + sPx) + radius
                val isLit = rowFromBottom < activeRows
                val isPeak = isPlaying && isLit && rowFromBottom == activeRows - 1 && activeRows >= rows - 1
                drawCircle(
                    color = when {
                        isPeak -> peakColor
                        isLit -> activeColor
                        else -> inactiveColor
                    },
                    radius = radius,
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

/**
 * Dot-matrix buffering bar exclusive to Nothing OS.
 * Matches NothingDottedSeekbar dimensions and dot geometry so switching songs
 * (Next/Prev, drag, or auto-advance) never flashes a thick Material LinearProgressIndicator.
 */
@Composable
fun NothingDottedBufferingBar(
    modifier: Modifier = Modifier,
    dotCount: Int = 46,
    trackHeight: Dp = 28.dp,
    dotRadius: Dp = 1.35.dp,
    padDp: Dp = 8.dp,
    activeColor: Color = NothingRed,
    inactiveColor: Color = MaterialTheme.nothing.textMuted,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "nothingDottedBuffer")
    val sweep by infiniteTransition.animateFloat(
        initialValue = -0.15f,
        targetValue = 1.15f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "nothingDottedBufferSweep",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight),
    ) {
        val centerY = size.height / 2f
        val padPx = padDp.toPx()
        val usableWidth = (size.width - padPx * 2f).coerceAtLeast(1f)
        val dotRadPx = dotRadius.toPx()
        val safeDots = dotCount.coerceAtLeast(8)

        for (i in 0 until safeDots) {
            val f = i.toFloat() / (safeDots - 1).toFloat()
            val dx = padPx + usableWidth * f
            val dist = kotlin.math.abs(f - sweep)
            val isLit = dist < 0.14f
            drawCircle(
                color = if (isLit) {
                    activeColor.copy(alpha = (1f - dist / 0.14f).coerceIn(0.45f, 1f))
                } else {
                    inactiveColor.copy(alpha = 0.45f)
                },
                radius = if (isLit) dotRadPx * 1.35f else dotRadPx,
                center = Offset(dx, centerY),
            )
        }
    }
}

/**
 * Camera-viewfinder / crop-mark corner frame exclusive to Nothing OS.
 * Draws 4 subtle corner brackets along the outer measured bounds with [outset] padding
 * around [content] so parent containers (e.g. LazyHorizontalGrid) never clip them.
 */
@Composable
fun NothingArtworkFrame(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 10.dp,
    showCropMarks: Boolean = true,
    showInnerBorder: Boolean = true,
    outset: Dp = 8.dp,
    content: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    val tokens = MaterialTheme.nothing
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(cornerRadius)
    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .drawWithContent {
                drawContent()
                if (showCropMarks) {
                    val mark = 12.dp.toPx()
                    val stroke = 2.dp.toPx()
                    val inset = stroke / 2f
                    val markColor = if (tokens.isDark) Color.White.copy(alpha = 0.85f) else Color.Black.copy(alpha = 0.85f)
                    // Top-left
                    drawLine(markColor, Offset(inset, inset), Offset(inset + mark, inset), stroke)
                    drawLine(markColor, Offset(inset, inset), Offset(inset, inset + mark), stroke)
                    // Top-right
                    drawLine(markColor, Offset(size.width - inset - mark, inset), Offset(size.width - inset, inset), stroke)
                    drawLine(markColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + mark), stroke)
                    // Bottom-left
                    drawLine(markColor, Offset(inset, size.height - inset), Offset(inset + mark, size.height - inset), stroke)
                    drawLine(markColor, Offset(inset, size.height - inset - mark), Offset(inset, size.height - inset), stroke)
                    // Bottom-right
                    drawLine(markColor, Offset(size.width - inset - mark, size.height - inset), Offset(size.width - inset, size.height - inset), stroke)
                    drawLine(markColor, Offset(size.width - inset, size.height - inset - mark), Offset(size.width - inset, size.height - inset), stroke)
                }
            }
            .padding(if (showCropMarks) outset else 0.dp),
        content = {
            if (showInnerBorder) {
                androidx.compose.foundation.layout.Box(
                    modifier = Modifier
                        .matchParentSize()
                        .clip(shape)
                        .border(tokens.borderWidth, tokens.border, shape),
                    content = content,
                )
            } else {
                content()
            }
        },
    )
}
