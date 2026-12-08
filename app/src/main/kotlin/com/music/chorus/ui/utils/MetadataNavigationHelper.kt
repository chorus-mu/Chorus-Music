package pushkar.chorus.music.ui.utils

import android.net.Uri
import android.util.LruCache
import androidx.navigation.NavController
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.pages.AlbumPage
import com.music.innertube.pages.ArtistPage
import com.music.innertube.pages.ExplorePage
import com.music.innertube.pages.HomePage
import com.music.innertube.pages.PlaylistPage
import com.music.innertube.pages.SearchSummaryPage
import pushkar.chorus.music.models.ItemsPage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.component.BottomSheetState
import java.util.concurrent.ConcurrentHashMap

object MediaMetadataResolver {
    private val resolvedCache = LruCache<String, MediaMetadata>(128)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<MediaMetadata>>()
    private val albumPageCache = LruCache<String, AlbumPage>(24)
    private val artistPageCache = LruCache<String, ArtistPage>(24)
    private val playlistPageCache = LruCache<String, PlaylistPage>(16)
    private val searchSummaryCache = LruCache<String, SearchSummaryPage>(24)
    private val searchItemsCache = LruCache<String, ItemsPage>(48)
    @Volatile
    private var homePageCache: HomePage? = null
    @Volatile
    private var explorePageCache: ExplorePage? = null

    fun getCachedSearchSummary(query: String): SearchSummaryPage? =
        if (query.isBlank()) null else searchSummaryCache.get(query)

    fun putCachedSearchSummary(query: String, page: SearchSummaryPage) {
        if (query.isNotBlank()) searchSummaryCache.put(query, page)
    }

    fun getCachedSearchItems(query: String, filterKey: String): ItemsPage? =
        if (query.isBlank()) null else searchItemsCache.get("$query|$filterKey")

    fun putCachedSearchItems(query: String, filterKey: String, itemsPage: ItemsPage) {
        if (query.isNotBlank()) searchItemsCache.put("$query|$filterKey", itemsPage)
    }

    suspend fun prewarmSearchResults(items: List<YTItem>) {
        if (items.isEmpty()) return
        withContext(Dispatchers.IO) {
            items.filterIsInstance<AlbumItem>()
                .filter { it.id.isNotBlank() }
                .take(2)
                .forEach { album ->
                    if (albumPageCache.get(album.id) == null) {
                        runCatching {
                            YouTube.album(album.id).getOrNull()?.let { albumPageCache.put(album.id, it) }
                        }
                    }
                }
            items.filterIsInstance<ArtistItem>()
                .filter { it.id.isNotBlank() }
                .take(2)
                .forEach { artist ->
                    if (artistPageCache.get(artist.id) == null) {
                        runCatching {
                            YouTube.artist(artist.id).getOrNull()?.let { artistPageCache.put(artist.id, it) }
                        }
                    }
                }
            items.filterIsInstance<PlaylistItem>()
                .filter { it.id.isNotBlank() }
                .take(1)
                .forEach { playlist ->
                    if (playlistPageCache.get(playlist.id) == null) {
                        runCatching {
                            YouTube.playlist(playlist.id).getOrNull()?.let { playlistPageCache.put(playlist.id, it) }
                        }
                    }
                }
        }
    }

    fun getCachedHomePage(): HomePage? = homePageCache

    fun putCachedHomePage(page: HomePage) {
        homePageCache = page
    }

    fun getCachedExplorePage(): ExplorePage? = explorePageCache

    fun putCachedExplorePage(page: ExplorePage) {
        explorePageCache = page
    }

    fun getCachedPlaylistPage(playlistId: String): PlaylistPage? =
        if (playlistId.isBlank()) null else playlistPageCache.get(playlistId)

    fun putCachedPlaylistPage(playlistId: String, page: PlaylistPage) {
        if (playlistId.isNotBlank()) playlistPageCache.put(playlistId, page)
    }

    suspend fun prewarmExplore() {
        if (explorePageCache != null) return
        withContext(Dispatchers.IO) {
            runCatching {
                YouTube.explore().getOrNull()?.let { explorePageCache = it }
            }
        }
    }

