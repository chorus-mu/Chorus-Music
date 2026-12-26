package pushkar.chorus.music.ui.utils

import android.util.LruCache

// The same android.util.LruCache the page caches used before they moved to :shared.
internal actual fun <K : Any, V : Any> lruMap(maxSize: Int): LruMap<K, V> =
    object : LruMap<K, V> {
        private val cache = LruCache<K, V>(maxSize)
        override fun get(key: K): V? = cache.get(key)
        override fun put(key: K, value: V) {
            cache.put(key, value)
        }
        override fun clear() {
            cache.evictAll()
        }
    }
