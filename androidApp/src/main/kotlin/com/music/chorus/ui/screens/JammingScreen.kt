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
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.sync.LtStatus
import pushkar.chorus.music.sync.SyncUser
import pushkar.chorus.music.sync.initialsAndColorFor
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.components.JammingChatPanel
import pushkar.chorus.music.ui.components.JammingRoomPlayerCard
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import java.io.ByteArrayOutputStream

/**
 * Listen Together / Jamming screen with clean 24dp card hierarchy, horizontal listener strip,
 * rich host management dialog, onboarding guide, and seamlessly blended real-time chat room.
 * Supports Default M3, Monochrome, and Nothing OS cleanly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JammingScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val roomScope = rememberCoroutineScope()
    val ltState by ChorusSyncManager.ltState.collectAsState()
    val settings by remember { SyncPreferences.observe(context) }.collectAsState(
        initial = SyncSettings("", SyncPreferences.defaultDeviceName(), "", "", ""),
    )
    val identity by remember(context) {
        com.music.chorus.auth.ChorusAccountManager.observeIdentity(context)
    }.collectAsState(initial = null)
    val chorusAccount by remember(context) {
        com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val isChorusSignedIn = !chorusAccount?.username.isNullOrBlank()
    var showChorusAuthSheet by remember { mutableStateOf(false) }

    var nameInput by remember(settings.displayName, identity?.displayName) {
        mutableStateOf(identity?.displayName?.takeIf { it.isNotBlank() } ?: settings.displayName)
    }
    // Avatar is controlled centrally from Settings -> Account (read-only in Jamming & Blend).
    val accountAvatar = identity?.avatarUrl?.takeIf { it.isNotBlank() }
        ?: com.music.chorus.sync.AvatarSync.resolveAvatarUrl(settings.avatarUrl).orEmpty()
    var codeInput by rememberSaveable { mutableStateOf("") }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var requireApproval by rememberSaveable { mutableStateOf(true) }
    var selectedUser by remember { mutableStateOf<SyncUser?>(null) }
    var showCreateMode by rememberSaveable { mutableStateOf(true) }

    val hazeState = remember { HazeState() }
    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()
    val statusBarTop = WindowInsets.systemBars
        .only(WindowInsetsSides.Top)
        .asPaddingValues()
        .calculateTopPadding()

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)
    val cardColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    val cardBorder = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null

    LaunchedEffect(Unit) {
        ChorusSyncManager.ensureInitialized(context)
    }

    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val showTopHaze by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    val activeTrack = ltState.currentTrack
    val nextTrack = ltState.queue.firstOrNull { it.id != activeTrack?.id }
    val hostName = ltState.users.firstOrNull { it.isHost }?.username ?: "Host"
    val likedRoomSong by remember(activeTrack?.id) {
        if (activeTrack != null) database.song(activeTrack.id)
        else kotlinx.coroutines.flow.flowOf(null)
    }.collectAsState(initial = null)
    val isMuted by (playerConnection?.isMuted ?: remember { kotlinx.coroutines.flow.MutableStateFlow(false) }).collectAsState()
    var lastTrackId by remember { mutableStateOf<String?>(null) }
    var lastPlayingState by remember { mutableStateOf<Boolean?>(null) }
    var lastMutedState by remember { mutableStateOf<Boolean?>(null) }
    var latestPlaybackEvent by remember { mutableStateOf<String?>(null) }
    val actorName = nameInput.ifBlank { hostName }

    fun emitRoomEvent(text: String) {
        latestPlaybackEvent = text
    }

    LaunchedEffect(isMuted, ltState.role) {
        if (ltState.role == LtRole.NONE) {
            lastMutedState = null
            return@LaunchedEffect
        }
        if (lastMutedState != null && lastMutedState != isMuted) {
            emitRoomEvent(if (isMuted) "🔇 $actorName muted audio" else "🔊 $actorName unmuted audio")
        }
        lastMutedState = isMuted
    }

    LaunchedEffect(activeTrack?.id, ltState.isPlaying, ltState.role) {
        if (ltState.role == LtRole.NONE) {
            lastTrackId = null
            lastPlayingState = null
            latestPlaybackEvent = null
            return@LaunchedEffect
        }
        val curId = activeTrack?.id
        if (curId != null && curId != lastTrackId) {
            val verb = if (lastTrackId == null) "Now playing" else "Skipped to"
            latestPlaybackEvent = "$verb · ${activeTrack.title} — ${activeTrack.artist}"
            lastTrackId = curId
            lastPlayingState = ltState.isPlaying
        } else if (curId != null && lastPlayingState != null && lastPlayingState != ltState.isPlaying) {
            latestPlaybackEvent = if (ltState.isPlaying) "Resumed by $hostName" else "Paused by $hostName"
            lastPlayingState = ltState.isPlaying
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(pushkar.chorus.music.ui.theme.pageContainerColor())) {
        LazyColumn(
            state = listState,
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
            if (ltState.role == LtRole.NONE) {
                if (!isChorusSignedIn) {
                    item(key = "jamming_account_notice") {
                        Card(
                            shape = cardShape,
                            colors = CardDefaults.cardColors(containerColor = cardColor),
                            border = cardBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                Text(
                                    text = "A Chorus account is required to create or join a Jamming room.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = { showChorusAuthSheet = true },
                                    shape = RoundedCornerShape(999.dp),
                                ) {
                                    Text("Sign in")
                                }
                            }
                        }
                    }
                }
                // Pre-Room Create / Join Card
                item(key = "create_join_card") {
                    JoinCreateRoomCard(
                        showCreateMode = showCreateMode,
                        onSelectMode = { showCreateMode = it },
                        nameInput = nameInput,
                        onNameChange = { nameInput = it },
                        avatarInput = accountAvatar,
                        onPickAvatar = {},
                        onClearAvatar = {},
                        codeInput = codeInput,
                        onCodeChange = { codeInput = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(8) },
                        requireApproval = requireApproval,
                        onRequireApprovalChange = { requireApproval = it },
                        errorMessage = ltState.error,
                        isConnecting = ltState.status == LtStatus.CONNECTING,
                        onCreateRoom = {
                            if (!isChorusSignedIn) {
                                showChorusAuthSheet = true
                                return@JoinCreateRoomCard
                            }
                            ChorusSyncManager.createRoom(
                                context = context,
                                username = nameInput,
                                avatar = accountAvatar.ifBlank { null },
                                requireApproval = requireApproval,
                            )
                        },
                        onJoinRoom = {
                            if (!isChorusSignedIn) {
                                showChorusAuthSheet = true
                                return@JoinCreateRoomCard
                            }
                            ChorusSyncManager.joinRoom(
                                context = context,
                                roomCode = codeInput.trim(),
                                username = nameInput,
                                avatar = accountAvatar.ifBlank { null },
                            )
                        },
                    )
                }

                item(key = "jamming_settings_card") {
                    val statusColor = when (ltState.status) {
                        LtStatus.CONNECTED -> if (isNothing) NothingRed else Color(0xFF22C55E)
                        LtStatus.CONNECTING -> MaterialTheme.colorScheme.tertiary
                        else -> MaterialTheme.colorScheme.outline
                    }
                    val statusText = when (ltState.status) {
                        LtStatus.CONNECTED -> "Connected"
                        LtStatus.CONNECTING -> "Connecting…"
                        else -> "Offline"
                    }
                    Card(
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        border = cardBorder,
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { navController.navigate("settings/jamming") },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 14.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.settings),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isNothing) "JAMMING SETTINGS" else "Jamming Settings",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(statusColor),
                                    )
                                    Text(
                                        text = statusText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            Icon(
                                painter = painterResource(R.drawable.arrow_forward),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }

                // Onboarding guide
                item(key = "how_it_works") {
                    Card(
                        shape = cardShape,
                        colors = CardDefaults.cardColors(containerColor = cardColor),
                        border = cardBorder,
                        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                text = if (isNothing) "HOW IT WORKS" else "How it Works",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            InstructionStep(
                                number = "1",
                                title = "Create a Room",
                                description = "Start a session and share your unique room code with friends.",
                            )
                            InstructionStep(
                                number = "2",
                                title = "Join a Friend",
                                description = "Enter their room code to join the session instantly.",
                            )
                            InstructionStep(
                                number = "3",
                                title = "Listen & Chat in Sync",
                                description = "Playback stays synchronized while you react and chat together.",
                            )
                        }
                    }
                }
            } else {
                val roomCode = ltState.roomCode.orEmpty()
                val isHost = ltState.role == LtRole.HOST
                val connectedUsers = ltState.users.filter { it.isConnected }

                // 1. Active Room Status Card
                item(key = "room_status") {
                    RoomStatusCard(
                        roomCode = roomCode,
                        isHost = isHost,
                        listenerCount = connectedUsers.size,
                        onCopyCode = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            cm.setPrimaryClip(ClipData.newPlainText("Room Code", roomCode))
                            Toast.makeText(context, "Room code copied", Toast.LENGTH_SHORT).show()
                        },
                        onSyncNow = {
                            ChorusSyncManager.lt.requestSync()
                            emitRoomEvent("🔄 $actorName synced playback")
                        },
                    )
                }

                // 1b. Inline Room Player Card (Host controls only; Guests keep Favorite heart + friendly copy)
                item(key = "room_player") {
                    JammingRoomPlayerCard(
                        currentTrack = activeTrack,
                        nextTrack = nextTrack,
                        isPlaying = ltState.isPlaying,
                        positionMs = ltState.positionMs,
                        listenerCount = connectedUsers.size.coerceAtLeast(1),
                        isHost = isHost,
                        isLiked = likedRoomSong?.song?.liked == true,
                        isMuted = isMuted,
                        onToggleLike = { track ->
                            roomScope.launch {
                                val meta = MediaMetadata(
                                    id = track.id,
                                    title = track.title,
                                    artists = listOf(MediaMetadata.Artist(id = null, name = track.artist)),
                                    duration = (track.durationMs / 1_000L).toInt(),
                                    thumbnailUrl = track.thumbnail,
                                )
                                var existing = database.song(track.id).first()
                                if (existing == null) {
                                    database.query { insert(meta) }
                                    existing = kotlinx.coroutines.withTimeoutOrNull(1_000L) {
                                        database.song(track.id).first { it != null }
                                    }
                                }
                                existing?.let {
                                    val toggled = it.song.toggleLike()
                                    database.query {
                                        update(toggled)
                                        playerConnection?.service?.syncUtils?.likeSong(toggled)
                                    }
                                    val likeEvent = if (toggled.liked) {
                                        "❤️ $actorName liked ${track.title}"
                                    } else {
                                        "🤍 $actorName removed like on ${track.title}"
                                    }
                                    emitRoomEvent(likeEvent)
                                    if (toggled.liked && ltState.status == LtStatus.CONNECTED) {
                                        ChorusSyncManager.lt.sendChat(likeEvent)
                                    }
                                    Toast.makeText(
                                        context,
                                        if (toggled.liked) "Saved to Liked songs" else "Removed from Liked songs",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                        onPrev = {
                            playerConnection?.player?.seekToPreviousMediaItem()
                            emitRoomEvent("⏮ $actorName skipped to previous track")
                        },
                        onPlayPause = {
                            val willPlay = !ltState.isPlaying
                            playerConnection?.togglePlayPause()
                            emitRoomEvent(if (willPlay) "▶ $actorName resumed playback" else "⏸ $actorName paused playback")
                        },
                        onNext = {
                            playerConnection?.player?.seekToNextMediaItem()
                            emitRoomEvent("⏭ $actorName skipped to next track")
                        },
                        onToggleMute = {
                            playerConnection?.toggleMute()
                        },
                        onSeek = { posMs ->
                            playerConnection?.player?.seekTo(posMs)
                            val totalSec = (posMs / 1_000L).coerceAtLeast(0L)
                            val formatted = String.format(java.util.Locale.ROOT, "%02d:%02d", totalSec / 60L, totalSec % 60L)
                            emitRoomEvent("⏩ $actorName skipped to $formatted")
                        },
                        onTrackTitleClick = { track ->
                            val q = android.net.Uri.encode("${track.title} ${track.artist}")
                            navController.navigate("search/$q")
                        },
                        onArtistClick = { track ->
                            val q = android.net.Uri.encode(track.artist)
                            navController.navigate("search/$q")
                        },
                    )
                }

                // 2. Horizontal Connected Listeners Strip
                item(key = "listeners_strip") {
                    ConnectedUsersStripCard(
                        users = connectedUsers.ifEmpty { ltState.users },
                        currentUserId = ltState.myId,
                        isHost = isHost,
                        onUserClick = { user ->
                            if (isHost && user.userId != ltState.myId) {
                                selectedUser = user
                            }
                        },
                    )
                }

                // 3. Pending Join Requests Card (Host only)
                if (isHost && ltState.pendingJoins.isNotEmpty()) {
                    item(key = "pending_joins") {
                        Card(
                            shape = cardShape,
                            colors = CardDefaults.cardColors(containerColor = cardColor),
                            border = cardBorder,
                            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = if (isNothing) "JOIN REQUESTS" else "Join Requests",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.height(10.dp))
                                ltState.pendingJoins.forEach { req ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    ) {
                                        val badge = initialsAndColorFor(req.username, req.userId)
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Color(badge.colorArgb)),
                                        ) {
                                            Text(
                                                text = badge.initials,
                                                color = Color.White,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Text(
                                            text = req.username,
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.weight(1f),
                                        )
                                        MaterialIconButton(onClick = { ChorusSyncManager.lt.approveJoin(req.userId) }) {
                                            Icon(
                                                painter = painterResource(R.drawable.check),
                                                contentDescription = "Approve",
                                                tint = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                        MaterialIconButton(onClick = { ChorusSyncManager.lt.rejectJoin(req.userId) }) {
                                            Icon(
                                                painter = painterResource(R.drawable.close),
                                                contentDescription = "Decline",
                                                tint = MaterialTheme.colorScheme.error,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 4. Host Controls Card
                if (isHost) {
                    item(key = "host_controls") {
                        Material3SettingsGroup(
                            items = listOf(
                                Material3SettingsItem(
                                    icon = painterResource(R.drawable.lock),
                                    title = { Text("Require host approval") },
                                    description = { Text("Approve friends before they join your room") },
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

                // 5. Blended Real-Time Chat Room
                item(key = "chat_room") {
                    val replyLookup = remember { androidx.compose.runtime.mutableStateMapOf<String, pushkar.chorus.music.sync.ServerMessage.ChatMessage>() }
                    JammingChatPanel(
                        messages = ltState.chatMessages,
                        myUserId = ltState.myId,
                        isConnected = ltState.status == LtStatus.CONNECTED,
                        chatInput = chatInput,
                        replyLookup = replyLookup,
                        currentTrackTitle = activeTrack?.title,
                        nextTrackTitle = nextTrack?.title,
                        currentTrackArtwork = activeTrack?.thumbnail,
                        isRoomPlaying = ltState.isPlaying,
                        latestPlaybackEvent = latestPlaybackEvent,
                        lyricsContent = if (activeTrack != null && playerConnection != null) {
                            { mod ->
                                val liveMeta by playerConnection.mediaMetadata.collectAsState()
                                val lyricTint = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface
                                Box(modifier = mod) {
                                    pushkar.chorus.music.ui.player.InlineLyricsView(
                                        mediaMetadata = liveMeta,
                                        showLyrics = true,
                                        positionProvider = {
                                            playerConnection.player.currentPosition.coerceAtLeast(0L)
                                        },
                                        showActionButtons = false,
                                        allowSeekOnTap = isHost,
                                        lyricColorOverride = lyricTint,
                                    )
                                }
                            }
                        } else null,
                        onInputChange = { chatInput = it },
                        onSend = { msg, replyTo ->
                            if (ltState.status == LtStatus.CONNECTED) {
                                if (replyTo != null) {
                                    replyLookup[msg] = replyTo
                                }
                                ChorusSyncManager.lt.sendChat(msg)
                                chatInput = ""
                            } else {
                                Toast.makeText(context, "Reconnecting to room…", Toast.LENGTH_SHORT).show()
                            }
                        },
                    )
                }

                // 6. Leave Room Button
                item(key = "leave") {
                    Button(
                        onClick = { ChorusSyncManager.lt.leave() },
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.logout),
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Leave Room", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        TopBarHazeOverlay(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            visible = showTopHaze,
        )
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle("Jamming") },
            navigationIcon = { TopBarBackButton(navController) },
            actions = {},
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }

    selectedUser?.let { target ->
        UserActionDialog(
            username = target.username,
            onTransferHost = {
                ChorusSyncManager.lt.transferHost(target.userId)
                selectedUser = null
            },
            onKick = {
                ChorusSyncManager.lt.kick(target.userId)
                selectedUser = null
            },
            onDismiss = { selectedUser = null },
        )
    }

    if (showChorusAuthSheet) {
        pushkar.chorus.music.ui.screens.auth.ChorusAuthSheet(
            onDismiss = { showChorusAuthSheet = false },
            onAuthenticated = { showChorusAuthSheet = false },
        )
    }
}

@Composable
private fun JoinCreateRoomCard(
    showCreateMode: Boolean,
    onSelectMode: (Boolean) -> Unit,
    nameInput: String,
    onNameChange: (String) -> Unit,
    avatarInput: String,
    onPickAvatar: () -> Unit,
    onClearAvatar: () -> Unit,
    codeInput: String,
    onCodeChange: (String) -> Unit,
    requireApproval: Boolean,
    onRequireApprovalChange: (Boolean) -> Unit,
    errorMessage: String?,
    isConnecting: Boolean,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)

    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        ),
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Pill Segmented Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerLow)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                listOf(true to "Create Room", false to "Join Room").forEach { (isCreate, label) ->
                    val active = showCreateMode == isCreate
                    Button(
                        onClick = { onSelectMode(isCreate) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = when {
                                active && isNothing -> NothingRed
                                active -> MaterialTheme.colorScheme.primary
                                else -> Color.Transparent
                            },
                            contentColor = when {
                                active && isNothing -> Color.White
                                active -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            painter = painterResource(if (isCreate) R.drawable.add else R.drawable.login),
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(label, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }

            // Avatar + Display Name Row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHigh)
                        .then(
                            if (isNothing) Modifier.border(tokens.borderWidth, tokens.border, CircleShape)
                            else Modifier,
                        ),
                ) {
                    if (avatarInput.isNotBlank()) {
                        AsyncImage(
                            model = avatarInput,
                            contentDescription = "Profile photo",
                            modifier = Modifier.size(54.dp).clip(CircleShape),
                        )
                    } else {
                        Text(
                            text = nameInput.take(2).uppercase().ifBlank { "PF" },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(
                        text = nameInput.ifBlank { "Chorus User" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "Display name from your Chorus account",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val clipboardManager = LocalContext.current.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            androidx.compose.animation.AnimatedContent(
                targetState = showCreateMode,
                transitionSpec = {
                    (fadeIn(androidx.compose.animation.core.tween(180)) togetherWith
                        fadeOut(androidx.compose.animation.core.tween(120)))
                        .using(
                            androidx.compose.animation.SizeTransform(
                                clip = false,
                                sizeAnimationSpec = { _, _ ->
                                    androidx.compose.animation.core.spring(
                                        dampingRatio = androidx.compose.animation.core.Spring.DampingRatioNoBouncy,
                                        stiffness = 420f,
                                    )
                                },
                            )
                        )
                },
                label = "jammingModeContent",
            ) { isCreate ->
                if (!isCreate) {
                    OutlinedTextField(
                        value = codeInput,
                        onValueChange = onCodeChange,
                        label = { Text("Room code") },
                        placeholder = { Text("Enter room code") },
                        leadingIcon = { Icon(painterResource(R.drawable.group), null) },
                        trailingIcon = {
                            if (codeInput.isNotBlank()) {
                                MaterialIconButton(onClick = { onCodeChange("") }) {
                                    Icon(painterResource(R.drawable.close), null)
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        val pasted = clipboardManager?.primaryClip
                                            ?.getItemAt(0)
                                            ?.text
                                            ?.toString()
                                            ?.trim()
                                            .orEmpty()
                                        if (pasted.isNotBlank()) {
                                            onCodeChange(pasted)
                                        }
                                    },
                                ) {
                                    Text("Paste")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.onSurface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth().clickable { onRequireApprovalChange(!requireApproval) },
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Require host approval", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Approve friends before they join",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = requireApproval, onCheckedChange = onRequireApprovalChange)
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = isConnecting,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.padding(12.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(10.dp))
                        Text("Connecting to room…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            AnimatedVisibility(
                visible = !errorMessage.isNullOrBlank(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            Button(
                onClick = if (showCreateMode) onCreateRoom else onJoinRoom,
                enabled = nameInput.isNotBlank() && (showCreateMode || codeInput.isNotBlank()) && !isConnecting,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                    contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.fillMaxWidth().height(50.dp),
            ) {
                Icon(
                    painter = painterResource(if (showCreateMode) R.drawable.add else R.drawable.login),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    if (showCreateMode) "Create Room" else "Join Room",
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun RoomStatusCard(
    roomCode: String,
    isHost: Boolean,
    listenerCount: Int,
    onCopyCode: () -> Unit,
    onSyncNow: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    Card(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        ),
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "ROOM CODE",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                letterSpacing = 1.5.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = roomCode,
                style = MaterialTheme.typography.displaySmall,
                color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold,
                letterSpacing = 5.sp,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "$listenerCount listening · ${if (isHost) "You are the host" else "You are a listener"}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            val actionButtonColors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.secondaryContainer,
                contentColor = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                FilledTonalButton(onClick = onCopyCode, colors = actionButtonColors, shape = RoundedCornerShape(12.dp)) {
                    Icon(painterResource(R.drawable.content_copy), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copy Code")
                }
                FilledTonalButton(onClick = onSyncNow, colors = actionButtonColors, shape = RoundedCornerShape(12.dp)) {
                    Icon(painterResource(R.drawable.sync), contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sync")
                }
            }
        }
    }
}

@Composable
private fun ConnectedUsersStripCard(
    users: List<SyncUser>,
    currentUserId: String?,
    isHost: Boolean,
    onUserClick: (SyncUser) -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    Card(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        ),
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = if (isNothing) "LISTENERS (${users.size})" else "Connected Listeners (${users.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                users.forEach { user ->
                    val isMe = user.userId == currentUserId
                    val clickable = isHost && !isMe
                    val badge = initialsAndColorFor(user.username, user.userId)
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .clickable(enabled = clickable) { onUserClick(user) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Surface(
                                shape = CircleShape,
                                color = Color(badge.colorArgb),
                                modifier = Modifier.size(56.dp),
                            ) {
                                if (!user.avatar.isNullOrBlank()) {
                                    AsyncImage(
                                        model = user.avatar,
                                        contentDescription = user.username,
                                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                                    )
                                } else {
                                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                                        Text(
                                            text = badge.initials,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                        )
                                    }
                                }
                            }
                            if (user.isHost || isMe) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (user.isHost && isNothing) NothingRed else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = 2.dp, y = 2.dp)
                                        .size(20.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(if (user.isHost) R.drawable.crown else R.drawable.person),
                                            contentDescription = null,
                                            tint = if (user.isHost && isNothing) Color.White else MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = user.username,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isMe) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                        )
                        if (user.isHost) {
                            Text(
                                text = "Host",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isNothing) NothingRed else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else if (isMe) {
                            Text(
                                text = "You",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InstructionStep(
    number: String,
    title: String,
    description: String,
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Surface(
            shape = CircleShape,
            color = if (MaterialTheme.isNothingTheme) NothingRed.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (MaterialTheme.isNothingTheme) NothingRed else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp,
            )
        }
    }
}

@Composable
private fun UserActionDialog(
    username: String,
    onTransferHost: () -> Unit,
    onKick: () -> Unit,
    onDismiss: () -> Unit,
) {
    DefaultDialog(
        onDismiss = onDismiss,
        icon = { Icon(painterResource(R.drawable.group), contentDescription = null, modifier = Modifier.size(28.dp)) },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text = "Manage Listener", fontWeight = FontWeight.Bold)
                Text(
                    text = username,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        buttons = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onTransferHost),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Icon(painterResource(R.drawable.crown), contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Transfer Host", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Hand over room playback controls",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onKick),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
                    Icon(
                        painterResource(R.drawable.close),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "Remove from Room",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Text(
                            "Disconnect this listener from the session",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
