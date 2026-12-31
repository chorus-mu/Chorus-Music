package com.music.chorus.sync

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import pushkar.chorus.music.utils.dataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import java.util.UUID

data class SyncSettings(
    val deviceId: String,
    val displayName: String,
    val avatarUrl: String,
    val serverUrl: String,
    val linkSecret: String,
    val autoApproval: Boolean = false,
    val blockedUsernames: Set<String> = emptySet(),
)

data class PersistedJamSession(
    val sessionToken: String,
    val roomCode: String,
    val serverUrl: String,
    val role: String,
)

object SyncPreferences {
    private val DeviceIdKey = stringPreferencesKey("sync_device_id")
    private val DisplayNameKey = stringPreferencesKey("sync_display_name")
    private val AvatarUrlKey = stringPreferencesKey("sync_avatar_url")
    private val ServerUrlKey = stringPreferencesKey("sync_server_url")
    private val LinkSecretKey = stringPreferencesKey("device_link_secret")
    private val AutoApprovalKey = booleanPreferencesKey("jamming_auto_approval")
    private val BlockedUsernamesKey = stringSetPreferencesKey("jamming_blocked_usernames")
    private val JamSessionTokenKey = stringPreferencesKey("jamming_session_token")
    private val JamRoomCodeKey = stringPreferencesKey("jamming_room_code")
    private val JamServerUrlKey = stringPreferencesKey("jamming_server_url")
    private val JamRoleKey = stringPreferencesKey("jamming_role")

    fun defaultDeviceName(): String = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android Phone"

    fun observe(context: Context): Flow<SyncSettings> = context.dataStore.data.map { prefs ->
        SyncSettings(
            deviceId = prefs[DeviceIdKey].orEmpty(),
            displayName = prefs[DisplayNameKey]?.takeIf { it.isNotBlank() } ?: defaultDeviceName(),
            avatarUrl = prefs[AvatarUrlKey].orEmpty(),
            serverUrl = prefs[ServerUrlKey]?.takeIf { it.isNotBlank() } ?: DEFAULT_SYNC_SERVER_URL,
            linkSecret = prefs[LinkSecretKey].orEmpty(),
            autoApproval = prefs[AutoApprovalKey] ?: false,
            blockedUsernames = prefs[BlockedUsernamesKey].orEmpty(),
        )
    }

    suspend fun getOrCreate(context: Context): SyncSettings {
        val current = observe(context).first()
        if (current.deviceId.isNotBlank()) return current
        val generated = UUID.randomUUID().toString()
        context.dataStore.edit { it[DeviceIdKey] = generated }
        return current.copy(deviceId = generated)
    }

    suspend fun setDisplayName(context: Context, name: String) {
        context.dataStore.edit { it[DisplayNameKey] = name.trim() }
    }

    suspend fun setAvatarUrl(context: Context, url: String) {
        context.dataStore.edit { it[AvatarUrlKey] = url.trim() }
    }

    suspend fun setServerUrl(context: Context, url: String) {
        context.dataStore.edit { it[ServerUrlKey] = url.trim() }
    }

    suspend fun setLinkSecret(context: Context, secret: String) {
        context.dataStore.edit { it[LinkSecretKey] = secret.trim() }
    }

    suspend fun setAutoApproval(context: Context, enabled: Boolean) {
        context.dataStore.edit { it[AutoApprovalKey] = enabled }
    }

    suspend fun blockUser(context: Context, username: String) {
        val clean = username.trim()
        if (clean.isEmpty()) return
        context.dataStore.edit { prefs ->
            prefs[BlockedUsernamesKey] = prefs[BlockedUsernamesKey].orEmpty() + clean
        }
    }

    suspend fun unblockUser(context: Context, username: String) {
        context.dataStore.edit { prefs ->
            prefs[BlockedUsernamesKey] = prefs[BlockedUsernamesKey].orEmpty() - username
        }
    }

    suspend fun saveActiveJamSession(
        context: Context,
        sessionToken: String,
        roomCode: String,
        serverUrl: String,
        role: String,
    ) {
        if (sessionToken.isBlank() || roomCode.isBlank()) return
        context.dataStore.edit { prefs ->
            prefs[JamSessionTokenKey] = sessionToken
            prefs[JamRoomCodeKey] = roomCode
            prefs[JamServerUrlKey] = serverUrl
            prefs[JamRoleKey] = role
        }
    }

    suspend fun clearActiveJamSession(context: Context) {
        context.dataStore.edit { prefs ->
            prefs.remove(JamSessionTokenKey)
            prefs.remove(JamRoomCodeKey)
            prefs.remove(JamServerUrlKey)
            prefs.remove(JamRoleKey)
        }
    }

    suspend fun loadActiveJamSession(context: Context): PersistedJamSession? {
        val prefs = context.dataStore.data.first()
        val token = prefs[JamSessionTokenKey].orEmpty()
        val code = prefs[JamRoomCodeKey].orEmpty()
        val url = prefs[JamServerUrlKey].orEmpty()
        val role = prefs[JamRoleKey].orEmpty()
        if (token.isBlank() || code.isBlank() || url.isBlank()) return null
        return PersistedJamSession(
            sessionToken = token,
            roomCode = code,
            serverUrl = url,
            role = role,
        )
    }
}
