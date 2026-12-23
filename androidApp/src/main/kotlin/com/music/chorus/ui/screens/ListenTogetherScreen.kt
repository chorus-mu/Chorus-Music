package pushkar.chorus.music.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import java.io.ByteArrayOutputStream
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.chorus.sync.ChorusSyncManager
import com.music.chorus.sync.SyncPreferences
import com.music.chorus.sync.SyncSettings
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.sync.SyncUser
import pushkar.chorus.music.sync.initialsAndColorFor
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Listen Together screen.
 * No backend server URL is exposed in the frontend UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListenTogetherScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val ltState by ChorusSyncManager.ltState.collectAsState()
    val settings by remember { SyncPreferences.observe(context) }.collectAsState(
        initial = SyncSettings("", SyncPreferences.defaultDeviceName(), "", "", ""),
    )

    var nameInput by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var avatarInput by remember(settings.avatarUrl) { mutableStateOf(settings.avatarUrl) }
    var codeInput by rememberSaveable { mutableStateOf("") }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var requireApproval by rememberSaveable { mutableStateOf(true) }
    var selectedUser by remember { mutableStateOf<SyncUser?>(null) }
    var showCreateMode by rememberSaveable { mutableStateOf(true) }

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

    val hazeState = remember { HazeState() }
    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()

    LaunchedEffect(Unit) {
        ChorusSyncManager.ensureInitialized(context)
    }

    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + AppBarHeight + 8.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            ltState.error?.let { err ->
                item(key = "error") {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    )
                }
            }

            if (ltState.role == LtRole.NONE) {
                item(key = "subtitle") {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.group),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(30.dp),
                                )
                            }
                        }
                        Text(
                            text = "Listen in sync with friends",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Play, pause, and skip together in real time across Android and Desktop.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }

                // Segmented Create / Join switcher
                item(key = "mode_switch") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            listOf(true to "Create Room", false to "Join Room").forEach { (isCreate, label) ->
                                val active = showCreateMode == isCreate
                                Surface(
                                    onClick = { showCreateMode = isCreate },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (active) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(vertical = 10.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "form") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { imagePicker.launch("image/*") },
                                contentAlignment = Alignment.Center,
                            ) {
                                if (avatarInput.isNotBlank()) {
                                    AsyncImage(
                                        model = avatarInput,
                                        contentDescription = "Profile photo",
                                        modifier = Modifier.size(52.dp).clip(CircleShape),
                                    )
                                } else {
                                    Text(
                                        text = nameInput.take(2).uppercase().ifBlank { "PF" },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            TextField(
                                value = nameInput,
                                onValueChange = { nameInput = it },
                                placeholder = { Text("Your display name") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (avatarInput.isNotBlank()) {
                            TextButton(onClick = { avatarInput = "" }) {
                                Text("Remove photo")
                            }
                        }

                        if (showCreateMode) {
                            Material3SettingsGroup(
                                items = listOf(
                                    Material3SettingsItem(
                                        title = { Text("Require host approval") },
                                        description = { Text("Approve friends before they join your room") },
                                        trailingContent = {
                                            Switch(
                                                checked = requireApproval,
                                                onCheckedChange = { requireApproval = it },
                                            )
                                        },
                                        onClick = { requireApproval = !requireApproval },
                                    ),
                                ),
                            )
                            Button(
                                onClick = {
                                    ChorusSyncManager.createRoom(
                                        context = context,
                                        username = nameInput,
                                        avatar = avatarInput.ifBlank { null },
                                        requireApproval = requireApproval,
                                    )
                                },
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) {
                                Text("Create Room", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            TextField(
                                value = codeInput,
                                onValueChange = { codeInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) },
                                placeholder = { Text("Room code") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    ChorusSyncManager.joinRoom(
                                        context = context,
                                        roomCode = codeInput.trim(),
                                        username = nameInput,
                                        avatar = avatarInput.ifBlank { null },
                                    )
                                },
                                enabled = codeInput.isNotBlank(),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth().height(52.dp),
                            ) {
                                Text("Join Room", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            } else {
                // Active Room Status Card
                item(key = "room_status") {
                    val isNothing = MaterialTheme.isNothingTheme
                    val nothingTokens = MaterialTheme.nothing
                    Surface(
                        shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 24.dp),
                        color = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (isNothing) BorderStroke(nothingTokens.borderWidth, nothingTokens.border) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = "ROOM CODE",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.5.sp,
                            )
                            Text(
                                text = ltState.roomCode.orEmpty(),
                                style = MaterialTheme.typography.headlineLarge,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 4.sp,
                            )
                            Text(
                                text = "${ltState.users.count { it.isConnected }} listening · ${if (ltState.role == LtRole.HOST) "Host" else "Listener"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                FilledTonalButton(
                                    onClick = {
                                        val code = ltState.roomCode.orEmpty()
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                        cm.setPrimaryClip(ClipData.newPlainText("Room Code", code))
                                        Toast.makeText(context, "Room code copied", Toast.LENGTH_SHORT).show()
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Copy code")
                                }
                                FilledTonalButton(
                                    onClick = { ChorusSyncManager.lt.requestSync() },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Sync now")
                                }
                            }
                        }
                    }
                }

                if (ltState.role == LtRole.HOST) {
                    item(key = "host_controls") {
                        Material3SettingsGroup(
                            items = listOf(
                                Material3SettingsItem(
                                    title = { Text("Require approval") },
                                    description = { Text("Review join requests before admitting listeners") },
                                    trailingContent = {
                                        Switch(
                                            checked = ltState.requireApproval,
                                            onCheckedChange = { ChorusSyncManager.lt.setRequireApproval(it) },
                                        )
                                    },
                                    onClick = { ChorusSyncManager.lt.setRequireApproval(!ltState.requireApproval) },
                                ),
                            ),
                        )
                    }
                }

                if (ltState.role == LtRole.HOST && ltState.pendingJoins.isNotEmpty()) {
                    item(key = "pending") {
                        Material3SettingsGroup(
                            title = "Join Requests",
                            items = ltState.pendingJoins.map { req ->
                                Material3SettingsItem(
                                    title = { Text(req.username) },
                                    trailingContent = {
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            TextButton(onClick = { ChorusSyncManager.lt.rejectJoin(req.userId) }) {
                                                Text("Decline")
                                            }
                                            FilledTonalButton(onClick = { ChorusSyncManager.lt.approveJoin(req.userId) }) {
                                                Text("Approve")
                                            }
                                        }
                                    },
                                )
                            },
                        )
                    }
                }

                item(key = "listeners") {
                    Material3SettingsGroup(
                        title = "Listeners (${ltState.users.size})",
                        items = ltState.users.map { user ->
                            val badge = initialsAndColorFor(user.username, user.userId)
                            Material3SettingsItem(
                                customIcon = {
                                    if (!user.avatar.isNullOrBlank()) {
                                        AsyncImage(
                                            model = user.avatar,
                                            contentDescription = user.username,
                                            modifier = Modifier.size(36.dp).clip(CircleShape),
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
                                },
                                title = {
                                    Text(
                                        text = user.username + if (user.isHost) " (Host)" else "",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                description = {
                                    Text(if (user.isConnected) "Listening now" else "Reconnecting…")
                                },
                                onClick = if (ltState.role == LtRole.HOST && user.userId != ltState.myId) {
                                    { selectedUser = user }
                                } else {
                                    null
                                },
                            )
                        },
                    )
                }

                // In-room Chat Room
                item(key = "chat_room") {
                    val isNothing = MaterialTheme.isNothingTheme
                    val nothingTokens = MaterialTheme.nothing
                    Surface(
                        shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 22.dp),
                        color = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (isNothing) BorderStroke(nothingTokens.borderWidth, nothingTokens.border) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = if (isNothing) "CHAT ROOM" else "Chat Room",
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold,
                            )
                            if (ltState.chatMessages.isEmpty()) {
                                Text(
                                    text = "No messages yet. Say hi!",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ltState.chatMessages.takeLast(12).forEach { msg ->
                                        val isMine = msg.userId == ltState.myId
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                        ) {
                                            Surface(
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (isMine) {
                                                    if (isNothing) NothingRed else MaterialTheme.colorScheme.primaryContainer
                                                } else {
                                                    if (isNothing) nothingTokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHighest
                                                },
                                            ) {
                                                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                                                    if (!isMine) {
                                                        Text(
                                                            text = msg.username,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            fontWeight = FontWeight.SemiBold,
                                                        )
                                                    }
                                                    Text(
                                                        text = msg.text,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (isMine && isNothing) Color.White else MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                TextField(
                                    value = chatInput,
                                    onValueChange = { chatInput = it },
                                    placeholder = { Text("Message…") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = {
                                        val msg = chatInput.trim()
                                        if (msg.isNotEmpty()) {
                                            if (ltState.status == pushkar.chorus.music.sync.LtStatus.CONNECTED) {
                                                ChorusSyncManager.lt.sendChat(msg)
                                                chatInput = ""
                                            } else {
                                                Toast.makeText(context, "Reconnecting to room…", Toast.LENGTH_SHORT).show()
                                            }
                                        }
                                    },
                                    enabled = chatInput.isNotBlank() && ltState.status == pushkar.chorus.music.sync.LtStatus.CONNECTED,
                                    shape = RoundedCornerShape(14.dp),
                                ) {
                                    Text("Send")
                                }
                            }
                        }
                    }
                }

                item(key = "leave") {
                    Button(
                        onClick = { ChorusSyncManager.lt.leave() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text("Leave Room", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        TopBarHazeOverlay(hazeState = hazeState, pageColor = MaterialTheme.colorScheme.background)
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle("Jamming") },
            navigationIcon = { TopBarBackButton(navController) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }

    selectedUser?.let { target ->
        AlertDialog(
            onDismissRequest = { selectedUser = null },
            title = { Text(target.username) },
            text = { Text("Manage listener in your room.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        ChorusSyncManager.lt.transferHost(target.userId)
                        selectedUser = null
                    },
                ) { Text("Make Host") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        ChorusSyncManager.lt.kick(target.userId)
                        selectedUser = null
                    },
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
        )
    }
}
