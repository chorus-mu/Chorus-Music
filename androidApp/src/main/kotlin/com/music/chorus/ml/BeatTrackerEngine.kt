package pushkar.chorus.music.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.abs

data class BeatAnalysisResult(
    val beatTimesMs: LongArray = LongArray(0),
    val downbeatTimesMs: LongArray = LongArray(0),
    val bpm: Float = 0f,
) {
    val isValid: Boolean get() = beatTimesMs.size >= 4
}

object BeatTrackerEngine {

    private const val CHUNK_FRAMES = 1500
    private const val BORDER_FRAMES = 6
    private const val INFERENCE_THREADS = 2

    @Volatile
    private var cachedSession: OrtSession? = null
    @Volatile
    private var cachedModelId: String? = null
    @Volatile
    private var cachedMelSession: OrtSession? = null
    private val sessionLock = Any()

    fun modelFile(filesDir: File): File =
        OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.BEAT_THIS)

    fun isModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.BEAT_THIS)

    fun isAnyModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.BEAT_THIS) ||
            OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.BEAT_THIS_SMALL)

    suspend fun downloadModel(
        filesDir: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = OnDemandModelManager.downloadModel(
        filesDir = filesDir,
        spec = OnDemandModelManager.BEAT_THIS,
        onProgress = onProgress,
    )

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            val _ = runCatching { cachedSession?.close() }
            val _ = runCatching { cachedMelSession?.close() }
            cachedSession = null
            cachedMelSession = null
            cachedModelId = null
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.BEAT_THIS)
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.BEAT_THIS_SMALL)
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.MEL_SPECTROGRAM)
        }
    }

    private fun resolveActiveSpec(filesDir: File): OnDemandModelSpec? = when {
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.BEAT_THIS) &&
            !OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.BEAT_THIS.id) ->
            OnDemandModelManager.BEAT_THIS
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.BEAT_THIS_SMALL) &&
            !OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.BEAT_THIS_SMALL.id) ->
            OnDemandModelManager.BEAT_THIS_SMALL
        else -> null
    }

    private fun getOrCreateSession(filesDir: File, spec: OnDemandModelSpec): OrtSession? =
        synchronized(sessionLock) {
            if (cachedModelId == spec.id) {
                cachedSession?.let { return@synchronized it }
            }
            val _ = runCatching { cachedSession?.close() }
            cachedSession = null
            cachedModelId = null

            val file = OnDemandModelManager.modelFile(filesDir, spec)
            if (!file.exists()) return@synchronized null
            runCatching {
                OnDemandModelManager.createSafeSession(file, threads = INFERENCE_THREADS).also {
                    cachedSession = it
                    cachedModelId = spec.id
                    OnDemandModelManager.clearFailures(spec.id)
                }
            }.onFailure {
                OnDemandModelManager.recordFailure(spec.id)
            }.getOrNull()
        }

    private fun getOrCreateMelSession(filesDir: File): OrtSession? = synchronized(sessionLock) {
        cachedMelSession?.let { return@synchronized it }
        if (!OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.MEL_SPECTROGRAM)) {
            return@synchronized null
        }
        val file = OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.MEL_SPECTROGRAM)
        runCatching {
            OnDemandModelManager.createSafeSession(file, threads = INFERENCE_THREADS).also {
                cachedMelSession = it
            }
        }.getOrNull()
    }

    private fun computeSpectrogram(
        filesDir: File,
        spec: OnDemandModelSpec,
        mono22k: FloatArray,
    ): Pair<Int, FloatArray> {
        if (spec.id == OnDemandModelManager.BEAT_THIS_SMALL.id) {
            val melSession = getOrCreateMelSession(filesDir)
            if (melSession != null) {
                val env = OrtEnvironment.getEnvironment()
                val inputName = melSession.inputNames.first()
                val result = runCatching {
                    OnnxTensor.createTensor(
                        env,
                        FloatBuffer.wrap(mono22k),
                        longArrayOf(1L, mono22k.size.toLong()),
                    ).use { input ->
                        melSession.run(mapOf(inputName to input)).use { out ->
                            val buf = (out[0] as OnnxTensor).floatBuffer
                            val data = FloatArray(buf.remaining()) { buf.get(it) }
                            val frames = data.size / AudioDspTransforms.BEAT_MEL_BINS
                            frames to data
                        }
                    }
                }.getOrNull()
                if (result != null && result.first > 0) return result
            }
        }
        return AudioDspTransforms.logMelSpectrogram(mono22k)
    }

    suspend fun analyzeBeats22k(
        filesDir: File,
        mono22k: FloatArray,
    ): BeatAnalysisResult = withContext(Dispatchers.Default) {
        val spec = resolveActiveSpec(filesDir) ?: return@withContext BeatAnalysisResult()
        val session = getOrCreateSession(filesDir, spec) ?: return@withContext BeatAnalysisResult()
        val (frames, mel) = computeSpectrogram(filesDir, spec, mono22k)
        if (frames < 50 || mel.isEmpty()) return@withContext BeatAnalysisResult()

        val env = OrtEnvironment.getEnvironment()
        val inputName = session.inputNames.first()
        val mels = AudioDspTransforms.BEAT_MEL_BINS
        val beatLogits = FloatArray(frames) { -1000f }
        val downbeatLogits = FloatArray(frames) { -1000f }
        val stride = CHUNK_FRAMES - 2 * BORDER_FRAMES

        try {
            var start = 0
            while (start < frames) {
                val length = minOf(CHUNK_FRAMES, frames - start)
                if (length <= 2 * BORDER_FRAMES && start > 0) break

                val chunk = mel.copyOfRange(start * mels, (start + length) * mels)
                val shape = longArrayOf(1L, length.toLong(), mels.toLong())
                OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), shape).use { inputTensor ->
                    session.run(mapOf(inputName to inputTensor)).use { outputs ->
                        val beatBuf = (outputs[0] as OnnxTensor).floatBuffer
                        val downbeatBuf = (outputs[1] as OnnxTensor).floatBuffer
                        val keepFrom = if (start == 0) 0 else BORDER_FRAMES
                        val keepTo = if (start + length >= frames) length else length - BORDER_FRAMES
                        for (i in keepFrom until keepTo) {
                            val target = start + i
                            if (target >= frames) break
                            if (i < beatBuf.remaining()) beatLogits[target] = beatBuf.get(i)
                            if (i < downbeatBuf.remaining()) downbeatLogits[target] = downbeatBuf.get(i)
                        }
                    }
                }
                if (start + length >= frames) break
                start += stride
            }

            val beats = AudioDspTransforms.pickRefinedPeakTimesMs(
                logits = beatLogits,
                frameMs = 20f,
                minSeparationMs = 220L,
            )
            val rawDownbeats = AudioDspTransforms.pickRefinedPeakTimesMs(
                logits = downbeatLogits,
                frameMs = 20f,
                minSeparationMs = 800L,
            )
            val downbeats = AudioDspTransforms.snapDownbeatsToBeats(beats, rawDownbeats)
            BeatAnalysisResult(
                beatTimesMs = beats,
                downbeatTimesMs = downbeats,
                bpm = estimateBpm(beats),
            )
        } catch (_: Throwable) {
            OnDemandModelManager.recordFailure(spec.id)
            BeatAnalysisResult()
        }
    }

    fun resample16kTo22k(mono16k: FloatArray): FloatArray {
        if (mono16k.isEmpty()) return FloatArray(0)
        val ratio = 16_000.0 / AudioDspTransforms.BEAT_SAMPLE_RATE.toDouble()
        val outLen = ((mono16k.size / ratio).toInt()).coerceAtLeast(1)
        val last = mono16k.lastIndex
        return FloatArray(outLen) { i ->
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, last)
            val next = (idx + 1).coerceAtMost(last)
            val frac = (srcPos - idx).toFloat()
            mono16k[idx] + (mono16k[next] - mono16k[idx]) * frac
        }
    }

    fun snapToNearestAnchor(
        timeMs: Long,
        anchorsMs: LongArray,
        maxShiftMs: Long = 350L,
    ): Long {
        if (anchorsMs.isEmpty()) return timeMs
        var best = timeMs
        var bestDist = Long.MAX_VALUE
        for (a in anchorsMs) {
            val d = abs(a - timeMs)
            if (d < bestDist) {
                bestDist = d
                best = a
            }
            if (a > timeMs + maxShiftMs) break
        }
        return if (bestDist <= maxShiftMs) best else timeMs
    }

    private fun estimateBpm(beatsMs: LongArray): Float {
        if (beatsMs.size < 3) return 0f
        val intervals = LongArray(beatsMs.size - 1) { i -> beatsMs[i + 1] - beatsMs[i] }
            .filter { it in 280L..1_200L }
            .sorted()
        if (intervals.isEmpty()) return 0f
        val medianMs = intervals[intervals.size / 2]
        return (60_000f / medianMs.toFloat()).coerceIn(55f, 210f)
    }
}
