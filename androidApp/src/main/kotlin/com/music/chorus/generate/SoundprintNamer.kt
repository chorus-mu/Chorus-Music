package pushkar.chorus.music.generate

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import pushkar.chorus.music.ml.OnDemandModelManager
import pushkar.chorus.music.sync.DEFAULT_SYNC_SERVER_URL
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.LongBuffer
import java.util.Locale
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * 3-tier hybrid Soundprint playlist namer:
 * - Tier 1 (Online, ~200 ms): Calls `sync-server` (`POST /api/soundprint-title`), which securely
 *   proxies to Groq (`llama-3.1-8b-instant`) using a Worker secret (key is NEVER in the APK).
 * - Tier 2 (Offline, ~100 ms): On-demand `all-MiniLM-L6-v2` (int8 ONNX, ~21.9 MB + 226 KB vocab)
 *   matching full playlist semantics, including blended/contrast moods for mixed playlists.
 * - Tier 3 (Fallback): `<ClockWord> <Taste>` if offline before the model finishes downloading.
 */
object SoundprintNamer {
    private const val MAX_SEQ_LEN = 128
    private const val EMBED_DIM = 384
    private const val CACHE_VERSION = 2
    private const val CACHE_FILE_NAME = "candidate_vectors.bin"
    private const val SERVER_TIMEOUT_MS = 4_000

    // Natural, non-generic descriptors ranked semantically against the full playlist embedding.
    private val CANDIDATE_LABELS: List<String> = listOf(
        "Windows Down",
        "Neon Drive",
        "Open Road",
        "Empty Highway",
        "City Lights",
        "Headlights On",
        "Passenger Seat",
        "Rooftop Air",
        "Unsent Letters",
        "Quiet Ache",
        "Soft Goodbyes",
        "Heartache Hours",
        "Faded Polaroids",
        "Miss You Energy",
        "Rain on Glass",
        "Cloudy Balcony",
        "Slow Burn",
        "Quiet Coffee",
        "Paperback Mood",
        "Soft Focus",
        "Warm Light",
        "Golden Hour",
        "Deep Breath",
        "Still Water",
        "Sunlit Room",
        "Unrushed",
        "Daydreaming",
        "Half Asleep",
        "Pillow Talk",
        "Full Volume",
        "No Skips",
        "Main Character",
        "High Voltage",
        "Dance Floor",
        "Electric Air",
        "Peak Energy",
        "Turn It Up",
        "Fast Lane",
        "Pulse Check",
        "Crowd Favorite",
        "Encore Energy",
        "Front Row",
        "Stage Lights",
        "Live Room",
        "Raw Strings",
        "Fireside Acoustic",
        "Unplugged Session",
        "Soft Piano",
        "Vinyl Crackles",
        "Bedroom Indie",
        "Analog Warmth",
        "Heavy Bass",
        "Subway Ride",
        "Concrete Sky",
        "Streetlights",
        "Sidewalk Walk",
        "Airport Gate",
        "Long Flight",
        "Train Window",
        "Sunday Slow",
        "Reset Mode",
        "Fresh Start",
        "First Sip",
        "Second Wind",
        "Easy Going",
        "Pure Nostalgia",
        "Throwback Tape",
        "Memory Lane",
        "Old Favorites",
        "Core Memories",
        "Feel Good",
        "Good Company",
        "Chasing Sunsets",
        "Wildflower",
        "Summer Breeze",
        "Monsoon Mood",
        "Winter Blanket",
        "Starry Ceiling",
        "After Hours",
        "Wide Awake",
        "Overthinking",
        "Quiet Storm",
        "Sweet Escape",
        "Lost in Sound",
        "Locked In",
        "Zero Distractions",
        "Big Feelings",
        "Heart on Sleeve",
        "Hold On Tight",
        "Forever Young",
        "Golden Memories",
        "Carefree",
        "Bold Move",
        "Confident Stride",
        "Dream State",
        "Soft Static",
        // Blended / contrast descriptors for mixed-genre playlists
        "Bittersweet High",
        "Smiling in Rain",
        "Golden Ache",
        "Soft Chaos",
        "Good Cry",
        "Sweet Riot",
        "Bright Shadows",
        "Quiet Triumph",
        "Happy Sad Hours",
        "Loud & Lonely",
        "Warm Static",
        "Halfway Happy",
        "Heavy Heart Light Feet",
        "All Over the Map",
    )

