package pushkar.chorus.music.ui.player

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import pushkar.chorus.music.applemotionart.AppleMusicMotionArtProvider
import pushkar.chorus.music.motionart.BoiduMotionArtProvider
import pushkar.chorus.music.motionart.M8tecMotionArtProvider
import pushkar.chorus.music.motionart.MotionArt
import pushkar.chorus.music.motionart.TidalMotionArtProvider
import pushkar.chorus.music.chorusmotionart.ChorusMotionArtProvider
import pushkar.chorus.music.constants.MotionArtSource
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared non-composable resolver for track and album Motion Art artwork.
 * Used by both UI composables and background metadata prefetching.
 */
object MotionArtResolver {
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<MotionArt?>>()
    private val missCache = ConcurrentHashMap<String, Long>()
    private const val MISS_CACHE_TTL_MS = 5L * 60L * 1_000L

    fun defaultStorefront(): String {
        val country = Locale.getDefault().country
        return if (country.length == 2) country.lowercase(Locale.ROOT) else "us"
    }

    suspend fun resolveTrackCanvas(
        mediaId: String?,
        songTitle: String?,
        artistName: String?,
        albumName: String?,
        albumArtistName: String? = null,
        canvasSource: MotionArtSource = MotionArtSource.AUTO,
        storefront: String = defaultStorefront(),
        forceRefresh: Boolean = false,
    ): MotionArt? {
        if (mediaId.isNullOrBlank()) return null
        val cacheKey = "$mediaId:${canvasSource.name}"
        if (!forceRefresh) {
            MotionArtPlaybackCache.get(cacheKey)?.let { return it }
            missCache[cacheKey]?.let { failedAt ->
                if (System.currentTimeMillis() - failedAt < MISS_CACHE_TTL_MS) return null
                missCache.remove(cacheKey, failedAt)
            }
        } else {
            missCache.remove(cacheKey)
        }

        inFlight[cacheKey]?.let { existing ->
            return existing.await()
        }
        val deferred = CompletableDeferred<MotionArt?>()
        val raced = inFlight.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            return raced.await()
        }

