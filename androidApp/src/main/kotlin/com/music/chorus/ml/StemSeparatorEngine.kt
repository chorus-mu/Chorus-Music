package pushkar.chorus.music.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.roundToInt
import kotlin.math.sqrt

object StemSeparatorEngine {

    const val SAMPLE_RATE = 44_100
    const val SEGMENT_SAMPLES = 343_980
    const val FFT_SIZE = 4096
    const val HOP_SIZE = 1024
    const val BINS = FFT_SIZE / 2 + 1 // 2049
    const val CHANNELS = 2
    const val STEMS = 4

    const val DRUMS = 0
    const val BASS = 1
    const val OTHER = 2
    const val VOCALS = 3

    private const val PADDED_SAMPLES = 345_088
    private const val FRAMES = PADDED_SAMPLES / HOP_SIZE + 1

    class StemShares(val values: ByteArray, val frames: Int) {
        fun share(stem: Int, channel: Int, bin: Int, frame: Int): Float =
            (values[((stem * CHANNELS + channel) * BINS + bin) * frames + frame].toInt() and 0xFF) / 255f
    }

    @Volatile
    private var cachedSession: OrtSession? = null
    private val sessionLock = Any()

    fun modelFile(filesDir: File): File =
        OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.STEMS_SCNET)

    fun isModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.STEMS_SCNET)

    suspend fun downloadModel(
        filesDir: File,
        onProgress: (Float) -> Unit = {},
    ): Boolean = OnDemandModelManager.downloadModel(
        filesDir = filesDir,
        spec = OnDemandModelManager.STEMS_SCNET,
        onProgress = onProgress,
    )

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            val _ = runCatching { cachedSession?.close() }
            cachedSession = null
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.STEMS_SCNET)
        }
    }

    fun closeSession() {
        synchronized(sessionLock) {
            val _ = runCatching { cachedSession?.close() }
            cachedSession = null
        }
    }

    private fun getOrCreateSession(filesDir: File, threads: Int): OrtSession? =
        synchronized(sessionLock) {
            cachedSession?.let { return@synchronized it }
            if (OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.STEMS_SCNET.id)) {
                return@synchronized null
            }
            val file = modelFile(filesDir)
            if (!file.exists()) return@synchronized null
            runCatching {
                OnDemandModelManager.createSafeSession(file, threads = threads).also {
                    cachedSession = it
                    OnDemandModelManager.clearFailures(OnDemandModelManager.STEMS_SCNET.id)
                }
            }.onFailure {
                OnDemandModelManager.recordFailure(OnDemandModelManager.STEMS_SCNET.id)
            }.getOrNull()
        }

    suspend fun separate(
        filesDir: File,
        left44k: FloatArray,
        right44k: FloatArray,
        threads: Int = 4,
    ): StemShares? = withContext(Dispatchers.Default) {
        if (left44k.isEmpty() || left44k.size != right44k.size || left44k.size > SEGMENT_SAMPLES) {
            return@withContext null
        }
        val session = getOrCreateSession(filesDir, threads) ?: return@withContext null
        try {
            val count = 4 * BINS * FRAMES
            val backing = ByteBuffer.allocateDirect(count * Float.SIZE_BYTES).order(ByteOrder.nativeOrder())
            val spectrum = backing.asFloatBuffer()
            writeNormalizedStft(left44k, 0, spectrum)
            writeNormalizedStft(right44k, 1, spectrum)

            var sum = 0.0
            for (i in 0 until count) sum += spectrum.get(i)
            val mean = (sum / count).toFloat()
            var sq = 0.0
            for (i in 0 until count) {
                val d = spectrum.get(i) - mean
                sq += d * d
            }
            val std = sqrt(sq / (count - 1)).toFloat()
            val invStd = 1f / (1e-5f + std)
            for (i in 0 until count) {
                spectrum.put(i, (spectrum.get(i) - mean) * invStd)
            }

            val env = OrtEnvironment.getEnvironment()
            val shape = longArrayOf(1L, 4L, BINS.toLong(), FRAMES.toLong())
            OnnxTensor.createTensor(env, backing.asFloatBuffer(), shape).use { tensor ->
                val inputName = session.inputNames.first()
                session.run(mapOf(inputName to tensor)).use { outputs ->
                    val out = (outputs[0] as OnnxTensor).floatBuffer
                    val validFrames = (left44k.size - 1) / HOP_SIZE + 1
                    computeShares(out, mean, std, validFrames)
                }
            }
        } catch (_: Throwable) {
            OnDemandModelManager.recordFailure(OnDemandModelManager.STEMS_SCNET.id)
            null
        }
    }

    private fun writeNormalizedStft(samples: FloatArray, channel: Int, into: FloatBuffer) {
        val half = FFT_SIZE / 2
        val padded = FloatArray(PADDED_SAMPLES + FFT_SIZE)
        fun sampleAt(i: Int) = if (i < samples.size) samples[i] else 0f
        for (i in 0 until PADDED_SAMPLES) padded[half + i] = sampleAt(i)
        for (i in 1..half) {
            padded[half - i] = sampleAt(i)
            padded[half + PADDED_SAMPLES - 1 + i] = sampleAt(PADDED_SAMPLES - 1 - i)
        }
        val real = FloatArray(FFT_SIZE)
        val imag = FloatArray(FFT_SIZE)
        val norm = 1f / sqrt(FFT_SIZE.toFloat())
        val realBase = (2 * channel) * BINS * FRAMES
        val imagBase = (2 * channel + 1) * BINS * FRAMES

        for (frame in 0 until FRAMES) {
            padded.copyInto(real, 0, frame * HOP_SIZE, frame * HOP_SIZE + FFT_SIZE)
            imag.fill(0f)
            AudioDspTransforms.fftInPlace(real, imag)
            for (bin in 0 until BINS) {
                into.put(realBase + bin * FRAMES + frame, real[bin] * norm)
                into.put(imagBase + bin * FRAMES + frame, imag[bin] * norm)
            }
        }
    }

    private fun computeShares(out: FloatBuffer, mean: Float, std: Float, frames: Int): StemShares {
        val values = ByteArray(STEMS * CHANNELS * BINS * frames)
        val power = FloatArray(STEMS)
        for (channel in 0 until CHANNELS) {
            for (bin in 0 until BINS) {
                for (frame in 0 until frames) {
                    var total = 0f
                    for (stem in 0 until STEMS) {
                        val re = out.get(((stem * 4 + 2 * channel) * BINS + bin) * FRAMES + frame) * std + mean
                        val im = out.get(((stem * 4 + 2 * channel + 1) * BINS + bin) * FRAMES + frame) * std + mean
                        power[stem] = re * re + im * im
                        total += power[stem]
                    }
                    for (stem in 0 until STEMS) {
                        val share = if (total > 0f) power[stem] / total else 0.25f
                        values[((stem * CHANNELS + channel) * BINS + bin) * frames + frame] =
                            (share * 255f).roundToInt().coerceIn(0, 255).toByte()
                    }
                }
            }
        }
        return StemShares(values, frames)
    }
}
