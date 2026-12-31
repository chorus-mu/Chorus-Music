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

object MmsForcedAligner {

    const val ALIGNMENT_VERSION = 2

    private const val TARGET_SAMPLE_RATE = 16_000
    private const val FRAME_STRIDE_SAMPLES = 320 // 20 ms per CTC frame @ 16 kHz
    private const val FRAME_MS = 20f
    private const val CHUNK_SECONDS = 30
    private const val CHUNK_SAMPLES = CHUNK_SECONDS * TARGET_SAMPLE_RATE
    private const val OVERLAP_SAMPLES = 2 * TARGET_SAMPLE_RATE
    private const val INFERENCE_THREADS = 2
    private const val BLANK_ID = 0
    private const val ONSET_LEAD_MS = 20L
    private const val MIN_WORD_MS = 85L
    private const val MAX_WORD_HOLD_MS = 1_600L
    private const val TOKEN_TAIL_CUSHION_MS = 40L

    private val VOCAB: Map<Char, Int> = mapOf(
        'a' to 4, 'i' to 5, 'e' to 6, 'n' to 7, 'o' to 8, 'u' to 9,
        't' to 10, 's' to 11, 'r' to 12, 'm' to 13, 'k' to 14, 'l' to 15,
        'd' to 16, 'g' to 17, 'h' to 18, 'y' to 19, 'b' to 20, 'p' to 21,
        'w' to 22, 'c' to 23, 'v' to 24, 'j' to 25, 'z' to 26, 'f' to 27,
        '\'' to 28, 'q' to 29, 'x' to 30,
    )

    private const val DEVANAGARI_HALANT = '्'
    private const val DEVANAGARI_NUKTA = '़'

    private val DEVANAGARI_VOWELS: Map<Char, String> = mapOf(
        'अ' to "a", 'आ' to "a", 'इ' to "i", 'ई' to "i", 'उ' to "u", 'ऊ' to "u",
        'ऋ' to "ri", 'ए' to "e", 'ऐ' to "ai", 'ओ' to "o", 'औ' to "au",
        'ऑ' to "o", 'ऍ' to "e",
    )

    private val DEVANAGARI_MATRAS: Map<Char, String> = mapOf(
        'ा' to "a", 'ि' to "i", 'ी' to "i", 'ु' to "u", 'ू' to "u",
        'ृ' to "ri", 'े' to "e", 'ै' to "ai", 'ो' to "o", 'ौ' to "au",
        'ॉ' to "o", 'ॅ' to "e",
    )

    private val DEVANAGARI_MODIFIERS: Map<Char, String> = mapOf(
        'ं' to "n", 'ँ' to "n", 'ः' to "h",
    )

    private val DEVANAGARI_CONSONANTS: Map<Char, String> = mapOf(
        'क' to "k", 'ख' to "kh", 'ग' to "g", 'घ' to "gh", 'ङ' to "ng",
        'च' to "ch", 'छ' to "ch", 'ज' to "j", 'झ' to "jh", 'ञ' to "ny",
        'ट' to "t", 'ठ' to "th", 'ड' to "d", 'ढ' to "dh", 'ण' to "n",
        'त' to "t", 'थ' to "th", 'द' to "d", 'ध' to "dh", 'न' to "n",
        'प' to "p", 'फ' to "ph", 'ब' to "b", 'भ' to "bh", 'म' to "m",
        'य' to "y", 'र' to "r", 'ल' to "l", 'व' to "v", 'ळ' to "l",
        'श' to "sh", 'ष' to "sh", 'स' to "s", 'ह' to "h",
        'क़' to "k", 'ख़' to "kh", 'ग़' to "g", 'ज़' to "z", 'ड़' to "d",
        'ढ़' to "dh", 'फ़' to "f",
    )

