package pushkar.chorus.music.ChorusCues

/**
 * Clean-room ChorusCues candidate ranking & greedy artist-spacing engine.
 * Scores candidates by source affinity, liked-artist boost, and "less like this" penalties,
 * then interleaves items so the same primary artist stays spaced across page boundaries.
 */
object ChorusCuesRanking {
    private val defaultWeights = mapOf(
        ChorusCuesSource.NOW_PLAYING to 1.0f,
        ChorusCuesSource.LIKED to 0.8f,
        ChorusCuesSource.HISTORY to 0.6f,
        ChorusCuesSource.QUICK_PICKS to 0.5f,
        ChorusCuesSource.OFFLINE to 0.4f,
        ChorusCuesSource.CATALOG to 0.2f,
    )

    fun trackKey(item: ChorusCuesItem): String {
        val title = item.song.title.trim().lowercase()
        val artists = item.song.artists.joinToString(",") { it.name.trim().lowercase() }
        return "$title::$artists"
    }

    fun rankAndSpace(
        candidates: List<ChorusCuesItem>,
        seenIds: Set<String> = emptySet(),
        seenKeys: Set<String> = emptySet(),
        feedTailArtists: List<String?> = emptyList(),
        likedArtists: Set<String> = emptySet(),
        lessLikeArtists: Set<String> = emptySet(),
        artistSpacing: Int = 2,
    ): List<ChorusCuesItem> {
        val batchIds = mutableSetOf<String>()
        val batchKeys = mutableSetOf<String>()

        val deduped = candidates.filter { item ->
            val key = trackKey(item)
            item.songId.isNotBlank() &&
                item.songId !in seenIds &&
                key !in seenKeys &&
                batchIds.add(item.songId) &&
                batchKeys.add(key)
        }

        val scored = deduped
            .mapIndexed { idx, item ->
                var score = defaultWeights[item.source] ?: 0f
                score -= idx * 0.02f
                val artist = item.primaryArtistKey
                if (artist != null && artist in likedArtists) score += 1.0f
                if (artist != null && artist in lessLikeArtists) score -= 2.5f
                item to score
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .toMutableList()

        val recent = ArrayDeque(feedTailArtists.takeLast(artistSpacing))
        val out = ArrayList<ChorusCuesItem>(scored.size)
        while (scored.isNotEmpty()) {
            val pickIdx = scored
                .indexOfFirst { it.primaryArtistKey == null || it.primaryArtistKey !in recent }
                .takeIf { it >= 0 } ?: 0
            val picked = scored.removeAt(pickIdx)
            out.add(picked)
            recent.addLast(picked.primaryArtistKey)
            while (recent.size > artistSpacing) recent.removeFirst()
        }
        return out
    }
}
