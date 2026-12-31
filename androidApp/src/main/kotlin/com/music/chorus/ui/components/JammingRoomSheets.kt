package pushkar.chorus.music.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import pushkar.chorus.music.ui.component.rememberExpandedSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash

private val KickRed = Color(0xFFDA373C)

/**
 * In-room settings modal bottom sheet for Jamming rooms (alerts, bubble, host permissions, audio FX).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InRoomSettingsSheet(
    isHost: Boolean,
    roomSoundsEnabled: Boolean,
    notificationMode: pushkar.chorus.music.constants.JammingNotificationMode,
    floatingBubbleEnabled: Boolean,
    @Suppress("UNUSED_PARAMETER") noiseCancel: Boolean = false,
    @Suppress("UNUSED_PARAMETER") autoDuckMusic: Boolean = false,
    @Suppress("UNUSED_PARAMETER") startMutedOnJoin: Boolean = false,
    requireHostApproval: Boolean,
    @Suppress("UNUSED_PARAMETER") allowMembersToSpeak: Boolean = false,
    @Suppress("UNUSED_PARAMETER") allowMembersPlayPause: Boolean = true,
    allowMembersDj: Boolean = false,
    shareHostAudioFx: Boolean = false,
    followHostAudioFx: Boolean = true,
    onToggleRoomSounds: (Boolean) -> Unit,
    onCycleNotificationMode: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleNoiseCancel: (Boolean) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleAutoDuck: (Boolean) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleStartMuted: (Boolean) -> Unit = {},
    onToggleRequireApproval: (Boolean) -> Unit,
    @Suppress("UNUSED_PARAMETER") onToggleAllowMembersSpeak: (Boolean) -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleAllowMembersPlayPause: (Boolean) -> Unit = {},
    onToggleAllowMembersDj: (Boolean) -> Unit = {},
    onToggleShareHostAudioFx: (Boolean) -> Unit = {},
    onToggleFollowHostAudioFx: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    @Suppress("UNUSED_PARAMETER") voiceOnly: Boolean = false,
) {
    val sheetState = rememberExpandedSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Room Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            Text(
                text = "Chat & Alerts",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RoomSheetToggleRow(
                title = "Room join / leave sounds",
                subtitle = "Soft chimes for room events",
                checked = roomSoundsEnabled,
                onCheckedChange = onToggleRoomSounds,
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { onCycleNotificationMode() },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Background notifications",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Tap to switch All / @Mentions / Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = when (notificationMode) {
                                pushkar.chorus.music.constants.JammingNotificationMode.ALL -> "All"
                                pushkar.chorus.music.constants.JammingNotificationMode.MENTIONS -> "@Mentions"
                                pushkar.chorus.music.constants.JammingNotificationMode.OFF -> "Off"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            RoomSheetToggleRow(
                title = "Floating bubble (minimized)",
                subtitle = "Show chat bubble only when app is minimized",
                checked = floatingBubbleEnabled,
                onCheckedChange = onToggleFloatingBubble,
            )

            if (isHost) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Host Permissions",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (MaterialTheme.isNothingTheme) NothingRed else MaterialTheme.colorScheme.primary,
                )
                RoomSheetToggleRow(
                    title = "Require host approval",
                    subtitle = "Approve friends before they join your room",
                    checked = requireHostApproval,
                    onCheckedChange = onToggleRequireApproval,
                )
                RoomSheetToggleRow(
                    title = "DJ permissions (Members)",
                    subtitle = "Let everyone play/pause, seek, skip & play songs",
                    checked = allowMembersDj,
                    onCheckedChange = onToggleAllowMembersDj,
                )
                RoomSheetToggleRow(
                    title = "Share Host Audio Lab (EQ / FX)",
                    subtitle = "Stream your Reverb, 8D, 360° & Widener live (temp only)",
                    checked = shareHostAudioFx,
                    onCheckedChange = onToggleShareHostAudioFx,
                )
            } else {
                Spacer(Modifier.height(2.dp))
                RoomSheetToggleRow(
                    title = "Listen with Host's Audio Lab",
                    subtitle = "Temporarily hear the host's FX without changing your settings",
                    checked = followHostAudioFx,
                    onCheckedChange = onToggleFollowHostAudioFx,
                )
            }
        }
    }
}

@Composable
private fun RoomSheetToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val rowShape = RoundedCornerShape(14.dp)
    val rowBase = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    Surface(
        shape = rowShape,
        color = if (hasWash) Color.Transparent else rowBase,
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .then(
                if (hasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = rowBase,
                        shape = rowShape,
                        isPrimary = false,
                    )
                } else {
                    Modifier
                }
            )
            .clickable { onCheckedChange(!checked) },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                Text(text = subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

/**
 * Host-only member permissions sheet (DJ permissions toggle, Transfer Host, Kick).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostMemberVoiceSheet(
    username: String,
    @Suppress("UNUSED_PARAMETER") isMutedByHost: Boolean = false,
    @Suppress("UNUSED_PARAMETER") isDeafenedByHost: Boolean = false,
    isDjByHost: Boolean = false,
    @Suppress("UNUSED_PARAMETER") onToggleMute: () -> Unit = {},
    @Suppress("UNUSED_PARAMETER") onToggleDeafen: () -> Unit = {},
    onToggleDj: () -> Unit = {},
    onTransferHost: (() -> Unit)? = null,
    onKick: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberExpandedSheetState()
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = username,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Member Permissions",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            RoomSheetToggleRow(
                title = "DJ permissions",
                subtitle = "Let this member skip, seek & play songs",
                checked = isDjByHost,
                onCheckedChange = { onToggleDj() },
            )
            if (onTransferHost != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onTransferHost()
                            onDismiss()
                        },
                ) {
                    Text(
                        text = "Transfer host",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
            if (onKick != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = KickRed.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                            onKick()
                            onDismiss()
                        },
                ) {
                    Text(
                        text = "Kick member",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = KickRed,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}
