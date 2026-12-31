package pushkar.chorus.music.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.play
import pushkar.chorus.music.ui.resources.appPainter
import kotlin.math.PI
import kotlin.math.sin

/**
 * Smooth 4-bar rounded pill waveform equalizer for Normal / Monochrome themes.
 * Uses a single continuous phase wave so it complements the Nothing OS 4x4 dot-matrix
 * equalizer without using dots, and runs cleanly at 60/120 Hz.
 */
@Composable
fun PlayingIndicator(
    color: Color,
    modifier: Modifier = Modifier,
    bars: Int = 4,
    barWidth: Dp = 3.dp,
    cornerRadius: Dp = 999.dp,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "playingWaveform")
    val phaseState = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "playingWaveformPhase",
    )

    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        repeat(bars) { index ->
            val offset = index * 1.15f
            val centerWeight = if (index == 1 || index == 2) 1f else 0.78f
            Canvas(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(barWidth),
            ) {
                val wave = ((sin((phaseState.value + offset).toDouble()) + 1.0) * 0.5).toFloat()
                val fraction = (0.24f + wave * 0.76f * centerWeight).coerceIn(0.22f, 1f)
                val barHeight = size.height * fraction
                val topY = (size.height - barHeight) / 2f
                val radiusPx = (size.width / 2f).coerceAtMost(cornerRadius.toPx())
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x = 0f, y = topY),
                    size = size.copy(height = barHeight),
                    cornerRadius = CornerRadius(radiusPx, radiusPx),
                )
            }
        }
    }
}

@Composable
fun PlayingIndicatorBox(
    modifier: Modifier = Modifier,
    isActive: Boolean,
    playWhenReady: Boolean,
    color: Color = Color.White,
) {
    AnimatedVisibility(
        visible = isActive,
        enter = fadeIn(tween(300)),
        exit = fadeOut(tween(300)),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = modifier,
        ) {
            if (playWhenReady) {
                PlayingIndicator(
                    color = color,
                    modifier = Modifier.height(20.dp),
                )
            } else {
                Icon(
                    painter = appPainter(Res.drawable.play),
                    contentDescription = null,
                    tint = color,
                )
            }
        }
    }
}
