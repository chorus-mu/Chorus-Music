package com.music.chorus.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Base64
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.music.innertube.YouTube
import java.util.UUID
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
    val latencyMs: StateFlow<Long> get() = lt.latencyMs

    val isInJammingRoom: Boolean
        get() = ltState.value.let { it.role != LtRole.NONE && !it.roomCode.isNullOrBlank() }

    /** Ephemeral live reaction signal for Zoom-style floating emojis & combo bursts (never saved in chat). */
    data class LiveReactionEvent(
        val id: String,
        val emoji: String,
        val userId: String,
        val isBurst: Boolean,
        val burstCount: Int,
        val receivedAtMs: Long = System.currentTimeMillis(),
    )

    const val REACTION_PREFIX: String = "__REACT__:"

    private val _liveReactions = MutableSharedFlow<LiveReactionEvent>(extraBufferCapacity = 64)
    val liveReactions: SharedFlow<LiveReactionEvent> = _liveReactions.asSharedFlow()

    @Volatile
    private var lastHandledReactionId: String? = null
    @Volatile
    private var lastPrebufferedTrackId: String? = null
    private var networkCallbackRegistered = false
    private var scheduledPlayJob: Job? = null

    fun sendReaction(emoji: String, burstCount: Int = 1, isBurst: Boolean = false) {
        val clean = emoji.trim().take(8)
        if (clean.isEmpty()) return
        val myId = ltState.value.myId.orEmpty()
        // Optimistic instant local spawn (0ms latency for the sender).
        _liveReactions.tryEmit(
            LiveReactionEvent(
                id = "local_${UUID.randomUUID()}",
                emoji = clean,
                userId = myId,
                isBurst = isBurst,
                burstCount = burstCount.coerceIn(1, 18),
            ),
        )
        if (ltState.value.status == pushkar.chorus.music.sync.LtStatus.CONNECTED) {
            lt.sendChat("${REACTION_PREFIX}$clean:${burstCount.coerceIn(1, 18)}:${if (isBurst) 1 else 0}")
        }
    }

    /** Called by MusicService when a Guest regains audio focus (e.g. phone call ends). */
    fun catchUpGuestToLiveRoom() {
        val conn = activeConnection ?: return
        val st = lt.state.value
        if (st.role != LtRole.GUEST || !st.isPlaying) return
        val targetPos = st.positionMs + lt.latencyMs.value.coerceIn(0L, 1_000L)
        scope.launch {
            applyRemotePlayPause(
                connection = conn,
                shouldPlay = true,
                targetPositionMs = targetPos.coerceAtLeast(0L),
            )
        }
    }

    @Volatile
    private var initialized = false
    private var playerBridgeJob: Job? = null
    private var driftNudgeJob: Job? = null
    @Volatile
    private var activeConnection: PlayerConnection? = null
    private var activePlayerListener: Player.Listener? = null
    @Volatile
    private var applyingRemoteUntilElapsedMs: Long = 0L

    // Object-scoped so MainActivity stop/start rebinds never swallow the first play/pause change.
    @Volatile
    private var lastPublishedPlayingIntent: Boolean? = null
    @Volatile
    private var lastPublishedTrackId: String? = null

    private fun markApplyingRemote(durationMs: Long = 1_500L) {
        applyingRemoteUntilElapsedMs = SystemClock.elapsedRealtime() + durationMs
    }

    private fun isApplyingRemote(): Boolean =
        lt.state.value.role != LtRole.HOST && SystemClock.elapsedRealtime() < applyingRemoteUntilElapsedMs

    private fun compensatedPositionMs(positionMs: Long, serverTimeMs: Long, playing: Boolean): Long {
        if (!playing || serverTimeMs <= 0L) return positionMs.coerceAtLeast(0L)
        val elapsed = System.currentTimeMillis() - serverTimeMs
        val halfRtt = lt.latencyMs.value.coerceIn(0L, 1_000L)
        val adjusted = if (elapsed in 1..60_000L) positionMs + elapsed + halfRtt else positionMs + halfRtt
        return adjusted.coerceAtLeast(0L)
    }

    /**
     * Tight low-latency drift correction:
     * - |drift| > 450ms -> immediate seekTo
     * - 80ms < |drift| <= 450ms while playing -> smooth 1.03x / 0.97x catch-up nudge (zero click/pop)
     */
    private fun correctDrift(connection: PlayerConnection, targetPositionMs: Long, shouldPlay: Boolean) {
        val player = connection.player
        val currentPos = player.currentPosition.coerceAtLeast(0L)
        val drift = targetPositionMs - currentPos // positive = guest is behind host
        if (abs(drift) > 450L) {
            driftNudgeJob?.cancel()
            runCatching { player.setPlaybackSpeed(1.0f) }
                .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to reset playback speed") }
            player.seekTo(targetPositionMs)
        } else if (shouldPlay && abs(drift) > 80L) {
            driftNudgeJob?.cancel()
            val speed = if (drift > 0L) 1.03f else 0.97f
            val holdMs = (abs(drift) / 0.03f).toLong().coerceIn(200L, 1_500L)
            runCatching { player.setPlaybackSpeed(speed) }
                .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to apply drift nudge speed %s", speed) }
            driftNudgeJob = scope.launch {
                delay(holdMs)
                withContext(Dispatchers.Main) {
                    runCatching { connection.player.setPlaybackSpeed(1.0f) }
                        .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to restore playback speed after drift nudge") }
                }
            }
        }
    }

    private suspend fun applyRemotePlayPause(
        connection: PlayerConnection,
        shouldPlay: Boolean,
        targetPositionMs: Long,
        playAtMs: Long = 0L,
    ) {
        markApplyingRemote(1_200L)
        scheduledPlayJob?.cancel()
        if (shouldPlay && playAtMs > 0L) {
            val halfRtt = lt.latencyMs.value.coerceIn(0L, 500L)
            val waitMs = (playAtMs - halfRtt) - System.currentTimeMillis()
            if (waitMs in 20L..2_000L) {
                scheduledPlayJob = scope.launch {
                    // Pre-seek while waiting so audio fires on the exact target millisecond.
                    withContext(Dispatchers.Main) {
                        runCatching {
                            val player = connection.player
                            if (targetPositionMs >= 0L) {
                                correctDrift(connection, targetPositionMs, shouldPlay = false)
                            }
                            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                                player.prepare()
                            }
                        }
                    }
                    delay(waitMs)
                    withContext(Dispatchers.Main) {
                        runCatching {
                            connection.player.playWhenReady = true
                            connection.player.play()
                        }.onFailure {
                            timber.log.Timber.tag("ChorusSync").w(it, "Failed to start scheduled remote playback")
                        }
                    }
                }
                return
            }
        }
        withContext(Dispatchers.Main) {
            runCatching {
                val player = connection.player
                if (targetPositionMs >= 0L) {
                    correctDrift(connection, targetPositionMs, shouldPlay)
                }
                if (shouldPlay) {
                    if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                        player.prepare()
                    }
                    player.playWhenReady = true
                    player.play()
                } else {
                    driftNudgeJob?.cancel()
                    runCatching { player.setPlaybackSpeed(1.0f) }
                        .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to reset playback speed on pause") }
                    player.playWhenReady = false
                    player.pause()
                }
            }.onFailure { e ->
                timber.log.Timber.tag("ChorusSync").e(e, "applyRemotePlayPause failed")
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
                connection.allowInternalSync = true
                try {
                    connection.playQueue(YouTubeQueue(WatchEndpoint(videoId = track.id), meta))
                    if (!shouldPlay) {
                        connection.player.playWhenReady = false
                        connection.player.pause()
                    }
                } finally {
                    connection.allowInternalSync = false
                }
            }.onFailure { e ->
                timber.log.Timber.tag("ChorusSync").e(e, "applyRemoteTrack failed for %s", track.id)
            }
        }
        // Wait briefly for the new track to load, then enforce target position & play/pause state.
        if (targetPositionMs > 450L || !shouldPlay) {
            for (i in 0 until 20) {
                delay(150L)
                val ready = withContext(Dispatchers.Main) {
                    runCatching {
                        val player = connection.player
                        if (connection.mediaMetadata.value?.id == track.id && player.playbackState != Player.STATE_IDLE) {
                            markApplyingRemote(1_200L)
                            if (targetPositionMs > 450L) {
                                correctDrift(connection, targetPositionMs, shouldPlay)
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
        lastPublishedTrackId = id
        lastPublishedPlayingIntent = playing
        lt.broadcastPlayback(pb)
        link.publishPlayback(pb)
    }

    private fun publishPlayPauseIntent(connection: PlayerConnection, playingIntent: Boolean) {
        if (isApplyingRemote()) return
        if (lastPublishedPlayingIntent == playingIntent) return
        lastPublishedPlayingIntent = playingIntent
        scope.launch {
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
            val playAtMs = if (playingIntent) System.currentTimeMillis() + 250L else 0L
            val pb = ClientMessage.Playback(
                kind = if (playingIntent) PlaybackKind.PLAY else PlaybackKind.PAUSE,
                positionMs = posMs,
                playAtMs = playAtMs,
                track = track,
                playing = playingIntent,
            )
            lt.broadcastPlayback(pb)
            link.publishPlayback(pb)
        }
    }

    /**
     * Broadcasts a stop/clear when the host dismisses the mini player so guests
     * immediately pause and clear the room player instead of staying stuck playing.
     */
    fun notifyHostClearedPlayer() {
        if (ltState.value.role != LtRole.HOST) return
        lastPublishedPlayingIntent = false
        lastPublishedTrackId = null
        val pb = ClientMessage.Playback(
            kind = PlaybackKind.CHANGE_TRACK,
            positionMs = 0L,
            track = null,
            playing = false,
        )
        lt.broadcastPlayback(pb)
        link.publishPlayback(pb)
    }

    fun attachPlayer(connection: PlayerConnection) {
        val prevConnection = activeConnection
        val prevListener = activePlayerListener
        if (prevConnection != null && prevListener != null) {
            runCatching { prevConnection.player.removeListener(prevListener) }
                .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to remove previous player listener") }
        }
        activeConnection = connection
        val listener = object : Player.Listener {
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (lt.state.value.role == LtRole.HOST) {
                    publishPlayPauseIntent(connection, playWhenReady)
                }
            }
        }
        activePlayerListener = listener
        runCatching { connection.player.addListener(listener) }
            .onFailure { timber.log.Timber.tag("ChorusSync").w(it, "Failed to add player listener") }

        playerBridgeJob?.cancel()
        playerBridgeJob = scope.launch {
            // Immediately share whatever is already loaded/playing on attach (Host only).
            if (lt.state.value.role == LtRole.HOST) {
                publishCurrentState(connection)
            }

            launch {
                connection.isPlayWhenReady.collect { playingIntent ->
                    if (lt.state.value.role == LtRole.HOST) {
                        publishPlayPauseIntent(connection, playingIntent)
                    } else {
                        lastPublishedPlayingIntent = playingIntent
                    }
                }
            }
            launch {
                connection.mediaMetadata.collect { meta ->
                    val id = meta?.id?.takeIf { it.isNotBlank() } ?: return@collect
                    if (!isApplyingRemote() && lastPublishedTrackId != id) {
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
                    lastPublishedTrackId = id
                }
            }
            // Next-track pre-buffer: 15s before the current track ends, warm up queue[0] so transitions feel gapless.
            launch {
                while (true) {
                    delay(5_000L)
                    val st = lt.state.value
                    if (st.role == LtRole.NONE || !st.isPlaying) continue
                    val nextTrack = st.queue.firstOrNull { it.id != st.currentTrack?.id } ?: continue
                    if (nextTrack.id.isBlank() || nextTrack.id == lastPrebufferedTrackId) continue
                    val (pos, dur) = withContext(Dispatchers.Main) {
                        val p = runCatching { connection.player.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                        val d = runCatching { connection.player.duration.coerceAtLeast(0L) }.getOrDefault(0L)
                        p to d
                    }
                    if (dur > 20_000L && (dur - pos) in 1..15_000L) {
                        lastPrebufferedTrackId = nextTrack.id
                        try {
                            YouTube.player(
                                nextTrack.id,
                                client = com.music.innertube.models.YouTubeClient.WEB_REMIX,
                            ).onFailure {
                                timber.log.Timber.tag("ChorusSync").w(it, "Next-track pre-buffer failed for %s", nextTrack.id)
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Throwable) {
                            timber.log.Timber.tag("ChorusSync").w(e, "Next-track pre-buffer threw for %s", nextTrack.id)
                        }
                    }
                }
            }
            // Route incoming ephemeral __REACT__: signals to the floating reaction overlay without touching chat.
            launch {
                lt.state.collect { st ->
                    val reactMsgs = st.controlMessages.filter { it.text.startsWith(REACTION_PREFIX) }
                    val startIdx = if (lastHandledReactionId == null) {
                        lastHandledReactionId = reactMsgs.lastOrNull()?.id
                        return@collect
                    } else {
                        reactMsgs.indexOfLast { it.id == lastHandledReactionId } + 1
                    }
                    if (startIdx in reactMsgs.indices) {
                        for (i in startIdx until reactMsgs.size) {
                            val msg = reactMsgs[i]
                            lastHandledReactionId = msg.id
                            if (msg.userId == st.myId) continue // Already spawned optimistically for sender.
                            val parts = msg.text.removePrefix(REACTION_PREFIX).split(":")
                            val emoji = parts.getOrNull(0)?.trim().orEmpty()
                            if (emoji.isEmpty()) continue
                            val count = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 18) ?: 1
                            val isBurst = parts.getOrNull(2) == "1"
                            _liveReactions.tryEmit(
                                LiveReactionEvent(
                                    id = msg.id.ifBlank { "${msg.userId}_${msg.sentAtMs}" },
                                    emoji = emoji,
                                    userId = msg.userId,
                                    isBurst = isBurst,
                                    burstCount = count,
                                ),
                            )
                        }
                    }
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
                                    applyRemotePlayPause(
                                        connection = connection,
                                        shouldPlay = true,
                                        targetPositionMs = targetPos,
                                        playAtMs = p.playAtMs,
                                    )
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
            if (!networkCallbackRegistered) {
                networkCallbackRegistered = true
                runCatching {
                    val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    cm?.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                        override fun onAvailable(network: Network) {
                            if (isInJammingRoom) lt.triggerImmediateReconnect()
                        }

                        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                            if (isInJammingRoom && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                                lt.triggerImmediateReconnect()
                            }
                        }
                    })
                }.onFailure {
                    networkCallbackRegistered = false
                    timber.log.Timber.tag("ChorusSync").w(it, "Failed to register network callback")
                }
            }
            lt.onSessionTokenChanged = { token, roomCode, serverUrl, role ->
                scope.launch {
                    if (token.isNullOrBlank() || roomCode.isNullOrBlank()) {
                        SyncPreferences.clearActiveJamSession(app)
                    } else {
                        SyncPreferences.saveActiveJamSession(
                            context = app,
                            sessionToken = token,
                            roomCode = roomCode,
                            serverUrl = serverUrl,
                            role = role.name,
                        )
                    }
                }
            }
            scope.launch {
                val cfg = SyncPreferences.getOrCreate(app)
                // Automatically restore active Jamming room after app kill / OS reclaim.
                val savedJam = SyncPreferences.loadActiveJamSession(app)
                if (savedJam != null && lt.state.value.role == LtRole.NONE) {
                    val savedRole = runCatching { LtRole.valueOf(savedJam.role) }.getOrDefault(LtRole.GUEST)
                    lt.restoreSession(
                        serverUrl = savedJam.serverUrl,
                        sessionToken = savedJam.sessionToken,
                        roomCode = savedJam.roomCode,
                        role = savedRole,
                    )
                }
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
