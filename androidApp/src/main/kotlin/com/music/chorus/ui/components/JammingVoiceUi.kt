@file:Suppress("DEPRECATION")

package pushkar.chorus.music.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HeadsetOff
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing

private val DiscordRed = Color(0xFFDA373C)
private val DiscordGreen = Color(0xFF23A559)

/**
 * Compact, theme-aware "BETA" pill shared across Jamming header, Settings, and Voice Chat.
 */
@Composable
fun JammingBetaBadge(
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tint = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    Surface(
        shape = CircleShape,
        color = tint.copy(alpha = 0.14f),
        border = BorderStroke(0.8.dp, tint.copy(alpha = 0.45f)),
        modifier = modifier,
    ) {
        Text(
            text = "BETA",
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.6.sp,
            color = tint,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/**
 * Discord Mobile-inspired floating voice pill bar:
 * - Disconnected: sleek "Join Voice" CTA + NC pill preview
 * - Connected: Audio Output + Mic (slash + wobble) + Deafen (slash + wobble) + NC pill + Leave red
 */
@Composable
fun JammingVoicePillBar(
    isConnected: Boolean,
    isMuted: Boolean,
    isDeafened: Boolean,
    noiseCancelEnabled: Boolean,
    activeOutput: VoiceAudioOutput,
    onJoinVoice: () -> Unit,
    onLeaveVoice: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onToggleNoiseCancel: () -> Unit,
    onOpenOutputSheet: () -> Unit,
    onOpenVoiceSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    val border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border)
    else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

    Surface(
        shape = CircleShape,
        color = if (hasWash) Color.Transparent else containerColor,
        border = border,
        shadowElevation = if (isConnected) 4.dp else 0.dp,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = containerColor,
                        shape = CircleShape,
                        isPrimary = false,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        if (!isConnected) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "Voice Chat",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            JammingBetaBadge()
                        }
                        Text(
                            text = "Talk live while you listen",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                            .clickable { onOpenVoiceSettings() },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Room settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = if (isNothing) NothingRed else DiscordGreen,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { onJoinVoice() },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Call,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = "Join",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = Color.White,
                            )
                        }
                    }
                }
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            ) {
                // 1. Audio Output Selector
                val routeIcon = when (activeOutput.kind) {
                    VoiceOutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
                    VoiceOutputKind.WIRED -> Icons.Rounded.Headphones
                    VoiceOutputKind.EARPIECE -> Icons.Rounded.Phone
                    VoiceOutputKind.SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
                }
                Box {
                    WobblyVoiceIconButton(
                        icon = routeIcon,
                        contentDescription = "Select audio output",
                        isActiveOff = false,
                        onClick = onOpenOutputSheet,
                    )
                    if (activeOutput.kind == VoiceOutputKind.BLUETOOTH || activeOutput.kind == VoiceOutputKind.WIRED) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(DiscordGreen),
                        )
                    }
                }

                // 2. Mic Mute / Unmute (animated red slash + wobble)
                WobblyVoiceIconButton(
                    icon = Icons.Rounded.Mic,
                    contentDescription = if (isMuted) "Unmute microphone" else "Mute microphone",
                    isActiveOff = isMuted,
                    onClick = onToggleMute,
                )

                // 3. Deafen / Undeafen (animated red slash + wobble)
                WobblyVoiceIconButton(
                    icon = Icons.Rounded.Headphones,
                    contentDescription = if (isDeafened) "Undeafen" else "Deafen",
                    isActiveOff = isDeafened,
                    onClick = onToggleDeafen,
                )

                // 4. Noise Cancel ("NC") pill right inside the bar
                val ncBg by animateColorAsState(
                    targetValue = if (noiseCancelEnabled) DiscordGreen.copy(alpha = 0.18f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                    label = "ncBg",
                )
                val ncText by animateColorAsState(
                    targetValue = if (noiseCancelEnabled) Color(0xFF4ADE80)
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    label = "ncText",
                )
                Surface(
                    shape = CircleShape,
                    color = ncBg,
                    border = BorderStroke(
                        1.dp,
                        if (noiseCancelEnabled) DiscordGreen.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .clip(CircleShape)
                        .clickable { onToggleNoiseCancel() },
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 12.dp),
                    ) {
                        Text(
                            text = "NC",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = ncText,
                        )
                    }
                }

                // 5. Voice Settings (⋮) + Leave Voice (red)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                            .clickable { onOpenVoiceSettings() },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Room settings",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(DiscordRed)
                            .clickable { onLeaveVoice() },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CallEnd,
                            contentDescription = "Leave voice",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WobblyVoiceIconButton(
    icon: ImageVector,
    contentDescription: String,
    isActiveOff: Boolean,
    onClick: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val wobble = remember { Animatable(0f) }
    val slashProgress by animateFloatAsState(
        targetValue = if (isActiveOff) 1f else 0f,
        animationSpec = ChorusMotion.dockFadeSpec(),
        label = "voiceSlash",
    )
    val bgColor by animateColorAsState(
        targetValue = if (isActiveOff) Color.White else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        label = "voiceBtnBg",
    )
    val iconTint by animateColorAsState(
        targetValue = if (isActiveOff) Color(0xFF1C1F2E) else MaterialTheme.colorScheme.onSurface,
        label = "voiceBtnTint",
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .graphicsLayer {
                rotationZ = wobble.value * 11f
                val s = 1f + kotlin.math.abs(wobble.value) * 0.08f
                scaleX = s
                scaleY = s
            }
            .clip(CircleShape)
            .background(bgColor)
            .clickable {
                onClick()
                scope.launch {
                    wobble.snapTo(-1f)
                    wobble.animateTo(0f, ChorusMotion.voiceIconWiggleSpec())
                }
            },
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(19.dp),
        )
        if (slashProgress > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                val endX = size.width * slashProgress
                val endY = size.height * slashProgress
                drawLine(
                    color = DiscordRed,
                    start = Offset(0f, 0f),
                    end = Offset(endX, endY),
                    strokeWidth = 2.6.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}

/**
 * Discord mobile-style "Select Audio Output" modal bottom sheet.
 * Lists connected Bluetooth/wired earphones, Speaker, Phone earpiece, and optional Use Phone Mic toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectAudioOutputSheet(
    outputs: List<VoiceAudioOutput>,
    activeOutput: VoiceAudioOutput,
    usePhoneMic: Boolean,
    onSelect: (VoiceAudioOutput) -> Unit,
    onToggleUsePhoneMic: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasHeadset = activeOutput.kind == VoiceOutputKind.BLUETOOTH || activeOutput.kind == VoiceOutputKind.WIRED

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "Select Audio Output",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Where should Jamming voice play?",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))

            outputs.forEach { output ->
                val selected = output.id == activeOutput.id
                val icon = when (output.kind) {
                    VoiceOutputKind.BLUETOOTH -> Icons.Rounded.Bluetooth
                    VoiceOutputKind.WIRED -> Icons.Rounded.Headphones
                    VoiceOutputKind.EARPIECE -> Icons.Rounded.Phone
                    VoiceOutputKind.SPEAKER -> Icons.AutoMirrored.Rounded.VolumeUp
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    border = if (selected) BorderStroke(1.2.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            onSelect(output)
                            onDismiss()
                        },
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)),
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = output.label,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = output.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (output.kind == VoiceOutputKind.BLUETOOTH || output.kind == VoiceOutputKind.WIRED) {
                                    Color(0xFF4ADE80)
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            )
                        }
                        if (selected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            }

            if (hasHeadset) {
                Spacer(Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Use Phone Mic",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Hear on earphones, speak via phone mic",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = usePhoneMic,
                        onCheckedChange = { onToggleUsePhoneMic() },
                    )
                }
            }
        }
    }
}

/**
 * Overall "In-Room Settings" sheet for Jamming rooms:
 * - Chat & Alerts (room sounds, notification mode, floating bubble)
 * - Voice Chat [BETA] (noise cancel, auto-duck, start muted)
 * - Host Permissions (visible & editable only when you are the Host)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InRoomSettingsSheet(
    isHost: Boolean,
    roomSoundsEnabled: Boolean,
    notificationMode: pushkar.chorus.music.constants.JammingNotificationMode,
    floatingBubbleEnabled: Boolean,
    noiseCancel: Boolean,
    autoDuckMusic: Boolean,
    startMutedOnJoin: Boolean,
    requireHostApproval: Boolean,
    allowMembersToSpeak: Boolean,
    allowMembersPlayPause: Boolean = true,
    allowMembersDj: Boolean = false,
    shareHostAudioFx: Boolean = false,
    followHostAudioFx: Boolean = true,
    onToggleRoomSounds: (Boolean) -> Unit,
    onCycleNotificationMode: () -> Unit,
    onToggleFloatingBubble: (Boolean) -> Unit,
    onToggleNoiseCancel: (Boolean) -> Unit,
    onToggleAutoDuck: (Boolean) -> Unit,
    onToggleStartMuted: (Boolean) -> Unit,
    onToggleRequireApproval: (Boolean) -> Unit,
    onToggleAllowMembersSpeak: (Boolean) -> Unit,
    onToggleAllowMembersPlayPause: (Boolean) -> Unit = {},
    onToggleAllowMembersDj: (Boolean) -> Unit = {},
    onToggleShareHostAudioFx: (Boolean) -> Unit = {},
    onToggleFollowHostAudioFx: (Boolean) -> Unit = {},
    onDismiss: () -> Unit,
    voiceOnly: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                text = if (voiceOnly) "Voice Settings" else "Room Settings",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            if (!voiceOnly) {
            Text(
                text = "Chat & Alerts",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            VoiceSheetToggleRow(
                title = "Room join / leave sounds",
                subtitle = "Soft chimes for room & voice events",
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
            VoiceSheetToggleRow(
                title = "Floating bubble (minimized)",
                subtitle = "Show chat bubble only when app is minimized",
                checked = floatingBubbleEnabled,
                onCheckedChange = onToggleFloatingBubble,
            )

            Spacer(Modifier.height(2.dp))
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Voice Chat",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                JammingBetaBadge()
            }
            VoiceSheetToggleRow(
                title = "Noise cancellation",
                subtitle = "Keep your voice clear over background noise",
                checked = noiseCancel,
                onCheckedChange = onToggleNoiseCancel,
            )
            VoiceSheetToggleRow(
                title = "Auto-duck music when speaking",
                subtitle = "Lower song to 40% while friends talk",
                checked = autoDuckMusic,
                onCheckedChange = onToggleAutoDuck,
            )
            VoiceSheetToggleRow(
                title = "Start muted on join",
                subtitle = "Enter voice chat with mic muted",
                checked = startMutedOnJoin,
                onCheckedChange = onToggleStartMuted,
            )

            if (isHost) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Host Permissions",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (MaterialTheme.isNothingTheme) NothingRed else MaterialTheme.colorScheme.primary,
                )
                if (!voiceOnly) {
                    VoiceSheetToggleRow(
                        title = "Require host approval",
                        subtitle = "Approve friends before they join your room",
                        checked = requireHostApproval,
                        onCheckedChange = onToggleRequireApproval,
                    )
                    VoiceSheetToggleRow(
                        title = "DJ permissions (Members)",
                        subtitle = "Let everyone play/pause, seek, skip & play songs",
                        checked = allowMembersDj,
                        onCheckedChange = onToggleAllowMembersDj,
                    )
                    VoiceSheetToggleRow(
                        title = "Share Host Audio Lab (EQ / FX)",
                        subtitle = "Stream your Reverb, 8D, 360° & Widener live (temp only)",
                        checked = shareHostAudioFx,
                        onCheckedChange = onToggleShareHostAudioFx,
                    )
                }
                VoiceSheetToggleRow(
                    title = "Allow members to speak",
                    subtitle = "Off = listen-only room (long-tap member to mute/deafen)",
                    checked = allowMembersToSpeak,
                    onCheckedChange = onToggleAllowMembersSpeak,
                )
            } else if (!voiceOnly) {
                Spacer(Modifier.height(2.dp))
                VoiceSheetToggleRow(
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
private fun VoiceSheetToggleRow(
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
 * Host-only long-tap sheet for muting or deafening a specific member in Voice Chat.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HostMemberVoiceSheet(
    username: String,
    isMutedByHost: Boolean,
    isDeafenedByHost: Boolean,
    isDjByHost: Boolean = false,
    onToggleMute: () -> Unit,
    onToggleDeafen: () -> Unit,
    onToggleDj: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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
                text = "Host Voice Moderation",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onToggleMute()
                        onDismiss()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Icon(
                        imageVector = if (isMutedByHost) Icons.Rounded.Mic else Icons.Rounded.MicOff,
                        contentDescription = null,
                        tint = if (isMutedByHost) DiscordGreen else DiscordRed,
                    )
                    Text(
                        text = if (isMutedByHost) "Unmute member" else "Mute member",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onToggleDeafen()
                        onDismiss()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Icon(
                        imageVector = if (isDeafenedByHost) Icons.Rounded.Headphones else Icons.Rounded.HeadsetOff,
                        contentDescription = null,
                        tint = if (isDeafenedByHost) DiscordGreen else DiscordRed,
                    )
                    Text(
                        text = if (isDeafenedByHost) "Undeafen member" else "Deafen member",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onToggleDj()
                        onDismiss()
                    },
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (isDjByHost) DiscordGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column {
                        Text(
                            text = if (isDjByHost) "Remove DJ song permission" else "Allow DJ (Change & play songs)",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "Let this member skip, seek & play songs",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