    fun getCachedAlbumPage(albumId: String): AlbumPage? =
        if (albumId.isBlank()) null else albumPageCache.get(albumId)

    fun putCachedAlbumPage(albumId: String, page: AlbumPage) {
        if (albumId.isNotBlank()) albumPageCache.put(albumId, page)
    }

    fun getCachedArtistPage(artistId: String): ArtistPage? =
        if (artistId.isBlank()) null else artistPageCache.get(artistId)

    fun putCachedArtistPage(artistId: String, page: ArtistPage) {
        if (artistId.isNotBlank()) artistPageCache.put(artistId, page)
    }

    suspend fun prefetchForMetadata(
        meta: MediaMetadata,
        context: android.content.Context? = null,
        canvasEnabled: Boolean = false,
        canvasSource: pushkar.chorus.music.constants.CanvasSource = pushkar.chorus.music.constants.CanvasSource.AUTO,
    ) {
        withContext(Dispatchers.IO) {
            val albumId = meta.album?.id?.takeIf { hasRealAlbumId(it) }
            if (albumId != null && albumPageCache.get(albumId) == null) {
                runCatching {
                    YouTube.album(albumId).getOrNull()?.let { albumPageCache.put(albumId, it) }
                }
            }
            val artistId = meta.artists.firstOrNull { hasRealArtistId(it.id) }?.id
            if (artistId != null && artistPageCache.get(artistId) == null) {
                runCatching {
                    YouTube.artist(artistId).getOrNull()?.let { artistPageCache.put(artistId, it) }
                }
            }
            if (canvasEnabled) {
                val albumArtistName = albumId?.let { albumPageCache.get(it)?.album?.artists?.firstOrNull()?.name }
                val artistJoined = meta.artists.joinToString(", ") { it.name }
                val canvasArtwork = pushkar.chorus.music.ui.player.CanvasArtworkResolver.resolveTrackCanvas(
                    mediaId = meta.id,
                    songTitle = meta.title,
                    artistName = artistJoined,
                    albumName = meta.album?.title,
                    albumArtistName = albumArtistName,
                    canvasSource = canvasSource,
                )
                if (context != null && canvasArtwork != null) {
                    val primary = canvasArtwork.animated?.takeIf { it.isNotBlank() }
                    val fallback = canvasArtwork.videoUrl?.takeIf { it.isNotBlank() }
                    val url = primary ?: fallback
                    if (url != null) {
                        withContext(Dispatchers.Main) {
                            pushkar.chorus.music.ui.player.CanvasVideoEngine.prewarm(
                                context = context,
                                url = url,
                                isPrimary = primary != null && url == primary,
                                isFallback = fallback != null && url == fallback,
                            )
                        }
                    }
                }
            }
        }
    }

    fun hasRealArtistId(id: String?): Boolean =
        !id.isNullOrBlank() && !id.startsWith("LA")

    fun hasRealAlbumId(id: String?): Boolean =
        !id.isNullOrBlank()

    fun needsEnrichment(meta: MediaMetadata): Boolean {
        if (!hasRealAlbumId(meta.album?.id)) return true
        if (meta.artists.isEmpty()) return true
        return meta.artists.any { !hasRealArtistId(it.id) }
    }

