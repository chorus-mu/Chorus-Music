package pushkar.chorus.music.generate

import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.SongArtistMap
import pushkar.chorus.music.db.entities.SongEntity
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.ln

private const val SOUNDPRINT_PLAYLIST_ID = "soundprint_mix"
private const val MAX_TRACKS = 25
private const val SEED_COUNT = 5
private const val PER_SEED_DISCOVERY_CAP = 3
private const val FAMILIAR_RATIO = 0.6f

/**
 * On-device Taste Engine (`Soundprint Mix`):
 * Builds a balanced mix of your real played/liked favorites (~60%) interleaved with
 * capped per-seed discovery picks from `YouTube.next()` (~40%), saving full artist links
 * into Room and naming the playlist by time of day.
 */
object SoundprintEngine {
    private data class MixTrack(
        val id: String,
        val title: String,
        val thumbnailUrl: String?,
        val durationSec: Int,
        val artists: List<Pair<String?, String>> = emptyList(),
    )

    suspend fun generate(database: MusicDatabase, count: Int = MAX_TRACKS): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val hour = LocalTime.now().hour
                val isNight = hour >= 22 || hour < 6
                val isMorning = hour in 6..11

                val liked = database.likedSongsByRowIdAsc().firstOrNull().orEmpty()
                val all = database.allSongs().firstOrNull().orEmpty()
                val likedIds = liked.mapTo(HashSet()) { it.id }

                // Prefer tracks the user actually played or liked — never random 0-play imports.
                val listenedPool = (liked + all)
                    .distinctBy { it.id }
                    .filter { it.id in likedIds || it.song.totalPlayTime > 0L }
                val pool = listenedPool.ifEmpty { (liked + all).distinctBy { it.id } }
                if (pool.isEmpty()) error("Play a few songs first to build your Soundprint Mix")

                val scored = pool.sortedByDescending { song ->
                    val minutes = song.song.totalPlayTime.coerceAtLeast(0L) / 60_000.0
                    var score = ln(1.0 + minutes) * 2.0
                    if (song.id in likedIds) score += 5.0
                    if (isNight && song.id in likedIds) score *= 1.3
                    if (isMorning && minutes > 0.5) score *= 1.2
                    score
                }

                val targetFamiliar = (count * FAMILIAR_RATIO).toInt().coerceIn(1, count)
                val targetDiscovery = (count - targetFamiliar).coerceAtLeast(0)
                val seeds = scored.take(SEED_COUNT)

                // Pick top familiar tracks first (with light top-pool variety so repeat refreshes feel fresh).
                val familiarTop = scored.take((targetFamiliar * 2).coerceAtLeast(targetFamiliar))
                    .shuffled()
                    .take(targetFamiliar)
                val familiarIds = familiarTop.mapTo(HashSet()) { it.id }

                // Cap discovery picks per seed so seed #1 never hijacks the entire playlist.
                val discoveryItems = mutableListOf<SongItem>()
                val seenIds = HashSet<String>(familiarIds)
                if (targetDiscovery > 0) {
                    for (seed in seeds) {
                        if (discoveryItems.size >= targetDiscovery) break
                        val nextResult = runCatching {
                            YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()
                        }.getOrNull()
                        var addedForSeed = 0
                        nextResult?.items?.forEach { item ->
                            if (
                                addedForSeed < PER_SEED_DISCOVERY_CAP &&
                                discoveryItems.size < targetDiscovery &&
                                seenIds.add(item.id)
                            ) {
                                discoveryItems.add(item)
                                addedForSeed++
                            }
                        }
                    }
                }

                val familiarTracks = familiarTop.map { s ->
                    MixTrack(
                        id = s.id,
                        title = s.song.title,
                        thumbnailUrl = s.song.thumbnailUrl,
                        durationSec = s.song.duration,
                        artists = s.artists.map { it.id to it.name },
                    )
                }
                val discoveryTracks = discoveryItems.map { item ->
                    MixTrack(
                        id = item.id,
                        title = item.title,
                        thumbnailUrl = item.thumbnail.takeIf { it.isNotBlank() },
                        durationSec = item.duration ?: 0,
                        artists = item.artists.map { it.id to it.name },
                    )
                }

                // Interleave familiar favorites and discovery picks (~2 familiar : 1 discovery).
                val interleaved = mutableListOf<MixTrack>()
                var fi = 0
                var di = 0
                while (interleaved.size < count && (fi < familiarTracks.size || di < discoveryTracks.size)) {
                    repeat(2) {
                        if (fi < familiarTracks.size && interleaved.size < count) {
                            interleaved += familiarTracks[fi++]
                        }
                    }
                    if (di < discoveryTracks.size && interleaved.size < count) {
                        interleaved += discoveryTracks[di++]
                    }
                }

                // Fill any remaining slots with additional real favorites (never 0-play strangers).
                if (interleaved.size < count) {
                    val used = interleaved.mapTo(HashSet()) { it.id }
                    scored.forEach { s ->
                        if (interleaved.size < count && used.add(s.id)) {
                            interleaved += MixTrack(
                                id = s.id,
                                title = s.song.title,
                                thumbnailUrl = s.song.thumbnailUrl,
                                durationSec = s.song.duration,
                                artists = s.artists.map { it.id to it.name },
                            )
                        }
                    }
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
                    interleaved.forEachIndexed { idx, track ->
                        if (getSongByIdBlocking(track.id) == null) {
                            insert(
                                SongEntity(
                                    id = track.id,
                                    title = track.title,
                                    thumbnailUrl = track.thumbnailUrl,
                                    duration = track.durationSec,
                                )
                            )
                            track.artists.forEachIndexed { aIdx, (artistId, artistName) ->
                                val cleanName = artistName.trim()
                                if (cleanName.isNotEmpty()) {
                                    val resolvedId = artistId?.takeIf { it.isNotBlank() }
                                        ?: ArtistEntity.generateArtistId()
                                    insert(ArtistEntity(id = resolvedId, name = cleanName))
                                    insert(
                                        SongArtistMap(
                                            songId = track.id,
                                            artistId = resolvedId,
                                            position = aIdx,
                                        )
                                    )
                                }
                            }
                        }
                        insert(
                            PlaylistSongMap(
                                playlistId = SOUNDPRINT_PLAYLIST_ID,
                                songId = track.id,
                                position = idx,
                            )
                        )
                    }
                }
                SOUNDPRINT_PLAYLIST_ID
            }
        }
}
