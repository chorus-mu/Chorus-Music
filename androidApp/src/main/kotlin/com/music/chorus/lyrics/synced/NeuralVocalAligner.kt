package pushkar.chorus.music.lyrics.synced

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer

/**
 * On-device ONNX Runtime vocal-activity & forced-alignment engine (Option 2).
 *
 * Uses an on-demand downloaded Silero VAD ONNX model (~1.8 MB) to score 32 ms (512-sample @ 16 kHz)
 * audio frames with neural speech/vocal probabilities, refining [LrcToTtmlConverter] word boundaries
 * and video-intro vocal onsets without bloating the APK.
 */
object NeuralVocalAligner {

    private const val MODEL_DIR = "models/lyrics_aligner"
    private const val MODEL_FILE = "silero_vad.onnx"
    private const val MODEL_URL =
        "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx"
    private const val TARGET_SAMPLE_RATE = 16_000
    private const val WINDOW_SAMPLES = 512 // 32 ms @ 16 kHz

    @Volatile
    private var cachedSession: OrtSession? = null
    private val sessionLock = Any()

    @Volatile
    private var liveFilesDir: File? = null

    @Volatile
    private var liveProb: Float = 0f

    @Volatile
    private var liveUpdatedNanos: Long = 0L

    private const val LIVE_RING_CAPACITY = 16_384
    private val liveRing = FloatArray(LIVE_RING_CAPACITY)
    private var liveWriteIdx = 0
    private var liveReadIdx = 0
    private var liveBuffered = 0
    private val liveLock = Any()
    private val liveDraining = AtomicBoolean(false)
    private val liveState = FloatArray(2 * 1 * 128)
    private val liveFrameBuf = FloatArray(WINDOW_SAMPLES)
    private val liveScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun initLive(filesDir: File) {
        if (isModelDownloaded(filesDir)) {
            liveFilesDir = filesDir
        }
    }

    fun isLiveEnabled(): Boolean = liveFilesDir != null

    fun isLiveNeuralActive(nowNanos: Long = System.nanoTime()): Boolean =
        liveFilesDir != null && liveUpdatedNanos > 0L && (nowNanos - liveUpdatedNanos) < 450_000_000L

    fun currentLiveProb(): Float = liveProb

    fun resetLiveStream() {
        synchronized(liveLock) {
            liveWriteIdx = 0
            liveReadIdx = 0
            liveBuffered = 0
            liveState.fill(0f)
        }
        liveProb = 0f
        liveUpdatedNanos = 0L
    }

    fun pushLive16kSamples(samples: FloatArray, count: Int) {
        if (liveFilesDir == null || count <= 0) return
        val n = minOf(count, samples.size)
        synchronized(liveLock) {
            for (i in 0 until n) {
                if (liveBuffered >= LIVE_RING_CAPACITY) {
                    liveReadIdx = (liveReadIdx + 1) % LIVE_RING_CAPACITY
                    liveBuffered--
                }
                liveRing[liveWriteIdx] = samples[i]
                liveWriteIdx = (liveWriteIdx + 1) % LIVE_RING_CAPACITY
                liveBuffered++
            }
            if (liveBuffered < WINDOW_SAMPLES) return
        }
        if (liveDraining.compareAndSet(false, true)) {
            liveScope.launch {
                drainLiveFrames()
            }
        }
    }

    private fun drainLiveFrames() {
        try {
            val dir = liveFilesDir ?: return
            val session = getOrCreateSession(dir) ?: return
            val env = OrtEnvironment.getEnvironment()
            val srBuffer = LongBuffer.wrap(longArrayOf(TARGET_SAMPLE_RATE.toLong()))
            OnnxTensor.createTensor(env, srBuffer, longArrayOf(1)).use { srTensor ->
                while (true) {
                    val hasFrame = synchronized(liveLock) {
                        if (liveBuffered < WINDOW_SAMPLES) {
                            false
                        } else {
                            for (i in 0 until WINDOW_SAMPLES) {
                                liveFrameBuf[i] = liveRing[liveReadIdx]
                                liveReadIdx = (liveReadIdx + 1) % LIVE_RING_CAPACITY
                            }
                            liveBuffered -= WINDOW_SAMPLES
                            true
                        }
                    }
                    if (!hasFrame) break

                    runSileroStep(
                        env = env,
                        session = session,
                        srTensor = srTensor,
                        inputSlice = FloatBuffer.wrap(liveFrameBuf),
                        stateData = liveState,
                    )?.let {
                        liveProb = it
                        liveUpdatedNanos = System.nanoTime()
                    }
                }
            }
        } catch (_: Throwable) {
            // Keep playback audio uninterrupted if ONNX inference fails
        } finally {
            liveDraining.set(false)
        }
    }

