package pushkar.chorus.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Crisp 1.5dp monoline geometric icon set used when the Nothing OS theme is active,
 * matching Desktop's `.theme-nothing .chorus-icon` thin-stroke styling.
 */
object NothingIcons {
    private val Stroke = SolidColor(Color.Black)

    val Play: ImageVector by lazy {
        ImageVector.Builder("NothingPlay", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(7f, 5f)
            lineTo(19f, 12f)
            lineTo(7f, 19f)
            close()
        }.build()
    }

    val Pause: ImageVector by lazy {
        ImageVector.Builder("NothingPause", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(8f, 5f)
            lineTo(8f, 19f)
            moveTo(16f, 5f)
            lineTo(16f, 19f)
        }.build()
    }

    val SkipNext: ImageVector by lazy {
        ImageVector.Builder("NothingSkipNext", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(6f, 6f)
            lineTo(15f, 12f)
            lineTo(6f, 18f)
            close()
            moveTo(18f, 6f)
            lineTo(18f, 18f)
        }.build()
    }

    val SkipPrevious: ImageVector by lazy {
        ImageVector.Builder("NothingSkipPrevious", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(18f, 6f)
            lineTo(9f, 12f)
            lineTo(18f, 18f)
            close()
            moveTo(6f, 6f)
            lineTo(6f, 18f)
        }.build()
    }

    val Home: ImageVector by lazy {
        ImageVector.Builder("NothingHome", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(4f, 10.5f)
            lineTo(12f, 4f)
            lineTo(20f, 10.5f)
            lineTo(20f, 19f)
            lineTo(4f, 19f)
            close()
            moveTo(9.5f, 19f)
            lineTo(9.5f, 13.5f)
            lineTo(14.5f, 13.5f)
            lineTo(14.5f, 19f)
        }.build()
    }

    val Search: ImageVector by lazy {
        ImageVector.Builder("NothingSearch", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(11f, 4f)
            arcToRelative(7f, 7f, 0f, true, false, 0.01f, 0f)
            close()
            moveTo(16.2f, 16.2f)
            lineTo(20f, 20f)
        }.build()
    }

    val Settings: ImageVector by lazy {
        ImageVector.Builder("NothingSettings", 24.dp, 24.dp, 24f, 24f).path(
            stroke = Stroke,
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 9f)
            arcToRelative(3f, 3f, 0f, true, false, 0.01f, 0f)
            close()
            moveTo(12f, 3f)
            lineTo(12f, 5f)
            moveTo(12f, 19f)
            lineTo(12f, 21f)
            moveTo(3f, 12f)
            lineTo(5f, 12f)
            moveTo(19f, 12f)
            lineTo(21f, 12f)
            moveTo(5.6f, 5.6f)
            lineTo(7f, 7f)
            moveTo(17f, 17f)
            lineTo(18.4f, 18.4f)
            moveTo(18.4f, 5.6f)
            lineTo(17f, 7f)
            moveTo(7f, 17f)
            lineTo(5.6f, 18.4f)
        }.build()
    }
}

@Composable
fun nothingAwareIcon(defaultIcon: ImageVector, nothingIcon: ImageVector): ImageVector =
    if (MaterialTheme.isNothingTheme) nothingIcon else defaultIcon
