package pushkar.chorus.music.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import com.music.innertube.SharedHttpClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import timber.log.Timber
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicLong


object SmartTrackBuffer {
    private const val TAG = "SmartTrackBuffer"
    private const val DIR_NAME = "smart_buffer"
    private const val MAX_PRIORITY_SEGMENTS = 4
    private const val MAX_PRIORITY_BYTES = 4L * 1024 * 1024

    private class TrackRecord(
        val mediaId: String,
        val playbackKey: String,
        val streamUrl: String,
        val headers: Map<String, String> = emptyMap(),
        val run: Long,
        val file: File,
        @Volatile var totalBytes: Long,
        @Volatile var availablePrefix: Long = 0L,
        @Volatile var complete: Boolean = false,
        @Volatile var profile: SmartBufferProtocol.BufferProfile = SmartBufferProtocol.BufferProfile(),
    ) {
        var pins = 0
        var retired = false
        var job: Job? = null
        val segments = LinkedHashMap<Long, ByteArray>()
        var segmentBytes = 0L
        val inFlight = HashSet<Long>()
    }

    private val lock = Any()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fetcher = SmartBufferFetcher(SharedHttpClient.client)
    private val recordsByKey = HashMap<String, TrackRecord>()
    private val runCounter = AtomicLong()

    @Volatile
    private var root: File? = null

    @Volatile
    private var holding: Boolean = false

    fun init(context: Context) {
        val dir = File(context.cacheDir, DIR_NAME)
        scope.launch {
            val _ = runCatching {
                if (dir.exists()) dir.deleteRecursively()
                dir.mkdirs()
            }
            root = dir
        }
    }

    fun setHolding(value: Boolean) {
        holding = value
    }

    fun startIfEligible(
        mediaId: String,
        streamUrl: String,
        headers: Map<String, String> = emptyMap(),
        bitrateBps: Long? = null,
        durationSec: Int? = null,
        onRefusal: (Int) -> Unit = {},
    ) {
        val dir = root ?: return
        val total = SmartBufferProtocol.contentLengthFromQuery(streamUrl) ?: return
        if (total <= 0L) return

        val run = runCounter.incrementAndGet()
        val file = File(dir, "${mediaId.replace(Regex("[^A-Za-z0-9._-]"), "_")}_$run.buf")
        val profile = SmartBufferProtocol.profileFor(bitrateBps, durationSec, total, streamUrl)
        val record = TrackRecord(
            mediaId = mediaId,
            playbackKey = mediaId,
            streamUrl = streamUrl,
            headers = headers,
            run = run,
            file = file,
            totalBytes = total,
            profile = profile,
        )

        synchronized(lock) {
            val existing = recordsByKey[mediaId]
            if (existing != null && !existing.retired && existing.streamUrl == streamUrl &&
                (existing.complete || existing.job?.isActive == true)
            ) {
                return
            }
            val previous = recordsByKey.put(mediaId, record)
            if (previous != null) retireLocked(previous)
        }

        fetcher.profile = profile
        record.job = scope.launch {
            val _ = runCatching {
                val finalSize = fetcher.fetchSequential(
                    url = streamUrl,
                    headers = headers,
                    destination = file,
                    isHolding = { holding },
                    onProgress = { written, totalLen ->
                        synchronized(lock) {
                            if (!record.retired && record.run == run) {
                                record.availablePrefix = written
                                record.totalBytes = totalLen
                            }
                        }
                    },
                    onRefusal = onRefusal,
                )
                synchronized(lock) {
                    if (!record.retired && record.run == run && finalSize > 0L) {
                        record.availablePrefix = finalSize
                        record.totalBytes = finalSize
                        record.complete = true
                    }
                }
            }.onFailure { err ->
                Timber.tag(TAG).d("buffer copy stopped for $mediaId: ${err.message}")
            }
        }
    }

    fun forget(mediaId: String) {
        synchronized(lock) {
            recordsByKey.remove(mediaId)?.let(::retireLocked)
        }
    }

    private fun retireLocked(record: TrackRecord) {
        record.retired = true
        record.job?.cancel()
        record.job = null
        record.segments.clear()
        record.segmentBytes = 0L
        if (record.pins <= 0) {
            val _ = runCatching { record.file.delete() }
        }
    }

