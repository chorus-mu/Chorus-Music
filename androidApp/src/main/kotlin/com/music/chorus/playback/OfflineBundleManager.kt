package pushkar.chorus.music.playback

import android.content.Context
import com.music.innertube.SharedHttpClient
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.lyrics.LyricsHelper
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.utils.ArtworkQualityInterceptor
import pushkar.chorus.music.utils.NetworkConnectivityObserver
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bundles high-res artwork (`filesDir/offline_art/<songId>.jpg`) and synced lyrics
 * (Room `LyricsEntity`) for every downloaded song so airplane-mode playback is 100% offline-complete.
 */
@Singleton
class OfflineBundleManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val lyricsHelper: LyricsHelper,
    private val networkConnectivity: NetworkConnectivityObserver,
    private val cacheChangeBus: CacheChangeBus,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val isHealing = AtomicBoolean(false)

    private val offlineArtDir: File = File(context.filesDir, OFFLINE_ART_DIR).apply { mkdirs() }

    private val artworkClient by lazy {
        SharedHttpClient.client.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    init {
        scope.launch {
            seedUrlIndex()
        }
    }

    companion object {
        private const val TAG = "OfflineBundleManager"
        private const val OFFLINE_ART_DIR = "offline_art"
        private const val LYRICS_TIMEOUT_MS = 15_000L
        private const val MIN_VALID_ART_BYTES = 512L

        private val urlToFile = ConcurrentHashMap<String, File>()

        fun sanitizeSongId(songId: String): String =
            songId.replace(Regex("[^A-Za-z0-9._-]"), "_")

        fun resolveOfflineArtworkFile(context: Context, songId: String): File? {
            if (songId.isBlank()) return null
            val file = File(File(context.filesDir, OFFLINE_ART_DIR), "${sanitizeSongId(songId)}.jpg")
            return file.takeIf { it.exists() && it.length() >= MIN_VALID_ART_BYTES }
        }

        fun resolveOfflineArtworkByUrl(url: String): File? {
            if (url.isBlank()) return null
            val mapped = urlToFile[url]
                ?: urlToFile[ArtworkQualityInterceptor.upgradeArtworkQuality(url)]
            return mapped?.takeIf { it.exists() && it.length() >= MIN_VALID_ART_BYTES }
        }

        private fun registerArtworkUrls(file: File, urls: Collection<String>) {
            urls.forEach { raw ->
                if (raw.isNotBlank()) {
                    urlToFile[raw] = file
                    val upgraded = ArtworkQualityInterceptor.upgradeArtworkQuality(raw)
                    if (upgraded.isNotBlank()) {
                        urlToFile[upgraded] = file
                    }
                    ArtworkQualityInterceptor.buildFallbackCandidates(raw, upgraded).forEach { candidate ->
                        urlToFile[candidate] = file
                    }
                }
            }
        }
    }

    fun resolveOfflineArtworkFile(songId: String): File? =
        resolveOfflineArtworkFile(context, songId)

    fun getOfflineArtworkBytes(): Long {
        if (!offlineArtDir.exists()) return 0L
        return offlineArtDir.listFiles()
            ?.filter { it.isFile && !it.name.endsWith(".tmp") }
            ?.sumOf { it.length() }
            ?: 0L
    }

    private suspend fun seedUrlIndex() {
        runCatching {
            val downloaded = database.downloadedSongsByNameAsc().first()
            downloaded.forEach { song ->
                val artFile = resolveOfflineArtworkFile(song.id)
                if (artFile != null) {
                    val urls = listOfNotNull(song.song.thumbnailUrl, song.album?.thumbnailUrl)
                    registerArtworkUrls(artFile, urls)
                }
            }
        }.onFailure {
            Timber.tag(TAG).w(it, "Failed seeding offline artwork URL index")
        }
    }

    suspend fun bundle(songId: String) = withContext(Dispatchers.IO) {
        val song = database.song(songId).firstOrNull() ?: return@withContext
        bundleArtwork(song)
        bundleLyrics(song)
        cacheChangeBus.notifyChanged()
    }

    private fun bundleArtwork(song: Song) {
        val target = File(offlineArtDir, "${sanitizeSongId(song.id)}.jpg")
        val urls = listOfNotNull(song.song.thumbnailUrl, song.album?.thumbnailUrl)
            .filter { it.isNotBlank() }

        if (target.exists() && target.length() >= MIN_VALID_ART_BYTES) {
            registerArtworkUrls(target, urls)
            return
        }
        if (urls.isEmpty()) return

        val candidates = LinkedHashSet<String>()
        urls.forEach { raw ->
            candidates.addAll(ArtworkQualityInterceptor.buildFallbackCandidates(raw))
        }

        val tmpFile = File(offlineArtDir, "${sanitizeSongId(song.id)}.jpg.tmp")
        for (candidate in candidates) {
            val downloaded = runCatching {
                val request = Request.Builder().url(candidate).build()
                artworkClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use false
                    val bytes = response.body.bytes()
                    if (bytes.size < MIN_VALID_ART_BYTES) return@use false
                    tmpFile.outputStream().use { it.write(bytes) }
                    if (target.exists()) target.delete()
                    tmpFile.renameTo(target)
                }
            }.getOrDefault(false)

            if (downloaded && target.exists() && target.length() >= MIN_VALID_ART_BYTES) {
                registerArtworkUrls(target, urls)
                Timber.tag(TAG).d("Pinned offline artwork for ${song.id}")
                return
            }
        }
        tmpFile.delete()
    }

    private suspend fun bundleLyrics(song: Song) {
        val existing = database.lyrics(song.id).firstOrNull()
        if (existing != null &&
            existing.lyrics != LyricsEntity.LYRICS_NOT_FOUND &&
            existing.lyrics.isNotBlank()
        ) {
            return
        }

        if (!networkConnectivity.isCurrentlyConnected()) return

        val metadata = MediaMetadata(
            id = song.song.id,
            title = song.song.title,
            artists = song.artists.map { artist ->
                MediaMetadata.Artist(artist.id, artist.name)
            },
            duration = song.song.duration,
            thumbnailUrl = song.thumbnailUrl,
            album = song.album?.let { album ->
                MediaMetadata.Album(album.id, album.title)
            },
        )

        val resolved = withTimeoutOrNull(LYRICS_TIMEOUT_MS) {
            runCatching { lyricsHelper.getLyrics(metadata) }.getOrNull()
        } ?: return

        if (resolved.lyrics != LyricsEntity.LYRICS_NOT_FOUND && resolved.lyrics.isNotBlank()) {
            database.query {
                upsert(
                    LyricsEntity(
                        id = song.id,
                        lyrics = resolved.lyrics,
                        provider = resolved.provider,
                    ),
                )
            }
            Timber.tag(TAG).d("Pinned offline lyrics for ${song.id} (${resolved.provider})")
        }
    }

    fun removeBundle(songId: String) {
        val target = File(offlineArtDir, "${sanitizeSongId(songId)}.jpg")
        val tmp = File(offlineArtDir, "${sanitizeSongId(songId)}.jpg.tmp")
        if (target.exists()) {
            urlToFile.entries.removeIf { it.value.absolutePath == target.absolutePath }
            target.delete()
        }
        if (tmp.exists()) {
            tmp.delete()
        }
        cacheChangeBus.notifyChanged()
    }

    fun clearAllArtworkBundles() {
        urlToFile.clear()
        offlineArtDir.listFiles()?.forEach { it.delete() }
        cacheChangeBus.notifyChanged()
    }

    /**
     * Self-healing pass run on Wi-Fi reconnection: repairs downloaded songs missing
     * pinned offline artwork or Room lyrics.
     */
    fun healMissingBundlesAsync(limit: Int = 20) {
        if (!networkConnectivity.isCurrentlyConnected()) return
        if (!isHealing.compareAndSet(false, true)) return
        scope.launch {
            try {
                val downloaded = database.downloadedSongsByNameAsc().first()
                var repaired = 0
                for (song in downloaded) {
                    if (repaired >= limit) break
                    if (!networkConnectivity.isCurrentlyConnected()) break

                    val missingArt = resolveOfflineArtworkFile(song.id) == null && !song.thumbnailUrl.isNullOrBlank()
                    val existingLyrics = database.lyrics(song.id).firstOrNull()
                    val missingLyrics = existingLyrics == null ||
                        existingLyrics.lyrics == LyricsEntity.LYRICS_NOT_FOUND ||
                        existingLyrics.lyrics.isBlank()

                    if (missingArt || missingLyrics) {
                        if (missingArt) bundleArtwork(song)
                        if (missingLyrics) bundleLyrics(song)
                        repaired++
                    }
                }
                if (repaired > 0) {
                    cacheChangeBus.notifyChanged()
                    Timber.tag(TAG).i("Self-healed $repaired offline bundles")
                }
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Offline bundle self-healing failed")
            } finally {
                isHealing.set(false)
            }
        }
    }
}