    suspend fun namePlaylist(
        context: Context,
        trackSummaries: List<String>,
        trackTitlesLower: String,
        hour: Int,
        previousTitle: String?,
        onProgress: (String) -> Unit = {},
    ): String = withContext(Dispatchers.IO) {
        val timeWord = clockWord(hour)
        val fallback = tasteFallback(timeWord, trackTitlesLower)

        // Tier 1: Cloud LLM via Chorus sync-server (Groq key stays strictly on the server).
        onProgress("Crafting a custom title...")
        fetchGroqTitleFromServer(timeWord, trackSummaries, previousTitle)?.let { aiTitle ->
            return@withContext aiTitle
        }

        val filesDir = context.applicationContext.filesDir
        val modelReady = OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.MINILM_L6_V2)
        val vocabReady = OnDemandModelManager.isModelDownloaded(filesDir, OnDemandModelManager.MINILM_VOCAB)

        if (!modelReady || !vocabReady) {
            if (OnDemandModelManager.isDisabledByFailures(OnDemandModelManager.MINILM_L6_V2.id)) {
                return@withContext fallback
            }
            onProgress("Preparing smart naming model (one-time)...")
            val okModel = if (modelReady) true else {
                OnDemandModelManager.downloadModel(filesDir, OnDemandModelManager.MINILM_L6_V2)
            }
            val okVocab = if (vocabReady) true else {
                OnDemandModelManager.downloadModel(filesDir, OnDemandModelManager.MINILM_VOCAB)
            }
            if (!okModel || !okVocab) {
                Log.w("SoundprintNamer", "Tier 2 download failed: model=$okModel vocab=$okVocab")
                OnDemandModelManager.recordFailure(OnDemandModelManager.MINILM_L6_V2.id)
                return@withContext fallback
            }
        }

        onProgress("Naming your mix...")
        runCatching {
            val modelFile = OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.MINILM_L6_V2)
            val vocabFile = OnDemandModelManager.modelFile(filesDir, OnDemandModelManager.MINILM_VOCAB)
            val cacheFile = File(modelFile.parentFile, CACHE_FILE_NAME)

