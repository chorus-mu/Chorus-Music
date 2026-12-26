package pushkar.chorus.music.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.pages.ChartsPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ChartsViewModel : ViewModel() {
    private val _chartsPage = MutableStateFlow<ChartsPage?>(
        pushkar.chorus.music.ui.utils.PageCache.getCachedChartsPage()
    )
    val chartsPage = _chartsPage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error = _error.asStateFlow()

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing = _isRefreshing.asStateFlow()

    fun refresh() {
        if (_isRefreshing.value) return
        viewModelScope.launch {
            _isRefreshing.value = true
            try {
                _error.value = null
                YouTube.getChartsPage()
                    .onSuccess { page ->
                        _chartsPage.value = page
                        pushkar.chorus.music.ui.utils.PageCache.putCachedChartsPage(page)
                    }
                    .onFailure { e -> _error.value = "Failed to load charts: ${e.message}" }
            } finally {
                _isRefreshing.value = false
            }
        }
    }

    fun loadCharts() {
        viewModelScope.launch {
            if (_chartsPage.value == null) {
                _isLoading.value = true
            }
            _error.value = null

            YouTube.getChartsPage()
                .onSuccess { page ->
                    _chartsPage.value = page
                    pushkar.chorus.music.ui.utils.PageCache.putCachedChartsPage(page)
                }
                .onFailure { e ->
                    _error.value = "Failed to load charts: ${e.message}"
                }

            _isLoading.value = false
        }
    }

    fun loadMore() {
        viewModelScope.launch {
            _chartsPage.value?.continuation?.let { continuation ->
                _isLoading.value = true
                YouTube.getChartsPage(continuation)
                    .onSuccess { newPage ->
                        _chartsPage.value = _chartsPage.value?.copy(
                            sections = _chartsPage.value?.sections.orEmpty() + newPage.sections,
                            continuation = newPage.continuation
                        )
                    }
                    .onFailure { e ->
                        _error.value = "Failed to load more: ${e.message}"
                    }
                _isLoading.value = false
            }
        }
    }
}
