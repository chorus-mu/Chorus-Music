package pushkar.chorus.music.ChorusCues

import androidx.compose.runtime.Immutable
import com.music.innertube.models.SongItem

enum class ChorusCuesSource {
    NOW_PLAYING,
    HISTORY,
    LIKED,
    QUICK_PICKS,
    CATALOG,
    OFFLINE,
}

@Immutable
data class ChorusCuesItem(
    val song: SongItem,
    val source: ChorusCuesSource,
) {
    val songId: String get() = song.id
    val primaryArtistKey: String?
        get() = song.artists.firstOrNull()?.let { it.id ?: it.name.lowercase() }
}

enum class TakeoverBlock {
    CASTING,
    LISTEN_TOGETHER_GUEST,
}

sealed interface ChorusCuesPlaybackStatus {
    data object Idle : ChorusCuesPlaybackStatus
    data object Switching : ChorusCuesPlaybackStatus
    data object Synced : ChorusCuesPlaybackStatus
    data class Blocked(val reason: TakeoverBlock) : ChorusCuesPlaybackStatus
}

enum class ChorusCuesMode {
    DISCOVERY,
    NOW_PLAYING,
}

@Immutable
data class ChorusCuesFeedState(
    val mode: ChorusCuesMode = ChorusCuesMode.NOW_PLAYING,
    val discoveryHeader: String = "Fresh Cues",
    val items: List<ChorusCuesItem> = emptyList(),
    val selectedIndex: Int = 0,
    val isInitialLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = true,
    val isOffline: Boolean = false,
    val playbackStatus: ChorusCuesPlaybackStatus = ChorusCuesPlaybackStatus.Idle,
    val canRestorePreviousQueue: Boolean = false,
)
