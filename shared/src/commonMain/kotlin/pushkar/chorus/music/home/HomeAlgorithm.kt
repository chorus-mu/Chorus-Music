package pushkar.chorus.music.home

import kotlin.random.Random

object HomeAlgorithm {
    const val SPEED_DIAL_AUTO_MAX = 10
    const val SPEED_DIAL_TOTAL_MAX = 27
    const val QUICK_PICKS_MAX = 20
    const val QUICK_PICKS_FORGOTTEN_SLICE = 8
    const val FORGOTTEN_FAVORITES_MAX = 20
    const val KEEP_LISTENING_SONGS = 10
    const val KEEP_LISTENING_ALBUMS = 5
    const val KEEP_LISTENING_ARTISTS = 5
    const val DAILY_DISCOVER_SEEDS = 5
    const val COMMUNITY_ARTIST_SEEDS = 3
    const val COMMUNITY_SONG_SEEDS = 2
    const val COMMUNITY_MAX_PLAYLISTS = 5
    const val SIMILAR_ARTIST_SEEDS = 4
    const val SIMILAR_SONG_SEEDS = 3
    const val SIMILAR_ALBUM_SEEDS = 2
    const val NETWORK_CONCURRENCY_LIMIT = 4
    const val NETWORK_CALL_TIMEOUT_MS = 12_000L

    fun mulberry32(seed: Int): () -> Double {
        var a = seed
        return {
            a += 0x6d2b79f5
            var t = (a xor (a ushr 15)) * (1 or a)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            ((t xor (t ushr 14)).toUInt().toDouble()) / 4294967296.0
        }
    }

    fun <T> seededShuffle(items: List<T>, seed: Int): List<T> {
        val rng = mulberry32(seed)
        val arr = items.toMutableList()
        for (i in arr.lastIndex downTo 1) {
            val j = (rng() * (i + 1)).toInt()
            val tmp = arr[i]
            arr[i] = arr[j]
            arr[j] = tmp
        }
        return arr
    }

    fun <T> sortSections(sections: List<T>, keyOf: (T) -> String, daySeed: Int): List<T> {
        fun score(key: String): Int {
            val rng = mulberry32(daySeed + key.hashCode())
            fun range(min: Int, max: Int) = min + (rng() * (max - min)).toInt()
            return when (key) {
                "@quick_picks", "quick_picks" -> 10_000
                "@speed_dial", "speed_dial", "@shortcuts", "@daily_discover", "daily_discover" ->
                    500 + range(-200, 400)
                "@keep_listening", "keep_listening", "@library_playlists", "account_playlists",
                "@forgotten_favorites", "forgotten_favorites", "@community", "from_the_community" ->
                    300 + range(-100, 400)
                else -> 100 + range(-50, 50)
            }
        }
        return sections.sortedByDescending { score(keyOf(it)) }
    }

    fun <T> pickSurpriseItem(
        userSongs: List<T>,
        otherSources: List<T>,
        random: Random = Random.Default,
    ): T? {
        if (userSongs.isNotEmpty() && (otherSources.isEmpty() || random.nextFloat() < 0.8f)) {
            return userSongs[random.nextInt(userSongs.size)]
        }
        return otherSources.takeIf { it.isNotEmpty() }?.let { it[random.nextInt(it.size)] }
            ?: userSongs.firstOrNull()
    }

    fun normalizeArtworkKey(thumbnailUrl: String?): String? =
        thumbnailUrl
            ?.substringBefore('?')
            ?.substringBefore('=')
            ?.takeIf { it.isNotBlank() }

    /** Round-robin interleave across multiple ranked candidate lists while preserving per-list order. */
    fun <T> interleave(groups: List<List<T>>): List<T> {
        val maxSize = groups.maxOfOrNull { it.size } ?: return emptyList()
        val result = ArrayList<T>(groups.sumOf { it.size })
        for (index in 0 until maxSize) {
            for (group in groups) {
                if (index < group.size) {
                    result.add(group[index])
                }
            }
        }
        return result
    }

    fun <T> diversifyByKey(
        items: List<T>,
        idOf: (T) -> String,
        keyOf: (T) -> String?,
        limit: Int,
    ): List<T> {
        if (limit <= 0) return emptyList()
        val seenIds = HashSet<String>()
        val seenKeys = HashSet<String>()
        val primary = ArrayList<T>(limit)
        val deferred = ArrayList<T>()
        for (item in items) {
            if (!seenIds.add(idOf(item))) continue
            val key = keyOf(item)?.takeIf { it.isNotBlank() }
            if (key == null || seenKeys.add(key)) {
                primary.add(item)
                if (primary.size >= limit) return primary
            } else {
                deferred.add(item)
            }
        }
        for (item in deferred) {
            primary.add(item)
            if (primary.size >= limit) break
        }
        return primary
    }
}
