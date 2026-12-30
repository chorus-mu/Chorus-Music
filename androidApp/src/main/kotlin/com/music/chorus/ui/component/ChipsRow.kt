package pushkar.chorus.music.ui.component

import android.annotation.SuppressLint
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.screens.OptionStats
import pushkar.chorus.music.ui.theme.NothingTextStyles
import androidx.compose.foundation.background
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.LocalMultiColorIntensity
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.pillWashBrush
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun <E> ChipsRow(
    chips: List<Pair<E, String>>,
    currentValue: E,
    onValueUpdate: (E) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp)
                .horizontalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Spacer(Modifier.width(12.dp))

        if (leadingContent != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.align(Alignment.CenterVertically).padding(end = 8.dp),
            ) {
                leadingContent()
            }
        }

        chips.forEach { (value, label) ->
            val isSelected = currentValue == value

            val cornerRadius by animateDpAsState(
                targetValue = if (isSelected) 20.dp else 8.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "corner_radius"
            )
            // Keep the exact same bouncy spring morph in Nothing OS as in Default mode
            val chipShape = RoundedCornerShape(cornerRadius)

            FilterChip(
                label = {
                    Text(
                        text = if (isNothing) label.uppercase() else label,
                        style = if (isNothing) NothingTextStyles.monoBadge else MaterialTheme.typography.labelLarge,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Normal
                    )
                },
                selected = isSelected,
                colors = if (isNothing) {
                    FilterChipDefaults.filterChipColors(
                        containerColor = nothingTokens.surface1,
                        labelColor = nothingTokens.textSecondary,
                        selectedContainerColor = nothingTokens.accentRed,
                        selectedLabelColor = Color.White,
                        selectedLeadingIconColor = Color.White,
                    )
                } else {
                    val chipWash = LocalGradientWashPreset.current
                    FilterChipDefaults.filterChipColors(
                        containerColor = containerColor,
                        selectedContainerColor = if (chipWash != null) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                    )
                },
                onClick = { onValueUpdate(value) },
                leadingIcon = if (isSelected && !isNothing) {
                    {
                        Icon(
                            imageVector = Icons.Filled.Done,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                        )
                    }
                } else {
                    null
                },
                shape = chipShape,
                border = if (isNothing) {
                    BorderStroke(
                        nothingTokens.borderWidth,
                        if (isSelected) nothingTokens.textPrimary else nothingTokens.border,
                    )
                } else {
                    null
                },
                modifier = Modifier
                    .then(
                        if (!isNothing && isSelected) {
                            val chipWash = LocalGradientWashPreset.current
                            val chipIntensity = LocalMultiColorIntensity.current
                            val isDarkChip = androidx.core.graphics.ColorUtils.calculateLuminance(
                                MaterialTheme.colorScheme.surface.let {
                                    android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
                                },
                            ) < 0.5
                            if (chipWash != null) {
                                Modifier.background(
                                    brush = chipWash.pillWashBrush(
                                        baseColor = MaterialTheme.colorScheme.secondaryContainer,
                                        isDark = isDarkChip,
                                        intensity = chipIntensity,
                                    ),
                                    shape = chipShape,
                                )
                            } else {
                                Modifier
                            }
                        } else {
                            Modifier
                        }
                    )
                    .animateContentSize(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
            )

            Spacer(Modifier.width(8.dp))
        }
    }
}

@SuppressLint("UnusedContentLambdaTargetStateParameter")
@Composable
fun <Int> ChoiceChipsRow(
    chips: List<Pair<Int, String>>,
    options: List<Pair<OptionStats, String>>,
    selectedOption: OptionStats,
    onSelectionChange: (OptionStats) -> Unit,
    currentValue: Int,
    onValueUpdate: (Int) -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    leadingContent: (@Composable () -> Unit)? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    var menuExpanded by remember { mutableStateOf(false) }

    var expandIconDegree by remember { mutableFloatStateOf(0f) }
    val rotationAnimation by animateFloatAsState(
        targetValue = expandIconDegree,
        animationSpec = tween(durationMillis = 400),
        label = "rotation",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
        ) {
            Spacer(Modifier.width(12.dp))
            Box(contentAlignment = Alignment.Center) {
                val optionChipShape = RoundedCornerShape(16.dp)
                FilterChip(
                    selected = false,
                    modifier = Modifier.padding(horizontal = 4.dp),
                    onClick = {
                        menuExpanded = !menuExpanded
                        expandIconDegree -= 180
                    },
                    label = {
                        Text(
                            text = when (selectedOption) {
                                OptionStats.WEEKS -> stringResource(id = R.string.weeks)
                                OptionStats.MONTHS -> stringResource(id = R.string.months)
                                OptionStats.YEARS -> stringResource(id = R.string.years)
                                OptionStats.CONTINUOUS -> stringResource(id = R.string.continuous)
                            },
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            modifier = Modifier.size(FilterChipDefaults.IconSize),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.expand_more),
                            contentDescription = null,
                            modifier = Modifier
                                .graphicsLayer(rotationZ = rotationAnimation),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    shape = optionChipShape,
                    border = if (isNothing) {
                        BorderStroke(nothingTokens.borderWidth, nothingTokens.border)
                    } else {
                        null
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = if (isNothing) nothingTokens.surface1 else containerColor,
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        labelColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.onSurface,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = {
                        menuExpanded = false
                        expandIconDegree += 180
                    },
                    shape = RoundedCornerShape(16.dp),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 0.dp,
                    shadowElevation = 0.dp,
                ) {
                    options.forEach { option ->
                        DropdownMenuItem(
                            text = { Text(text = option.second) },
                            onClick = {
                                onSelectionChange(option.first)
                                expandIconDegree += 180
                                menuExpanded = false
                            },
                        )
                    }
                }
            }

            Box(
                Modifier
                    .height(FilterChipDefaults.Height)
                    .padding(horizontal = 4.dp)
                    .align(Alignment.CenterVertically)
            ) {
                VerticalDivider()
            }

            chips.forEach { (value, label) ->
                val isSelected = currentValue == value

                val cornerRadius by animateDpAsState(
                    targetValue = if (isSelected) 20.dp else 8.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "corner_radius"
                )
                val chipShape = RoundedCornerShape(cornerRadius)

                FilterChip(
                    label = {
                        Text(
                            text = label,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Normal
                        )
                    },
                    selected = isSelected,
                    colors = if (isNothing) {
                        FilterChipDefaults.filterChipColors(
                            containerColor = nothingTokens.surface1,
                            labelColor = nothingTokens.textSecondary,
                            selectedContainerColor = nothingTokens.accentRed,
                            selectedLabelColor = Color.White,
                            selectedLeadingIconColor = Color.White,
                        )
                    } else {
                        FilterChipDefaults.filterChipColors(
                            containerColor = containerColor,
                        )
                    },
                    onClick = { onValueUpdate(value) },
                    leadingIcon = if (isSelected && !isNothing) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Done,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize),
                            )
                        }
                    } else {
                        null
                    },
                    shape = chipShape,
                    border = if (isNothing) {
                        BorderStroke(
                            nothingTokens.borderWidth,
                            if (isSelected) nothingTokens.textPrimary else nothingTokens.border,
                        )
                    } else {
                        null
                    },
                    modifier = Modifier
                        .padding(horizontal = 4.dp)
                        .animateContentSize(
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMedium
                            )
                        )
                )
            }
        }
    }
}