    private fun acquire(playbackKey: String): BufferedPlayback? {
        val record = synchronized(lock) {
            recordsByKey[playbackKey]?.also { it.pins++ }
        } ?: return null

        val raf = runCatching { RandomAccessFile(record.file, "r") }.getOrNull()
        return object : BufferedPlayback {
            override val totalBytes: Long get() = record.totalBytes
            override val availablePrefix: Long get() = record.availablePrefix
            override val complete: Boolean get() = record.complete

            override fun availableFrom(position: Long): Long {
                if (position < 0L) return 0L
                synchronized(lock) {
                    if (position < record.availablePrefix) return record.availablePrefix - position
                    for ((start, bytes) in record.segments) {
                        val end = start + bytes.size
                        if (position in start until end) return end - position
                    }
                }
                return 0L
            }

            override fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int {
                if (position < 0L || length <= 0) return 0
                val total = record.totalBytes
                if (record.complete && total > 0L && position >= total) return -1

                val prefixToRead: Long
                synchronized(lock) {
                    for ((start, bytes) in record.segments) {
                        val end = start + bytes.size
                        if (position in start until end) {
                            val srcOffset = (position - start).toInt()
                            val count = minOf(length, bytes.size - srcOffset)
                            System.arraycopy(bytes, srcOffset, buffer, offset, count)
                            return count
                        }
                    }
                    prefixToRead = record.availablePrefix
                }
                if (position < prefixToRead && raf != null) {
                    val want = minOf(length.toLong(), prefixToRead - position).toInt()
                    synchronized(raf) {
                        raf.seek(position)
                        return raf.read(buffer, offset, want)
                    }
                }
                return 0
            }

            override fun requestRange(position: Long, length: Long) {
                val want = SmartBufferProtocol.seekAheadBytesFor(record.profile, length)
                val shouldLaunch = synchronized(lock) {
                    if (record.retired || record.complete || record.inFlight.contains(position)) {
                        false
                    } else {
                        record.inFlight.add(position)
                        true
                    }
                }
                if (!shouldLaunch) return
                scope.launch {
                    try {
                        val result = fetcher.fetchRange(
                            url = record.streamUrl,
                            headers = record.headers,
                            start = position,
                            length = want,
                            expectedTotal = record.totalBytes.takeIf { it > 0L },
                        )
                        synchronized(lock) {
                            if (!record.retired) {
                                while (record.segments.size >= MAX_PRIORITY_SEGMENTS ||
                                    record.segmentBytes + result.bytes.size > MAX_PRIORITY_BYTES
                                ) {
                                    val first = record.segments.entries.iterator()
                                    if (!first.hasNext()) break
                                    val evicted = first.next()
                                    record.segmentBytes -= evicted.value.size
                                    first.remove()
                                }
                                record.segments[result.start] = result.bytes
                                record.segmentBytes += result.bytes.size
                            }
                        }
                    } catch (_: Exception) {
                        // Upstream continues uninterrupted if a seek-ahead fetch fails.
                    } finally {
                        synchronized(lock) { record.inFlight.remove(position) }
                    }
                }
            }

            override fun close() {
                val _ = runCatching { raf?.close() }
                synchronized(lock) {
                    record.pins = (record.pins - 1).coerceAtLeast(0)
                    if (record.retired && record.pins == 0) {
                        val _ = runCatching { record.file.delete() }
                    }
                }
            }
        }
    }

    private fun checkBytesFor(playbackKey: String): Long {
        val profile = synchronized(lock) { recordsByKey[playbackKey]?.profile }
            ?: return HandoverEngine.HANDOVER_CHECK_EVERY_BYTES
        return SmartBufferProtocol.handoverCheckBytes(profile, HandoverEngine.HANDOVER_CHECK_EVERY_BYTES)
    }

    private fun rangeBytesFor(playbackKey: String, requested: Long): Long {
        val profile = synchronized(lock) { recordsByKey[playbackKey]?.profile }
            ?: SmartBufferProtocol.BufferProfile()
        return SmartBufferProtocol.seekAheadBytesFor(profile, requested)
    }

    class DataSourceFactory(
        private val upstreamFactory: DataSource.Factory,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource = HandoverDataSource(upstreamFactory.createDataSource())
    }

    private class HandoverDataSource(
        private val upstream: DataSource,
    ) : DataSource {
        private var currentSpec: DataSpec? = null
        private val listeners = ArrayList<TransferListener>()

        private val engine = HandoverEngine<DataSpec>(
            createUpstream = { spec ->
                object : HandoverChannel<DataSpec> {
                    override fun open(payload: DataSpec, position: Long, length: Long): Long {
                        val next = payload.buildUpon()
                            .setPosition(position)
                            .setLength(if (length >= 0L) length else C.LENGTH_UNSET.toLong())
                            .build()
                        return upstream.open(next)
                    }

                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                        upstream.read(buffer, offset, length)

                    override fun close() {
                        upstream.close()
                    }
                }
            },
            acquirePlayback = { key -> acquire(key) },
            checkBytesFor = { key -> checkBytesFor(key) },
            rangeRequestBytesFor = { key, req -> rangeBytesFor(key, req) },
        )

        override fun addTransferListener(transferListener: TransferListener) {
            listeners.add(transferListener)
            upstream.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            currentSpec = dataSpec
            val key = dataSpec.key
            if (key.isNullOrBlank()) return upstream.open(dataSpec)
            return engine.open(
                HandoverRequest(
                    playbackUri = key,
                    position = dataSpec.position,
                    length = if (dataSpec.length != C.LENGTH_UNSET.toLong()) dataSpec.length else -1L,
                    payload = dataSpec,
                )
            )
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            val key = currentSpec?.key
            if (key.isNullOrBlank()) return upstream.read(buffer, offset, length)
            return engine.read(buffer, offset, length)
        }

        override fun getUri(): Uri? = upstream.uri ?: currentSpec?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

        override fun close() {
            engine.close()
            currentSpec = null
        }
    }
}
