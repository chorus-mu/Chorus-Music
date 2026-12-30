package pushkar.chorus.music.ui.screens.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import pushkar.chorus.music.utils.rememberPreference
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import kotlinx.coroutines.launch
import com.music.chorus.sync.ChorusSyncManager
import com.music.chorus.sync.SyncPreferences
import com.music.chorus.sync.SyncSettings
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JammingSettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()

    val settings by remember { SyncPreferences.observe(context) }.collectAsState(
        initial = SyncSettings(
            deviceId = "",
            displayName = "",
            avatarUrl = "",
            serverUrl = "",
            linkSecret = "",
        )
    )
    val ltState by ChorusSyncManager.lt.state.collectAsState()
    val inRoom = !ltState.roomCode.isNullOrBlank()
    val isGuest = ltState.role == LtRole.GUEST

    var showUsernameDialog by rememberSaveable { mutableStateOf(false) }
    var showBlockedUsersDialog by rememberSaveable { mutableStateOf(false) }

    if (showUsernameDialog) {
        var tempUsername by rememberSaveable(showUsernameDialog) {
            mutableStateOf(settings.displayName)
        }
        DefaultDialog(
            onDismiss = { showUsernameDialog = false },
            icon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
            title = { Text("Username") },
            buttons = {
                TextButton(
                    onClick = {
                        scope.launch { SyncPreferences.setDisplayName(context, "") }
                        showUsernameDialog = false
                    },
                ) {
                    Text("Reset")
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = {
                        scope.launch { SyncPreferences.setDisplayName(context, tempUsername) }
                        showUsernameDialog = false
                    },
                ) {
                    Text("OK")
                }
            },
        ) {
            OutlinedTextField(
                value = tempUsername,
                onValueChange = { tempUsername = it },
                label = { Text("Username") },
                placeholder = { Text("Enter username") },
                leadingIcon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
                trailingIcon = {
                    if (tempUsername.isNotBlank()) {
                        IconButton(onClick = { tempUsername = "" }) {
                            Icon(painterResource(R.drawable.close), contentDescription = null)
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showBlockedUsersDialog) {
        val blockedList = remember(settings.blockedUsernames) {
            settings.blockedUsernames.sorted()
        }
        DefaultDialog(
            onDismiss = { showBlockedUsersDialog = false },
            icon = { Icon(painterResource(R.drawable.person), contentDescription = null) },
            title = { Text("Blocked Users") },
            buttons = {
                TextButton(onClick = { showBlockedUsersDialog = false }) {
                    Text("Close")
                }
            },
        ) {
            if (blockedList.isEmpty()) {
                Text(
                    text = "No blocked users",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    items(blockedList, key = { it }) { username ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = username,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = {
                                    scope.launch { SyncPreferences.unblockUser(context, username) }
                                },
                            ) {
                                Text("Unblock")
                            }
                        }
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)
                )
            )
            Spacer(Modifier.height(8.dp))

            Material3SettingsGroup(
                title = "Settings",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.person),
                        title = { Text("Blocked Users") },
                        description = {
                            Text(
                                if (settings.blockedUsernames.isNotEmpty()) {
                                    "${settings.blockedUsernames.size} blocked"
                                } else {
                                    "No blocked users"
                                }
                            )
                        },
                        onClick = if (settings.blockedUsernames.isNotEmpty()) {
                            { showBlockedUsersDialog = true }
                        } else null,
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.person),
                        title = { Text("Username") },
                        description = {
                            Text(settings.displayName.ifBlank { "Not set" })
                        },
                        onClick = {
                            if (!inRoom) {
                                showUsernameDialog = true
                            } else {
                                Toast.makeText(
                                    context,
                                    "Cannot edit username while inside a room",
                                    Toast.LENGTH_SHORT,
                                ).show()
                            }
                        },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.check),
                        title = { Text("Auto-Approval") },
                        description = { Text("Automatically approve join requests when hosting") },
                        trailingContent = {
                            Switch(
                                checked = settings.autoApproval,
                                onCheckedChange = { enabled ->
                                    scope.launch { SyncPreferences.setAutoApproval(context, enabled) }
                                },
                                enabled = !inRoom || !isGuest,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (settings.autoApproval) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = {
                            if (!inRoom || !isGuest) {
                                scope.launch {
                                    SyncPreferences.setAutoApproval(context, !settings.autoApproval)
                                }
                            }
                        },
                    ),
                ),
            )

            Spacer(Modifier.height(16.dp))

            val (roomSoundsEnabled, onRoomSoundsChange) = pushkar.chorus.music.utils.rememberPreference(
                pushkar.chorus.music.constants.JammingRoomSoundsKey,
                defaultValue = true,
            )
            val (notifMode, onNotifModeChange) = pushkar.chorus.music.utils.rememberEnumPreference(
                pushkar.chorus.music.constants.JammingNotificationModeKey,
                defaultValue = pushkar.chorus.music.constants.JammingNotificationMode.ALL,
            )
            val (floatingBubbleEnabled, onFloatingBubbleChange) = pushkar.chorus.music.utils.rememberPreference(
                pushkar.chorus.music.constants.JammingFloatingBubbleEnabledKey,
                defaultValue = false,
            )
            var showNotifModeDialog by rememberSaveable { mutableStateOf(false) }

            if (showNotifModeDialog) {
                pushkar.chorus.music.ui.component.EnumDialog(
                    onDismiss = { showNotifModeDialog = false },
                    onSelect = {
                        onNotifModeChange(it)
                        showNotifModeDialog = false
                    },
                    title = "Background Notifications",
                    current = notifMode,
                    values = pushkar.chorus.music.constants.JammingNotificationMode.entries,
                    valueText = {
                        when (it) {
                            pushkar.chorus.music.constants.JammingNotificationMode.ALL -> "All messages"
                            pushkar.chorus.music.constants.JammingNotificationMode.MENTIONS -> "@Mentions only"
                            pushkar.chorus.music.constants.JammingNotificationMode.OFF -> "Off"
                        }
                    },
                )
            }

            Material3SettingsGroup(
                title = "Jamming Experience",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.volume_up),
                        title = { Text("Room join / leave sounds") },
                        description = { Text("Airy Glass chimes when entering, leaving, or joining") },
                        trailingContent = {
                            Switch(
                                checked = roomSoundsEnabled,
                                onCheckedChange = onRoomSoundsChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (roomSoundsEnabled) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onRoomSoundsChange(!roomSoundsEnabled) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.group),
                        title = { Text("Background notifications") },
                        description = {
                            Text(
                                when (notifMode) {
                                    pushkar.chorus.music.constants.JammingNotificationMode.ALL -> "All messages (only when app is minimized)"
                                    pushkar.chorus.music.constants.JammingNotificationMode.MENTIONS -> "@Mentions only (only when app is minimized)"
                                    pushkar.chorus.music.constants.JammingNotificationMode.OFF -> "Off"
                                },
                            )
                        },
                        onClick = { showNotifModeDialog = true },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text("Floating bubble (minimized)") },
                        description = { Text("Show middle-edge chat bubble when app is minimized") },
                        trailingContent = {
                            Switch(
                                checked = floatingBubbleEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && !android.provider.Settings.canDrawOverlays(context)) {
                                        val intent = android.content.Intent(
                                            android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            android.net.Uri.parse("package:${context.packageName}"),
                                        )
                                        context.startActivity(intent)
                                    }
                                    onFloatingBubbleChange(enabled)
                                },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (floatingBubbleEnabled) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = {
                            val next = !floatingBubbleEnabled
                            if (next && !android.provider.Settings.canDrawOverlays(context)) {
                                val intent = android.content.Intent(
                                    android.provider.Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                    android.net.Uri.parse("package:${context.packageName}"),
                                )
                                context.startActivity(intent)
                            }
                            onFloatingBubbleChange(next)
                        },
                    ),
                ),
            )

            Spacer(Modifier.height(16.dp))

            val (voiceNoiseCancel, onVoiceNoiseCancelChange) = rememberPreference(
                pushkar.chorus.music.constants.JammingVoiceNoiseCancelKey,
                defaultValue = true,
            )
            val (voiceDuckMusic, onVoiceDuckMusicChange) = rememberPreference(
                pushkar.chorus.music.constants.JammingVoiceDuckMusicKey,
                defaultValue = true,
            )
            val (voiceStartMuted, onVoiceStartMutedChange) = rememberPreference(
                pushkar.chorus.music.constants.JammingVoiceStartMutedKey,
                defaultValue = true,
            )
            val (voiceAllowMembersSpeak, onVoiceAllowMembersSpeakChange) = rememberPreference(
                pushkar.chorus.music.constants.JammingVoiceAllowMembersSpeakKey,
                defaultValue = true,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "Voice Chat",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                pushkar.chorus.music.ui.components.JammingBetaBadge()
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Your Voice Settings (All members)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            Material3SettingsGroup(
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.mic),
                        title = { Text("Noise cancellation") },
                        description = { Text("Free hardware suppressor for fan and background noise") },
                        trailingContent = {
                            Switch(
                                checked = voiceNoiseCancel,
                                onCheckedChange = onVoiceNoiseCancelChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (voiceNoiseCancel) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onVoiceNoiseCancelChange(!voiceNoiseCancel) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.volume_down),
                        title = { Text("Auto-duck music when speaking") },
                        description = { Text("Smoothly lower song volume to 40% while friends talk") },
                        trailingContent = {
                            Switch(
                                checked = voiceDuckMusic,
                                onCheckedChange = onVoiceDuckMusicChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (voiceDuckMusic) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onVoiceDuckMusicChange(!voiceDuckMusic) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.volume_mute),
                        title = { Text("Start muted on join") },
                        description = { Text("Enter voice chat with your microphone muted") },
                        trailingContent = {
                            Switch(
                                checked = voiceStartMuted,
                                onCheckedChange = onVoiceStartMutedChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (voiceStartMuted) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onVoiceStartMutedChange(!voiceStartMuted) },
                    ),
                ),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Host Permissions (Rooms you host)",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            )
            Material3SettingsGroup(
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lock),
                        title = { Text("Allow members to speak") },
                        description = { Text("Off = listen-only room. Long-tap any member to mute or deafen.") },
                        trailingContent = {
                            Switch(
                                checked = voiceAllowMembersSpeak,
                                onCheckedChange = onVoiceAllowMembersSpeakChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            if (voiceAllowMembersSpeak) R.drawable.check else R.drawable.close
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onVoiceAllowMembersSpeakChange(!voiceAllowMembersSpeak) },
                    ),
                ),
            )

            Spacer(Modifier.height(16.dp))
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)
                )
            )
        }

        CenterAlignedTopAppBar(
            title = { AppTopBarTitle("Jamming Settings") },
            navigationIcon = { TopBarBackButton(navController) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            scrollBehavior = scrollBehavior,
        )
    }
}
