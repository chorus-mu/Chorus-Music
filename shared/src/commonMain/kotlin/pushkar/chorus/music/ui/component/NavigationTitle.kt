package pushkar.chorus.music.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.arrow_forward
import pushkar.chorus.music.shared.resources.play_all
import pushkar.chorus.music.ui.resources.appPainter
import pushkar.chorus.music.ui.resources.appString
import pushkar.chorus.music.ui.theme.LocalNothingBorderSpec

@Composable
fun NavigationTitle(
    title: String,
    modifier: Modifier = Modifier,
    label: String? = null,
    thumbnail: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    onPlayAllClick: (() -> Unit)? = null,
) {
    val nothingBorder = LocalNothingBorderSpec.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal))
            .clickable(enabled = onClick != null) {
                onClick?.invoke()
            }
            .padding(horizontal = 12.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            thumbnail?.invoke()

            Column(
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.weight(1f)
            ) {
                label?.let { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Text(
                    text = if (nothingBorder != null) title.uppercase() else title,
                    style = if (nothingBorder != null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (nothingBorder != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                )
            }

            onPlayAllClick?.let { playAllClick ->
                OutlinedButton(
                    onClick = playAllClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        if (nothingBorder != null) nothingBorder.width else 1.dp,
                        nothingBorder?.color ?: MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                    modifier = Modifier
                        .height(24.dp)
                ) {
                    Text(
                        text = appString(Res.string.play_all),
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }

            if (onClick != null) {
                Icon(
                    painter = appPainter(Res.drawable.arrow_forward),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }

        if (nothingBorder != null) {
            Spacer(modifier = Modifier.height(6.dp))
            val dotColor = nothingBorder.color
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            ) {
                val dPx = 2.dp.toPx()
                val step = (2.dp + 6.dp).toPx().coerceAtLeast(1f)
                val radius = dPx / 2f
                val y = size.height / 2f
                var x = radius
                while (x <= size.width) {
                    drawCircle(color = dotColor, radius = radius, center = Offset(x, y))
                    x += step
                }
            }
        }
    }
}