        val resolved = try {
            val rawTitle = songTitle.orEmpty()
            val rawArtist = artistName.orEmpty()
            val rawAlbumArtist = albumArtistName.orEmpty()
            val normTitle = normalizeSongTitle(rawTitle)
            val normArtist = normalizeArtistName(rawArtist)
            val normAlbumArtist = normalizeArtistName(rawAlbumArtist)

            val trackCandidates = linkedSetOf(
                normTitle to normArtist,
                rawTitle to normArtist,
                normTitle to rawArtist,
                rawTitle to rawArtist,
            ).filter { (s, a) -> s.isNotBlank() && a.isNotBlank() }

            val albumArtistCandidates = listOfNotNull(
                normAlbumArtist.takeIf { it.isNotBlank() },
                rawAlbumArtist.takeIf { it.isNotBlank() },
                normArtist.takeIf { it.isNotBlank() },
                rawArtist.takeIf { it.isNotBlank() },
            ).distinct()

            // Reuse any already-cached album canvas hit from AlbumScreen so Full Player
            // plays the exact same motion canvas instantly with zero extra network call.
            if (!forceRefresh && !albumName.isNullOrBlank()) {
                val cachedAlbum = albumArtistCandidates.firstNotNullOfOrNull { art ->
                    MotionArtPlaybackCache.get("album|$albumName|$art")
                }
                if (cachedAlbum != null && !cachedAlbum.preferredAnimationUrl.isNullOrBlank()) {
                    MotionArtPlaybackCache.put(cacheKey, cachedAlbum)
                    deferred.complete(cachedAlbum)
                    return cachedAlbum
                }
            }

            val fetched = withContext(Dispatchers.IO) {
                // 1. Try album-level lookup first when albumName is known (e.g. soundtracks like Spider-Verse)
                var result: MotionArt? = null
                if (!albumName.isNullOrBlank() && canvasSource != MotionArtSource.SPOTIFY) {
                    val normAlbum = normalizeSongTitle(albumName)
                    val albumQueries = listOf(normAlbum, albumName).filter { it.isNotBlank() }.distinct()
                    for (alb in albumQueries) {
                        for (art in albumArtistCandidates) {
                            result = when (canvasSource) {
                                MotionArtSource.TIDAL ->
                                    runCatching { TidalMotionArtProvider.getByAlbumArtist(album = alb, artist = art) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                MotionArtSource.APPLE_MUSIC ->
                                    runCatching { AppleMusicMotionArtProvider.getByAlbumArtist(album = alb, artist = art, storefront = storefront) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                        ?: runCatching { M8tecMotionArtProvider.getByAlbumArtist(album = alb, artist = art) }.getOrNull()
                                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                else ->
                                    runCatching { AppleMusicMotionArtProvider.getByAlbumArtist(album = alb, artist = art, storefront = storefront) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                        ?: runCatching { M8tecMotionArtProvider.getByAlbumArtist(album = alb, artist = art) }.getOrNull()
                                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                        ?: runCatching { TidalMotionArtProvider.getByAlbumArtist(album = alb, artist = art) }.getOrNull()
                                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                            }
                            if (result != null) break
                        }
                        if (result != null) break
                    }
                }

                // 2. Parallel track-level lookup across providers so Spotify Motion Art isn't stuck
                // waiting behind Apple Music / Tidal timeouts on every song.
                if (result == null && trackCandidates.isNotEmpty()) {
                    val (s, a) = trackCandidates.first()
                    result = coroutineScope {
                        val jobs = when (canvasSource) {
                            MotionArtSource.APPLE_MUSIC -> listOf(
                                async { runCatching { AppleMusicMotionArtProvider.getBySongArtist(song = s, artist = a, album = albumName, storefront = storefront) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                                async { runCatching { BoiduMotionArtProvider.getAppleFallback(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                            )
                            MotionArtSource.TIDAL -> listOf(
                                async { runCatching { TidalMotionArtProvider.getBySongArtist(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                            )
                            MotionArtSource.SPOTIFY -> listOf(
                                async { runCatching { BoiduMotionArtProvider.getSpotifyCanvas(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                            )
                            else -> listOf(
                                async { runCatching { BoiduMotionArtProvider.getSpotifyCanvas(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                                async { runCatching { AppleMusicMotionArtProvider.getBySongArtist(song = s, artist = a, album = albumName, storefront = storefront) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                                async { runCatching { TidalMotionArtProvider.getBySongArtist(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                                async { runCatching { BoiduMotionArtProvider.getAppleFallback(song = s, artist = a, album = albumName) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                                async { runCatching { ChorusMotionArtProvider.getBySongArtist(song = s, artist = a) }.getOrNull()?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() } },
                            )
                        }
                        jobs.awaitAll().firstOrNull { it != null }
                    }
                    // Fallback to alternate title/artist variants only if the primary parallel pass missed.
                    if (result == null && trackCandidates.size > 1) {
                        result = trackCandidates.drop(1).firstNotNullOfOrNull { (altS, altA) ->
                            when (canvasSource) {
                                MotionArtSource.APPLE_MUSIC ->
                                    runCatching { AppleMusicMotionArtProvider.getBySongArtist(song = altS, artist = altA, album = albumName, storefront = storefront) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                MotionArtSource.TIDAL ->
                                    runCatching { TidalMotionArtProvider.getBySongArtist(song = altS, artist = altA, album = albumName) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                MotionArtSource.SPOTIFY ->
                                    runCatching { BoiduMotionArtProvider.getSpotifyCanvas(song = altS, artist = altA, album = albumName) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                else ->
                                    runCatching { BoiduMotionArtProvider.getSpotifyCanvas(song = altS, artist = altA, album = albumName) }.getOrNull()
                                        ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                        ?: runCatching { AppleMusicMotionArtProvider.getBySongArtist(song = altS, artist = altA, album = albumName, storefront = storefront) }.getOrNull()
                                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                        ?: runCatching { TidalMotionArtProvider.getBySongArtist(song = altS, artist = altA, album = albumName) }.getOrNull()
                                            ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                            }
                        }
                    }
                }
                result
            }

            validateTrackCanvas(
                fetched = fetched,
                requestedTitle = rawTitle,
                requestedArtist = rawArtist,
                requestedAlbumArtist = rawAlbumArtist,
                requestedAlbum = albumName.orEmpty(),
            )?.also { valid ->
                missCache.remove(cacheKey)
                MotionArtPlaybackCache.put(cacheKey, valid)
            } ?: run {
                missCache[cacheKey] = System.currentTimeMillis()
                null
            }
        } catch (_: Throwable) {
            null
        } finally {
            inFlight.remove(cacheKey, deferred)
        }
        deferred.complete(resolved)
        return resolved
    }

    suspend fun resolveAlbumCanvas(
        albumTitle: String?,
        artistName: String?,
        firstSongTitle: String? = null,
        storefront: String = defaultStorefront(),
    ): MotionArt? {
        if (albumTitle.isNullOrBlank() || artistName.isNullOrBlank()) return null
        val cacheKey = "album|$albumTitle|$artistName"
        MotionArtPlaybackCache.get(cacheKey)?.let { return it }

        inFlight[cacheKey]?.let { existing ->
            return existing.await()
        }
        val deferred = CompletableDeferred<MotionArt?>()
        val raced = inFlight.putIfAbsent(cacheKey, deferred)
        if (raced != null) {
            return raced.await()
        }

        val resolved = try {
            val normAlbum = normalizeSongTitle(albumTitle)
            val normFirstSong = firstSongTitle?.let { normalizeSongTitle(it) }
            val normArtist = normalizeArtistName(artistName)

            val searchTasks = linkedSetOf(
                normAlbum to normArtist,
                albumTitle to normArtist,
                normAlbum to artistName,
                albumTitle to artistName,
            )
            if (normFirstSong != null && !firstSongTitle.isNullOrBlank()) {
                searchTasks.add(normFirstSong to normArtist)
                searchTasks.add(firstSongTitle to normArtist)
            }

            val fetched = withContext(Dispatchers.IO) {
                val queries = searchTasks.filter { (s, a) -> s.isNotBlank() && a.isNotBlank() }.take(3)
                coroutineScope {
                    queries.map { (s, a) ->
                        async {
                            ChorusMotionArtProvider.getBySongArtist(song = s, artist = a)
                                ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                ?: AppleMusicMotionArtProvider.getByAlbumArtist(album = s, artist = a, storefront = storefront)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                ?: TidalMotionArtProvider.getByAlbumArtist(album = s, artist = a)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                ?: BoiduMotionArtProvider.getAppleFallback(song = s, artist = a, album = albumTitle)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                                ?: BoiduMotionArtProvider.getSpotifyCanvas(song = s, artist = a, album = albumTitle)
                                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                        }
                    }.awaitAll().firstOrNull { it != null }
                }
            }

            validateTrackCanvas(
                fetched = fetched,
                requestedTitle = firstSongTitle.orEmpty(),
                requestedArtist = artistName,
                requestedAlbumArtist = artistName,
                requestedAlbum = albumTitle,
            )?.also { valid ->
                MotionArtPlaybackCache.put(cacheKey, valid)
            }
        } catch (_: Throwable) {
            null
        } finally {
            inFlight.remove(cacheKey, deferred)
        }
        deferred.complete(resolved)
        return resolved
    }

    private fun validateTrackCanvas(
        fetched: MotionArt?,
        requestedTitle: String,
        requestedArtist: String,
        requestedAlbumArtist: String,
        requestedAlbum: String,
    ): MotionArt? {
        val artwork = fetched ?: return null
        val resultArtist = artwork.artist
        val artistMatches = if (resultArtist != null && (requestedArtist.isNotBlank() || requestedAlbumArtist.isNotBlank())) {
            val isVarious = resultArtist.equals("Various Artists", ignoreCase = true)
            isVarious ||
                matchesArtist(resultArtist, requestedArtist) ||
                matchesArtist(resultArtist, requestedAlbumArtist)
        } else {
            true
        }

        val canvasAlbumName = artwork.albumName
        val canvasSongName = artwork.name
        val titleMatches = when {
            canvasSongName != null && requestedTitle.isNotBlank() && matchesTitle(canvasSongName, requestedTitle) ->
                true
            canvasAlbumName != null && requestedAlbum.isNotBlank() ->
                matchesTitle(canvasAlbumName, requestedAlbum)
            canvasSongName != null && requestedAlbum.isNotBlank() && matchesTitle(canvasSongName, requestedAlbum) ->
                true
            canvasSongName != null && requestedTitle.isNotBlank() ->
                false
            else -> true
        }
        return if (artistMatches && titleMatches) artwork else null
    }

    private fun matchesArtist(resultArtist: String, requested: String): Boolean {
        if (requested.isBlank()) return false
        val normResult = normalizeArtistName(resultArtist)
        val normReq = normalizeArtistName(requested)
        return resultArtist.contains(requested, ignoreCase = true) ||
            requested.contains(resultArtist, ignoreCase = true) ||
            normResult.contains(normReq, ignoreCase = true) ||
            normReq.contains(normResult, ignoreCase = true)
    }

    private fun matchesTitle(a: String, b: String): Boolean {
        val normA = normalizeSongTitle(a)
        val normB = normalizeSongTitle(b)
        return a.contains(b, ignoreCase = true) ||
            b.contains(a, ignoreCase = true) ||
            normA.contains(normB, ignoreCase = true) ||
            normB.contains(normA, ignoreCase = true)
    }

    fun normalizeSongTitle(raw: String): String {
        val stripped =
            raw
                .replace(Regex("\\s*\\[[^]]*]"), "")
                .replace(
                    Regex(
                        "\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)",
                        RegexOption.IGNORE_CASE,
                    ),
                    "",
                )
                .replace(
                    Regex(
                        "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                        RegexOption.IGNORE_CASE,
                    ),
                    "",
                )
                .replace(
                    Regex(
                        "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                        RegexOption.IGNORE_CASE,
                    ),
                    "",
                )
                .replace(Regex("\\s+"), " ")
                .trim()

        return stripped
            .trim('-')
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeArtistName(raw: String): String {
        val first =
            raw
                .split(
                    Regex(
                        "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                        RegexOption.IGNORE_CASE,
                    ),
                    limit = 2,
                ).firstOrNull().orEmpty()

        return first.replace(Regex("\\s+"), " ").trim()
    }
}
