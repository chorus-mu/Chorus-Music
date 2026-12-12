package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.cache.SimpleCache
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.di.DownloadCache
import pushkar.chorus.music.di.PlayerCache
import pushkar.chorus.music.extensions.filterExplicit
import pushkar.chorus.music.extensions.filterVideoSongs
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import javax.inject.Inject

@HiltViewModel
class CachePlaylistViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @PlayerCache private val playerCache: SimpleCache,
    @DownloadCache private val downloadCache: SimpleCache
) : ViewModel() {

    private val _cachedSongs = MutableStateFlow<List<Song>>(emptyList())
    val cachedSongs: StateFlow<List<Song>> = _cachedSongs
    private val prewarmedThumbnails = mutableSetOf<String>()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val imageLoader = SingletonImageLoader.get(context)
            while (true) {
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val cachedIds = playerCache.keys.toSet()
                val downloadedIds = downloadCache.keys.toSet()
                val pureCacheIds = cachedIds.subtract(downloadedIds)

                val songs = if (pureCacheIds.isNotEmpty()) {
                    database.getSongsByIds(pureCacheIds.toList())
                } else {
                    emptyList()
                }

                val completeSongs = songs.filter { song ->
                    val contentLength = song.format?.contentLength
                    if (contentLength != null && contentLength > 0L) {
                        playerCache.isCached(song.song.id, 0, contentLength) ||
                            playerCache.getCachedBytes(song.song.id, 0, contentLength) >= (contentLength * 0.85).toLong()
                    } else {
                        playerCache.getCachedBytes(song.song.id, 0, Long.MAX_VALUE) >= 256 * 1024L
                    }
                }

                val now = LocalDateTime.now()
                val songsNeedingDate = completeSongs.filter { it.song.dateDownload == null }
                if (songsNeedingDate.isNotEmpty()) {
                    database.query {
                        songsNeedingDate.forEach {
                            update(it.song.copy(dateDownload = now))
                        }
                    }
                }

                val resolvedSongs = completeSongs.map { song ->
                    if (song.song.dateDownload == null) {
                        song.copy(song = song.song.copy(dateDownload = now))
                    } else {
                        song
                    }
                }

                resolvedSongs.forEach { song ->
                    val url = song.thumbnailUrl
                    if (!url.isNullOrBlank() && prewarmedThumbnails.add(song.id)) {
                        imageLoader.enqueue(
                            ImageRequest.Builder(context)
                                .data(url)
                                .memoryCachePolicy(CachePolicy.ENABLED)
                                .diskCachePolicy(CachePolicy.ENABLED)
                                .build()
                        )
                    }
                }

                _cachedSongs.value = resolvedSongs
                    .sortedByDescending { it.song.dateDownload }
                    .filterExplicit(hideExplicit)
                    .filterVideoSongs(hideVideoSongs)

                delay(1500)
            }
        }
    }

    fun removeSongFromCache(songId: String) {
        playerCache.removeResource(songId)
    }
}
