package pushkar.chorus.music.playback

import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_ATV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_OMV
import com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.Companion.MUSIC_VIDEO_TYPE_UGC
import pushkar.chorus.music.models.MediaMetadata
import kotlin.math.abs

/**
 * Pure matching, filtering, and scoring logic for resolving the right music video
 * counterpart for a playing track.
 */
object MusicVideoMatcher {
    const val REJECT_SCORE = -10_000
    const val MIN_ACCEPT_SCORE = 400

    private val VARIANT_QUALIFIERS = listOf(
        "instrumental",
        "karaoke",
        "acoustic",
        "unplugged",
        "live",
        "remix",
        "sped up",
        "slowed",
        "reverb",
        "orchestral",
        "piano",
        "guitar",
        "extended",
        "radio edit"
    )

    private val UNWANTED_MARKER_PATTERNS = listOf(
        Regex("\\blyrics?\\b"),
        Regex("\\blyrical\\b"),
        Regex("\\blive\\b"),
        Regex("\\bconcerts?\\b"),
        Regex("\\btours?\\b"),
        Regex("\\bfestivals?\\b"),
        Regex("\\bfancams?\\b"),
        Regex("\\bcovers?\\b"),
        Regex("\\bkaraoke\\b"),
        Regex("\\breactions?\\b"),
        Regex("\\bacoustic\\b"),
        Regex("\\bunplugged\\b"),
        Regex("\\bsessions?\\b"),
        Regex("\\bremix(?:es)?\\b"),
        Regex("\\bsped up\\b"),
        Regex("\\bslowed\\b"),
        Regex("\\boperas?\\b"),
        Regex("\\borchestra(?:l)?\\b"),
        Regex("\\bsymphon(?:y|ic)\\b"),
        Regex("\\bmashups?\\b"),
        Regex("\\bparod(?:y|ies)\\b"),
        Regex("\\bvisualizers?\\b"),
        Regex("\\bofficial audio\\b"),
        Regex("\\baudio only\\b"),
        Regex("[\\(\\[]\\s*audio\\s*[\\)\\]]"),
        Regex("\\bpiano\\b"),
        Regex("\\bguitar\\b"),
        Regex("\\bviolin\\b"),
        Regex("\\b8d\\b"),
        Regex("\\bnightcore\\b"),
        Regex("\\bamv\\b"),
        Regex("\\b1\\s*hour\\b"),
        Regex("\\bloop\\b"),
        Regex("\\bringtone\\b"),
        Regex("\\bstatus\\b"),
        Regex("\\bbehind the scenes\\b"),
        Regex("\\bmaking of\\b"),
        Regex("\\bteasers?\\b"),
        Regex("\\btrailers?\\b"),
        Regex("\\binterviews?\\b"),
        Regex("\\btutorials?\\b")
    )

    private val NOISE_PARENS_REGEX = Regex(
        "\\s*[\\(\\[]" +
            "(?:official\\s*(?:4k\\s*)?(?:music\\s*)?video|full\\s*(?:video|song)|video\\s*song|music\\s*video|m/v|mv|hd|4k|remastered|" +
            "explicit|clean|audio|lyrics?|lyric\\s*video|visualizer|title\\s*track|from\\s+[^\\)\\]]+|" +
            "original\\s+motion\\s+picture\\s+soundtrack|(?:feat|ft|with)\\.?[^\\)\\]]*)" +
            "[\\)\\]]",
        RegexOption.IGNORE_CASE
    )

    private val NOISE_TRAILING_REGEX = Regex(
        "\\s*(?:[-|]\\s*(?:official\\s*(?:4k\\s*)?(?:music\\s*)?video|full\\s*(?:video|song)|video\\s*song|music\\s*video|m/v|mv|lyrics?|lyric\\s*video|title\\s*track)|\\btitle\\s*track\\b)\\s*$",
        RegexOption.IGNORE_CASE
    )

    private val NON_ALNUM_REGEX = Regex("[^\\p{L}\\p{N}\\s]+")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun extractVariants(title: String): List<String> {
        val lower = title.lowercase()
        return VARIANT_QUALIFIERS.filter { qualifier ->
            Regex("\\b${Regex.escape(qualifier)}\\b").containsMatchIn(lower)
        }
    }

    fun preservesSourceVariants(candidateTitle: String, sourceTitle: String): Boolean {
        val requiredVariants = extractVariants(sourceTitle)
        if (requiredVariants.isEmpty()) return true
        val candLower = candidateTitle.lowercase()
        return requiredVariants.all { qualifier ->
            Regex("\\b${Regex.escape(qualifier)}\\b").containsMatchIn(candLower)
        }
    }

