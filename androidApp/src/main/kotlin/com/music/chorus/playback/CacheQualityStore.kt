package pushkar.chorus.music.playback

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import pushkar.chorus.music.constants.AudioQuality
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

data class CachedQualityInfo(
    val quality: AudioQuality,
    val itag: Int,
    val bitrate: Int,
)

/**
 * Tracks the [AudioQuality] tier stored in `@PlayerCache` per mediaId so
 * low-bitrate mobile-data streams can be transparently upgraded on Wi-Fi / HIGH quality.
 */
@Singleton
class CacheQualityStore @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences("chorus_cache_quality", Context.MODE_PRIVATE)
    private val memory = ConcurrentHashMap<String, CachedQualityInfo>()

    init {
        prefs.all.forEach { (key, value) ->
            val raw = value as? String ?: return@forEach
            decode(raw)?.let { memory[key] = it }
        }
    }

    fun getQuality(mediaId: String): CachedQualityInfo? = memory[mediaId]

    fun setQuality(mediaId: String, quality: AudioQuality, itag: Int, bitrate: Int) {
        val info = CachedQualityInfo(quality, itag, bitrate)
        memory[mediaId] = info
        prefs.edit().putString(mediaId, "${quality.name}|$itag|$bitrate").apply()
    }

    fun remove(mediaId: String) {
        memory.remove(mediaId)
        prefs.edit().remove(mediaId).apply()
    }

    fun clear() {
        memory.clear()
        prefs.edit().clear().apply()
    }

    private fun decode(raw: String): CachedQualityInfo? {
        val parts = raw.split("|")
        if (parts.isEmpty()) return null
        val quality = runCatching { AudioQuality.valueOf(parts[0]) }.getOrNull() ?: return null
        val itag = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val bitrate = parts.getOrNull(2)?.toIntOrNull() ?: 0
        return CachedQualityInfo(quality, itag, bitrate)
    }
}
