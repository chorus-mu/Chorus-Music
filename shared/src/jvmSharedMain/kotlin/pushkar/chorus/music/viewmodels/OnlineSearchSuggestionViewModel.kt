package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.utils.YouTubeUrlParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.utils.get

@OptIn(ExperimentalCoroutinesApi::class)
open class OnlineSearchSuggestionViewModel(
    private val dataStore: DataStore<Preferences>,
    private val database: CommonDao,
) : ViewModel() {
    val query = MutableStateFlow("")
    private val _viewState = MutableStateFlow(SearchSuggestionViewState())
    val viewState = _viewState.asStateFlow()

    @Volatile
    private var newest = ""
    private var requestSeq = 0
    private var displayedSeq = 0
    private var suggestItemsSeq = -1
    private val activeJobs = ArrayDeque<Job>()
    private var preloadJob: Job? = null
    private var typeaheadJob: Job? = null

    init {
        viewModelScope.launch {
            query
                .flatMapLatest { q ->
                    newest = q
                    if (q.isEmpty()) {
                        displayedSeq = ++requestSeq
                        preloadJob?.cancel()
                        typeaheadJob?.cancel()
                        database.searchHistory().map { history ->
                            SearchSuggestionViewState(history = history)
                        }
                    } else {
                        val parsedUrl = YouTubeUrlParser.parse(q)
                        if (parsedUrl != null) {
                            displayedSeq = ++requestSeq
                            preloadJob?.cancel()
                            typeaheadJob?.cancel()
                            val parsedItem = fetchParsedUrlItem(parsedUrl)
                            flowOf(
                                SearchSuggestionViewState(
                                    items = listOfNotNull(parsedItem),
                                    isFromLink = true,
                                )
                            )
                        } else {
                            requestSuggestions(q)
                            emptyFlow()
                        }
                    }
                }.collect {
                    _viewState.value = it
                }
        }
    }

    /**
     * Fetches suggestions in two parallel lanes:
     * 1. Fast query suggestions + inline media cards (keeps previous valid results while typing).
     * 2. Anonymous live typeahead search fallback when the suggestion endpoint returns no media cards.
     * Always keeps the user's current typed text ready as the first suggestion row.
     */
    private fun requestSuggestions(rawQuery: String) {
        val trimmed = rawQuery.trim()
        if (trimmed.isEmpty()) return
        val seq = ++requestSeq
        activeJobs.forEach { it.cancel() }
        activeJobs.clear()

        // Immediate typed-query row + cache hit before network
        val cached = SearchPreloader.cachedSuggestions(trimmed)
        if (cached != null) {
            if (cached.second.isNotEmpty()) suggestItemsSeq = seq
            viewModelScope.launch {
                applySuggestions(seq, trimmed, cached.first, cached.second)
            }
        } else {
            val current = _viewState.value
            val typedFirst = listOf(trimmed) + current.suggestions.filterNot { it.equals(trimmed, ignoreCase = true) }
            _viewState.value = current.copy(
                history = emptyList(),
                suggestions = typedFirst.take(8),
                isFromLink = false,
            )
        }

        activeJobs += viewModelScope.launch {
            delay(SUGGEST_DEBOUNCE_MS)
            if (newest.trim() != trimmed) return@launch
            val pair = SearchPreloader.suggestions(trimmed) ?: return@launch
            if (pair.second.isNotEmpty()) {
                suggestItemsSeq = seq
                typeaheadJob?.cancel()
            }
            applySuggestions(seq, trimmed, pair.first, pair.second)
            if (pair.second.isEmpty() && newest.trim() == trimmed) {
                launchTypeaheadFallback(seq, trimmed)
            }
        }

        typeaheadJob?.cancel()
        if (trimmed.length >= MIN_TYPEAHEAD_LENGTH && suggestItemsSeq < seq) {
            val cachedMedia = SearchPreloader.cachedTypeahead(trimmed)
            if (cachedMedia != null && cachedMedia.isNotEmpty()) {
                viewModelScope.launch {
                    if (suggestItemsSeq < seq) {
                        applySuggestions(seq, trimmed, _viewState.value.suggestions, cachedMedia)
                    }
                }
            } else {
                typeaheadJob = viewModelScope.launch {
                    delay(TYPEAHEAD_DEBOUNCE_MS)
                    if (newest.trim() != trimmed || suggestItemsSeq >= seq) return@launch
                    launchTypeaheadFallback(seq, trimmed)
                }
            }
        }

        preloadJob?.cancel()
        if (trimmed.length >= MIN_PRELOAD_LENGTH) {
            preloadJob = viewModelScope.launch {
                delay(PRELOAD_DELAY_MS)
                SearchPreloader.results(trimmed)
            }
        }
    }

    private suspend fun launchTypeaheadFallback(seq: Int, trimmed: String) {
        if (suggestItemsSeq >= seq) return
        val items = SearchPreloader.typeahead(trimmed) ?: return
        if (items.isEmpty() || seq < displayedSeq || suggestItemsSeq >= seq || newest.trim() != trimmed) return
        val currentQueries = _viewState.value.suggestions
        applySuggestions(seq, trimmed, currentQueries, items)
    }

    private suspend fun applySuggestions(
        seq: Int,
        forQuery: String,
        queries: List<String>,
        items: List<YTItem>,
    ) {
        if (seq < displayedSeq || newest.isEmpty() || forQuery != newest.trim()) return
        val keepExistingItems = items.isEmpty() && seq == displayedSeq && _viewState.value.items.isNotEmpty()
        displayedSeq = seq

        val hideExplicit = dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = dataStore.get(HideVideoSongsKey, false)
        val filteredItems = if (keepExistingItems) {
            _viewState.value.items
        } else {
            items
                .distinctBy { it.id }
                .filterExplicit(hideExplicit)
                .filterVideoSongs(hideVideoSongs)
        }

        val mergedQueries = buildList {
            if (forQuery.isNotBlank()) add(forQuery)
            queries.forEach { q ->
                if (q.isNotBlank() && none { it.equals(q, ignoreCase = true) }) {
                    add(q)
                }
            }
        }

        _viewState.value = SearchSuggestionViewState(
            history = emptyList(),
            suggestions = mergedQueries,
            items = filteredItems,
            isFromLink = false,
        )
    }

    private suspend fun fetchParsedUrlItem(parsedUrl: YouTubeUrlParser.ParsedUrl): YTItem? {
        return try {
            when (parsedUrl) {
                is YouTubeUrlParser.ParsedUrl.Video -> YouTube.queue(listOf(parsedUrl.id)).getOrNull()?.firstOrNull()
                is YouTubeUrlParser.ParsedUrl.Artist -> YouTube.artist(parsedUrl.id).getOrNull()?.artist
            }
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_ACTIVE_REQUESTS = 4
        const val SUGGEST_DEBOUNCE_MS = 140L
        const val TYPEAHEAD_DEBOUNCE_MS = 260L
        const val MIN_TYPEAHEAD_LENGTH = 2
        const val MIN_PRELOAD_LENGTH = 3
        const val PRELOAD_DELAY_MS = 350L
    }
}

data class SearchSuggestionViewState(
    val history: List<SearchHistory> = emptyList(),
    val suggestions: List<String> = emptyList(),
    val items: List<YTItem> = emptyList(),
    val isFromLink: Boolean = false,
)
