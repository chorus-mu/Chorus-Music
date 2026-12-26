package pushkar.chorus.music.playback

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.music.innertube.YouTube
import com.music.innertube.models.IpVersion
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.Dns
import okhttp3.OkHttpClient
import pushkar.chorus.music.constants.AudioQuality
import pushkar.chorus.music.constants.IpVersionKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.FormatEntity
import pushkar.chorus.music.db.entities.SongEntity
import pushkar.chorus.music.di.DownloadCache
import pushkar.chorus.music.di.PlayerCache
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.utils.NetworkConnectivityObserver
import pushkar.chorus.music.utils.YTPlayerUtils
import pushkar.chorus.music.utils.enumPreference
import timber.log.Timber
import java.io.IOException
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.random.Random

@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: SimpleCache,
    @PlayerCache val playerCache: SimpleCache,
    private val offlineBundleManager: OfflineBundleManager,
    private val cacheChangeBus: CacheChangeBus,
    private val cacheQualityStore: CacheQualityStore,
    private val networkConnectivity: NetworkConnectivityObserver,
) {
    private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
    private val downloadQuality by enumPreference(
        context,
        pushkar.chorus.music.constants.DownloadQualityKey,
        pushkar.chorus.music.constants.DownloadQuality.AUTO,
    )
    private val ipVersion by enumPreference(context, IpVersionKey, IpVersion.AUTO)
    private val songUrlCache = ConcurrentHashMap<String, Pair<String, Long>>()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())

    private suspend fun resolvePlaybackWithBackoff(
        mediaId: String,
        audioQuality: AudioQuality,
    ): YTPlayerUtils.PlaybackData {
        var lastError: Throwable? = null
        for (attempt in 0 until MAX_RESOLVE_ATTEMPTS) {
            if (!networkConnectivity.isCurrentlyConnected()) {
                throw IOException("Offline — cannot resolve download stream for $mediaId")
            }
            val result = YTPlayerUtils.playerResponseForPlayback(
                mediaId,
                audioQuality = audioQuality,
                connectivityManager = connectivityManager,
            )
            val value = result.getOrNull()
            if (value != null) return value

            val err = result.exceptionOrNull()
            lastError = err
            val msg = err?.message.orEmpty()
            val retryable = err is IOException ||
                msg.contains("403") ||
                msg.contains("429") ||
                msg.contains("timeout", ignoreCase = true)
            if (!retryable || attempt == MAX_RESOLVE_ATTEMPTS - 1) break

            val backoffMs = (750L shl attempt) + Random.nextLong(120L, 450L)
            Timber.tag(TAG).w("Retrying download stream resolution for $mediaId in ${backoffMs}ms (attempt ${attempt + 1})")
            delay(backoffMs)
        }
        throw (lastError ?: IllegalStateException("Failed to resolve stream for $mediaId"))
    }

    private val dataSourceFactory =
        ResolvingDataSource.Factory(
            ChunkingDataSourceFactory(
                OkHttpDataSource.Factory(
                    OkHttpClient.Builder()
                        .dns(object : Dns {
                            override fun lookup(hostname: String): List<InetAddress> {
                                val addresses = Dns.SYSTEM.lookup(hostname)
                                return when (this@DownloadUtil.ipVersion) {
                                    IpVersion.IPV4 -> addresses.filter { it is Inet4Address }.ifEmpty { addresses }
                                    IpVersion.IPV6 -> addresses.filter { it is Inet6Address }.ifEmpty { addresses }
                                    IpVersion.AUTO -> addresses
                                }
                            }
                        })
                        .proxy(YouTube.proxy)
                        .proxyAuthenticator { _, response ->
                            YouTube.proxyAuth?.let { auth ->
                                response.request.newBuilder()
                                    .header("Proxy-Authorization", auth)
                                    .build()
                            } ?: response.request
                        }
                        .build(),
                )
            )
        ) { dataSpec ->
            val mediaId = dataSpec.key ?: error("No media id")

            songUrlCache["${mediaId}_${downloadQuality.name}"]
                ?.takeIf { it.second > System.currentTimeMillis() }
                ?.let {
                    return@Factory dataSpec.withUri(it.first.toUri())
                }

            val audioQuality = when (downloadQuality) {
                pushkar.chorus.music.constants.DownloadQuality.AUTO -> AudioQuality.AUTO
                pushkar.chorus.music.constants.DownloadQuality.HIGH -> AudioQuality.HIGH
                pushkar.chorus.music.constants.DownloadQuality.LOW -> AudioQuality.LOW
            }
            val playbackData = runBlocking(Dispatchers.IO) {
                resolvePlaybackWithBackoff(mediaId, audioQuality)
            }
            val format = playbackData.format

            database.query {
                upsert(
                    FormatEntity(
                        id = mediaId,
                        itag = format.itag,
                        mimeType = format.mimeType.split(";")[0],
                        codecs = format.mimeType.split("codecs=").getOrNull(1)?.removeSurrounding("\"") ?: "opus",
                        bitrate = format.bitrate,
                        sampleRate = format.audioSampleRate,
                        contentLength = format.contentLength ?: 0L,
                        loudnessDb = playbackData.audioConfig?.loudnessDb,
                        perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                        playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                    ),
                )

                val existing = getSongByIdBlocking(mediaId)?.song
                val resolvedThumb = playbackData.videoDetails?.thumbnail?.thumbnails?.lastOrNull()?.url?.resize(1200, 1200)

                val updatedSong = if (existing != null) {
                    existing.copy(
                        thumbnailUrl = existing.thumbnailUrl ?: resolvedThumb,
                    )
                } else {
                    SongEntity(
                        id = mediaId,
                        title = playbackData.videoDetails?.title ?: "Unknown",
                        duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                        thumbnailUrl = resolvedThumb,
                        dateDownload = null,
                        isDownloaded = false,
                    )
                }

                upsert(updatedSong)
            }

            val streamUrl = playbackData.streamUrl
            val expiresAtMs = (System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L) - 60_000L)
                .coerceAtLeast(System.currentTimeMillis() + 30_000L)
            songUrlCache["${mediaId}_${downloadQuality.name}"] = streamUrl to expiresAtMs
            val headers = mutableMapOf(
                "User-Agent" to playbackData.userAgent.ifBlank { com.music.innertube.models.YouTubeClient.USER_AGENT_WEB }
            )
            if (playbackData.includeCookie) {
                com.music.innertube.YouTube.cookie?.let { cookie -> headers["Cookie"] = cookie }
            }
            dataSpec.buildUpon()
                .setUri(streamUrl.toUri())
                .setHttpRequestHeaders(headers)
                .build()
        }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    @OptIn(DelicateCoroutinesApi::class)
    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            databaseProvider,
            downloadCache,
            dataSourceFactory,
            Executors.newFixedThreadPool(3)
        ).apply {
            maxParallelDownloads = 3
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }

                        val mediaId = download.request.id
                        scope.launch {
                            when (download.state) {
                                Download.STATE_COMPLETED -> {
                                    database.updateDownloadedInfo(mediaId, true, LocalDateTime.now())
                                    // Deduplicate: drop duplicate audio span from LRU @PlayerCache.
                                    val _ = runCatching { playerCache.removeResource(mediaId) }
                                    cacheQualityStore.remove(mediaId)
                                    // Bundle pinned offline artwork + lyrics for airplane-mode completeness.
                                    runCatching { offlineBundleManager.bundle(mediaId) }
                                        .onFailure { Timber.tag(TAG).w(it, "Offline bundle failed for $mediaId") }
                                    cacheChangeBus.notifyChanged()
                                }
                                Download.STATE_REMOVING -> {
                                    database.updateDownloadedInfo(mediaId, false, null)
                                    offlineBundleManager.removeBundle(mediaId)
                                    cacheChangeBus.notifyChanged()
                                }
                                Download.STATE_FAILED,
                                Download.STATE_STOPPED -> {
                                    database.updateDownloadedInfo(mediaId, false, null)
                                    cacheChangeBus.notifyChanged()
                                }
                                else -> Unit
                            }
                        }
                    }
                }
            )
        }

    init {
        val result = mutableMapOf<String, Download>()
        downloadManager.downloadIndex.getDownloads().use { cursor ->
            while (cursor.moveToNext()) {
                result[cursor.download.request.id] = cursor.download
            }
        }
        downloads.value = result
    }

    fun getDownload(songId: String): Flow<Download?> = downloads.map { it[songId] }

    fun release() {
        scope.cancel()
    }

    companion object {
        private const val TAG = "DownloadUtil"
        private const val MAX_RESOLVE_ATTEMPTS = 3
    }
}
