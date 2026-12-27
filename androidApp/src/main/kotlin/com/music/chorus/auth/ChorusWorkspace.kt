package com.music.chorus.auth

import android.content.Context
import android.content.Intent
import pushkar.chorus.music.MainActivity
import pushkar.chorus.music.db.InternalDatabase
import java.security.MessageDigest
import kotlin.system.exitProcess

/**
 * Manages per-account isolated Room database files so signed-in Chorus accounts
 * have completely separate playlists, Spotify/CSV imports, likes, history, and
 * Home algorithm signals from the Guest workspace and from other accounts.
 */
object ChorusWorkspace {
    private const val PREFS_NAME = "chorus_workspace_prefs"
    private const val KEY_ACTIVE_USER_ID = "active_user_id"

    fun activeUserId(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_USER_ID, null)
            ?.takeIf { it.isNotBlank() }

    fun dbNameFor(userId: String?): String {
        if (userId.isNullOrBlank()) return InternalDatabase.DB_NAME
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(userId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "chorus_ws_$hash.db"
    }

    fun activeDbName(context: Context): String = dbNameFor(activeUserId(context))

    fun switchWorkspace(context: Context, userId: String?): Boolean {
        val app = context.applicationContext
        val previous = activeUserId(app)
        val normalized = userId?.takeIf { it.isNotBlank() }
        if (previous == normalized) return false
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ACTIVE_USER_ID, normalized)
            .commit()
        ChorusAccountManager.invalidateDao()
        val _ = runCatching {
            pushkar.chorus.music.ui.utils.FailsafeCacheHandler.clearAll(app)
        }
        return true
    }

    fun clearWorkspaceData(context: Context, userId: String) {
        val app = context.applicationContext
        val dbName = dbNameFor(userId)
        val dbFile = app.getDatabasePath(dbName)
        val _ = runCatching { dbFile.delete() }
        val _ = runCatching { java.io.File("${dbFile.absolutePath}-wal").delete() }
        val _ = runCatching { java.io.File("${dbFile.absolutePath}-shm").delete() }
        AccountStatsStore.clearAccount(app, userId)
        ChorusAccountManager.invalidateDao()
        val _ = runCatching {
            pushkar.chorus.music.ui.utils.FailsafeCacheHandler.clearAll(app)
        }
    }

    fun restartApp(context: Context) {
        val app = context.applicationContext
        val intent = Intent(app, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        app.startActivity(intent)
        exitProcess(0)
    }
}
