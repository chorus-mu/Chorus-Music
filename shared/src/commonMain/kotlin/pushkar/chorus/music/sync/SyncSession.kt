package pushkar.chorus.music.sync

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.DefaultClientWebSocketSession
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import kotlin.math.min

data class LtPendingJoin(
    val userId: String,
    val username: String,
    val avatar: String? = null,
)

enum class LtStatus { DISCONNECTED, CONNECTING, CONNECTED }
enum class LtRole { NONE, HOST, GUEST }

data class LtUiState(
    val status: LtStatus = LtStatus.DISCONNECTED,
    val role: LtRole = LtRole.NONE,
    val requesting: Boolean = false,
    val error: String? = null,
    val roomCode: String? = null,
    val myId: String? = null,
    val serverUrl: String = "",
    val requireApproval: Boolean = true,
    val users: List<SyncUser> = emptyList(),
    val currentTrack: SyncTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val queue: List<SyncTrack> = emptyList(),
    val pendingJoins: List<LtPendingJoin> = emptyList(),
    val suggestions: List<SyncSuggestion> = emptyList(),
    val chatMessages: List<ServerMessage.ChatMessage> = emptyList(),
    // Ephemeral room signals (__RTC__:, __TYPING__:, __EVENT__:) kept separate so they never evict real chat history.
    val controlMessages: List<ServerMessage.ChatMessage> = emptyList(),
)

sealed interface LtSyncCommand {
    data class ApplyState(val state: SyncRoomState) : LtSyncCommand
    data class SyncPlayback(val playback: ServerMessage.SyncPlayback) : LtSyncCommand
    data object Republish : LtSyncCommand
}

data class LinkDeviceInfo(
    val id: String,
    val name: String,
    val online: Boolean,
)

data class LinkPairingInfo(
    val code: String,
    val expiresAtMs: Long,
)

enum class LinkStatusMode { OFF, CONNECTING, CONNECTED }

data class LinkUiState(
    val status: LinkStatusMode = LinkStatusMode.OFF,
    val error: String? = null,
    val serverUrl: String = "",
    val selfDeviceId: String = "",
    val selfName: String = "",
    val pairing: LinkPairingInfo? = null,
    val devices: List<LinkDeviceInfo> = emptyList(),
    val playerId: String? = null,
    val playerName: String? = null,
    val playerOnline: Boolean = false,
    val track: SyncTrack? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val lastUpdateMs: Long = 0L,
    val remote: Boolean = false,
    val remoteStatus: LinkStatusPayload? = null,
) {
    val isPlayer: Boolean get() = playerId != null && playerId == selfDeviceId

    fun livePositionMs(nowMs: Long): Long {
        var p = positionMs
        if (isPlaying && lastUpdateMs > 0L) {
            val elapsed = nowMs - lastUpdateMs
            if (elapsed > 0L) p += elapsed
        }
        return p.coerceAtLeast(0L)
    }
}

sealed interface LinkSyncCommand {
    data class Remote(val action: RemoteAction) : LinkSyncCommand
    data object HostLost : LinkSyncCommand
    data object Republish : LinkSyncCommand
    data object TakeOver : LinkSyncCommand
    data object Changed : LinkSyncCommand
}

/**
 * Login-optional Listen Together WebSocket session (KMP `commonMain`).
 */
