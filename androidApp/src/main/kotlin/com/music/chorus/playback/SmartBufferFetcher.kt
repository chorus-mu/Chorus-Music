package pushkar.chorus.music.playback

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext

/**
 * Pulls a playing track's bytes into a private SmartTrackBuffer file using bounded
 * ranges so googlevideo serves them at line rate instead of playback speed.
 */
internal class SmartBufferFetcher(
    private val callFactory: Call.Factory,
    private val chunkBytes: Long = DEFAULT_CHUNK_BYTES,
    private val holdLimitMs: Long = DEFAULT_HOLD_LIMIT_MS,
) {
    @Volatile
    internal var profile: SmartBufferProtocol.BufferProfile = SmartBufferProtocol.BufferProfile()

    internal data class RangeResult(
        val start: Long,
        val bytes: ByteArray,
        val total: Long,
    )

    suspend fun fetchRange(
        url: String,
        headers: Map<String, String>,
        start: Long,
        length: Long,
        expectedTotal: Long? = null,
        onRefusal: (Int) -> Unit = {},
    ): RangeResult = withContext(Dispatchers.IO) {
        if (start < 0 || length <= 0) throw IOException("invalid range $start+$length")
        if (length > MAX_RANGE_FETCH_BYTES) throw IOException("range length $length exceeds cap")

        val out = ByteArray(minOf(length, Int.MAX_VALUE.toLong()).toInt())
        var outFilled = 0
        var position = start
        var knownTotal = expectedTotal?.takeIf { it > 0 }
        val requestedEndExclusive = start + length
        var requests = 0

        while (position < requestedEndExclusive && requests < MAX_RANGE_REQUESTS) {
            requests++
            coroutineContext.ensureActive()
            if (knownTotal != null && position >= knownTotal) break
            val requestedEnd = if (knownTotal != null) {
                minOf(requestedEndExclusive - 1, knownTotal - 1)
            } else {
                requestedEndExclusive - 1
            }
            callFactory.newCall(buildRequest(url, headers, "bytes=$position-$requestedEnd"))
                .execute().use { response ->
                    when {
                        response.code == 416 -> throw IOException("HTTP 416 at $position")
                        response.code in REFUSAL_CODES -> {
                            onRefusal(response.code)
                            throw IOException("HTTP ${response.code} at $position")
                        }
                        response.code == 200 -> throw IOException("provider ignored Range at $position")
                        response.code !in 200..299 -> throw IOException("HTTP ${response.code} at $position")
                    }
                    val range = SmartBufferProtocol.parseContentRange(response.header("Content-Range"))
                        ?: throw IOException("invalid Content-Range at $position")
                    if (range.start != position || range.end > requestedEnd) {
                        throw IOException("mismatched Content-Range ${range.start}-${range.end} for $position-$requestedEnd")
                    }
                    if (knownTotal == null) knownTotal = range.total
                    if (range.total != knownTotal) {
                        throw IOException("total changed ${range.total} vs $knownTotal")
                    }
                    val span = (range.end - range.start + 1).toInt()
                    if (outFilled + span > out.size) throw IOException("range overflow at $position")
                    var filled = 0
                    val stream = response.body.byteStream()
                    stream.use { body ->
                        while (filled < span) {
                            coroutineContext.ensureActive()
                            val read = body.read(out, outFilled + filled, span - filled)
                            if (read == -1) break
                            if (read > 0) filled += read
                        }
                    }
                    if (filled != span) throw IOException("incomplete range at $position: $filled/$span")
                    outFilled += span
                    position += span
                }
        }
        if (outFilled <= 0) throw IOException("empty range at $start")
        val bytes = if (outFilled == out.size) out else out.copyOf(outFilled)
        RangeResult(start, bytes, knownTotal ?: (start + bytes.size))
    }

    suspend fun fetchSequential(
        url: String,
        headers: Map<String, String>,
        destination: File,
        isHolding: () -> Boolean,
        onProgress: (written: Long, total: Long) -> Unit,
        onRefusal: (Int) -> Unit = {},
    ): Long = withContext(Dispatchers.IO) {
        val total = SmartBufferProtocol.contentLengthFromQuery(url) ?: return@withContext 0L
        var position = if (destination.exists()) destination.length().coerceIn(0L, total) else 0L
        if (position >= total) {
            onProgress(total, total)
            return@withContext total
        }

        FileOutputStream(destination, position > 0L).use { out ->
            var holdStartedAt = 0L
            while (position < total) {
                coroutineContext.ensureActive()
                if (isHolding()) {
                    if (holdStartedAt == 0L) holdStartedAt = System.currentTimeMillis()
                    if (System.currentTimeMillis() - holdStartedAt < holdLimitMs) {
                        delay(HOLD_POLL_MS)
                        continue
                    }
                } else {
                    holdStartedAt = 0L
                }

                val remaining = total - position
                val chunk = SmartBufferProtocol.chunkBytesFor(chunkBytes, profile, remaining)
                val end = position + chunk - 1
                var received = 0L

                callFactory.newCall(buildRequest(url, headers, "bytes=$position-$end"))
                    .execute().use { response ->
                        if (response.code in REFUSAL_CODES) {
                            onRefusal(response.code)
                            throw IOException("HTTP ${response.code} at $position")
                        }
                        if (response.code != 206) {
                            throw IOException("expected HTTP 206 at $position, got ${response.code}")
                        }
                        val range = SmartBufferProtocol.parseContentRange(response.header("Content-Range"))
                            ?: throw IOException("invalid Content-Range at $position")
                        if (range.start != position) {
                            throw IOException("server returned ${range.start}, expected $position")
                        }
                        val buf = ByteArray(IO_BUFFER_BYTES)
                        response.body.byteStream().use { input ->
                            while (true) {
                                coroutineContext.ensureActive()
                                val read = input.read(buf)
                                if (read == -1) break
                                if (read > 0) {
                                    out.write(buf, 0, read)
                                    received += read
                                }
                            }
                        }
                    }

                if (received <= 0L) throw IOException("empty chunk at $position")
                out.flush()
                position += received
                onProgress(position, total)
            }
        }
        total
    }

    private fun buildRequest(url: String, headers: Map<String, String>, range: String): Request {
        val builder = Request.Builder().url(url).header("Range", range)
        headers.forEach { (k, v) -> builder.header(k, v) }
        return builder.build()
    }

    companion object {
        const val DEFAULT_CHUNK_BYTES = 1L * 1024 * 1024
        const val DEFAULT_HOLD_LIMIT_MS = 1_500L
        private const val HOLD_POLL_MS = 150L
        private const val IO_BUFFER_BYTES = 32 * 1024
        private const val MAX_RANGE_FETCH_BYTES = 4L * 1024 * 1024
        private const val MAX_RANGE_REQUESTS = 8
        private val REFUSAL_CODES = setOf(401, 403, 410)
    }
}
