package pushkar.chorus.music.lyrics.cantus

import kotlin.math.abs
import kotlin.math.sqrt

object SingingVsSpeechAgent {
    const val SAMPLE_RATE_HZ = 16_000
    const val FRAME_SAMPLES = 512 // 32 ms @ 16 kHz
    private const val MIN_PITCH_LAG = 32 // ~500 Hz max fundamental (female high notes)
    private const val MAX_PITCH_LAG = 200 // ~80 Hz min fundamental (male low notes)

    @Volatile
    var isLiveSinging: Boolean = false
        private set

    @Volatile
    var liveSingingConfidence: Float = 0f
        private set

    private var liveLastLag: Int = 0
    private var liveHarmonicEma: Float = 0f
    private var liveStabilityEma: Float = 0f

    fun resetLive() {
        isLiveSinging = false
        liveSingingConfidence = 0f
        liveLastLag = 0
        liveHarmonicEma = 0f
        liveStabilityEma = 0f
    }

    fun classifyOffline(
        pcm16k: FloatArray,
        vadProbs32ms: FloatArray? = null,
        umxVocalProbs32ms: FloatArray? = null,
    ): FloatArray {
        val frameCount = pcm16k.size / FRAME_SAMPLES
        if (frameCount <= 0) return FloatArray(0)

        val out = FloatArray(frameCount)
        val lagStep = 2 // 2x stride cuts CPU cost in half with negligible pitch accuracy loss
        var prevLag = 0
        var sustainFrames = 0

        for (f in 0 until frameCount) {
            val base = f * FRAME_SAMPLES
            var energy = 0.0
            for (i in 0 until FRAME_SAMPLES) {
                val s = pcm16k[base + i].toDouble()
                energy += s * s
            }
            val rms = sqrt(energy / FRAME_SAMPLES).toFloat()
            if (rms < 0.008f) {
                sustainFrames = 0
                prevLag = 0
                out[f] = 0f
                continue
            }

            var bestCorr = 0f
            var bestLag = 0
            val denom = (energy.coerceAtLeast(1e-9)).toFloat()
            var lag = MIN_PITCH_LAG
            while (lag <= MAX_PITCH_LAG) {
                var num = 0f
                val limit = FRAME_SAMPLES - lag
                var i = 0
                while (i < limit) {
                    num += pcm16k[base + i] * pcm16k[base + i + lag]
                    i += 2
                }
                val corr = (num * 2f) / denom
                if (corr > bestCorr) {
                    bestCorr = corr
                    bestLag = lag
                }
                lag += lagStep
            }

            val harmonicity = ((bestCorr - 0.25f) / 0.55f).coerceIn(0f, 1f)
            val lagDelta = if (prevLag > 0 && bestLag > 0) abs(bestLag - prevLag) else 99
            val stability = when {
                bestLag == 0 -> 0f
                lagDelta <= 4 -> 1f
                lagDelta <= 10 -> 0.65f
                lagDelta <= 20 -> 0.25f
                else -> 0f
            }
            prevLag = if (harmonicity > 0.28f) bestLag else 0

            if (harmonicity > 0.35f && stability > 0.5f) {
                sustainFrames = (sustainFrames + 1).coerceAtMost(20)
            } else {
                sustainFrames = (sustainFrames - 1).coerceAtLeast(0)
            }
            val sustainBonus = (sustainFrames / 8f).coerceIn(0f, 1f)

            val vad = vadProbs32ms?.getOrNull(f)?.coerceIn(0f, 1f) ?: 0.5f
            val umx = umxVocalProbs32ms?.getOrNull(f)?.coerceIn(0f, 1f) ?: vad
            val musicalScore = (0.42f * harmonicity + 0.33f * stability + 0.25f * sustainBonus)
            val voiceGate = (0.55f * umx + 0.45f * vad).coerceIn(0f, 1f)
            val raw = if (vad > 0.6f && musicalScore < 0.28f) {
                voiceGate * 0.20f
            } else {
                voiceGate * (0.45f + 0.55f * musicalScore)
            }
            out[f] = raw.coerceIn(0f, 1f)
        }

        val smoothed = FloatArray(frameCount)
        for (f in 0 until frameCount) {
            var sum = 0f
            var count = 0
            val lo = (f - 2).coerceAtLeast(0)
            val hi = (f + 2).coerceAtMost(frameCount - 1)
            for (k in lo..hi) {
                sum += out[k]
                count++
            }
            smoothed[f] = sum / count
        }
        return smoothed
    }

    fun findFirstSingingOnsetMs(
        singingProbs32ms: FloatArray,
        threshold: Float = 0.42f,
        minSustainedFrames: Int = 3, // ~96 ms sustained sung note
    ): Long? {
        if (singingProbs32ms.isEmpty()) return null
        var run = 0
        for (i in singingProbs32ms.indices) {
            if (singingProbs32ms[i] >= threshold) {
                run++
                if (run >= minSustainedFrames) {
                    val onsetFrame = (i - minSustainedFrames + 1).coerceAtLeast(0)
                    return onsetFrame * 32L
                }
            } else {
                run = 0
            }
        }
        return null
    }

    fun updateLiveSnapshot(
        vocalEnergy: Float,
        neuralVadProb: Float,
        isSustainedNote: Boolean,
        musicBedEnergy: Float,
    ) {
        val sustained = if (isSustainedNote) 1f else 0f
        val bedFactor = (musicBedEnergy / 0.08f).coerceIn(0.25f, 1f)
        liveHarmonicEma += ((vocalEnergy * bedFactor) - liveHarmonicEma) * 0.22f
        liveStabilityEma += (sustained - liveStabilityEma) * 0.18f

        val combined = (0.45f * neuralVadProb + 0.30f * liveHarmonicEma.coerceIn(0f, 1f) + 0.25f * liveStabilityEma)
            .coerceIn(0f, 1f)
        liveSingingConfidence = combined
        isLiveSinging = if (isLiveSinging) combined >= 0.30f else combined >= 0.44f
    }
}
