package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.SimpleCache
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.di.DownloadCache
import pushkar.chorus.music.di.PlayerCache
import pushkar.chorus.music.extensions.filterExplicit
import pushkar.chorus.music.extensions.filterVideoSongs
import pushkar.chorus.music.playback.CacheChangeBus
import pushkar.chorus.music.playback.CacheQualityStore
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject

@OptIn(FlowPreview::class)
@HiltViewModel
class CachePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
    @DownloadCache private val downloadCache: SimpleCache,
    private val cacheChangeBus: CacheChangeBus,
    private val cacheQualityStore: CacheQualityStore,
) : ViewModel() {

    private val _cachedSongs = MutableStateFlow<List<Song>>(emptyList())
    val cachedSongs: StateFlow<List<Song>> = _cachedSongs
    private val prewarmedThumbnails: MutableSet<String> = ConcurrentHashMap.newKeySet()

    init {
        refresh()
        viewModelScope.launch(Dispatchers.IO) {
            cacheChangeBus.events
                .debounce(250L)
                .collect {
                    refreshInternal()
                }
        }
    }

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshInternal()
        }
    }

    private suspend fun refreshInternal() {
        val imageLoader = SingletonImageLoader.get(context)
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)

        val cachedIds = runCatching { playerCache.keys.toSet() }.getOrDefault(emptySet())
        val downloadedIds = runCatching { downloadCache.keys.toSet() }.getOrDefault(emptySet())
        val pureCacheIds = cachedIds.subtract(downloadedIds)

        val songs = if (pureCacheIds.isNotEmpty()) {
            database.getSongsByIds(pureCacheIds.toList())
        } else {
            emptyList()
        }

        val lastTouchById = HashMap<String, Long>(pureCacheIds.size)
        val completeSongs = songs.filter { song ->
            val id = song.song.id
            val contentLength = song.format?.contentLength
            val complete = if (contentLength != null && contentLength > 0L) {
                playerCache.isCached(id, 0, contentLength) ||
                    playerCache.getCachedBytes(id, 0, contentLength) >= (contentLength * 0.85).toLong()
            } else {
                playerCache.getCachedBytes(id, 0, Long.MAX_VALUE) >= 256 * 1024L
            }
            if (complete) {
                lastTouchById[id] = runCatching {
                    playerCache.getCachedSpans(id).maxOfOrNull { it.lastTouchTimestamp } ?: 0L
                }.getOrDefault(0L)
            }
            complete
        }

        completeSongs.forEach { song ->
            val url = song.thumbnailUrl
            if (!url.isNullOrBlank() && prewarmedThumbnails.add(song.id)) {
                imageLoader.enqueue(
                    ImageRequest.Builder(context)
                        .data(url)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .build(),
                )
            }
        }

        _cachedSongs.value = completeSongs
            .sortedByDescending { lastTouchById[it.song.id] ?: 0L }
            .filterExplicit(hideExplicit)
            .filterVideoSongs(hideVideoSongs)
    }

    fun removeSongFromCache(songId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val _ = runCatching { playerCache.removeResource(songId) }
            cacheQualityStore.remove(songId)
            cacheChangeBus.notifyChanged()
        }
    }
}
