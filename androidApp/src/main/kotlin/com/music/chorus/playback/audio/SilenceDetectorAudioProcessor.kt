package pushkar.chorus.music.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.sqrt

object VocalEnergyMonitor {
    private val listeners = AtomicInteger(0)

    @Volatile
    var vocalEnergy: Float = 1f
        internal set

    @Volatile
    var fullEnergy: Float = 0f
        internal set

    @Volatile
    var bassEnergy: Float = 0f
        internal set

    @Volatile
    var midEnergy: Float = 0f
        internal set

    @Volatile
    var highEnergy: Float = 0f
        internal set

    @Volatile
    var beatStrength: Float = 0f
        internal set

    @Volatile
    var beatSequence: Int = 0
        internal set

    @Volatile
    var isVocalActive: Boolean = false
        internal set

    @Volatile
    var isSingingActive: Boolean = false
        internal set

    @Volatile
    var vocalBrightness: Float = 0f
        internal set

    @Volatile
    var isSustainedNote: Boolean = false
        internal set

    @Volatile
    var lastUpdatedNanos: Long = 0L
        internal set

    @Volatile
    internal var resetSequence: Int = 0

    fun acquire() {
        listeners.incrementAndGet()
    }

    fun release() {
        if (listeners.decrementAndGet() <= 0) {
            listeners.set(0)
            vocalEnergy = 1f
            fullEnergy = 0f
            bassEnergy = 0f
            midEnergy = 0f
            highEnergy = 0f
            beatStrength = 0f
            isVocalActive = false
            isSingingActive = false
            vocalBrightness = 0f
            isSustainedNote = false
        }
    }

    fun resetTrackState() {
        resetSequence++
        vocalEnergy = 0f
        fullEnergy = 0f
        bassEnergy = 0f
        midEnergy = 0f
        highEnergy = 0f
        beatStrength = 0f
        isVocalActive = false
        NeuralVocalAligner.resetLiveStream()
        isSingingActive = false
        vocalBrightness = 0f
        isSustainedNote = false
    }

    fun isObserved(): Boolean = listeners.get() > 0

    fun isLive(nowNanos: Long = System.nanoTime()): Boolean =
        isObserved() && lastUpdatedNanos > 0L && (nowNanos - lastUpdatedNanos) < 350_000_000L
}

