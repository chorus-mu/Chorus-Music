@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import pushkar.chorus.music.ui.theme.isNothingTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R

private object VolumeSliderDefaults {
    val TrackHeight: Dp = 40.dp
    val HandleHeight: Dp = 52.dp
    val HandleWidth: Dp = 4.dp
    val TrackCornerRadius: Dp = 12.dp
    val InsetIconSize: Dp = 24.dp
    val IconPadding: Dp = 10.dp
    val ThumbTrackGapSize: Dp = 6.dp
    val StopIndicatorRadius: Dp = 4.dp
}

@Composable
fun VolumeSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null,
    accentColor: Color = MaterialTheme.colorScheme.primary
) {
    val interactionSource = remember { MutableInteractionSource() }

    val volumeOffIcon = painterResource(R.drawable.volume_off)
    val volumeMuteIcon = painterResource(R.drawable.volume_mute)
    val volumeDownIcon = painterResource(R.drawable.volume_down)
    val volumeUpIcon = painterResource(R.drawable.volume_up)

    val currentIcon = when {
        value <= 0f -> volumeOffIcon
        value < 0.33f -> volumeMuteIcon
        value < 0.66f -> volumeDownIcon
        else -> volumeUpIcon
    }

    val effectiveAccent = accentColor
    val effectiveInactiveTrack = MaterialTheme.colorScheme.surfaceVariant
    val effectiveActiveTick = MaterialTheme.colorScheme.onPrimary
    val effectiveInactiveTick = MaterialTheme.colorScheme.onSurfaceVariant

    val colors = SliderDefaults.colors(
        thumbColor = effectiveAccent,
        activeTrackColor = effectiveAccent,
        activeTickColor = effectiveActiveTick,
        inactiveTrackColor = effectiveInactiveTrack,
        inactiveTickColor = effectiveInactiveTick
    )

    val stopIndicatorColor = MaterialTheme.colorScheme.onSurfaceVariant

    if (MaterialTheme.isNothingTheme) {
        pushkar.chorus.music.ui.player.NothingDottedSeekbar(
            value = value,
            valueRange = 0f..1f,
            onValueChange = onValueChange,
            onValueChangeFinished = onValueChangeFinished,
            enabled = enabled,
            interactionSource = interactionSource,
            activeColor = effectiveAccent,
            inactiveColor = effectiveInactiveTick.copy(alpha = 0.45f),
            thumbColor = pushkar.chorus.music.ui.theme.NothingRed,
            modifier = modifier,
        )
        return
    }

    val volumeSliderState = remember {
        androidx.compose.material3.SliderState(
            value = value.coerceIn(0f, 1f),
            trackRange = 0f..1f,
        )
    }
    if (!volumeSliderState.isDragging) {
        volumeSliderState.value = value.coerceIn(0f, 1f)
    }

    Slider(
        state = volumeSliderState,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
        interactionSource = interactionSource,
        thumb = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .background(colors.thumbColor, CircleShape)
            )
        },
        track = { sliderState ->
            val iconSize = DpSize(VolumeSliderDefaults.InsetIconSize, VolumeSliderDefaults.InsetIconSize)
            val activeIconColor = colors.activeTickColor
            val inactiveIconColor = colors.inactiveTickColor

            SliderDefaults.Track(
                sliderState = sliderState,
                modifier = Modifier
                    .height(VolumeSliderDefaults.TrackHeight)
                    .drawWithContent {
                        drawContent()
                        val yOffset = size.height / 2 - iconSize.toSize().height / 2
                        val fraction = value.coerceIn(0f, 1f)
                        val thumbGapPx = VolumeSliderDefaults.ThumbTrackGapSize.toPx()
                        val activeTrackEnd = size.width * fraction - thumbGapPx
                        val inactiveTrackStart = activeTrackEnd + thumbGapPx * 2
                        val activeTrackWidth = activeTrackEnd
                        val inactiveTrackWidth = size.width - inactiveTrackStart

                        drawVolumeIcon(
                            icon = currentIcon,
                            iconSize = iconSize,
                            iconPadding = VolumeSliderDefaults.IconPadding,
                            yOffset = yOffset,
                            activeTrackWidth = activeTrackWidth,
                            inactiveTrackStart = inactiveTrackStart,
                            inactiveTrackWidth = inactiveTrackWidth,
                            activeIconColor = activeIconColor,
                            inactiveIconColor = inactiveIconColor,
                            volumeOffIcon = volumeOffIcon
                        )
                    },
                colors = colors,
                enabled = enabled,
                thumbTrackGapSize = VolumeSliderDefaults.ThumbTrackGapSize,
                trackCornerSize = VolumeSliderDefaults.TrackCornerRadius,
                drawStopIndicator = if (value < 0.90f) { offset ->
                    drawCircle(
                        color = stopIndicatorColor,
                        radius = VolumeSliderDefaults.StopIndicatorRadius.toPx(),
                        center = offset
                    )
                } else null
            )
        }
    )
}

private fun DrawScope.drawVolumeIcon(
    icon: Painter,
    iconSize: DpSize,
    iconPadding: Dp,
    yOffset: Float,
    activeTrackWidth: Float,
    inactiveTrackStart: Float,
    inactiveTrackWidth: Float,
    activeIconColor: Color,
    inactiveIconColor: Color,
    volumeOffIcon: Painter
) {
    val iconSizePx = iconSize.toSize()
    val iconPaddingPx = iconPadding.toPx()
    val minSpaceForIcon = iconSizePx.width + iconPaddingPx * 2

    if (activeTrackWidth >= minSpaceForIcon) {
        translate(iconPaddingPx, yOffset) {
            with(icon) {
                draw(iconSizePx, colorFilter = ColorFilter.tint(activeIconColor))
            }
        }
    } else if (inactiveTrackWidth >= minSpaceForIcon) {
        translate(inactiveTrackStart + iconPaddingPx, yOffset) {
            with(volumeOffIcon) {
                draw(iconSizePx, colorFilter = ColorFilter.tint(inactiveIconColor))
            }
        }
    }
}
