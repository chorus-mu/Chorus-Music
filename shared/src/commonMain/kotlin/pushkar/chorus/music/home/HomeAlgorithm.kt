package pushkar.chorus.music.home

import kotlin.random.Random

object HomeAlgorithm {
    const val SPEED_DIAL_AUTO_MAX = 10
    const val SPEED_DIAL_TOTAL_MAX = 27
    const val QUICK_PICKS_MAX = 20
    const val QUICK_PICKS_FORGOTTEN_SLICE = 2
    const val QUICK_PICKS_SEASONAL_SLICE = 8
    const val QUICK_PICKS_TRENDING_SLICE = 5
    const val QUICK_PICKS_PERSONAL_SLICE = 5
    const val MIN_QUICK_PICK_SECONDS = 150

    private val NON_OFFICIAL_QUICK_PICK_REGEX = Regex(
        """\b(?:lyrics?|lyrical|lyric\s*video|mashups?|medleys?|remix(?:es)?|covers?|karaoke|instrumental|sped\s*up|slowed|reverb|teasers?|trailers?|status|shorts?|loop|1\s*hour|ringtone|8d|nightcore)\b|\S\s+[x×]\s+\S""",
        RegexOption.IGNORE_CASE,
    )

    fun isOfficialQuickPickTitle(title: String): Boolean =
        !NON_OFFICIAL_QUICK_PICK_REGEX.containsMatchIn(title)

    fun seasonalQuickPickQueries(month: Int, year: Int): List<String> = when (month) {
        12 -> listOf(
            "christmas hits $year official",
            "latest christmas songs",
            "new music friday $year",
        )
        10 -> listOf(
            "halloween hits $year",
            "new music friday $year",
        )
        6, 7, 8 -> listOf(
            "summer hits $year",
            "new music friday $year",
        )
        2 -> listOf(
            "love songs hits $year",
            "new music friday $year",
        )
        else -> listOf(
            "new music friday $year",
            "latest hit songs $year",
        )
    }

    /**
     * Weighted Quick Picks blender shared across Android & Desktop:
     * ~40% Seasonal/Latest Official, ~25% Live Trending, ~25% Personal Related, ~10% Forgotten.
     * On fresh install (empty personal/forgotten pools), automatically allocates 100% to
     * fresh seasonal + latest official + trending releases.
     */
    fun <T> blendQuickPicks(
        seasonal: List<T>,
        trending: List<T>,
        personal: List<T>,
        forgotten: List<T>,
        idOf: (T) -> String,
        artworkKeyOf: (T) -> String?,
        artistKeyOf: (T) -> String?,
        limit: Int = QUICK_PICKS_MAX,
    ): List<T> {
        val mixed = interleave(
            listOf(
                seasonal.take(QUICK_PICKS_SEASONAL_SLICE),
                trending.take(QUICK_PICKS_TRENDING_SLICE),
                personal.take(QUICK_PICKS_PERSONAL_SLICE),
                forgotten.take(QUICK_PICKS_FORGOTTEN_SLICE),
            )
        ) + seasonal.drop(QUICK_PICKS_SEASONAL_SLICE) +
            trending.drop(QUICK_PICKS_TRENDING_SLICE) +
            personal.drop(QUICK_PICKS_PERSONAL_SLICE) +
            forgotten.drop(QUICK_PICKS_FORGOTTEN_SLICE)

        // First diversify by album artwork, then ensure no artist spam in top cards.
        val artDiversified = diversifyByKey(
            items = mixed,
            idOf = idOf,
            keyOf = artworkKeyOf,
            limit = limit * 2,
        )
        return diversifyByKey(
            items = artDiversified,
            idOf = idOf,
            keyOf = artistKeyOf,
            limit = limit,
        )
    }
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
