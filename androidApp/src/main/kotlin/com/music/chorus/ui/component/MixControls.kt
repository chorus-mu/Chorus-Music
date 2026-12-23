package pushkar.chorus.music.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixPickBestKey
import com.music.chorus.sync.ChorusSyncManager
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberPreference

/**
 * Unified production Mix card for Queue.
 * Turning Mix ON opens [MixStartDialog] so the listener chooses tempo/key smart ordering
 * before enabling transitions; turning Mix OFF disables immediately.
 */
@Composable
fun MixQueueCard(
    modifier: Modifier = Modifier,
) {
    val (mixOn, setMixOn) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    val (pickBest, setPickBest) = rememberPreference(DjMixPickBestKey, defaultValue = true)
    val ltState by ChorusSyncManager.ltState.collectAsState()
    val allowed = ltState.role != LtRole.GUEST
    var confirming by remember { mutableStateOf(false) }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme

    Surface(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 20.dp),
        color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
        border = if (isNothing) BorderStroke(1.dp, tokens.border) else BorderStroke(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        Column(
            modifier = Modifier
                .animateContentSize()
                .padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isNothing && mixOn -> NothingRed.copy(alpha = 0.16f)
                        isNothing -> tokens.surface2
                        mixOn -> colors.primaryContainer
                        else -> colors.surfaceVariant
                    },
                    modifier = Modifier.size(38.dp),
                ) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(
                            painter = painterResource(R.drawable.equalizer),
                            contentDescription = null,
                            tint = when {
                                isNothing && mixOn -> NothingRed
                                isNothing -> tokens.textPrimary
                                mixOn -> colors.onPrimaryContainer
                                else -> colors.onSurfaceVariant
                            },
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNothing) "MIX" else "Mix",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                    )
                    Text(
                        text = if (allowed) {
                            "Seamless beat- and energy-matched transitions across every track (this listening only)."
                        } else {
                            "Paused while following a Jamming room host."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = mixOn && allowed,
                    enabled = allowed,
                    onCheckedChange = { checked ->
                        if (checked) {
                            confirming = true
                        } else {
                            setMixOn(false)
                        }
                    },
                )
            }

            AnimatedVisibility(visible = mixOn && allowed) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pick best next song",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = if (isNothing) tokens.textPrimary else colors.onSurface,
                            )
                            Text(
                                text = "Orders upcoming tracks by tempo, key, and energy.",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = pickBest,
                            onCheckedChange = setPickBest,
                        )
                    }
                }
            }
        }
    }

    if (confirming) {
        MixStartDialog(
            onDismiss = { confirming = false },
            onStart = { best ->
                confirming = false
                setPickBest(best)
                setMixOn(true)
            },
        )
    }
}

/**
 * Confirmation modal shown when turning Mix ON.
 * Clean, production-ready copy (no Beta tag, no "some transitions may not sound right yet" notice).
 */
@Composable
fun MixStartDialog(
    onDismiss: () -> Unit,
    onStart: (pickBest: Boolean) -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
            border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
            tonalElevation = if (isNothing) 0.dp else 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isNothing) tokens.surface2 else colors.primaryContainer,
                        border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                        modifier = Modifier.size(44.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(
                                painter = painterResource(R.drawable.equalizer),
                                contentDescription = null,
                                tint = if (isNothing) NothingRed else colors.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Text(
                        text = if (isNothing) "MIX" else "Mix",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "Mix on. Also play next, among the coming songs, the one that mixes best (tempo and key)?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isNothing) tokens.textPrimary else colors.onSurface,
                )

                Spacer(modifier = Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNothing) tokens.surface2 else colors.surfaceContainer,
                    border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(12.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.info),
                            contentDescription = null,
                            tint = if (isNothing) NothingRed else colors.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Mix analyzes upcoming songs ahead of time so transitions stay smooth. This uses extra data and battery on mobile data.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Button(
                    onClick = { onStart(true) },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isNothing) NothingRed else colors.primary,
                        contentColor = Color.White,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Yes, pick the best",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { onStart(false) },
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isNothing) tokens.border else colors.outline,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "No, keep the order",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                    )
                }
            }
        }
    }
}
