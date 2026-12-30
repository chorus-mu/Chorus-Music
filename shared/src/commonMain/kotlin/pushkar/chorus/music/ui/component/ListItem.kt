package pushkar.chorus.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.constants.ListItemHeight
import pushkar.chorus.music.constants.ListThumbnailSize
import pushkar.chorus.music.constants.ThumbnailCornerRadius
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.offline
import pushkar.chorus.music.ui.resources.appPainter
import pushkar.chorus.music.ui.theme.LocalNothingBorderSpec

@Composable
fun ListItem(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: (@Composable RowScope.() -> Unit)? = null,
    thumbnailContent: @Composable () -> Unit,
    trailingContent: @Composable RowScope.() -> Unit = {},
    isSelected: Boolean? = false,
    isActive: Boolean = false,
    isAvailable: Boolean = true,
    shape: Shape = RectangleShape,
    drawHighlight: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    backgroundBrush: Brush? = null,
) {
    val nothingBorder = LocalNothingBorderSpec.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .padding(horizontal = horizontalPadding)
            .clip(shape)
            .then(
                when {
                    isActive && drawHighlight -> Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                    isSelected == true && drawHighlight -> Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = 0.4f))
                    backgroundBrush != null -> Modifier.background(backgroundBrush)
                    else -> Modifier.background(color)
                }
            )
            .then(
                if (nothingBorder != null) {
                    Modifier.border(
                        width = nothingBorder.width,
                        color = nothingBorder.color,
                        shape = shape,
                    )
                } else {
                    Modifier
                }
            )
            .then(modifier)
            .height(ListItemHeight)
    ) {
        Box(
            modifier = Modifier.padding(start = 12.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            thumbnailContent()
            if (!isAvailable) {
                Box(
                    modifier = Modifier
                        .size(ListThumbnailSize)
                        .align(Alignment.Center)
                        .background(
                            Color.Black.copy(alpha = 0.25f),
                            RoundedCornerShape(ThumbnailCornerRadius)
                        )
                ) {
                    Icon(
                        painter = appPainter(Res.drawable.offline),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier
                            .size(ListThumbnailSize / 2)
                            .align(Alignment.Center)
                            .graphicsLayer { alpha = 1f }
                    )
                }
            }
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 6.dp)
        ) {
            val titleColor = when {
                isActive && drawHighlight -> MaterialTheme.colorScheme.onSecondaryContainer
                isSelected == true && drawHighlight -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurface
            }
            Text(
                text = title,
                color = titleColor,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (subtitle != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    subtitle()
                }
            }
        }

        trailingContent()
    }
}

@Composable
fun ListItem(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: AnnotatedString?,
    badges: @Composable RowScope.() -> Unit = {},
    thumbnailContent: @Composable () -> Unit,
    trailingContent: @Composable RowScope.() -> Unit = {},
    isSelected: Boolean? = false,
    isActive: Boolean = false,
    shape: Shape = RectangleShape,
    drawHighlight: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    backgroundBrush: Brush? = null,
) = ListItem(
    title = title,
    subtitle = {
        badges()
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = when {
                    isActive && drawHighlight -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.80f)
                    isSelected == true && drawHighlight -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    },
    thumbnailContent = thumbnailContent,
    trailingContent = trailingContent,
    modifier = modifier,
    isSelected = isSelected,
    isActive = isActive,
    shape = shape,
    drawHighlight = drawHighlight,
    horizontalPadding = horizontalPadding,
    color = color,
    backgroundBrush = backgroundBrush,
)

@Composable
fun ListItem(
    modifier: Modifier = Modifier,
    title: String,
    subtitle: String?,
    badges: @Composable RowScope.() -> Unit = {},
    thumbnailContent: @Composable () -> Unit,
    trailingContent: @Composable RowScope.() -> Unit = {},
    isSelected: Boolean? = false,
    isActive: Boolean = false,
    shape: Shape = RectangleShape,
    drawHighlight: Boolean = true,
    horizontalPadding: Dp = 16.dp,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    backgroundBrush: Brush? = null,
) = ListItem(
    title = title,
    subtitle = {
        badges()

        if (!subtitle.isNullOrEmpty()) {
            Text(
                text = subtitle,
                color = when {
                    isActive && drawHighlight -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.80f)
                    isSelected == true && drawHighlight -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.80f)
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    },
    thumbnailContent = thumbnailContent,
    trailingContent = trailingContent,
    modifier = modifier,
    isSelected = isSelected,
    isActive = isActive,
    shape = shape,
    drawHighlight = drawHighlight,
    horizontalPadding = horizontalPadding,
    color = color,
    backgroundBrush = backgroundBrush,
)
