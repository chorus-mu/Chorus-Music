package pushkar.chorus.music.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared border spec for Nothing OS flat hardware styling.
 * Provided as non-null only when the Nothing OS theme is active.
 */
@Immutable
data class NothingBorderSpec(
    val color: Color,
    val width: Dp = 1.dp,
)

val LocalNothingBorderSpec = staticCompositionLocalOf<NothingBorderSpec?> { null }

