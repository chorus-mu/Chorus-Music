package pushkar.chorus.music.playback.mix

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Compact cached audio features for one track, extracted once from its intro + outro
 * so Chorus never re-analyzes the same song across sessions.
 */
data class TrackMixFeatures(
    val mediaId: String,
    val bpm: Float,
    val keyCamelot: String,
    val energy: Float,
    val mixInMs: Long,
    val mixOutMs: Long,
    val vocalDensity: Float = 0.5f,
    val isEstimated: Boolean = false,
    val analyzedAt: Long = System.currentTimeMillis(),
)

/**
 * Thread-safe, atomic JSON file-backed cache for [TrackMixFeatures] (`filesDir/mix_features.json`).
 */
@Singleton
class MixFeatureStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val file = File(context.filesDir, FILE_NAME)
    private val memory = ConcurrentHashMap<String, TrackMixFeatures>()

    init {
        load()
    }

    fun get(mediaId: String): TrackMixFeatures? = memory[mediaId]

    fun put(features: TrackMixFeatures) {
        if (features.mediaId.isBlank()) return
        memory[features.mediaId] = features
        persistAsync()
    }

    fun size(): Int = memory.size

    fun clear() {
        memory.clear()
        val _ = runCatching { file.delete() }
    }

    private fun load() {
        if (!file.exists()) return
        val _ = runCatching {
            val root = JSONObject(file.readText())
            val keys = root.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                val obj = root.optJSONObject(id) ?: continue
                memory[id] = TrackMixFeatures(
                    mediaId = id,
                    bpm = obj.optDouble("bpm", 120.0).toFloat(),
                    keyCamelot = obj.optString("key", "8A").ifBlank { "8A" },
                    energy = obj.optDouble("energy", 0.5).toFloat().coerceIn(0f, 1f),
                    mixInMs = obj.optLong("mixInMs", 0L).coerceAtLeast(0L),
                    mixOutMs = obj.optLong("mixOutMs", 0L).coerceAtLeast(0L),
                    vocalDensity = obj.optDouble("vocal", 0.5).toFloat().coerceIn(0f, 1f),
                    isEstimated = obj.optBoolean("est", true),
                    analyzedAt = obj.optLong("at", 0L),
                )
            }
        }
    }

    @Synchronized
    private fun persistAsync() {
        val _ = runCatching {
            val root = JSONObject()
            memory.forEach { (id, f) ->
                root.put(
                    id,
                    JSONObject()
                        .put("bpm", f.bpm.toDouble())
                        .put("key", f.keyCamelot)
                        .put("energy", f.energy.toDouble())
                        .put("mixInMs", f.mixInMs)
                        .put("mixOutMs", f.mixOutMs)
                        .put("vocal", f.vocalDensity.toDouble())
                        .put("est", f.isEstimated)
                        .put("at", f.analyzedAt),
                )
            }
            val tmp = File(file.parentFile, "$FILE_NAME.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }

    companion object {
        private const val FILE_NAME = "mix_features.json"
    }
}
