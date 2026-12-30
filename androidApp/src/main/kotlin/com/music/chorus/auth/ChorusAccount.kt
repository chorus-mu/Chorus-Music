package com.music.chorus.auth

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.music.chorus.sync.AvatarSync
import com.music.chorus.sync.SyncPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import pushkar.chorus.music.BuildConfig
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.constants.AccountNameKey
import pushkar.chorus.music.db.InternalDatabase
import pushkar.chorus.music.db.daos.ChorusAccountDao
import pushkar.chorus.music.db.entities.ChorusAccountEntity
import pushkar.chorus.music.db.entities.SyncOutboxEntity
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import pushkar.chorus.music.utils.dataStore
import java.util.concurrent.TimeUnit

data class ChorusUser(
    val userId: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String,
    val updatedAt: Long,
    val emailMasked: String? = null,
    val hasEmail: Boolean = false,
    val emailVerified: Boolean = false,
)

data class SecurityChallenge(
    val id: String,
    val code: String,
    val purpose: String,
    val requesterDevice: String,
    val expiresAt: Long,
)

data class SignedBackupManifest(
    val ownerUserId: String,
    val ownerUsername: String,
    val sha256: String,
    val signature: String,
    val signedAt: Long,
)

enum class ChorusIdentitySource {
    CHORUS_ACCOUNT,
    YOUTUBE_MUSIC,
    GUEST,
}

data class ChorusIdentity(
    val userId: String,
    val displayName: String,
    val username: String,
    val avatarUrl: String?,
    val source: ChorusIdentitySource,
)

object ChorusAccountManager {
    private const val OUTBOX_KIND_PROFILE = "PROFILE_UPDATE"
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val EncryptedSessionTokenKey = stringPreferencesKey("chorus_session_token_enc")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    @Volatile
    private var cachedDao: ChorusAccountDao? = null

    private fun dao(context: Context): ChorusAccountDao {
        cachedDao?.let { return it }
        return synchronized(this) {
            cachedDao ?: InternalDatabase.buildInternalDatabase(context.applicationContext)
                .chorusAccountDao
                .also { cachedDao = it }
        }
    }

    fun attachDatabase(accountDao: ChorusAccountDao) {
        cachedDao = accountDao
    }

    fun invalidateDao() {
        cachedDao = null
    }

    private fun backendOrigin(): String {
        val origin = DEFAULT_SYNC_SERVER_URL
            .replaceFirst("^wss://".toRegex(), "https://")
            .replaceFirst("^ws://".toRegex(), "http://")
            .replaceFirst("/ws$".toRegex(), "")
            .trimEnd('/')
        val uri = Uri.parse(origin)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val isLocalDebug = BuildConfig.DEBUG && (host == "localhost" || host == "127.0.0.1")
        require(scheme == "https" || isLocalDebug) {
            "Refusing insecure auth server URL"
        }
        return origin
    }

    suspend fun getSessionToken(context: Context): String? {
        val encoded = context.dataStore.data.map { it[EncryptedSessionTokenKey].orEmpty() }.first()
        if (encoded.isBlank()) return null
        return ChorusTokenCipher.decrypt(encoded)
    }

    private suspend fun saveSessionToken(context: Context, token: String) {
        val encrypted = ChorusTokenCipher.encrypt(token)
        context.dataStore.edit { it[EncryptedSessionTokenKey] = encrypted }
    }

    private suspend fun clearSessionToken(context: Context) {
        context.dataStore.edit { it.remove(EncryptedSessionTokenKey) }
    }

    fun observeActiveAccount(context: Context): Flow<ChorusAccountEntity?> =
        dao(context).observeActiveAccount()

