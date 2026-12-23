package pushkar.chorus.music.generate

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.SongEntity
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.ln

private const val SOUNDPRINT_PLAYLIST_ID = "soundprint_mix"
private const val MAX_TRACKS = 25

/**
 * On-device Taste Engine (`Soundprint Mix`):
 * Scores listening history (play time, likes, recency, time-of-day bias), picks top seeds,
 * expands them via `YouTube.next()`, and saves the refreshed mix into Room.
 */
object SoundprintEngine {
    suspend fun generate(database: MusicDatabase, count: Int = MAX_TRACKS): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val hour = LocalTime.now().hour
                val isNight = hour >= 22 || hour < 6
                val isMorning = hour in 6..11

                val liked = database.likedSongsByRowIdAsc().firstOrNull().orEmpty()
                val all = database.allSongs().firstOrNull().orEmpty()
                val pool = (liked + all).distinctBy { it.id }
                if (pool.isEmpty()) error("Play a few songs first to build your Soundprint Mix")

                val likedIds = liked.map { it.id }.toSet()
                val scoredSeeds = pool.sortedByDescending { song ->
                    val minutes = (song.song.totalPlayTime.coerceAtLeast(0L) / 60_000.0)
                    var score = ln(1.0 + minutes) * 2.0
                    if (song.id in likedIds) score += 5.0
                    if (isNight && song.id in likedIds) score *= 1.3
                    if (isMorning && minutes > 0.5) score *= 1.2
                    score
                }.take(5)

                val expanded = mutableListOf<SongItem>()
                val seenIds = mutableSetOf<String>()
                for (seed in scoredSeeds) {
                    if (expanded.size >= count) break
                    val nextResult = runCatching {
                        YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()
                    }.getOrNull()
                    nextResult?.items?.forEach { item ->
                        if (expanded.size < count && seenIds.add(item.id)) {
                            expanded.add(item)
                        }
                    }
                }

                // Fallback to local favorites if offline / radio expansion returns empty
                val finalTracks = if (expanded.isNotEmpty()) {
                    expanded.map { Triple(it.id, it.title, it.thumbnail to (it.duration ?: 0)) }
                } else {
                    scoredSeeds.plus(pool.shuffled().take(count))
                        .distinctBy { it.id }
                        .take(count)
                        .map { Triple(it.id, it.song.title, it.song.thumbnailUrl.orEmpty() to it.song.duration) }
                }

                val mixTitle = when {
                    isMorning -> "Morning Soundprint"
                    hour in 12..17 -> "Afternoon Soundprint"
                    hour in 18..21 -> "Evening Soundprint"
                    else -> "Late Night Soundprint"
                }

                database.transaction {
                    val existing = getPlaylistByIdBlocking(SOUNDPRINT_PLAYLIST_ID)
                    if (existing == null) {
                        insert(
                            PlaylistEntity(
                                id = SOUNDPRINT_PLAYLIST_ID,
                                name = mixTitle,
                                isEditable = false,
                                bookmarkedAt = LocalDateTime.now(),
                            )
                        )
                    } else {
                        update(
                            existing.playlist.copy(
                                name = mixTitle,
                                bookmarkedAt = existing.playlist.bookmarkedAt ?: LocalDateTime.now(),
                            )
                        )
                    }
                    clearPlaylist(SOUNDPRINT_PLAYLIST_ID)
                    finalTracks.forEachIndexed { idx, (id, title, thumbDur) ->
                        if (getSongByIdBlocking(id) == null) {
                            insert(
                                SongEntity(
                                    id = id,
                                    title = title,
                                    thumbnailUrl = thumbDur.first.takeIf { it.isNotBlank() },
                                    duration = thumbDur.second,
                                )
                            )
                        }
                        insert(
                            PlaylistSongMap(
                                playlistId = SOUNDPRINT_PLAYLIST_ID,
                                songId = id,
                                position = idx,
                            )
                        )
                    }
                }
                SOUNDPRINT_PLAYLIST_ID
            }
        }
}
