package pushkar.chorus.music.lyrics.synced

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.ml.OnDemandModelManager
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.exp
import kotlin.math.ln

data class MmsDownloadState(
    val isDownloading: Boolean = false,
    val progress: Float = 0f,
    val error: String? = null,
)

/**
 * Strictly optional standalone multilingual CTC forced aligner powered by
 * `onnx-community/mms-300m-1130-forced-aligner-ONNX` (`model_q4.onnx`, ~230 MB).
 *
 * - Completely separate from the core ML Suite (Silero VAD, UMX, BeatThis, SCNet).
 * - Uses exact `vocab.json` token IDs (`<blank>=0`, Latin letters `4..30`).
 * - Includes lightweight Devanagari (Hindi) -> Latin phonetic transliteration.
 * - Chunked 16 kHz inference with overlap keeps memory bounded on mobile devices.
 * - Always returns empty list on any error/missing model so callers fall back cleanly.
 */
object MmsForcedAligner {

    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FRAME_STRIDE_SAMPLES = 320 // 20 ms per CTC frame @ 16 kHz
    private const val FRAME_MS = 20f
    private const val CHUNK_SECONDS = 30
    private const val CHUNK_SAMPLES = CHUNK_SECONDS * TARGET_SAMPLE_RATE
    private const val OVERLAP_SAMPLES = 1 * TARGET_SAMPLE_RATE
    private const val INFERENCE_THREADS = 2
    private const val BLANK_ID = 0

    // Exact mapping from `onnx-community/mms-300m-1130-forced-aligner-ONNX/resolve/main/vocab.json`
    private val VOCAB: Map<Char, Int> = mapOf(
        'a' to 4, 'i' to 5, 'e' to 6, 'n' to 7, 'o' to 8, 'u' to 9,
        't' to 10, 's' to 11, 'r' to 12, 'm' to 13, 'k' to 14, 'l' to 15,
        'd' to 16, 'g' to 17, 'h' to 18, 'y' to 19, 'b' to 20, 'p' to 21,
        'w' to 22, 'c' to 23, 'v' to 24, 'j' to 25, 'z' to 26, 'f' to 27,
        '\'' to 28, 'q' to 29, 'x' to 30,
    )

