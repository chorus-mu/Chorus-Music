package pushkar.chorus.music.backup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import androidx.datastore.preferences.core.edit
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.constants.ImmersiveMotionMorphKey
import pushkar.chorus.music.constants.JammingVoiceAllowMembersSpeakKey
import pushkar.chorus.music.constants.JammingVoiceDuckMusicKey
import pushkar.chorus.music.constants.JammingVoiceNoiseCancelKey
import pushkar.chorus.music.constants.JammingVoiceStartMutedKey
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
        val history = database.events().first().map { e ->
            PortableHistoryEntry(
                videoId = e.song.id,
                title = e.song.title,
                artists = e.song.artists.map { it.name },
                thumbnailUrl = e.song.thumbnailUrl,
                playedAt = e.event.timestamp.toEpochSecond(java.time.ZoneOffset.UTC),
                duration = e.event.playTime,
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
                immersiveMotionMorph = prefs[ImmersiveMotionMorphKey] ?: false,
                jammingVoiceNoiseCancel = prefs[JammingVoiceNoiseCancelKey] ?: true,
                jammingVoiceDuckMusic = prefs[JammingVoiceDuckMusicKey] ?: true,
                jammingVoiceStartMuted = prefs[JammingVoiceStartMutedKey] ?: false,
                jammingVoiceAllowMembersSpeak = prefs[JammingVoiceAllowMembersSpeakKey] ?: true,
            ),
            likedSongs = liked,
            speedDial = speedDial,
            playlists = playlists,
            history = history,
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
            var historyAdded = 0
            var speedDialAdded = 0
            val nowMs = System.currentTimeMillis()

            val db = database.openHelper.writableDatabase
            val converters = pushkar.chorus.music.db.Converters()
            val nowTs = converters.dateToTimestamp(java.time.LocalDateTime.now()) ?: nowMs
            db.beginTransaction()
            try {
                fun upsertArtistLinks(songId: String, artistNames: List<String>) {
                    val clean = artistNames.map { it.trim() }.filter { it.isNotBlank() }
                    if (clean.isEmpty()) return
                    // Override stale/empty artist links with restored metadata.
                    db.execSQL("DELETE FROM song_artist_map WHERE songId = ?", arrayOf<Any?>(songId))
                    clean.forEachIndexed { pos, name ->
                        val artistId = "BA_${abs(name.lowercase().hashCode()).toString(16)}"
                        db.execSQL(
                            "INSERT OR IGNORE INTO artist (id, name, isLocal) VALUES (?, ?, 0)",
                            arrayOf<Any?>(artistId, name),
                        )
                        // Ensure previously restored BA_* rows aren't mistakenly pruned as local-only artists.
                        db.execSQL(
                            "UPDATE artist SET isLocal = 0, name = ? WHERE id = ?",
                            arrayOf<Any?>(name, artistId),
                        )
                        db.execSQL(
                            "INSERT OR REPLACE INTO song_artist_map (songId, artistId, position) VALUES (?, ?, ?)",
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
                        "UPDATE song SET title = CASE WHEN ? != '' THEN ? ELSE title END, thumbnailUrl = COALESCE(NULLIF(?, ''), thumbnailUrl), duration = CASE WHEN ? > 0 THEN ? ELSE duration END, liked = 1, likedDate = COALESCE(likedDate, ?), inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                        arrayOf<Any?>(t.title, t.title, t.thumbnailUrl, t.duration.toInt(), t.duration.toInt(), nowTs, nowTs, id),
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
                            "UPDATE song SET title = CASE WHEN ? != '' THEN ? ELSE title END, thumbnailUrl = COALESCE(NULLIF(?, ''), thumbnailUrl), duration = CASE WHEN ? > 0 THEN ? ELSE duration END, inLibrary = COALESCE(inLibrary, ?) WHERE id = ?",
                            arrayOf<Any?>(t.title, t.title, t.thumbnailUrl, t.duration.toInt(), t.duration.toInt(), nowTs, songId),
                        )
                        upsertArtistLinks(songId, t.artists)
                        db.execSQL(
                            "INSERT INTO playlist_song_map (playlistId, songId, position) VALUES (?, ?, ?)",
                            arrayOf<Any?>(plId, songId, idx),
                        )
                        tracksAdded++
                    }
                }

                val knownArtists = HashMap<String, List<String>>()
                val knownThumbs = HashMap<String, String>()
                backup.likedSongs.forEach { t ->
                    val id = t.id.trim()
                    if (id.isNotEmpty()) {
                        if (t.artists.any { it.isNotBlank() }) knownArtists[id] = t.artists
                        val thumb = t.thumbnailUrl
                        if (!thumb.isNullOrBlank()) knownThumbs[id] = thumb
                    }
                }
                backup.playlists.forEach { pl ->
                    pl.tracks.forEach { t ->
                        val id = t.id.trim()
                        if (id.isNotEmpty()) {
                            if (id !in knownArtists && t.artists.any { it.isNotBlank() }) knownArtists[id] = t.artists
                            val thumb = t.thumbnailUrl
                            if (id !in knownThumbs && !thumb.isNullOrBlank()) knownThumbs[id] = thumb
                        }
                    }
                }

                backup.history.forEach { h ->
                    val songId = h.videoId.trim()
                    if (songId.isEmpty() || h.playedAt <= 0L) return@forEach
                    val title = h.title.ifBlank { songId }
                    val resolvedArtists = h.artists.filter { it.isNotBlank() }.ifEmpty { knownArtists[songId].orEmpty() }
                    val resolvedThumb = h.thumbnailUrl?.takeIf { it.isNotBlank() } ?: knownThumbs[songId]
                    val playedLdt = java.time.LocalDateTime.ofEpochSecond(h.playedAt, 0, java.time.ZoneOffset.UTC)
                    val playedTs = converters.dateToTimestamp(playedLdt) ?: return@forEach
                    db.execSQL(
                        "INSERT OR IGNORE INTO song (id, title, duration, thumbnailUrl, inLibrary) VALUES (?, ?, ?, ?, NULL)",
                        arrayOf<Any?>(songId, title, (h.duration / 1000L).toInt().coerceAtLeast(0), resolvedThumb),
                    )
                    if (!resolvedThumb.isNullOrBlank()) {
                        db.execSQL(
                            "UPDATE song SET thumbnailUrl = COALESCE(thumbnailUrl, ?) WHERE id = ?",
                            arrayOf<Any?>(resolvedThumb, songId),
                        )
                    }
                    upsertArtistLinks(songId, resolvedArtists)
                    val exists = db.query(
                        "SELECT 1 FROM event WHERE songId = ? AND timestamp = ? LIMIT 1",
                        arrayOf<Any>(songId, playedTs),
                    ).use { cursor -> cursor.moveToFirst() }
                    if (!exists) {
                        db.execSQL(
                            "INSERT INTO event (songId, timestamp, playTime) VALUES (?, ?, ?)",
                            arrayOf<Any?>(songId, playedTs, h.duration.coerceAtLeast(0L)),
                        )
                        historyAdded++
                    }
                }

                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }

            val fallbackArtistsById = HashMap<String, String>()
            backup.likedSongs.forEach { t ->
                val clean = t.artists.map { it.trim() }.filter { it.isNotBlank() }
                if (clean.isNotEmpty()) fallbackArtistsById[t.id.trim()] = clean.joinToString(", ")
            }
            backup.playlists.forEach { pl ->
                pl.tracks.forEach { t ->
                    val id = t.id.trim()
                    val clean = t.artists.map { it.trim() }.filter { it.isNotBlank() }
                    if (id !in fallbackArtistsById && clean.isNotEmpty()) fallbackArtistsById[id] = clean.joinToString(", ")
                }
            }
            backup.history.forEach { h ->
                val id = h.videoId.trim()
                val clean = h.artists.map { it.trim() }.filter { it.isNotBlank() }
                if (id !in fallbackArtistsById && clean.isNotEmpty()) fallbackArtistsById[id] = clean.joinToString(", ")
            }
            backup.speedDial.forEach { item ->
                val _ = runCatching {
                    val resolvedSubtitle = item.subtitle?.takeIf { it.isNotBlank() }
                        ?: fallbackArtistsById[item.id.trim()]
                    database.speedDialDao.insert(
                        SpeedDialItem(
                            id = item.id,
                            title = item.title,
                            subtitle = resolvedSubtitle,
                            thumbnailUrl = item.thumbnailUrl,
                            type = item.kind.uppercase(),
                        ),
                    )
                    speedDialAdded++
                }
            }

            backup.settings?.let { s ->
                context.dataStore.edit { prefs ->
                    prefs[HideExplicitKey] = s.hideExplicit
                    prefs[HideVideoSongsKey] = s.hideVideoSongs
                    prefs[HideYoutubeShortsKey] = s.hideYoutubeShorts
                    prefs[ImmersiveMotionMorphKey] = s.immersiveMotionMorph
                    prefs[JammingVoiceNoiseCancelKey] = s.jammingVoiceNoiseCancel
                    prefs[JammingVoiceDuckMusicKey] = s.jammingVoiceDuckMusic
                    prefs[JammingVoiceStartMutedKey] = s.jammingVoiceStartMuted
                    prefs[JammingVoiceAllowMembersSpeakKey] = s.jammingVoiceAllowMembersSpeak
                }
            }

            ImportBackupStats(
                likedSongsAdded = likedAdded,
                playlistsAdded = playlistsAdded,
                tracksAdded = tracksAdded,
                historyAdded = historyAdded,
                speedDialAdded = speedDialAdded,
            )
        }
}
