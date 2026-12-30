package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.LocalMultiColorIntensity
import pushkar.chorus.music.ui.theme.chromeWashBrush
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.theme.pillWashBrush
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun PillSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    disabled: Set<Int> = emptySet(),
    selectionOffset: (() -> Float)? = null,
) {
    if (options.isEmpty()) return
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
    val measurer = rememberTextMeasurer()
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val washPreset = LocalGradientWashPreset.current
    val washIntensity = LocalMultiColorIntensity.current
    val isDarkPill = androidx.core.graphics.ColorUtils.calculateLuminance(
        MaterialTheme.colorScheme.surface.let {
            android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        },
    ) < 0.5
    val trackColor = when {
        isNothing -> nothingTokens.surface1
        isDarkPill -> Color.Black
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val trackBorderColor = when {
        isNothing -> nothingTokens.border
        washPreset != null -> washPreset.primary.copy(alpha = if (isDarkPill) 0.32f else 0.24f)
        isDarkPill -> Color.White.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }
    val trackBorderWidth = if (isNothing) nothingTokens.borderWidth else 0.75.dp
    val pillColor = if (isNothing) nothingTokens.accentRed else MaterialTheme.colorScheme.secondaryContainer
    val activeLabelColor = if (isNothing) {
        Color.White
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
    val inactiveLabelColor = if (isNothing) nothingTokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    val selected = selectedIndex.takeIf { it in options.indices }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(TrackShape)
            .then(
                if (!isNothing && washPreset != null) {
                    Modifier.background(
                        brush = washPreset.chromeWashBrush(
                            baseColor = trackColor,
                            isDark = isDarkPill,
                            intensity = washIntensity,
                        ),
                        shape = TrackShape,
                    )
                } else {
                    Modifier.background(trackColor, TrackShape)
                }
            )
            .border(BorderStroke(trackBorderWidth, trackBorderColor), TrackShape),
    ) {
        val inset = with(density) { TRACK_PADDING.toPx() }
        val labelPadding = with(density) { LABEL_PADDING.toPx() }
        val viewport = constraints.maxWidth.toFloat()
        val room = viewport - inset * 2f
        val natural = remember(options, style, measurer, density) {
            options.map { label ->
                measurer.measure(label, style, maxLines = 1, softWrap = false).size.width + labelPadding * 2f
            }
        }
        val needed = natural.sum()
        val scrolls = needed > room
        val widths = when {
            scrolls -> natural
            natural.max() * options.size <= room -> List(options.size) { room / options.size }
            else -> natural.map { it + (room - needed) / options.size }
        }
        val starts = widths.runningFold(inset) { start, width -> start + width }
        val contentWidth = if (scrolls) needed + inset * 2f else viewport

        var isDragging by remember { mutableStateOf(false) }
        var dragX by remember { mutableFloatStateOf(0f) }
        var dragWidth by remember { mutableFloatStateOf(0f) }
        var dragTargetIndex by remember { mutableIntStateOf(selected ?: 0) }
        val currentSelected by rememberUpdatedState(selected)
        val currentDisabled by rememberUpdatedState(disabled)
        val currentOnSelect by rememberUpdatedState(onSelect)
        val currentHaptics by rememberUpdatedState(haptics)
        val currentSelectionOffset by rememberUpdatedState(selectionOffset)

        val motion: AnimationSpec<Float> = spring(PILL_DAMPING, Spring.StiffnessMediumLow)
        val animatedPillStart by animateFloatAsState(
            targetValue = (if (isDragging) dragTargetIndex else selected)?.let(starts::get) ?: 0f,
            animationSpec = motion,
            label = "segmentStart",
        )
        val animatedPillWidth by animateFloatAsState(
            targetValue = (if (isDragging) dragTargetIndex else selected)?.let(widths::get) ?: 0f,
            animationSpec = motion,
            label = "segmentWidth",
        )

        val scroll = rememberScrollState()
        val placed = remember { booleanArrayOf(false) }
        LaunchedEffect(selected, natural, viewport) {
            if (!scrolls || selected == null) return@LaunchedEffect
            val max = snapshotFlow { scroll.maxValue }.first { it > 0 }
            val centred = (starts[selected] + widths[selected] / 2f - viewport / 2f).roundToInt().coerceIn(0, max)
            if (placed[0]) scroll.animateScrollTo(centred) else scroll.scrollTo(centred)
            placed[0] = true
        }

        val enabledIndices = remember(options, disabled) {
            options.indices.filter { it !in disabled }
        }
        val canSwipe = enabled && !scrolls && enabledIndices.size > 1
        val minStart = starts.first()
        val maxEnd = starts.last() + widths.last()

        val swipeModifier = if (canSwipe) {
            Modifier.pointerInput(options, scrolls, starts, widths, enabledIndices) {
                detectHorizontalDragGestures(
                    onDragStart = { startOffset ->
                        val startIdx = currentSelected ?: enabledIndices.first()
                        val startWidth = widths[startIdx]
                        val minX = minStart
                        val maxX = (maxEnd - startWidth).coerceAtLeast(minX)
                        val pillLeft = starts[startIdx]
                        val pillRight = pillLeft + startWidth
                        val initialX = if (startOffset.x in pillLeft..pillRight) {
                            pillLeft
                        } else {
                            (startOffset.x - startWidth / 2f).coerceIn(minX, maxX)
                        }
                        isDragging = true
                        dragX = initialX
                        dragWidth = startWidth
                        val center = initialX + startWidth / 2f
                        dragTargetIndex = enabledIndices.minByOrNull { idx ->
                            abs((starts[idx] + widths[idx] / 2f) - center)
                        } ?: startIdx
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        val centerBefore = dragX + dragWidth / 2f
                        val nextRawX = dragX + dragAmount
                        val nearestIdx = enabledIndices.minByOrNull { idx ->
                            abs((starts[idx] + widths[idx] / 2f) - (nextRawX + dragWidth / 2f))
                        } ?: dragTargetIndex
                        val lowerIdx = options.indices.lastOrNull { starts[it] + widths[it] / 2f <= centerBefore } ?: 0
                        val upperIdx = (lowerIdx + 1).coerceAtMost(options.lastIndex)
                        val lowerCenter = starts[lowerIdx] + widths[lowerIdx] / 2f
                        val upperCenter = starts[upperIdx] + widths[upperIdx] / 2f
                        val frac = if (upperCenter > lowerCenter) {
                            ((nextRawX + dragWidth / 2f - lowerCenter) / (upperCenter - lowerCenter)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                        val nextWidth = widths[lowerIdx] + (widths[upperIdx] - widths[lowerIdx]) * frac
                        val maxX = (maxEnd - nextWidth).coerceAtLeast(minStart)
                        dragWidth = nextWidth
                        dragX = (nextRawX).coerceIn(minStart, maxX)
                        if (nearestIdx != dragTargetIndex && nearestIdx !in currentDisabled) {
                            dragTargetIndex = nearestIdx
                            currentHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        val startIdx = currentSelected
                        var targetIdx = dragTargetIndex
                        if (startIdx != null && targetIdx == startIdx) {
                            val currentCenter = dragX + dragWidth / 2f
                            val startCenter = starts[startIdx] + widths[startIdx] / 2f
                            val delta = currentCenter - startCenter
                            val threshold = widths[startIdx] * 0.2f
                            if (abs(delta) > threshold) {
                                val pos = enabledIndices.indexOf(startIdx)
                                val nextPos = if (delta > 0f) pos + 1 else pos - 1
                                if (nextPos in enabledIndices.indices) {
                                    targetIdx = enabledIndices[nextPos]
                                }
                            }
                        }
                        isDragging = false
                        if (targetIdx !in currentDisabled && targetIdx != currentSelected) {
                            currentHaptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSelect(targetIdx)
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                    },
                )
            }
        } else {
            Modifier
        }

        Box(
            Modifier
                .fillMaxWidth()
                .then(if (scrolls) Modifier.horizontalScroll(scroll) else Modifier)
                .then(swipeModifier),
        ) {
            Box(
                Modifier
                    .width(with(density) { contentWidth.toDp() })
                    .padding(vertical = TRACK_PADDING),
            ) {
                if (selected != null || isDragging) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .layout { measurable, constraints ->
                                val offsetProvider = currentSelectionOffset
                                val (resolvedStart, resolvedWidth) = when {
                                    isDragging -> dragX to dragWidth
                                    offsetProvider != null -> {
                                        val clamped = offsetProvider().coerceIn(0f, options.lastIndex.toFloat())
                                        val lower = floor(clamped).toInt().coerceIn(0, options.lastIndex)
                                        val upper = ceil(clamped).toInt().coerceIn(0, options.lastIndex)
                                        val fraction = clamped - lower
                                        val s = starts[lower] + (starts[upper] - starts[lower]) * fraction
                                        val w = widths[lower] + (widths[upper] - widths[lower]) * fraction
                                        s to w
                                    }
                                    else -> animatedPillStart to animatedPillWidth
                                }
                                val width = resolvedWidth.roundToInt().coerceAtLeast(0)
                                val placeable = measurable.measure(Constraints.fixed(width, constraints.maxHeight))
                                layout(constraints.maxWidth, constraints.maxHeight) {
                                    placeable.place(resolvedStart.roundToInt(), 0)
                                }
                            }
                            .clip(PillShape)
                            .then(
                                if (!isNothing && washPreset != null) {
                                    Modifier.background(
                                        brush = washPreset.pillWashBrush(
                                            baseColor = pillColor,
                                            isDark = isDarkPill,
                                            intensity = washIntensity,
                                        ),
                                    )
                                } else {
                                    Modifier.background(pillColor)
                                },
                            ),
                    )
                }
                val highlightedIndex = if (isDragging) dragTargetIndex else selected
                options.forEachIndexed { index, label ->
                    Box(
                        modifier = Modifier
                            .atX(starts[index])
                            .width(with(density) { widths[index].toDp() })
                            .clickable(
                                enabled = enabled && index !in disabled,
                                interactionSource = null,
                                indication = null,
                            ) {
                                if (index != selected) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSelect(index)
                                }
                            }
                            .padding(vertical = LABEL_VERTICAL_PADDING),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = style,
                            color = when {
                                index in disabled -> inactiveLabelColor.copy(alpha = DISABLED_LABEL_ALPHA)
                                index == highlightedIndex -> activeLabelColor
                                else -> inactiveLabelColor
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
    }
}

private fun Modifier.atX(x: Float): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width, placeable.height) { placeable.place(IntOffset(x.roundToInt(), 0)) }
}

private val TrackShape = CircleShape
private val PillShape = CircleShape

private val TRACK_PADDING = 4.dp
private val LABEL_PADDING = 18.dp
private val LABEL_VERTICAL_PADDING = 9.dp
private const val PILL_DAMPING = 0.8f
private const val DISABLED_LABEL_ALPHA = 0.3f
