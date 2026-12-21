package com.music.chorus.sync

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.playback.PlayerConnection
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.models.MediaMetadata
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.sync.ClientMessage
import pushkar.chorus.music.sync.DeviceLinkSession
import pushkar.chorus.music.sync.LinkSyncCommand
import pushkar.chorus.music.sync.LinkUiState
import pushkar.chorus.music.sync.ListenTogetherSession
import pushkar.chorus.music.sync.LtSyncCommand
import pushkar.chorus.music.sync.LtUiState
import pushkar.chorus.music.sync.PlaybackKind
import pushkar.chorus.music.sync.RemoteAction
import pushkar.chorus.music.sync.SyncTrack
import java.security.SecureRandom

/**
 * Process-scoped manager bridging Chorus's shared KMP sync sessions (`:shared/commonMain`)
 * to Android DataStore and Compose UI. Works identically with or without YouTube Music login.
 */
object ChorusSyncManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val lt = ListenTogetherSession(scope)
    val link = DeviceLinkSession(scope)

    val ltState: StateFlow<LtUiState> get() = lt.state
    val linkState: StateFlow<LinkUiState> get() = link.state

    @Volatile
    private var initialized = false
    private var playerBridgeJob: Job? = null

    fun attachPlayer(connection: PlayerConnection) {
        playerBridgeJob?.cancel()
        playerBridgeJob = scope.launch {
            launch {
                var lastPlaying: Boolean? = null
                connection.isPlaying.collect { playing ->
                    if (lastPlaying != null && lastPlaying != playing) {
                        val posMs = withContext(Dispatchers.Main) {
                            runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                        }
                        val pb = ClientMessage.Playback(
                            kind = if (playing) PlaybackKind.PLAY else PlaybackKind.PAUSE,
                            positionMs = posMs,
                            playing = playing,
                        )
                        lt.broadcastPlayback(pb)
                        link.publishPlayback(pb)
                    }
                    lastPlaying = playing
                }
            }
            launch {
                var lastTrackId: String? = null
                connection.mediaMetadata.collect { meta ->
                    val id = meta?.id?.takeIf { it.isNotBlank() } ?: return@collect
                    if (lastTrackId != null && lastTrackId != id) {
                        val track = SyncTrack(
                            id = id,
                            title = meta.title,
                            artist = meta.artists.joinToString(", ") { it.name },
                            thumbnail = meta.thumbnailUrl,
                            durationMs = meta.duration.toLong().coerceAtLeast(0L) * 1000L,
                        )
                        val pb = ClientMessage.Playback(
                            kind = PlaybackKind.CHANGE_TRACK,
                            positionMs = 0L,
                            track = track,
                            playing = connection.isPlaying.value,
                        )
                        lt.broadcastPlayback(pb)
                        link.publishPlayback(pb)
                    }
                    lastTrackId = id
                }
            }
            launch {
                lt.commands.collect { cmd ->
                    if (cmd is LtSyncCommand.SyncPlayback) {
                        val p = cmd.playback
                        withContext(Dispatchers.Main) {
                            runCatching {
                                when (p.kind) {
                                    PlaybackKind.CHANGE_TRACK -> {
                                        val t = p.track ?: return@runCatching
                                        val meta = MediaMetadata(
                                            id = t.id,
                                            title = t.title,
                                            artists = listOf(MediaMetadata.Artist(id = null, name = t.artist)),
                                            duration = (t.durationMs / 1000L).toInt().coerceAtLeast(0),
                                            thumbnailUrl = t.thumbnail,
                                        )
                                        connection.playQueue(
                                            YouTubeQueue(WatchEndpoint(videoId = t.id), meta),
                                        )
                                    }
                                    PlaybackKind.PLAY -> {
                                        connection.player.seekTo(p.positionMs.coerceAtLeast(0L))
                                        connection.player.play()
                                    }
                                    PlaybackKind.PAUSE -> {
                                        connection.player.seekTo(p.positionMs.coerceAtLeast(0L))
                                        connection.player.pause()
                                    }
                                    PlaybackKind.SEEK -> {
                                        connection.player.seekTo(p.positionMs.coerceAtLeast(0L))
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
            launch {
                link.commands.collect { cmd ->
                    withContext(Dispatchers.Main) {
                        runCatching {
                            when (cmd) {
                                is LinkSyncCommand.HostLost -> connection.player.pause()
                                is LinkSyncCommand.Remote -> when (val a = cmd.action) {
                                    RemoteAction.Play -> connection.player.play()
                                    RemoteAction.Pause -> connection.player.pause()
                                    RemoteAction.Next -> connection.player.seekToNext()
                                    RemoteAction.Previous -> connection.player.seekToPrevious()
                                    is RemoteAction.Seek -> connection.player.seekTo(a.positionMs.coerceAtLeast(0L))
                                    is RemoteAction.SetVolume -> connection.player.volume = a.volume.toFloat().coerceIn(0f, 1f)
                                    is RemoteAction.PlayTrack -> {
                                        val t = a.track
                                        val meta = MediaMetadata(
                                            id = t.id,
                                            title = t.title,
                                            artists = listOf(MediaMetadata.Artist(id = null, name = t.artist)),
                                            duration = (t.durationMs / 1000L).toInt().coerceAtLeast(0),
                                            thumbnailUrl = t.thumbnail,
                                        )
                                        connection.playQueue(
                                            YouTubeQueue(WatchEndpoint(videoId = t.id), meta),
                                        )
                                    }
                                    else -> Unit
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            initialized = true
            val app = context.applicationContext
            scope.launch {
                val cfg = SyncPreferences.getOrCreate(app)
                if (cfg.linkSecret.length >= 16 && cfg.serverUrl.isNotBlank()) {
                    link.connectWithSecret(
                        serverUrl = cfg.serverUrl,
                        secret = cfg.linkSecret,
                        deviceId = cfg.deviceId,
                        deviceName = cfg.displayName,
                    )
                }
            }
        }
    }

    fun generateSecret(): String {
        val bytes = ByteArray(32)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    fun startPairing(context: Context) {
        val app = context.applicationContext
        scope.launch {
            val cfg = SyncPreferences.getOrCreate(app)
            val secret = cfg.linkSecret.takeIf { it.length >= 16 } ?: generateSecret().also {
                SyncPreferences.setLinkSecret(app, it)
            }
            link.startPairing(
                serverUrl = cfg.serverUrl,
                deviceId = cfg.deviceId,
                deviceName = cfg.displayName,
                newSecret = secret,
            ) { savedSecret, savedUrl ->
                scope.launch {
                    SyncPreferences.setLinkSecret(app, savedSecret)
                    SyncPreferences.setServerUrl(app, savedUrl)
                }
            }
        }
    }

    fun claimPairing(context: Context, rawCode: String) {
        val app = context.applicationContext
        scope.launch {
            val cfg = SyncPreferences.getOrCreate(app)
            link.claimPairingCode(
                serverUrl = cfg.serverUrl,
                rawCode = rawCode,
                deviceId = cfg.deviceId,
                deviceName = cfg.displayName,
            ) { savedSecret, savedUrl ->
                scope.launch {
                    SyncPreferences.setLinkSecret(app, savedSecret)
                    SyncPreferences.setServerUrl(app, savedUrl)
                }
            }
        }
    }

    fun unlinkAll(context: Context) {
        val app = context.applicationContext
        link.disconnectAndForget()
        scope.launch {
            SyncPreferences.setLinkSecret(app, "")
        }
    }

    fun playOn(deviceId: String) {
        if (deviceId.isNotBlank()) {
            link.sendRemote(RemoteAction.TakeOver, to = deviceId)
        }
    }

    fun createRoom(context: Context, username: String, avatar: String?, requireApproval: Boolean) {
        val app = context.applicationContext
        scope.launch {
            val cfg = SyncPreferences.getOrCreate(app)
            val finalName = username.trim().ifBlank { cfg.displayName }
            val finalAvatar = avatar?.trim()?.ifBlank { null } ?: cfg.avatarUrl.ifBlank { null }
            SyncPreferences.setDisplayName(app, finalName)
            lt.createRoom(
                serverUrl = cfg.serverUrl,
                username = finalName,
                avatar = finalAvatar,
                requireApproval = requireApproval,
            )
        }
    }

    fun joinRoom(context: Context, roomCode: String, username: String, avatar: String?) {
        val app = context.applicationContext
        scope.launch {
            val cfg = SyncPreferences.getOrCreate(app)
            val finalName = username.trim().ifBlank { cfg.displayName }
            val finalAvatar = avatar?.trim()?.ifBlank { null } ?: cfg.avatarUrl.ifBlank { null }
            SyncPreferences.setDisplayName(app, finalName)
            lt.joinRoom(
                serverUrl = cfg.serverUrl,
                roomCode = roomCode,
                username = finalName,
                avatar = finalAvatar,
            )
        }
    }
}
