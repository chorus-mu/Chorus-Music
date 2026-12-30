@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SplitButtonDefaults
import androidx.compose.material3.SplitButtonLayout
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.PlaylistSongSortType
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@Composable
inline fun <reified T : Enum<T>> SortHeader(
    sortType: T,
    sortDescending: Boolean,
    crossinline onSortTypeChange: (T) -> Unit,
    crossinline onSortDescendingChange: (Boolean) -> Unit,
    crossinline sortTypeText: (T) -> Int,
    modifier: Modifier = Modifier,
    showDescending: Boolean? = true,
) {
    var menuExpanded by remember { mutableStateOf(false) }

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val displayDescending = showDescending == true && sortType != PlaylistSongSortType.CUSTOM

    SplitButtonLayout(
        leadingButton = {
            SplitButtonDefaults.LeadingButton(
                onClick = { menuExpanded = !menuExpanded },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    contentColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                ),
                border = if (isNothing) BorderStroke(nothingTokens.borderWidth, nothingTokens.border) else null,
                modifier = Modifier
                    .widthIn(min = 120.dp)
            ) {
                Text(
                    text = if (isNothing) stringResource(sortTypeText(sortType)).uppercase() else stringResource(sortTypeText(sortType)),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        trailingButton = {
            if (displayDescending) {
                val description = "Toggle sort order"
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text(description) } },
                    state = rememberTooltipState(),
                ) {
                    if (isNothing) {
                        val fixedTrailingShape = RoundedCornerShape(
                            topStart = 4.dp,
                            bottomStart = 4.dp,
                            topEnd = 12.dp,
                            bottomEnd = 12.dp,
                        )
                        androidx.compose.material3.Surface(
                            onClick = { onSortDescendingChange(!sortDescending) },
                            shape = fixedTrailingShape,
                            color = nothingTokens.surface1,
                            contentColor = nothingTokens.textPrimary,
                            border = BorderStroke(nothingTokens.borderWidth, nothingTokens.border),
                            modifier = Modifier
                                .size(width = 40.dp, height = 40.dp)
                                .semantics {
                                    stateDescription = if (sortDescending) "Descending" else "Ascending"
                                    contentDescription = description
                                },
                        ) {
                            androidx.compose.foundation.layout.Box(
                                contentAlignment = androidx.compose.ui.Alignment.Center,
                            ) {
                                val rotation: Float by animateFloatAsState(
                                    targetValue = if (sortDescending) 180f else 0f,
                                    label = "Trailing Icon Rotation",
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    modifier = Modifier
                                        .size(SplitButtonDefaults.TrailingIconSize)
                                        .graphicsLayer {
                                            this.rotationZ = rotation
                                        },
                                    contentDescription = null,
                                )
                            }
                        }
                    } else {
                        SplitButtonDefaults.TrailingButton(
                            checked = sortDescending,
                            onCheckedChange = { onSortDescendingChange(it) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier
                                .semantics {
                                    stateDescription = if (sortDescending) "Descending" else "Ascending"
                                    contentDescription = description
                                },
                        ) {
                            val rotation: Float by animateFloatAsState(
                                targetValue = if (sortDescending) 180f else 0f,
                                label = "Trailing Icon Rotation",
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                modifier = Modifier
                                    .size(SplitButtonDefaults.TrailingIconSize)
                                    .graphicsLayer {
                                        this.rotationZ = rotation
                                    },
                                contentDescription = null,
                            )
                        }
                    }
                }
            } else {
                if (isNothing) {
                    val fixedMenuShape = RoundedCornerShape(
                        topStart = 4.dp,
                        bottomStart = 4.dp,
                        topEnd = 12.dp,
                        bottomEnd = 12.dp,
                    )
                    androidx.compose.material3.Surface(
                        onClick = { menuExpanded = !menuExpanded },
                        shape = fixedMenuShape,
                        color = nothingTokens.surface1,
                        contentColor = nothingTokens.textPrimary,
                        border = BorderStroke(nothingTokens.borderWidth, nothingTokens.border),
                        modifier = Modifier
                            .size(width = 40.dp, height = 40.dp)
                            .semantics {
                                stateDescription = if (menuExpanded) "Expanded" else "Collapsed"
                                contentDescription = "Show sort options"
                            },
                    ) {
                        androidx.compose.foundation.layout.Box(
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            val rotation: Float by animateFloatAsState(
                                targetValue = if (menuExpanded) 180f else 0f,
                                label = "Trailing Icon Rotation",
                            )
                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                modifier = Modifier
                                    .size(SplitButtonDefaults.TrailingIconSize)
                                    .graphicsLayer {
                                        this.rotationZ = rotation
                                    },
                                contentDescription = null,
                            )
                        }
                    }
                } else {
                    SplitButtonDefaults.TrailingButton(
                        checked = menuExpanded,
                        onCheckedChange = { menuExpanded = it },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        ),
                        modifier = Modifier
                            .semantics {
                                stateDescription = if (menuExpanded) "Expanded" else "Collapsed"
                                contentDescription = "Show sort options"
                            },
                    ) {
                        val rotation: Float by animateFloatAsState(
                            targetValue = if (menuExpanded) 180f else 0f,
                            label = "Trailing Icon Rotation",
                        )
                        Icon(
                            imageVector = Icons.Filled.KeyboardArrowDown,
                            modifier = Modifier
                                .size(SplitButtonDefaults.TrailingIconSize)
                                .graphicsLayer {
                                    this.rotationZ = rotation
                                },
                            contentDescription = null,
                        )
                    }
                }
            }
        },
        modifier = modifier.padding(vertical = 8.dp)
    )

    DropdownMenu(
        expanded = menuExpanded,
        onDismissRequest = { menuExpanded = false },
        shape = RoundedCornerShape(16.dp),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        modifier = Modifier.widthIn(min = 172.dp),
    ) {
        enumValues<T>().forEach { type ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = stringResource(sortTypeText(type)),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Normal,
                    )
                },
                trailingIcon = {
                    Icon(
                        painter = painterResource(
                            if (sortType == type) R.drawable.radio_button_checked
                            else R.drawable.radio_button_unchecked
                        ),
                        contentDescription = null,
                    )
                },
                onClick = {
                    onSortTypeChange(type)
                    menuExpanded = false
                },
            )
        }
    }
}
