package pushkar.chorus.music.ui.utils

/**
 * Small LRU map for [PageCache]: holds at most `maxSize` entries and drops the least
 * recently used one first. Thread-safe.
 *
 * Android uses `android.util.LruCache` (what app's MediaMetadataResolver used before D6),
 * desktop a synchronized access-ordered `LinkedHashMap`.
 */
internal interface LruMap<K : Any, V : Any> {
    fun get(key: K): V?
    fun put(key: K, value: V)
    fun clear()
}

internal expect fun <K : Any, V : Any> lruMap(maxSize: Int): LruMap<K, V>
