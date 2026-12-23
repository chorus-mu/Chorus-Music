package pushkar.chorus.music.blend

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class TasteTrack(
    val id: String,
    val title: String,
    val artist: String,
    val artistId: String? = null,
    val thumbnail: String? = null,
    val durationMs: Long? = null,
    val weight: Float = 0.7f,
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
)

data class BlendTrack(
    val track: TasteTrack,
    val isShared: Boolean,
    val fromNames: List<String>,
    val fromUserIds: List<String> = emptyList(),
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
)

data class BlendStoryData(
    val matchScore: Int,
    val scoreDelta: Int = 0,
    val tierLabel: String,
    val overlapRatio: Float,
    val breakdown: BlendBreakdown = BlendBreakdown(100, 100, 100),
    val pairwiseScores: List<BlendPairScore> = emptyList(),
    val signatureSharedTrack: BlendTrack?,
    val sharedArtists: List<BlendSharedArtist>,
    val wildCards: List<BlendWildCard>,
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
    val maxMembers: Int = 10,
)

/**
 * Pure Kotlin Chorus Blend engine mirroring sync-server/src/blend.ts.
 * Powers instant Solo Mode and offline Taste Match Story previews on Android.
 */
object ChorusBlendEngine {
    private const val BLEND_SIZE = 50
    private const val ARTIST_SPACING = 2

