package pushkar.chorus.music.utils

import androidx.media3.datasource.cache.SimpleCache

class SimpleCacheMediaCache(
    private val cache: SimpleCache,
) : MediaCache {
    override val keys: Set<String>
        get() = cache.keys

    override fun isCached(key: String, position: Long, length: Long): Boolean =
        cache.isCached(key, position, length)

    override fun getCachedBytes(key: String, position: Long, length: Long): Long =
        cache.getCachedBytes(key, position, length)
}