    // Minimal Devanagari (Hindi) -> Latin transliteration so Hindi plain-text lyrics align cleanly.
    private val DEVANAGARI_MAP: Map<Char, String> = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ं' to "n", 'ँ' to "n", 'ः' to "h",
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "ch", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
    )

    @Volatile
    private var cachedSession: OrtSession? = null
    private val sessionLock = Any()

    private val downloadScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _downloadState = MutableStateFlow(MmsDownloadState())
    val downloadState: StateFlow<MmsDownloadState> = _downloadState.asStateFlow()

    fun modelFile(filesDir: File): File =
        OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.MMS_FA_Q4)

    fun isModelDownloaded(filesDir: File): Boolean =
        OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.MMS_FA_Q4)

    fun downloadedBytes(filesDir: File): Long {
        val f = modelFile(filesDir)
        return if (f.exists()) f.length() else 0L
    }

    fun startDownloadIfMissing(filesDir: File, onFinished: () -> Unit = {}) {
        if (isModelDownloaded(filesDir) || _downloadState.value.isDownloading) {
            onFinished()
            return
        }
        downloadScope.launch {
            _downloadState.value = MmsDownloadState(isDownloading = true, progress = 0f, error = null)
            val ok = OnDemandModelManager.downloadModel(
                filesDir = filesDir,
                spec = OnDemandModelManager.MMS_FA_Q4,
                onProgress = { p ->
                    _downloadState.value = MmsDownloadState(isDownloading = true, progress = p, error = null)
                },
            )
            _downloadState.value = if (ok) {
                MmsDownloadState(isDownloading = false, progress = 1f, error = null)
            } else {
                MmsDownloadState(isDownloading = false, progress = 0f, error = "Download failed")
            }
            onFinished()
        }
    }

    fun deleteModel(filesDir: File) {
        synchronized(sessionLock) {
            val _ = runCatching { cachedSession?.close() }
            cachedSession = null
            OnDemandModelManager.deleteModel(filesDir, OnDemandModelManager.MMS_FA_Q4)
            _downloadState.value = MmsDownloadState()
        }
    }

    private fun getOrCreateSession(filesDir: File): OrtSession? = synchronized(sessionLock) {
        if (OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.MMS_FA_Q4.id)) {
            return@synchronized null
        }
        cachedSession?.let { return@synchronized it }
        val file = modelFile(filesDir)
        if (!file.exists() || file.length() < OnDemandModelManager.MMS_FA_Q4.minExpectedBytes) {
            return@synchronized null
        }
        runCatching {
            OnDemandModelManager.createSafeSession(file, threads = INFERENCE_THREADS).also {
                cachedSession = it
                OnDemandModelManager.clearFailures(OnDemandModelManager.MMS_FA_Q4.id)
            }
        }.onFailure {
            OnDemandModelManager.recordFailure(OnDemandModelManager.MMS_FA_Q4.id)
        }.getOrNull()
    }

    /**
     * Aligns plain-text lyrics against decoded 16 kHz mono PCM using MMS-FA CTC Viterbi.
     * Returns empty list on failure/missing model so callers cleanly fall back.
     */
    suspend fun alignPlainText(
        filesDir: File,
        mono16k: FloatArray,
        rawText: String,
        wordByWord: Boolean = true,
        vocalGuideProbs32ms: FloatArray = FloatArray(0),
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        if (mono16k.size < TARGET_SAMPLE_RATE || rawText.isBlank()) return@withContext emptyList()
        val session = getOrCreateSession(filesDir) ?: return@withContext emptyList()

        val rawLines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("[") }
        if (rawLines.isEmpty()) return@withContext emptyList()

        // Tokenize every line into MMS-FA vocab IDs while preserving word boundaries.
        data class TokenSpan(val lineIdx: Int, val wordIdx: Int, val wordText: String, val tokenIds: IntArray)
        val lineWords = rawLines.map { line -> line.split(Regex("\\s+")).filter { it.isNotBlank() } }
        val wordSpans = mutableListOf<TokenSpan>()
        val flatTokens = mutableListOf<Int>()
        for ((lIdx, words) in lineWords.withIndex()) {
            for ((wIdx, w) in words.withIndex()) {
                val ids = romanizeToTokenIds(w)
                if (ids.isNotEmpty()) {
                    wordSpans.add(TokenSpan(lIdx, wIdx, w, ids))
                    for (id in ids) flatTokens.add(id)
                }
            }
        }
        if (flatTokens.size < 2) return@withContext emptyList()

        val logProbs = runCatching { computeLogProbs(session, mono16k) }
            .onFailure { OnDemandModelManager.recordFailure(OnDemandModelManager.MMS_FA_Q4.id) }
            .getOrNull() ?: return@withContext emptyList()

        val totalFrames = logProbs.size
        if (totalFrames < flatTokens.size) return@withContext emptyList()

        // CTC Viterbi forced alignment over interleaved blank states, optionally guided by
        // the Open-Unmix/Silero 32 ms vocal curve so loud instrumental drops stay on <blank>.
        val tokenArr = flatTokens.toIntArray()
        val tokenFrames = viterbiAlign(logProbs, tokenArr, vocalGuideProbs32ms) ?: return@withContext emptyList()

        // Reconstruct LyricLine + word-level timestamps directly from aligned frames.
        var cursor = 0
        val wordsByLine = Array(rawLines.size) { mutableListOf<LyricWord>() }
        for (span in wordSpans) {
            val startIdx = cursor
            val endIdx = (cursor + span.tokenIds.size - 1).coerceAtLeast(startIdx)
            val wStartMs = (tokenFrames[startIdx] * FRAME_MS).toLong().coerceAtLeast(1L)
            val wEndMs = ((tokenFrames[endIdx] + 1) * FRAME_MS).toLong().coerceAtLeast(wStartMs + 40L)
            wordsByLine[span.lineIdx].add(
                LyricWord(
                    text = span.wordText,
                    startMs = wStartMs,
                    endMs = wEndMs,
                ),
            )
            cursor += span.tokenIds.size
        }

        val result = mutableListOf<LyricLine>()
        var prevEndMs = 0L
        for (lIdx in rawLines.indices) {
            val ws = wordsByLine[lIdx]
            if (ws.isEmpty()) continue
            val lineStart = ws.first().startMs.coerceAtLeast(prevEndMs + 10L)
            val lineEnd = ws.last().endMs.coerceAtLeast(lineStart + 200L)
            prevEndMs = lineEnd
            result.add(
                LyricLine(
                    timeMs = lineStart,
                    text = rawLines[lIdx],
                    sungUntilMs = lineEnd,
                    words = if (wordByWord) ws else emptyList(),
                ),
            )
        }
        result
    }

    private fun computeLogProbs(session: OrtSession, mono16k: FloatArray): List<FloatArray> {
        val env = OrtEnvironment.getEnvironment()
        val inputName = session.inputNames.firstOrNull() ?: "input_values"
        val outFrames = ArrayList<FloatArray>((mono16k.size / FRAME_STRIDE_SAMPLES) + 16)

        var start = 0
        val step = CHUNK_SAMPLES - OVERLAP_SAMPLES
        while (start < mono16k.size) {
            val end = (start + CHUNK_SAMPLES).coerceAtMost(mono16k.size)
            val sliceLen = end - start
            if (sliceLen < FRAME_STRIDE_SAMPLES * 2) break

            val chunk = FloatArray(sliceLen)
            System.arraycopy(mono16k, start, chunk, 0, sliceLen)
            // Zero-mean unit-variance normalize per chunk (matches Wav2Vec2FeatureExtractor).
            var mean = 0.0
            for (v in chunk) mean += v
            mean /= sliceLen
            var variance = 0.0
            for (v in chunk) {
                val d = v - mean
                variance += d * d
            }
            val std = kotlin.math.sqrt(variance / sliceLen).toFloat().coerceAtLeast(1e-5f)
            for (i in chunk.indices) {
                chunk[i] = ((chunk[i] - mean.toFloat()) / std)
            }

            OnnxTensor.createTensor(env, FloatBuffer.wrap(chunk), longArrayOf(1, sliceLen.toLong())).use { tensor ->
                session.run(mapOf(inputName to tensor)).use { outputs ->
                    val outTensor = outputs[0] as? OnnxTensor ?: return@use
                    val shape = outTensor.info.shape
                    if (shape.size != 3) return@use
                    val tLen = shape[1].toInt()
                    val vLen = shape[2].toInt()
                    val buf = outTensor.floatBuffer
                    val skipFrames = if (start == 0) 0 else (OVERLAP_SAMPLES / 2) / FRAME_STRIDE_SAMPLES
                    val keepEnd = if (end >= mono16k.size) tLen else tLen - ((OVERLAP_SAMPLES / 2) / FRAME_STRIDE_SAMPLES)
                    for (t in skipFrames until keepEnd.coerceAtMost(tLen)) {
                        val base = t * vLen
                        val row = FloatArray(vLen)
                        var maxLogit = Float.NEGATIVE_INFINITY
                        for (v in 0 until vLen) {
                            val x = buf.get(base + v)
                            row[v] = x
                            if (x > maxLogit) maxLogit = x
                        }
                        var sumExp = 0.0
                        for (v in 0 until vLen) {
                            sumExp += exp((row[v] - maxLogit).toDouble())
                        }
                        val logNorm = maxLogit + ln(sumExp.coerceAtLeast(1e-12)).toFloat()
                        for (v in 0 until vLen) {
                            row[v] -= logNorm
                        }
                        outFrames.add(row)
                    }
                }
            }
            if (end >= mono16k.size) break
            start += step
        }
        return outFrames
    }

    /**
     * Standard CTC Viterbi forced alignment.
     * Returns the starting emission frame index for each token in [tokens].
     */
    private fun viterbiAlign(
        logProbs: List<FloatArray>,
        tokens: IntArray,
        vocalGuideProbs32ms: FloatArray = FloatArray(0),
    ): IntArray? {
        val nFrames = logProbs.size
        val nTok = tokens.size
        val nStates = nTok * 2 + 1
        if (nFrames < nTok) return null

        val hasGuide = vocalGuideProbs32ms.isNotEmpty()
        fun blankBiasAt(frameIdx: Int): Float {
            if (!hasGuide) return 0f
            val gIdx = ((frameIdx * FRAME_MS) / 32f).toInt().coerceIn(0, vocalGuideProbs32ms.lastIndex)
            return if (vocalGuideProbs32ms[gIdx] < 0.18f) 1.2f else 0f
        }

        val negInf = -1e20f
        var prev = FloatArray(nStates) { negInf }
        val back = Array(nFrames) { ByteArray(nStates) }
        prev[0] = logProbs[0][BLANK_ID] + blankBiasAt(0)
        if (nStates > 1) prev[1] = logProbs[0][tokens[0].coerceIn(0, logProbs[0].lastIndex)]

        for (t in 1 until nFrames) {
            val row = logProbs[t]
            val curr = FloatArray(nStates) { negInf }
            val bp = back[t]
            val bBias = blankBiasAt(t)
            for (s in 0 until nStates) {
                val emitId = if (s % 2 == 0) BLANK_ID else tokens[s / 2].coerceIn(0, row.lastIndex)
                val emit = row[emitId] + if (s % 2 == 0) bBias else 0f
                var best = prev[s]
                var move: Byte = 0
                if (s > 0 && prev[s - 1] > best) {
                    best = prev[s - 1]
                    move = 1
                }
                if (s > 1 && s % 2 == 1 && tokens[s / 2] != tokens[(s / 2) - 1] && prev[s - 2] > best) {
                    best = prev[s - 2]
                    move = 2
                }
                curr[s] = if (best > negInf * 0.5f) best + emit else negInf
                bp[s] = move
            }
            prev = curr
        }

        val lastState = if (prev[nStates - 1] >= prev[nStates - 2]) nStates - 1 else nStates - 2
        if (prev[lastState] <= negInf * 0.5f) return null

        val tokenStartFrames = IntArray(nTok) { nFrames - 1 }
        var state = lastState
        for (t in nFrames - 1 downTo 0) {
            if (state % 2 == 1) {
                tokenStartFrames[state / 2] = t
            }
            val move = back[t][state].toInt()
            state = (state - move).coerceAtLeast(0)
        }
        return tokenStartFrames
    }

    private fun romanizeToTokenIds(word: String): IntArray {
        val sb = StringBuilder(word.length * 2)
        for (ch in word.lowercase()) {
            when {
                ch in VOCAB -> sb.append(ch)
                ch in DEVANAGARI_MAP -> sb.append(DEVANAGARI_MAP[ch])
            }
        }
        val out = ArrayList<Int>(sb.length)
        for (c in sb) {
            VOCAB[c]?.let { out.add(it) }
        }
        return out.toIntArray()
    }
}
