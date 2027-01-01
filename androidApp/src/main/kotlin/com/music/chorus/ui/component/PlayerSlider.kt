package pushkar.chorus.music.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.ui.player.NothingDottedSeekbar
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference

/**
 * Global theme- & style-aware slider for Chorus.
 * - When Nothing OS is ON: renders NothingDottedSeekbar (solid elapsed line, Nothing Red thumb, dotted remaining track).
 * - When Nothing OS is OFF: automatically follows the user's global SliderStyle preference from Appearance Settings.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChorusSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors? = null,
    interactionSource: MutableInteractionSource = androidx.compose.runtime.remember { MutableInteractionSource() },
    trackHeight: Dp = 6.dp,
    thumbSize: Dp = 16.dp,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val sliderStyle by rememberEnumPreference(SliderStyleKey, SliderStyle.DEFAULT)
    val squigglySlider by rememberPreference(SquigglySliderKey, false)

    if (isNothing && steps == 0) {
        NothingDottedSeekbar(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            interactionSource = interactionSource,
            activeColor = nothingTokens.textPrimary,
            inactiveColor = nothingTokens.textMuted,
            thumbColor = NothingRed,
            modifier = modifier,
        )
        return
    }

    val resolvedColors = colors ?: SliderDefaults.colors(
        thumbColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
        activeTrackColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.primary,
        inactiveTrackColor = if (isNothing) nothingTokens.textMuted.copy(alpha = 0.45f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        activeTickColor = if (isNothing) nothingTokens.canvas else MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.65f),
        inactiveTickColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
    )

    if (!isNothing && steps == 0) {
        when (sliderStyle) {
            SliderStyle.CAPSULE -> {
                CapsuleSlider(
                    value = value,
                    valueRange = valueRange,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    colors = resolvedColors,
                    enabled = enabled,
                    modifier = modifier,
                )
                return
            }
            SliderStyle.WAVEFORM -> {
                WaveformSlider(
                    value = value,
                    valueRange = valueRange,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    colors = resolvedColors,
                    enabled = enabled,
                    modifier = modifier,
                )
                return
            }
            SliderStyle.DOT_MATRIX -> {
                DotMatrixSlider(
                    value = value,
                    valueRange = valueRange,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    colors = resolvedColors,
                    enabled = enabled,
                    modifier = modifier,
                )
                return
            }
            SliderStyle.MINIMAL -> {
                MinimalSlider(
                    value = value,
                    valueRange = valueRange,
                    onValueChange = onValueChange,
                    onValueChangeFinished = onValueChangeFinished,
                    colors = resolvedColors,
                    enabled = enabled,
                    modifier = modifier,
                )
                return
            }
            else -> Unit
        }
    }

    val effectiveTrackHeight = if (!isNothing && sliderStyle == SliderStyle.SLIM) 3.dp else trackHeight

    val clampedValue = value.coerceIn(valueRange.start, valueRange.endInclusive)
    val sliderState = remember(valueRange, steps) {
        SliderState(
            value = clampedValue,
            steps = steps,
            trackRange = valueRange,
        )
    }
    if (!sliderState.isDragging) {
        sliderState.value = clampedValue
    }

    val handleValueChange: (Float) -> Unit = { next ->
        val nextClamped = next.coerceIn(valueRange.start, valueRange.endInclusive)
        sliderState.value = nextClamped
        onValueChange(nextClamped)
    }

    Slider(
        state = sliderState,
        onValueChange = handleValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = resolvedColors,
        interactionSource = interactionSource,
        thumb = {
            if (!isNothing && sliderStyle == SliderStyle.SLIM && steps == 0) {
                Box(modifier = Modifier.size(0.dp))
            } else {
                Box(
                    modifier = Modifier
                        .size(thumbSize)
                        .background(
                            color = if (enabled) resolvedColors.thumbColor else resolvedColors.disabledThumbColor,
                            shape = CircleShape,
                        )
                )
            }
        },
        track = { sliderState ->
            PlayerSliderTrack(
                sliderState = sliderState,
                trackHeight = effectiveTrackHeight,
                colors = resolvedColors,
            )
        },
    )
}

/**
 * Global read-only progress bar matching ChorusSlider's visual language:
 * - Nothing OS: dot-matrix track with Nothing Red filled dots.
 * - Normal / Monochrome: crisp rounded capsule bar using theme primary color.
 */
