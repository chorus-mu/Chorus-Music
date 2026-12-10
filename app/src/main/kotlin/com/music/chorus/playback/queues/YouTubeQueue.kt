package pushkar.chorus.music.playback.queues

import androidx.media3.common.MediaItem
import com.music.innertube.YouTube
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

class YouTubeQueue(
    private var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
) : Queue {
    private var continuation: String? = null
    private var retryCount = 0
    private val maxRetries = 3

    init {
        if (endpoint.playlistId == null && endpoint.videoId != null) {
            endpoint = WatchEndpoint(
                videoId = endpoint.videoId,
                playlistId = "RDAMVM${endpoint.videoId}",
                params = endpoint.params,
            )
        }
    }

    override suspend fun getInitialStatus(): Queue.Status {
        return withContext(IO) {
            var lastException: Throwable? = null

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    val radioPlaylistId = endpoint.videoId?.let { "RDAMVM$it" }
                    if (
                        nextResult.items.size <= 1 &&
                        nextResult.continuation == null &&
                        radioPlaylistId != null &&
                        endpoint.playlistId != radioPlaylistId
                    ) {
                        endpoint = WatchEndpoint(
                            videoId = endpoint.videoId,
                            playlistId = radioPlaylistId
                        )
                        continue
                    }
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext Queue.Status(
                        title = nextResult.title,
                        items = nextResult.items.map { it.toMediaItem() },
                        mediaItemIndex = nextResult.currentIndex ?: 0,
                    )
                } catch (e: Exception) {
                    lastException = e

                    val radioPlaylistId = endpoint.videoId?.let { "RDAMVM$it" }
                    if (attempt == 0 && radioPlaylistId != null && endpoint.playlistId != radioPlaylistId) {
                        endpoint = WatchEndpoint(
                            videoId = endpoint.videoId,
                            playlistId = radioPlaylistId
                        )
                    }
                }
            }
            throw lastException ?: Exception("Failed to get initial status")
        }
    }

    override fun hasNextPage(): Boolean = continuation != null

    override suspend fun nextPage(): List<MediaItem> {
        return withContext(IO) {
            var lastException: Throwable? = null

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext nextResult.items.map { it.toMediaItem() }
                } catch (e: Exception) {
                    lastException = e
                    retryCount++
                    if (retryCount >= maxRetries) {
                        continuation = null
                    }
                }
            }
            throw lastException ?: Exception("Failed to get next page")
        }
    }

    companion object {

        fun radio(song: MediaMetadata): YouTubeQueue {
            return YouTubeQueue(
                WatchEndpoint(videoId = song.id),
                song
            )
        }
    }
}
