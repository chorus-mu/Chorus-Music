package pushkar.chorus.music.backup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.SpeedDialItem
import pushkar.chorus.music.utils.dataStore
import kotlin.math.abs

/**
 * Exports/imports Chorus Portable Backup v2 (`backup.json`) on Android so backups work seamlessly
 * across app updates and between Android, Desktop, and future iOS without fragile raw SQLite dumps.
 */
object PortableBackupIO {
    suspend fun exportJson(context: Context, database: MusicDatabase): String {
        val prefs = context.dataStore.data.first()
        val liked = database.likedSongsByCreateDateAsc().first().map { s ->
            PortableTrack(
                id = s.id,
                title = s.title,
                artists = s.artists.map { it.name },
                duration = s.song.duration.toLong(),
                thumbnailUrl = s.thumbnailUrl,
            )
        }
        val speedDial = database.speedDialDao.getAll().first().map { item ->
            PortableSpeedDialItem(
                id = item.id,
                kind = item.type.lowercase(),
                title = item.title,
                subtitle = item.subtitle,
                thumbnailUrl = item.thumbnailUrl,
            )
        }
        val playlists = database.playlistsByCreateDateAsc().first().map { pl ->
            val songs = database.playlistSongs(pl.id).first().map { ps ->
                PortableTrack(
                    id = ps.song.id,
                    title = ps.song.title,
                    artists = ps.song.artists.map { it.name },
                    duration = ps.song.song.duration.toLong(),
                    thumbnailUrl = ps.song.thumbnailUrl,
                )
            }
            PortablePlaylist(
                id = pl.id,
                name = pl.playlist.name,
                description = "",
                createdAt = pl.playlist.createdAt?.toEpochSecond(java.time.ZoneOffset.UTC) ?: 0L,
                thumbnailUrl = pl.playlist.thumbnailUrl,
                tracks = songs,
            )
        }
        val backup = PortableBackup(
            format = PortableBackupCodec.FORMAT,
            version = PortableBackupCodec.VERSION,
            exportedAt = System.currentTimeMillis() / 1000L,
            source = "android",
            settings = PortableSettings(
                hideExplicit = prefs[HideExplicitKey] ?: false,
                hideVideoSongs = prefs[HideVideoSongsKey] ?: false,
                hideYoutubeShorts = prefs[HideYoutubeShortsKey] ?: false,
            ),
            likedSongs = liked,
            speedDial = speedDial,
            playlists = playlists,
            history = emptyList(),
        )
        return PortableBackupCodec.json.encodeToString(backup)
    }

    /**
     * Synchronous, idempotent, schema-safe import of `backup.json` into the current Room database.
     * Never returns before writes commit, and safely links artists without dropping duplicates.
     */
    suspend fun importJson(context: Context, database: MusicDatabase, rawJson: String): ImportBackupStats =
        withContext(Dispatchers.IO) {
            val backup = PortableBackupCodec.json.decodeFromString<PortableBackup>(rawJson)
            var likedAdded = 0
            var playlistsAdded = 0
            var tracksAdded = 0
            var speedDialAdded = 0
            val nowMs = System.currentTimeMillis()

            val db = database.openHelper.writableDatabase
            val nowTs = pushkar.chorus.music.db.Converters().dateToTimestamp(java.time.LocalDateTime.now()) ?: nowMs
            db.beginTransaction()
            try {
                fun upsertArtistLinks(songId: String, artistNames: List<String>) {
                    artistNames.map { it.trim() }.filter { it.isNotBlank() }.forEachIndexed { pos, name ->
                        val artistId = "BA_${abs(name.lowercase().hashCode()).toString(16)}"
                        db.execSQL(
                            "INSERT OR IGNORE INTO artist (id, name, isLocal) VALUES (?, ?, 1)",
                            arrayOf<Any?>(artistId, name),
                        )
                        db.execSQL(
                            "INSERT OR IGNORE INTO song_artist_map (songId, artistId, position) VALUES (?, ?, ?)",
                            arrayOf<Any?>(songId, artistId, pos),
                        )
                    }
                }

                backup.likedSongs.forEach { t ->
                    val id = t.id.trim()
                    if (id.isEmpty()) return@forEach
                    val title = t.title.ifBlank { id }
                    db.execSQL(
                        "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl, liked, likedDate, inLibrary) VALUES (?, ?, ?, ?, 1, ?, ?)",
                        arrayOf<Any?>(id, title, t.duration.toInt(), t.thumbnailUrl, nowTs, nowTs),
                    )
                    db.execSQL(
                        "UPDATE song SET liked = 1, likedDate = COALESCE(likedDate, ?), inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                        arrayOf<Any?>(nowTs, nowTs, id),
                    )
                    upsertArtistLinks(id, t.artists)
                    likedAdded++
                }

                backup.playlists.forEach { pl ->
                    val plId = pl.id.ifBlank { PlaylistEntity.generatePlaylistId() }
                    val plName = pl.name.ifBlank { "Restored Playlist" }
                    db.execSQL(
                        "INSERT OR IGNORE INTO playlist (id, name, thumbnailUrl, isEditable, isLocal, bookmarkedAt, createdAt, lastUpdateTime) VALUES (?, ?, ?, 1, 1, ?, ?, ?)",
                        arrayOf<Any?>(plId, plName, pl.thumbnailUrl, nowTs, nowTs, nowTs),
                    )
                    // Clear existing rows for this playlist so repeated restores never duplicate positions.
                    db.execSQL("DELETE FROM playlist_song_map WHERE playlistId = ?", arrayOf<Any?>(plId))
                    playlistsAdded++
                    pl.tracks.forEachIndexed { idx, t ->
                        val songId = t.id.trim()
                        if (songId.isEmpty()) return@forEachIndexed
                        val title = t.title.ifBlank { songId }
                        db.execSQL(
                            "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl, inLibrary) VALUES (?, ?, ?, ?, ?)",
                            arrayOf<Any?>(songId, title, t.duration.toInt(), t.thumbnailUrl, nowTs),
                        )
                        db.execSQL(
                            "UPDATE song SET inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                            arrayOf<Any?>(nowTs, songId),
                        )
                        upsertArtistLinks(songId, t.artists)
                        db.execSQL(
                            "INSERT INTO playlist_song_map (playlistId, songId, position) VALUES (?, ?, ?)",
                            arrayOf<Any?>(plId, songId, idx),
                        )
                        tracksAdded++
                    }
                }

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            backup.speedDial.forEach { item ->
                val _ = runCatching {
                    database.speedDialDao.insert(
                        SpeedDialItem(
                            id = item.id,
                            title = item.title,
                            subtitle = item.subtitle,
                            thumbnailUrl = item.thumbnailUrl,
                            type = item.kind.uppercase(),
                        ),
                    )
                    speedDialAdded++
                }
            }

            ImportBackupStats(
                likedSongsAdded = likedAdded,
                playlistsAdded = playlistsAdded,
                tracksAdded = tracksAdded,
                speedDialAdded = speedDialAdded,
            )
        }
}
