package pushkar.chorus.music.ChorusCues

import androidx.media3.common.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

object ChorusCuesSession {
    data class QueueSnapshot(
        val items: List<MediaItem>,
        val index: Int,
        val positionMs: Long,
    )

    private val _state = MutableStateFlow(ChorusCuesFeedState())
    val state: StateFlow<ChorusCuesFeedState> = _state.asStateFlow()

    val expandPlayerRequest = MutableStateFlow(false)

    val discoveryRestoring = MutableStateFlow(false)

    @Volatile
    var discoveryTrackIds: Set<String> = emptySet()
        private set

    fun markRestoringFromDiscovery() {
        discoveryRestoring.value = true
    }

    fun finishRestoringFromDiscovery() {
        discoveryRestoring.value = false
    }

    @Volatile
    var excludedDiscoveryIds: Set<String> = emptySet()
        private set

    @Volatile
    var excludedDiscoveryArtworkKeys: Set<String> = emptySet()
        private set

    fun requestOpenPlayer() {
        expandPlayerRequest.value = true
    }

    fun consumeExpandPlayerRequest() {
        expandPlayerRequest.value = false
    }

    fun startDiscovery(
        header: String,
        excludedIds: Set<String>,
        excludedArtworkKeys: Set<String>,
        initialItems: List<ChorusCuesItem> = emptyList(),
    ) {
        requestCounter.incrementAndGet()
        seenIds.clear()
        seenKeys.clear()
        excludedDiscoveryIds = excludedIds
        excludedDiscoveryArtworkKeys = excludedArtworkKeys
        discoveryRestoring.value = false
        discoveryTrackIds = initialItems.map { it.songId }.toSet()
        val distinctInitial = initialItems.distinctBy { it.songId }
        distinctInitial.forEach {
            seenIds.add(it.songId)
            seenKeys.add(ChorusCuesRanking.trackKey(it))
        }
        _state.update {
            it.copy(
                mode = ChorusCuesMode.DISCOVERY,
                discoveryHeader = header,
                items = distinctInitial,
                selectedIndex = 0,
                isInitialLoading = distinctInitial.isEmpty(),
                isLoadingMore = false,
            )
        }
    }

    fun startFromCurrentTrack() {
        requestCounter.incrementAndGet()
        seenIds.clear()
        seenKeys.clear()
        excludedDiscoveryIds = emptySet()
        excludedDiscoveryArtworkKeys = emptySet()
        _state.update {
            it.copy(
                mode = ChorusCuesMode.NOW_PLAYING,
                items = emptyList(),
                selectedIndex = 0,
                isInitialLoading = true,
                isLoadingMore = false,
            )
        }
    }

    fun resetForNewSeed() {
        startFromCurrentTrack()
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

    fun setPlaybackStatus(status: ChorusCuesPlaybackStatus) {
        _state.update { it.copy(playbackStatus = status) }
    }

    fun appendCandidates(
        candidates: List<ChorusCuesItem>,
        likedArtists: Set<String> = emptySet(),
        isOffline: Boolean = false,
    ): List<ChorusCuesItem> {
        val officialOnly = candidates.filter { ChorusCuesRanking.isAllowedCandidate(it) }
        val filtered = if (_state.value.mode == ChorusCuesMode.DISCOVERY) {
            officialOnly.filter { item ->
                val artKey = pushkar.chorus.music.home.HomeAlgorithm.normalizeArtworkKey(item.song.thumbnail)
                item.songId !in excludedDiscoveryIds &&
                    (artKey == null || artKey !in excludedDiscoveryArtworkKeys)
            }
        } else {
            officialOnly
        }
        val tail = _state.value.items.takeLast(2).map { it.primaryArtistKey }
        val ranked = ChorusCuesRanking.rankAndSpace(
            candidates = filtered,
            seenIds = seenIds,
            seenKeys = seenKeys,
            feedTailArtists = tail,
            likedArtists = likedArtists,
            lessLikeArtists = lessLikeArtists,
        )
        if (ranked.isEmpty()) return emptyList()
        ranked.forEach {
            seenIds.add(it.songId)
            seenKeys.add(ChorusCuesRanking.trackKey(it))
        }
        if (_state.value.mode == ChorusCuesMode.DISCOVERY) {
            discoveryTrackIds = discoveryTrackIds + ranked.map { it.songId }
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
        _state.value = ChorusCuesFeedState(canRestorePreviousQueue = previousQueueSnapshot != null)
    }
}
