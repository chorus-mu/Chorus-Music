package pushkar.chorus.music.home

import kotlin.random.Random

/**
 * Canonical Home feed algorithm constants & deterministic helpers shared across
 * Android, Desktop (mirrored in `homeFeed.svelte.ts`), and future iOS clients.
 */
object HomeAlgorithm {
    const val SPEED_DIAL_AUTO_MAX = 10
    const val QUICK_PICKS_MAX = 20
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

    /** 80% bias to user's own songs (Quick Picks + Keep Listening), 20% to discovery/other sources. */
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
}
