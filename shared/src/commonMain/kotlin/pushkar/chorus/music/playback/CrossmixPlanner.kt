package pushkar.chorus.music.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class CrossmixLength(val label: String, val multiplier: Float, val defaultSeconds: Float) {
    SHORT("Short", 0.65f, 3f),
    MEDIUM("Medium", 1.0f, 5f),
    LONG("Long", 1.45f, 8f),
}

enum class CrossmixStyleCategory {
    EVERYDAY,
    LIFT,
    FALL,
    FLAVOUR,
}

enum class CrossmixStyle(
    val title: String,
    val subtitle: String,
    val category: CrossmixStyleCategory,
) {
    AUTO("Auto (Smart)", "Chooses the transition from both tracks' energy", CrossmixStyleCategory.EVERYDAY),
    SMOOTH_BLEND("Smooth Blend", "Equal-power vocal-safe crossfade", CrossmixStyleCategory.EVERYDAY),
    BASS_SWAP("Bass Swap", "Clean low-end handoff on the drop", CrossmixStyleCategory.EVERYDAY),
    ECHO_FADE("Echo Fade", "Soft lingering tail on the outgoing track", CrossmixStyleCategory.FALL),
    FILTER_SWEEP("Filter Sweep", "Sweeps energy into the incoming track", CrossmixStyleCategory.LIFT),
    ENERGY_LIFT("Energy Lift", "Builds momentum into high-energy tracks", CrossmixStyleCategory.LIFT),
    CHILL_DROP("Chill Drop", "Gentle roll-off for calmer tracks", CrossmixStyleCategory.FALL),
    TAPE_STOP("Tape Stop", "Classic vinyl/tape slowdown handoff", CrossmixStyleCategory.FLAVOUR),
}

data class CrossmixSettings(
    val enabled: Boolean = false,
    val length: CrossmixLength = CrossmixLength.MEDIUM,
    val style: CrossmixStyle = CrossmixStyle.AUTO,
    val stunts: Boolean = true,
)

data class CrossmixEnvelope(
    val outgoingGain: Float,
    val incomingGain: Float,
    val duckFactor: Float,
)

data class CrossmixPairFacts(
    val haveAnalysis: Boolean,
    val hasOutGrid: Boolean,
    val beatLocked: Boolean,
    val keysClash: Boolean,
    val vocalClash: Boolean,
    val soft: Boolean,
    val energyDelta: Double = 0.0,
    val runwaySec: Double = 10.0,
    val outId: String = "",
    val inId: String = "",
)

data class CrossmixDecision(
    val style: CrossmixStyle,
    val strategy: String,
    val reason: String,
    val windowScale: Float = 1.0f,
)

object CrossmixPlanner {
    const val MIN_RUNWAY_SEC = 1.5

    /** djb2 hash over UTF-8 bytes of "out:in" as an unsigned 32-bit value for deterministic tie-breaking. */
    fun pairHash(outId: String, inId: String): Long {
        var h = 5381L
        for (b in "$outId:$inId".encodeToByteArray()) {
            h = ((h shl 5) + h + (b.toLong() and 0xFF)) and 0xFFFFFFFFL
        }
        return h
    }

    private fun pickWeighted(
        candidates: List<Pair<CrossmixStyle, Int>>,
        outId: String,
        inId: String,
    ): CrossmixStyle {
        val usable = candidates.filter { it.second > 0 }
        if (usable.isEmpty()) return CrossmixStyle.SMOOTH_BLEND
        val maxWeight = usable.maxOf { it.second }
        val tied = usable.filter { it.second == maxWeight }
        return if (tied.size == 1) {
            tied[0].first
        } else {
            tied[(pairHash(outId, inId) % tied.size).toInt()].first
        }
    }

