package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import pushkar.chorus.music.constants.AppBarHeight

private const val FOOT_FADE_START = 0.35f
private const val FOOT_FADE_STOPS = 8

private val FootFade = Brush.verticalGradient(
    colorStops = Array(FOOT_FADE_STOPS + 1) { i ->
        val t = i / FOOT_FADE_STOPS.toFloat()
        val at = FOOT_FADE_START + (1f - FOOT_FADE_START) * t
        at to Color.Black.copy(alpha = 1f - EaseInOut.transform(t))
    },
)

@OptIn(ExperimentalHazeApi::class)
@Composable
fun TopFadeBlur(
    hazeState: HazeState,
    pageColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(FootFade, blendMode = BlendMode.DstIn)
            }
            .hazeBlur(
                input = HazeInput.Sources(hazeState),
                style = HazeBlurStyle {
                    backgroundColor(Color.Transparent)
                    colorEffects(
                        if (pageColor == Color.Transparent) emptyList()
                        else listOf(HazeColorEffect.tint(pageColor.copy(alpha = 0.12f))),
                    )
                    blurRadius(24.dp)
                    noiseFactor(0f)
                    progressive(
                        HazeProgressive.verticalGradient(
                            easing = EaseInOut,
                            startIntensity = 1f,
                            endIntensity = 0f,
                        ),
                    )
                },
            ),
    )
}

@Composable
fun TopBarHazeOverlay(
    hazeState: HazeState,
    pageColor: Color = MaterialTheme.colorScheme.background,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val hazeAlpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(durationMillis = 160),
        label = "topBarHazeAlpha",
    )
    if (hazeAlpha <= 0.01f) return
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    TopFadeBlur(
        hazeState = hazeState,
        pageColor = pageColor,
        modifier = modifier
            .fillMaxWidth()
            .height(statusBarTop + AppBarHeight + 16.dp)
            .graphicsLayer { alpha = hazeAlpha },
    )
}
