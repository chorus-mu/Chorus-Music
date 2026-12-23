package com.music.chorus.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.io.ByteArrayOutputStream
import coil3.compose.AsyncImage
import com.music.chorus.sync.ChorusSyncManager
import com.music.chorus.sync.SyncPreferences
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.sync.initialsAndColorFor
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenTogetherSheet(
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val ltState by ChorusSyncManager.ltState.collectAsState()
    val settings by remember { SyncPreferences.observe(context) }.collectAsState(
        initial = com.music.chorus.sync.SyncSettings("", SyncPreferences.defaultDeviceName(), "", "", ""),
    )

    var nameInput by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var avatarInput by remember(settings.avatarUrl) { mutableStateOf(settings.avatarUrl) }
    var codeInput by remember { mutableStateOf("") }
    var requireApproval by remember { mutableStateOf(true) }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val raw = BitmapFactory.decodeStream(stream) ?: return@use
                val scaled = Bitmap.createScaledBitmap(raw, 128, 128, true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                avatarInput = "data:image/jpeg;base64,$b64"
            }
        }
    }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = if (isNothing) RoundedCornerShape(topStart = tokens.sheetRadius, topEnd = tokens.sheetRadius) else androidx.compose.material3.BottomSheetDefaults.ExpandedShape,
        containerColor = if (isNothing) tokens.surface1 else androidx.compose.material3.BottomSheetDefaults.ContainerColor,
        contentColor = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Jamming",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Jam with your friends.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            ltState.error?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            if (ltState.role == LtRole.NONE) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable { imagePicker.launch("image/*") },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (avatarInput.isNotBlank()) {
                            AsyncImage(
                                model = avatarInput,
                                contentDescription = "Profile photo",
                                modifier = Modifier.size(48.dp).clip(CircleShape),
                            )
                        } else {
                            Text(
                                text = "PF",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { imagePicker.launch("image/*") }) {
                        Text(if (avatarInput.isBlank()) "Choose photo (JPG/PNG)" else "Change photo")
                    }
                    if (avatarInput.isNotBlank()) {
                        TextButton(onClick = { avatarInput = "" }) {
                            Text("Remove")
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Require host approval for new joiners",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = requireApproval,
                        onCheckedChange = { requireApproval = it },
                    )
                }
                Button(
                    onClick = {
                        ChorusSyncManager.createRoom(
                            context = context,
                            username = nameInput,
                            avatar = avatarInput.ifBlank { null },
                            requireApproval = requireApproval,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Create Room")
                }

                HorizontalDivider()

                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.uppercase() },
                    label = { Text("Room code (or CODE@host)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(
                    onClick = {
                        ChorusSyncManager.joinRoom(
                            context = context,
                            roomCode = codeInput,
                            username = nameInput,
                            avatar = avatarInput.ifBlank { null },
                        )
                    },
                    enabled = codeInput.isNotBlank(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Join Room")
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "Room ${ltState.roomCode.orEmpty()}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            text = "${ltState.status.name.lowercase()} · ${ltState.role.name.lowercase()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedButton(onClick = { ChorusSyncManager.lt.leave() }) {
                        Text("Leave")
                    }
                }

                if (ltState.role == LtRole.HOST) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Require approval", style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = ltState.requireApproval,
                            onCheckedChange = { ChorusSyncManager.lt.setRequireApproval(it) },
                        )
                    }
                }

                if (ltState.pendingJoins.isNotEmpty()) {
                    Text("Pending requests", style = MaterialTheme.typography.labelLarge)
                    ltState.pendingJoins.forEach { pending ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(pending.username, style = MaterialTheme.typography.bodyMedium)
                            Row {
                                TextButton(onClick = { ChorusSyncManager.lt.rejectJoin(pending.userId) }) {
                                    Text("Decline")
                                }
                                Button(onClick = { ChorusSyncManager.lt.approveJoin(pending.userId) }) {
                                    Text("Approve")
                                }
                            }
                        }
                    }
                }

                Text("Listeners (${ltState.users.size})", style = MaterialTheme.typography.labelLarge)
                ltState.users.forEach { user ->
                    val badge = remember(user.username, user.userId) {
                        initialsAndColorFor(user.username, user.userId)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (!user.avatar.isNullOrBlank()) {
                            AsyncImage(
                                model = user.avatar,
                                contentDescription = user.username,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(Color(badge.colorArgb)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = badge.initials,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = user.username + if (user.isHost) " (Host)" else "",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = if (user.isConnected) "Online" else "Reconnecting...",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (ltState.role == LtRole.HOST && user.userId != ltState.myId) {
                            TextButton(onClick = { ChorusSyncManager.lt.transferHost(user.userId) }) {
                                Text("Host")
                            }
                            TextButton(onClick = { ChorusSyncManager.lt.kick(user.userId) }) {
                                Text("Kick")
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }
}
