package com.music.chorus.auth

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.MessageDigest

data class AccountHistoryEntry(
    val id: Long,
    val songId: String,
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val playedAtMs: Long,
    val durationPlayedMs: Long,
)

data class AccountTopItem(
    val key: String,
    val title: String,
    val subtitle: String,
    val thumbnailUrl: String?,
    val playCount: Int,
    val totalPlayMs: Long,
)

/**
 * Physically isolated per-account listening stats & history store.
 * Stored separately from Room's shared `song.db` so guest/library stats and
 * signed-in Chorus account stats never mix and friend backups cannot overwrite them.
 */
object AccountStatsStore {
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun dbNameFor(userId: String): String {
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(userId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(16)
        return "chorus_account_stats_$hash.db"
    }

    private fun helper(context: Context, userId: String): AccountStatsDbHelper =
        AccountStatsDbHelper(context.applicationContext, dbNameFor(userId))

    fun recordPlay(
        context: Context,
        userId: String,
        songId: String,
        title: String,
        artist: String,
        thumbnailUrl: String?,
        durationPlayedMs: Long,
    ) {
        if (userId.isBlank() || songId.isBlank()) return
        val _ = runCatching {
            helper(context, userId).use { dbHelper ->
                val cv = ContentValues().apply {
                    put("song_id", songId)
                    put("title", title.ifBlank { songId })
                    put("artist", artist)
                    put("thumbnail_url", thumbnailUrl)
                    put("played_at_ms", System.currentTimeMillis())
                    put("duration_played_ms", durationPlayedMs.coerceAtLeast(0L))
                }
                dbHelper.writableDatabase.insert("account_play_events", null, cv)
            }
            _version.value += 1
        }
    }

    fun clearAccount(context: Context, userId: String) {
        if (userId.isBlank()) return
        val _ = runCatching {
            val dbFile = context.applicationContext.getDatabasePath(dbNameFor(userId))
            dbFile.delete()
            java.io.File("${dbFile.absolutePath}-wal").delete()
            java.io.File("${dbFile.absolutePath}-shm").delete()
            _version.value += 1
        }
    }

    fun getTotalPlayTimeMs(context: Context, userId: String): Long = runCatching {
        helper(context, userId).use { dbHelper ->
            dbHelper.readableDatabase.rawQuery(
                "SELECT COALESCE(SUM(duration_played_ms), 0) FROM account_play_events",
                null,
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getLong(0) else 0L
            }
        }
    }.getOrDefault(0L)

    fun getHistory(context: Context, userId: String, limit: Int = 50): List<AccountHistoryEntry> = runCatching {
        helper(context, userId).use { dbHelper ->
            val out = mutableListOf<AccountHistoryEntry>()
            dbHelper.readableDatabase.rawQuery(
                "SELECT id, song_id, title, artist, thumbnail_url, played_at_ms, duration_played_ms " +
                    "FROM account_play_events ORDER BY played_at_ms DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    out += AccountHistoryEntry(
                        id = cursor.getLong(0),
                        songId = cursor.getString(1),
                        title = cursor.getString(2),
                        artist = cursor.getString(3),
                        thumbnailUrl = if (cursor.isNull(4)) null else cursor.getString(4),
                        playedAtMs = cursor.getLong(5),
                        durationPlayedMs = cursor.getLong(6),
                    )
                }
            }
            out
        }
    }.getOrDefault(emptyList())

    fun getTopSongs(context: Context, userId: String, limit: Int = 10): List<AccountTopItem> = runCatching {
        helper(context, userId).use { dbHelper ->
            val out = mutableListOf<AccountTopItem>()
            dbHelper.readableDatabase.rawQuery(
                "SELECT song_id, title, artist, thumbnail_url, COUNT(*) AS plays, SUM(duration_played_ms) AS total_ms " +
                    "FROM account_play_events GROUP BY song_id ORDER BY total_ms DESC, plays DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    out += AccountTopItem(
                        key = cursor.getString(0),
                        title = cursor.getString(1),
                        subtitle = cursor.getString(2),
                        thumbnailUrl = if (cursor.isNull(3)) null else cursor.getString(3),
                        playCount = cursor.getInt(4),
                        totalPlayMs = cursor.getLong(5),
                    )
                }
            }
            out
        }
    }.getOrDefault(emptyList())

    fun getTopArtists(context: Context, userId: String, limit: Int = 10): List<AccountTopItem> = runCatching {
        helper(context, userId).use { dbHelper ->
            val out = mutableListOf<AccountTopItem>()
            dbHelper.readableDatabase.rawQuery(
                "SELECT artist, MAX(thumbnail_url), COUNT(*) AS plays, SUM(duration_played_ms) AS total_ms " +
                    "FROM account_play_events WHERE artist != '' GROUP BY artist ORDER BY total_ms DESC, plays DESC LIMIT ?",
                arrayOf(limit.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    out += AccountTopItem(
                        key = cursor.getString(0),
                        title = cursor.getString(0),
                        subtitle = "${cursor.getInt(2)} plays",
                        thumbnailUrl = if (cursor.isNull(1)) null else cursor.getString(1),
                        playCount = cursor.getInt(2),
                        totalPlayMs = cursor.getLong(3),
                    )
                }
            }
            out
        }
    }.getOrDefault(emptyList())
}

private class AccountStatsDbHelper(
    context: Context,
    name: String,
) : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS account_play_events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                song_id TEXT NOT NULL,
                title TEXT NOT NULL,
                artist TEXT NOT NULL,
                thumbnail_url TEXT,
                played_at_ms INTEGER NOT NULL,
                duration_played_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_acct_played_at ON account_play_events(played_at_ms DESC)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_acct_song_id ON account_play_events(song_id)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}