class ListenTogetherSession(
    private val scope: CoroutineScope,
    private val client: HttpClient = createSyncHttpClient(),
) {
    private val _state = MutableStateFlow(LtUiState())
    val state: StateFlow<LtUiState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<LtSyncCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<LtSyncCommand> = _commands.asSharedFlow()

    private var socketJob: Job? = null
    private var activeSession: DefaultClientWebSocketSession? = null
    private var sessionToken: String? = null

    fun createRoom(
        serverUrl: String,
        username: String,
        avatar: String? = null,
        requireApproval: Boolean = true,
    ) {
        val url = normalizeWsUrl(serverUrl)
        if (url.isEmpty()) {
            _state.update { it.copy(error = "Set a Chorus Sync server URL first.") }
            return
        }
        leave()
        _state.update {
            it.copy(
                status = LtStatus.CONNECTING,
                role = LtRole.HOST,
                requesting = false,
                error = null,
                serverUrl = url,
                requireApproval = requireApproval,
            )
        }
        connect(
            url = url,
            initialMessage = ClientMessage.CreateRoom(
                username = username.ifBlank { "Host" },
                avatar = avatar?.takeIf { it.isNotBlank() },
                requireApproval = requireApproval,
            ),
        )
    }

    fun joinRoom(
        serverUrl: String,
        roomCode: String,
        username: String,
        avatar: String? = null,
    ) {
        val parsed = parseSyncInvite(roomCode)
        val url = normalizeWsUrl(parsed?.serverUrl?.ifBlank { serverUrl } ?: serverUrl)
        val code = parsed?.code.orEmpty()
        if (url.isEmpty()) {
            _state.update { it.copy(error = "Set a Chorus Sync server URL first.") }
            return
        }
        if (code.isEmpty()) {
            _state.update { it.copy(error = "Enter a room code.") }
            return
        }
        leave()
        _state.update {
            it.copy(
                status = LtStatus.CONNECTING,
                role = LtRole.GUEST,
                requesting = true,
                error = null,
                roomCode = code,
                serverUrl = url,
            )
        }
        connect(
            url = url,
            initialMessage = ClientMessage.JoinRoom(
                roomCode = code,
                username = username.ifBlank { "Listener" },
                avatar = avatar?.takeIf { it.isNotBlank() },
            ),
        )
    }

    fun leave() {
        val prev = activeSession
        activeSession = null
        sessionToken = null
        socketJob?.cancel()
        socketJob = null
        if (prev != null) {
            scope.launch {
                val _ = runCatching { prev.send(Frame.Text(SyncJson.codec.encodeToString<ClientMessage>(ClientMessage.LeaveRoom))) }
            }
        }
        _state.update {
            LtUiState(serverUrl = it.serverUrl)
        }
    }

    fun send(msg: ClientMessage) {
        val s = activeSession
        if (s == null) {
            if (msg is ClientMessage.Chat) {
                _state.update { it.copy(error = "Not connected to room. Reconnecting…") }
            }
            return
        }
        scope.launch {
            runCatching {
                s.send(Frame.Text(SyncJson.codec.encodeToString<ClientMessage>(msg)))
            }.onFailure { e ->
                _state.update { it.copy(error = e.message ?: "Failed to send message.") }
            }
        }
    }

    fun setRequireApproval(on: Boolean) = send(ClientMessage.SetRequireApproval(on))
    fun sendChat(text: String) {
        val trimmed = text.trim().take(500)
        if (trimmed.isEmpty()) return
        if (_state.value.status != LtStatus.CONNECTED || activeSession == null) {
            _state.update { it.copy(error = "Can't send message while disconnected.") }
            return
        }
        send(ClientMessage.Chat(trimmed))
    }
    fun approveJoin(userId: String) {
        _state.update { st -> st.copy(pendingJoins = st.pendingJoins.filterNot { it.userId == userId }) }
        send(ClientMessage.ApproveJoin(userId))
    }
    fun rejectJoin(userId: String) {
        _state.update { st -> st.copy(pendingJoins = st.pendingJoins.filterNot { it.userId == userId }) }
        send(ClientMessage.RejectJoin(userId))
    }
    fun kick(userId: String) = send(ClientMessage.KickUser(userId))
    fun transferHost(userId: String) = send(ClientMessage.TransferHost(userId))
    fun suggest(track: SyncTrack) = send(ClientMessage.Suggest(track))
    fun approveSuggestion(id: String) {
        _state.update { st -> st.copy(suggestions = st.suggestions.filterNot { it.id == id }) }
        send(ClientMessage.ApproveSuggestion(id))
    }
    fun rejectSuggestion(id: String) {
        _state.update { st -> st.copy(suggestions = st.suggestions.filterNot { it.id == id }) }
        send(ClientMessage.RejectSuggestion(id))
    }
    fun requestSync() = send(ClientMessage.RequestSync)
    fun broadcastPlayback(playback: ClientMessage.Playback) {
        if (_state.value.role == LtRole.HOST && _state.value.status == LtStatus.CONNECTED) {
            send(playback)
        }
    }

    private fun connect(url: String, initialMessage: ClientMessage) {
        socketJob = scope.launch {
            var attempt = 0
            while (isActive) {
                try {
                    _state.update { it.copy(status = LtStatus.CONNECTING) }
                    client.webSocket(url) {
                        activeSession = this
                        attempt = 0
                        val hello = sessionToken?.let { ClientMessage.Reconnect(it) } ?: initialMessage
                        send(Frame.Text(SyncJson.codec.encodeToString<ClientMessage>(hello)))

                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                handleIncoming(frame.readText())
                            }
                        }
                    }
                } catch (e: Throwable) {
                    if (!isActive) break
                    _state.update { it.copy(status = LtStatus.DISCONNECTED, error = e.message) }
                } finally {
                    activeSession = null
                }
                if (sessionToken == null && _state.value.requesting.not() && _state.value.role == LtRole.NONE) {
                    break
                }
                val waitMs = min(15_000L, 1_000L shl min(attempt, 4))
                attempt++
                delay(waitMs)
            }
        }
    }

    private fun handleIncoming(raw: String) {
        val msg = runCatching { SyncJson.codec.decodeFromString<ServerMessage>(raw) }.getOrNull() ?: return
        when (msg) {
            is ServerMessage.RoomCreated -> {
                sessionToken = msg.sessionToken
                applyRoomState(msg.state, myId = msg.userId, status = LtStatus.CONNECTED, requesting = false)
                _commands.tryEmit(LtSyncCommand.Republish)
            }
            is ServerMessage.JoinApproved -> {
                sessionToken = msg.sessionToken
                applyRoomState(msg.state, myId = msg.userId, status = LtStatus.CONNECTED, requesting = false)
            }
            is ServerMessage.JoinRejected -> {
                _state.update { it.copy(status = LtStatus.DISCONNECTED, role = LtRole.NONE, requesting = false, error = msg.reason) }
                socketJob?.cancel()
            }
            is ServerMessage.Reconnected -> {
                applyRoomState(msg.state, myId = msg.userId, status = LtStatus.CONNECTED, requesting = false)
            }
            is ServerMessage.JoinRequest -> {
                _state.update { st ->
                    val next = st.pendingJoins.filterNot { it.userId == msg.userId } +
                        LtPendingJoin(msg.userId, msg.username, msg.avatar)
                    st.copy(pendingJoins = next)
                }
            }
            is ServerMessage.UserJoined -> {
                _state.update { st ->
                    st.copy(users = st.users.filterNot { it.userId == msg.user.userId } + msg.user)
                }
                if (_state.value.role == LtRole.HOST) {
                    _commands.tryEmit(LtSyncCommand.Republish)
                }
            }
            is ServerMessage.UserLeft -> {
                _state.update { st ->
                    st.copy(users = st.users.filterNot { it.userId == msg.userId })
                }
            }
            is ServerMessage.UserDisconnected -> {
                _state.update { st ->
                    st.copy(users = st.users.map { if (it.userId == msg.userId) it.copy(isConnected = false) else it })
                }
            }
            is ServerMessage.UserReconnected -> {
                _state.update { st ->
                    st.copy(users = st.users.map { if (it.userId == msg.userId) it.copy(isConnected = true) else it })
                }
            }
            is ServerMessage.HostChanged -> {
                val becameHost = _state.value.role != LtRole.HOST && _state.value.myId == msg.hostId
                _state.update { st ->
                    val role = if (st.myId == msg.hostId) LtRole.HOST else LtRole.GUEST
                    st.copy(
                        role = role,
                        users = st.users.map { it.copy(isHost = it.userId == msg.hostId) },
                    )
                }
                if (becameHost) {
                    _commands.tryEmit(LtSyncCommand.Republish)
                }
            }
            is ServerMessage.SyncState -> {
                applyRoomState(msg.state, myId = _state.value.myId, status = LtStatus.CONNECTED, requesting = false)
            }
            is ServerMessage.SyncPlayback -> {
                _state.update { st ->
                    when (msg.kind) {
                        PlaybackKind.CHANGE_TRACK -> st.copy(currentTrack = msg.track, isPlaying = msg.playing, positionMs = msg.positionMs, queue = msg.queue ?: st.queue)
                        PlaybackKind.PLAY -> st.copy(isPlaying = true, positionMs = msg.positionMs)
                        PlaybackKind.PAUSE -> st.copy(isPlaying = false, positionMs = msg.positionMs)
                        PlaybackKind.SEEK -> st.copy(positionMs = msg.positionMs)
                        PlaybackKind.SYNC_QUEUE -> st.copy(queue = msg.queue ?: st.queue)
                        PlaybackKind.SET_VOLUME -> st
                    }
                }
                if (_state.value.role == LtRole.GUEST) {
                    _commands.tryEmit(LtSyncCommand.SyncPlayback(msg))
                }
            }
            is ServerMessage.SuggestionReceived -> {
                _state.update { st ->
                    st.copy(suggestions = st.suggestions.filterNot { it.id == msg.suggestion.id } + msg.suggestion)
                }
            }
            is ServerMessage.SuggestionApproved -> {
                _state.update { st -> st.copy(suggestions = st.suggestions.filterNot { it.id == msg.id }) }
            }
            is ServerMessage.SuggestionRejected -> {
                _state.update { st -> st.copy(suggestions = st.suggestions.filterNot { it.id == msg.id }) }
            }
            is ServerMessage.ChatMessage -> {
                val isControl = msg.text.startsWith("__RTC__:") ||
                    msg.text.startsWith("__TYPING__:") ||
                    msg.text.startsWith("__EVENT__:")
                if (isControl) {
                    _state.update { st -> st.copy(controlMessages = (st.controlMessages + msg).takeLast(40)) }
                } else {
                    _state.update { st -> st.copy(chatMessages = (st.chatMessages + msg).takeLast(200)) }
                }
            }
            is ServerMessage.Kicked -> {
                sessionToken = null
                _state.update { LtUiState(serverUrl = it.serverUrl, error = msg.reason) }
                socketJob?.cancel()
            }
            is ServerMessage.Error -> {
                _state.update { it.copy(error = msg.message) }
            }
            else -> Unit
        }
    }

    private fun applyRoomState(
        room: SyncRoomState,
        myId: String?,
        status: LtStatus,
        requesting: Boolean,
    ) {
        val role = when {
            myId == null -> LtRole.NONE
            room.hostId == myId -> LtRole.HOST
            else -> LtRole.GUEST
        }
        _state.update { st ->
            st.copy(
                status = status,
                role = role,
                requesting = requesting,
                error = null,
                roomCode = room.roomCode,
                myId = myId,
                requireApproval = room.requireApproval,
                users = room.users,
                currentTrack = room.currentTrack,
                isPlaying = room.isPlaying,
                positionMs = room.livePositionMs(currentEpochMillis()),
                queue = room.queue,
            )
        }
        _commands.tryEmit(LtSyncCommand.ApplyState(room))
    }
}

