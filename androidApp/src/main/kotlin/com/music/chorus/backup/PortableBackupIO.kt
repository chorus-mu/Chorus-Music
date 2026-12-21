package pushkar.chorus.music.backup

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.SongEntity
import pushkar.chorus.music.db.entities.SpeedDialItem
import pushkar.chorus.music.utils.dataStore
import java.time.LocalDateTime

/**
 * Exports/imports Chorus Portable Backup v2 (`backup.json`) on Android so backups work seamlessly
 * between Android, Desktop (Windows/macOS/Linux), and future iOS without raw SQLite dumps.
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

    suspend fun importJson(context: Context, database: MusicDatabase, rawJson: String): ImportBackupStats {
        val backup = PortableBackupCodec.json.decodeFromString<PortableBackup>(rawJson)
        var likedAdded = 0
        var playlistsAdded = 0
        var tracksAdded = 0
        var speedDialAdded = 0

        database.query {
            backup.likedSongs.forEach { t ->
                val existing = getSongByIdBlocking(t.id)
                if (existing == null) {
                    insert(
                        SongEntity(
                            id = t.id,
                            title = t.title.ifBlank { t.id },
                            duration = t.duration.toInt(),
                            thumbnailUrl = t.thumbnailUrl,
                            liked = true,
                            likedDate = LocalDateTime.now(),
                        ),
                    )
                    likedAdded++
                }
            }

            backup.playlists.forEach { pl ->
                val plId = pl.id.ifBlank { PlaylistEntity.generatePlaylistId() }
                if (getPlaylistByIdBlocking(plId) == null) {
                    insert(
                        PlaylistEntity(
                            id = plId,
                            name = pl.name,
                            thumbnailUrl = pl.thumbnailUrl,
                        ),
                    )
                    playlistsAdded++
                }
                pl.tracks.forEachIndexed { idx, t ->
                    if (getSongByIdBlocking(t.id) == null) {
                        insert(
                            SongEntity(
                                id = t.id,
                                title = t.title.ifBlank { t.id },
                                duration = t.duration.toInt(),
                                thumbnailUrl = t.thumbnailUrl,
                            ),
                        )
                    }
                    insert(PlaylistSongMap(songId = t.id, playlistId = plId, position = idx))
                    tracksAdded++
                }
            }
        }

        backup.speedDial.forEach { item ->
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

        return ImportBackupStats(
            likedSongsAdded = likedAdded,
            playlistsAdded = playlistsAdded,
            tracksAdded = tracksAdded,
            speedDialAdded = speedDialAdded,
        )
    }
}
