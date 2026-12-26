package pushkar.chorus.music.ui.utils

internal actual fun <K : Any, V : Any> lruMap(maxSize: Int): LruMap<K, V> = object : LruMap<K, V> {
    private val map = object : LinkedHashMap<K, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>?): Boolean = size > maxSize
    }

    @Synchronized
    override fun get(key: K): V? = map[key]

    @Synchronized
    override fun put(key: K, value: V) {
        map[key] = value
    }

    @Synchronized
    override fun clear() {
        map.clear()
    }
}
