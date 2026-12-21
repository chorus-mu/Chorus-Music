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

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    val database: MusicDatabase,
) : ViewModel() {

    suspend fun backup(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            val portableJson = pushkar.chorus.music.backup.PortableBackupIO.exportJson(context, database)
            context.applicationContext.contentResolver.openOutputStream(uri)?.use {
                it.buffered().zipOutputStream().use { outputStream ->
                    // Cross-platform Chorus Portable Backup v2 entry (Android <-> Desktop <-> future iOS)
                    outputStream.putNextEntry(ZipEntry(pushkar.chorus.music.backup.PortableBackupCodec.ARCHIVE_ENTRY_JSON))
                    outputStream.write(portableJson.toByteArray(Charsets.UTF_8))

                    (context.filesDir / "datastore" / SETTINGS_FILENAME).inputStream().buffered()
                        .use { inputStream ->
                            outputStream.putNextEntry(ZipEntry(SETTINGS_FILENAME))
                            inputStream.copyTo(outputStream)
                        }
                    database.checkpoint()
                    FileInputStream(database.openHelper.writableDatabase.path).use { inputStream ->
                        outputStream.putNextEntry(ZipEntry(InternalDatabase.DB_NAME))
                        inputStream.copyTo(outputStream)
                    }
                    val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR)
                    thumbDir.listFiles()?.filter { it.isFile }?.forEach { thumbFile ->
                        FileInputStream(thumbFile).use { inputStream ->
                            outputStream.putNextEntry(ZipEntry("$PLAYLIST_THUMBNAILS_DIR/${thumbFile.name}"))
                            inputStream.copyTo(outputStream)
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

    suspend fun restore(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
        runCatching {
            Timber.tag("RESTORE").i("Starting restore from URI: $uri")
            context.applicationContext.contentResolver.openInputStream(uri)?.use { raw ->
                raw.zipInputStream().use { inputStream ->
                    var entry = tryOrNull { inputStream.nextEntry }
                    var foundAny = false
                    while (entry != null) {
                        Timber.tag("RESTORE").i("Found zip entry: ${entry.name}")
                        when (entry.name) {
                            pushkar.chorus.music.backup.PortableBackupCodec.ARCHIVE_ENTRY_JSON -> {
                                // Only handle portable JSON here if the archive is NOT a legacy Android DB backup.
                                val jsonText = inputStream.bufferedReader(Charsets.UTF_8).readText()
                                if (jsonText.isNotBlank()) {
                                    Timber.tag("RESTORE").i("Found portable backup.json (${jsonText.length} chars)")
                                    val stats = pushkar.chorus.music.backup.PortableBackupIO.importJson(context, database, jsonText)
                                    foundAny = true
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(
                                            context,
                                            "Restored ${stats.playlistsAdded} playlists, ${stats.likedSongsAdded} liked songs",
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                }
                            }
                            SETTINGS_FILENAME -> {
                                Timber.tag("RESTORE").i("Restoring settings to datastore")
                                foundAny = true
                                (context.filesDir / "datastore" / SETTINGS_FILENAME).outputStream()
                                    .use { outputStream ->
                                        inputStream.copyTo(outputStream)
                                    }
                            }
                            InternalDatabase.DB_NAME -> {
                                Timber.tag("RESTORE").i("Restoring DB (entry = ${entry.name})")
                                foundAny = true

                                val tempFile = java.io.File(context.cacheDir, "temp_restore.db")
                                java.io.FileOutputStream(tempFile).use { outputStream ->
                                    inputStream.copyTo(outputStream)
                                }

                                var backupVersion = 0
                                runCatching {
                                    java.io.RandomAccessFile(tempFile, "r").use { raf ->
                                        raf.seek(60)
                                        backupVersion = raf.readInt()
                                    }
                                }

                                val currentVersion = database.openHelper.writableDatabase.version
                                if (backupVersion > currentVersion) {
                                    Timber.tag("RESTORE").e("Backup version ($backupVersion) > current version ($currentVersion)")
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, context.getString(R.string.restore_failed) + ": Backup is from a newer app version.", Toast.LENGTH_LONG).show()
                                    }
                                    tempFile.delete()
                                    return@withContext
                                }

                                try {
                                    val dbPath = database.openHelper.writableDatabase.path
                                    if (dbPath == null) {
                                        Timber.tag("RESTORE").e("Database path is null")
                                        return@withContext
                                    }
                                    database.checkpoint()
                                    database.close()
                                    Timber.tag("RESTORE").i("Overwriting DB at path: $dbPath")

                                    val dbFile = java.io.File(dbPath)
                                    val walFile = java.io.File(dbPath + "-wal")
                                    val shmFile = java.io.File(dbPath + "-shm")

                                    if (walFile.exists()) {
                                        walFile.delete()
                                        Timber.tag("RESTORE").i("Deleted existing WAL file")
                                    }
                                    if (shmFile.exists()) {
                                        shmFile.delete()
                                        Timber.tag("RESTORE").i("Deleted existing SHM file")
                                    }

                                    tempFile.copyTo(dbFile, overwrite = true)
                                    tempFile.delete()
                                    runCatching {
                                        val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR)
                                        android.database.sqlite.SQLiteDatabase.openDatabase(
                                            dbFile.path,
                                            null,
                                            android.database.sqlite.SQLiteDatabase.OPEN_READWRITE
                                        ).use { sqlite ->
                                            sqlite.rawQuery(
                                                "SELECT id, thumbnailUrl FROM playlist WHERE thumbnailUrl LIKE ?",
                                                arrayOf("%/$PLAYLIST_THUMBNAILS_DIR/%")
                                            ).use { cursor ->
                                                while (cursor.moveToNext()) {
                                                    val id = cursor.getString(0)
                                                    val oldUrl = cursor.getString(1) ?: continue
                                                    val fileName = oldUrl.substringAfterLast('/')
                                                    val newUrl = Uri.fromFile(java.io.File(thumbDir, fileName)).toString()
                                                    if (newUrl != oldUrl) {
                                                        sqlite.execSQL(
                                                            "UPDATE playlist SET thumbnailUrl = ? WHERE id = ?",
                                                            arrayOf(newUrl, id)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }.onFailure { e ->
                                        Timber.tag("RESTORE").w(e, "Failed to rewrite restored playlist thumbnail paths")
                                    }
                                    Timber.tag("RESTORE").i("DB overwrite complete")
                                } catch (e: Exception) {
                                    Timber.tag("RESTORE").e(e, "Due to new architecture this backup can't be restored")
                                    withContext(Dispatchers.Main) {
                                        Toast.makeText(context, "Due to new architecture, this backup can't be restored", Toast.LENGTH_LONG).show()
                                    }
                                    tempFile.delete()
                                    return@withContext
                                }
                            }
                            else -> {
                                if (entry.name.startsWith("$PLAYLIST_THUMBNAILS_DIR/") && !entry.isDirectory) {
                                    val fileName = entry.name.removePrefix("$PLAYLIST_THUMBNAILS_DIR/").substringAfterLast('/')
                                    if (fileName.isNotBlank()) {
                                        foundAny = true
                                        val thumbDir = java.io.File(context.filesDir, PLAYLIST_THUMBNAILS_DIR).apply { mkdirs() }
                                        java.io.File(thumbDir, fileName).outputStream().use { outputStream ->
                                            inputStream.copyTo(outputStream)
                                        }
                                        Timber.tag("RESTORE").i("Restored playlist thumbnail: $fileName")
                                    }
                                } else {
                                    Timber.tag("RESTORE").i("Skipping unexpected entry: ${entry.name}")
                                }
                            }
                        }
                        entry = tryOrNull { inputStream.nextEntry }
                    }
                    if (!foundAny) {
                        Timber.tag("RESTORE").w("No expected entries found in archive")
                    }
                }
            } ?: run {
                Timber.tag("RESTORE").e("Could not open input stream for uri: $uri")
            }

            withContext(Dispatchers.Main) {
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
            Timber.tag("RESTORE").e(it, "Due to new architecture this backup can't be restored")
            withContext(Dispatchers.Main) {
                Toast.makeText(context, "Due to new architecture, this backup can't be restored", Toast.LENGTH_SHORT).show()
            }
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

        runCatching {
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

            // Liked songs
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

            // Playlists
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

            // History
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