    fun observeIdentity(context: Context): Flow<ChorusIdentity> {
        val accountFlow = dao(context).observeActiveAccount()
        val syncFlow = SyncPreferences.observe(context)
        val ytmNameFlow = context.dataStore.data.map { it[AccountNameKey].orEmpty() }
        return combine(accountFlow, syncFlow, ytmNameFlow) { account, sync, ytmName ->
            when {
                account != null -> ChorusIdentity(
                    userId = account.userId,
                    displayName = account.displayName.ifBlank { account.username },
                    username = account.username,
                    avatarUrl = AvatarSync.resolveAvatarUrl(account.avatarUrl),
                    source = ChorusIdentitySource.CHORUS_ACCOUNT,
                )
                ytmName.isNotBlank() -> ChorusIdentity(
                    userId = sync.deviceId.ifBlank { BlendStore.getOrCreateUserId(context) },
                    displayName = ytmName,
                    username = "",
                    avatarUrl = AvatarSync.resolveAvatarUrl(sync.avatarUrl),
                    source = ChorusIdentitySource.YOUTUBE_MUSIC,
                )
                else -> ChorusIdentity(
                    userId = sync.deviceId.ifBlank { BlendStore.getOrCreateUserId(context) },
                    displayName = sync.displayName.ifBlank { SyncPreferences.defaultDeviceName() },
                    username = "",
                    avatarUrl = AvatarSync.resolveAvatarUrl(sync.avatarUrl),
                    source = ChorusIdentitySource.GUEST,
                )
            }
        }
    }