    fun selectStrategy(
        settings: CrossmixSettings,
        facts: CrossmixPairFacts,
    ): CrossmixDecision {
        if (settings.style != CrossmixStyle.AUTO) {
            val style = if (!settings.stunts && settings.style.category == CrossmixStyleCategory.FLAVOUR) {
                CrossmixStyle.SMOOTH_BLEND
            } else {
                settings.style
            }
            return CrossmixDecision(style, strategy = "manual", reason = "user-selected ${style.title}")
        }

        if (facts.runwaySec < MIN_RUNWAY_SEC) {
            return CrossmixDecision(
                style = CrossmixStyle.SMOOTH_BLEND,
                strategy = "refused",
                reason = "short runway (${(facts.runwaySec * 10).toInt() / 10.0}s)",
                windowScale = 0.35f,
            )
        }
        if (!facts.haveAnalysis) {
            return CrossmixDecision(
                style = CrossmixStyle.SMOOTH_BLEND,
                strategy = "fallback",
                reason = "analysis unavailable",
            )
        }
        if (facts.soft) {
            return CrossmixDecision(
                style = CrossmixStyle.CHILL_DROP,
                strategy = "soft",
                reason = "low energy / loose pulse",
            )
        }
        if (facts.beatLocked && !facts.keysClash && !facts.vocalClash) {
            val liftWeight = if (facts.energyDelta > 0.12 && settings.stunts) 3 else 1
            val picked = pickWeighted(
                listOf(
                    CrossmixStyle.BASS_SWAP to 2,
                    CrossmixStyle.FILTER_SWEEP to 2,
                    CrossmixStyle.ENERGY_LIFT to liftWeight,
                ),
                facts.outId,
                facts.inId,
            )
            return CrossmixDecision(
                style = picked,
                strategy = "groove",
                reason = "tempo matched, keys and vocals clear",
            )
        }
        if (facts.beatLocked) {
            val picked = pickWeighted(
                listOf(
                    CrossmixStyle.ECHO_FADE to if (facts.vocalClash) 2 else 1,
                    CrossmixStyle.SMOOTH_BLEND to if (facts.vocalClash) 1 else 2,
                ),
                facts.outId,
                facts.inId,
            )
            return CrossmixDecision(
                style = picked,
                strategy = "groove-clash",
                reason = if (facts.vocalClash) "tempo matched, vocal clash kept short" else "tempo matched, key clash kept short",
                windowScale = 0.65f,
            )
        }
        if (facts.hasOutGrid) {
            val hasClash = facts.vocalClash || facts.keysClash
            val picked = pickWeighted(
                if (hasClash) {
                    listOf(CrossmixStyle.ECHO_FADE to 2, CrossmixStyle.FILTER_SWEEP to 1)
                } else {
                    listOf(CrossmixStyle.FILTER_SWEEP to 2, CrossmixStyle.ECHO_FADE to 1)
                },
                facts.outId,
                facts.inId,
            )
            return CrossmixDecision(
                style = picked,
                strategy = "phrase",
                reason = if (hasClash) "tempo mismatch with clash: phrase handoff" else "tempo mismatch: phrase handoff",
                windowScale = 0.85f,
            )
        }
        return CrossmixDecision(
            style = CrossmixStyle.SMOOTH_BLEND,
            strategy = "fallback",
            reason = "no reliable outgoing beat grid",
        )
    }

    fun effectiveDurationMs(baseSeconds: Float, length: CrossmixLength): Long {
        val clamped = (baseSeconds * length.multiplier).coerceIn(1.5f, 18f)
        return (clamped * 1000f).toLong()
    }

    fun resolveStyle(
        settings: CrossmixSettings,
        outgoingEnergy: Double? = null,
        incomingEnergy: Double? = null,
    ): CrossmixStyle {
        if (settings.style != CrossmixStyle.AUTO) {
            return if (!settings.stunts && settings.style.category == CrossmixStyleCategory.FLAVOUR) {
                CrossmixStyle.SMOOTH_BLEND
            } else {
                settings.style
            }
        }
        if (outgoingEnergy != null && incomingEnergy != null) {
            val delta = incomingEnergy - outgoingEnergy
            return when {
                delta > 0.12 -> if (settings.stunts) CrossmixStyle.ENERGY_LIFT else CrossmixStyle.FILTER_SWEEP
                delta < -0.12 -> CrossmixStyle.CHILL_DROP
                else -> CrossmixStyle.BASS_SWAP
            }
        }
        return CrossmixStyle.SMOOTH_BLEND
    }

