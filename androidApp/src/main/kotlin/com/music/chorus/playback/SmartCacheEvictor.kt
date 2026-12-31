package pushkar.chorus.music.playback

import android.os.StatFs
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import kotlinx.coroutines.flow.first
import pushkar.chorus.music.db.MusicDatabase
import timber.log.Timber
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Storage-aware, frequency-assisted LRU [CacheEvictor] for `@PlayerCache`:
 * - Supports live size-cap updates via [updateMaxBytes] (no restart required).
 * - Proactively trims oldest/least-replayed spans if device free space falls below 1.5 GB.
 * - Gives frequently replayed tracks a gentle recency bonus over one-off skipped tracks.
 * - Exposes [purgeIncompleteEntries] to clean stray <256 KB or <85% partial cache entries.
 */
@OptIn(UnstableApi::class)
class SmartCacheEvictor(
    initialMaxBytes: Long,
    private val cacheDir: File,
    private val cacheChangeBus: CacheChangeBus,
    private val cacheQualityStore: CacheQualityStore,
) : CacheEvictor {

    private val maxBytes = AtomicLong(initialMaxBytes)
    private val hitCounts = ConcurrentHashMap<String, Int>()
    private val spans = LinkedHashSet<CacheSpan>()
    private var currentBytes = 0L

    @Volatile
    private var attachedCache: Cache? = null

    @Volatile
    private var lastStatCheckMs = 0L

    @Volatile
    private var lastAvailableBytes = Long.MAX_VALUE

    companion object {
        private const val TAG = "SmartCacheEvictor"
        const val MIN_DEVICE_FREE_BYTES = 1_536L * 1024L * 1024L // 1.5 GB guardrail
        private const val REPLAY_BONUS_MS = 180_000L // 3 min per replay hit, capped
        private const val MAX_REPLAY_BONUS_HITS = 10
        private const val STAT_CHECK_INTERVAL_MS = 15_000L
        private const val MIN_COMPLETE_FALLBACK_BYTES = 256L * 1024L
    }

    override fun requiresCacheSpanTouches(): Boolean = true

    override fun onCacheInitialized() {
        // No-op: spans arrive via onSpanAdded during SimpleCache initialization.
    }

    @Synchronized
    override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
        attachedCache = cache
        hitCounts[key] = (hitCounts[key] ?: 0) + 1
        val needed = if (length > 0L) length else 0L
        evictIfNeededLocked(cache, needed)
    }

    @Synchronized
    override fun onSpanAdded(cache: Cache, span: CacheSpan) {
        attachedCache = cache
        if (spans.add(span)) {
            currentBytes += span.length
        }
        hitCounts.putIfAbsent(span.key, 1)
        evictIfNeededLocked(cache, 0L)
    }

    @Synchronized
    override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
        if (spans.remove(span)) {
            currentBytes = (currentBytes - span.length).coerceAtLeast(0L)
        }
    }

    @Synchronized
    override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
        attachedCache = cache
        if (spans.remove(oldSpan)) {
            currentBytes = (currentBytes - oldSpan.length).coerceAtLeast(0L)
        }
        if (spans.add(newSpan)) {
            currentBytes += newSpan.length
        }
        hitCounts[newSpan.key] = (hitCounts[newSpan.key] ?: 0) + 1
    }

    /**
     * Immediately updates the max cache size cap and trims excess spans live.
     * Pass `-1L` or `Long.MAX_VALUE` for unlimited, `0L` to disable/clear.
     */
    fun updateMaxBytes(newMaxBytes: Long) {
        val normalized = if (newMaxBytes < 0L) Long.MAX_VALUE else newMaxBytes
        maxBytes.set(normalized)
        val cache = attachedCache ?: return
        synchronized(this) {
            evictIfNeededLocked(cache, 0L)
        }
        cacheChangeBus.notifyChanged()
    }

    fun getMaxBytes(): Long = maxBytes.get()

    /**
     * Removes stray/partial entries (<256 KB or <85% of known contentLength) from `@PlayerCache`
     * without touching `@DownloadCache`. Returns number of removed entries.
     */
    suspend fun purgeIncompleteEntries(
        database: MusicDatabase,
        downloadCache: Cache,
    ): Int {
        val cache = attachedCache ?: return 0
        val downloadKeys = runCatching { downloadCache.keys.toSet() }.getOrDefault(emptySet())
        val cacheKeys = runCatching { cache.keys.toList() }.getOrDefault(emptyList())
        if (cacheKeys.isEmpty()) return 0

        val pureCacheKeys = cacheKeys.filter { it !in downloadKeys }
        if (pureCacheKeys.isEmpty()) return 0

        val formatsById = runCatching {
            database.getSongsByIds(pureCacheKeys).associate { it.song.id to it.format }
        }.getOrDefault(emptyMap())

        var removed = 0
        for (key in pureCacheKeys) {
            val contentLength = formatsById[key]?.contentLength ?: 0L
            val cachedBytes = runCatching { cache.getCachedBytes(key, 0L, Long.MAX_VALUE) }.getOrDefault(0L)
            val isIncomplete = if (contentLength > 0L) {
                !cache.isCached(key, 0L, contentLength) && cachedBytes < (contentLength * 0.85).toLong()
            } else {
                cachedBytes < MIN_COMPLETE_FALLBACK_BYTES
            }
            if (isIncomplete) {
                runCatching {
                    cache.removeResource(key)
                    cacheQualityStore.remove(key)
                    hitCounts.remove(key)
                    removed++
                }.onFailure {
                    Timber.tag(TAG).w(it, "Failed to purge incomplete entry: $key")
                }
            }
        }
        if (removed > 0) {
            cacheChangeBus.notifyChanged()
        }
        return removed
    }

    private fun refreshFreeSpaceIfNeeded(): Long {
        val now = System.currentTimeMillis()
        if (now - lastStatCheckMs >= STAT_CHECK_INTERVAL_MS) {
            lastStatCheckMs = now
            lastAvailableBytes = runCatching {
                val path = if (cacheDir.exists()) cacheDir else cacheDir.parentFile ?: cacheDir
                StatFs(path.absolutePath).availableBytes
            }.getOrDefault(Long.MAX_VALUE)
        }
        return lastAvailableBytes
    }

    private fun evictionPriority(span: CacheSpan): Long {
        val hits = (hitCounts[span.key] ?: 1).coerceAtLeast(1)
        val bonus = (hits - 1).coerceAtMost(MAX_REPLAY_BONUS_HITS) * REPLAY_BONUS_MS
        return span.lastTouchTimestamp + bonus
    }

    private fun evictIfNeededLocked(cache: Cache, incomingBytes: Long) {
        val limit = maxBytes.get()
        val freeBytes = refreshFreeSpaceIfNeeded()
        val lowFreeSpace = freeBytes < MIN_DEVICE_FREE_BYTES

        if (limit == Long.MAX_VALUE && !lowFreeSpace) return

        // When device free storage is under 1.5 GB, trim proactively to reclaim up to the deficit (or keep cache lean).
        val targetBytes = when {
            limit == 0L -> 0L
            lowFreeSpace -> {
                val deficit = MIN_DEVICE_FREE_BYTES - freeBytes
                minOf(limit, (currentBytes - deficit).coerceAtLeast(0L))
            }
            else -> limit
        }

        var evictedAny = false
        while (spans.isNotEmpty() && (currentBytes + incomingBytes > targetBytes)) {
            val victim = spans.minByOrNull { evictionPriority(it) } ?: break
            val removed = runCatching {
                cache.removeSpan(victim)
                true
            }.getOrDefault(false)
            if (!removed) {
                // Span may be locked by active reader; remove from local tracking to avoid infinite loop.
                spans.remove(victim)
                break
            }
            evictedAny = true
        }
        if (evictedAny) {
            lastStatCheckMs = 0L // Force fresh StatFs on next check
            cacheChangeBus.notifyChanged()
        }
    }
}