    suspend fun checkUsername(username: String): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val encoded = Uri.encode(username.trim().lowercase().removePrefix("@"))
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/check-username?u=$encoded")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not check username"))
                }
                json.optBoolean("available", false)
            }
        }
    }

    suspend fun register(
        context: Context,
        username: String,
        displayName: String,
        password: String,
        email: String = "",
    ): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("username", username.trim().lowercase().removePrefix("@"))
                .put("displayName", displayName.trim())
                .put("password", password)
                .apply {
                    val cleanEmail = email.trim().lowercase()
                    if (cleanEmail.isNotEmpty()) put("email", cleanEmail)
                }
                .toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/register")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not create account"))
                }
                val token = json.getString("sessionToken")
                val user = parseUser(json.getJSONObject("user"))
                persistSignedInUser(context, token, user)
                user
            }
        }
    }

    suspend fun isTurnstileEnabled(): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/turnstile/config")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use false
                JSONObject(resp.body.string()).optBoolean("enabled", false)
            }
        }.getOrDefault(false)
    }

    fun turnstileWidgetUrl(isDark: Boolean): String =
        "${backendOrigin()}/auth/turnstile?theme=${if (isDark) "dark" else "light"}"

    suspend fun login(
        context: Context,
        username: String,
        password: String,
        turnstileToken: String? = null,
    ): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val payloadObj = JSONObject()
                .put("username", username.trim().lowercase().removePrefix("@"))
                .put("password", password)
            if (!turnstileToken.isNullOrBlank()) {
                payloadObj.put("turnstileToken", turnstileToken)
            }
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/login")
                .post(payloadObj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Invalid username or password"))
                }
                val token = json.getString("sessionToken")
                val user = parseUser(json.getJSONObject("user"))
                persistSignedInUser(context, token, user)
                user
            }
        }
    }

    suspend fun refreshMe(context: Context): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/me")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    clearLocalSession(context)
                    error("Session expired. Please sign in again.")
                }
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Failed to sync account"))
                }
                val serverUser = parseUser(json.getJSONObject("user"))
                mergeServerUser(context, serverUser)
            }
        }
    }

    private fun currentDeviceLabel(): String {
        val model = android.os.Build.MODEL?.trim().orEmpty()
        val release = android.os.Build.VERSION.RELEASE?.trim().orEmpty()
        val base = model.ifBlank { SyncPreferences.defaultDeviceName() }
        return if (release.isNotBlank()) "$base · Android $release" else base
    }

    suspend fun requestPasswordReset(
        username: String,
        channel: String = "both",
        requesterDevice: String = currentDeviceLabel(),
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("username", username.trim().lowercase().removePrefix("@"))
                .put("channel", channel)
                .put("requesterDevice", requesterDevice.take(64))
                .toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/password/forgot")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not request reset code"))
                }
                json.optString(
                    "message",
                    "If your account has a linked email or signed-in Chorus device, a 6-digit code has been sent.",
                )
            }
        }
    }

    suspend fun fetchPendingSecurityChallenge(context: Context): Result<SecurityChallenge?> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: return@runCatching null
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/security-challenges")
                .header("Authorization", "Bearer $token")
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.code == 401) {
                    clearLocalSession(context)
                    return@runCatching null
                }
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not check security codes"))
                }
                val pending = json.optJSONObject("pending") ?: return@runCatching null
                val code = pending.optString("code")
                val id = pending.optString("id")
                if (code.length != 6 || id.isBlank()) return@runCatching null
                SecurityChallenge(
                    id = id,
                    code = code,
                    purpose = pending.optString("purpose", "password_reset"),
                    requesterDevice = pending.optString("requesterDevice", "Another Chorus device"),
                    expiresAt = pending.optLong("expiresAt", 0L),
                )
            }
        }
    }

    suspend fun denySecurityChallenge(context: Context, challengeId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val payload = JSONObject().put("id", challengeId).toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/security-challenges/deny")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Could not deny security code")
                }
            }
        }
    }

    suspend fun requestEmailVerification(
        context: Context,
        email: String,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val payload = JSONObject().put("email", email.trim().lowercase()).toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/email/verify/request")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not send verification code"))
                }
                json.optString("message", "Verification code sent to your email.")
            }
        }
    }

    suspend fun confirmEmailVerification(
        context: Context,
        otp: String,
    ): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val payload = JSONObject().put("otp", otp.trim()).toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/email/verify/confirm")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Invalid verification code"))
                }
                val serverUser = parseUser(json.getJSONObject("user"))
                mergeServerUser(context, serverUser)
            }
        }
    }

    suspend fun generateRecoveryCodes(context: Context): Result<List<String>> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/recovery-codes/generate")
                .header("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not generate recovery codes"))
                }
                val arr = json.optJSONArray("codes") ?: return@runCatching emptyList()
                List(arr.length()) { idx -> arr.getString(idx) }
            }
        }
    }

    suspend fun signBackupManifest(
        context: Context,
        sha256: String,
    ): Result<SignedBackupManifest> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val payload = JSONObject().put("sha256", sha256.lowercase()).toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/backup/sign")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not sign backup"))
                }
                SignedBackupManifest(
                    ownerUserId = json.getString("ownerUserId"),
                    ownerUsername = json.getString("ownerUsername"),
                    sha256 = json.getString("sha256"),
                    signature = json.getString("signature"),
                    signedAt = json.getLong("signedAt"),
                )
            }
        }
    }

    suspend fun recoverUsernameByEmail(
        email: String,
        turnstileToken: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val payloadObj = JSONObject()
                .put("email", email.trim().lowercase())
            if (!turnstileToken.isNullOrBlank()) {
                payloadObj.put("turnstileToken", turnstileToken)
            }
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/account/recover")
                .post(payloadObj.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not recover account right now."))
                }
                json.optString(
                    "message",
                    "If an account is linked to this email, we've sent your username to it.",
                )
            }
        }
    }

    suspend fun verifyBackupManifest(
        context: Context,
        ownerUserId: String,
        sha256: String,
        signature: String,
        signedAt: Long,
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val payload = JSONObject()
                .put("ownerUserId", ownerUserId)
                .put("sha256", sha256.lowercase())
                .put("signature", signature.lowercase())
                .put("signedAt", signedAt)
                .toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/backup/verify")
                .header("Authorization", "Bearer $token")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not verify backup"))
                }
                json.optBoolean("valid", false)
            }
        }
    }

    suspend fun resetPassword(
        context: Context,
        username: String,
        otp: String,
        newPassword: String,
    ): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = JSONObject()
                .put("username", username.trim().lowercase().removePrefix("@"))
                .put("otp", otp.trim())
                .put("newPassword", newPassword)
                .toString()
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/password/reset")
                .post(payload.toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                val json = JSONObject(resp.body.string())
                if (!resp.isSuccessful) {
                    error(json.optString("message", "Could not reset password"))
                }
                val token = json.getString("sessionToken")
                val user = parseUser(json.getJSONObject("user"))
                persistSignedInUser(context, token, user)
                user
            }
        }
    }

    suspend fun updateProfile(
        context: Context,
        displayName: String? = null,
        avatarUrl: String? = null,
        email: String? = null,
    ): Result<ChorusUser> = withContext(Dispatchers.IO) {
        runCatching {
            val accountDao = dao(context)
            val current = accountDao.getActiveAccount() ?: error("Not signed in")
            val now = System.currentTimeMillis()
            val nextDisplayName = displayName?.trim()?.take(48)?.ifBlank { current.username }
                ?: current.displayName
            val nextAvatarUrl = avatarUrl?.trim() ?: current.avatarUrl.orEmpty()

            // Offline-first: persist immediately to Room SQLite and mirror to Jamming/Blend.
            val localEntity = current.copy(
                displayName = nextDisplayName,
                avatarUrl = nextAvatarUrl,
                updatedAt = now,
            )
            accountDao.upsertAccount(localEntity)
            mirrorToSyncAndBlend(context, localEntity)

            val payloadObj = JSONObject().put("updatedAt", now)
            if (displayName != null) payloadObj.put("displayName", nextDisplayName)
            if (avatarUrl != null) payloadObj.put("avatarUrl", nextAvatarUrl)
            if (email != null) payloadObj.put("email", email.trim().lowercase())

            accountDao.deleteOutboxByKind(OUTBOX_KIND_PROFILE)
            accountDao.enqueueOutbox(
                SyncOutboxEntity(
                    kind = OUTBOX_KIND_PROFILE,
                    payloadJson = payloadObj.toString(),
                    createdAt = now,
                ),
            )

            flushOutbox(context)
            val latest = accountDao.getActiveAccount() ?: localEntity
            ChorusUser(
                userId = latest.userId,
                username = latest.username,
                displayName = latest.displayName,
                avatarUrl = latest.avatarUrl.orEmpty(),
                updatedAt = latest.updatedAt,
            )
        }
    }

    suspend fun flushOutbox(context: Context) = withContext(Dispatchers.IO) {
        val token = getSessionToken(context) ?: return@withContext
        val accountDao = dao(context)
        val pending = accountDao.getPendingOutbox()
        for (item in pending) {
            if (item.kind != OUTBOX_KIND_PROFILE) continue
            runCatching {
                val req = Request.Builder()
                    .url("${backendOrigin()}/auth/profile")
                    .header("Authorization", "Bearer $token")
                    .post(item.payloadJson.toRequestBody(jsonMediaType))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.code == 401) {
                        clearLocalSession(context)
                        return@withContext
                    }
                    if (!resp.isSuccessful) {
                        error("profile_sync_${resp.code}")
                    }
                    val json = JSONObject(resp.body.string())
                    val merged = parseUser(json.getJSONObject("user"))
                    mergeServerUser(context, merged)
                    accountDao.deleteOutbox(item.id)
                }
            }.onFailure { err ->
                accountDao.markOutboxFailed(item.id, err.message ?: "sync_failed")
            }
        }
    }

    suspend fun clearAccountDataOnServer(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context) ?: error("Not signed in")
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/clear-data")
                .header("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    error("Could not clear server account data")
                }
            }
        }
    }

    suspend fun deleteAccount(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val userId = ChorusWorkspace.activeUserId(context)
            val token = getSessionToken(context) ?: error("Not signed in")
            val req = Request.Builder()
                .url("${backendOrigin()}/auth/delete")
                .header("Authorization", "Bearer $token")
                .post("{}".toRequestBody(jsonMediaType))
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 401) {
                    val json = runCatching { JSONObject(resp.body.string()) }.getOrNull()
                    error(json?.optString("message", "Could not delete account") ?: "Could not delete account")
                }
            }
            ConnectedIntegrationsLogout.clearAllIntegrations(context, includeYouTubeMusic = true)
            clearLocalSession(context)
            if (!userId.isNullOrBlank()) {
                ChorusWorkspace.clearWorkspaceData(context, userId)
            }
            val changed = ChorusWorkspace.switchWorkspace(context, null)
            if (changed) {
                ChorusWorkspace.restartApp(context)
            }
        }
    }

    suspend fun logout(
        context: Context,
        revokeAllDevices: Boolean = false,
        disconnectIntegrations: Boolean = true,
        includeYouTubeMusic: Boolean = true,
        restartOnWorkspaceChange: Boolean = true,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val token = getSessionToken(context)
            if (!token.isNullOrBlank()) {
                val path = if (revokeAllDevices) "/auth/logout-all" else "/auth/logout"
                val req = Request.Builder()
                    .url("${backendOrigin()}$path")
                    .header("Authorization", "Bearer $token")
                    .post("{}".toRequestBody(jsonMediaType))
                    .build()
                val _ = runCatching { client.newCall(req).execute().close() }
            }
            if (disconnectIntegrations) {
                ConnectedIntegrationsLogout.clearAllIntegrations(context, includeYouTubeMusic)
            }
            clearLocalSession(context)
            val changedWorkspace = ChorusWorkspace.switchWorkspace(context, null)
            if (changedWorkspace && restartOnWorkspaceChange) {
                ChorusWorkspace.restartApp(context)
            }
        }
    }

    private suspend fun persistSignedInUser(context: Context, token: String, user: ChorusUser) {
        saveSessionToken(context, token)
        val changedWorkspace = ChorusWorkspace.switchWorkspace(context, user.userId)
        val entity = ChorusAccountEntity(
            userId = user.userId,
            username = user.username,
            displayName = user.displayName,
            avatarUrl = user.avatarUrl,
            isActive = true,
            lastSyncedAt = System.currentTimeMillis(),
            updatedAt = user.updatedAt,
        )
        val accountDao = dao(context)
        accountDao.clearAllAccounts()
        accountDao.upsertAccount(entity)
        mirrorToSyncAndBlend(context, entity)
        if (changedWorkspace) {
            ChorusWorkspace.restartApp(context)
        }
    }

    private suspend fun mergeServerUser(context: Context, serverUser: ChorusUser): ChorusUser {
        val accountDao = dao(context)
        val local = accountDao.getActiveAccount()
        val now = System.currentTimeMillis()
        val winner = if (local != null && local.updatedAt > serverUser.updatedAt) {
            local.copy(lastSyncedAt = now)
        } else {
            ChorusAccountEntity(
                userId = serverUser.userId,
                username = serverUser.username,
                displayName = serverUser.displayName,
                avatarUrl = serverUser.avatarUrl,
                isActive = true,
                lastSyncedAt = now,
                updatedAt = serverUser.updatedAt,
            )
        }
        accountDao.upsertAccount(winner)
        mirrorToSyncAndBlend(context, winner)
        return ChorusUser(
            userId = winner.userId,
            username = winner.username,
            displayName = winner.displayName,
            avatarUrl = winner.avatarUrl.orEmpty(),
            updatedAt = winner.updatedAt,
            emailMasked = serverUser.emailMasked,
            hasEmail = serverUser.hasEmail,
        )
    }

    private suspend fun clearLocalSession(context: Context) {
        clearSessionToken(context)
        val accountDao = dao(context)
        accountDao.clearOutbox()
        accountDao.clearAllAccounts()
    }

    private suspend fun mirrorToSyncAndBlend(context: Context, account: ChorusAccountEntity) {
        SyncPreferences.setDisplayName(context, account.displayName)
        if (!account.avatarUrl.isNullOrBlank()) {
            SyncPreferences.setAvatarUrl(context, account.avatarUrl!!)
            BlendStore.setAvatarUrl(context, account.avatarUrl!!)
        }
        BlendStore.setDisplayName(context, account.displayName)
    }

    private fun parseUser(obj: JSONObject): ChorusUser = ChorusUser(
        userId = obj.getString("userId"),
        username = obj.getString("username"),
        displayName = obj.optString("displayName", obj.getString("username")),
        avatarUrl = obj.optString("avatarUrl", ""),
        updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
        emailMasked = obj.optString("emailMasked", "").takeIf { it.isNotBlank() },
        hasEmail = obj.optBoolean("hasEmail", false),
        emailVerified = obj.optBoolean("emailVerified", false),
    )
}
