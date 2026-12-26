package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.pages.BrowseResult
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

open class YouTubeBrowseViewModel(
    private val dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    private val browseId = savedStateHandle.get<String>("browseId")!!
    private val params = savedStateHandle.get<String>("params")

    val result = MutableStateFlow<BrowseResult?>(
        pushkar.chorus.music.ui.utils.PageCache.getCachedBrowse(browseId, params)
    )

    init {
        viewModelScope.launch {
            val hideExplicit = dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
            val hideYoutubeShorts = dataStore.get(HideYoutubeShortsKey, false)
            YouTube
                .browse(browseId, params)
                .onSuccess { raw ->
                    val filtered = raw
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                        .filterYoutubeShorts(hideYoutubeShorts)
                    result.value = filtered
                    pushkar.chorus.music.ui.utils.PageCache.putCachedBrowse(browseId, params, filtered)
                }.onFailure {
                    reportException(it)
                }
        }
    }
}
