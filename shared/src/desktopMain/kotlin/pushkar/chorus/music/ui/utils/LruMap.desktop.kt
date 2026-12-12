package pushkar.chorus.music.ui.utils

// Same behavior as android.util.LruCache with the default size of 1 per entry:
// a get counts as a use, and a put beyond maxSize evicts the least recently used entry.
internal actual fun <K : Any, V : Any> lruMap(maxSize: Int): LruMap<K, V> =
    object : LruMap<K, V> {
        private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxSize
        }

        override fun get(key: K): V? = synchronized(map) { map[key] }

        override fun put(key: K, value: V) {
            synchronized(map) { map[key] = value }
        }
    }
