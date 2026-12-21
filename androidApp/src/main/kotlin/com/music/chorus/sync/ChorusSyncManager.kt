package com.music.chorus.sync

import android.content.Context
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import pushkar.chorus.music.sync.DeviceLinkSession
import pushkar.chorus.music.sync.LinkUiState
import pushkar.chorus.music.sync.ListenTogetherSession
import pushkar.chorus.music.sync.LtUiState
import pushkar.chorus.music.sync.RemoteAction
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
