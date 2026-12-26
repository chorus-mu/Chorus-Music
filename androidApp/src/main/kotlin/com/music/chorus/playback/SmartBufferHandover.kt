package pushkar.chorus.music.playback

import java.io.IOException

internal interface BufferedPlayback {
    val totalBytes: Long
    val availablePrefix: Long
    val complete: Boolean

    fun availableFrom(position: Long): Long
    fun readAt(position: Long, buffer: ByteArray, offset: Int, length: Int): Int
    fun requestRange(position: Long, length: Long)
    fun close()
}

internal interface HandoverChannel<T> {
    fun open(payload: T, position: Long, length: Long): Long
    fun read(buffer: ByteArray, offset: Int, length: Int): Int
    fun close()
}

internal data class HandoverRequest<T>(
    val playbackUri: String,
    val position: Long,
    val length: Long,
    val payload: T,
)

internal class HandoverEngine<T>(
    private val createUpstream: (T) -> HandoverChannel<T>,
    private val acquirePlayback: (String) -> BufferedPlayback?,
    private val onLocalOpen: (T, Long, Long) -> Unit = { _, _, _ -> },
    private val onLocalRead: (T, Int) -> Unit = { _, _ -> },
    private val onLocalClose: (T) -> Unit = {},
    private val checkBytesFor: (String) -> Long = { HANDOVER_CHECK_EVERY_BYTES },
    private val rangeRequestBytesFor: (String, Long) -> Long = { _, requested -> requested },
) {
    var activeChannel: HandoverChannel<T>? = null
        private set

    val readingFromBuffer: Boolean
        get() = readingLocal

    private var local: BufferedPlayback? = null
    private var readingLocal = false
    private var request: HandoverRequest<T>? = null
    private var position = 0L
    private var bytesRead = 0L
    private var nextHandoverAt = 0L
    private var checkEveryBytes = HANDOVER_CHECK_EVERY_BYTES

    fun open(req: HandoverRequest<T>): Long {
        closeActive()
        request = req
        position = req.position
        bytesRead = 0
        nextHandoverAt = 0
        if (req.position < 0) throw IOException("negative position ${req.position}")

        local = runCatching { acquirePlayback(req.playbackUri) }.getOrNull()
        val buffer = local

        if (buffer != null && canServe(buffer, position)) {
            val openLength = localOpenLength(req, buffer, position)
            activateLocal(req, position, openLength)
            return openLength
        }

        if (buffer != null) requestMissingRange(buffer, position, req.length, req.playbackUri)

        return try {
            val upstream = createUpstream(req.payload)
            activeChannel = upstream
            checkEveryBytes = checkBytesFor(req.playbackUri).coerceIn(1L, HANDOVER_CHECK_EVERY_BYTES)
            nextHandoverAt = bytesRead + checkEveryBytes
            upstream.open(req.payload, req.position, req.length)
        } catch (e: Throwable) {
            if (buffer != null && canServe(buffer, position)) {
                val openLength = localOpenLength(req, buffer, position)
                activateLocal(req, position, openLength)
                return openLength
            }
            val _ = runCatching { activeChannel?.close() }
            activeChannel = null
            closeLocalHandle()
            throw e
        }
    }

    fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val req = request ?: return -1
        if (length <= 0) return 0
        val bound = if (req.length >= 0) req.position + req.length else Long.MAX_VALUE
        var attempts = 0
        while (attempts++ < MAX_READ_TRANSITIONS) {
            val remaining = bound - position
            if (remaining <= 0) return -1
            val want = minOf(length.toLong(), remaining).toInt()
            if (want <= 0) return -1

            if (readingLocal) {
                val bufferView = local ?: return -1
                val read = try {
                    bufferView.readAt(position, buffer, offset, want)
                } catch (e: IOException) {
                    if (canServe(bufferView, position)) throw e
                    -1
                }
                if (read > 0) {
                    position += read
                    bytesRead += read
                    onLocalRead(req.payload, read)
                    return read
                }
                if (read < 0) return -1

                requestMissingRange(bufferView, position, remaining, req.playbackUri)
                if (canServe(bufferView, position)) continue
                deactivateLocal(req.payload)
                val upstream = try {
                    openUpstream(req, position)
                } catch (e: Throwable) {
                    if (canServe(bufferView, position)) {
                        activateLocal(req, position, remaining)
                        continue
                    }
                    throw IOException("no buffered bytes at $position and upstream open failed", e)
                }
                activeChannel = upstream
                checkEveryBytes = checkBytesFor(req.playbackUri).coerceIn(1L, HANDOVER_CHECK_EVERY_BYTES)
                nextHandoverAt = bytesRead + checkEveryBytes
                continue
            }

            var localNow = local
            if (activeChannel == null) {
                if (localNow == null) {
                    localNow = runCatching { acquirePlayback(req.playbackUri) }.getOrNull()?.also { local = it }
                }
                if (localNow != null && canServe(localNow, position)) {
                    activateLocal(req, position, bound - position)
                    continue
                }
                if (localNow != null) requestMissingRange(localNow, position, remaining, req.playbackUri)
                activeChannel = try {
                    openUpstream(req, position)
                } catch (e: Throwable) {
                    if (localNow != null && canServe(localNow, position)) {
                        activateLocal(req, position, bound - position)
                        continue
                    }
                    throw e
                }
                checkEveryBytes = checkBytesFor(req.playbackUri).coerceIn(1L, HANDOVER_CHECK_EVERY_BYTES)
                nextHandoverAt = bytesRead + checkEveryBytes
            }

            if (bytesRead >= nextHandoverAt) {
                if (localNow == null) {
                    localNow = runCatching { acquirePlayback(req.playbackUri) }.getOrNull()?.also { local = it }
                }
                if (localNow != null && canServe(localNow, position)) {
                    val previous = activeChannel
                    activeChannel = null
                    val _ = runCatching { previous?.close() }
                    activateLocal(req, position, bound - position)
                    continue
                }
                checkEveryBytes = checkBytesFor(req.playbackUri).coerceIn(1L, HANDOVER_CHECK_EVERY_BYTES)
                nextHandoverAt = bytesRead + checkEveryBytes
            }

            val upstream = activeChannel ?: continue
            val read = try {
                upstream.read(buffer, offset, want)
            } catch (e: Throwable) {
                if (e is IOException && localNow != null && canServe(localNow, position)) {
                    activeChannel = null
                    val _ = runCatching { upstream.close() }
                    activateLocal(req, position, bound - position)
                    continue
                }
                throw e
            }
            if (read > 0) {
                position += read
                bytesRead += read
                return read
            }
            if (read < 0) {
                if (localNow != null && canTransferToLocal(localNow, position)) {
                    activeChannel = null
                    val _ = runCatching { upstream.close() }
                    activateLocal(req, position, bound - position)
                    continue
                }
                return -1
            }
        }
        return -1
    }

    fun close() {
        closeActive()
        request = null
        position = 0L
        bytesRead = 0L
        nextHandoverAt = 0L
    }

    private fun openUpstream(req: HandoverRequest<T>, offset: Long): HandoverChannel<T> {
        val bound = if (req.length >= 0) req.position + req.length else -1L
        val length = if (bound >= 0) (bound - offset).coerceAtLeast(0L) else -1L
        return createUpstream(req.payload).also { it.open(req.payload, offset, length) }
    }

    private fun activateLocal(req: HandoverRequest<T>, offset: Long, length: Long) {
        readingLocal = true
        onLocalOpen(req.payload, offset, length)
    }

    private fun deactivateLocal(payload: T) {
        if (readingLocal) {
            readingLocal = false
            onLocalClose(payload)
        }
    }

    private fun closeActive() {
        val payload = request?.payload
        if (readingLocal && payload != null) onLocalClose(payload)
        readingLocal = false
        val upstream = activeChannel
        activeChannel = null
        val _ = runCatching { upstream?.close() }
        closeLocalHandle()
    }

    private fun closeLocalHandle() {
        val handle = local
        local = null
        val _ = runCatching { handle?.close() }
    }

    private fun canServe(buffer: BufferedPlayback, pos: Long): Boolean =
        buffer.availableFrom(pos) > 0L

    private fun canTransferToLocal(buffer: BufferedPlayback, pos: Long): Boolean =
        buffer.complete && (buffer.totalBytes <= 0L || pos < buffer.totalBytes)

    private fun localOpenLength(req: HandoverRequest<T>, buffer: BufferedPlayback, pos: Long): Long {
        if (req.length >= 0) return req.length
        return if (buffer.totalBytes > 0L) (buffer.totalBytes - pos).coerceAtLeast(0L) else -1L
    }

    private fun requestMissingRange(
        buffer: BufferedPlayback,
        pos: Long,
        remaining: Long,
        playbackUri: String,
    ) {
        if (buffer.complete) return
        val wanted = rangeRequestBytesFor(playbackUri, remaining)
        if (wanted > 0L) buffer.requestRange(pos, wanted)
    }

    companion object {
        const val HANDOVER_CHECK_EVERY_BYTES = 256L * 1024
        private const val MAX_READ_TRANSITIONS = 8
    }
}