    private fun runSileroStep(
        env: OrtEnvironment,
        session: OrtSession,
        srTensor: OnnxTensor,
        inputSlice: FloatBuffer,
        stateData: FloatArray,
    ): Float? {
        OnnxTensor.createTensor(env, inputSlice, longArrayOf(1, WINDOW_SAMPLES.toLong())).use { inputTensor ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(stateData), longArrayOf(2, 1, 128)).use { stateTensor ->
                val inputs = mapOf(
                    "input" to inputTensor,
                    "sr" to srTensor,
                    "state" to stateTensor,
                )
                session.run(inputs).use { outputs ->
                    val outProb = outputs[0].value as? Array<*>
                    val prob = (outProb?.firstOrNull() as? FloatArray)?.firstOrNull() ?: return null
                    val nextState = outputs[1].value as? Array<*>
                    if (nextState != null && nextState.size >= 2) {
                        var idx = 0
                        for (d0 in 0 until 2) {
                            val slice0 = nextState[d0] as? Array<*>
                            val row = slice0?.firstOrNull() as? FloatArray
                            if (row != null && row.size >= 128) {
                                for (d2 in 0 until 128) {
                                    stateData[idx++] = row[d2]
                                }
                            } else {
                                idx += 128
                            }
                        }
                    }
                    return prob
                }
            }
        }
    }

    fun modelFile(filesDir: File): File = File(File(filesDir, MODEL_DIR), MODEL_FILE)

    fun isModelDownloaded(filesDir: File): Boolean {
        val f = modelFile(filesDir)
        return f.exists() && f.length() > 100_000L
    }

    suspend fun downloadModel(
        filesDir: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val target = modelFile(filesDir)
            target.parentFile?.mkdirs()
            val tmp = File(target.parentFile, "$MODEL_FILE.tmp")
            val conn = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
            }
            try {
                conn.connect()
                if (conn.responseCode !in 200..299) return@runCatching false
                val total = conn.contentLengthLong.coerceAtLeast(1L)
                var downloaded = 0L
                conn.inputStream.use { input ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            out.write(buf, 0, read)
                            downloaded += read
                            onProgress((downloaded.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                if (target.exists()) target.delete()
                tmp.renameTo(target)
            } finally {
                conn.disconnect()
            }
        }.getOrDefault(false)
    }

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            cachedSession?.close()
            cachedSession = null
            modelFile(filesDir).delete()
        }
    }

    private fun getOrCreateSession(filesDir: File): OrtSession? = synchronized(sessionLock) {
        cachedSession?.let { return@synchronized it }
        val file = modelFile(filesDir)
        if (!file.exists()) return@synchronized null
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            env.createSession(file.absolutePath, OrtSession.SessionOptions()).also {
                cachedSession = it
            }
        }.getOrNull()
    }

    /**
     * Scores a 16 kHz mono float buffer (values in [-1f, 1f]) into per-32ms vocal probabilities.
     */
    fun scoreFrames16k(filesDir: File, mono16k: FloatArray): FloatArray {
        val session = getOrCreateSession(filesDir) ?: return FloatArray(0)
        val env = OrtEnvironment.getEnvironment()
        val numFrames = mono16k.size / WINDOW_SAMPLES
        if (numFrames <= 0) return FloatArray(0)

        val probs = FloatArray(numFrames)
        var stateData = FloatArray(2 * 1 * 128)
        val srBuffer = LongBuffer.wrap(longArrayOf(TARGET_SAMPLE_RATE.toLong()))

        OnnxTensor.createTensor(env, srBuffer, longArrayOf(1)).use { srTensor ->
            for (f in 0 until numFrames) {
                val slice = FloatBuffer.wrap(mono16k, f * WINDOW_SAMPLES, WINDOW_SAMPLES)
                probs[f] = runSileroStep(env, session, srTensor, slice, stateData) ?: 0f
            }
        }
        return probs
    }

    /**
     * Decodes a local/cached audio file into 16 kHz mono float PCM (up to [maxSeconds])
     * and aligns [lines] word boundaries against neural vocal probabilities.
     */
    suspend fun alignFileLines(
        filesDir: File,
        audioPath: String,
        lines: List<LyricLine>,
        maxSeconds: Int = 240,
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        if (!isModelDownloaded(filesDir) || lines.isEmpty()) return@withContext lines
        val pcm16k = decodeTo16kMono(audioPath, maxSeconds) ?: return@withContext lines
        val probs = scoreFrames16k(filesDir, pcm16k)
        if (probs.isEmpty()) return@withContext lines

        val frameMs = 32f
        lines.map { line ->
            if (line.isGap || line.words.isEmpty()) return@map line
            val startFrame = (line.timeMs / frameMs).toInt().coerceIn(0, probs.lastIndex)
            val endFrame = (line.endMs / frameMs).toInt().coerceIn(startFrame, probs.lastIndex)
            val frameCount = endFrame - startFrame + 1
            if (frameCount <= 1) return@map line

            // Build cumulative ONNX vocal-activity density across [line.timeMs, line.endMs].
            // Active vocal frames (>= 0.35) carry full weight; silent pauses get a 0.04 floor
            // so initial silence, mid-line breaths, and sustained vocal holds map naturally.
            val cdf = FloatArray(frameCount + 1)
            for (k in 0 until frameCount) {
                val p = probs[startFrame + k]
                val activity = if (p >= 0.35f) p else 0.04f
                cdf[k + 1] = cdf[k] + activity
            }
            val totalActivity = cdf[frameCount]
            if (totalActivity <= 0f) return@map line

            fun timeAtRatio(ratio: Float): Long {
                val target = ratio.coerceIn(0f, 1f) * totalActivity
                var lo = 0
                var hi = frameCount
                while (lo < hi) {
                    val mid = (lo + hi) ushr 1
                    if (cdf[mid] < target) lo = mid + 1 else hi = mid
                }
                val idx = lo.coerceIn(1, frameCount)
                val prev = cdf[idx - 1]
                val seg = (cdf[idx] - prev).coerceAtLeast(1e-5f)
                val frac = ((target - prev) / seg).coerceIn(0f, 1f)
                val frameOffset = (idx - 1) + frac
                return (line.timeMs + (frameOffset * frameMs).toLong())
                    .coerceIn(line.timeMs, line.endMs)
            }

            val lineSpan = (line.endMs - line.timeMs).coerceAtLeast(1L).toFloat()
            val alignedWords = line.words.map { w ->
                val startRatio = ((w.startMs - line.timeMs) / lineSpan).coerceIn(0f, 1f)
                val endRatio = ((w.endMs - line.timeMs) / lineSpan).coerceIn(startRatio, 1f)
                val newStart = timeAtRatio(startRatio)
                val newEnd = timeAtRatio(endRatio).coerceAtLeast(newStart + 60L).coerceAtMost(line.endMs)
                val oldWordSpan = (w.endMs - w.startMs).coerceAtLeast(1L).toFloat()
                val newWordSpan = (newEnd - newStart).coerceAtLeast(1L)
                val alignedSyllables = w.syllables.map { syl ->
                    val sStartRatio = ((syl.startMs - w.startMs) / oldWordSpan).coerceIn(0f, 1f)
                    val sEndRatio = ((syl.endMs - w.startMs) / oldWordSpan).coerceIn(sStartRatio, 1f)
                    val sStart = newStart + (newWordSpan * sStartRatio).toLong()
                    val sEnd = (newStart + (newWordSpan * sEndRatio).toLong()).coerceAtLeast(sStart + 20L).coerceAtMost(newEnd)
                    syl.copy(startMs = sStart, endMs = sEnd)
                }
                w.copy(startMs = newStart, endMs = newEnd, syllables = alignedSyllables)
            }
            line.copy(words = alignedWords, sungUntilMs = alignedWords.last().endMs)
        }
    }

    internal fun decodeTo16kMono(path: String, maxSeconds: Int): FloatArray? {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(path)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            if (trackIndex < 0 || format == null) return null
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
            val srcRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)

            val codec = MediaCodec.createDecoderByType(mime)
            codec.configure(format, null, null, 0)
            codec.start()

            val maxSamples = maxSeconds * TARGET_SAMPLE_RATE
            val out = FloatArray(maxSamples)
            var outCount = 0
            val ratio = srcRate.toDouble() / TARGET_SAMPLE_RATE.toDouble()
            var sampleCursor = 0.0

            val info = MediaCodec.BufferInfo()
            var sawEos = false
            var decodeDone = false
            try {
                while (!decodeDone && outCount < maxSamples) {
                    if (!sawEos) {
                        val inIdx = codec.dequeueInputBuffer(10_000L)
                        if (inIdx >= 0) {
                            val inBuf = codec.getInputBuffer(inIdx) ?: continue
                            val read = extractor.readSampleData(inBuf, 0)
                            if (read < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                sawEos = true
                            } else {
                                codec.queueInputBuffer(inIdx, 0, read, extractor.sampleTime, 0)
                                extractor.advance()
                            }
                        }
                    }
                    val outIdx = codec.dequeueOutputBuffer(info, 10_000L)
                    if (outIdx >= 0) {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val shortCount = info.size / 2 / channels
                            val base = outBuf.position()
                            while (sampleCursor < shortCount && outCount < maxSamples) {
                                val frameIdx = sampleCursor.toInt()
                                var mono = 0f
                                for (c in 0 until channels) {
                                    mono += outBuf.getShort(base + (frameIdx * channels + c) * 2).toFloat() / 32768f
                                }
                                out[outCount++] = mono / channels
                                sampleCursor += ratio
                            }
                            sampleCursor -= shortCount
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            decodeDone = true
                        }
                    }
                }
            } finally {
                runCatching { codec.stop() }
                runCatching { codec.release() }
            }
            out.copyOf(outCount)
        } catch (_: Exception) {
            null
        } finally {
            extractor.release()
        }
    }
}