/**
 * Login-optional Device Link WebSocket session (Spotify Connect–style remote & handoff).
 */
class DeviceLinkSession(
    private val scope: CoroutineScope,
    private val client: HttpClient = createSyncHttpClient(),
) {
    private val _state = MutableStateFlow(LinkUiState())
    val state: StateFlow<LinkUiState> = _state.asStateFlow()

    private val _commands = MutableSharedFlow<LinkSyncCommand>(extraBufferCapacity = 32)
    val commands: SharedFlow<LinkSyncCommand> = _commands.asSharedFlow()

    private var socketJob: Job? = null
    private var activeSession: DefaultClientWebSocketSession? = null
    private var secret: String? = null
    private var wantPair = false
    private var onPairedCallback: ((secret: String, serverUrl: String) -> Unit)? = null

    fun connectWithSecret(
        serverUrl: String,
        secret: String,
        deviceId: String,
        deviceName: String,
        onPaired: ((secret: String, serverUrl: String) -> Unit)? = null,
    ) {
        val url = normalizeWsUrl(serverUrl)
        if (url.isEmpty() || secret.length < 16) return
        this.secret = secret
        this.onPairedCallback = onPaired
        _state.update {
            it.copy(
                status = LinkStatusMode.CONNECTING,
                error = null,
                serverUrl = url,
                selfDeviceId = deviceId,
                selfName = deviceName,
            )
        }
        startSocket(url, deviceId, deviceName)
    }

    fun startPairing(
        serverUrl: String,
        deviceId: String,
        deviceName: String,
        newSecret: String,
        onPaired: ((secret: String, serverUrl: String) -> Unit)? = null,
    ) {
        val url = normalizeWsUrl(serverUrl)
        if (url.isEmpty()) {
            _state.update { it.copy(error = "Set a Chorus Sync server URL first.") }
            return
        }
        wantPair = true
        if (activeSession != null && secret != null) {
            send(ClientMessage.PairStart)
            wantPair = false
            return
        }
        connectWithSecret(url, secret ?: newSecret, deviceId, deviceName, onPaired)
    }

    fun claimPairingCode(
        serverUrl: String,
        rawCode: String,
        deviceId: String,
        deviceName: String,
        onPaired: (secret: String, serverUrl: String) -> Unit,
    ) {
        val parsed = parseSyncInvite(rawCode)
        val url = normalizeWsUrl(parsed?.serverUrl?.ifBlank { serverUrl } ?: serverUrl)
        val code = parsed?.code.orEmpty()
        if (url.isEmpty()) {
            _state.update { it.copy(error = "Set a Chorus Sync server URL first.") }
            return
        }
        if (code.isEmpty()) {
            _state.update { it.copy(error = "Enter a 6-character pairing code.") }
            return
        }
        this.onPairedCallback = onPaired
        _state.update { it.copy(status = LinkStatusMode.CONNECTING, error = null, serverUrl = url) }
        scope.launch {
            runCatching {
                client.webSocket(url) {
                    send(Frame.Text(SyncJson.codec.encodeToString<ClientMessage>(ClientMessage.PairClaim(code))))
                    for (frame in incoming) {
                        if (frame !is Frame.Text) continue
                        val msg = runCatching { SyncJson.codec.decodeFromString<ServerMessage>(frame.readText()) }.getOrNull() ?: continue
                        when (msg) {
                            is ServerMessage.Paired -> {
                                onPaired(msg.secret, url)
                                connectWithSecret(url, msg.secret, deviceId, deviceName, onPaired)
                                return@webSocket
                            }
                            is ServerMessage.Error -> {
                                _state.update { it.copy(status = LinkStatusMode.OFF, error = msg.message) }
                                return@webSocket
                            }
                            else -> Unit
                        }
                    }
                }
            }.onFailure { e ->
                _state.update { it.copy(status = LinkStatusMode.OFF, error = e.message) }
            }
        }
    }

    fun cancelPairing() {
        wantPair = false
        _state.update { it.copy(pairing = null) }
    }

    fun disconnectAndForget() {
        secret = null
        wantPair = false
        socketJob?.cancel()
        socketJob = null
        activeSession = null
        _state.update { LinkUiState(serverUrl = it.serverUrl, selfDeviceId = it.selfDeviceId, selfName = it.selfName) }
    }

    fun sendRemote(action: RemoteAction, to: String? = null) {
        val elem = SyncJson.codec.encodeToJsonElement(action)
        send(ClientMessage.Remote(action = elem, to = to))
    }

    fun publishStatus(status: LinkStatusPayload) {
        if (!_state.value.isPlayer) return
        val elem = SyncJson.codec.encodeToJsonElement(status)
        send(ClientMessage.LinkStatus(elem))
    }

    fun publishPlayback(playback: ClientMessage.Playback) {
        val isPlayer = _state.value.isPlayer
        val allowTakeover = playback.kind == PlaybackKind.CHANGE_TRACK && playback.playing
        if (!isPlayer && !allowTakeover) return
        send(playback)
    }

    fun send(msg: ClientMessage) {
        val s = activeSession ?: return
        scope.launch {
            val _ = runCatching { s.send(Frame.Text(SyncJson.codec.encodeToString<ClientMessage>(msg))) }
        }
    }

    private fun startSocket(url: String, deviceId: String, deviceName: String) {
        socketJob?.cancel()
        socketJob = scope.launch {
            var attempt = 0
            while (isActive && secret != null) {
                try {
                    client.webSocket(url) {
                        activeSession = this
                        attempt = 0
                        send(
                            Frame.Text(
                                SyncJson.codec.encodeToString<ClientMessage>(
                                    ClientMessage.JoinLink(
                                        secret = secret!!,
                                        deviceId = deviceId,
                                        name = deviceName.ifBlank { "Device" },
                                    ),
                                ),
                            ),
                        )
                        for (frame in incoming) {
                            if (frame is Frame.Text) {
                                handleIncoming(frame.readText())
                            }
                        }
                    }
                } catch (e: Throwable) {
                    if (!isActive) break
                    _state.update { it.copy(status = LinkStatusMode.CONNECTING, error = e.message) }
                } finally {
                    activeSession = null
                }
                val waitMs = min(15_000L, 1_000L shl min(attempt, 4))
                attempt++
                delay(waitMs)
            }
        }
    }

    private fun handleIncoming(raw: String) {
        val msg = runCatching { SyncJson.codec.decodeFromString<ServerMessage>(raw) }.getOrNull() ?: return
        when (msg) {
            is ServerMessage.LinkJoined -> {
                val decodedStatus = msg.status?.let {
                    runCatching { SyncJson.codec.decodeFromJsonElement<LinkStatusPayload>(it) }.getOrNull()
                }
                val selfId = _state.value.selfDeviceId
                val playerUser = msg.state.users.find { it.userId == msg.state.hostId }
                _state.update {
                    it.copy(
                        status = LinkStatusMode.CONNECTED,
                        error = null,
                        devices = msg.state.users.filter { u -> u.userId != selfId }.map { u ->
                            LinkDeviceInfo(u.userId, u.username, u.isConnected)
                        },
                        playerId = msg.state.hostId.ifEmpty { null },
                        playerName = playerUser?.username,
                        playerOnline = playerUser?.isConnected ?: false,
                        track = msg.state.currentTrack,
                        isPlaying = msg.state.isPlaying,
                        positionMs = msg.state.positionMs,
                        lastUpdateMs = msg.state.lastUpdateMs,
                        remote = msg.state.hostId.isNotEmpty() && msg.state.hostId != selfId,
                        remoteStatus = decodedStatus ?: it.remoteStatus,
                    )
                }
                if (wantPair) {
                    wantPair = false
                    send(ClientMessage.PairStart)
                }
                _commands.tryEmit(LinkSyncCommand.Republish)
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.PairCode -> {
                _state.update {
                    it.copy(pairing = LinkPairingInfo(msg.code, currentEpochMillis() + msg.expiresInS * 1000L))
                }
            }
            is ServerMessage.UserJoined -> {
                val selfId = _state.value.selfDeviceId
                if (msg.user.userId == selfId) return
                _state.update { st ->
                    val next = st.devices.filterNot { it.id == msg.user.userId } +
                        LinkDeviceInfo(msg.user.userId, msg.user.username, msg.user.isConnected)
                    st.copy(devices = next)
                }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.UserDisconnected -> {
                _state.update { st ->
                    st.copy(
                        devices = st.devices.map { if (it.id == msg.userId) it.copy(online = false) else it },
                        playerOnline = if (st.playerId == msg.userId) false else st.playerOnline,
                    )
                }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.UserReconnected -> {
                _state.update { st ->
                    st.copy(
                        devices = st.devices.map { if (it.id == msg.userId) it.copy(online = true) else it },
                        playerOnline = if (st.playerId == msg.userId) true else st.playerOnline,
                    )
                }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.HostChanged -> {
                val selfId = _state.value.selfDeviceId
                val wasPlayer = _state.value.isPlayer
                val playerName = if (msg.hostId == selfId) _state.value.selfName else _state.value.devices.find { it.id == msg.hostId }?.name
                _state.update { st ->
                    st.copy(
                        playerId = msg.hostId,
                        playerName = playerName,
                        playerOnline = true,
                        remote = msg.hostId != selfId,
                    )
                }
                if (wasPlayer && msg.hostId != selfId) {
                    _commands.tryEmit(LinkSyncCommand.HostLost)
                }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.SyncPlayback -> {
                _state.update { st ->
                    when (msg.kind) {
                        PlaybackKind.CHANGE_TRACK -> st.copy(track = msg.track, isPlaying = msg.playing, positionMs = msg.positionMs, lastUpdateMs = msg.serverTimeMs)
                        PlaybackKind.PLAY -> st.copy(isPlaying = true, positionMs = msg.positionMs, lastUpdateMs = msg.serverTimeMs)
                        PlaybackKind.PAUSE -> st.copy(isPlaying = false, positionMs = msg.positionMs, lastUpdateMs = msg.serverTimeMs)
                        PlaybackKind.SEEK -> st.copy(positionMs = msg.positionMs, lastUpdateMs = msg.serverTimeMs)
                        PlaybackKind.SYNC_QUEUE, PlaybackKind.SET_VOLUME -> st
                    }
                }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.Remote -> {
                val action = runCatching { SyncJson.codec.decodeFromJsonElement<RemoteAction>(msg.action) }.getOrNull() ?: return
                if (action == RemoteAction.TakeOver) {
                    _commands.tryEmit(LinkSyncCommand.TakeOver)
                } else if (_state.value.isPlayer) {
                    _commands.tryEmit(LinkSyncCommand.Remote(action))
                }
            }
            is ServerMessage.LinkStatus -> {
                val decoded = runCatching { SyncJson.codec.decodeFromJsonElement<LinkStatusPayload>(msg.status) }.getOrNull() ?: return
                _state.update { it.copy(remoteStatus = decoded) }
                _commands.tryEmit(LinkSyncCommand.Changed)
            }
            is ServerMessage.Error -> {
                _state.update { it.copy(error = msg.message) }
            }
            else -> Unit
        }
    }
}

const val DEFAULT_SYNC_SERVER_URL: String = "wss://chorus-sync.chorus-music.workers.dev/ws"

fun normalizeWsUrl(raw: String): String {
    var url = raw.trim()
    if (url.isEmpty()) return ""
    if (!url.startsWith("wss://") && !url.startsWith("ws://")) {
        url = "wss://$url"
    }
    val withoutScheme = url.removePrefix("wss://").removePrefix("ws://")
    if (!withoutScheme.contains('/')) {
        url += "/ws"
    }
    return url
}
