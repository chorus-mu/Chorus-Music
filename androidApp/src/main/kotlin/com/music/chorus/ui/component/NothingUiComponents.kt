package pushkar.chorus.music.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.nothing

/**
 * Horizontal dot-matrix divider exclusive to Nothing OS (`· · · · · ·`).
 */
@Composable
fun NothingDottedDivider(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.nothing.border,
    dotSize: Dp = 2.dp,
    spacing: Dp = 6.dp,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(dotSize),
    ) {
        val dPx = dotSize.toPx()
        val step = (dotSize + spacing).toPx().coerceAtLeast(1f)
        val radius = dPx / 2f
        val y = size.height / 2f
        var x = radius
        while (x <= size.width) {
            drawCircle(color = color, radius = radius, center = Offset(x, y))
            x += step
        }
    }
}

/**
 * Uppercase DotGothic16 section header with optional Nothing Red live dot.
 */
@Composable
fun NothingSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showLiveDot: Boolean = false,
    showDivider: Boolean = true,
) {
    val tokens = MaterialTheme.nothing
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (showLiveDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(NothingRed),
                )
            }
            Text(
                text = title.uppercase(),
                style = NothingTextStyles.monoBadge,
                fontWeight = FontWeight.Bold,
                color = tokens.textPrimary,
                modifier = Modifier.weight(1f),
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle.uppercase(),
                    style = NothingTextStyles.monoBadge,
                    color = tokens.textMuted,
                )
            }
        }
        if (showDivider) {
            Spacer(modifier = Modifier.height(6.dp))
            NothingDottedDivider(color = tokens.border)
        }
    }
}
