package pushkar.chorus.music.ui.utils

import android.content.Context
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import com.music.innertube.YouTube
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.utils.isLocalMediaId

fun prefetchArtwork(
    context: Context,
    urls: Iterable<String?>,
    forceRefresh: Boolean = false,
) {
    val imageLoader = SingletonImageLoader.get(context)
    val readPolicy = if (forceRefresh) CachePolicy.WRITE_ONLY else CachePolicy.ENABLED
    urls.asSequence()
        .filterNotNull()
        .filter { it.isNotBlank() }
        .distinct()
        .forEach { url ->
            imageLoader.enqueue(
                ImageRequest.Builder(context)
                    .data(url.resize(544, 544))
                    .memoryCachePolicy(readPolicy)
                    .diskCachePolicy(readPolicy)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .build()
            )
        }
}

suspend fun refreshPlaylistSongsMetadataAndArtwork(
    context: Context,
    database: MusicDatabase,
    playlistThumbnails: List<String?>,
    songs: List<Song>,
) = withContext(Dispatchers.IO) {
    prefetchArtwork(
        context = context,
        urls = playlistThumbnails + songs.map(Song::thumbnailUrl),
        forceRefresh = true,
    )

    val remoteSongs = songs.filter { !it.id.isLocalMediaId() }
    if (remoteSongs.isEmpty()) return@withContext

    remoteSongs.chunked(50).forEach { batch ->
        YouTube.queue(batch.map(Song::id)).onSuccess { fetchedItems ->
            val byId = fetchedItems.associateBy { it.id }
            val updates = batch.mapNotNull { song ->
                byId[song.id]?.let { newItem -> song to newItem }
            }
            if (updates.isNotEmpty()) {
                database.transaction {
                    updates.forEach { (song, newItem) ->
                        update(song, newItem.toMediaMetadata())
                    }
                }
                prefetchArtwork(
                    context = context,
                    urls = updates.map { (_, newItem) -> newItem.thumbnail },
                    forceRefresh = true,
                )
            }
        }
    }
}
