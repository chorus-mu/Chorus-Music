package pushkar.chorus.music.ChorusCues

import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import java.util.Locale

object ChorusCuesRanking {
    private val defaultWeights = mapOf(
        ChorusCuesSource.NOW_PLAYING to 1.0f,
        ChorusCuesSource.LIKED to 0.8f,
        ChorusCuesSource.HISTORY to 0.6f,
        ChorusCuesSource.QUICK_PICKS to 0.5f,
        ChorusCuesSource.OFFLINE to 0.4f,
        ChorusCuesSource.CATALOG to 0.2f,
    )

    private val BLOCKED_MARKERS = listOf(
        Regex("\\blyrics?\\b"),
        Regex("\\blyrical\\b"),
        Regex("\\blyric\\s*video\\b"),
        Regex("\\bcolor\\s*coded\\b"),
        Regex("\\bvisualizers?\\b"),
        Regex("\\bslideshow\\b"),
        Regex("\\bstatus\\b"),
        Regex("\\bwhatsapp\\b"),
        Regex("\\bnews\\b"),
        Regex("\\bofficial audio\\b"),
        Regex("\\baudio only\\b"),
        Regex("\\bkaraoke\\b"),
        Regex("\\bcovers?\\b"),
        Regex("\\breactions?\\b"),
        Regex("\\bamv\\b"),
        Regex("\\bfan\\s*made\\b"),
        Regex("\\bfanmade\\b"),
        Regex("\\b1\\s*hour\\b"),
        Regex("\\bloop\\b"),
        Regex("\\blofi\\b"),
        Regex("\\breverb\\b"),
        Regex("\\bslowed\\b"),
        Regex("\\bsped up\\b"),
        Regex("\\bteasers?\\b"),
        Regex("\\btrailers?\\b"),
        Regex("\\bbehind the scenes\\b"),
        Regex("\\bmaking of\\b"),
        Regex("\\binterviews?\\b"),
        Regex("\\btutorials?\\b"),
    )

    fun isOfficialAlbumAudio(song: SongItem): Boolean {
        if (song.musicVideoType != MUSIC_VIDEO_TYPE_ATV) return false
        val t = song.title.lowercase(Locale.ROOT)
        return BLOCKED_MARKERS.none { it.containsMatchIn(t) }
    }

    fun isOfficialMusicVideo(song: SongItem): Boolean {
        if (song.musicVideoType != MUSIC_VIDEO_TYPE_OMV) return false
        val t = song.title.lowercase(Locale.ROOT)
        return BLOCKED_MARKERS.none { it.containsMatchIn(t) }
    }

    fun isAllowedCandidate(item: ChorusCuesItem): Boolean {
        if (item.source == ChorusCuesSource.NOW_PLAYING) return true
        return isOfficialAlbumAudio(item.song) || isOfficialMusicVideo(item.song)
    }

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
