package pushkar.chorus.music.ui.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import pushkar.chorus.music.ui.theme.AlbumThemeRepository

@Composable
fun AlbumGradient(
    thumbnailUrl: String?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val surfaceColor = MaterialTheme.colorScheme.surface

    var extractedColors by remember { mutableStateOf<List<Color>>(emptyList()) }

    LaunchedEffect(thumbnailUrl, surfaceColor) {
        extractedColors = if (thumbnailUrl != null) {
            val palette = AlbumThemeRepository.getCached(thumbnailUrl)
                ?: AlbumThemeRepository.getPalette(context, thumbnailUrl)
            palette.toGradientColors(surfaceColor)
        } else {
            emptyList()
        }
    }

    val color1 by animateColorAsState(
        targetValue = extractedColors.getOrNull(0)?.copy(alpha = 0.5f) ?: surfaceColor,
        animationSpec = tween(durationMillis = 800),
        label = "AlbumGradientColor1",
    )
    val color2 by animateColorAsState(
        targetValue = extractedColors.getOrNull(1)?.copy(alpha = 0.3f) ?: surfaceColor,
        animationSpec = tween(durationMillis = 800),
        label = "AlbumGradientColor2",
    )

    Box(
        modifier = modifier.background(
            Brush.verticalGradient(
                colorStops = arrayOf(
                    0.0f to color1,
                    0.5f to color2,
                    1.0f to surfaceColor,
                ),
            ),
        ),
    )
}
