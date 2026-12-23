package pushkar.chorus.music.musicflow

import androidx.compose.runtime.Immutable
import com.music.innertube.models.SongItem

enum class MusicFlowSource {
    NOW_PLAYING,
    HISTORY,
    LIKED,
    QUICK_PICKS,
    CATALOG,
    OFFLINE,
}

@Immutable
data class MusicFlowItem(
    val song: SongItem,
    val source: MusicFlowSource,
) {
    val songId: String get() = song.id
    val primaryArtistKey: String?
        get() = song.artists.firstOrNull()?.let { it.id ?: it.name.lowercase() }
}

enum class TakeoverBlock {
    CASTING,
    LISTEN_TOGETHER_GUEST,
}

sealed interface MusicFlowPlaybackStatus {
    data object Idle : MusicFlowPlaybackStatus
    data object Switching : MusicFlowPlaybackStatus
    data object Synced : MusicFlowPlaybackStatus
    data class Blocked(val reason: TakeoverBlock) : MusicFlowPlaybackStatus
}

@Immutable
data class MusicFlowFeedState(
    val items: List<MusicFlowItem> = emptyList(),
    val selectedIndex: Int = 0,
    val isInitialLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val isOffline: Boolean = false,
    val playbackStatus: MusicFlowPlaybackStatus = MusicFlowPlaybackStatus.Idle,
    val canRestorePreviousQueue: Boolean = false,
)
