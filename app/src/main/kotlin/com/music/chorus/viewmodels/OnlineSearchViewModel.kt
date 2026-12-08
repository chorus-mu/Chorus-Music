package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.SearchSummaryPage
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.models.ItemsPage
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder
import javax.inject.Inject

@HiltViewModel
class OnlineSearchViewModel
@Inject
constructor(
    @ApplicationContext val context: Context,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query = runCatching {
        val raw = savedStateHandle.get<String>("query").orEmpty()
        URLDecoder.decode(raw, "UTF-8")
    }.getOrDefault(savedStateHandle.get<String>("query").orEmpty())
    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(
        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedSearchSummary(query)
    )
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()

    init {
        viewModelScope.launch {
            filter.collect { filter ->
                if (filter == null) {
                    if (summaryPage == null) {
                        YouTube
                            .searchSummary(query)
                            .onSuccess {
                                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
                                val filtered = it.filterExplicit(
                                    hideExplicit,
                                ).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts)
                                val cleaned = filtered.copy(
                                    summaries = filtered.summaries.mapNotNull { summary ->
                                        val valid = summary.items.filter { item ->
                                            item.id.isNotBlank() && item.title.isNotBlank()
                                        }
                                        if (valid.isEmpty()) null else summary.copy(items = valid)
                                    }
                                )
                                summaryPage = cleaned
                                pushkar.chorus.music.ui.utils.MediaMetadataResolver.putCachedSearchSummary(query, cleaned)
                                launch(kotlinx.coroutines.Dispatchers.IO) {
                                    pushkar.chorus.music.ui.utils.MediaMetadataResolver.prewarmSearchResults(
                                        cleaned.summaries.flatMap { s -> s.items }
                                    )
                                }
                            }.onFailure {
                                reportException(it)
                            }
                    } else {
                        launch(kotlinx.coroutines.Dispatchers.IO) {
                            pushkar.chorus.music.ui.utils.MediaMetadataResolver.prewarmSearchResults(
                                summaryPage?.summaries?.flatMap { s -> s.items }.orEmpty()
                            )
                        }
                    }
                } else {
                    if (viewStateMap[filter.value] == null) {
                        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedSearchItems(query, filter.value)?.let { cached ->
                            viewStateMap[filter.value] = cached
                            return@collect
                        }
                        YouTube
                            .search(query, filter)
                            .onSuccess { result ->
                                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
                                val validItems = result.items
                                    .filter { item -> item.id.isNotBlank() && item.title.isNotBlank() }
                                    .distinctBy { it.id }
                                    .filterExplicit(
                                        hideExplicit,
                                    )
                                    .let { items ->
                                        if (filter.value == YouTube.SearchFilter.FILTER_VIDEO.value) items
                                        else items.filterVideoSongs(hideVideoSongs)
                                    }
                                    .filterYoutubeShorts(hideYoutubeShorts)
                                val page = ItemsPage(validItems, result.continuation)
                                viewStateMap[filter.value] = page
                                pushkar.chorus.music.ui.utils.MediaMetadataResolver.putCachedSearchItems(query, filter.value, page)
                                launch(kotlinx.coroutines.Dispatchers.IO) {
                                    pushkar.chorus.music.ui.utils.MediaMetadataResolver.prewarmSearchResults(validItems)
                                }
                            }.onFailure {
                                reportException(it)
                            }
                    }
                }
            }
        }
    }

    fun loadMore() {
        val filter = filter.value?.value
        viewModelScope.launch {
            if (filter == null) return@launch
            val viewState = viewStateMap[filter] ?: return@launch
            val continuation = viewState.continuation
            if (continuation != null) {
                val searchResult =
                    YouTube.searchContinuation(continuation).getOrNull() ?: return@launch
                val hideExplicit = context.dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
                val newItems = searchResult.items
                    .filterExplicit(hideExplicit)
                    .let { items ->
                        if (filter == YouTube.SearchFilter.FILTER_VIDEO.value) items
                        else items.filterVideoSongs(hideVideoSongs)
                    }
                    .filterYoutubeShorts(hideYoutubeShorts)
                viewStateMap[filter] = ItemsPage(
                    (viewState.items + newItems).distinctBy { it.id },
                    searchResult.continuation
                )
            }
        }
    }
}
