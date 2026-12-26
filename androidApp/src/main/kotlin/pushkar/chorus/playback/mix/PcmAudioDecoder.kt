package pushkar.chorus.music.playback.mix

import android.content.Context
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Lightweight, zero-dependency mono PCM window decoder using Android's [MediaExtractor] + [MediaCodec].
 * Reads strictly from local files or already-cached `@DownloadCache` / `@PlayerCache` spans
 * so it never consumes mobile data or stalls playback.
 */
object PcmAudioDecoder {
    private const val MAX_WINDOW_SECONDS = 12
    private const val MAX_SOURCE_READ_BYTES = 2 * 1024 * 1024 // 2 MB head read is plenty for 12s audio
    private const val DECODE_TIMEOUT_MS = 2_500L

    data class DecodedPcm(
        val samples: FloatArray,
        val sampleRate: Int,
    )

    suspend fun decodeWindow(
        context: Context,
        mediaId: String,
        downloadCache: SimpleCache?,
        playerCache: SimpleCache?,
    ): DecodedPcm? = withContext(Dispatchers.IO) {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            val attached = when {
                mediaId.startsWith("content://") || mediaId.startsWith("file://") -> {
                    extractor.setDataSource(context, Uri.parse(mediaId), null)
                    true
                }
                else -> {
                    val bytes = readCachedHeadBytes(downloadCache, mediaId)
                        ?: readCachedHeadBytes(playerCache, mediaId)
                        ?: return@withContext null
                    if (bytes.size < 8_192) return@withContext null
                    extractor.setDataSource(ByteArrayMediaDataSource(bytes))
                    true
                }
            }
            if (!attached) return@withContext null

            var audioTrack = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    audioTrack = i
                    format = f
                    break
                }
            }
            if (audioTrack < 0 || format == null) return@withContext null

            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext null
            val sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE).coerceAtLeast(8_000)
            val channelCount = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
            } else {
                2
            }
            val maxSamples = sampleRate * MAX_WINDOW_SECONDS

            extractor.selectTrack(audioTrack)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            val outSamples = FloatArray(maxSamples)
            var outCount = 0
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            val deadline = System.currentTimeMillis() + DECODE_TIMEOUT_MS

            while (!outputDone && outCount < maxSamples && System.currentTimeMillis() < deadline) {
                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(5_000)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(info, 5_000)
                if (outIdx >= 0) {
                    val outBuf = codec.getOutputBuffer(outIdx)
                    if (outBuf != null && info.size > 0) {
                        outBuf.position(info.offset)
                        outBuf.limit(info.offset + info.size)
                        val shortBuf = outBuf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                        val frames = shortBuf.remaining() / channelCount
                        for (f in 0 until frames) {
                            if (outCount >= maxSamples) break
                            var sum = 0f
                            for (c in 0 until channelCount) {
                                sum += shortBuf.get() / 32768f
                            }
                            outSamples[outCount++] = sum / channelCount
                        }
                    }
                    codec.releaseOutputBuffer(outIdx, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true
                    }
                }
            }

            if (outCount < sampleRate * 4) return@withContext null
            DecodedPcm(
                samples = if (outCount == outSamples.size) outSamples else outSamples.copyOf(outCount),
                sampleRate = sampleRate,
            )
        } catch (_: Throwable) {
            null
        } finally {
            val _ = runCatching { codec?.stop() }
            val _ = runCatching { codec?.release() }
            val _ = runCatching { extractor.release() }
        }
    }

    private fun readCachedHeadBytes(cache: SimpleCache?, mediaId: String): ByteArray? {
        cache ?: return null
        return runCatching {
            val spans = cache.getCachedSpans(mediaId)
            val firstSpan = spans.firstOrNull { it.isCached && it.position == 0L } ?: return@runCatching null
            val file = firstSpan.file ?: return@runCatching null
            if (!file.exists() || file.length() < 8_192L) return@runCatching null
            val target = min(file.length(), MAX_SOURCE_READ_BYTES.toLong()).toInt()
            file.inputStream().use { input ->
                val out = ByteArrayOutputStream(target)
                val buf = ByteArray(16_384)
                var remaining = target
                while (remaining > 0) {
                    val r = input.read(buf, 0, min(buf.size, remaining))
                    if (r <= 0) break
                    out.write(buf, 0, r)
                    remaining -= r
                }
                out.toByteArray()
            }
        }.getOrNull()
    }

    private class ByteArrayMediaDataSource(
        private val data: ByteArray,
    ) : MediaDataSource() {
        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= data.size) return -1
            val available = (data.size - position.toInt()).coerceAtLeast(0)
            val toRead = min(size, available)
            System.arraycopy(data, position.toInt(), buffer, offset, toRead)
            return toRead
        }

        override fun getSize(): Long = data.size.toLong()

        override fun close() {}
    }
}