    fun hasUnwantedVideoMarker(candidateTitle: String, sourceTitle: String): Boolean {
        val cand = candidateTitle.lowercase()
        val src = sourceTitle.lowercase()
        return UNWANTED_MARKER_PATTERNS.any { pattern ->
            pattern.containsMatchIn(cand) && !pattern.containsMatchIn(src)
        }
    }

    fun extractCoreTitle(title: String): String {
        return title
            .replace(NOISE_PARENS_REGEX, " ")
            .replace(NOISE_TRAILING_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
    }

    private fun tokenize(text: String): List<String> {
        return text.lowercase()
            .replace(NON_ALNUM_REGEX, " ")
            .trim()
            .split(WHITESPACE_REGEX)
            .filter { it.isNotBlank() }
    }

    private fun matchesTitle(candidateTitle: String, sourceTitle: String): Boolean {
        val sourceTokens = tokenize(extractCoreTitle(sourceTitle))
        if (sourceTokens.isEmpty()) return true
        val candidateTokens = tokenize(candidateTitle).toSet()
        if (candidateTokens.isEmpty()) return false
        val matchedCount = sourceTokens.count { it in candidateTokens }
        val ratio = matchedCount.toFloat() / sourceTokens.size.toFloat()
        return if (sourceTokens.size <= 2) {
            matchedCount == sourceTokens.size
        } else {
            ratio >= 0.6f
        }
    }

    fun buildSearchQuery(source: MediaMetadata): String {
        val coreTitle = extractCoreTitle(source.title).ifBlank { source.title }.trim()
        val artistPart = source.artists.joinToString(" ") { it.name }.trim()
        val variants = extractVariants(source.title)
        val suffix = if (variants.isNotEmpty()) {
            (variants + "video").joinToString(" ")
        } else {
            "official music video"
        }
        return listOf(coreTitle, artistPart, suffix)
            .filter { it.isNotBlank() }
            .joinToString(" ")
    }

    fun isAcceptableCounterpart(counterpart: SongItem, source: MediaMetadata): Boolean {
        if (counterpart.musicVideoType == MUSIC_VIDEO_TYPE_ATV) return false
        if (!preservesSourceVariants(counterpart.title, source.title)) return false
        if (hasUnwantedVideoMarker(counterpart.title, source.title)) return false
        val counterpartDuration = counterpart.duration
        if (source.duration > 0 && counterpartDuration != null) {
            if (abs(counterpartDuration - source.duration) > 120) return false
        }
        return true
    }

    fun scoreCandidate(candidate: SongItem, source: MediaMetadata): Int {
        if (candidate.musicVideoType == MUSIC_VIDEO_TYPE_ATV) return REJECT_SCORE
        if (!preservesSourceVariants(candidate.title, source.title)) return REJECT_SCORE
        if (hasUnwantedVideoMarker(candidate.title, source.title)) return REJECT_SCORE
        if (!matchesTitle(candidate.title, source.title)) return REJECT_SCORE

        var score = 0

        score += when (candidate.musicVideoType) {
            MUSIC_VIDEO_TYPE_OMV -> 600
            MUSIC_VIDEO_TYPE_UGC -> -250
            else -> 0
        }

        val candLower = candidate.title.lowercase()
        val hasOfficialOrFullVideoTag =
            candLower.contains("official music video") ||
                candLower.contains("official video") ||
                candLower.contains("official 4k video") ||
                candLower.contains("full video") ||
                candLower.contains("video song")

        if (candLower.contains("official music video") ||
            candLower.contains("official video") ||
            candLower.contains("official 4k video")
        ) {
            score += 350
        } else if (candLower.contains("full video") ||
            candLower.contains("video song") ||
            candLower.contains("music video") ||
            candLower.contains("m/v")
        ) {
            score += 250
        }

        val sourceArtists = source.artists.map { it.name.lowercase().trim() }.filter { it.isNotBlank() }
        if (sourceArtists.isNotEmpty()) {
            val candArtists = candidate.artists.joinToString(" ") { it.name }.lowercase()
            val artistMatched = sourceArtists.any { candArtists.contains(it) || candLower.contains(it) }
            score += when {
                artistMatched -> 250
                candidate.musicVideoType == MUSIC_VIDEO_TYPE_OMV || hasOfficialOrFullVideoTag -> -100
                else -> -400
            }
        }

        val candidateDuration = candidate.duration
        if (source.duration > 0 && candidateDuration != null) {
            val diff = abs(candidateDuration - source.duration)
            when {
                diff <= 15 -> score += 300
                diff <= 35 -> score += 150
                diff <= 75 -> Unit
                diff <= 120 && (candidate.musicVideoType == MUSIC_VIDEO_TYPE_OMV || hasOfficialOrFullVideoTag) -> score -= 100
                else -> return REJECT_SCORE
            }
        }

        return score
    }
}