            val tokenizer = WordPieceTokenizer.fromFile(vocabFile)
            OnDemandModelManager.createSafeSession(modelFile, threads = 2).use { session ->
                val candidateVectors = loadOrComputeCandidateVectors(cacheFile, session, tokenizer)
                val playlistText = trackSummaries
                    .take(25)
                    .joinToString("; ")
                    .ifBlank { return@withContext fallback }
                val queryVec = embed(session, tokenizer, playlistText) ?: return@withContext fallback

                val ranked = CANDIDATE_LABELS.indices
                    .map { i -> i to cosineDot(queryVec, candidateVectors[i]) }
                    .sortedByDescending { it.second }
                    .take(6)
                    .map { "$timeWord ${CANDIDATE_LABELS[it.first]}" }
                    .filter { !it.equals(previousTitle, ignoreCase = true) }

                ranked.take(3).let { top ->
                    if (top.isNotEmpty()) top[Random.nextInt(top.size)] else fallback
                }
            }
        }.onFailure { e ->
            Log.w("SoundprintNamer", "Tier 2 inference failed: ${e::class.simpleName}: ${e.message}", e)
        }.getOrDefault(fallback)
    }

    private fun fetchGroqTitleFromServer(
        timeWord: String,
        trackSummaries: List<String>,
        previousTitle: String?,
    ): String? {
        if (trackSummaries.isEmpty()) return null
        val conn = runCatching {
            val baseUrl = DEFAULT_SYNC_SERVER_URL
                .replace(Regex("^wss://"), "https://")
                .replace(Regex("^ws://"), "http://")
                .removeSuffix("/ws")
                .trimEnd('/')
            val url = URL("$baseUrl/api/soundprint-title")
            (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = SERVER_TIMEOUT_MS
                readTimeout = SERVER_TIMEOUT_MS
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("User-Agent", "ChorusMusic/Android")
            }
        }.getOrNull() ?: return null

        return try {
            val payload = JSONObject().apply {
                put("timeWord", timeWord)
                put("tracks", JSONArray(trackSummaries.take(25)))
                if (!previousTitle.isNullOrBlank()) put("previousTitle", previousTitle)
            }.toString()
            conn.outputStream.use { out -> out.write(payload.toByteArray(Charsets.UTF_8)) }
            if (conn.responseCode !in 200..299) {
                Log.w("SoundprintNamer", "Tier 1 server HTTP ${conn.responseCode}")
                return null
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val title = JSONObject(body).optString("title").trim()
            title.takeIf { it.length in 3..48 }
        } catch (e: Throwable) {
            Log.w("SoundprintNamer", "Tier 1 server error: ${e::class.simpleName}: ${e.message}")
            null
        } finally {
            conn.disconnect()
        }
    }

    private fun clockWord(hour: Int): String = when (hour) {
        in 6..11 -> "Morning"
        in 12..17 -> "Afternoon"
        in 18..21 -> "Evening"
        else -> "Night"
    }

    private fun tasteFallback(timeWord: String, titlesLower: String): String = when {
        listOf("acoustic", "unplugged", "stripped").any { it in titlesLower } -> "$timeWord Unplugged"
        listOf("slowed", "reverb", "lofi", "lo-fi").any { it in titlesLower } -> "$timeWord Slowed"
        listOf("remix", "party", "dance", "club", "bass").any { it in titlesLower } -> "$timeWord Upbeat"
        listOf("live", "concert", "session").any { it in titlesLower } -> "$timeWord Live"
        else -> "$timeWord Taste"
    }

    private fun loadOrComputeCandidateVectors(
        cacheFile: File,
        session: OrtSession,
        tokenizer: WordPieceTokenizer,
    ): Array<FloatArray> {
        if (cacheFile.exists()) {
            val cached = runCatching {
                DataInputStream(FileInputStream(cacheFile).buffered()).use { input ->
                    val version = input.readInt()
                    val count = input.readInt()
                    val dim = input.readInt()
                    if (version == CACHE_VERSION && count == CANDIDATE_LABELS.size && dim == EMBED_DIM) {
                        Array(count) {
                            FloatArray(dim) { input.readFloat() }
                        }
                    } else {
                        null
                    }
                }
            }.getOrNull()
            if (cached != null) return cached
        }
        val vectors = Array(CANDIDATE_LABELS.size) { idx ->
            embed(session, tokenizer, CANDIDATE_LABELS[idx]) ?: FloatArray(EMBED_DIM)
        }
        try {
            cacheFile.parentFile?.mkdirs()
            DataOutputStream(FileOutputStream(cacheFile).buffered()).use { out ->
                out.writeInt(CACHE_VERSION)
                out.writeInt(vectors.size)
                out.writeInt(EMBED_DIM)
                for (vec in vectors) {
                    for (v in vec) out.writeFloat(v)
                }
            }
        } catch (_: Throwable) {
            // Cache write is best-effort; vectors are still returned for this run.
        }
        return vectors
    }

    private fun embed(
        session: OrtSession,
        tokenizer: WordPieceTokenizer,
        text: String,
    ): FloatArray? {
        val (ids, mask) = tokenizer.encode(text, MAX_SEQ_LEN)
        val env = OrtEnvironment.getEnvironment()
        val shape = longArrayOf(1L, ids.size.toLong())
        val inputs = LinkedHashMap<String, OnnxTensor>()
        return try {
            inputs["input_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape)
            inputs["attention_mask"] = OnnxTensor.createTensor(env, LongBuffer.wrap(mask), shape)
            if ("token_type_ids" in session.inputNames) {
                inputs["token_type_ids"] = OnnxTensor.createTensor(
                    env,
                    LongBuffer.wrap(LongArray(ids.size)),
                    shape,
                )
            }
            session.run(inputs).use { result ->
                val outTensor = result[0] as? OnnxTensor ?: return null
                val outShape = outTensor.info.shape
                if (outShape.size != 3) return null
                val seqLen = outShape[1].toInt()
                val dim = outShape[2].toInt()
                if (seqLen <= 0 || dim <= 0) return null
                val fb = outTensor.floatBuffer ?: return null
                val pooled = FloatArray(dim)
                var validCount = 0f
                for (t in 0 until seqLen) {
                    if (t < mask.size && mask[t] == 1L) {
                        val rowOffset = t * dim
                        for (d in 0 until dim) pooled[d] += fb.get(rowOffset + d)
                        validCount += 1f
                    }
                }
                if (validCount <= 0f) return null
                var normSq = 0f
                for (d in 0 until dim) {
                    pooled[d] /= validCount
                    normSq += pooled[d] * pooled[d]
                }
                val invNorm = if (normSq > 1e-12f) 1f / sqrt(normSq) else 0f
                for (d in 0 until dim) pooled[d] *= invNorm
                pooled
            }
        } finally {
            inputs.values.forEach { tensor ->
                try {
                    tensor.close()
                } catch (_: Throwable) {
                    // Best-effort tensor cleanup.
                }
            }
        }
    }

    private fun cosineDot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        val n = minOf(a.size, b.size)
        for (i in 0 until n) sum += a[i] * b[i]
        return sum
    }

    private class WordPieceTokenizer(private val vocab: Map<String, Int>) {
        private val clsId = vocab["[CLS]"] ?: 101
        private val sepId = vocab["[SEP]"] ?: 102
        private val unkId = vocab["[UNK]"] ?: 100

        fun encode(rawText: String, maxLen: Int): Pair<LongArray, LongArray> {
            val tokens = ArrayList<Int>(maxLen)
            tokens.add(clsId)

            val cleaned = rawText
                .lowercase(Locale.ROOT)
                .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ")
            for (word in cleaned.split(Regex("\\s+"))) {
                if (word.isEmpty()) continue
                if (tokens.size >= maxLen - 1) break
                tokenizeWord(word, tokens, maxLen - 1)
            }
            tokens.add(sepId)

            val ids = LongArray(tokens.size) { tokens[it].toLong() }
            val mask = LongArray(tokens.size) { 1L }
            return ids to mask
        }

        private fun tokenizeWord(word: String, out: MutableList<Int>, limit: Int) {
            if (word in vocab) {
                if (out.size < limit) out.add(vocab.getValue(word))
                return
            }
            var start = 0
            while (start < word.length && out.size < limit) {
                var end = word.length
                var matchId: Int? = null
                while (end > start) {
                    val sub = if (start == 0) word.substring(start, end) else "##${word.substring(start, end)}"
                    val id = vocab[sub]
                    if (id != null) {
                        matchId = id
                        break
                    }
                    end--
                }
                if (matchId == null) {
                    out.add(unkId)
                    return
                }
                out.add(matchId)
                start = end
            }
        }

        companion object {
            fun fromFile(vocabFile: File): WordPieceTokenizer {
                val map = HashMap<String, Int>(32_000)
                vocabFile.bufferedReader().useLines { lines ->
                    lines.forEachIndexed { idx, line ->
                        if (line.isNotEmpty()) map[line] = idx
                    }
                }
                return WordPieceTokenizer(map)
            }
        }
    }
}