    fun sampleEnvelope(style: CrossmixStyle, progress: Float): CrossmixEnvelope {
        val p = progress.coerceIn(0f, 1f)
        return when (style) {
            CrossmixStyle.AUTO,
            CrossmixStyle.SMOOTH_BLEND -> CrossmixEnvelope(
                outgoingGain = cos(p * (PI / 2.0)).toFloat(),
                incomingGain = sin(p * (PI / 2.0)).toFloat(),
                duckFactor = 0.15f * sin(p * PI).toFloat(),
            )
            CrossmixStyle.BASS_SWAP -> CrossmixEnvelope(
                outgoingGain = (1f - p.pow(1.3f)).coerceIn(0f, 1f),
                incomingGain = p.pow(0.75f).coerceIn(0f, 1f),
                duckFactor = 0.25f * sin(p * PI).toFloat(),
            )
            CrossmixStyle.ECHO_FADE -> CrossmixEnvelope(
                outgoingGain = (1f - p).pow(1.6f),
                incomingGain = sin(p * (PI / 2.0)).toFloat(),
                duckFactor = 0.2f * (1f - p),
            )
            CrossmixStyle.FILTER_SWEEP,
            CrossmixStyle.ENERGY_LIFT -> CrossmixEnvelope(
                outgoingGain = cos(p * (PI / 2.0)).toFloat(),
                incomingGain = p.pow(0.65f).coerceIn(0f, 1f),
                duckFactor = 0.1f,
            )
            CrossmixStyle.CHILL_DROP -> CrossmixEnvelope(
                outgoingGain = (1f - p).pow(1.2f),
                incomingGain = p.pow(1.2f),
                duckFactor = 0.3f * sin(p * PI).toFloat(),
            )
            CrossmixStyle.TAPE_STOP -> CrossmixEnvelope(
                outgoingGain = if (p < 0.55f) (1f - (p / 0.55f)).pow(2f) else 0f,
                incomingGain = if (p < 0.45f) 0f else ((p - 0.45f) / 0.55f).pow(0.8f),
                duckFactor = 0.35f * sin(p * PI).toFloat(),
            )
        }
    }

    fun normalizeOverlapGains(envelope: CrossmixEnvelope): CrossmixEnvelope {
        val rms = sqrt((envelope.outgoingGain * envelope.outgoingGain) + (envelope.incomingGain * envelope.incomingGain))
        if (rms <= 1f || rms <= 0.0001f) return envelope
        return envelope.copy(
            outgoingGain = (envelope.outgoingGain / rms).coerceIn(0f, 1f),
            incomingGain = (envelope.incomingGain / rms).coerceIn(0f, 1f),
        )
    }

    /** Silence-aware transition window ensuring Mix never blends into dead air. */
    fun computeTransitionWindowMs(
        durationMs: Long,
        baseMs: Long,
        trailingSilenceMs: Long = 0L,
        leadingSilenceMs: Long = 0L,
    ): Long {
        if (durationMs <= 10_000L) return 1_500L
        val usableMs = (durationMs - trailingSilenceMs.coerceAtLeast(0L) - leadingSilenceMs.coerceAtLeast(0L))
            .coerceAtLeast(6_000L)
        return baseMs.coerceIn(1_500L, (usableMs / 3L).coerceAtLeast(2_000L))
    }

    fun transitionScore(
        outgoingBpm: Float? = null,
        incomingBpm: Float? = null,
        outgoingEnergy: Double? = null,
        incomingEnergy: Double? = null,
        sameKeyOrRelative: Boolean = false,
    ): Float {
        var score = 0.5f
        if (outgoingBpm != null && incomingBpm != null && outgoingBpm > 0f && incomingBpm > 0f) {
            val ratio = abs(outgoingBpm - incomingBpm) / outgoingBpm
            score += (0.35f * (1f - (ratio / 0.15f).coerceIn(0f, 1f)))
        }
        if (outgoingEnergy != null && incomingEnergy != null) {
            val diff = abs(outgoingEnergy - incomingEnergy).toFloat()
            score += (0.15f * (1f - diff.coerceIn(0f, 1f)))
        }
        if (sameKeyOrRelative) score += 0.15f
        return score.coerceIn(0f, 1f)
    }
}
