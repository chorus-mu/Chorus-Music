package pushkar.chorus.music.playback

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import java.io.InterruptedIOException
import java.util.Locale

/**
 * Fetches progressive googlevideo streams as bounded Range requests instead of
 * open-ended reads.
 *
 * googlevideo paces unbounded GET responses down to ~15.5 kB/s (playback speed),
 * whereas bounded Range requests are served at line rate (~5.7 MB/s).
 * Transparent to CacheDataSource above it.
 */
class ChunkingDataSource(
    private val upstream: DataSource,
    private val chunkSize: Long,
    private val onRefused: ((url: String, responseCode: Int) -> Unit)? = null,
) : DataSource {

    private var baseSpec: DataSpec? = null
    private var position = 0L
    private var bytesRemaining = 0L
    private var chunkRemaining = 0L
    private var chunkOpen = false
    private var rangeBytes = chunkSize
    private var passthrough = false

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        baseSpec = dataSpec
        position = dataSpec.position

        val total = dataSpec.uri.getQueryParameter("clen")?.toLongOrNull()
        if (total == null) {
            passthrough = true
            chunkOpen = true
            return try {
                upstream.open(dataSpec)
            } catch (e: Exception) {
                if (e !is InterruptedIOException) report(dataSpec, e)
                throw e
            }
        }

        passthrough = false
        val end = if (dataSpec.length == C.LENGTH_UNSET.toLong()) {
            total
        } else {
            minOf(total, position + dataSpec.length)
        }
        bytesRemaining = (end - position).coerceAtLeast(0L)
        rangeBytes = minOf(chunkSize, maxRangeBytesFor(dataSpec.uri))
        if (bytesRemaining > 0) openChunk()
        return bytesRemaining
    }

    private fun openChunk() {
        val length = minOf(rangeBytes, bytesRemaining)
        val spec = requireNotNull(baseSpec).buildUpon()
            .setPosition(position)
            .setLength(length)
            .build()
        try {
            upstream.open(spec)
        } catch (e: Exception) {
            if (e !is InterruptedIOException) report(spec, e)
            throw e
        }
        chunkRemaining = length
        chunkOpen = true
    }

    private fun report(spec: DataSpec, e: Exception) {
        if (e is HttpDataSource.InvalidResponseCodeException) {
            onRefused?.invoke(spec.uri.toString(), e.responseCode)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, readLength: Int): Int {
        if (passthrough) return upstream.read(buffer, offset, readLength)
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        repeat(MAX_EMPTY_RANGES) {
            if (chunkRemaining == 0L) {
                closeChunk()
                openChunk()
            }
            val read = upstream.read(buffer, offset, minOf(readLength.toLong(), chunkRemaining).toInt())
            if (read != C.RESULT_END_OF_INPUT) {
                position += read
                chunkRemaining -= read
                bytesRemaining -= read
                return read
            }
            chunkRemaining = 0L
        }
        return C.RESULT_END_OF_INPUT
    }

    private fun closeChunk() {
        if (chunkOpen) {
            upstream.close()
            chunkOpen = false
        }
    }

    override fun getUri(): Uri? = upstream.uri ?: baseSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        closeChunk()
        baseSpec = null
        bytesRemaining = 0L
        chunkRemaining = 0L
    }

    private companion object {
        const val MAX_EMPTY_RANGES = 3
        const val DEFAULT_RANGE_BYTES = 1024L * 1024
        const val NARROW_RANGE_BYTES = 512L * 1024

        fun maxRangeBytesFor(uri: Uri): Long {
            val host = uri.host ?: return Long.MAX_VALUE
            if (!host.endsWith("googlevideo.com")) return Long.MAX_VALUE
            val client = uri.getQueryParameter("c")?.uppercase(Locale.ROOT)
            return if (client == "ANDROID_VR" || client?.startsWith("TVHTML5_SIMPLY") == true) {
                NARROW_RANGE_BYTES
            } else {
                DEFAULT_RANGE_BYTES
            }
        }
    }
}

class ChunkingDataSourceFactory(
    private val upstreamFactory: DataSource.Factory,
    private val chunkSize: Long = 1L * 1024 * 1024,
    private val onRefused: ((url: String, responseCode: Int) -> Unit)? = null,
) : DataSource.Factory {
    override fun createDataSource(): DataSource =
        ChunkingDataSource(upstreamFactory.createDataSource(), chunkSize, onRefused)
}
