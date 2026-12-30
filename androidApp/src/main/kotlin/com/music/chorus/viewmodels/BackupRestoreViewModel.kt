package pushkar.chorus.music.viewmodels

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import pushkar.chorus.music.MainActivity
import pushkar.chorus.music.R
import pushkar.chorus.music.db.InternalDatabase
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.db.entities.SongEntity
import pushkar.chorus.music.extensions.div
import pushkar.chorus.music.extensions.tryOrNull
import pushkar.chorus.music.extensions.zipInputStream
import pushkar.chorus.music.extensions.zipOutputStream
import pushkar.chorus.music.playback.MusicService
import pushkar.chorus.music.playback.MusicService.Companion.PERSISTENT_QUEUE_FILE
import pushkar.chorus.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewModelScope
import timber.log.Timber
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import javax.inject.Inject
import kotlin.system.exitProcess

data class CsvImportState(
    val previewRows: List<List<String>> = emptyList(),
    val artistColumnIndex: Int = 0,
    val titleColumnIndex: Int = 1,
    val urlColumnIndex: Int = -1,
    val hasHeader: Boolean = true,
)

data class ConvertedSongLog(
    val title: String,
    val artists: String,
)

data class PendingPortBackup(
    val uri: Uri,
    val ownerUsername: String,
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val database: MusicDatabase,
) : ViewModel() {

    private val _pendingPortBackup = MutableStateFlow<PendingPortBackup?>(null)
    val pendingPortBackup: StateFlow<PendingPortBackup?> = _pendingPortBackup.asStateFlow()

    fun dismissPortBackup() {
        _pendingPortBackup.value = null
    }

    suspend fun confirmPortBackup(context: Context) {
        val pending = _pendingPortBackup.value ?: return
        _pendingPortBackup.value = null
        restore(context, pending.uri, allowPortGuestToAccount = true)
    }

    suspend fun backup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            val portableJson = pushkar.chorus.music.backup.PortableBackupIO.exportJson(context, database)
            val portableJsonBytes = portableJson.toByteArray(Charsets.UTF_8)
            val metaJson = pushkar.chorus.music.backup.BackupOwnership.createMetaJsonForExport(
                context = context,
                portableJsonBytes = portableJsonBytes,
            )
            context.applicationContext.contentResolver.openOutputStream(uri)?.use {
                it.buffered().zipOutputStream().use { outputStream ->
                    // Cross-platform Chorus Portable Backup v2 entry (Android <-> Desktop <-> future iOS)
                    outputStream.putNextEntry(ZipEntry(pushkar.chorus.music.backup.PortableBackupCodec.ARCHIVE_ENTRY_JSON))
                    try {
                        outputStream.write(portableJsonBytes)
                    } finally {
                        outputStream.closeEntry()
                    }
                    // Ownership & integrity metadata (guest vs signed Chorus account)
                    outputStream.putNextEntry(ZipEntry(pushkar.chorus.music.backup.BackupOwnership.ARCHIVE_ENTRY_META))
                    try {
                        outputStream.write(metaJson.toByteArray(Charsets.UTF_8))
                    } finally {
                        outputStream.closeEntry()
                    }

                    val settingsFile = context.filesDir / "datastore" / SETTINGS_FILENAME
                    if (settingsFile.exists() && settingsFile.isFile) {
                        settingsFile.inputStream().buffered().use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(SETTINGS_FILENAME))
                            try {
                                inputStream.copyTo(outputStream)
                            } finally {
                                outputStream.closeEntry()
                            }
                        }
                    }
                    database.checkpoint()
                    val dbPath = database.openHelper.writableDatabase.path
                    val dbFile = dbPath?.let { java.io.File(it) }
                    if (dbFile != null && dbFile.exists() && dbFile.isFile) {
                        FileInputStream(dbFile).use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                            try {
                                inputStream.copyTo(outputStream)
                            } finally {
                                outputStream.closeEntry()
                            }
                        }
                    }
                    val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR)
                    thumbDir.listFiles()?.filter { it.isFile }?.forEach { thumbFile ->
                        FileInputStream(thumbFile).use { inputStream ->
                            outputStream.putNextEntry(ZipEntry("$PLAYLIST_THUMBNAILS_DIR/${thumbFile.name}"))
                            try {
                                inputStream.copyTo(outputStream)
                            } finally {
                                outputStream.closeEntry()
                            }
                        }
                    }
                }
            }
        }.onSuccess {
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.backup_create_success, Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            reportException(it)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, R.string.backup_create_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    suspend fun restore(
        context: Context,
        uri: Uri,
        allowPortGuestToAccount: Boolean = false,
    ) = withContext(Dispatchers.IO) {
        val stagingDir = java.io.File(context.cacheDir, "restore_staging")
        runCatching {
            Timber.tag("RESTORE").i("Starting two-pass safe restore from URI: $uri")
            stagingDir.deleteRecursively()
            stagingDir.mkdirs()

            var stagedPortableJson: java.io.File? = null
            var stagedMetaFile: java.io.File? = null
            var stagedDbFile: java.io.File? = null
            var stagedSettingsFile: java.io.File? = null
            var foundAny = false

            context.applicationContext.contentResolver.openInputStream(uri)?.use { raw ->
                raw.zipInputStream().use { inputStream ->
                    var entryCount = 0
                    var totalExtractedBytes = 0L
                    val maxEntries = 5_000
                    val maxTotalBytes = 250L * 1024L * 1024L // 250 MB Zip Bomb guard
                    val canonicalStaging = stagingDir.canonicalPath + java.io.File.separator

                    fun safeCopy(target: java.io.File) {
                        val buffer = ByteArray(8192)
                        target.outputStream().use { out ->
                            while (true) {
                                val read = inputStream.read(buffer)
                                if (read <= 0) break
                                totalExtractedBytes += read
                                if (totalExtractedBytes > maxTotalBytes) {
                                    throw SecurityException("Backup archive exceeds safe size limit")
                                }
                                out.write(buffer, 0, read)
                            }
                        }
                    }

                    var entry = tryOrNull { inputStream.nextEntry }
                    while (entry != null) {
                        entryCount++
                        if (entryCount > maxEntries) {
                            throw SecurityException("Backup archive exceeds maximum entry count")
                        }
                        Timber.tag("RESTORE").i("Staging zip entry: ${entry.name}")
                        when {
                            entry.name == pushkar.chorus.music.backup.PortableBackupCodec.ARCHIVE_ENTRY_JSON -> {
                                foundAny = true
                                val target = java.io.File(stagingDir, "backup.json")
                                if (!target.canonicalPath.startsWith(canonicalStaging)) {
                                    throw SecurityException("Invalid backup entry path")
                                }
                                safeCopy(target)
                                stagedPortableJson = target
                            }
                            entry.name == pushkar.chorus.music.backup.BackupOwnership.ARCHIVE_ENTRY_META -> {
                                val target = java.io.File(stagingDir, pushkar.chorus.music.backup.BackupOwnership.ARCHIVE_ENTRY_META)
                                if (!target.canonicalPath.startsWith(canonicalStaging)) {
                                    throw SecurityException("Invalid backup entry path")
                                }
                                safeCopy(target)
                                stagedMetaFile = target
                            }
                            entry.name == SETTINGS_FILENAME -> {
                                foundAny = true
                                val target = java.io.File(stagingDir, SETTINGS_FILENAME)
                                if (!target.canonicalPath.startsWith(canonicalStaging)) {
                                    throw SecurityException("Invalid backup entry path")
                                }
                                safeCopy(target)
                                stagedSettingsFile = target
                            }
                            entry.name == InternalDatabase.DB_NAME -> {
                                foundAny = true
                                val target = java.io.File(stagingDir, InternalDatabase.DB_NAME)
                                if (!target.canonicalPath.startsWith(canonicalStaging)) {
                                    throw SecurityException("Invalid backup entry path")
                                }
                                safeCopy(target)
                                stagedDbFile = target
                            }
                            entry.name.startsWith("$PLAYLIST_THUMBNAILS_DIR/") && !entry.isDirectory -> {
                                val fileName = entry.name.removePrefix("$PLAYLIST_THUMBNAILS_DIR/").substringAfterLast('/')
                                if (fileName.isNotBlank() && !fileName.contains("..")) {
                                    foundAny = true
                                    val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR).apply { mkdirs() }
                                    val target = java.io.File(thumbDir, fileName)
                                    val canonicalThumbs = thumbDir.canonicalPath + java.io.File.separator
                                    if (!target.canonicalPath.startsWith(canonicalThumbs)) {
                                        throw SecurityException("Invalid thumbnail entry path")
                                    }
                                    safeCopy(target)
                                }
                            }
                        }
                        entry = tryOrNull { inputStream.nextEntry }
                    }
                }
            } ?: run {
                Timber.tag("RESTORE").e("Could not open input stream for uri: $uri")
                return@withContext
            }

            if (!foundAny) {
                Timber.tag("RESTORE").w("No expected entries found in archive")
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, context.getString(R.string.restore_failed) + ": Empty or invalid backup.", Toast.LENGTH_LONG).show()
                }
                return@withContext
            }

            val verifyResult = pushkar.chorus.music.backup.BackupOwnership.verifyRestoreAllowed(
                context = context,
                metaFile = stagedMetaFile,
                portableJsonFile = stagedPortableJson,
                stagedDbFile = stagedDbFile,
                allowPortGuestToAccount = allowPortGuestToAccount,
            )
            when (verifyResult) {
                is pushkar.chorus.music.backup.BackupVerifyResult.NeedsPortConfirmation -> {
                    stagingDir.deleteRecursively()
                    _pendingPortBackup.value = PendingPortBackup(uri, verifyResult.ownerUsername)
                    return@withContext
                }
                is pushkar.chorus.music.backup.BackupVerifyResult.Rejected -> {
                    stagingDir.deleteRecursively()
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, verifyResult.reason, Toast.LENGTH_LONG).show()
                    }
                    return@withContext
                }
                pushkar.chorus.music.backup.BackupVerifyResult.Allowed -> Unit
            }

            val portableFile = stagedPortableJson
            val dbFile = stagedDbFile
            var playlistsRestored = 0
            var likedRestored = 0
            var mergedLegacyRows = 0

            if (portableFile != null && portableFile.length() > 2L) {
                runCatching {
                    val jsonText = portableFile.readText(Charsets.UTF_8)
                    val stats = pushkar.chorus.music.backup.PortableBackupIO.importJson(context, database, jsonText)
                    playlistsRestored += stats.playlistsAdded
                    likedRestored += stats.likedSongsAdded
                    Timber.tag("RESTORE").i(
                        "Portable restore committed: ${stats.playlistsAdded} playlists, ${stats.likedSongsAdded} liked songs, ${stats.tracksAdded} tracks",
                    )
                }.onFailure { e ->
                    Timber.tag("RESTORE").w(e, "Portable backup.json parse/import failed; will rely on song.db fallback")
                }
            }
            if (dbFile != null && dbFile.exists() && dbFile.length() > 0L) {
                runCatching {
                    mergeLegacyDatabaseReadOnly(context, database, dbFile)
                }.onSuccess { count ->
                    mergedLegacyRows = count
                    Timber.tag("RESTORE").i("Read-only DB merge committed: $mergedLegacyRows rows processed")
                }.onFailure { e ->
                    Timber.tag("RESTORE").w(e, "Legacy song.db merge failed; keeping portable backup.json restore")
                }
            }

            if (playlistsRestored == 0 && likedRestored == 0 && mergedLegacyRows == 0 && stagedSettingsFile == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.restore_failed) + ": No restorable data found in backup.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
                return@withContext
            }

            val summaryMessage = buildString {
                append("Restored ")
                val parts = buildList {
                    if (playlistsRestored > 0) add("$playlistsRestored playlists")
                    if (likedRestored > 0) add("$likedRestored liked")
                    if (mergedLegacyRows > 0) add("$mergedLegacyRows DB records")
                    if (isEmpty() && stagedSettingsFile != null) add("settings")
                }
                append(parts.joinToString(", "))
            }

            rewriteRestoredPlaylistThumbnailPaths(context, database)
            val _ = runCatching { pushkar.chorus.music.ui.utils.PageCache.clearAll() }
            val _ = runCatching { database.checkpoint() }
            val _ = runCatching {
                database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { c ->
                    c.moveToFirst()
                }
            }

            stagedSettingsFile?.let { src ->
                runCatching {
                    val dst = (context.filesDir / "datastore" / SETTINGS_FILENAME)
                    dst.parentFile?.mkdirs()
                    src.copyTo(dst, overwrite = true)
                }.onFailure { e ->
                    Timber.tag("RESTORE").w(e, "Skipped settings restore due to error")
                }
            }

            withContext(Dispatchers.Main) {
                Toast.makeText(context, summaryMessage, Toast.LENGTH_LONG).show()
                context.stopService(Intent(context, MusicService::class.java))
                context.filesDir.resolve(PERSISTENT_QUEUE_FILE).delete()
                val restartIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                context.startActivity(restartIntent)
                exitProcess(0)
            }
        }.onFailure {
            reportException(it)
            Timber.tag("RESTORE").e(it, "Backup restore failed")
            withContext(Dispatchers.Main) {
                Toast.makeText(context, context.getString(R.string.restore_failed), Toast.LENGTH_SHORT).show()
            }
        }.also {
            val _ = runCatching { stagingDir.deleteRecursively() }
        }
    }

    private fun mergeLegacyDatabaseReadOnly(
        context: Context,
        database: MusicDatabase,
        legacyDbFile: java.io.File,
    ): Int {
        var mergedCount = 0
        val target = database.openHelper.writableDatabase
        android.database.sqlite.SQLiteDatabase.openDatabase(
            legacyDbFile.path,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
        ).use { oldDb ->
            fun hasTable(name: String): Boolean =
                oldDb.rawQuery(
                    "SELECT name FROM sqlite_master WHERE type='table' AND name=?",
                    arrayOf(name),
                ).use { it.moveToFirst() }

            fun tableColumns(name: String): Set<String> = buildSet {
                oldDb.rawQuery("PRAGMA table_info($name)", null).use { c ->
                    while (c.moveToNext()) add(c.getString(1))
                }
            }

            target.beginTransaction()
            try {
                val nowTs = pushkar.chorus.music.db.Converters().dateToTimestamp(java.time.LocalDateTime.now())
                    ?: System.currentTimeMillis()
                if (hasTable("song")) {
                    val cols = tableColumns("song")
                    val selectLiked = if ("liked" in cols) "liked" else "0"
                    val selectDur = if ("duration" in cols) "duration" else "0"
                    val selectThumb = if ("thumbnailUrl" in cols) "thumbnailUrl" else "NULL"
                    val selectInLib = if ("inLibrary" in cols) "inLibrary" else "NULL"
                    val selectLikedDate = if ("likedDate" in cols) "likedDate" else "NULL"
                    val selectPlayTime = if ("totalPlayTime" in cols) "totalPlayTime" else "0"
                    oldDb.rawQuery(
                        "SELECT id, title, $selectDur, $selectThumb, $selectLiked, $selectInLib, $selectLikedDate, $selectPlayTime FROM song",
                        null,
                    ).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val title = c.getString(1) ?: id
                            val dur = c.getInt(2)
                            val thumb = c.getString(3)
                            val liked = c.getInt(4)
                            val inLib = if (c.isNull(5)) (if (liked == 1) nowTs else null) else c.getLong(5)
                            val likedDate = if (c.isNull(6)) (if (liked == 1) nowTs else null) else c.getLong(6)
                            val totalPlayTime = c.getLong(7)
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl, liked, inLibrary, likedDate, totalPlayTime) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                                    arrayOf<Any?>(id, title, dur, thumb, liked, inLib, likedDate, totalPlayTime),
                                )
                                target.execSQL(
                                    "UPDATE song SET title = CASE WHEN title = '' THEN ? ELSE title END, thumbnailUrl = COALESCE(thumbnailUrl, ?), duration = CASE WHEN duration <= 0 THEN ? ELSE duration END WHERE id = ?",
                                    arrayOf<Any?>(title, thumb, dur, id),
                                )
                                if (liked == 1) {
                                    target.execSQL(
                                        "UPDATE song SET liked = 1, likedDate = COALESCE(likedDate, ?), inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                                        arrayOf<Any?>(likedDate ?: nowTs, inLib ?: nowTs, id),
                                    )
                                } else if (inLib != null) {
                                    target.execSQL(
                                        "UPDATE song SET inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                                        arrayOf<Any?>(inLib, id),
                                    )
                                }
                            }
                            mergedCount++
                        }
                    }
                }
                if (hasTable("album")) {
                    val cols = tableColumns("album")
                    val selectThumb = if ("thumbnailUrl" in cols) "thumbnailUrl" else "NULL"
                    val selectYear = if ("year" in cols) "year" else "NULL"
                    oldDb.rawQuery("SELECT id, title, $selectYear, $selectThumb FROM album", null).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val title = c.getString(1) ?: continue
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO album (id, title, year, thumbnailUrl) VALUES (?, ?, ?, ?)",
                                    arrayOf<Any?>(id, title, if (c.isNull(2)) null else c.getInt(2), c.getString(3)),
                                )
                            }
                        }
                    }
                }
                if (hasTable("artist")) {
                    val cols = tableColumns("artist")
                    val selectThumb = if ("thumbnailUrl" in cols) "thumbnailUrl" else "NULL"
                    oldDb.rawQuery("SELECT id, name, $selectThumb FROM artist", null).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: continue
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO artist (id, name, thumbnailUrl) VALUES (?, ?, ?)",
                                    arrayOf<Any?>(id, name, c.getString(2)),
                                )
                            }
                        }
                    }
                }
                if (hasTable("song_artist_map")) {
                    oldDb.rawQuery("SELECT songId, artistId, position FROM song_artist_map", null).use { c ->
                        while (c.moveToNext()) {
                            val songId = c.getString(0) ?: continue
                            val artistId = c.getString(1) ?: continue
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO song_artist_map (songId, artistId, position) VALUES (?, ?, ?)",
                                    arrayOf<Any?>(songId, artistId, c.getInt(2)),
                                )
                            }
                        }
                    }
                }
                if (hasTable("song_album_map")) {
                    val _ = runCatching {
                        oldDb.rawQuery("SELECT songId, albumId, `index` FROM song_album_map", null).use { c ->
                            while (c.moveToNext()) {
                                val songId = c.getString(0) ?: continue
                                val albumId = c.getString(1) ?: continue
                                val _ = runCatching {
                                    target.execSQL(
                                        "INSERT OR IGNORE INTO song_album_map (songId, albumId, `index`) VALUES (?, ?, ?)",
                                        arrayOf<Any?>(songId, albumId, c.getInt(2)),
                                    )
                                }
                            }
                        }
                    }
                }
                if (hasTable("playlist")) {
                    val cols = tableColumns("playlist")
                    val selectThumb = if ("thumbnailUrl" in cols) "thumbnailUrl" else "NULL"
                    val selectCreated = if ("createdAt" in cols) "createdAt" else "NULL"
                    val selectBookmarked = if ("bookmarkedAt" in cols) "bookmarkedAt" else "NULL"
                    oldDb.rawQuery(
                        "SELECT id, name, $selectThumb, $selectCreated, $selectBookmarked FROM playlist",
                        null,
                    ).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val name = c.getString(1) ?: "Restored Playlist"
                            val created = if (c.isNull(3)) nowTs else c.getLong(3)
                            val bookmarked = if (c.isNull(4)) nowTs else c.getLong(4)
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO playlist (id, name, thumbnailUrl, isEditable, isLocal, createdAt, lastUpdateTime, bookmarkedAt) VALUES (?, ?, ?, 1, 1, ?, ?, ?)",
                                    arrayOf<Any?>(id, name, c.getString(2), created, nowTs, bookmarked),
                                )
                            }
                            mergedCount++
                        }
                    }
                }
                if (hasTable("playlist_song_map")) {
                    oldDb.rawQuery("SELECT playlistId, songId, position FROM playlist_song_map", null).use { c ->
                        while (c.moveToNext()) {
                            val plId = c.getString(0) ?: continue
                            val songId = c.getString(1) ?: continue
                            val pos = c.getInt(2)
                            val _ = runCatching {
                                val exists = target.query(
                                    "SELECT 1 FROM playlist_song_map WHERE playlistId = ? AND songId = ? LIMIT 1",
                                    arrayOf(plId, songId),
                                ).use { it.moveToFirst() }
                                if (!exists) {
                                    target.execSQL(
                                        "INSERT INTO playlist_song_map (playlistId, songId, position) VALUES (?, ?, ?)",
                                        arrayOf<Any?>(plId, songId, pos),
                                    )
                                }
                            }
                        }
                    }
                }
                if (hasTable("event")) {
                    val cols = tableColumns("event")
                    if ("songId" in cols && "timestamp" in cols && "playTime" in cols) {
                        oldDb.rawQuery("SELECT songId, timestamp, playTime FROM event", null).use { c ->
                            while (c.moveToNext()) {
                                val _ = runCatching {
                                    target.execSQL(
                                        "INSERT INTO event (songId, timestamp, playTime) VALUES (?, ?, ?)",
                                        arrayOf<Any?>(c.getString(0), c.getLong(1), c.getLong(2)),
                                    )
                                    mergedCount++
                                }
                            }
                        }
                    }
                }
                if (hasTable("play_count")) {
                    val cols = tableColumns("play_count")
                    if ("song" in cols && "year" in cols && "month" in cols && "count" in cols) {
                        oldDb.rawQuery("SELECT song, year, month, count FROM play_count", null).use { c ->
                            while (c.moveToNext()) {
                                val _ = runCatching {
                                    target.execSQL(
                                        "INSERT OR IGNORE INTO play_count (song, year, month, count) VALUES (?, ?, ?, ?)",
                                        arrayOf<Any?>(c.getString(0), c.getInt(1), c.getInt(2), c.getInt(3)),
                                    )
                                }
                            }
                        }
                    }
                }
                if (hasTable("lyrics")) {
                    oldDb.rawQuery("SELECT id, lyrics FROM lyrics", null).use { c ->
                        while (c.moveToNext()) {
                            val id = c.getString(0) ?: continue
                            val text = c.getString(1) ?: continue
                            val _ = runCatching {
                                target.execSQL(
                                    "INSERT OR IGNORE INTO lyrics (id, lyrics) VALUES (?, ?)",
                                    arrayOf<Any?>(id, text),
                                )
                            }
                        }
                    }
                }
                target.setTransactionSuccessful()
            } finally {
                target.endTransaction()
            }
        }
        return mergedCount
    }

    private fun rewriteRestoredPlaylistThumbnailPaths(context: Context, database: MusicDatabase) {
        runCatching {
            val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR)
            val db = database.openHelper.writableDatabase
            db.query(
                "SELECT id, thumbnailUrl FROM playlist WHERE thumbnailUrl LIKE ?",
                arrayOf("%/$PLAYLIST_THUMBNAILS_DIR/%"),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getString(0)
                    val oldUrl = cursor.getString(1) ?: continue
                    val fileName = oldUrl.substringAfterLast('/')
                    val newUrl = Uri.fromFile(java.io.File(thumbDir, fileName)).toString()
                    if (newUrl != oldUrl) {
                        db.execSQL("UPDATE playlist SET thumbnailUrl = ? WHERE id = ?", arrayOf(newUrl, id))
                    }
                }
            }
        }.onFailure { e ->
            Timber.tag("RESTORE").w(e, "Failed to rewrite restored playlist thumbnail paths")
        }
    }

    suspend fun previewCsvFile(context: Context, uri: Uri): CsvImportState = withContext(Dispatchers.IO) {
        var csvState = CsvImportState()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().useLines { linesSeq ->
                    val rowsToPreviewRaw = linesSeq.take(6).toList()
                    val previewRows = rowsToPreviewRaw.map { parseCsvLine(it) }
                    val hasHeader = rowsToPreviewRaw.isNotEmpty() && rowsToPreviewRaw[0].contains(",")
                    csvState = CsvImportState(
                        previewRows = previewRows,
                        hasHeader = hasHeader,
                    )
                }
            }
        }.onFailure {
            reportException(it)
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Failed to preview CSV file", Toast.LENGTH_SHORT).show()
            }
        }
        csvState
    }

    suspend fun importPlaylistFromCsv(
        context: Context,
        uri: Uri,
        columnMapping: CsvImportState,
        onProgress: (Int) -> Unit = {},
        onLogUpdate: (List<ConvertedSongLog>) -> Unit = {},
    ): ArrayList<Song> = withContext(Dispatchers.IO) {
        val songs = arrayListOf<Song>()
        val recentLogs = mutableListOf<ConvertedSongLog>()

        runCatching {
            val totalLines = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().useLines { it.count() }
            } ?: 0

            context.contentResolver.openInputStream(uri)?.use { stream ->
                val startIndex = if (columnMapping.hasHeader) 1 else 0
                val linesToProcess = totalLines - startIndex

                stream.bufferedReader().useLines { linesSeq ->
                    linesSeq.drop(startIndex).forEachIndexed { index, line ->
                        val parts = parseCsvLine(line)

                        if (parts.isNotEmpty()) {
                            if (columnMapping.artistColumnIndex < parts.size && columnMapping.titleColumnIndex < parts.size) {
                                val title = parts[columnMapping.titleColumnIndex].trim()
                                val artistStr = parts[columnMapping.artistColumnIndex].trim()
                                val url = if (columnMapping.urlColumnIndex >= 0 && columnMapping.urlColumnIndex < parts.size) {
                                    parts[columnMapping.urlColumnIndex].trim()
                                } else {
                                    ""
                                }

                                if (title.isNotEmpty() && artistStr.isNotEmpty()) {
                                    val artists = artistStr.split(";", ",").map { it.trim() }
                                        .filter { it.isNotEmpty() }
                                        .map { ArtistEntity(id = "", name = it) }

                                    val mockSong = Song(
                                        song = SongEntity(
                                            id = "",
                                            title = title,
                                        ),
                                        artists = artists,
                                    )
                                    songs.add(mockSong)

                                    val logEntry = ConvertedSongLog(
                                        title = title,
                                        artists = artists.joinToString(", ") { it.name },
                                    )
                                    recentLogs.add(0, logEntry)
                                    if (recentLogs.size > 3) {
                                        recentLogs.removeAt(recentLogs.size - 1)
                                    }
                                }
                            }
                        }

                        if (linesToProcess > 0) {
                            if (index % 50 == 0 || index == linesToProcess - 1) {
                                val progress = ((index + 1) * 100) / linesToProcess
                                val currentLogs = recentLogs.toList()
                                withContext(Dispatchers.Main) {
                                    onLogUpdate(currentLogs)
                                    onProgress(progress.coerceIn(0, 99))
                                }
                            }
                        }
                    }
                }
            }
        }.onFailure {
            reportException(it)
            Timber.tag("CSV_IMPORT").e(it, "CSV import failed")
            withContext(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "Failed to import CSV file",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        withContext(Dispatchers.Main) {
            if (songs.isEmpty()) {
                Toast.makeText(
                    context,
                    "No songs found. Invalid file, or perhaps no song matches were found.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        songs
    }

    suspend fun importPlaylistFromCsv(context: Context, uri: Uri): ArrayList<Song> {
        return importPlaylistFromCsv(context, uri, CsvImportState())
    }

    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        var current = StringBuilder()
        var inQuotes = false

        for (char in line) {
            when {
                char == '"' -> inQuotes = !inQuotes
                char == ',' && !inQuotes -> {
                    result.add(current.toString())
                    current = StringBuilder()
                }
                else -> current.append(char)
            }
        }
        result.add(current.toString())
        return result.map { it.trim().trim('"') }
    }

    suspend fun loadM3UOnline(
        context: Context,
        uri: Uri,
    ): ArrayList<Song> = withContext(Dispatchers.IO) {
        val songs = ArrayList<Song>()

        val _ = runCatching {
            context.applicationContext.contentResolver.openInputStream(uri)?.use { stream ->
                stream.bufferedReader().useLines { linesSeq ->
                    val lines = linesSeq.iterator()
                    if (lines.hasNext() && lines.next().startsWith("#EXTM3U")) {
                        while (lines.hasNext()) {
                            val rawLine = lines.next()
                            if (rawLine.startsWith("#EXTINF:")) {
                                val artists =
                                    rawLine.substringAfter("#EXTINF:").substringAfter(',').substringBefore(" - ").split(';')
                                val title = rawLine.substringAfter("#EXTINF:").substringAfter(',').substringAfter(" - ")

                                val mockSong = Song(
                                    song = SongEntity(
                                        id = "",
                                        title = title,
                                    ),
                                    artists = artists.map { ArtistEntity("", it) },
                                )
                                songs.add(mockSong)
                            }
                        }
                    }
                }
            }
        }

        withContext(Dispatchers.Main) {
            if (songs.isEmpty()) {
                Toast.makeText(
                    context,
                    "No songs found. Invalid file, or perhaps no song matches were found.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

        songs
    }

    suspend fun exportPortableBackup(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val db = database.openHelper.readableDatabase
            val root = org.json.JSONObject().apply {
                put("version", 1)
                put("exportedAt", System.currentTimeMillis() / 1000L)
                put("source", "android")
            }

            val likedArray = org.json.JSONArray()
            db.query("SELECT id, title, duration, thumbnailUrl FROM song WHERE liked = 1").use { c ->
                while (c.moveToNext()) {
                    likedArray.put(org.json.JSONObject().apply {
                        put("id", c.getString(0))
                        put("title", c.getString(1) ?: "")
                        put("artists", org.json.JSONArray())
                        put("duration", c.getLong(2))
                        put("thumbnailUrl", c.getString(3))
                    })
                }
            }
            root.put("likedSongs", likedArray)

            val playlistsArray = org.json.JSONArray()
            db.query("SELECT id, name FROM playlist").use { pc ->
                while (pc.moveToNext()) {
                    val plId = pc.getString(0)
                    val plName = pc.getString(1) ?: ""
                    val tracksArray = org.json.JSONArray()
                    db.query(
                        "SELECT s.id, s.title, s.duration, s.thumbnailUrl FROM song s " +
                            "INNER JOIN playlist_song_map m ON m.songId = s.id " +
                            "WHERE m.playlistId = ? ORDER BY m.position ASC",
                        arrayOf(plId)
                    ).use { tc ->
                        while (tc.moveToNext()) {
                            tracksArray.put(org.json.JSONObject().apply {
                                put("id", tc.getString(0))
                                put("title", tc.getString(1) ?: "")
                                put("artists", org.json.JSONArray())
                                put("duration", tc.getLong(2))
                                put("thumbnailUrl", tc.getString(3))
                            })
                        }
                    }
                    playlistsArray.put(org.json.JSONObject().apply {
                        put("id", plId)
                        put("name", plName)
                        put("description", "")
                        put("createdAt", System.currentTimeMillis() / 1000L)
                        put("tracks", tracksArray)
                    })
                }
            }
            root.put("playlists", playlistsArray)

            val historyArray = org.json.JSONArray()
            db.query(
                "SELECT e.songId, s.title, e.timestamp, e.playTime FROM event e " +
                    "LEFT JOIN song s ON s.id = e.songId ORDER BY e.timestamp DESC"
            ).use { hc ->
                while (hc.moveToNext()) {
                    historyArray.put(org.json.JSONObject().apply {
                        put("videoId", hc.getString(0))
                        put("title", hc.getString(1) ?: "")
                        put("playedAt", hc.getLong(2) / 1000L)
                        put("duration", hc.getLong(3) / 1000L)
                    })
                }
            }
            root.put("history", historyArray)

            context.applicationContext.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(root.toString(2).toByteArray(Charsets.UTF_8))
            } ?: error("Unable to open output stream")
        }
    }

    suspend fun importPortableBackup(context: Context, uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val raw = context.applicationContext.contentResolver.openInputStream(uri)?.use {
                it.bufferedReader(Charsets.UTF_8).readText()
            } ?: error("Unable to open input stream")
            val root = org.json.JSONObject(raw)
            val db = database.openHelper.writableDatabase
            db.beginTransaction()
            try {
                fun upsertSongArtists(songId: String, artistArray: org.json.JSONArray?) {
                    if (artistArray == null) return
                    for (k in 0 until artistArray.length()) {
                        val name = artistArray.optString(k, "").trim()
                        if (name.isEmpty()) continue
                        val artistId = "BA_${kotlin.math.abs(name.lowercase().hashCode()).toString(16)}"
                        db.execSQL(
                            "INSERT OR IGNORE INTO artist (id, name, isLocal) VALUES (?, ?, 1)",
                            arrayOf<Any?>(artistId, name),
                        )
                        db.execSQL(
                            "INSERT OR IGNORE INTO song_artist_map (songId, artistId, position) VALUES (?, ?, ?)",
                            arrayOf<Any?>(songId, artistId, k),
                        )
                    }
                }

                val liked = root.optJSONArray("likedSongs") ?: org.json.JSONArray()
                for (i in 0 until liked.length()) {
                    val t = liked.getJSONObject(i)
                    val id = t.getString("id")
                    val title = t.optString("title", "")
                    val duration = t.optInt("duration", 0)
                    val thumb = if (t.isNull("thumbnailUrl")) null else t.optString("thumbnailUrl")
                    db.execSQL(
                        "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl, liked) VALUES (?, ?, ?, ?, 1)",
                        arrayOf<Any?>(id, title, duration, thumb)
                    )
                    db.execSQL("UPDATE song SET liked = 1 WHERE id = ?", arrayOf<Any?>(id))
                    upsertSongArtists(id, t.optJSONArray("artists"))
                }

                val playlists = root.optJSONArray("playlists") ?: org.json.JSONArray()
                for (i in 0 until playlists.length()) {
                    val pl = playlists.getJSONObject(i)
                    val plId = pl.optString("id").ifEmpty { java.util.UUID.randomUUID().toString() }
                    val plName = pl.optString("name", "Imported Playlist")
                    db.execSQL(
                        "INSERT OR IGNORE INTO playlist (id, name) VALUES (?, ?)",
                        arrayOf<Any?>(plId, plName)
                    )
                    val tracks = pl.optJSONArray("tracks") ?: org.json.JSONArray()
                    for (j in 0 until tracks.length()) {
                        val t = tracks.getJSONObject(j)
                        val id = t.getString("id")
                        val title = t.optString("title", "")
                        val duration = t.optInt("duration", 0)
                        val thumb = if (t.isNull("thumbnailUrl")) null else t.optString("thumbnailUrl")
                        db.execSQL(
                            "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl) VALUES (?, ?, ?, ?)",
                            arrayOf<Any?>(id, title, duration, thumb)
                        )
                        upsertSongArtists(id, t.optJSONArray("artists"))
                        db.execSQL(
                            "INSERT OR IGNORE INTO playlist_song_map (playlistId, songId, position) VALUES (?, ?, ?)",
                            arrayOf<Any?>(plId, id, j)
                        )
                    }
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    companion object {
        const val SETTINGS_FILENAME = "settings.preferences_pb"
        const val PLAYLIST_THUMBNAILS_DIR = "playlist_thumbnails"
    }
}
