package pushkar.chorus.music.ml

import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class OnDemandModelSpec(
    val id: String,
    val relativeDir: String,
    val fileName: String,
    val downloadUrl: String,
    val minExpectedBytes: Long,
    val expectedSha256: String? = null,
    val readTimeoutMs: Int = 60_000,
    val fallbackDownloadUrls: List<String> = emptyList(),
) {
    fun candidateUrls(): List<String> =
        (listOf(downloadUrl) + fallbackDownloadUrls).filter { it.isNotBlank() }.distinct()
}


object OnDemandModelManager {

    val SILERO_VAD = OnDemandModelSpec(
        id = "silero_vad",
        relativeDir = "models/lyrics_aligner",
        fileName = "silero_vad.onnx",
        downloadUrl = "https://github.com/snakers4/silero-vad/raw/master/src/silero_vad/data/silero_vad.onnx",
        minExpectedBytes = 1_000_000L,
        expectedSha256 = "f6f4407b41e05e277e7f5cfd9b9ae957b1dfe763c6076a934734c0b448e09b31",
        readTimeoutMs = 45_000,
    )

    val VOCALS_UMXHQ = OnDemandModelSpec(
        id = "vocals_umxhq",
        relativeDir = "models/vocals_umxhq",
        fileName = "vocals_umxhq_int8.onnx",
        downloadUrl = "https://github.com/kushagrasinghx/BitChord/raw/main/app/src/main/assets/vocals_umxhq_int8.onnx",
        minExpectedBytes = 8_500_000L,
        expectedSha256 = "a2be987b55a29bc149d3a6ae99b08175d81f85ee292a8ea21f96c3a473bc94cb",
        readTimeoutMs = 90_000,
        fallbackDownloadUrls = listOf(
            "https://github.com/TeamBitChord/BitChord/releases/latest/download/model_vocals_umxhq_int8.onnx",
        ),
    )

    val BEAT_THIS = OnDemandModelSpec(
        id = "beat_this",
        relativeDir = "models/beat_this",
        fileName = "beat_this_final0_q8.onnx",
        downloadUrl = "https://github.com/kushagrasinghx/BitChord/raw/main/app/src/main/assets/beat_this_final0_q8.onnx",
        minExpectedBytes = 22_000_000L,
        expectedSha256 = "7801f9c1adfd5ff193f37ececa3320bf1fda1ddee2bf7de341cea4c25ffd0acd",
        readTimeoutMs = 120_000,
        fallbackDownloadUrls = listOf(
            "https://github.com/TeamBitChord/BitChord/releases/latest/download/model_beat_this_final0_q8.onnx",
        ),
    )

    val BEAT_THIS_SMALL = OnDemandModelSpec(
        id = "beat_this_small",
        relativeDir = "models/beat_this",
        fileName = "beat_this_small.onnx",
        downloadUrl = "",
        minExpectedBytes = 10_000_000L,
        expectedSha256 = "1138c0f1ff13b392accc703819fc85044a2a3cfe5bfc5b68a42ef6287e546354",
        readTimeoutMs = 90_000,
    )

    val MEL_SPECTROGRAM = OnDemandModelSpec(
        id = "mel_spectrogram",
        relativeDir = "models/beat_this",
        fileName = "mel_spectrogram.onnx",
        downloadUrl = "",
        minExpectedBytes = 250_000L,
        expectedSha256 = "f8581e3661590d690a467a1d4ba57d789f45683a289d7280d53a9eec774675b5",
        readTimeoutMs = 45_000,
    )

    val STEMS_SCNET = OnDemandModelSpec(
        id = "stems_scnet",
        relativeDir = "models/stems_scnet",
        fileName = "stems_scnet_q8.onnx",
        downloadUrl = "https://github.com/TeamBitChord/BitChord/releases/latest/download/model_stems_scnet_q8.onnx",
        minExpectedBytes = 26_000_000L,
        expectedSha256 = "2b7ea1b451dc18a4c51d25ffbd4e4b3d4570bd9a1798425ba421f05b29abede5",
        readTimeoutMs = 150_000,
    )

    // Strictly optional standalone multilingual CTC forced aligner (~230 MB q4 ONNX).
    // Intentionally omitted from ALL_MODELS / Core ML Suite so users only download it if they toggle it ON.
    val MMS_FA_Q4 = OnDemandModelSpec(
        id = "mms_fa_q4",
        relativeDir = "models/mms_fa",
        fileName = "model_q4.onnx",
        downloadUrl = "https://huggingface.co/onnx-community/mms-300m-1130-forced-aligner-ONNX/resolve/main/onnx/model_q4.onnx",
        minExpectedBytes = 200_000_000L,
        expectedSha256 = null,
        readTimeoutMs = 300_000,
    )

    // Strictly on-demand inside Soundprint (intentionally omitted from ALL_MODELS / Settings UI).
    val MINILM_L6_V2 = OnDemandModelSpec(
        id = "soundprint_minilm_l6_v2",
        relativeDir = "models/soundprint_namer",
        fileName = "model_quantized.onnx",
        downloadUrl = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/onnx/model_quantized.onnx",
        minExpectedBytes = 20_000_000L,
        expectedSha256 = null,
        readTimeoutMs = 150_000,
    )