@UnstableApi
class SilenceDetectorAudioProcessor(
    private val minSilenceDurationUs: Long = 2_000_000L,
    private val silenceThreshold: Int = 256,
    private val onLongSilence: () -> Unit,
) : AudioProcessor {

    private var sampleRate = 0
    private var channelCount = 0
    private var encoding = C.ENCODING_INVALID

    private var internalBuffer: ByteBuffer = EMPTY_BUFFER
    private var outputBuffer: ByteBuffer = EMPTY_BUFFER
    private var inputEnded = false

    @Volatile
    var instantModeEnabled: Boolean = false

    @Volatile
    private var consecutiveSilentFrames: Long = 0

    @Volatile
    private var inSilence: Boolean = false

    private var notifiedThisSilence = false
    private var hpPrevIn = 0f
    private var hpPrevOut = 0f
    private var lpOut = 0f
    private var formantHpPrevIn = 0f
    private var formantHpPrevOut = 0f
    private var formantLpOut = 0f
    private var upperHpPrevIn = 0f
    private var upperHpPrevOut = 0f
    private var upperLpOut = 0f
    private var lowLpOut = 0f
    private var bassLpOut = 0f
    private var trebleHpPrevIn = 0f
    private var trebleHpPrevOut = 0f
    private var smoothedVocalRms = 0f
    private var smoothedFullRms = 0f
    private var smoothedFormantRms = 0f
    private var smoothedUpperRms = 0f
    private var smoothedLowRms = 0f
    private var smoothedBassRms = 0f
    private var smoothedHighRms = 0f
    private var prevBassNorm = 0f
    private var prevFullNorm = 0f
    private var avgBeatFlux = 0.04f
    private var beatCooldownMs = 0f
    private var singingHoldMs = 0f
    private var fastVocalEnv = 0f
    private var slowVocalEnv = 0f
    private var avgBrightness = 0.42f
    private var prevBandRms = 0f
    private var baselineNoiseFloor = 0.04f
    private var vocalHoldMs = 0f
    private var vocalDropMs = 0f
    private var sustainMs = 0f
    private var seenResetSeq = VocalEnergyMonitor.resetSequence
    private var liveResamplePhase = 0.0
    private var live16kScratch = FloatArray(1024)

    override fun configure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        sampleRate = inputAudioFormat.sampleRate
        channelCount = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding

        if (encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }

        return inputAudioFormat
    }

    override fun isActive(): Boolean =
        instantModeEnabled || VocalEnergyMonitor.isObserved()

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) {
            outputBuffer = EMPTY_BUFFER
            return
        }

        if (instantModeEnabled && sampleRate > 0 && channelCount > 0) {
            detectSilence(inputBuffer)
        } else {
            clearSilenceState()
        }

        if (VocalEnergyMonitor.isObserved() && sampleRate > 0 && channelCount > 0) {
            val savedPos = inputBuffer.position()
            try {
                sampleVocalBandEnergy(inputBuffer)
            } catch (_: Throwable) {
                inputBuffer.position(savedPos)
            }
        }

        val out = replaceOutputBuffer(inputBuffer.remaining())
        out.put(inputBuffer)
        out.flip()
    }

    private fun detectSilence(inputBuffer: ByteBuffer) {

        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)

        val frameCount = inputBuffer.remaining() / 2 / channelCount
        val basePosition = inputBuffer.position()

        repeat(frameCount) { frameIndex ->
            var framePeak = 0
            repeat(channelCount) { channelIndex ->
                val sampleIndex = basePosition + (frameIndex * channelCount + channelIndex) * 2
                val sampleValue = abs(inputBuffer.getShort(sampleIndex).toInt())
                if (sampleValue > framePeak) {
                    framePeak = sampleValue
                }
            }

            if (framePeak < silenceThreshold) {
                consecutiveSilentFrames++
                val silentDurationUs = (consecutiveSilentFrames * 1_000_000L) / sampleRate
                if (silentDurationUs >= minSilenceDurationUs) {
                    inSilence = true
                    if (!notifiedThisSilence) {
                        notifiedThisSilence = true
                        onLongSilence()
                    }
                }
            } else {
                clearSilenceState()
            }
        }
    }

    private fun sampleVocalBandEnergy(inputBuffer: ByteBuffer) {
        if (seenResetSeq != VocalEnergyMonitor.resetSequence) {
            seenResetSeq = VocalEnergyMonitor.resetSequence
            resetVocalFilters()
        }
        inputBuffer.order(ByteOrder.LITTLE_ENDIAN)
        val frameCount = inputBuffer.remaining() / 2 / channelCount
        if (frameCount <= 0 || sampleRate <= 0) return
        val basePosition = inputBuffer.position()
        if (NeuralVocalAligner.isLiveEnabled() && VocalEnergyMonitor.isObserved()) {
            pushLiveAudioToNeural(inputBuffer, basePosition, frameCount)
        }
        val dt = 1f / sampleRate.toFloat()
        val hpRc = 1f / (2f * Math.PI.toFloat() * 300f)
        val hpAlpha = hpRc / (hpRc + dt)
        val lpRc = 1f / (2f * Math.PI.toFloat() * 3400f)
        val lpAlpha = dt / (lpRc + dt)

        // Formant band (800 Hz - 2.8 kHz) helps distinguish human singing from pure bass/drums/cymbals
        val fHpRc = 1f / (2f * Math.PI.toFloat() * 800f)
        val fHpAlpha = fHpRc / (fHpRc + dt)
        val fLpRc = 1f / (2f * Math.PI.toFloat() * 2800f)
        val fLpAlpha = dt / (fLpRc + dt)

        // Upper-vocal / head-voice band (1.4 kHz - 3.4 kHz) vs chest/low-mid (300 - 900 Hz)
        val uHpRc = 1f / (2f * Math.PI.toFloat() * 1400f)
        val uHpAlpha = uHpRc / (uHpRc + dt)
        val lowLpRc = 1f / (2f * Math.PI.toFloat() * 900f)
        val lowLpAlpha = dt / (lowLpRc + dt)
        val bassLpRc = 1f / (2f * Math.PI.toFloat() * 250f)
        val bassLpAlpha = dt / (bassLpRc + dt)
        val trebleHpRc = 1f / (2f * Math.PI.toFloat() * 4000f)
        val trebleHpAlpha = trebleHpRc / (trebleHpRc + dt)

        var sumVocalSq = 0.0
        var sumFormantSq = 0.0
        var sumUpperSq = 0.0
        var sumLowSq = 0.0
        var sumBassSq = 0.0
        var sumHighSq = 0.0
        var sumFullSq = 0.0
        var count = 0
        val step = (frameCount / 64).coerceAtLeast(1)
        var frameIndex = 0
        while (frameIndex < frameCount) {
            var mono = 0f
            var ch = 0
            while (ch < channelCount) {
                val sampleIndex = basePosition + (frameIndex * channelCount + ch) * 2
                mono += inputBuffer.getShort(sampleIndex).toFloat() / 32768f
                ch++
            }
            mono /= channelCount.toFloat()

            val hp = hpAlpha * (hpPrevOut + mono - hpPrevIn)
            hpPrevIn = mono
            hpPrevOut = hp
            lpOut += lpAlpha * (hp - lpOut)

            val fHp = fHpAlpha * (formantHpPrevOut + mono - formantHpPrevIn)
            formantHpPrevIn = mono
            formantHpPrevOut = fHp
            formantLpOut += fLpAlpha * (fHp - formantLpOut)

            val uHp = uHpAlpha * (upperHpPrevOut + mono - upperHpPrevIn)
            upperHpPrevIn = mono
            upperHpPrevOut = uHp
            upperLpOut += lpAlpha * (uHp - upperLpOut)
            lowLpOut += lowLpAlpha * (hp - lowLpOut)
            bassLpOut += bassLpAlpha * (mono - bassLpOut)
            val tHp = trebleHpAlpha * (trebleHpPrevOut + mono - trebleHpPrevIn)
            trebleHpPrevIn = mono
            trebleHpPrevOut = tHp

            sumVocalSq += (lpOut * lpOut).toDouble()
            sumFormantSq += (formantLpOut * formantLpOut).toDouble()
            sumUpperSq += (upperLpOut * upperLpOut).toDouble()
            sumLowSq += (lowLpOut * lowLpOut).toDouble()
            sumBassSq += (bassLpOut * bassLpOut).toDouble()
            sumHighSq += (tHp * tHp).toDouble()
            sumFullSq += (mono * mono).toDouble()
            count++
            frameIndex += step
        }
        if (count > 0) {
            val bufferMs = (frameCount * 1000f) / sampleRate.toFloat()
            val vocalNorm = (sqrt(sumVocalSq / count).toFloat() * 4.2f).coerceIn(0f, 1f)
            val formantNorm = (sqrt(sumFormantSq / count).toFloat() * 5.0f).coerceIn(0f, 1f)
            val upperNorm = (sqrt(sumUpperSq / count).toFloat() * 5.5f).coerceIn(0f, 1f)
            val lowNorm = (sqrt(sumLowSq / count).toFloat() * 4.5f).coerceIn(0f, 1f)
            val bassNorm = (sqrt(sumBassSq / count).toFloat() * 3.8f).coerceIn(0f, 1f)
            val highNorm = (sqrt(sumHighSq / count).toFloat() * 6.5f).coerceIn(0f, 1f)
            val fullNorm = (sqrt(sumFullSq / count).toFloat() * 3.0f).coerceIn(0f, 1f)

            smoothedVocalRms = smoothedVocalRms * 0.65f + vocalNorm * 0.35f
            smoothedFormantRms = smoothedFormantRms * 0.65f + formantNorm * 0.35f
            smoothedUpperRms = smoothedUpperRms * 0.65f + upperNorm * 0.35f
            smoothedLowRms = smoothedLowRms * 0.65f + lowNorm * 0.35f
            smoothedBassRms = smoothedBassRms * 0.72f + bassNorm * 0.28f
            smoothedHighRms = smoothedHighRms * 0.58f + highNorm * 0.42f
            smoothedFullRms = smoothedFullRms * 0.70f + fullNorm * 0.30f

            val rawFlux = maxOf(0f, bassNorm - prevBassNorm) * 0.70f + maxOf(0f, fullNorm - prevFullNorm) * 0.30f
            prevBassNorm = bassNorm
            prevFullNorm = fullNorm
            avgBeatFlux = avgBeatFlux * 0.92f + rawFlux * 0.08f
            beatCooldownMs = (beatCooldownMs - bufferMs).coerceAtLeast(0f)
            if (rawFlux > maxOf(0.08f, avgBeatFlux * 1.65f) && beatCooldownMs <= 0f && fullNorm >= 0.10f) {
                beatCooldownMs = 160f
                VocalEnergyMonitor.beatStrength = (rawFlux * 2.8f).coerceIn(0.35f, 1f)
                VocalEnergyMonitor.beatSequence++
            }

            // Slowly adapt ambient instrumental floor upward/downward when vocal energy is low
            if (smoothedFormantRms < baselineNoiseFloor * 1.4f) {
                baselineNoiseFloor = (baselineNoiseFloor * 0.96f + smoothedFormantRms * 0.04f).coerceIn(0.02f, 0.25f)
            }

            val formantRatio = (smoothedFormantRms / (smoothedFullRms + 0.05f)).coerceIn(0f, 1.5f)
            val modulationFlux = abs(smoothedVocalRms - prevBandRms)
            val prevRms = prevBandRms
            prevBandRms = smoothedVocalRms

            val aboveFloor = ((smoothedVocalRms - baselineNoiseFloor) / (1f - baselineNoiseFloor)).coerceIn(0f, 1f)
            val confidence = (aboveFloor * 0.55f + (formantRatio / 1.2f).coerceIn(0f, 1f) * 0.35f + (modulationFlux * 3f).coerceIn(0f, 0.2f))
                .coerceIn(0f, 1f)
            val nowNanos = System.nanoTime()
            val neuralLive = NeuralVocalAligner.isLiveNeuralActive(nowNanos)
            val neuralProb = if (neuralLive) NeuralVocalAligner.currentLiveProb() else 0f
            val effectiveConfidence = if (neuralLive) {
                (confidence * 0.40f + neuralProb * 0.60f).coerceIn(0f, 1f)
            } else {
                confidence
            }

            if (effectiveConfidence >= 0.36f && smoothedVocalRms >= 0.08f) {
                vocalDropMs = 0f
                vocalHoldMs = (vocalHoldMs + bufferMs).coerceAtMost(2_000f)
                if (vocalHoldMs >= 160f) {
                    VocalEnergyMonitor.isVocalActive = true
                }
            } else if (effectiveConfidence < 0.22f || smoothedVocalRms < 0.05f) {
                vocalHoldMs = 0f
                vocalDropMs = (vocalDropMs + bufferMs).coerceAtMost(2_000f)
                if (vocalDropMs >= 420f) {
                    VocalEnergyMonitor.isVocalActive = false
                }
            }

            // Relative brightness (self-calibrated to this song's vocalist)
            val rawBrightness = (smoothedUpperRms / (smoothedLowRms + smoothedUpperRms + 0.01f)).coerceIn(0f, 1f)
            if (VocalEnergyMonitor.isVocalActive) {
                avgBrightness = (avgBrightness * 0.985f + rawBrightness * 0.015f).coerceIn(0.20f, 0.75f)
            }
            val relativeBrightness = ((rawBrightness - avgBrightness * 0.85f) / 0.35f).coerceIn(0f, 1f)

            // Fast (~25ms) vs Slow (~180ms) vocal envelope for sustained note & vowel detection
            val fastAlpha = (bufferMs / (25f + bufferMs)).coerceIn(0.15f, 0.85f)
            val slowAlpha = (bufferMs / (180f + bufferMs)).coerceIn(0.03f, 0.45f)
            fastVocalEnv += fastAlpha * (vocalNorm - fastVocalEnv)
            slowVocalEnv += slowAlpha * (vocalNorm - slowVocalEnv)

            // Sustained vocal note / focus detection: require steady brightness + energy without syllable attack
            if (VocalEnergyMonitor.isVocalActive && smoothedVocalRms >= 0.18f && relativeBrightness >= 0.35f && fastVocalEnv <= slowVocalEnv * 1.25f) {
                sustainMs = (sustainMs + bufferMs).coerceAtMost(4_000f)
            } else {
                sustainMs = (sustainMs - bufferMs * 2f).coerceAtLeast(0f)
            }

            // Singing vs. spoken dialogue heuristic: singing has sustained vowel continuity + musical bed (<250 Hz)
            val hasMusicalBed = smoothedBassRms >= 0.09f || smoothedFullRms > smoothedFormantRms * 1.15f
            val vowelSteady = smoothedFormantRms >= 0.10f && fastVocalEnv <= slowVocalEnv * 1.45f
            val neuralSingingOk = !neuralLive || neuralProb >= 0.25f || confidence >= 0.55f
            if (VocalEnergyMonitor.isVocalActive && neuralSingingOk && (hasMusicalBed || vowelSteady)) {
                singingHoldMs = (singingHoldMs + bufferMs).coerceAtMost(2_000f)
                if (singingHoldMs >= 260f) {
                    VocalEnergyMonitor.isSingingActive = true
                }
            } else {
                singingHoldMs = (singingHoldMs - bufferMs * 1.5f).coerceAtLeast(0f)
                if (singingHoldMs <= 0f) {
                    VocalEnergyMonitor.isSingingActive = false
                }
            }

            VocalEnergyMonitor.vocalEnergy = smoothedVocalRms
            VocalEnergyMonitor.fullEnergy = smoothedFullRms
            VocalEnergyMonitor.bassEnergy = smoothedBassRms
            VocalEnergyMonitor.midEnergy = smoothedLowRms
            VocalEnergyMonitor.highEnergy = smoothedHighRms
            VocalEnergyMonitor.vocalBrightness = relativeBrightness
            VocalEnergyMonitor.isSustainedNote = sustainMs >= 320f
            VocalEnergyMonitor.lastUpdatedNanos = nowNanos
        }
    }

    private fun pushLiveAudioToNeural(inputBuffer: ByteBuffer, basePosition: Int, frameCount: Int) {
        if (sampleRate <= 0 || channelCount <= 0) return
        val ratio = sampleRate.toDouble() / 16_000.0
        var outCount = 0
        var pos = liveResamplePhase
        while (pos < frameCount) {
            val frameIdx = pos.toInt()
            var mono = 0f
            var ch = 0
            while (ch < channelCount) {
                val sampleIdx = basePosition + (frameIdx * channelCount + ch) * 2
                mono += inputBuffer.getShort(sampleIdx) / 32768f
                ch++
            }
            if (outCount >= live16kScratch.size) {
                live16kScratch = live16kScratch.copyOf(live16kScratch.size * 2)
            }
            live16kScratch[outCount++] = mono / channelCount
            pos += ratio
        }
        liveResamplePhase = pos - frameCount
        if (outCount > 0) {
            NeuralVocalAligner.pushLive16kSamples(live16kScratch, outCount)
        }
    }

    private fun resetVocalFilters() {
        hpPrevIn = 0f
        hpPrevOut = 0f
        lpOut = 0f
        formantHpPrevIn = 0f
        formantHpPrevOut = 0f
        formantLpOut = 0f
        upperHpPrevIn = 0f
        upperHpPrevOut = 0f
        upperLpOut = 0f
        lowLpOut = 0f
        bassLpOut = 0f
        smoothedVocalRms = 0f
        smoothedFullRms = 0f
        smoothedFormantRms = 0f
        smoothedUpperRms = 0f
        smoothedLowRms = 0f
        smoothedBassRms = 0f
        singingHoldMs = 0f
        fastVocalEnv = 0f
        slowVocalEnv = 0f
        avgBrightness = 0.42f
        prevBandRms = 0f
        baselineNoiseFloor = 0.04f
        vocalHoldMs = 0f
        vocalDropMs = 0f
        sustainMs = 0f
        liveResamplePhase = 0.0
    }

    private fun clearSilenceState() {
        consecutiveSilentFrames = 0
        inSilence = false
        notifiedThisSilence = false
    }

    fun resetTracking() {
        clearSilenceState()
    }

    fun isCurrentlySilent(): Boolean = inSilence

    override fun queueEndOfStream() {
        inputEnded = true
    }

    override fun getOutput(): ByteBuffer {
        val output = outputBuffer
        outputBuffer = EMPTY_BUFFER
        return output
    }

    override fun isEnded(): Boolean = inputEnded && outputBuffer === EMPTY_BUFFER

    override fun flush(streamMetadata: AudioProcessor.StreamMetadata) {
        outputBuffer = EMPTY_BUFFER
        inputEnded = false
        clearSilenceState()
        resetVocalFilters()
    }

    override fun reset() {
        flush(AudioProcessor.StreamMetadata.DEFAULT)
        internalBuffer = EMPTY_BUFFER
        sampleRate = 0
        channelCount = 0
        encoding = C.ENCODING_INVALID
    }

    private fun replaceOutputBuffer(size: Int): ByteBuffer {
        if (internalBuffer.capacity() < size) {
            internalBuffer = ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder())
        } else {
            internalBuffer.clear()
        }
        outputBuffer = internalBuffer
        return internalBuffer
    }

    companion object {
        private val EMPTY_BUFFER: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())
    }
}
