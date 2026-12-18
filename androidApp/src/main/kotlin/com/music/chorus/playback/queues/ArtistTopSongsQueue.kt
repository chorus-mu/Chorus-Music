package pushkar.chorus.music.playback.queues

import androidx.media3.common.MediaItem
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.MediaMetadata

/**
 * Plays an Artist's Top Songs in exact order first, then seamlessly continues
 * with YouTube's similar-genre recommendation radio once the Top Songs finish.
 */
class ArtistTopSongsQueue(
    private val title: String?,
    private val topSongs: List<MediaItem>,
    private val startIndex: Int = 0,
) : Queue {
    override val preloadItem: MediaMetadata? = topSongs.getOrNull(startIndex)?.metadata

    private val topSongIds = topSongs.mapTo(HashSet()) { it.mediaId }
    private var endpoint: WatchEndpoint? = topSongs.lastOrNull()?.mediaId?.let { lastId ->
        WatchEndpoint(videoId = lastId, playlistId = "RDAMVM$lastId")
    }
    private var continuation: String? = null
    private var recommendationSeeded = false

    override suspend fun getInitialStatus(): Queue.Status =
        Queue.Status(
            title = title,
            items = topSongs,
            mediaItemIndex = startIndex.coerceIn(0, (topSongs.size - 1).coerceAtLeast(0)),
        )

    override fun hasNextPage(): Boolean =
        (!recommendationSeeded && endpoint != null) || continuation != null

    override suspend fun nextPage(): List<MediaItem> = withContext(IO) {
        val currentEndpoint = endpoint ?: return@withContext emptyList()
        val nextResult = YouTube.next(currentEndpoint, continuation).getOrThrow()
        recommendationSeeded = true
        endpoint = nextResult.endpoint
        continuation = nextResult.continuation
        nextResult.items
            .map { it.toMediaItem() }
            .filter { it.mediaId !in topSongIds }
    }
}
