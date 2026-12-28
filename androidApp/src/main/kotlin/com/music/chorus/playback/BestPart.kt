package pushkar.chorus.music.playback

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * YouTube "Most replayed" intensity curve: 0..1 normalized replay heat per [segmentMs].
 */
data class ReplayHeatmap(
    val segmentMs: Long,
    val intensity: List<Float>,
) {
    val durationMs: Long get() = segmentMs * intensity.size
}

/** A single time-synced lyric line for chorus repetition detection. */
data class BestPartLyricLine(
    val timeMs: Long,
    val text: String,
)

data class BestPartStart(
    val startMs: Long,
    val source: Source,
) {
    enum class Source { HEATMAP, LYRICS, FALLBACK }
}

/**
 * Clean-room detector for a track's "Best Part" (chorus / drop):
 * 1. Prefers the sharpest sustained rise in YouTube's "Most replayed" heatmap.
 * 2. Falls back to the first repeated chorus block in synced LRC lyrics.
 * 3. Snaps cleanly to the nearest preceding lyric line start when available.
 */
object BestPartDetector {
    const val SKIP_HEAD_MS = 5_000L
    const val SKIP_TAIL_MS = 30_000L
    const val MIN_SONG_MS = 60_000L

    private const val MIN_MARKERS = 10
    private const val MIN_RISE = 0.08f
    private const val MIN_LIFT = 0.03f
    private const val SMOOTH_HALF_MS = 4_500.0
    private const val TREND_HALF_MS = 45_000.0
    private const val TREND_FLOOR = 0.05f
    private const val FALLBACK_SHARE = 0.30
    private const val FALLBACK_MIN_MS = 20_000L
    private const val FALLBACK_UNKNOWN_MS = 45_000L

