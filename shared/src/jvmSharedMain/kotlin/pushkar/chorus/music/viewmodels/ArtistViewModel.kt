package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.ArtistPage
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.extensions.filterExplicit
import pushkar.chorus.music.extensions.filterExplicitAlbums
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pushkar.chorus.music.extensions.filterVideoSongs as filterVideoSongsLocal
import pushkar.chorus.music.utils.ArtistVideoLookup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

open class ArtistViewModel(
    private val dataStore: DataStore<Preferences>,
    database: CommonDao,
    savedStateHandle: SavedStateHandle,
    private val artistVideoLookup: ArtistVideoLookup,
) : ViewModel() {
    val artistId = savedStateHandle.get<String>("artistId")!!
    var artistPage by mutableStateOf<ArtistPage?>(null)

    private val _artistVideoUrl = MutableStateFlow<String?>(null)
    val artistVideoUrl: StateFlow<String?> = _artistVideoUrl

    private val _artistVideoSong = MutableStateFlow<com.music.innertube.models.SongItem?>(null)
    val artistVideoSong: StateFlow<com.music.innertube.models.SongItem?> = _artistVideoSong

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    val libraryArtist = database.artist(artistId)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)
    val librarySongs = dataStore.data
        .map { (it[HideExplicitKey] ?: false) to (it[HideVideoSongsKey] ?: false) }
        .distinctUntilChanged()
        .flatMapLatest { (hideExplicit, hideVideoSongs) ->
            database.artistSongsPreview(artistId).map { it.filterExplicit(hideExplicit).filterVideoSongsLocal(hideVideoSongs) }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val libraryAlbums = dataStore.data
        .map { it[HideExplicitKey] ?: false }
        .distinctUntilChanged()
        .flatMapLatest { hideExplicit ->
            database.artistAlbumsPreview(artistId).map { it.filterExplicitAlbums(hideExplicit) }
        }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {

        viewModelScope.launch {
            dataStore.data
                .map {
                    Triple(
                        it[HideExplicitKey] ?: false,
                        it[HideVideoSongsKey] ?: false,
                        it[HideYoutubeShortsKey] ?: false
                    )
                }
                .distinctUntilChanged()
                .collect { (hideExplicit, hideVideoSongs, hideYoutubeShorts) ->
                    pushkar.chorus.music.ui.utils.PageCache.getCachedArtistPage(artistId)?.let { cached ->
                        artistPage = applyArtistFilters(cached, hideExplicit, hideVideoSongs, hideYoutubeShorts)
                    }
                    fetchArtistsFromYTM()
                }
        }
    }

    fun refresh() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                loadArtistsFromYTM()
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun fetchArtistsFromYTM() {
        viewModelScope.launch {
            loadArtistsFromYTM()
        }
    }

    private fun applyArtistFilters(
        page: ArtistPage,
        hideExplicit: Boolean,
        hideVideoSongs: Boolean,
        hideYoutubeShorts: Boolean,
    ): ArtistPage {
        val filteredSections = page.sections
            .map { section ->
                section.copy(
                    items = section.items
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                )
            }
            .filter { section -> section.items.isNotEmpty() }
        return page.copy(sections = filteredSections)
    }

    private suspend fun loadArtistsFromYTM() {
        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = dataStore.get(HideYoutubeShortsKey, false)
        YouTube.artist(artistId)
            .onSuccess { page ->
                artistPage = applyArtistFilters(page, hideExplicit, hideVideoSongs, hideYoutubeShorts)
                pushkar.chorus.music.ui.utils.PageCache.putCachedArtistPage(artistId, page)

                val topSongsSection = page.sections.find { it.items.firstOrNull() is com.music.innertube.models.SongItem }
                topSongsSection?.items?.forEach { item ->
                    if (item is com.music.innertube.models.SongItem) {
                        val animationUrl = artistVideoLookup.animationUrl(
                            song = item.title,
                            artist = page.artist.title
                        )
                        if (animationUrl != null) {
                            _artistVideoUrl.value = animationUrl
                            _artistVideoSong.value = item
                            return@forEach
                        }
                    }
                }
            }.onFailure {
                reportException(it)
            }
    }
}
