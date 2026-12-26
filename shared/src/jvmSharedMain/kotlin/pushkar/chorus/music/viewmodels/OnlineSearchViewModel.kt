package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.SearchSummaryPage
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.models.ItemsPage
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.net.URLDecoder

open class OnlineSearchViewModel(
    private val dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {
    val query = runCatching {
        val raw = savedStateHandle.get<String>("query").orEmpty()
        URLDecoder.decode(raw, "UTF-8").trim()
    }.getOrDefault(savedStateHandle.get<String>("query").orEmpty().trim())
    val filter = MutableStateFlow<YouTube.SearchFilter?>(null)
    var summaryPage by mutableStateOf<SearchSummaryPage?>(null)
    val viewStateMap = mutableStateMapOf<String, ItemsPage?>()

    private fun applySummaryFilters(
        raw: SearchSummaryPage,
        hideExplicit: Boolean,
        hideVideoSongs: Boolean,
        hideYoutubeShorts: Boolean,
    ): SearchSummaryPage {
        val filtered = raw
            .filterExplicit(hideExplicit)
            .filterVideoSongs(hideVideoSongs)
            .filterYoutubeShorts(hideYoutubeShorts)
        return filtered.copy(
            summaries = filtered.summaries.mapNotNull { summary ->
                val valid = summary.items.filter { item ->
                    item.id.isNotBlank() && item.title.isNotBlank()
                }
                if (valid.isEmpty()) null
                else summary.copy(items = rankByRelevance(valid, query))
            }
        )
    }

    private fun applyItemsFilters(
        raw: ItemsPage,
        filterValue: String,
        hideExplicit: Boolean,
        hideVideoSongs: Boolean,
        hideYoutubeShorts: Boolean,
    ): ItemsPage {
        val validItems = raw.items
            .filter { item -> item.id.isNotBlank() && item.title.isNotBlank() }
            .distinctBy { it.id }
            .filterExplicit(hideExplicit)
            .let { items ->
                if (filterValue == YouTube.SearchFilter.FILTER_VIDEO.value) items
                else items.filterVideoSongs(hideVideoSongs)
            }
            .filterYoutubeShorts(hideYoutubeShorts)
            .let { rankByRelevance(it, query) }
        return ItemsPage(validItems, raw.continuation)
    }

    init {
        viewModelScope.launch {
            filter.collect { filter ->
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = dataStore.get(HideYoutubeShortsKey, false)
                if (filter == null) {
                    val cachedSummary = pushkar.chorus.music.ui.utils.PageCache.getCachedSearchSummary(query)
                    if (cachedSummary != null) {
                        summaryPage = applySummaryFilters(cachedSummary, hideExplicit, hideVideoSongs, hideYoutubeShorts)
                        launch(kotlinx.coroutines.Dispatchers.IO) {
                            pushkar.chorus.music.ui.utils.PageCache.prewarmSearchResults(
                                summaryPage?.summaries?.flatMap { s -> s.items }.orEmpty()
                            )
                        }
                    } else {
                        SearchPreloader
                            .results(query)
                            .await()
                            .onSuccess { raw ->
                                pushkar.chorus.music.ui.utils.PageCache.putCachedSearchSummary(query, raw)
                                val cleaned = applySummaryFilters(raw, hideExplicit, hideVideoSongs, hideYoutubeShorts)
                                summaryPage = cleaned
                                launch(kotlinx.coroutines.Dispatchers.IO) {
                                    pushkar.chorus.music.ui.utils.PageCache.prewarmSearchResults(
                                        cleaned.summaries.flatMap { s -> s.items }
                                    )
                                }
                            }.onFailure {
                                reportException(it)
                            }
                    }
                } else {
                    val cachedItems = pushkar.chorus.music.ui.utils.PageCache.getCachedSearchItems(query, filter.value)
                    if (cachedItems != null) {
                        viewStateMap[filter.value] = applyItemsFilters(
                            cachedItems,
                            filter.value,
                            hideExplicit,
                            hideVideoSongs,
                            hideYoutubeShorts,
                        )
                        return@collect
                    }
                    if (viewStateMap[filter.value] == null) {
                        YouTube
                            .search(query, filter)
                            .onSuccess { result ->
                                val rawPage = ItemsPage(result.items, result.continuation)
                                pushkar.chorus.music.ui.utils.PageCache.putCachedSearchItems(query, filter.value, rawPage)
                                val filteredPage = applyItemsFilters(
                                    rawPage,
                                    filter.value,
                                    hideExplicit,
                                    hideVideoSongs,
                                    hideYoutubeShorts,
                                )
                                viewStateMap[filter.value] = filteredPage
                                launch(kotlinx.coroutines.Dispatchers.IO) {
                                    pushkar.chorus.music.ui.utils.PageCache.prewarmSearchResults(filteredPage.items)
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
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
                val hideYoutubeShorts = dataStore.get(HideYoutubeShortsKey, false)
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

    private fun rankByRelevance(items: List<YTItem>, rawQuery: String): List<YTItem> {
        val normQuery = normalizeForMatch(rawQuery)
        if (normQuery.isBlank() || items.size <= 1) return items
        val tokens = normQuery.split(' ').filter { it.isNotBlank() }
        return items
            .mapIndexed { index, item ->
                IndexedValue(index, item) to relevanceScore(item, normQuery, tokens)
            }
            .sortedWith(compareByDescending<Pair<IndexedValue<YTItem>, Int>> { it.second }.thenBy { it.first.index })
            .map { it.first.value }
    }

    private fun relevanceScore(item: YTItem, normQuery: String, tokens: List<String>): Int {
        val normTitle = normalizeForMatch(item.title)
        val secondaryText = when (item) {
            is SongItem -> buildString {
                append(item.artists.joinToString(" ") { it.name })
                item.album?.name?.let {
                    append(' ')
                    append(it)
                }
            }
            is AlbumItem -> item.artists.orEmpty().joinToString(" ") { it.name }
            is ArtistItem -> ""
            is PlaylistItem -> item.author?.name.orEmpty()
        }
        val normSecondary = normalizeForMatch(secondaryText)
        val combined = "$normTitle $normSecondary".trim()

        var score = 0
        when {
            normTitle == normQuery -> score += 1000
            normTitle.startsWith(normQuery) -> score += 500
            normTitle.contains(normQuery) -> score += 250
        }
        if (normSecondary == normQuery) score += 400
        else if (normSecondary.contains(normQuery)) score += 150

        if (tokens.isNotEmpty()) {
            val matchedTokens = tokens.count { token -> combined.contains(token) }
            if (matchedTokens == tokens.size) {
                score += 350
            } else {
                score += matchedTokens * 80
            }
        }
        // Slightly prefer official audio tracks over music videos/covers on tied relevance.
        if (item is SongItem && !item.isVideoSong && score >= 250) {
            score += 45
        }
        return score
    }

    private fun normalizeForMatch(input: String): String =
        input.lowercase()
            .replace(Regex("[^\\p{L}\\p{Nd}\\s]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
