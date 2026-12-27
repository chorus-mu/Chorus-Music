package com.music.chorus.sync

import android.content.Context
import android.os.SystemClock
import android.util.Base64
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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
import pushkar.chorus.music.sync.LtRole
import pushkar.chorus.music.sync.LtSyncCommand
import pushkar.chorus.music.sync.LtUiState
import pushkar.chorus.music.sync.PlaybackKind
import pushkar.chorus.music.sync.RemoteAction
import pushkar.chorus.music.sync.SyncTrack
import java.security.SecureRandom
import kotlin.math.abs

/**
 * Process-scoped manager bridging Chorus's shared KMP sync sessions (`:shared/commonMain`)
 * to Android DataStore and Compose UI. Works identically with or without YouTube Music login.
 */
object ChorusSyncManager {
    /** Toggle to `true` once Chorus Desktop ships to production to reveal Chorus Connect UI. */
    const val SHOW_DEVICE_LINK_UI: Boolean = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val lt = ListenTogetherSession(scope)
    val link = DeviceLinkSession(scope)

    val ltState: StateFlow<LtUiState> get() = lt.state
    val linkState: StateFlow<LinkUiState> get() = link.state

    @Volatile
    private var initialized = false
    private var playerBridgeJob: Job? = null
    @Volatile
    private var activeConnection: PlayerConnection? = null
    @Volatile
    private var applyingRemoteUntilElapsedMs: Long = 0L

    private fun markApplyingRemote(durationMs: Long = 1_500L) {
        applyingRemoteUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
    }

    private fun isApplyingRemote(): Boolean =
        SystemClock.elapsedRealtime() < applyingRemoteUntilElapsedMs

    private fun compensatedPositionMs(positionMs: Long, serverTimeMs: Long, playing: Boolean): Long {
        if (!playing || serverTimeMs <= 0L) return positionMs.coerceAtLeast(0L)
        val elapsed = System.currentTimeMillis() - serverTimeMs
        val adjusted = if (elapsed in 1..60_000L) positionMs + elapsed else positionMs
        return adjusted.coerceAtLeast(0L)
    }

