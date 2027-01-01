package pushkar.chorus.music.lyrics.cantus

import pushkar.chorus.music.lyrics.synced.LyricLine
import kotlin.math.abs

object OffsetVerifierAgent {

    data class VerificationResult(
        val bestOffsetMs: Long,
        val baselineCorrelation: Float,
        val bestCorrelation: Float,
        val needsCorrection: Boolean,
    )

    private const val FRAME_MS = 32L

    fun verify(
        lines: List<LyricLine>,
        singingProbs32ms: FloatArray,
        minShiftMs: Long = -12_000L,
        maxShiftMs: Long = 30_000L,
    ): VerificationResult {
        val voicedLines = lines.filter { it.text.isNotBlank() && it.timeMs >= 0L }
        if (voicedLines.size < 3 || singingProbs32ms.size < 64) {
            return VerificationResult(0L, 0f, 0f, needsCorrection = false)
        }

        val frameCount = singingProbs32ms.size
        val baseline = scoreOffset(voicedLines, singingProbs32ms, frameCount, 0L)
        var bestOffset = 0L
        var bestScore = baseline
        var shift = minShiftMs
        while (shift <= maxShiftMs) {
            val score = scoreOffset(voicedLines, singingProbs32ms, frameCount, shift)
            if (score > bestScore) {
                bestScore = score
                bestOffset = shift
            }
            shift += 160L
        }

        val fineLo = (bestOffset - 224L).coerceAtLeast(minShiftMs)
        val fineHi = (bestOffset + 224L).coerceAtMost(maxShiftMs)
        shift = fineLo
        while (shift <= fineHi) {
            val score = scoreOffset(voicedLines, singingProbs32ms, frameCount, shift)
            if (score > bestScore) {
                bestScore = score
                bestOffset = shift
            }
            shift += FRAME_MS
        }

        val meaningfulShift = abs(bestOffset) >= 250L
        val meaningfulGain = (bestScore - baseline) >= 0.08f
        val needsCorrection = meaningfulShift && meaningfulGain && bestScore >= 0.42f

        return VerificationResult(
            bestOffsetMs = bestOffset,
            baselineCorrelation = baseline,
            bestCorrelation = bestScore,
            needsCorrection = needsCorrection,
        )
    }

    private fun scoreOffset(
        lines: List<LyricLine>,
        probs: FloatArray,
        frameCount: Int,
        shiftMs: Long,
    ): Float {
        var onsetHitSum = 0f
        var interiorSum = 0f
        var count = 0

        for (i in lines.indices) {
            val line = lines[i]
            val startMs = line.timeMs + shiftMs
            val startFrame = (startMs / FRAME_MS).toInt()
            if (startFrame !in 1 until frameCount - 2) continue

            val nextStartMs = lines.getOrNull(i + 1)?.timeMs?.plus(shiftMs) ?: (startMs + 3_000L)
            val lineEndMs = line.sungUntilMs ?: line.words.lastOrNull()?.endMs ?: 0L
            val endMs = if (lineEndMs > line.timeMs) minOf(lineEndMs + shiftMs, nextStartMs) else minOf(startMs + 3_000L, nextStartMs)
            val endFrame = (endMs / FRAME_MS).toInt().coerceIn(startFrame + 1, frameCount - 1)
            val before = probs[(startFrame - 3).coerceAtLeast(0)]
            val after = (probs[startFrame] + probs[(startFrame + 1).coerceAtMost(frameCount - 1)]) * 0.5f
            val onsetContrast = (after - before * 0.55f).coerceIn(-0.5f, 1f)

            val midFrame = ((startFrame + endFrame) / 2).coerceIn(0, frameCount - 1)
            val interior = (probs[startFrame] + probs[midFrame] + probs[(endFrame - 1).coerceAtLeast(0)]) / 3f

            onsetHitSum += onsetContrast
            interiorSum += interior
            count++
        }

        if (count == 0) return 0f
        return ((0.45f * (onsetHitSum / count)) + (0.55f * (interiorSum / count))).coerceIn(0f, 1f)
    }
}
