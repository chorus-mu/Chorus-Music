package pushkar.chorus.music.blend

data class TasteTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val thumbnail: String? = null,
    val durationMs: Long? = null,
    val weight: Float = 0.7f,
    val playCount7d: Int? = null,
    val playCount30d: Int? = null,
    val isLiked: Boolean? = null,
    val lastPlayedAt: Long? = null,
    val skipPenalty: Float? = null,
)

data class TasteArtist(
    val id: String,
    val name: String,
    val thumbnail: String? = null,
    val weight: Float = 0.7f,
)

data class TasteSnapshot(
    val userId: String,
    val displayName: String,
    val avatar: String? = null,
    val topTracks: List<TasteTrack>,
    val topArtists: List<TasteArtist>,
)

data class BlendMember(
    val userId: String,
    val displayName: String,
    val avatar: String? = null,
    val updatedAt: Long = 0L,
    val joinedAt: Long = 0L,
    val matchToViewerPct: Int? = null,
)

data class BlendTrack(
    val track: TasteTrack,
    val isShared: Boolean,
    val fromNames: List<String>,
    val fromUserIds: List<String> = emptyList(),
    val source: String = if (isShared) "both" else "member",
    val isNewToday: Boolean = false,
)

data class BlendSharedArtist(
    val id: String,
    val name: String,
    val thumbnail: String? = null,
    val score: Float,
)

data class BlendWildCard(
    val displayName: String,
    val avatar: String? = null,
    val track: TasteTrack,
)

data class BlendBreakdown(
    val artistPct: Int,
    val trackPct: Int,
    val synergyPct: Int,
)

data class BlendPairScore(
    val aName: String,
    val bName: String,
    val score: Int,
    val aUserId: String = "",
    val bUserId: String = "",
)

data class BlendMatchHighlight(
    val userId: String,
    val displayName: String,
    val avatar: String? = null,
    val score: Int,
)

data class BlendGroupVibe(
    val headline: String,
    val subtitle: String,
)

data class BlendStaleMember(
    val userId: String,
    val displayName: String,
    val daysSinceSync: Int,
)

data class BlendEvolution(
    val scoreDelta: Int = 0,
    val newTracksCount: Int = 0,
    val streakDays: Int = 1,
    val lastRefreshedAt: Long = 0L,
    val refreshCount: Int = 1,
    val staleMembers: List<BlendStaleMember> = emptyList(),
)

data class BlendStoryCue(
    val slideKey: String,
    val trackId: String,
    val startOffsetMs: Long = 22_000L,
    val reason: String = "anchor",
)

data class BlendStoryData(
    val matchScore: Int,
    val scoreDelta: Int = 0,
    val tierLabel: String,
    val overlapRatio: Float,
    val breakdown: BlendBreakdown = BlendBreakdown(100, 100, 100),
    val pairwiseScores: List<BlendPairScore> = emptyList(),
    val highestMatch: BlendMatchHighlight? = null,
    val lowestMatch: BlendMatchHighlight? = null,
    val groupVibe: BlendGroupVibe = BlendGroupVibe("Built for late-night drives", "Just enough overlap, just enough surprise."),
    val signatureSharedTrack: BlendTrack?,
    val sharedArtists: List<BlendSharedArtist>,
    val wildCards: List<BlendWildCard>,
    val evolution: BlendEvolution = BlendEvolution(),
    val storySoundtrack: List<BlendStoryCue> = emptyList(),
    val energySummary: String,
    val lastUpdatedAt: Long = System.currentTimeMillis(),
)

data class BlendResult(
    val token: String,
    val inviteLink: String,
    val playlistTitle: String,
    val members: List<BlendMember>,
    val tracks: List<BlendTrack>,
    val story: BlendStoryData,
    val inviteCode: String = token,
    val inviteExpiresAt: Long = 0L,
    val deepLink: String = "chorus://blend/$inviteCode",
    val isFull: Boolean = members.size >= 10,
    val isReady: Boolean = members.size >= 2,
    val maxMembers: Int = 10,
    val paletteId: Int = 0,
    val refreshCount: Int = 1,
    val memberToken: String? = null,
)

/**
 * Shared formatting helpers for Chorus Blend.
 * All matching, fairness, and story-soundtrack computation runs on the server (`sync-server/src/blend.ts`)
 * as the single source of truth.
 */
object ChorusBlendEngine {
    fun formatBlendTitle(names: List<String>): String {
        val clean = names.map { it.trim() }.filter { it.isNotEmpty() }
        return when {
            clean.isEmpty() -> "Chorus Blend"
            clean.size == 1 -> "${clean[0]}'s Blend"
            clean.size <= 4 -> clean.joinToString(" + ")
            else -> "${clean.take(3).joinToString(" + ")} + ${clean.size - 3} others"
        }
    }

    fun tierForScore(score: Int): String = when {
        score >= 90 -> "Soulmates"
        score >= 75 -> "Something to brag about"
        score >= 55 -> "Great Chemistry"
        score >= 38 -> "Fun Contrast"
        else -> "Opposites Attract"
    }
}