    private fun trackKey(t: TasteTrack): String =
        "${t.title.trim().lowercase()}::${t.artist.trim().lowercase()}"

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
        score >= 70 -> "In Sync"
        score >= 45 -> "Great Chemistry"
        else -> "Opposites Attract"
    }

    fun compute(token: String, snapshots: List<TasteSnapshot>): BlendResult {
        val members = snapshots.map { BlendMember(it.userId, it.displayName, it.avatar) }

        var artistJaccard = if (snapshots.size == 1) 1f else 0f
        var trackJaccard = if (snapshots.size == 1) 1f else 0f
        val pairwiseScores = mutableListOf<BlendPairScore>()

        if (snapshots.size >= 2) {
            var pairs = 0
            var aSum = 0f
            var tSum = 0f
            for (i in snapshots.indices) {
                for (j in i + 1 until snapshots.size) {
                    pairs++
                    val ai = snapshots[i].topArtists.associate { it.name.lowercase() to it.weight }
                    val aj = snapshots[j].topArtists.associate { it.name.lowercase() to it.weight }
                    val aKeys = ai.keys + aj.keys
                    val minA = aKeys.sumOf { min(ai[it] ?: 0f, aj[it] ?: 0f).toDouble() }.toFloat()
                    val maxA = aKeys.sumOf { max(ai[it] ?: 0f, aj[it] ?: 0f).toDouble() }.toFloat()
                    val pairA = if (maxA > 0f) minA / maxA else 0f
                    aSum += pairA

                    val ti = snapshots[i].topTracks.associate { trackKey(it) to it.weight }
                    val tj = snapshots[j].topTracks.associate { trackKey(it) to it.weight }
                    val tKeys = ti.keys + tj.keys
                    val minT = tKeys.sumOf { min(ti[it] ?: 0f, tj[it] ?: 0f).toDouble() }.toFloat()
                    val maxT = tKeys.sumOf { max(ti[it] ?: 0f, tj[it] ?: 0f).toDouble() }.toFloat()
                    val pairT = if (maxT > 0f) minT / maxT else 0f
                    tSum += pairT

                    val pairOverlap = (pairA * 0.6f + pairT * 0.4f).coerceIn(0.08f, 1f)
                    val pairSynergy = 0.55f + 0.45f * (1f - abs(0.35f - pairOverlap))
                    val pairScore = ((pairA * 0.45f + pairT * 0.35f + pairSynergy * 0.2f) * 100f)
                        .roundToInt()
                        .coerceIn(15, 100)
                    pairwiseScores.add(
                        BlendPairScore(
                            aName = snapshots[i].displayName,
                            bName = snapshots[j].displayName,
                            score = pairScore,
                        )
                    )
                }
            }
            artistJaccard = if (pairs > 0) aSum / pairs else 0f
            trackJaccard = if (pairs > 0) tSum / pairs else 0f
        }

        val overlapRatio = (artistJaccard * 0.6f + trackJaccard * 0.4f).coerceIn(0.08f, 1f)
        val synergy = if (snapshots.size >= 2) 0.55f + 0.45f * (1f - abs(0.35f - overlapRatio)) else 1f
        val matchScore = ((artistJaccard * 0.45f + trackJaccard * 0.35f + synergy * 0.2f) * 100f)
            .roundToInt()
            .coerceIn(15, 100)

        val artistAgg = LinkedHashMap<String, Triple<TasteArtist, Int, Float>>()
        snapshots.forEach { s ->
            s.topArtists.forEach { a ->
                val k = a.name.lowercase()
                val prev = artistAgg[k]
                artistAgg[k] = if (prev == null) {
                    Triple(a, 1, a.weight)
                } else {
                    Triple(
                        if (prev.first.thumbnail == null && a.thumbnail != null) a else prev.first,
                        prev.second + 1,
                        prev.third + a.weight,
                    )
                }
            }
        }
        val sharedArtists = artistAgg.values
            .filter { snapshots.size < 2 || it.second >= 2 }
            .sortedByDescending { it.third }
            .take(5)
            .map { (artist, _, weight) ->
                BlendSharedArtist(
                    id = artist.id,
                    name = artist.name,
                    thumbnail = artist.thumbnail,
                    score = (weight / max(1, snapshots.size)).coerceIn(0.1f, 1f),
                )
            }

        val byKey = LinkedHashMap<String, MutableList<Pair<TasteSnapshot, TasteTrack>>>()
        snapshots.forEach { s ->
            s.topTracks.forEach { t ->
                byKey.getOrPut(trackKey(t)) { mutableListOf() }.add(s to t)
            }
        }

        val sharedTracks = byKey.values
            .filter { it.size >= 2 }
            .sortedByDescending { list -> list.sumOf { it.second.weight.toDouble() } }
            .map { list ->
                BlendTrack(
                    track = list.first().second,
                    isShared = true,
                    fromNames = list.map { it.first.displayName }.distinct(),
                    fromUserIds = list.map { it.first.userId }.distinct(),
                )
            }

        val perMember = snapshots.map { s ->
            s.topTracks
                .filter { (byKey[trackKey(it)]?.size ?: 0) == 1 }
                .sortedByDescending { it.weight }
                .map {
                    BlendTrack(
                        track = it,
                        isShared = false,
                        fromNames = listOf(s.displayName),
                        fromUserIds = listOf(s.userId),
                    )
                }
        }

        val out = ArrayList<BlendTrack>(BLEND_SIZE)
        val used = HashSet<String>()
        val recentArtists = ArrayDeque<String>()

        fun push(candidate: BlendTrack, force: Boolean = false): Boolean {
            val k = trackKey(candidate.track)
            if (!used.add(k)) return false
            val ak = (candidate.track.artistId ?: candidate.track.artist).lowercase()
            if (!force && ak in recentArtists) {
                used.remove(k)
                return false
            }
            out.add(candidate)
            recentArtists.addLast(ak)
            while (recentArtists.size > ARTIST_SPACING) recentArtists.removeFirst()
            return true
        }

        var sharedIdx = 0
        val cursors = IntArray(perMember.size)
        var guard = 0
        while (out.size < BLEND_SIZE && guard++ < 400) {
            var added = false
            if (out.size % 5 == 0 && sharedIdx < sharedTracks.size) {
                added = push(sharedTracks[sharedIdx++])
            }
            if (!added) {
                for (m in perMember.indices) {
                    if (out.size >= BLEND_SIZE) break
                    val list = perMember[m]
                    while (cursors[m] < list.size) {
                        if (push(list[cursors[m]++])) {
                            added = true
                            break
                        }
                    }
                }
            }
            if (!added) {
                sharedTracks.forEach { if (out.size < BLEND_SIZE && push(it, force = true)) added = true }
                perMember.forEach { list ->
                    list.forEach { if (out.size < BLEND_SIZE && push(it, force = true)) added = true }
                }
                if (!added) break
            }
        }

        val wildCards = snapshots.mapNotNull { s ->
            val unique = s.topTracks.firstOrNull { (byKey[trackKey(it)]?.size ?: 0) == 1 } ?: s.topTracks.firstOrNull()
            unique?.let { BlendWildCard(s.displayName, s.avatar, it) }
        }

        val tier = tierForScore(matchScore)
        val summary = when {
            snapshots.size < 2 -> "Your personal soundprint — share an invite link to unlock your Taste Match %."
            matchScore >= 80 -> "Your rotations line up effortlessly with shared hooks and familiar moods."
            matchScore >= 55 -> "Strong common ground with fresh tracks for both of you to discover."
            else -> "Different worlds colliding — built for surprise favorites."
        }

        return BlendResult(
            token = token,
            inviteLink = "",
            playlistTitle = formatBlendTitle(members.map { it.displayName }),
            members = members,
            tracks = out,
            story = BlendStoryData(
                matchScore = matchScore,
                scoreDelta = 0,
                tierLabel = tier,
                overlapRatio = overlapRatio,
                breakdown = BlendBreakdown(
                    artistPct = (artistJaccard * 100f).roundToInt(),
                    trackPct = (trackJaccard * 100f).roundToInt(),
                    synergyPct = (synergy * 100f).roundToInt(),
                ),
                pairwiseScores = pairwiseScores,
                signatureSharedTrack = sharedTracks.firstOrNull() ?: out.firstOrNull(),
                sharedArtists = sharedArtists,
                wildCards = wildCards,
                energySummary = summary,
                lastUpdatedAt = System.currentTimeMillis(),
            ),
        )
    }
}
