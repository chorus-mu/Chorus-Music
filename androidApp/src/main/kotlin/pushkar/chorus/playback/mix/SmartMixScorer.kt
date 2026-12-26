package pushkar.chorus.music.playback.mix

import kotlin.math.abs
import kotlin.math.min

/**
 * Multi-objective DJ transition scorer powering `Pick the best next song`:
 * - Harmonic compatibility (Camelot wheel) — 35%
 * - BPM proximity (supports half/double-time) — 30%
 * - Energy arc continuity — 25%
 * - Artist diversity penalty — 10%
 */
object SmartMixScorer {

    fun scoreTransition(
        current: TrackMixFeatures,
        candidate: TrackMixFeatures,
        currentArtist: String? = null,
        candidateArtist: String? = null,
    ): Float {
        val harmonic = camelotCompatibility(current.keyCamelot, candidate.keyCamelot)
        val bpm = bpmCompatibility(current.bpm, candidate.bpm)
        val energy = (1f - abs(current.energy - candidate.energy)).coerceIn(0f, 1f)
        val diversity = if (
            !currentArtist.isNullOrBlank() &&
            !candidateArtist.isNullOrBlank() &&
            currentArtist.equals(candidateArtist, ignoreCase = true)
        ) {
            0.2f
        } else {
            1.0f
        }
        return (harmonic * 0.35f + bpm * 0.30f + energy * 0.25f + diversity * 0.10f).coerceIn(0f, 1f)
    }

    fun camelotCompatibility(keyA: String, keyB: String): Float {
        val a = parseCamelot(keyA) ?: return 0.5f
        val b = parseCamelot(keyB) ?: return 0.5f
        val rawDiff = abs(a.first - b.first)
        val wheelDist = min(rawDiff, 12 - rawDiff)
        val sameMode = a.second == b.second
        return when {
            wheelDist == 0 && sameMode -> 1.0f
            wheelDist == 0 && !sameMode -> 0.85f // Relative major/minor
            wheelDist == 1 && sameMode -> 0.88f // Adjacent Camelot step
            wheelDist == 2 && sameMode -> 0.55f
            else -> 0.25f
        }
    }

    fun bpmCompatibility(bpmA: Float, bpmB: Float): Float {
        if (bpmA <= 0f || bpmB <= 0f) return 0.5f
        val d1 = abs(bpmA - bpmB) / bpmA
        val dHalf = abs(bpmA - bpmB * 2f) / bpmA
        val dDouble = abs(bpmA * 2f - bpmB) / (bpmA * 2f)
        val bestRelDiff = minOf(d1, dHalf, dDouble)
        return (1f - bestRelDiff * 3.2f).coerceIn(0f, 1f)
    }

    /** Computes safe micro beat-sync playback speed (clamped to ±4% so pitch/vocals stay natural). */
    fun computeMicroBeatSyncSpeed(currentBpm: Float, nextBpm: Float): Float {
        if (currentBpm <= 0f || nextBpm <= 0f) return 1f
        val ratio = currentBpm / nextBpm
        return if (ratio in 0.96f..1.04f) ratio else 1f
    }

    private fun parseCamelot(raw: String): Pair<Int, Char>? {
        val clean = raw.trim().uppercase()
        if (clean.length < 2) return null
        val mode = clean.last()
        if (mode != 'A' && mode != 'B') return null
        val num = clean.dropLast(1).toIntOrNull() ?: return null
        if (num !in 1..12) return null
        return num to mode
    }
}
