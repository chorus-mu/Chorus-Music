package pushkar.chorus.music.ui.component

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.theme.LocalNothingBorderSpec

@Composable
fun Material3MenuGroup(
    items: List<Material3MenuItemData>,
    modifier: Modifier = Modifier,
    containerColor: Color? = null,
    borderColor: Color? = null,
    borderWidth: Dp = 1.dp,
    cornerOuter: Dp = 24.dp,
    cornerInner: Dp = 6.dp,
) {
    val nothingBorder = LocalNothingBorderSpec.current
    val resolvedOuter = if (nothingBorder != null) 18.dp else cornerOuter
    val resolvedInner = if (nothingBorder != null) 6.dp else cornerInner
    val resolvedBorder = when {
        borderColor != null -> BorderStroke(borderWidth, borderColor)
        nothingBorder != null -> BorderStroke(nothingBorder.width, nothingBorder.color)
        else -> null
    }
    val resolvedContainer = containerColor
        ?: if (nothingBorder != null) MaterialTheme.colorScheme.surfaceContainerLow
        else MaterialTheme.colorScheme.surfaceVariant

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(if (nothingBorder != null) 5.dp else 4.dp)
    ) {
        items.forEachIndexed { index, item ->
            val shape = when {
                items.size == 1 -> RoundedCornerShape(resolvedOuter)
                index == 0 -> RoundedCornerShape(
                    topStart = resolvedOuter,
                    topEnd = resolvedOuter,
                    bottomStart = resolvedInner,
                    bottomEnd = resolvedInner,
                )
                index == items.lastIndex -> RoundedCornerShape(
                    topStart = resolvedInner,
                    topEnd = resolvedInner,
                    bottomStart = resolvedOuter,
                    bottomEnd = resolvedOuter,
                )
                else -> RoundedCornerShape(resolvedInner)
            }

            val defaultCardColors = CardDefaults.cardColors(
                containerColor = resolvedContainer
            )

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize()
                    .let { mod ->
                        if (item.onClick != null) {
                            mod.clickable(onClick = item.onClick)
                        } else mod
                    },
                shape = shape,
                colors = item.cardColors ?: defaultCardColors,
                border = resolvedBorder,
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
            ) {
                if (item.customComposable != null) {
                    item.customComposable.invoke()
                } else {
                    Material3MenuItemRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun Material3MenuItemRow(
    item: Material3MenuItemData
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        item.icon?.let { icon ->
            icon()
            Spacer(modifier = Modifier.width(16.dp))
        }

        Column(
            modifier = Modifier.weight(1f)
        ) {
            ProvideTextStyle(MaterialTheme.typography.titleMedium) {
                item.title?.invoke()
            }

            item.description?.let { desc ->
                Spacer(modifier = Modifier.height(2.dp))
                ProvideTextStyle(
                    MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
                ) {
                    desc()
                }
            }
        }
        item.trailingContent?.let { trailing ->
            Spacer(modifier = Modifier.width(8.dp))
            trailing()
        }
    }
}

data class Material3MenuItemData(
    val icon: (@Composable () -> Unit)? = null,
    val title: (@Composable () -> Unit)? = null,
    val description: (@Composable () -> Unit)? = null,
    val onClick: (() -> Unit)? = null,
    val cardColors: CardColors? = null,
    val trailingContent: (@Composable () -> Unit)? = null,
    val customComposable: (@Composable () -> Unit)? = null
)
