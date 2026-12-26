package pushkar.chorus.music.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object VocalSeparationEngine {

    @Volatile
    private var cachedSession: OrtSession? = null
    private val sessionLock = Any()

    fun modelFile(filesDir: File): File =
        OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.VOCALS_UMXHQ)

    fun isModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.VOCALS_UMXHQ)

    suspend fun downloadModel(
        filesDir: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = OnDemandModelManager.downloadModel(
        filesDir = filesDir,
        spec = OnDemandModelManager.VOCALS_UMXHQ,
        onProgress = onProgress,
    )

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            cachedSession?.close()
            cachedSession = null
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.VOCALS_UMXHQ)
        }
    }

    private fun getOrCreateSession(filesDir: File): OrtSession? = synchronized(sessionLock) {
        cachedSession?.let { return@synchronized it }
        if (OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.VOCALS_UMXHQ.id)) {
            return@synchronized null
        }
        val file = modelFile(filesDir)
        if (!file.exists()) return@synchronized null
        runCatching {
            OnDemandModelManager.createSafeSession(file, threads = 2).also {
                cachedSession = it
                OnDemandModelManager.clearFailures(OnDemandModelManager.VOCALS_UMXHQ.id)
            }
        }.onFailure {
            OnDemandModelManager.recordFailure(OnDemandModelManager.VOCALS_UMXHQ.id)
        }.getOrNull()
    }

    suspend fun computeVocalCurve32ms(
        filesDir: File,
        left44k: FloatArray,
        right44k: FloatArray,
        outputFrameMs: Float = 32f,
        maxChunks: Int = 6,
    ): FloatArray = withContext(Dispatchers.Default) {
        val totalSamples = minOf(left44k.size, right44k.size)
        if (totalSamples < AudioDspTransforms.UMX_FFT_SIZE) return@withContext FloatArray(0)
        val session = getOrCreateSession(filesDir) ?: return@withContext FloatArray(0)

        val env = OrtEnvironment.getEnvironment()
        val totalStftFrames = (totalSamples / AudioDspTransforms.UMX_HOP_SIZE).coerceAtLeast(1)
        val stftFrameMs = (AudioDspTransforms.UMX_HOP_SIZE * 1000f) / 44_100f // ~23.22 ms
        val vocalEnergyPerStft = FloatArray(totalStftFrames)
        val chunkElements = 2 * AudioDspTransforms.UMX_BINS * AudioDspTransforms.UMX_CHUNK_FRAMES
        val chunkBacking = ByteBuffer
            .allocateDirect(chunkElements * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
        val shape = longArrayOf(
            1L,
            2L,
            AudioDspTransforms.UMX_BINS.toLong(),
            AudioDspTransforms.UMX_CHUNK_FRAMES.toLong(),
        )
        val numChunks = ((totalStftFrames + AudioDspTransforms.UMX_CHUNK_FRAMES - 1) / AudioDspTransforms.UMX_CHUNK_FRAMES)
            .coerceAtMost(maxChunks)
        val minBin = (180.0 * AudioDspTransforms.UMX_FFT_SIZE / 44_100.0).toInt().coerceAtLeast(1)
        val maxBin = (4_500.0 * AudioDspTransforms.UMX_FFT_SIZE / 44_100.0).toInt().coerceAtMost(AudioDspTransforms.UMX_BINS - 1)
        val binCount = (maxBin - minBin + 1).coerceAtLeast(1)
        val channelStride = AudioDspTransforms.UMX_BINS * AudioDspTransforms.UMX_CHUNK_FRAMES

        try {
            for (c in 0 until numChunks) {
                val startFrame = c * AudioDspTransforms.UMX_CHUNK_FRAMES
                val mixView = chunkBacking.asFloatBuffer()
                AudioDspTransforms.stftMagnitudeStereoChunk(left44k, right44k, startFrame, mixView)
                OnnxTensor.createTensor(env, chunkBacking.asFloatBuffer(), shape).use { inputTensor ->
                    val inputName = session.inputNames.first()
                    session.run(mapOf(inputName to inputTensor)).use { outputs ->
                        val outBuf = (outputs[0] as OnnxTensor).floatBuffer
                        val validFrames = minOf(AudioDspTransforms.UMX_CHUNK_FRAMES, totalStftFrames - startFrame)
                        for (t in 0 until validFrames) {
                            var mixE = 0f
                            var vocE = 0f
                            for (ch in 0..1) {
                                val chBase = ch * channelStride
                                for (b in minBin..maxBin) {
                                    val idx = chBase + b * AudioDspTransforms.UMX_CHUNK_FRAMES + t
                                    mixE += mixView.get(idx)
                                    vocE += outBuf.get(idx).coerceAtLeast(0f)
                                }
                            }
                            val avgVoc = vocE / (2f * binCount)
                            val ratio = (vocE / (mixE + 1e-4f)).coerceIn(0f, 1.5f)
                            vocalEnergyPerStft[startFrame + t] = avgVoc * 0.55f + ratio * 0.45f
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            OnDemandModelManager.recordFailure(OnDemandModelManager.VOCALS_UMXHQ.id)
            return@withContext FloatArray(0)
        }

        val sorted = vocalEnergyPerStft.copyOf().apply { sort() }
        val p95 = sorted[(sorted.size * 0.95).toInt().coerceIn(0, sorted.lastIndex)].coerceAtLeast(1e-4f)
        val normStft = FloatArray(totalStftFrames) { i -> (vocalEnergyPerStft[i] / p95).coerceIn(0f, 1f) }
        val durationMs = totalStftFrames * stftFrameMs
        val outFrames = (durationMs / outputFrameMs).toInt().coerceAtLeast(1)
        FloatArray(outFrames) { i ->
            val tMs = i * outputFrameMs
            val stftPos = (tMs / stftFrameMs).coerceIn(0f, (totalStftFrames - 1).toFloat())
            val idx = stftPos.toInt()
            val frac = stftPos - idx
            val a = normStft[idx]
            val b = normStft[(idx + 1).coerceAtMost(totalStftFrames - 1)]
            (a + (b - a) * frac).coerceIn(0f, 1f)
        }
    }
}
