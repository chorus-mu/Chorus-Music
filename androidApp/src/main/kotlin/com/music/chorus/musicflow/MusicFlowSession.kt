package pushkar.chorus.music.musicflow

import androidx.media3.common.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/**
 * Process-scoped Music Flow session & coordinator.
 * Keeps the feed append-only so swiping backward replays exact history, debounces rapid
 * vertical swipes with monotonic request ids, and snapshots/restores the user's prior queue.
 */
object MusicFlowSession {
    data class QueueSnapshot(
        val items: List<MediaItem>,
        val index: Int,
        val positionMs: Long,
    )

    private val _state = MutableStateFlow(MusicFlowFeedState())
    val state: StateFlow<MusicFlowFeedState> = _state.asStateFlow()

    val expandPlayerRequest = MutableStateFlow(false)

    fun requestOpenPlayer() {
        expandPlayerRequest.value = true
    }

    fun resetForNewSeed() {
        requestCounter.incrementAndGet()
        seenIds.clear()
        seenKeys.clear()
        _state.update {
            it.copy(
                items = emptyList(),
                selectedIndex = 0,
                isInitialLoading = true,
                isLoadingMore = false,
            )
        }
    }

    private val seenIds = mutableSetOf<String>()
    private val seenKeys = mutableSetOf<String>()
    private val lessLikeArtists = mutableSetOf<String>()
    private val requestCounter = AtomicLong(0L)

    @Volatile
    var previousQueueSnapshot: QueueSnapshot? = null
        private set

    fun nextRequestId(): Long = requestCounter.incrementAndGet()
    fun isLatestRequest(id: Long): Boolean = id == requestCounter.get()

    fun setInitialLoading(loading: Boolean) {
        _state.update { it.copy(isInitialLoading = loading) }
    }

    fun setLoadingMore(loading: Boolean) {
        _state.update { it.copy(isLoadingMore = loading) }
    }

    fun setSelectedIndex(index: Int) {
        _state.update { it.copy(selectedIndex = index.coerceIn(0, (it.items.size - 1).coerceAtLeast(0))) }
    }

    fun setPlaybackStatus(status: MusicFlowPlaybackStatus) {
        _state.update { it.copy(playbackStatus = status) }
    }

    fun appendCandidates(
        candidates: List<MusicFlowItem>,
        likedArtists: Set<String> = emptySet(),
        isOffline: Boolean = false,
    ): List<MusicFlowItem> {
        val tail = _state.value.items.takeLast(2).map { it.primaryArtistKey }
        val ranked = MusicFlowRanking.rankAndSpace(
            candidates = candidates,
            seenIds = seenIds,
            seenKeys = seenKeys,
            feedTailArtists = tail,
            likedArtists = likedArtists,
            lessLikeArtists = lessLikeArtists,
        )
        if (ranked.isEmpty()) return emptyList()
        ranked.forEach {
            seenIds.add(it.songId)
            seenKeys.add(MusicFlowRanking.trackKey(it))
        }
        _state.update {
            it.copy(
                items = it.items + ranked,
                isInitialLoading = false,
                isLoadingMore = false,
                isOffline = isOffline,
                canRestorePreviousQueue = previousQueueSnapshot != null,
            )
        }
        return ranked
    }

    fun markLessLikeArtist(artistKey: String?) {
        if (artistKey.isNullOrBlank()) return
        lessLikeArtists.add(artistKey)
    }

    fun removeItem(songId: String) {
        _state.update { current ->
            val idx = current.items.indexOfFirst { it.songId == songId }
            if (idx < 0) return@update current
            val updated = current.items.filterNot { it.songId == songId }
            val nextIdx = current.selectedIndex.coerceIn(0, (updated.size - 1).coerceAtLeast(0))
            current.copy(items = updated, selectedIndex = nextIdx)
        }
    }

    fun saveQueueSnapshotIfNeeded(snapshot: QueueSnapshot) {
        if (previousQueueSnapshot == null && snapshot.items.isNotEmpty()) {
            previousQueueSnapshot = snapshot
            _state.update { it.copy(canRestorePreviousQueue = true) }
        }
    }

    fun consumeQueueSnapshot(): QueueSnapshot? {
        val snap = previousQueueSnapshot
        previousQueueSnapshot = null
        _state.update { it.copy(canRestorePreviousQueue = false) }
        return snap
    }

    fun reset() {
        seenIds.clear()
        seenKeys.clear()
        _state.value = MusicFlowFeedState(canRestorePreviousQueue = previousQueueSnapshot != null)
    }
}