    private suspend fun applyRemotePlayPause(
        connection: PlayerConnection,
        shouldPlay: Boolean,
        targetPositionMs: Long,
    ) {
        markApplyingRemote(1_200L)
        withContext(Dispatchers.Main) {
            runCatching {
                val player = connection.player
                val currentPos = player.currentPosition.coerceAtLeast(0L)
                if (targetPositionMs >= 0L && abs(currentPos - targetPositionMs) > 1_200L) {
                    player.seekTo(targetPositionMs)
                }
                if (shouldPlay) {
                    if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                        player.prepare()
                    }
                    player.playWhenReady = true
                    player.play()
                } else {
                    player.playWhenReady = false
                    player.pause()
                }
            }
        }
    }

    private suspend fun applyRemoteTrack(
        connection: PlayerConnection,
        track: SyncTrack,
        targetPositionMs: Long,
        shouldPlay: Boolean,
    ) {
        if (track.id.isBlank()) return
        markApplyingRemote(2_500L)
        val currentId = connection.mediaMetadata.value?.id
        if (currentId == track.id) {
            applyRemotePlayPause(connection, shouldPlay, targetPositionMs)
            return
        }
        withContext(Dispatchers.Main) {
            runCatching {
                val meta = MediaMetadata(
                    id = track.id,
                    title = track.title,
                    artists = listOf(MediaMetadata.Artist(id = null, name = track.artist)),
                    duration = (track.durationMs / 1000L).toInt().coerceAtLeast(0),
                    thumbnailUrl = track.thumbnail,
                )
                connection.playQueue(YouTubeQueue(WatchEndpoint(videoId = track.id), meta))
                if (!shouldPlay) {
                    connection.player.playWhenReady = false
                    connection.player.pause()
                }
            }
        }
        // Wait briefly for the new track to load, then enforce target position & play/pause state.
        if (targetPositionMs > 1_200L || !shouldPlay) {
            for (i in 0 until 20) {
                delay(150L)
                val ready = withContext(Dispatchers.Main) {
                    runCatching {
                        val player = connection.player
                        if (connection.mediaMetadata.value?.id == track.id && player.playbackState != Player.STATE_IDLE) {
                            markApplyingRemote(1_200L)
                            if (targetPositionMs > 1_200L && abs(player.currentPosition - targetPositionMs) > 1_200L) {
                                player.seekTo(targetPositionMs)
                            }
                            if (shouldPlay) {
                                player.playWhenReady = true
                                player.play()
                            } else {
                                player.playWhenReady = false
                                player.pause()
                            }
                            true
                        } else {
                            false
                        }
                    }.getOrDefault(false)
                }
                if (ready) break
            }
        }
    }

    private suspend fun publishCurrentState(connection: PlayerConnection) {
        val meta = connection.mediaMetadata.value ?: return
        val id = meta.id.takeIf { it.isNotBlank() } ?: return
        val (posMs, playing) = withContext(Dispatchers.Main) {
            val pos = runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
            val intentPlaying = runCatching {
                connection.player.playWhenReady && connection.player.playbackState != Player.STATE_ENDED
            }.getOrDefault(connection.isPlayWhenReady.value)
            pos to intentPlaying
        }
        val track = SyncTrack(
            id = id,
            title = meta.title,
            artist = meta.artists.joinToString(", ") { it.name },
            thumbnail = meta.thumbnailUrl,
            durationMs = meta.duration.toLong().coerceAtLeast(0L) * 1000L,
        )
        val pb = ClientMessage.Playback(
            kind = PlaybackKind.CHANGE_TRACK,
            positionMs = posMs,
            track = track,
            playing = playing,
        )
        lt.broadcastPlayback(pb)
        link.publishPlayback(pb)
    }

    /**
     * Broadcasts a stop/clear when the host dismisses the mini player so guests
     * immediately pause and clear the room player instead of staying stuck playing.
     */
    fun notifyHostClearedPlayer() {
        if (ltState.value.role != LtRole.HOST) return
        val pb = ClientMessage.Playback(
            kind = PlaybackKind.PAUSE,
            positionMs = 0L,
            track = null,
            playing = false,
        )
        lt.broadcastPlayback(pb)
        link.publishPlayback(pb)
    }

    fun attachPlayer(connection: PlayerConnection) {
        activeConnection = connection
        playerBridgeJob?.cancel()
        playerBridgeJob = scope.launch {
            // Immediately share whatever is already loaded/playing on attach
            publishCurrentState(connection)

            launch {
                var lastPlayingIntent: Boolean? = null
                connection.isPlayWhenReady.collect { playingIntent ->
                    if (!isApplyingRemote() && lastPlayingIntent != null && lastPlayingIntent != playingIntent) {
                        val posMs = withContext(Dispatchers.Main) {
                            runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                        }
                        val meta = connection.mediaMetadata.value
                        val track = meta?.takeIf { it.id.isNotBlank() }?.let {
                            SyncTrack(
                                id = it.id,
                                title = it.title,
                                artist = it.artists.joinToString(", ") { a -> a.name },
                                thumbnail = it.thumbnailUrl,
                                durationMs = it.duration.toLong().coerceAtLeast(0L) * 1000L,
                            )
                        }
                        val pb = ClientMessage.Playback(
                            kind = if (playingIntent) PlaybackKind.PLAY else PlaybackKind.PAUSE,
                            positionMs = posMs,
                            track = track,
                            playing = playingIntent,
                        )
                        lt.broadcastPlayback(pb)
                        link.publishPlayback(pb)
                    }
                    lastPlayingIntent = playingIntent
                }
            }
            launch {
                var lastTrackId: String? = null
                connection.mediaMetadata.collect { meta ->
                    val id = meta?.id?.takeIf { it.isNotBlank() } ?: return@collect
                    if (!isApplyingRemote() && lastTrackId != id) {
                        val (posMs, playingIntent) = withContext(Dispatchers.Main) {
                            val pos = runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                            val intent = runCatching {
                                connection.player.playWhenReady && connection.player.playbackState != Player.STATE_ENDED
                            }.getOrDefault(connection.isPlayWhenReady.value)
                            pos to intent
                        }
                        val track = SyncTrack(
                            id = id,
                            title = meta.title,
                            artist = meta.artists.joinToString(", ") { it.name },
                            thumbnail = meta.thumbnailUrl,
                            durationMs = meta.duration.toLong().coerceAtLeast(0L) * 1000L,
                        )
                        val pb = ClientMessage.Playback(
                            kind = PlaybackKind.CHANGE_TRACK,
                            positionMs = posMs,
                            track = track,
                            playing = playingIntent,
                        )
                        lt.broadcastPlayback(pb)
                        link.publishPlayback(pb)
                    }
                    lastTrackId = id
                }
            }
            launch {
                lt.commands.collect { cmd ->
                    when (cmd) {
                        is LtSyncCommand.Republish -> publishCurrentState(connection)
                        is LtSyncCommand.ApplyState -> {
                            if (lt.state.value.role == LtRole.GUEST) {
                                val track = cmd.state.currentTrack
                                if (track != null) {
                                    val targetPos = cmd.state.livePositionMs(System.currentTimeMillis())
                                    applyRemoteTrack(connection, track, targetPos, cmd.state.isPlaying)
                                }
                            }
                        }
                        is LtSyncCommand.SyncPlayback -> {
                            val p = cmd.playback
                            when (p.kind) {
                                PlaybackKind.CHANGE_TRACK -> {
                                    val t = p.track ?: return@collect
                                    val targetPos = compensatedPositionMs(p.positionMs, p.serverTimeMs, p.playing)
                                    applyRemoteTrack(connection, t, targetPos, p.playing)
                                }
                                PlaybackKind.PLAY -> {
                                    val targetPos = compensatedPositionMs(p.positionMs, p.serverTimeMs, true)
                                    applyRemotePlayPause(connection, shouldPlay = true, targetPositionMs = targetPos)
                                }
                                PlaybackKind.PAUSE -> {
                                    applyRemotePlayPause(connection, shouldPlay = false, targetPositionMs = p.positionMs.coerceAtLeast(0L))
                                }
                                PlaybackKind.SEEK -> {
                                    markApplyingRemote(800L)
                                    withContext(Dispatchers.Main) {
                                        val _ = runCatching { connection.player.seekTo(p.positionMs.coerceAtLeast(0L)) }
                                    }
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
            launch {
                link.commands.collect { cmd ->
                    when (cmd) {
                        is LinkSyncCommand.Republish -> {
                            if (link.state.value.isPlayer) {
                                publishCurrentState(connection)
                            }
                        }
                        is LinkSyncCommand.TakeOver -> {
                            val st = link.state.value
                            val remoteTrack = st.track
                            if (!st.isPlayer && remoteTrack != null) {
                                val targetPos = st.livePositionMs(System.currentTimeMillis())
                                applyRemoteTrack(connection, remoteTrack, targetPos, shouldPlay = true)
                                link.publishPlayback(
                                    ClientMessage.Playback(
                                        kind = PlaybackKind.CHANGE_TRACK,
                                        positionMs = targetPos,
                                        track = remoteTrack,
                                        playing = true,
                                    ),
                                )
                            } else {
                                publishCurrentState(connection)
                            }
                        }
                        is LinkSyncCommand.Changed -> Unit
                        is LinkSyncCommand.HostLost -> {
                            markApplyingRemote(1_000L)
                            withContext(Dispatchers.Main) {
                                val _ = runCatching {
                                    connection.player.playWhenReady = false
                                    connection.player.pause()
                                }
                            }
                        }
                        is LinkSyncCommand.Remote -> {
                            when (val a = cmd.action) {
                                RemoteAction.Play -> {
                                    val pos = withContext(Dispatchers.Main) {
                                        runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                                    }
                                    applyRemotePlayPause(connection, shouldPlay = true, targetPositionMs = pos)
                                }
                                RemoteAction.Pause -> {
                                    val pos = withContext(Dispatchers.Main) {
                                        runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                                    }
                                    applyRemotePlayPause(connection, shouldPlay = false, targetPositionMs = pos)
                                }
                                RemoteAction.Next -> withContext(Dispatchers.Main) { val _ = runCatching { connection.player.seekToNext() } }
                                RemoteAction.Previous -> withContext(Dispatchers.Main) { val _ = runCatching { connection.player.seekToPrevious() } }
                                is RemoteAction.Seek -> {
                                    markApplyingRemote(800L)
                                    withContext(Dispatchers.Main) {
                                        val _ = runCatching { connection.player.seekTo(a.positionMs.coerceAtLeast(0L)) }
                                    }
                                }
                                is RemoteAction.SetVolume -> withContext(Dispatchers.Main) {
                                    val _ = runCatching { connection.player.volume = a.volume.toFloat().coerceIn(0f, 1f) }
                                }
                                is RemoteAction.PlayTrack -> {
                                    applyRemoteTrack(connection, a.track, targetPositionMs = 0L, shouldPlay = true)
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    /** Pulls playback from the active remote Chorus Connect device onto this phone. */
    fun pullPlaybackToThisPhone() {
        val connection = activeConnection ?: return
        val st = link.state.value
        scope.launch {
            val remoteTrack = st.track
            if (remoteTrack != null) {
                val targetPos = st.livePositionMs(System.currentTimeMillis())
                val shouldPlay = st.isPlaying
                applyRemoteTrack(connection, remoteTrack, targetPos, shouldPlay)
                link.publishPlayback(
                    ClientMessage.Playback(
                        kind = PlaybackKind.CHANGE_TRACK,
                        positionMs = targetPos,
                        track = remoteTrack,
                        playing = shouldPlay,
                    ),
                )
            } else {
                publishCurrentState(connection)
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
                avatar = AvatarSync.resolveAvatarUrl(finalAvatar),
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
                avatar = AvatarSync.resolveAvatarUrl(finalAvatar),
            )
        }
    }

    fun updateAvatarFromUri(context: Context, uri: android.net.Uri, onDone: (String?) -> Unit = {}) {
        val app = context.applicationContext
        scope.launch {
            val result = AvatarSync.uploadFromUri(app, uri).getOrNull()
            onDone(result)
        }
    }
}
