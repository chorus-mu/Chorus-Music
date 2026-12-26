package pushkar.chorus.music.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import kotlin.math.roundToInt

/**
 * Expandable Mix control card sitting cleanly below the Queue's 3-button Shuffle/Repeat/Radio row.
 * Supports Default M3, Monochrome, and Nothing OS cleanly (no BETA badge).
 */
@Composable
fun MixQueueSwitches(
    enabled: Boolean,
    pickBestNext: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTogglePickBest: (Boolean) -> Unit,
    analyzedCount: Int = 0,
    totalCount: Int = 0,
    currentBpm: Float? = null,
    currentKey: String? = null,
    nextBpm: Float? = null,
    nextKey: String? = null,
    isInlineFluid: Boolean = false,
    onBackgroundColor: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    val (dualDeckEnabled, onToggleDualDeck) = pushkar.chorus.music.utils.rememberPreference(
        pushkar.chorus.music.constants.DjMixDualDeckKey,
        defaultValue = false,
    )
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val useFrosted = isInlineFluid && !isNothing
    val cardColor = when {
        isNothing -> tokens.surface1
        useFrosted -> onBackgroundColor.copy(alpha = 0.08f)
        else -> colors.surfaceContainerHigh
    }
    val cardBorder = when {
        isNothing -> BorderStroke(tokens.borderWidth, tokens.border)
        useFrosted -> BorderStroke(0.5.dp, onBackgroundColor.copy(alpha = 0.14f))
        else -> BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f))
    }
    val primaryTextColor = when {
        isNothing -> tokens.textPrimary
        useFrosted -> onBackgroundColor
        else -> colors.onSurface
    }
    val secondaryTextColor = when {
        isNothing -> tokens.textSecondary
        useFrosted -> onBackgroundColor.copy(alpha = 0.7f)
        else -> colors.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else if (useFrosted) 16.dp else 20.dp),
        color = cardColor,
        border = cardBorder,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                horizontal = if (useFrosted) 12.dp else 16.dp,
                vertical = if (useFrosted) 4.dp else 6.dp,
            ),
    ) {
        Column(
            modifier = Modifier
                .animateContentSize()
                .padding(
                    horizontal = if (useFrosted) 12.dp else 14.dp,
                    vertical = if (useFrosted) 8.dp else 12.dp,
                ),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(if (useFrosted) 10.dp else 12.dp),
                    color = when {
                        isNothing -> if (enabled) NothingRed.copy(alpha = 0.16f) else tokens.surface2
                        useFrosted -> onBackgroundColor.copy(alpha = if (enabled) 0.22f else 0.12f)
                        else -> if (enabled) colors.primaryContainer else colors.surfaceContainer
                    },
                    border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                    modifier = Modifier.size(if (useFrosted) 32.dp else 38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(R.drawable.ic_mix_wave),
                            contentDescription = "Mix",
                            tint = when {
                                isNothing -> if (enabled) NothingRed else tokens.textSecondary
                                useFrosted -> onBackgroundColor
                                else -> if (enabled) colors.onPrimaryContainer else colors.onSurfaceVariant
                            },
                            modifier = Modifier.size(if (useFrosted) 17.dp else 20.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNothing) "MIX" else "Mix",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = primaryTextColor,
                    )
                    if (!useFrosted || enabled) {
                        Text(
                            text = if (enabled) "Blending transitions smoothly" else "Seamless beat-matched transitions",
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryTextColor,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleEnabled,
                    colors = if (isNothing) {
                        SwitchDefaults.colors(
                            checkedThumbColor = tokens.canvas,
                            checkedTrackColor = NothingRed,
                            uncheckedThumbColor = tokens.textSecondary,
                            uncheckedTrackColor = tokens.surface2,
                            uncheckedBorderColor = tokens.border,
                        )
                    } else {
                        SwitchDefaults.colors()
                    },
                )
            }

            AnimatedVisibility(
                visible = enabled,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        color = if (isNothing) tokens.border.copy(alpha = 0.6f) else colors.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainer,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                Icon(
                                    painter = painterResource(R.drawable.shuffle),
                                    contentDescription = null,
                                    tint = if (isNothing) tokens.textSecondary else colors.primary,
                                    modifier = Modifier.size(17.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pick the best next song",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isNothing) tokens.textPrimary else colors.onSurface,
                            )
                            Text(
                                text = "Orders queue by flow and energy",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = pickBestNext,
                            onCheckedChange = onTogglePickBest,
                            colors = if (isNothing) {
                                SwitchDefaults.colors(
                                    checkedThumbColor = tokens.canvas,
                                    checkedTrackColor = NothingRed,
                                    uncheckedThumbColor = tokens.textSecondary,
                                    uncheckedTrackColor = tokens.surface2,
                                    uncheckedBorderColor = tokens.border,
                                )
                            } else {
                                SwitchDefaults.colors()
                            },
                        )
                    }

                    HorizontalDivider(
                        color = if (isNothing) tokens.border.copy(alpha = 0.6f) else colors.outlineVariant.copy(alpha = 0.4f),
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dual-Deck Crossfade",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isNothing) tokens.textPrimary else colors.onSurface,
                            )
                            Text(
                                text = "Stronger overlap bass-swap (more RAM/battery; auto-fallback on low-end)",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = dualDeckEnabled,
                            onCheckedChange = onToggleDualDeck,
                            colors = if (isNothing) {
                                SwitchDefaults.colors(
                                    checkedThumbColor = tokens.canvas,
                                    checkedTrackColor = NothingRed,
                                    uncheckedThumbColor = tokens.textSecondary,
                                    uncheckedTrackColor = tokens.surface2,
                                    uncheckedBorderColor = tokens.border,
                                )
                            } else {
                                SwitchDefaults.colors()
                            },
                        )
                    }

                    if (totalCount > 0) {
                        val fraction = (analyzedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f)
                        val pct = (fraction * 100f).roundToInt()
                        Spacer(Modifier.height(10.dp))
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainer,
                            border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = if (analyzedCount >= totalCount) {
                                            "Ready ($totalCount/$totalCount tracks)"
                                        } else {
                                            "Analyzing queue ($analyzedCount/$totalCount)"
                                        },
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                    )
                                    Text(
                                        text = "$pct%",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isNothing) NothingRed else colors.primary,
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                ChorusProgressBar(
                                    progress = fraction,
                                    activeColor = if (isNothing) NothingRed else colors.primary,
                                    trackColor = (if (isNothing) tokens.border else colors.outlineVariant).copy(alpha = 0.45f),
                                    height = 4.dp,
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(999.dp)),
                                )
                                if (currentBpm != null && currentKey != null) {
                                    Spacer(Modifier.height(6.dp))
                                    val nextText = if (nextBpm != null && nextKey != null) {
                                        "  →  ${nextBpm.toInt()} BPM · $nextKey"
                                    } else ""
                                    Text(
                                        text = "${currentBpm.toInt()} BPM · $currentKey$nextText",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
