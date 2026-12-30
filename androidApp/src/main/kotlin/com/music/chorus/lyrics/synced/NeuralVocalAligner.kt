package pushkar.chorus.music.lyrics.synced

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.MediaCodec
import android.media.MediaDataSource
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.LongBuffer
import pushkar.chorus.music.ml.OnDemandModelManager
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt

object NeuralVocalAligner {

    private const val TARGET_SAMPLE_RATE = 16_000
    private const val WINDOW_SAMPLES = 512 // 32 ms @ 16 kHz
    private const val CONTEXT_SAMPLES = 64 // Silero VAD v5 rolling context prefix
    private const val INFERENCE_THREADS = 1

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
    private val liveContext = FloatArray(CONTEXT_SAMPLES)
    private val liveFrameBuf = FloatArray(WINDOW_SAMPLES)
    private val liveInputBuf = FloatArray(CONTEXT_SAMPLES + WINDOW_SAMPLES)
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
            liveContext.fill(0f)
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

                    System.arraycopy(liveContext, 0, liveInputBuf, 0, CONTEXT_SAMPLES)
                    System.arraycopy(liveFrameBuf, 0, liveInputBuf, CONTEXT_SAMPLES, WINDOW_SAMPLES)
                    runSileroStep(
                        env = env,
                        session = session,
                        srTensor = srTensor,
                        inputSlice = FloatBuffer.wrap(liveInputBuf),
                        inputLength = CONTEXT_SAMPLES + WINDOW_SAMPLES,
                        stateData = liveState,
                    )?.let {
                        liveProb = it
                        liveUpdatedNanos = System.nanoTime()
                    }
                    System.arraycopy(liveFrameBuf, WINDOW_SAMPLES - CONTEXT_SAMPLES, liveContext, 0, CONTEXT_SAMPLES)
                }
            }
        } catch (_: Throwable) {

        } finally {
            liveDraining.set(false)
        }
    }

    private fun runSileroStep(
        env: OrtEnvironment,
        session: OrtSession,
        srTensor: OnnxTensor,
        inputSlice: FloatBuffer,
        inputLength: Int,
        stateData: FloatArray,
    ): Float? {
        OnnxTensor.createTensor(env, inputSlice, longArrayOf(1, inputLength.toLong())).use { inputTensor ->
            OnnxTensor.createTensor(env, FloatBuffer.wrap(stateData), longArrayOf(2, 1, 128)).use { stateTensor ->
                val inputs = mapOf(
                    "input" to inputTensor,
                    "sr" to srTensor,
                    "state" to stateTensor,
                )
                session.run(inputs).use { outputs ->
                    val probBuf = (outputs[0] as? OnnxTensor)?.floatBuffer ?: return null
                    if (!probBuf.hasRemaining()) return null
                    val prob = probBuf.get(0)
                    val stateBuf = (outputs[1] as? OnnxTensor)?.floatBuffer
                    if (stateBuf != null && stateBuf.remaining() >= stateData.size) {
                        stateBuf.get(stateData, 0, stateData.size)
                    }
                    return prob
                }
            }
        }
    }

    fun modelFile(filesDir: File): File =
        OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.SILERO_VAD)

    fun isModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.SILERO_VAD)

    suspend fun downloadModel(
        filesDir: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = OnDemandModelManager.downloadModel(
        filesDir = filesDir,
        spec = OnDemandModelManager.SILERO_VAD,
        onProgress = onProgress,
    )

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            cachedSession?.close()
            cachedSession = null
            liveFilesDir = null
            resetLiveStream()
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.SILERO_VAD)
        }
    }

    private fun getOrCreateSession(filesDir: File): OrtSession? = synchronized(sessionLock) {
        if (OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.SILERO_VAD.id)) {
            return@synchronized null
        }
        cachedSession?.let { return@synchronized it }
        val file = modelFile(filesDir)
        if (!file.exists()) return@synchronized null
        runCatching {
            OnDemandModelManager.createSafeSession(file, threads = INFERENCE_THREADS).also {
                cachedSession = it
                OnDemandModelManager.clearFailures(OnDemandModelManager.SILERO_VAD.id)
            }
        }.onFailure {
            OnDemandModelManager.recordFailure(OnDemandModelManager.SILERO_VAD.id)
        }.getOrNull()
    }

    fun scoreFrames16k(filesDir: File, mono16k: FloatArray): FloatArray {
        val session = getOrCreateSession(filesDir) ?: return FloatArray(0)
        val env = OrtEnvironment.getEnvironment()
        val numFrames = mono16k.size / WINDOW_SAMPLES
        if (numFrames <= 0) return FloatArray(0)

        val probs = FloatArray(numFrames)
        val stateData = FloatArray(2 * 1 * 128)
        val contextData = FloatArray(CONTEXT_SAMPLES)
        val inputWithContext = FloatArray(CONTEXT_SAMPLES + WINDOW_SAMPLES)
        val srBuffer = LongBuffer.wrap(longArrayOf(TARGET_SAMPLE_RATE.toLong()))

        OnnxTensor.createTensor(env, srBuffer, longArrayOf(1)).use { srTensor ->
            for (f in 0 until numFrames) {
                val base = f * WINDOW_SAMPLES
                System.arraycopy(contextData, 0, inputWithContext, 0, CONTEXT_SAMPLES)
                System.arraycopy(mono16k, base, inputWithContext, CONTEXT_SAMPLES, WINDOW_SAMPLES)
                probs[f] = runSileroStep(
                    env = env,
                    session = session,
                    srTensor = srTensor,
                    inputSlice = FloatBuffer.wrap(inputWithContext),
                    inputLength = CONTEXT_SAMPLES + WINDOW_SAMPLES,
                    stateData = stateData,
                ) ?: 0f
                System.arraycopy(mono16k, base + WINDOW_SAMPLES - CONTEXT_SAMPLES, contextData, 0, CONTEXT_SAMPLES)
            }
        }
        return probs
    }

    internal fun scoreDspVocalProbs16k(mono16k: FloatArray): FloatArray {
        val numFrames = mono16k.size / WINDOW_SAMPLES
        if (numFrames <= 0) return FloatArray(0)

        val dt = 1f / TARGET_SAMPLE_RATE.toFloat()
        val hpRc = 1f / (2f * PI.toFloat() * 300f)
        val hpAlpha = hpRc / (hpRc + dt)
        val lpRc = 1f / (2f * PI.toFloat() * 3400f)
        val lpAlpha = dt / (lpRc + dt)

        val fHpRc = 1f / (2f * PI.toFloat() * 800f)
        val fHpAlpha = fHpRc / (fHpRc + dt)
        val fLpRc = 1f / (2f * PI.toFloat() * 2800f)
        val fLpAlpha = dt / (fLpRc + dt)

        var hpPrevIn = 0f
        var hpPrevOut = 0f
        var lpOut = 0f
        var fHpPrevIn = 0f
        var fHpPrevOut = 0f
        var fLpOut = 0f
        var smoothedVocal = 0f
        var smoothedFormant = 0f
        var smoothedFull = 0f
        var prevVocal = 0f
        var noiseFloor = 0.04f

        val probs = FloatArray(numFrames)
        for (f in 0 until numFrames) {
            val base = f * WINDOW_SAMPLES
            var sumVocalSq = 0.0
            var sumFormantSq = 0.0
            var sumFullSq = 0.0
            for (i in 0 until WINDOW_SAMPLES) {
                val mono = mono16k[base + i]
                val hp = hpAlpha * (hpPrevOut + mono - hpPrevIn)
                hpPrevIn = mono
                hpPrevOut = hp
                lpOut += lpAlpha * (hp - lpOut)

                val fHp = fHpAlpha * (fHpPrevOut + mono - fHpPrevIn)
                fHpPrevIn = mono
                fHpPrevOut = fHp
                fLpOut += fLpAlpha * (fHp - fLpOut)

                sumVocalSq += (lpOut * lpOut).toDouble()
                sumFormantSq += (fLpOut * fLpOut).toDouble()
                sumFullSq += (mono * mono).toDouble()
            }
            val vocalNorm = (sqrt(sumVocalSq / WINDOW_SAMPLES).toFloat() * 4.2f).coerceIn(0f, 1f)
            val formantNorm = (sqrt(sumFormantSq / WINDOW_SAMPLES).toFloat() * 5.0f).coerceIn(0f, 1f)
            val fullNorm = (sqrt(sumFullSq / WINDOW_SAMPLES).toFloat() * 3.0f).coerceIn(0f, 1f)

            smoothedVocal = smoothedVocal * 0.65f + vocalNorm * 0.35f
            smoothedFormant = smoothedFormant * 0.65f + formantNorm * 0.35f
            smoothedFull = smoothedFull * 0.70f + fullNorm * 0.30f

            if (smoothedFormant < noiseFloor * 1.4f) {
                noiseFloor = (noiseFloor * 0.96f + smoothedFormant * 0.04f).coerceIn(0.02f, 0.25f)
            }
            val formantRatio = (smoothedFormant / (smoothedFull + 0.05f)).coerceIn(0f, 1.5f)
            val modulationFlux = abs(smoothedVocal - prevVocal)
            prevVocal = smoothedVocal

            val aboveFloor = ((smoothedVocal - noiseFloor) / (1f - noiseFloor)).coerceIn(0f, 1f)
            probs[f] = (
                aboveFloor * 0.55f +
                    (formantRatio / 1.2f).coerceIn(0f, 1f) * 0.35f +
                    (modulationFlux * 3f).coerceIn(0f, 0.2f)
                ).coerceIn(0f, 1f)
        }
        return probs
    }

    internal fun fuseVocalProbs(dspProbs: FloatArray, neuralProbs: FloatArray): FloatArray {
        if (neuralProbs.isEmpty()) return dspProbs
        if (dspProbs.isEmpty()) return neuralProbs
        val len = minOf(dspProbs.size, neuralProbs.size)
        return FloatArray(len) { idx ->
            (dspProbs[idx] * 0.40f + neuralProbs[idx] * 0.60f).coerceIn(0f, 1f)
        }
    }


    internal fun fuseMultiModelProbs(
        dspProbs: FloatArray,
        neuralProbs: FloatArray = FloatArray(0),
        umxVocalProbs: FloatArray = FloatArray(0),
    ): FloatArray {
        val hasDsp = dspProbs.isNotEmpty()
        val hasSilero = neuralProbs.isNotEmpty()
        val hasUmx = umxVocalProbs.isNotEmpty()
        if (!hasSilero && !hasUmx) return dspProbs
        if (hasUmx && hasSilero && hasDsp) {
            val len = minOf(dspProbs.size, neuralProbs.size, umxVocalProbs.size)
            return FloatArray(len) { i ->
                (umxVocalProbs[i] * 0.50f + neuralProbs[i] * 0.35f + dspProbs[i] * 0.15f).coerceIn(0f, 1f)
            }
        }
        if (hasUmx && hasDsp) {
            val len = minOf(dspProbs.size, umxVocalProbs.size)
            return FloatArray(len) { i ->
                (umxVocalProbs[i] * 0.75f + dspProbs[i] * 0.25f).coerceIn(0f, 1f)
            }
        }
        if (hasUmx) return umxVocalProbs
        return fuseVocalProbs(dspProbs, neuralProbs)
    }

    internal fun decodeTo44kStereo(path: String, maxSeconds: Int = 135): Pair<FloatArray, FloatArray>? =
        decodeStereoWithExtractor(maxSeconds) { it.setDataSource(path) }

    internal fun decodeUriTo44kStereo(
        context: Context,
        uri: Uri,
        maxSeconds: Int = 135,
    ): Pair<FloatArray, FloatArray>? =
        decodeStereoWithExtractor(maxSeconds) { it.setDataSource(context, uri, null) }

    internal fun decodeCachedTo44kStereo(
        mediaId: String,
        downloadCache: SimpleCache?,
        playerCache: SimpleCache?,
        maxSeconds: Int = 135,
    ): Pair<FloatArray, FloatArray>? {
        val bytes = readCachedAudioBytes(downloadCache, mediaId)
            ?: readCachedAudioBytes(playerCache, mediaId)
            ?: return null
        if (bytes.size < 8_192) return null
        return decodeStereoWithExtractor(maxSeconds) { it.setDataSource(ByteArrayMediaDataSource(bytes)) }
    }

    private fun decodeStereoWithExtractor(
        maxSeconds: Int,
        attach: (MediaExtractor) -> Unit,
    ): Pair<FloatArray, FloatArray>? {
        val extractor = MediaExtractor()
        return try {
            attach(extractor)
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

            val targetRate = 44_100
            val maxSamples = maxSeconds * targetRate
            val outL = FloatArray(maxSamples)
            val outR = FloatArray(maxSamples)
            var outCount = 0
            val ratio = srcRate.toDouble() / targetRate.toDouble()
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
                                val lSample = outBuf.getShort(base + frameIdx * channels * 2).toFloat() / 32768f
                                val rSample = if (channels >= 2) {
                                    outBuf.getShort(base + (frameIdx * channels + 1) * 2).toFloat() / 32768f
                                } else {
                                    lSample
                                }
                                outL[outCount] = lSample
                                outR[outCount] = rSample
                                outCount++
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
                val _ = runCatching { codec.stop() }
                val _ = runCatching { codec.release() }
            }
            if (outCount <= 0) null else outL.copyOf(outCount) to outR.copyOf(outCount)
        } catch (_: Exception) {
            null
        } finally {
            extractor.release()
        }
    }

    internal fun computeHybridProbs16k(
        filesDir: File,
        mono16k: FloatArray,
        useNeural: Boolean,
    ): FloatArray {
        val dsp = scoreDspVocalProbs16k(mono16k)
        if (!useNeural || !isModelDownloaded(filesDir)) return dsp
        val neural = scoreFrames16k(filesDir, mono16k)
        return fuseVocalProbs(dsp, neural)
    }

    internal fun alignLinesWithProbs(
        lines: List<LyricLine>,
        probs: FloatArray,
        frameMs: Float = 32f,
    ): List<LyricLine> {
        if (probs.isEmpty() || lines.isEmpty()) return lines
        return lines.map { line ->
            if (line.isGap || line.words.isEmpty()) return@map line
            val startFrame = (line.timeMs / frameMs).toInt().coerceIn(0, probs.lastIndex)
            val endFrame = (line.endMs / frameMs).toInt().coerceIn(startFrame, probs.lastIndex)
            val frameCount = endFrame - startFrame + 1
            if (frameCount <= 1) return@map line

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
                val newEnd = timeAtRatio(endRatio).coerceAtLeast(newStart + 40L).coerceAtMost(line.endMs)
                val oldWordSpan = (w.endMs - w.startMs).coerceAtLeast(1L).toFloat()
                val newWordSpan = (newEnd - newStart).coerceAtLeast(1L)
                val alignedSyllables = w.syllables.map { syl ->
                    val sStartRatio = ((syl.startMs - w.startMs) / oldWordSpan).coerceIn(0f, 1f)
                    val sEndRatio = ((syl.endMs - w.startMs) / oldWordSpan).coerceIn(sStartRatio, 1f)
                    val sStart = newStart + (newWordSpan * sStartRatio).toLong()
                    val sEnd = (newStart + (newWordSpan * sEndRatio).toLong()).coerceAtLeast(sStart + 15L).coerceAtMost(newEnd)
                    syl.copy(startMs = sStart, endMs = sEnd)
                }
                w.copy(startMs = newStart, endMs = newEnd, syllables = alignedSyllables)
            }
            val resolvedEnd = listOfNotNull(
                line.sungUntilMs,
                alignedWords.last().endMs,
                line.background?.sungUntilMs,
            ).maxOrNull()
            line.copy(words = alignedWords, sungUntilMs = resolvedEnd)
        }
    }

    suspend fun alignFileLines(
        filesDir: File,
        audioPath: String,
        lines: List<LyricLine>,
        maxSeconds: Int = 240,
        useNeural: Boolean = true,
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        if (lines.isEmpty()) return@withContext lines
        val pcm16k = decodeTo16kMono(audioPath, maxSeconds) ?: return@withContext lines
        val probs = computeHybridProbs16k(filesDir, pcm16k, useNeural)
        if (probs.isEmpty()) return@withContext lines
        alignLinesWithProbs(lines, probs)
    }

    internal fun decodeTo16kMono(path: String, maxSeconds: Int): FloatArray? =
        decodeWithExtractor(maxSeconds) { it.setDataSource(path) }

    internal fun decodeUriTo16kMono(context: Context, uri: Uri, maxSeconds: Int): FloatArray? =
        decodeWithExtractor(maxSeconds) { it.setDataSource(context, uri, null) }

    internal fun decodeCachedTo16kMono(
        mediaId: String,
        downloadCache: SimpleCache?,
        playerCache: SimpleCache?,
        maxSeconds: Int = 240,
    ): FloatArray? {
        val bytes = readCachedAudioBytes(downloadCache, mediaId)
            ?: readCachedAudioBytes(playerCache, mediaId)
            ?: return null
        if (bytes.size < 8_192) return null
        return decodeWithExtractor(maxSeconds) { it.setDataSource(ByteArrayMediaDataSource(bytes)) }
    }

    private fun readCachedAudioBytes(cache: SimpleCache?, mediaId: String): ByteArray? {
        cache ?: return null
        return runCatching {
            val spans = cache.getCachedSpans(mediaId).sortedBy { it.position }
            val first = spans.firstOrNull { it.isCached && it.position == 0L } ?: return@runCatching null
            val out = ByteArrayOutputStream()
            var expectedPos = 0L
            val maxBytes = 24 * 1024 * 1024 // Cap at 24 MB contiguous cached audio so full FLAC/Opus tracks align
            val buf = ByteArray(16_384)
            for (span in spans) {
                if (!span.isCached) continue
                if (span.position > expectedPos) break
                val file = span.file ?: break
                if (!file.exists()) break
                val toRead = min(file.length(), (maxBytes - out.size()).toLong()).toInt()
                if (toRead <= 0) break
                file.inputStream().use { input ->
                    var rem = toRead
                    while (rem > 0) {
                        val r = input.read(buf, 0, min(buf.size, rem))
                        if (r <= 0) break
                        out.write(buf, 0, r)
                        rem -= r
                    }
                }
                expectedPos = span.position + span.length
                if (out.size() >= maxBytes) break
            }
            out.toByteArray().takeIf { it.isNotEmpty() && first.file?.exists() == true }
        }.getOrNull()
    }

    private fun decodeWithExtractor(
        maxSeconds: Int,
        attach: (MediaExtractor) -> Unit,
    ): FloatArray? {
        val extractor = MediaExtractor()
        return try {
            attach(extractor)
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
                val _ = runCatching { codec.stop() }
                val _ = runCatching { codec.release() }
            }
            out.copyOf(outCount)
        } catch (_: Exception) {
            null
        } finally {
            extractor.release()
        }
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