    val MINILM_VOCAB = OnDemandModelSpec(
        id = "soundprint_minilm_vocab",
        relativeDir = "models/soundprint_namer",
        fileName = "vocab.txt",
        downloadUrl = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/vocab.txt",
        minExpectedBytes = 200_000L,
        expectedSha256 = null,
        readTimeoutMs = 45_000,
    )

    val ALL_MODELS: List<OnDemandModelSpec> = listOf(
        SILERO_VAD,
        VOCALS_UMXHQ,
        BEAT_THIS,
        BEAT_THIS_SMALL,
        MEL_SPECTROGRAM,
        STEMS_SCNET,
    )

    private const val MAX_CONSECUTIVE_FAILURES = 3
    private val failureCounts = ConcurrentHashMap<String, Int>()

    fun modelFile(filesDir: File, spec: OnDemandModelSpec): File =
        File(File(filesDir, spec.relativeDir), spec.fileName)

    fun isModelDownloaded(filesDir: File, spec: OnDemandModelSpec): Boolean {
        val file = modelFile(filesDir, spec)
        return file.exists() && file.length() >= spec.minExpectedBytes
    }

    fun isDisabledByFailures(modelId: String): Boolean =
        (failureCounts[modelId] ?: 0) >= MAX_CONSECUTIVE_FAILURES

    fun recordFailure(modelId: String) {
        failureCounts.compute(modelId) { _, count -> (count ?: 0) + 1 }
    }

    fun clearFailures(modelId: String) {
        failureCounts.remove(modelId)
    }

    fun totalDownloadedBytes(filesDir: File, specs: List<OnDemandModelSpec>): Long =
        specs.sumOf { spec ->
            val f = modelFile(filesDir, spec)
            if (f.exists()) f.length() else 0L
        }

    fun deleteModel(filesDir: File, spec: OnDemandModelSpec): Boolean {
        val file = modelFile(filesDir, spec)
        val tmp = File(file.parentFile, "${spec.fileName}.tmp")
        if (tmp.exists()) tmp.delete()
        clearFailures(spec.id)
        return !file.exists() || file.delete()
    }

    fun createSafeSession(file: File, threads: Int = 2): OrtSession {
        val env = OrtEnvironment.getEnvironment()
        fun open(level: OrtSession.SessionOptions.OptLevel): OrtSession {
            OrtSession.SessionOptions().use { opts ->
                opts.setIntraOpNumThreads(threads.coerceAtLeast(1))
                opts.setOptimizationLevel(level)
                opts.setCPUArenaAllocator(false)
                opts.setMemoryPatternOptimization(false)
                opts.addConfigEntry("session.intra_op.allow_spinning", "0")
                opts.addConfigEntry("session.inter_op.allow_spinning", "0")
                if (threads > 2) {
                    opts.addConfigEntry("session.dynamic_block_base", "4")
                }
                return env.createSession(file.absolutePath, opts)
            }
        }
        return runCatching { open(OrtSession.SessionOptions.OptLevel.ALL_OPT) }
            .recoverCatching { open(OrtSession.SessionOptions.OptLevel.BASIC_OPT) }
            .getOrThrow()
    }

    suspend fun downloadModel(
        filesDir: File,
        spec: OnDemandModelSpec,
        onProgress: (Float) -> Unit = {},
    ): Boolean = withContext(Dispatchers.IO) {
        val urls = spec.candidateUrls()
        if (urls.isEmpty()) return@withContext false
        for (url in urls) {
            if (downloadFromUrl(filesDir, spec, url, onProgress)) {
                return@withContext true
            }
        }
        false
    }

    private fun downloadFromUrl(
        filesDir: File,
        spec: OnDemandModelSpec,
        downloadUrl: String,
        onProgress: (Float) -> Unit,
    ): Boolean {
        val target = modelFile(filesDir, spec)
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${spec.fileName}.tmp")
        if (tmp.exists()) tmp.delete()

        val conn = runCatching {
            (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = spec.readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "ChorusMusic/Android")
            }
        }.getOrNull() ?: return false

        return try {
            conn.connect()
            if (conn.responseCode !in 200..299) return false

            val contentLength = conn.contentLengthLong
            val progressTotal = contentLength.coerceAtLeast(spec.minExpectedBytes)
            var downloaded = 0L

            conn.inputStream.use { input ->
                FileOutputStream(tmp).use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                        downloaded += read
                        onProgress((downloaded.toFloat() / progressTotal).coerceIn(0f, 1f))
                    }
                    out.fd.sync()
                }
            }

            if (downloaded < spec.minExpectedBytes) return false
            if (contentLength > 0L && downloaded != contentLength) return false

            val expectedHash = spec.expectedSha256
            if (!expectedHash.isNullOrBlank()) {
                val actualHash = sha256Hex(tmp)
                if (!actualHash.equals(expectedHash.trim(), ignoreCase = true)) {
                    return false
                }
            }

            val moved = replaceFile(tmp, target)
            if (moved) {
                clearFailures(spec.id)
                onProgress(1f)
            }
            moved
        } catch (_: Throwable) {
            false
        } finally {
            conn.disconnect()
            if (tmp.exists()) tmp.delete()
        }
    }

    internal fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun replaceFile(source: File, target: File): Boolean {
        if (target.exists() && !target.delete()) return false
        if (source.renameTo(target)) return true
        return runCatching {
            source.copyTo(target, overwrite = true)
            source.delete()
            target.exists() && target.length() > 0L
        }.getOrDefault(false)
    }
}
