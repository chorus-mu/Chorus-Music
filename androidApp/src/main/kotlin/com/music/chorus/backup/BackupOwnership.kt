package pushkar.chorus.music.backup

import android.content.Context
import com.music.chorus.auth.ChorusAccountManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

data class BackupMeta(
    val formatVersion: Int = 1,
    val kind: String = "guest",
    val ownerUserId: String? = null,
    val ownerUsername: String? = null,
    val sha256: String = "",
    val signature: String? = null,
    val signedAt: Long = 0L,
)

sealed interface BackupVerifyResult {
    data object Allowed : BackupVerifyResult
    data class NeedsPortConfirmation(val ownerUsername: String) : BackupVerifyResult
    data class Rejected(val reason: String) : BackupVerifyResult
}

object BackupOwnership {
    const val ARCHIVE_ENTRY_META = "backup.meta.json"

    fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256")
            .digest(bytes)
            .joinToString("") { "%02x".format(it) }

    fun sha256Hex(file: File): String = sha256Hex(file.readBytes())

    suspend fun createMetaJsonForExport(
        context: Context,
        portableJsonBytes: ByteArray,
    ): String = withContext(Dispatchers.IO) {
        val digest = sha256Hex(portableJsonBytes)
        val activeAccount = ChorusAccountManager.observeActiveAccount(context).firstOrNull()
        if (activeAccount == null) {
            return@withContext JSONObject()
                .put("formatVersion", 1)
                .put("kind", "guest")
                .put("sha256", digest)
                .put("signedAt", System.currentTimeMillis())
                .toString()
        }

        val signed = ChorusAccountManager.signBackupManifest(context, digest)
            .getOrElse { err ->
                throw IllegalStateException(
                    err.message ?: "Could not sign account backup. Check your internet connection and try again.",
                )
            }
        JSONObject()
            .put("formatVersion", 1)
            .put("kind", "account")
            .put("ownerUserId", signed.ownerUserId)
            .put("ownerUsername", signed.ownerUsername)
            .put("sha256", digest)
            .put("signature", signed.signature)
            .put("signedAt", signed.signedAt)
            .toString()
    }

    fun parseMeta(raw: String): BackupMeta? = runCatching {
        val json = JSONObject(raw)
        BackupMeta(
            formatVersion = json.optInt("formatVersion", 1),
            kind = json.optString("kind", "guest"),
            ownerUserId = json.optString("ownerUserId").takeIf { it.isNotBlank() },
            ownerUsername = json.optString("ownerUsername").takeIf { it.isNotBlank() },
            sha256 = json.optString("sha256"),
            signature = json.optString("signature").takeIf { it.isNotBlank() },
            signedAt = json.optLong("signedAt", 0L),
        )
    }.getOrNull()

    private fun readEmbeddedAccountOwner(dbFile: File?): Pair<String, String?>? {
        if (dbFile == null || !dbFile.exists() || dbFile.length() <= 0L) return null
        return runCatching {
            android.database.sqlite.SQLiteDatabase.openDatabase(
                dbFile.absolutePath,
                null,
                android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
            ).use { db ->
                db.rawQuery(
                    "SELECT userId, username FROM chorus_account LIMIT 1",
                    null,
                ).use { cursor ->
                    if (cursor.moveToFirst()) {
                        val uid = cursor.getString(0)?.takeIf { it.isNotBlank() } ?: return@use null
                        val uname = if (cursor.isNull(1)) null else cursor.getString(1)?.takeIf { it.isNotBlank() }
                        uid to uname
                    } else {
                        null
                    }
                }
            }
        }.getOrNull()
    }

    suspend fun verifyRestoreAllowed(
        context: Context,
        metaFile: File?,
        portableJsonFile: File?,
        stagedDbFile: File? = null,
        allowPortGuestToAccount: Boolean = false,
    ): BackupVerifyResult = withContext(Dispatchers.IO) {
        val activeAccount = ChorusAccountManager.observeActiveAccount(context).firstOrNull()
        val meta = metaFile?.takeIf { it.exists() }?.let { parseMeta(it.readText(Charsets.UTF_8)) }

        // Secondary ownership check inside staged song.db catches archives whose backup.meta.json was deleted.
        val embeddedOwner = readEmbeddedAccountOwner(stagedDbFile)
        if (embeddedOwner != null) {
            val (dbUserId, dbUsername) = embeddedOwner
            val ownerLabel = dbUsername?.let { "@$it" } ?: "another Chorus account"
            if (activeAccount == null) {
                return@withContext BackupVerifyResult.Rejected(
                    "This backup belongs to $ownerLabel. Sign in to that account to restore it.",
                )
            }
            if (activeAccount.userId != dbUserId) {
                return@withContext BackupVerifyResult.Rejected(
                    "This backup belongs to $ownerLabel. You cannot restore someone else's account backup.",
                )
            }
        }

        // Legacy or guest backup without ownership metadata (and no embedded Chorus account row).
        if (meta == null || meta.kind != "account" || meta.ownerUserId.isNullOrBlank()) {
            return@withContext if (activeAccount != null && !allowPortGuestToAccount) {
                BackupVerifyResult.NeedsPortConfirmation(activeAccount.username)
            } else {
                BackupVerifyResult.Allowed
            }
        }

        val ownerLabel = meta.ownerUsername?.let { "@$it" } ?: "another Chorus account"
        if (activeAccount == null) {
            return@withContext BackupVerifyResult.Rejected(
                "This backup belongs to $ownerLabel. Sign in to that account to restore it.",
            )
        }
        if (activeAccount.userId != meta.ownerUserId) {
            return@withContext BackupVerifyResult.Rejected(
                "This backup belongs to $ownerLabel. You cannot restore someone else's account backup.",
            )
        }

        val actualSha = portableJsonFile?.takeIf { it.exists() }?.let(::sha256Hex).orEmpty()
        if (meta.sha256.isNotBlank() && actualSha.isNotBlank() && actualSha != meta.sha256) {
            return@withContext BackupVerifyResult.Rejected(
                "Backup integrity check failed. The file may have been modified.",
            )
        }

        // Fail closed when an account backup is missing its HMAC signature.
        val sig = meta.signature
        if (sig.isNullOrBlank()) {
            return@withContext BackupVerifyResult.Rejected(
                "Account backup is missing its signature. Restore cancelled.",
            )
        }
        val verified = ChorusAccountManager.verifyBackupManifest(
            context = context,
            ownerUserId = meta.ownerUserId,
            sha256 = meta.sha256,
            signature = sig,
            signedAt = meta.signedAt,
        ).getOrNull()
        if (verified != true) {
            return@withContext BackupVerifyResult.Rejected(
                "Backup signature verification failed. Restore cancelled.",
            )
        }
        BackupVerifyResult.Allowed
    }
}
