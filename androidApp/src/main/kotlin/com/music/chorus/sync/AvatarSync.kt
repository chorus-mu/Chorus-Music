package com.music.chorus.sync

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.min

/**
 * Unified server-backed avatar helper shared by Chorus Blend, Jamming, and Chorus Connect.
 * Compresses any JPG/PNG/WebP image to 128x128 JPEG and uploads it to `AvatarDO`.
 */
object AvatarSync {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    val backendOrigin: String by lazy {
        DEFAULT_SYNC_SERVER_URL
            .replaceFirst("^wss://".toRegex(), "https://")
            .replaceFirst("^ws://".toRegex(), "http://")
            .replaceFirst("/ws$".toRegex(), "")
            .trimEnd('/')
    }

    /** Turns a relative `/avatar/:userId?v=...` path into a full URL for Coil/AsyncImage. */
    fun resolveAvatarUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("/avatar/")) return "$backendOrigin$trimmed"
        return trimmed
    }

    /** Decodes, center-crops to 128x128, compresses as JPEG, and uploads to `POST /avatar/:userId`. */
    suspend fun uploadFromUri(context: Context, uri: Uri): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dataUrl = encodeUriToDataUrl(context, uri)
                ?: error("Could not decode image")
            val activeAccount = com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context)
            val chorusAcct = runCatching { activeAccount.firstOrNull() }.getOrNull()
            val userId = chorusAcct?.userId
                ?: SyncPreferences.getOrCreate(context).deviceId
                    .ifBlank { BlendStore.getOrCreateUserId(context) }

            val payload = JSONObject().put("dataUrl", dataUrl).toString()
            val reqBuilder = Request.Builder()
                .url("$backendOrigin/avatar/$userId")
                .post(payload.toRequestBody(jsonMediaType))
            if (userId.startsWith("c_")) {
                val token = com.music.chorus.auth.ChorusAccountManager.getSessionToken(context)
                if (!token.isNullOrBlank()) {
                    reqBuilder.header("Authorization", "Bearer $token")
                }
            }
            val req = reqBuilder.build()

            val serverPath = runCatching {
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("avatar_http_${resp.code}")
                    JSONObject(resp.body.string()).optString("avatarUrl")
                }
            }.getOrNull()?.takeIf { it.isNotBlank() }

            // Fallback to inline data URL if offline so the picker still works immediately.
            val finalAvatar = serverPath ?: dataUrl
            SyncPreferences.setAvatarUrl(context, finalAvatar)
            BlendStore.setAvatarUrl(context, finalAvatar)
            if (chorusAcct != null && serverPath != null) {
                com.music.chorus.auth.ChorusAccountManager.updateProfile(
                    context = context,
                    avatarUrl = serverPath,
                )
            }
            finalAvatar
        }
    }

    private fun encodeUriToDataUrl(context: Context, uri: Uri): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val src = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return null
        val side = min(src.width, src.height)
        val x = (src.width - side) / 2
        val y = (src.height - side) / 2
        val cropped = Bitmap.createBitmap(src, x, y, side, side)
        val scaled = Bitmap.createScaledBitmap(cropped, 128, 128, true)

        var quality = 82
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        while (out.size() > 32_000 && quality > 45) {
            out.reset()
            quality -= 10
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        }
        val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        return "data:image/jpeg;base64,$b64"
    }
}
