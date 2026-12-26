package pushkar.chorus.music.playback

import android.content.Context
import androidx.media3.datasource.cache.Cache
import dagger.hilt.android.qualifiers.ApplicationContext
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tracks the streaming cache schema/pipeline epoch so structural audio fixes
 * automatically invalidate stale or cut cached spans in `@PlayerCache` on app update
 * without deleting explicit downloads in `@DownloadCache`.
 */
@Singleton
class AudioCacheVersionManager @Inject constructor(
    @ApplicationContext context: Context,
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun migrateIfNeeded(
        playerCache: Cache,
        cacheQualityStore: CacheQualityStore,
        onMigrated: () -> Unit = {},
    ): Boolean {
        val applied = prefs.getInt(KEY_VERSION, 0)
        if (applied >= CURRENT_AUDIO_CACHE_VERSION) return false

        Timber.tag(TAG).i(
            "Audio cache version changed (%d -> %d); clearing stale @PlayerCache only",
            applied,
            CURRENT_AUDIO_CACHE_VERSION,
        )
        val _ = runCatching {
            val keys = playerCache.keys.toList()
            keys.forEach { key ->
                val _ = runCatching { playerCache.removeResource(key) }
            }
        }
        val _ = runCatching { cacheQualityStore.clear() }
        val _ = runCatching { pushkar.chorus.music.ui.utils.PageCache.clearAll() }
        prefs.edit().putInt(KEY_VERSION, CURRENT_AUDIO_CACHE_VERSION).apply()
        onMigrated()
        return true
    }

    /**
     * Returns true when a cached entry has a partial/cut byte count significantly below
     * the known full [expectedContentLength].
     */
    fun isSpanTruncated(
        cache: Cache,
        mediaId: String,
        expectedContentLength: Long?,
    ): Boolean {
        if (expectedContentLength == null || expectedContentLength <= 0L) return false
        val cachedBytes = runCatching {
            cache.getCachedBytes(mediaId, 0L, expectedContentLength)
        }.getOrDefault(0L)
        if (cachedBytes <= 0L) return false
        // Consider truncated only if clearly cut (> 15% short of expected full length)
        return cachedBytes < (expectedContentLength * 0.85).toLong()
    }

    companion object {
        private const val TAG = "AudioCacheVersion"
        private const val PREFS_NAME = "chorus_audio_cache_version"
        private const val KEY_VERSION = "applied_audio_cache_version"

        /** Bump whenever a backend/streaming/chunking audio fix requires invalidating old cached spans. */
        const val CURRENT_AUDIO_CACHE_VERSION = 2
    }
}