@Composable
fun ChorusProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    activeColor: Color = if (MaterialTheme.isNothingTheme) NothingRed else MaterialTheme.colorScheme.primary,
    trackColor: Color = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textMuted.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
    dotCount: Int = 28,
) {
    val clamped = progress.coerceIn(0f, 1f)
    if (MaterialTheme.isNothingTheme) {
        Canvas(
            modifier = modifier
                .fillMaxWidth()
                .height(height.coerceAtLeast(6.dp)),
        ) {
            val count = dotCount.coerceAtLeast(8)
            val rad = (size.height / 2f).coerceAtMost(2.5.dp.toPx())
            val usable = (size.width - rad * 2f).coerceAtLeast(1f)
            val y = size.height / 2f
            for (i in 0 until count) {
                val f = i.toFloat() / (count - 1).toFloat()
                val x = rad + usable * f
                drawCircle(
                    color = if (f <= clamped) activeColor else trackColor,
                    radius = rad,
                    center = Offset(x, y),
                )
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(999.dp))
                .background(trackColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(RoundedCornerShape(999.dp))
                    .background(activeColor),
            )
        }
    }
}

@Composable
fun PlayerSliderTrack(
    sliderState: SliderState,
    modifier: Modifier = Modifier,
    colors: SliderColors = SliderDefaults.colors(),
    trackHeight: Dp = 10.dp
) {
    val inactiveTrackColor = colors.inactiveTrackColor
    val activeTrackColor = colors.activeTrackColor
    val inactiveTickColor = colors.inactiveTickColor
    val activeTickColor = colors.activeTickColor
    val valueRange = sliderState.trackRange
    Canvas(
        modifier
            .fillMaxWidth()
            .height(trackHeight)
    ) {
        drawTrack(
            stepsToTickFractions(sliderState.steps),
            0f,
            calcFraction(
                valueRange.start,
                valueRange.endInclusive,
                sliderState.value.coerceIn(valueRange.start, valueRange.endInclusive)
            ),
            inactiveTrackColor,
            activeTrackColor,
            inactiveTickColor,
            activeTickColor,
            trackHeight
        )
    }
}

private fun DrawScope.drawTrack(
    tickFractions: FloatArray,
    activeRangeStart: Float,
    activeRangeEnd: Float,
    inactiveTrackColor: Color,
    activeTrackColor: Color,
    inactiveTickColor: Color,
    activeTickColor: Color,
    height: Dp
) {
    val isRtl = layoutDirection == LayoutDirection.Rtl
    val sliderLeft = Offset(0f, center.y)
    val sliderRight = Offset(size.width, center.y)
    val sliderStart = if (isRtl) sliderRight else sliderLeft
    val sliderEnd = if (isRtl) sliderLeft else sliderRight
    val trackStrokeWidth = height.toPx()
    drawLine(
        inactiveTrackColor,
        sliderStart,
        sliderEnd,
        trackStrokeWidth,
        StrokeCap.Round
    )
    val sliderValueEnd = Offset(
        sliderStart.x + (sliderEnd.x - sliderStart.x) * activeRangeEnd,
        center.y
    )

    val sliderValueStart = Offset(
        sliderStart.x + (sliderEnd.x - sliderStart.x) * activeRangeStart,
        center.y
    )

    drawLine(
        activeTrackColor,
        sliderValueStart,
        sliderValueEnd,
        trackStrokeWidth,
        StrokeCap.Round
    )
    val dotSize = 2.dp.toPx()
    tickFractions.forEach { tick ->
        val outsideFraction = tick > activeRangeEnd || tick < activeRangeStart
        drawCircle(
            color = if (outsideFraction) inactiveTickColor else activeTickColor,
            center = Offset(lerp(sliderStart, sliderEnd, tick).x, center.y),
            radius = dotSize / 2f
        )
    }
}

private fun stepsToTickFractions(steps: Int): FloatArray {
    return if (steps == 0) floatArrayOf() else FloatArray(steps + 2) { it.toFloat() / (steps + 1) }
}

private fun calcFraction(a: Float, b: Float, pos: Float) =
    (if (b - a == 0f) 0f else (pos - a) / (b - a)).coerceIn(0f, 1f)
