package pushkar.chorus.music.ui.utils

import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.YTItem
import com.music.innertube.pages.AlbumPage
import com.music.innertube.pages.ArtistPage
import com.music.innertube.pages.ExplorePage
import com.music.innertube.pages.HomePage
import com.music.innertube.pages.PlaylistPage
import com.music.innertube.pages.SearchSummaryPage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.models.ItemsPage
import kotlin.jvm.Volatile

/**
 * In-memory cache of YouTube pages (album, artist, playlist, search, home, explore).
 * Moved unchanged from app's MediaMetadataResolver (ui/utils/MetadataNavigationHelper.kt)
 * so shared view models can use it; MediaMetadataResolver forwards to it.
 */
object PageCache {
    private val albumPageCache = lruMap<String, AlbumPage>(24)
    private val artistPageCache = lruMap<String, ArtistPage>(24)
    private val playlistPageCache = lruMap<String, PlaylistPage>(16)
    private val searchSummaryCache = lruMap<String, SearchSummaryPage>(24)
    private val searchItemsCache = lruMap<String, ItemsPage>(48)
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

    fun clearAll() {
        albumPageCache.clear()
        artistPageCache.clear()
        playlistPageCache.clear()
        searchSummaryCache.clear()
        searchItemsCache.clear()
        homePageCache = null
        explorePageCache = null
    }
}
