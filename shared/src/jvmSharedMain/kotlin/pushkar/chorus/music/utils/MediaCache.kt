package pushkar.chorus.music.utils

interface MediaCache {
    val keys: Set<String>

    fun isCached(key: String, position: Long, length: Long): Boolean

    fun getCachedBytes(key: String, position: Long, length: Long): Long
}
