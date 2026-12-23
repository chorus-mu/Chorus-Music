package pushkar.chorus.music.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Transition length preset for Smart Crossmix. */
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

/** Clean-room transition styles for Smart Crossmix. */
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

object CrossmixPlanner {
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

    /** Constant-power normalization so overlapping tracks never clip or spike in volume. */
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

    /**
     * Compatibility score (0f..1f) used when "Pick best next song" is enabled.
     * Higher score = smoother tempo, key, and energy flow.
     */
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