    private data class TokenAlignment(
        val startFrames: IntArray,
        val endFrames: IntArray,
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

    suspend fun alignPlainText(
        filesDir: File,
        mono16k: FloatArray,
        rawText: String,
        wordByWord: Boolean = true,
        vocalGuideProbs32ms: FloatArray = FloatArray(0),
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        if (mono16k.size < TARGET_SAMPLE_RATE || rawText.isBlank()) return@withContext emptyList()
        val session = getOrCreateSession(filesDir) ?: return@withContext emptyList()

        val parsedLines = PlainTextToTtmlConverter.extractSingableLines(rawText)
        if (parsedLines.isEmpty()) return@withContext emptyList()

        data class TokenSpan(val lineIdx: Int, val wordIdx: Int, val wordText: String, val tokenIds: IntArray)
        val lineWords = parsedLines.map { line -> line.text.split(Regex("\\s+")).filter { it.isNotBlank() } }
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

        val tokenArr = flatTokens.toIntArray()
        val alignment = viterbiAlign(logProbs, tokenArr, vocalGuideProbs32ms) ?: return@withContext emptyList()
        var cursor = 0
        val wordsByLine = Array(parsedLines.size) { mutableListOf<LyricWord>() }
        for (i in wordSpans.indices) {
            val span = wordSpans[i]
            val startIdx = cursor
            val endIdx = (cursor + span.tokenIds.size - 1).coerceAtLeast(startIdx)
            val rawStart = (alignment.startFrames[startIdx] * FRAME_MS).toLong() - ONSET_LEAD_MS
            val wStartMs = rawStart.coerceAtLeast(1L)
            val nextStartMs = if (i + 1 < wordSpans.size) {
                ((alignment.startFrames[endIdx + 1] * FRAME_MS).toLong() - ONSET_LEAD_MS).coerceAtLeast(wStartMs + 40L)
            } else {
                Long.MAX_VALUE
            }
            val rawEnd = ((alignment.endFrames[endIdx] + 1) * FRAME_MS).toLong() + TOKEN_TAIL_CUSHION_MS
            val wEndMs = rawEnd
                .coerceAtLeast(wStartMs + MIN_WORD_MS)
                .coerceAtMost(minOf(wStartMs + MAX_WORD_HOLD_MS, nextStartMs - 10L))
                .coerceAtLeast(wStartMs + 40L)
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
        for (lIdx in parsedLines.indices) {
            val ws = wordsByLine[lIdx]
            if (ws.isEmpty()) continue
            val parsed = parsedLines[lIdx]
            val gapFromPrev = if (prevEndMs > 0L) ws.first().startMs - prevEndMs else Long.MAX_VALUE
            val baseStart = ws.first().startMs.coerceAtLeast(prevEndMs + 10L)
            val lineStart = if (lIdx == 0 || gapFromPrev >= 1_500L) {
                trimLineStartToVocalOnset(
                    candidateStartMs = baseStart,
                    lineEndMs = ws.last().endMs,
                    vocalGuideProbs32ms = vocalGuideProbs32ms,
                ).coerceAtLeast(prevEndMs + 10L)
            } else {
                baseStart
            }
            val trimmedEnd = trimLineEndOnSilence(
                startMs = lineStart,
                candidateEndMs = ws.last().endMs.coerceAtLeast(lineStart + 200L),
                vocalGuideProbs32ms = vocalGuideProbs32ms,
            )
            val lineEnd = trimmedEnd.coerceAtLeast(lineStart + 200L)
            val clampedWords = if (wordByWord) {
                ws.map { w ->
                    val s = w.startMs.coerceIn(lineStart, lineEnd - 20L)
                    val e = w.endMs.coerceIn(s + 20L, lineEnd)
                    w.copy(startMs = s, endMs = e)
                }
            } else {
                emptyList()
            }
            prevEndMs = lineEnd
            result.add(
                LyricLine(
                    timeMs = lineStart,
                    text = parsed.text,
                    sungUntilMs = lineEnd,
                    words = clampedWords,
                    alignment = if (parsed.agent == "v2") LyricAlignment.End else LyricAlignment.Start,
                ),
            )
        }
        result.withBackgroundVocals()
    }

    suspend fun alignSyncedLines(
        filesDir: File,
        mono16k: FloatArray,
        lines: List<LyricLine>,
        vocalGuideProbs32ms: FloatArray = FloatArray(0),
    ): List<LyricLine> = withContext(Dispatchers.Default) {
        if (mono16k.size < TARGET_SAMPLE_RATE || lines.isEmpty()) return@withContext emptyList()
        val session = getOrCreateSession(filesDir) ?: return@withContext emptyList()

        val logProbs = runCatching { computeLogProbs(session, mono16k) }
            .onFailure { OnDemandModelManager.recordFailure(OnDemandModelManager.MMS_FA_Q4.id) }
            .getOrNull() ?: return@withContext emptyList()
        val totalFrames = logProbs.size
        if (totalFrames < 10) return@withContext emptyList()

        var anyImproved = false
        val enhanced = lines.mapIndexed { idx, line ->
            if (line.isGap || line.text.isBlank() || line.timeMs <= 0L) return@mapIndexed line
            if (line.isWordSynced && line.words.size >= 2) return@mapIndexed line

            val rawWords = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
            val spans = rawWords.mapNotNull { w ->
                val ids = romanizeToTokenIds(w)
                if (ids.isEmpty()) null else w to ids
            }
            val flatTokens = spans.flatMap { it.second.toList() }.toIntArray()
            if (flatTokens.size < 2) return@mapIndexed line

            val nextLineTimeMs = lines.drop(idx + 1).firstOrNull { !it.isGap && it.timeMs > line.timeMs }?.timeMs
                ?: (line.sungUntilMs?.takeIf { it > line.timeMs } ?: (line.timeMs + 8_000L))
            val winStartMs = (line.timeMs - 1_200L).coerceAtLeast(0L)
            val winEndMs = (nextLineTimeMs + 400L).coerceAtLeast(winStartMs + 1_000L)
            val fStart = (winStartMs / FRAME_MS).toInt().coerceIn(0, totalFrames - 1)
            val fEnd = (winEndMs / FRAME_MS).toInt().coerceIn(fStart + 1, totalFrames)
            val windowLen = fEnd - fStart
            if (windowLen < flatTokens.size + 2) return@mapIndexed line

            val windowProbs = logProbs.subList(fStart, fEnd)
            val guideSlice = if (vocalGuideProbs32ms.isNotEmpty()) {
                val gStart = (winStartMs / 32L).toInt().coerceIn(0, vocalGuideProbs32ms.lastIndex)
                val gEnd = (winEndMs / 32L).toInt().coerceIn(gStart + 1, vocalGuideProbs32ms.size)
                vocalGuideProbs32ms.copyOfRange(gStart, gEnd)
            } else {
                FloatArray(0)
            }
            val localAlign = viterbiAlign(windowProbs, flatTokens, guideSlice) ?: return@mapIndexed line

            var cursor = 0
            val words = ArrayList<LyricWord>(spans.size)
            for ((i, pair) in spans.withIndex()) {
                val (wText, ids) = pair
                val sIdx = cursor
                val eIdx = (cursor + ids.size - 1).coerceAtLeast(sIdx)
                val wStart = ((fStart + localAlign.startFrames[sIdx]) * FRAME_MS).toLong() - ONSET_LEAD_MS
                val safeStart = wStart.coerceAtLeast(1L)
                val nextStart = if (i + 1 < spans.size) {
                    ((fStart + localAlign.startFrames[eIdx + 1]) * FRAME_MS).toLong() - ONSET_LEAD_MS
                } else {
                    Long.MAX_VALUE
                }
                val rawEnd = ((fStart + localAlign.endFrames[eIdx] + 1) * FRAME_MS).toLong() + TOKEN_TAIL_CUSHION_MS
                val safeEnd = rawEnd
                    .coerceAtLeast(safeStart + MIN_WORD_MS)
                    .coerceAtMost(minOf(safeStart + MAX_WORD_HOLD_MS, nextStart - 10L))
                    .coerceAtLeast(safeStart + 40L)
                words.add(LyricWord(text = wText, startMs = safeStart, endMs = safeEnd))
                cursor += ids.size
            }
            if (words.isEmpty()) return@mapIndexed line
            val lineStart = trimLineStartToVocalOnset(
                candidateStartMs = words.first().startMs,
                lineEndMs = words.last().endMs,
                vocalGuideProbs32ms = vocalGuideProbs32ms,
            )
            val lineEnd = trimLineEndOnSilence(
                startMs = lineStart,
                candidateEndMs = words.last().endMs.coerceAtLeast(lineStart + 200L),
                vocalGuideProbs32ms = vocalGuideProbs32ms,
            ).coerceAtLeast(lineStart + 200L)
            anyImproved = true
            line.copy(
                timeMs = lineStart,
                sungUntilMs = lineEnd,
                words = words.map { w ->
                    val s = w.startMs.coerceIn(lineStart, lineEnd - 20L)
                    val e = w.endMs.coerceIn(s + 20L, lineEnd)
                    w.copy(startMs = s, endMs = e)
                },
            )
        }
        if (anyImproved) enhanced else emptyList()
    }

    private fun trimLineStartToVocalOnset(
        candidateStartMs: Long,
        lineEndMs: Long,
        vocalGuideProbs32ms: FloatArray,
    ): Long {
        if (vocalGuideProbs32ms.isEmpty() || lineEndMs <= candidateStartMs + 250L) return candidateStartMs
        var idx = (candidateStartMs / 32L).toInt().coerceIn(0, vocalGuideProbs32ms.lastIndex)
        val maxIdx = (lineEndMs / 32L).toInt().coerceIn(idx, vocalGuideProbs32ms.lastIndex)
        // If CTC placed a line start inside silence, advance gently to the first active vocal frame.
        var skipped = 0
        while (idx + 1 < maxIdx && vocalGuideProbs32ms[idx] < 0.22f && vocalGuideProbs32ms[idx + 1] < 0.24f) {
            idx++
            skipped++
        }
        return if (skipped >= 3) {
            ((idx * 32L) - 40L).coerceIn(candidateStartMs, (lineEndMs - 200L).coerceAtLeast(candidateStartMs))
        } else {
            candidateStartMs
        }
    }

    private fun trimLineEndOnSilence(
        startMs: Long,
        candidateEndMs: Long,
        vocalGuideProbs32ms: FloatArray,
    ): Long {
        if (vocalGuideProbs32ms.isEmpty() || candidateEndMs <= startMs + 250L) return candidateEndMs
        val startIdx = (startMs / 32L).toInt().coerceIn(0, vocalGuideProbs32ms.lastIndex)
        var endIdx = (candidateEndMs / 32L).toInt().coerceIn(startIdx, vocalGuideProbs32ms.lastIndex)
        var silentRun = 0
        while (endIdx > startIdx + 6 && vocalGuideProbs32ms[endIdx] < 0.16f) {
            silentRun++
            endIdx--
        }
        return if (silentRun >= 5) {
            ((endIdx + 1) * 32L + 120L).coerceIn(startMs + 200L, candidateEndMs)
        } else {
            candidateEndMs
        }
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
                    val leftTrimSamples = if (start == 0) 0 else OVERLAP_SAMPLES / 2
                    val rightTrimSamples = if (end >= mono16k.size) 0 else OVERLAP_SAMPLES / 2
                    val skipFrames = kotlin.math.round(tLen * (leftTrimSamples.toDouble() / sliceLen))
                        .toInt()
                        .coerceIn(0, tLen)
                    val keepEnd = kotlin.math.round(tLen * ((sliceLen - rightTrimSamples).toDouble() / sliceLen))
                        .toInt()
                        .coerceIn(skipFrames, tLen)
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

    private fun findFirstSustainedVocalFrame(
        vocalGuideProbs32ms: FloatArray,
        maxFrame: Int,
        minRunFrames: Int = 3,
        threshold: Float = 0.28f,
        safetyLeadMs: Long = 300L,
    ): Int {
        if (vocalGuideProbs32ms.isEmpty() || maxFrame <= 0) return 0
        var run = 0
        for (g in vocalGuideProbs32ms.indices) {
            if (vocalGuideProbs32ms[g] >= threshold) {
                run++
                if (run >= minRunFrames) {
                    val onsetGuideIdx = (g - minRunFrames + 1).coerceAtLeast(0)
                    val onsetMs = (onsetGuideIdx * 32L - safetyLeadMs).coerceAtLeast(0L)
                    return (onsetMs / FRAME_MS).toInt().coerceIn(0, maxFrame)
                }
            } else {
                run = 0
            }
        }
        return 0
    }

    private fun viterbiAlign(
        logProbs: List<FloatArray>,
        tokens: IntArray,
        vocalGuideProbs32ms: FloatArray = FloatArray(0),
    ): TokenAlignment? {
        val nFrames = logProbs.size
        val nTok = tokens.size
        val nStates = nTok * 2 + 1
        if (nFrames < nTok) return null

        val hasGuide = vocalGuideProbs32ms.isNotEmpty()
        val firstVocalFrame = if (hasGuide) {
            findFirstSustainedVocalFrame(
                vocalGuideProbs32ms = vocalGuideProbs32ms,
                maxFrame = (nFrames - nTok - 2).coerceAtLeast(0),
            )
        } else {
            0
        }

        fun blankBiasAt(frameIdx: Int): Float {
            if (!hasGuide) return 0f
            val gIdx = ((frameIdx * FRAME_MS) / 32f).toInt().coerceIn(0, vocalGuideProbs32ms.lastIndex)
            val p = vocalGuideProbs32ms[gIdx]
            return when {
                p < 0.16f -> 3.2f // Firmly hold <blank> during true instrumental intros/breaks for organic 3-dot gaps.
                p < 0.28f -> 1.4f
                else -> 0f
            }
        }

        val negInf = -1e20f
        var prev = FloatArray(nStates) { negInf }
        val back = Array(nFrames) { ByteArray(nStates) }
        prev[0] = logProbs[0][BLANK_ID] + blankBiasAt(0)
        // Never allow token 0 to lock onto frame 0 during a silent/instrumental intro.
        if (nStates > 1 && (!hasGuide || firstVocalFrame == 0)) {
            prev[1] = logProbs[0][tokens[0].coerceIn(0, logProbs[0].lastIndex)]
        }

        for (t in 1 until nFrames) {
            val row = logProbs[t]
            val curr = FloatArray(nStates) { negInf }
            val bp = back[t]
            val bBias = blankBiasAt(t)
            for (s in 0 until nStates) {
                if (hasGuide && s == 1 && t < firstVocalFrame) continue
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
        val tokenEndFrames = IntArray(nTok) { -1 }
        var state = lastState
        for (t in nFrames - 1 downTo 0) {
            if (state % 2 == 1) {
                val tokIdx = state / 2
                if (tokenEndFrames[tokIdx] < 0) tokenEndFrames[tokIdx] = t
                tokenStartFrames[tokIdx] = t
            }
            val move = back[t][state].toInt()
            state = (state - move).coerceAtLeast(0)
        }
        for (i in 0 until nTok) {
            if (tokenEndFrames[i] < tokenStartFrames[i]) {
                tokenEndFrames[i] = tokenStartFrames[i]
            }
        }
        return TokenAlignment(tokenStartFrames, tokenEndFrames)
    }

    private fun romanizeToTokenIds(word: String): IntArray {
        val chars = word.lowercase().toCharArray()
        val sb = StringBuilder(chars.size * 2)
        var i = 0
        while (i < chars.size) {
            val ch = chars[i]
            when {
                ch in VOCAB -> sb.append(ch)
                ch in DEVANAGARI_VOWELS -> sb.append(DEVANAGARI_VOWELS[ch])
                ch in DEVANAGARI_MATRAS -> sb.append(DEVANAGARI_MATRAS[ch])
                ch in DEVANAGARI_MODIFIERS -> sb.append(DEVANAGARI_MODIFIERS[ch])
                ch == DEVANAGARI_HALANT || ch == DEVANAGARI_NUKTA -> Unit
                ch in DEVANAGARI_CONSONANTS -> {
                    sb.append(DEVANAGARI_CONSONANTS[ch])
                    var look = i + 1
                    while (look < chars.size && chars[look] == DEVANAGARI_NUKTA) look++
                    val next = chars.getOrNull(look)
                    // Append inherent Hindi schwa 'a' unless followed by halant, matra, or word end.
                    if (next != null &&
                        next != DEVANAGARI_HALANT &&
                        next !in DEVANAGARI_MATRAS &&
                        (next in DEVANAGARI_CONSONANTS || next in DEVANAGARI_VOWELS || next in DEVANAGARI_MODIFIERS)
                    ) {
                        sb.append('a')
                    }
                }
            }
            i++
        }
        val out = ArrayList<Int>(sb.length)
        for (c in sb) {
            VOCAB[c]?.let { out.add(it) }
        }
        return out.toIntArray()
    }
}