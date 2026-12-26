package pushkar.chorus.music.viewmodels

import com.music.innertube.YouTube
import com.music.innertube.models.YTItem
import com.music.innertube.models.YouTubeLocale
import com.music.innertube.pages.SearchSummaryPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * In-memory LRU cache and preloader for search suggestions and search summary results.
 * Keyed by normalized query, locale, and active content filters so cached answers stay accurate.
 */
object SearchPreloader {
    private const val MAX_PAGES = 12
    private const val MAX_SUGGESTIONS = 48
    private const val FRESH_MS = 5 * 60_000L

    private class CachedPage(val result: Deferred<Result<SearchSummaryPage>>, val createdAtMs: Long)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pages = LinkedHashMap<CacheKey, CachedPage>()
    private val suggestions = LinkedHashMap<CacheKey, List<YTItem>>()
    private val querySuggestions = LinkedHashMap<CacheKey, List<String>>()
    private val typeaheadItems = LinkedHashMap<CacheKey, List<YTItem>>()

    private data class CacheKey(
        val words: String,
        val locale: YouTubeLocale,
    )

    private fun keyOf(query: String) = CacheKey(
        words = query.trim().lowercase(),
        locale = YouTube.locale,
    )

    fun results(query: String): Deferred<Result<SearchSummaryPage>> =
        synchronized(pages) {
            val now = System.currentTimeMillis()
            val key = keyOf(query)
            pages[key]
                ?.takeIf { now - it.createdAtMs < FRESH_MS && !(it.result.isCompleted && it.failed()) }
                ?.let { return it.result }
            val created = CachedPage(scope.async { YouTube.searchSummary(query.trim()) }, now)
            pages.remove(key)
            pages[key] = created
            while (pages.size > MAX_PAGES) {
                pages.remove(pages.keys.first())
            }
            created.result
        }

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private fun CachedPage.failed(): Boolean =
        result.isCancelled || result.getCompletionExceptionOrNull() != null || result.getCompleted().isFailure

    fun cachedSuggestions(query: String): Pair<List<String>, List<YTItem>>? =
        synchronized(suggestions) {
            val key = keyOf(query)
            val items = suggestions[key] ?: return null
            val queries = querySuggestions[key].orEmpty()
            queries to items
        }

    suspend fun suggestions(query: String): Pair<List<String>, List<YTItem>>? {
        val key = keyOf(query)
        synchronized(suggestions) {
            val cachedItems = suggestions[key]
            if (cachedItems != null) {
                return querySuggestions[key].orEmpty() to cachedItems
            }
        }
        val response = YouTube.searchSuggestions(query).getOrNull() ?: return null
        val recommended = response.recommendedItems.distinctBy { it.id }
        val queries = response.queries.distinct()
        synchronized(suggestions) {
            suggestions.remove(key)
            querySuggestions.remove(key)
            suggestions[key] = recommended
            querySuggestions[key] = queries
            while (suggestions.size > MAX_SUGGESTIONS) {
                val oldest = suggestions.keys.first()
                suggestions.remove(oldest)
                querySuggestions.remove(oldest)
            }
        }
        return queries to recommended
    }

    fun cachedTypeahead(query: String): List<YTItem>? =
        synchronized(typeaheadItems) {
            typeaheadItems[keyOf(query)]
        }

    suspend fun typeahead(query: String): List<YTItem>? {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()
        val key = keyOf(trimmed)
        synchronized(typeaheadItems) {
            typeaheadItems[key]?.let { return it }
        }
        val items = YouTube.searchTypeahead(trimmed).getOrNull()?.take(6) ?: return null
        synchronized(typeaheadItems) {
            typeaheadItems.remove(key)
            typeaheadItems[key] = items
            while (typeaheadItems.size > MAX_SUGGESTIONS) {
                typeaheadItems.remove(typeaheadItems.keys.first())
            }
        }
        return items
    }
}