    suspend fun resolveCompleteMetadata(
        meta: MediaMetadata,
        preloadedNextItems: List<SongItem>? = null,
    ): MediaMetadata {
        if (meta.id.isBlank()) return meta
        resolvedCache.get(meta.id)?.let { cached ->
            if (!needsEnrichment(cached)) return cached
        }
        inFlight[meta.id]?.let { existing ->
            return existing.await()
        }

        val deferred = CompletableDeferred<MediaMetadata>()
        val raced = inFlight.putIfAbsent(meta.id, deferred)
        if (raced != null) {
            return raced.await()
        }

        val result = try {
            withContext(Dispatchers.IO) {
                var current = meta

                // 1. Check YouTube Music /next endpoint for the playing videoId
                val nextItems = preloadedNextItems
                    ?: YouTube.next(WatchEndpoint(videoId = meta.id)).getOrNull()?.items.orEmpty()
                val nextMatch = nextItems.firstOrNull { it.id == meta.id }
                    ?: nextItems.firstOrNull { isSimilarTitle(it.title, meta.title) }
                if (nextMatch != null) {
                    current = mergeFromSongItem(current, nextMatch)
                }

                // 2. If still missing album or any real artist ID, search YouTube Music directly for the official song
                if (needsEnrichment(current) && current.title.isNotBlank()) {
                    val cleanTitle = cleanQueryTitle(current.title)
                    val firstArtist = current.artists.firstOrNull()?.name.orEmpty()
                    val query = listOf(cleanTitle, firstArtist)
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    if (query.isNotBlank()) {
                        val searchItems = YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                            .getOrNull()?.items
                            ?.filterIsInstance<SongItem>()
                            .orEmpty()
                        val bestSong = searchItems.firstOrNull { it.id == current.id }
                            ?: searchItems.firstOrNull { candidate ->
                                isSimilarTitle(candidate.title, current.title) &&
                                    (firstArtist.isBlank() || candidate.artists.any {
                                        it.name.contains(firstArtist, ignoreCase = true) ||
                                            firstArtist.contains(it.name, ignoreCase = true)
                                    })
                            }
                            ?: searchItems.firstOrNull { isSimilarTitle(it.title, current.title) }
                        if (bestSong != null) {
                            current = mergeFromSongItem(current, bestSong)
                        }
                    }
                }

                // 3. Resolve any remaining artist with missing/synthetic ID via FILTER_ARTIST
                if (current.artists.any { !hasRealArtistId(it.id) && it.name.isNotBlank() }) {
                    val updatedArtists = current.artists.map { artist ->
                        if (hasRealArtistId(artist.id) || artist.name.isBlank()) {
                            artist
                        } else {
                            val resolvedArtist = resolveArtistIdByName(artist.name)
                            if (resolvedArtist != null) artist.copy(id = resolvedArtist) else artist
                        }
                    }
                    current = current.copy(artists = updatedArtists)
                }

                resolvedCache.put(meta.id, current)
                current
            }
        } catch (_: Throwable) {
            meta
        } finally {
            inFlight.remove(meta.id, deferred)
        }
        deferred.complete(result)
        return result
    }

    private suspend fun resolveArtistIdByName(artistName: String): String? {
        val cleaned = artistName.trim()
        if (cleaned.isBlank()) return null
        val results = YouTube.search(cleaned, YouTube.SearchFilter.FILTER_ARTIST)
            .getOrNull()?.items
            ?.filterIsInstance<ArtistItem>()
            .orEmpty()
        val exact = results.firstOrNull {
            it.title.equals(cleaned, ignoreCase = true) && hasRealArtistId(it.id)
        }
        if (exact != null) return exact.id
        return results.firstOrNull { hasRealArtistId(it.id) }?.id
    }

    private fun mergeFromSongItem(base: MediaMetadata, song: SongItem): MediaMetadata {
        val songArtists = song.artists.filter { it.name.isNotBlank() }
        val mergedArtists = when {
            base.artists.isEmpty() -> songArtists.map {
                MediaMetadata.Artist(id = it.id?.takeIf { id -> id.isNotBlank() }, name = it.name)
            }
            else -> {
                val matchedBase = base.artists.map { baseArtist ->
                    if (hasRealArtistId(baseArtist.id)) {
                        baseArtist
                    } else {
                        val match = songArtists.firstOrNull {
                            it.name.equals(baseArtist.name, ignoreCase = true) ||
                                it.name.contains(baseArtist.name, ignoreCase = true) ||
                                baseArtist.name.contains(it.name, ignoreCase = true)
                        }
                        if (match != null && hasRealArtistId(match.id)) {
                            baseArtist.copy(id = match.id)
                        } else {
                            baseArtist
                        }
                    }
                }
                val extraFromSong = songArtists.filter { sa ->
                    hasRealArtistId(sa.id) && matchedBase.none {
                        it.name.equals(sa.name, ignoreCase = true)
                    }
                }.map { MediaMetadata.Artist(id = it.id, name = it.name) }
                if (matchedBase.any { hasRealArtistId(it.id) }) {
                    matchedBase + extraFromSong
                } else if (songArtists.any { hasRealArtistId(it.id) }) {
                    songArtists.map {
                        MediaMetadata.Artist(id = it.id?.takeIf { id -> id.isNotBlank() }, name = it.name)
                    }
                } else {
                    matchedBase
                }
            }
        }

        val mergedAlbum = if (hasRealAlbumId(base.album?.id)) {
            base.album
        } else {
            song.album?.takeIf { hasRealAlbumId(it.id) }?.let {
                MediaMetadata.Album(id = it.id, title = it.name)
            } ?: base.album
        }

        return base.copy(
            artists = mergedArtists,
            album = mergedAlbum,
        )
    }

