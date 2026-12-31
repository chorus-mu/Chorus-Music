package pushkar.chorus.music.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.DefaultPlayerTheme

/**
 * Immutable config snapshot for the isolated Full Player backdrop.
 * Keeps seekbar ticks, control taps, and Lyrics/Queue scrolling from recomposing the backdrop.
 */
@Immutable
data class PlayerBackdropConfig(
    val isNothing: Boolean,
    val nothingCanvasColor: Color,
    val fallbackBackgroundColor: Color,
    val artworkUrl: String?,
    val gradientColors: List<Color>,
    val theme: DefaultPlayerTheme,
    val overlayOpen: Boolean,
    val blurOnOverlay: Boolean,
    val vibranceMultiplier: Float,
    val fadeDurationMs: Int,
    val reduceMotion: Boolean,
    val trackKey: String?,
    val canvasActive: Boolean,
    val isDefaultStyle: Boolean,
)

@Composable
fun PlayerBackdropHost(
    config: PlayerBackdropConfig,
    menuHazeState: HazeState,
    sheetProgress: () -> Float,
    collapseProgress: () -> Float,
    seamY: () -> Float,
    precomputedMesh: ImageBitmap?,
    liveFrame: ImageBitmap?,
    modifier: Modifier = Modifier,
) {
    val attachHaze = !config.isNothing && sheetProgress() > 0.001f
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { alpha = sheetProgress().coerceIn(0f, 1f) }
            .then(if (attachHaze) Modifier.hazeSource(state = menuHazeState) else Modifier)
            .background(if (config.isNothing) config.nothingCanvasColor else config.fallbackBackgroundColor),
    ) {
        if (!config.isNothing) {
            DefaultPlayerBackdrop(
                artworkUrl = config.artworkUrl,
                gradientColors = config.gradientColors,
                p = collapseProgress,
                theme = config.theme,
                seamY = seamY,
                overlayOpen = config.overlayOpen,
                blurOnOverlay = config.blurOnOverlay,
                vibranceMultiplier = config.vibranceMultiplier,
                fadeDurationMs = config.fadeDurationMs,
                reduceMotion = config.reduceMotion,
                trackKey = config.trackKey,
                canvasActive = config.canvasActive,
                precomputedMesh = precomputedMesh,
                liveFrame = liveFrame,
                modifier = if (config.isDefaultStyle) {
                    Modifier
                } else {
                    Modifier.graphicsLayer { alpha = sheetProgress().coerceIn(0f, 1f) }
                },
            )
        }
    }
}
