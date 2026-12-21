package com.music.chorus.sync

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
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
)

object SyncPreferences {
    private val DeviceIdKey = stringPreferencesKey("sync_device_id")
    private val DisplayNameKey = stringPreferencesKey("sync_display_name")
    private val AvatarUrlKey = stringPreferencesKey("sync_avatar_url")
    private val ServerUrlKey = stringPreferencesKey("sync_server_url")
    private val LinkSecretKey = stringPreferencesKey("device_link_secret")

    fun defaultDeviceName(): String = Build.MODEL?.takeIf { it.isNotBlank() } ?: "Android Phone"

    fun observe(context: Context): Flow<SyncSettings> = context.dataStore.data.map { prefs ->
        SyncSettings(
            deviceId = prefs[DeviceIdKey].orEmpty(),
            displayName = prefs[DisplayNameKey]?.takeIf { it.isNotBlank() } ?: defaultDeviceName(),
            avatarUrl = prefs[AvatarUrlKey].orEmpty(),
            serverUrl = prefs[ServerUrlKey]?.takeIf { it.isNotBlank() } ?: DEFAULT_SYNC_SERVER_URL,
            linkSecret = prefs[LinkSecretKey].orEmpty(),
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
}