    private fun cleanQueryTitle(raw: String): String =
        raw.replace(Regex("\\s*[(\\[](?:Official|Music|Lyric|Audio|Visualizer|Video|HD|4K)[^)\\]]*[)\\]]", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*\\|\\s*.*$"), "")
            .trim()
            .ifBlank { raw }

    private fun isSimilarTitle(a: String, b: String): Boolean {
        val na = cleanQueryTitle(a).lowercase()
        val nb = cleanQueryTitle(b).lowercase()
        if (na.isBlank() || nb.isBlank()) return false
        return na == nb || na.contains(nb) || nb.contains(na)
    }

    fun navigateToAlbum(
        navController: NavController,
        bottomSheetState: BottomSheetState,
        mediaMetadata: MediaMetadata,
        coroutineScope: CoroutineScope,
        onBeforeNavigate: () -> Unit = {},
    ) {
        val directAlbumId = mediaMetadata.album?.id?.takeIf { hasRealAlbumId(it) }
        if (directAlbumId != null) {
            onBeforeNavigate()
            coroutineScope.launch {
                bottomSheetState.collapseForNavigation()
                delay(90L)
                navController.navigate("album/$directAlbumId")
            }
            return
        }

        coroutineScope.launch {
            val resolved = resolveCompleteMetadata(mediaMetadata)
            val resolvedAlbumId = resolved.album?.id?.takeIf { hasRealAlbumId(it) }
            onBeforeNavigate()
            bottomSheetState.collapseForNavigation()
            delay(90L)
            if (resolvedAlbumId != null) {
                navController.navigate("album/$resolvedAlbumId")
            } else {
                val query = Uri.encode(cleanQueryTitle(mediaMetadata.title))
                navController.navigate("search/$query")
            }
        }
    }

    fun navigateToArtist(
        navController: NavController,
        bottomSheetState: BottomSheetState,
        artistName: String,
        artistId: String?,
        mediaMetadata: MediaMetadata,
        coroutineScope: CoroutineScope,
        onBeforeNavigate: () -> Unit = {},
    ) {
        val directId = artistId?.takeIf { hasRealArtistId(it) }
        if (directId != null) {
            onBeforeNavigate()
            coroutineScope.launch {
                bottomSheetState.collapseForNavigation()
                delay(90L)
                navController.navigate("artist/$directId")
            }
            return
        }

        coroutineScope.launch {
            val resolved = resolveCompleteMetadata(mediaMetadata)
            val matchedId = resolved.artists.firstOrNull {
                hasRealArtistId(it.id) && (
                    artistName.isBlank() ||
                        it.name.equals(artistName, ignoreCase = true) ||
                        it.name.contains(artistName, ignoreCase = true) ||
                        artistName.contains(it.name, ignoreCase = true)
                    )
            }?.id ?: resolved.artists.firstOrNull { hasRealArtistId(it.id) }?.id
            ?: withContext(Dispatchers.IO) { resolveArtistIdByName(artistName) }

            onBeforeNavigate()
            bottomSheetState.collapseForNavigation()
            delay(90L)
            if (matchedId != null) {
                navController.navigate("artist/$matchedId")
            } else if (artistName.isNotBlank()) {
                navController.navigate("search/${Uri.encode(artistName)}")
            }
        }
    }
}

