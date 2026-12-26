package pushkar.chorus.music.playback

import kotlin.math.ceil

internal object SmartBufferProtocol {

    data class ContentRange(val start: Long, val end: Long, val total: Long)

    data class BufferProfile(
        val bytesPerSecond: Double? = null,
        val chunkBytes: Long = 0L,
        val seekAheadBytes: Long = 0L,
    )

    const val MAX_SEQUENTIAL_CHUNK_BYTES = 4L * 1024 * 1024
    const val DEFAULT_SEEK_AHEAD_BYTES = 512L * 1024
    const val MIN_ADAPTIVE_SEEK_BYTES = 128L * 1024
    const val MAX_ADAPTIVE_SEEK_BYTES = 2L * 1024 * 1024
    const val TARGET_CHUNK_SECONDS = 8.0
    const val TARGET_SEEK_SECONDS = 4.0
    const val TARGET_HANDOVER_CHECK_SECONDS = 1.0
    const val MIN_HANDOVER_CHECK_BYTES = 16L * 1024

    fun contentLengthFromQuery(url: String): Long? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        return query.split('&').firstNotNullOfOrNull { pair ->
            if (pair.substringBefore('=') != "clen") return@firstNotNullOfOrNull null
            pair.substringAfter('=', "").toLongOrNull()?.takeIf { it > 0 }
        }
    }

    fun parseContentRange(header: String?): ContentRange? {
        if (header == null) return null
        val value = header.trim()
        if (!value.startsWith("bytes ", ignoreCase = true)) return null
        val rangeAndTotal = value.substringAfter(' ', "").trim()
        val range = rangeAndTotal.substringBefore('/')
        val total = rangeAndTotal.substringAfter('/', "").toLongOrNull() ?: return null
        val start = range.substringBefore('-').toLongOrNull() ?: return null
        val end = range.substringAfter('-', "").toLongOrNull() ?: return null
        if (start < 0 || end < start || total <= 0 || end >= total) return null
        return ContentRange(start, end, total)
    }

    fun bitrateFromUrl(url: String): Int? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null
        for (pair in query.split('&')) {
            val name = pair.substringBefore('=')
            val value = pair.substringAfter('=', "").toLongOrNull()?.takeIf { it > 0 } ?: continue
            when (name) {
                "bitrate" -> return ((value + 500) / 1000).coerceAtLeast(1).toInt()
                "kbps" -> return value.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
            }
        }
        return null
    }

    fun profileFor(
        bitrateBps: Long? = null,
        durationSec: Int? = null,
        totalBytes: Long? = null,
        url: String,
    ): BufferProfile {
        val perSecond = bitrateBps?.takeIf { it > 0 }?.let { it / 8.0 }
            ?: if (totalBytes != null && totalBytes > 0 && durationSec != null && durationSec > 0) {
                totalBytes.toDouble() / durationSec
            } else {
                null
            }
            ?: bitrateFromUrl(url)?.let { it * 125.0 }
        if (perSecond == null || perSecond <= 0.0) return BufferProfile()
        val chunk = ceil(perSecond * TARGET_CHUNK_SECONDS)
            .toLong()
            .coerceAtMost(MAX_SEQUENTIAL_CHUNK_BYTES)
        val seek = ceil(perSecond * TARGET_SEEK_SECONDS)
            .toLong()
            .coerceIn(MIN_ADAPTIVE_SEEK_BYTES, MAX_ADAPTIVE_SEEK_BYTES)
        return BufferProfile(perSecond, chunk, seek)
    }

    fun chunkBytesFor(
        configuredChunkBytes: Long,
        profile: BufferProfile,
        remaining: Long,
        clientCap: Long = Long.MAX_VALUE,
    ): Long {
        val desired = maxOf(configuredChunkBytes.coerceAtLeast(1L), profile.chunkBytes)
        return minOf(desired, MAX_SEQUENTIAL_CHUNK_BYTES, remaining, clientCap)
            .coerceAtLeast(1L)
    }

    fun seekAheadBytesFor(profile: BufferProfile, requested: Long): Long {
        val base = requested.takeIf { it in 1..DEFAULT_SEEK_AHEAD_BYTES } ?: DEFAULT_SEEK_AHEAD_BYTES
        val desired = if (profile.seekAheadBytes > 0) profile.seekAheadBytes else base
        return desired.coerceIn(MIN_ADAPTIVE_SEEK_BYTES, MAX_ADAPTIVE_SEEK_BYTES)
    }

    fun handoverCheckBytes(profile: BufferProfile, default: Long): Long {
        val perSecond = profile.bytesPerSecond?.takeIf { it > 0.0 } ?: return default
        return ceil(perSecond * TARGET_HANDOVER_CHECK_SECONDS)
            .toLong()
            .coerceIn(MIN_HANDOVER_CHECK_BYTES, default)
    }
}
