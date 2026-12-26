package pushkar.chorus.music.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class MixLane { GAIN, LOW, MID, HIGH, HP, LP, ECHO }

enum class MixEase { LINEAR, IN, OUT, COS, SIN }

data class MixKey(val at: Float, val value: Float, val ease: MixEase = MixEase.LINEAR)

data class DeckLaneSample(
    val gain: Float = 1f,
    val lowDb: Float = 0f,
    val midDb: Float = 0f,
    val highDb: Float = 0f,
    val highPassHz: Float = 20f,
    val lowPassHz: Float = 20_000f,
    val echoSend: Float = 0f,
)

data class CrossmixLaneFrame(
    val outgoing: DeckLaneSample,
    val incoming: DeckLaneSample,
    val headroomTrim: Float,
)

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

    /** Equal-power headroom trim: 1 / sqrt(outGain + inGain), clamped safely. */
    fun computeHeadroomTrim(outGain: Float, inGain: Float): Float {
        val sum = (outGain + inGain).coerceAtLeast(0.0001f)
        return if (sum > 1f) (1f / sqrt(sum)).coerceIn(0.65f, 1f) else 1f
    }

    private fun easeValue(ease: MixEase, u: Float): Float = when (ease) {
        MixEase.LINEAR -> u
        MixEase.IN -> u * u
        MixEase.OUT -> 1f - (1f - u) * (1f - u)
        MixEase.SIN -> sin(u * (PI / 2.0)).toFloat()
        MixEase.COS -> (1.0 - cos(u * (PI / 2.0))).toFloat()
    }

    private fun evalLane(keys: List<MixKey>, progress: Float, rest: Float, logScale: Boolean = false): Float {
        if (keys.isEmpty()) return rest
        val p = progress.coerceIn(0f, 1f)
        if (p <= keys.first().at) return keys.first().value
        if (p >= keys.last().at) return keys.last().value
        for (i in 0 until keys.lastIndex) {
            val a = keys[i]
            val b = keys[i + 1]
            if (p <= b.at) {
                val span = (b.at - a.at).coerceAtLeast(0.0001f)
                val u = easeValue(b.ease, ((p - a.at) / span).coerceIn(0f, 1f))
                return if (logScale && a.value > 0f && b.value > 0f) {
                    exp(ln(a.value) + (ln(b.value) - ln(a.value)) * u)
                } else {
                    a.value + (b.value - a.value) * u
                }
            }
        }
        return keys.last().value
    }

    /** Samples full per-deck gain, 3-band EQ, HPF/LPF cutoffs, echo send, and headroom trim. */
    fun sampleLanes(style: CrossmixStyle, progress: Float): CrossmixLaneFrame {
        val p = progress.coerceIn(0f, 1f)
        val env = sampleEnvelope(style, p)
        val (outSample, inSample) = when (style) {
            CrossmixStyle.AUTO,
            CrossmixStyle.SMOOTH_BLEND -> {
                DeckLaneSample(gain = env.outgoingGain) to DeckLaneSample(gain = env.incomingGain)
            }
            CrossmixStyle.BASS_SWAP -> {
                val outLow = evalLane(
                    listOf(MixKey(0f, 0f), MixKey(0.46f, 0f), MixKey(0.54f, -12f)),
                    p,
                    0f,
                )
                val inLow = evalLane(
                    listOf(MixKey(0f, -12f), MixKey(0.46f, -12f), MixKey(0.54f, 0f)),
                    p,
                    0f,
                )
                DeckLaneSample(gain = env.outgoingGain, lowDb = outLow, highDb = -8f * p) to
                    DeckLaneSample(gain = env.incomingGain, lowDb = inLow, highDb = -8f * (1f - p))
            }
            CrossmixStyle.FILTER_SWEEP -> {
                val outHp = evalLane(
                    listOf(MixKey(0f, 20f), MixKey(0.45f, 20f), MixKey(1f, 1800f, MixEase.IN)),
                    p,
                    20f,
                    logScale = true,
                )
                val inLp = evalLane(
                    listOf(MixKey(0f, 380f), MixKey(0.65f, 20_000f, MixEase.OUT)),
                    p,
                    20_000f,
                    logScale = true,
                )
                val outLow = evalLane(listOf(MixKey(0f, 0f), MixKey(0.44f, 0f), MixKey(0.56f, -12f)), p, 0f)
                val inLow = evalLane(listOf(MixKey(0f, -12f), MixKey(0.44f, -12f), MixKey(0.56f, 0f)), p, 0f)
                DeckLaneSample(gain = env.outgoingGain, lowDb = outLow, highPassHz = outHp) to
                    DeckLaneSample(gain = env.incomingGain, lowDb = inLow, lowPassHz = inLp)
            }
            CrossmixStyle.ECHO_FADE -> {
                val echoSend = evalLane(
                    listOf(MixKey(0f, 0f), MixKey(0.25f, 0f), MixKey(0.45f, 0.8f), MixKey(0.68f, 0f)),
                    p,
                    0f,
                )
                val outHp = evalLane(
                    listOf(MixKey(0f, 20f), MixKey(0.25f, 20f), MixKey(0.55f, 450f, MixEase.IN)),
                    p,
                    20f,
                    logScale = true,
                )
                val inLow = evalLane(listOf(MixKey(0f, -12f), MixKey(0.55f, -12f), MixKey(0.8f, 0f)), p, 0f)
                DeckLaneSample(gain = env.outgoingGain, highPassHz = outHp, echoSend = echoSend) to
                    DeckLaneSample(gain = env.incomingGain, lowDb = inLow)
            }
            CrossmixStyle.ENERGY_LIFT -> {
                val outHp = evalLane(
                    listOf(MixKey(0f, 20f), MixKey(0.3f, 20f), MixKey(1f, 1200f, MixEase.IN)),
                    p,
                    20f,
                    logScale = true,
                )
                val outLow = evalLane(listOf(MixKey(0f, 0f), MixKey(0.28f, 0f), MixKey(0.42f, -12f)), p, 0f)
                val inLow = evalLane(listOf(MixKey(0f, -12f), MixKey(0.28f, -12f), MixKey(0.42f, 0f)), p, 0f)
                DeckLaneSample(gain = env.outgoingGain, lowDb = outLow, highPassHz = outHp, highDb = -6f * p) to
                    DeckLaneSample(gain = env.incomingGain, lowDb = inLow)
            }
            CrossmixStyle.CHILL_DROP -> {
                val outLp = evalLane(
                    listOf(MixKey(0f, 20_000f), MixKey(0.5f, 20_000f), MixKey(1f, 2_200f, MixEase.IN)),
                    p,
                    20_000f,
                    logScale = true,
                )
                val inLow = evalLane(listOf(MixKey(0f, -6f), MixKey(0.7f, -6f), MixKey(1f, 0f)), p, 0f)
                DeckLaneSample(gain = env.outgoingGain, lowPassHz = outLp) to
                    DeckLaneSample(gain = env.incomingGain, lowDb = inLow)
            }
            CrossmixStyle.TAPE_STOP -> {
                val outLp = evalLane(
                    listOf(MixKey(0f, 20_000f), MixKey(0.55f, 650f, MixEase.IN)),
                    p,
                    20_000f,
                    logScale = true,
                )
                val echoSend = evalLane(
                    listOf(MixKey(0f, 0f), MixKey(0.35f, 0.45f), MixKey(0.6f, 0f)),
                    p,
                    0f,
                )
                DeckLaneSample(gain = env.outgoingGain, lowPassHz = outLp, echoSend = echoSend) to
                    DeckLaneSample(gain = env.incomingGain)
            }
        }
        return CrossmixLaneFrame(
            outgoing = outSample,
            incoming = inSample,
            headroomTrim = computeHeadroomTrim(outSample.gain, inSample.gain),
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