    private val LRC_TAG = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parseHeatmap(root: JsonObject): ReplayHeatmap? {
        val entity = collectByKey(root, "macroMarkersListEntity")
            .filterIsInstance<JsonObject>()
            .firstOrNull {
                ((it["markersList"] as? JsonObject)?.get("markerType") as? JsonPrimitive)?.contentOrNull ==
                    "MARKER_TYPE_HEATMAP"
            } ?: return null

        val markersArray = (entity["markersList"] as? JsonObject)?.get("markers") as? JsonArray ?: return null
        val parsed = markersArray.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val start = (obj["startMillis"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
            val duration = (obj["durationMillis"] as? JsonPrimitive)?.contentOrNull?.toLongOrNull() ?: return@mapNotNull null
            val heat = (obj["intensityScoreNormalized"] as? JsonPrimitive)?.contentOrNull?.toFloatOrNull() ?: return@mapNotNull null
            Triple(start, duration, heat.coerceIn(0f, 1f))
        }.sortedBy { it.first }

        if (parsed.size < MIN_MARKERS) return null
        val seg = parsed.map { it.second }.sorted()[parsed.size / 2]
        if (seg <= 0L) return null
        return ReplayHeatmap(segmentMs = seg, intensity = parsed.map { it.third })
    }

    fun peakMs(heatmap: ReplayHeatmap, durationMs: Long = 0L): Long? {
        val total = durationMs.takeIf { it > 0L } ?: heatmap.durationMs
        val n = heatmap.intensity.size
        if (total < MIN_SONG_MS || n < MIN_MARKERS) return null
        val seg = heatmap.segmentMs

        val half = (SMOOTH_HALF_MS / seg).roundToInt().coerceAtLeast(1)
        val smooth = FloatArray(n) { i ->
            var sum = 0f
            var count = 0
            val from = (i - half).coerceAtLeast(0)
            val to = (i + half).coerceAtMost(n - 1)
            for (j in from..to) {
                sum += heatmap.intensity[j]
                count++
            }
            sum / count
        }

        val wide = (TREND_HALF_MS / seg).roundToInt().coerceAtLeast(3)
        val trend = FloatArray(n) { i ->
            val from = (i - wide).coerceAtLeast(0)
            val to = (i + wide).coerceAtMost(n - 1)
            val slice = (from..to).map { smooth[it] }.sorted()
            slice[slice.size / 2]
        }

        fun rise(i: Int): Float = smooth[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f

        val head = maxOf(SKIP_HEAD_MS, seg * 2)
        val candidates = (0 until n).filter { i ->
            val at = i * seg
            at >= head && at <= total - SKIP_TAIL_MS
        }
        if (candidates.isEmpty()) return null

        val best = candidates.maxByOrNull { rise(it) } ?: return null
        if (rise(best) < MIN_RISE || smooth[best] - trend[best] < MIN_LIFT) return null

        val threshold = rise(best) * 0.5f
        var start = best
        while (start - 1 in candidates && rise(start - 1) >= threshold) start--
        for (i in start..best) {
            if (heatmap.intensity[i] / trend[i].coerceAtLeast(TREND_FLOOR) - 1f >= threshold) {
                return i * seg
            }
        }
        return start * seg
    }

    fun chorusMs(lines: List<BestPartLyricLine>, durationMs: Long): Long? {
        if (durationMs in 1 until MIN_SONG_MS) return null
        val timed = lines.filter { it.timeMs >= 0L && it.text.isNotBlank() }
        if (timed.size < 4) return null

        val normalized = timed.map { it.text.lowercase().filter { ch -> ch.isLetterOrDigit() } }
        val freq = normalized.filter { it.length >= 4 }.groupingBy { it }.eachCount()
        val maxCount = freq.values.maxOrNull() ?: return null
        if (maxCount < 2) return null

        val tailLimit = if (durationMs > 0L) durationMs - SKIP_TAIL_MS else Long.MAX_VALUE
        val firstHit = normalized.indices.firstOrNull { idx ->
            freq[normalized[idx]] == maxCount &&
                timed[idx].timeMs >= SKIP_HEAD_MS &&
                timed[idx].timeMs <= tailLimit
        } ?: return null

        var start = firstHit
        while (start - 1 >= 0) {
            val c = freq[normalized[start - 1]] ?: 0
            if (c < 2 || c < maxCount - 1) break
            if (timed[start - 1].timeMs < SKIP_HEAD_MS || firstHit - start >= 4) break
            start--
        }
        return timed[start].timeMs
    }

    fun snapToLineStart(targetMs: Long, lineStartsMs: List<Long>): Long {
        val hit = lineStartsMs
            .filter { it in (targetMs - 4_000L)..(targetMs + 1_500L) }
            .minByOrNull { abs(it - targetMs) + if (it > targetMs) 1_500L else 0L }
        return if (hit != null) {
            (hit - 250L).coerceAtLeast(0L)
        } else {
            (targetMs - 1_000L).coerceAtLeast(0L)
        }
    }

    fun fallbackMs(durationMs: Long): Long = if (durationMs > 0L) {
        (durationMs * FALLBACK_SHARE).toLong().coerceAtLeast(FALLBACK_MIN_MS)
    } else {
        FALLBACK_UNKNOWN_MS
    }

    fun pick(
        heatmap: ReplayHeatmap?,
        lines: List<BestPartLyricLine>,
        durationMs: Long,
    ): BestPartStart {
        val starts = lines.map { it.timeMs }.filter { it >= 0L }
        heatmap?.let { peakMs(it, durationMs) }?.let { peak ->
            return BestPartStart(snapToLineStart(peak, starts), BestPartStart.Source.HEATMAP)
        }
        chorusMs(lines, durationMs)?.let { chorus ->
            return BestPartStart(snapToLineStart(chorus, starts), BestPartStart.Source.LYRICS)
        }
        val fallback = fallbackMs(durationMs)
        val snappedFallback = if (starts.isNotEmpty()) snapToLineStart(fallback, starts) else fallback
        return BestPartStart(snappedFallback, BestPartStart.Source.FALLBACK)
    }

    fun parseLrcLines(raw: String?): List<BestPartLyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        return buildList {
            for (line in raw.lineSequence()) {
                val matches = LRC_TAG.findAll(line).toList()
                if (matches.isEmpty()) continue
                val text = line.substringAfterLast(']').trim()
                if (text.isBlank()) continue
                for (m in matches) {
                    val mins = m.groupValues[1].toLongOrNull() ?: continue
                    val secs = m.groupValues[2].toLongOrNull() ?: continue
                    val fracRaw = m.groupValues[3]
                    val ms = when (fracRaw.length) {
                        0 -> 0L
                        1 -> fracRaw.toLong() * 100L
                        2 -> fracRaw.toLong() * 10L
                        else -> fracRaw.take(3).toLong()
                    }
                    add(BestPartLyricLine(mins * 60_000L + secs * 1_000L + ms, text))
                }
            }
        }.sortedBy { it.timeMs }
    }

    private const val HEATMAP_CACHE_FILE = "best_part_heatmaps.json"
    private const val MAX_HEATMAP_CACHE_ENTRIES = 500
    private const val HEATMAP_TIMEOUT_MS = 8_000L
    private const val HEATMAP_HIT_TTL_MS = 30L * 24 * 3600 * 1000
    private const val HEATMAP_MISS_TTL_MS = 7L * 24 * 3600 * 1000
    private val YOUTUBE_ID_REGEX = Regex("[A-Za-z0-9_-]{11}")

    @Serializable
    private data class StoredHeatmaps(
        val version: Int = 1,
        val heats: Map<String, StoredHeatmap> = emptyMap(),
    )

    @Serializable
    private data class StoredHeatmap(
        val segmentMs: Long,
        val intensity: List<Float>,
        val fetchedAt: Long,
    ) {
        fun toHeatmap(): ReplayHeatmap? =
            if (segmentMs > 0L && intensity.isNotEmpty()) ReplayHeatmap(segmentMs, intensity) else null
    }

    private val diskLock = Mutex()
    private var cacheFile: File? = null
    private val storedHeatmaps = ConcurrentHashMap<String, StoredHeatmap>()
    private val heatmapJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val heatmapClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    fun isYouTubeId(id: String): Boolean = YOUTUBE_ID_REGEX.matches(id)

    private suspend fun ensureHeatmapCacheLoaded(context: Context) = diskLock.withLock {
        if (cacheFile != null) return@withLock
        val target = File(context.applicationContext.filesDir, HEATMAP_CACHE_FILE)
        cacheFile = target
        withContext(Dispatchers.IO) {
            if (!target.exists()) return@withContext
            runCatching {
                heatmapJson.decodeFromString(StoredHeatmaps.serializer(), target.readText())
            }.onSuccess { loaded ->
                storedHeatmaps.putAll(loaded.heats)
            }.onFailure {
                target.delete()
            }
        }
    }

    private suspend fun saveHeatmapCache() = diskLock.withLock {
        val target = cacheFile ?: return@withLock
        withContext(Dispatchers.IO) {
            runCatching {
                val trimmed = storedHeatmaps.entries
                    .sortedByDescending { it.value.fetchedAt }
                    .take(MAX_HEATMAP_CACHE_ENTRIES)
                    .associate { it.key to it.value }
                target.writeText(
                    heatmapJson.encodeToString(
                        StoredHeatmaps.serializer(),
                        StoredHeatmaps(heats = trimmed),
                    )
                )
            }
        }
    }

    /**
     * Fetches YouTube's "Most replayed" heatmap for [videoId] with disk caching:
     * - Found curves keep for 30 days.
     * - Confirmed "no curve" answers keep for 7 days.
     * - Network errors and timeouts are never cached; stale disk curves are returned when offline.
     */
    suspend fun fetchHeatmap(context: Context, videoId: String): ReplayHeatmap? {
        if (videoId.isBlank() || !isYouTubeId(videoId)) return null
        ensureHeatmapCacheLoaded(context)
        val now = System.currentTimeMillis()
        val cached = storedHeatmaps[videoId]
        if (cached != null) {
            val heat = cached.toHeatmap()
            val ttl = if (heat != null) HEATMAP_HIT_TTL_MS else HEATMAP_MISS_TTL_MS
            if (now - cached.fetchedAt < ttl) return heat
        }

        // Outer Boolean tracks whether the server actually answered (vs. timeout/network failure).
        val response: Pair<Boolean, ReplayHeatmap?> = withTimeoutOrNull(HEATMAP_TIMEOUT_MS) {
            withContext(Dispatchers.IO) {
                try {
                    val body = buildJsonObject {
                        putJsonObject("context") {
                            putJsonObject("client") {
                                put("clientName", "WEB")
                                put("clientVersion", "2.20250101.00.00")
                                put("hl", "en")
                                put("gl", "US")
                            }
                        }
                        put("videoId", videoId)
                    }.toString()
                    val request = Request.Builder()
                        .url("https://www.youtube.com/youtubei/v1/next?prettyPrint=false")
                        .header("Origin", "https://www.youtube.com")
                        .header("Referer", "https://www.youtube.com/")
                        .header("X-YouTube-Client-Name", "1")
                        .header("X-YouTube-Client-Version", "2.20250101.00.00")
                        .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                        .build()
                    heatmapClient.newCall(request).execute().use { resp ->
                        if (!resp.isSuccessful) return@withContext false to null
                        val raw = resp.body.string()
                        val root = heatmapJson.parseToJsonElement(raw) as? JsonObject
                            ?: return@withContext false to null
                        true to parseHeatmap(root)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false to null
                }
            }
        } ?: (false to null)

        if (!response.first) return cached?.toHeatmap()

        val parsed = response.second
        storedHeatmaps[videoId] = StoredHeatmap(
            segmentMs = parsed?.segmentMs ?: 0L,
            intensity = parsed?.intensity.orEmpty(),
            fetchedAt = now,
        )
        saveHeatmapCache()
        return parsed
    }

    private fun collectByKey(element: JsonElement, key: String): List<JsonElement> = buildList {
        fun walk(e: JsonElement) {
            when (e) {
                is JsonObject -> e.forEach { (k, v) ->
                    if (k == key) add(v)
                    walk(v)
                }
                is JsonArray -> e.forEach { walk(it) }
                else -> Unit
            }
        }
        walk(element)
    }
}
