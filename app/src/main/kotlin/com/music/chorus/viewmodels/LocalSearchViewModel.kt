package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.LocalItem
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.utils.dataStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LocalSearchViewModel
@Inject
constructor(
    @ApplicationContext context: Context,
    database: MusicDatabase,
) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(LocalFilter.ALL)

    val result =
        combine(
            query,
            filter,
            context.dataStore.data.map { it[HideVideoSongsKey] ?: false }.distinctUntilChanged()
        ) { query, filter, hideVideoSongs ->
            Triple(query, filter, hideVideoSongs)
        }.flatMapLatest { (rawQuery, filter, hideVideoSongs) ->
            val q = rawQuery.trim()
            val previewLimit = if (q.isEmpty()) BROWSE_PREVIEW_SIZE else PREVIEW_SIZE
            when (filter) {
                LocalFilter.ALL ->
                    combine(
                        database.searchSongs(q, previewLimit),
                        database.searchAlbums(q, previewLimit),
                        database.searchArtists(q, previewLimit),
                        database.searchPlaylists(q, previewLimit),
                    ) { songs, albums, artists, playlists ->
                        val filteredSongs = if (hideVideoSongs) songs.filter { !it.song.isVideo } else songs
                        filteredSongs + albums + artists + playlists
                    }

                LocalFilter.SONG -> database.searchSongs(q).map { songs ->
                    if (hideVideoSongs) songs.filter { !it.song.isVideo } else songs
                }
                LocalFilter.ALBUM -> database.searchAlbums(q)
                LocalFilter.ARTIST -> database.searchArtists(q)
                LocalFilter.PLAYLIST -> database.searchPlaylists(q)
            }.map { list ->
                LocalSearchResult(
                    query = q,
                    filter = filter,
                    map =
                    list.groupBy {
                        when (it) {
                            is Song -> LocalFilter.SONG
                            is Album -> LocalFilter.ALBUM
                            is Artist -> LocalFilter.ARTIST
                            is Playlist -> LocalFilter.PLAYLIST
                        }
                    },
                )
            }
        }.stateIn(
            viewModelScope,
            SharingStarted.Lazily,
            LocalSearchResult("", filter.value, emptyMap())
        )

    companion object {
        const val PREVIEW_SIZE = 3
        const val BROWSE_PREVIEW_SIZE = 5
    }
}

enum class LocalFilter {
    ALL,
    SONG,
    ALBUM,
    ARTIST,
    PLAYLIST,
}

data class LocalSearchResult(
    val query: String,
    val filter: LocalFilter,
    val map: Map<LocalFilter, List<LocalItem>>,
)
