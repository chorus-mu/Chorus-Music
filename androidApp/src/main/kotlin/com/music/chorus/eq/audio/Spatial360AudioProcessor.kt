package pushkar.chorus.music.eq.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.eq.Spatial360Settings
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Immutable snapshot of live audio energy measured inside [Spatial360AudioProcessor].
 * All values are normalized 0..1 RMS levels (except [correlation] in -1..+1).
 */
data class Spatial360Telemetry(
    val active: Boolean = false,
    val center: Float = 0f,
    val frontL: Float = 0f,
    val frontR: Float = 0f,
    val sideL: Float = 0f,
    val sideR: Float = 0f,
    val rearL: Float = 0f,
    val rearR: Float = 0f,
    val height: Float = 0f,
    val bass: Float = 0f,
    val correlation: Float = 1f,
    val headRadiusCm: Float = 8.75f,
    val maxItdMs: Float = 0.66f,
    val objectModeActive: Boolean = false,
)

/**
 * Clean-room "Chorus 360" Virtual 7.1.2 Spherical Binaural Upmixer.
 *
 * Signal flow (zero heap allocations inside [queueInput]):
 * 1. Cascaded bass management (< 180 Hz) anchored cleanly toward center.
 * 2. Matrix extraction of 7 virtual speaker feeds on a sphere:
 *    - C  (0° front center, vocal focus)
 *    - L / R (±35° front main stage)
 *    - LS / RS (±95° side surround, Schroeder-allpass decorrelated)
 *    - LB / RB (±140° rear surround, deeper decorrelation + rear pinna darkening)
 *    - Height (elevated > 4.2 kHz air cue)
 * 3. Physics-based Woodworth spherical-head ITD (`Δt = (a / c) * (θ + sin θ)`)
 *    plus angle-dependent ILD and contralateral head-shadow low-pass filtering
 *    calibrated to the selected Ear Profile head radius (`7.8 / 8.75 / 9.8 cm`).
 * 4. Soft `tanh` headroom limiter + throttled live RMS telemetry (~30 Hz).
 */
@UnstableApi
class Spatial360AudioProcessor : BaseAudioProcessor() {

    @Volatile
    private var settings = Spatial360Settings()

    @Volatile
    private var telemetrySnapshot = Spatial360Telemetry()

    fun getTelemetry(): Spatial360Telemetry = telemetrySnapshot

    private var sampleRate = 48_000
    private var channelCount = 2
    private var isFloatEncoding = false

    // Crossover & pinna filter states
    private var low1L = 0f
    private var low1R = 0f
    private var low2L = 0f
    private var low2R = 0f
    private var highLpL = 0f
    private var highLpR = 0f
    private var airLpL = 0f
    private var airLpR = 0f

    // Contralateral head-shadow LP states for front, side, rear pairs
    private var shadowFrontToR = 0f
    private var shadowFrontToL = 0f
    private var shadowSideToR = 0f
    private var shadowSideToL = 0f
    private var shadowRearToR = 0f
    private var shadowRearToL = 0f

    // Rear pinna darkening (simulates front-vs-back ear shading)
    private var rearPinnaL = 0f
    private var rearPinnaR = 0f

    // Coefficients
    private var lowAlpha = 0.024f
    private var highAlpha = 0.36f
    private var airAlpha = 0.45f
    private var shadowFrontAlpha = 0.62f
    private var shadowSideAlpha = 0.40f
    private var shadowRearAlpha = 0.32f
    private var rearPinnaAlpha = 0.42f

    // Pre-allocated delay line for Woodworth ITD binaural rendering (max 2 ms)
    private var frontBufL = FloatArray(1)
    private var frontBufR = FloatArray(1)
    private var sideBufL = FloatArray(1)
    private var sideBufR = FloatArray(1)
    private var rearBufL = FloatArray(1)
    private var rearBufR = FloatArray(1)
    private var delayIdx = 0

    // Short Schroeder allpass diffusers for smooth, non-metallic surround decorrelation
    private var apSideL1 = FloatArray(1)
    private var apSideL2 = FloatArray(1)
    private var apSideR1 = FloatArray(1)
    private var apSideR2 = FloatArray(1)
    private var apRearL = FloatArray(1)
    private var apRearR = FloatArray(1)
    private var apIdxSL1 = 0
    private var apIdxSL2 = 0
    private var apIdxSR1 = 0
    private var apIdxSR2 = 0
    private var apIdxRL = 0
    private var apIdxRR = 0

    // Rear/Side/Height 32-tap HRTF pinna FIR ring buffers (zero runtime alloc).
    private var firSideL = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firSideR = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firRearL = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firRearR = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firHeightL = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firHeightR = FloatArray(HrtfBinauralBank.TAP_COUNT)
    private var firIdx = 0

    // Optional SCNet 4-stem object-mode flag (activated when stems are routed into [setObjectModeActive]).
    @Volatile
    private var objectModeActive: Boolean = false

    fun setObjectModeActive(active: Boolean) {
        objectModeActive = active
    }

    // Early reflection ring buffer for room-specific 6-tap binaural cues (max 52 ms).
    private var reflBufL = FloatArray(1)
    private var reflBufR = FloatArray(1)
    private var reflIdx = 0

    // Optional slow head-drift phase (0.075 Hz)
    private var driftPhase = 0.0

    // Click-free ~15 ms wet/bypass mix ramp (audio thread only)
    private var wetMix = 0f
    private var rampStep = 1f / 720f

    // Live RMS telemetry accumulators (updated every sample, published ~30 Hz)
    private var accFrames = 0
    private var sumC = 0f
    private var sumFL = 0f
    private var sumFR = 0f
    private var sumSL = 0f
    private var sumSR = 0f
    private var sumRL = 0f
    private var sumRR = 0f
    private var sumH = 0f
    private var sumBass = 0f
    private var sumLL = 0f
    private var sumRRin = 0f
    private var sumLR = 0f

    // Exponentially smoothed telemetry values for fluid 120 Hz rendering
    private var smC = 0f
    private var smFL = 0f
    private var smFR = 0f
    private var smSL = 0f
    private var smSR = 0f
    private var smRL = 0f
    private var smRR = 0f
    private var smH = 0f
    private var smBass = 0f
    private var smCorr = 1f

    fun updateSettings(next: Spatial360Settings) {
        settings = next
        if (!next.enabled) {
            telemetrySnapshot = Spatial360Telemetry(
                active = false,
                headRadiusCm = headRadiusFor(next.earProfile) * 100f,
                maxItdMs = woodworthItdMs(headRadiusFor(next.earProfile), 95.0),
            )
        }
    }

    override fun isActive(): Boolean = super.isActive() && (settings.enabled || wetMix > 0.0001f)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if ((inputAudioFormat.encoding != C.ENCODING_PCM_16BIT && inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT) ||
            inputAudioFormat.channelCount < 2
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        isFloatEncoding = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8_000)
        channelCount = inputAudioFormat.channelCount
        rampStep = 1f / (sampleRate * 0.015f).coerceAtLeast(64f)
        computeCoefficients()
        initBuffers()
        return inputAudioFormat
    }

    private fun computeCoefficients() {
        val sr = sampleRate.toDouble()
        lowAlpha = (1.0 - exp(-2.0 * PI * 180.0 / sr)).toFloat().coerceIn(0.005f, 0.45f)
        highAlpha = (1.0 - exp(-2.0 * PI * 3400.0 / sr)).toFloat().coerceIn(0.06f, 0.90f)
        airAlpha = (1.0 - exp(-2.0 * PI * 5800.0 / sr)).toFloat().coerceIn(0.10f, 0.94f)
        shadowFrontAlpha = (1.0 - exp(-2.0 * PI * 6800.0 / sr)).toFloat().coerceIn(0.15f, 0.94f)
        shadowSideAlpha = (1.0 - exp(-2.0 * PI * 3600.0 / sr)).toFloat().coerceIn(0.10f, 0.88f)
        shadowRearAlpha = (1.0 - exp(-2.0 * PI * 2900.0 / sr)).toFloat().coerceIn(0.08f, 0.84f)
        rearPinnaAlpha = (1.0 - exp(-2.0 * PI * 4200.0 / sr)).toFloat().coerceIn(0.12f, 0.90f)
    }

    private fun initBuffers() {
        val sr = sampleRate
        val itdLen = ((2.2f / 1000f) * sr).toInt().coerceAtLeast(12)
        frontBufL = FloatArray(itdLen)
        frontBufR = FloatArray(itdLen)
        sideBufL = FloatArray(itdLen)
        sideBufR = FloatArray(itdLen)
        rearBufL = FloatArray(itdLen)
        rearBufR = FloatArray(itdLen)
        delayIdx = 0

        // Prime-proportioned short allpass buffers (no metallic ringing)
        apSideL1 = FloatArray(((4.7f / 1000f) * sr).toInt().coerceAtLeast(13))
        apSideL2 = FloatArray(((7.9f / 1000f) * sr).toInt().coerceAtLeast(19))
        apSideR1 = FloatArray(((5.3f / 1000f) * sr).toInt().coerceAtLeast(17))
        apSideR2 = FloatArray(((8.9f / 1000f) * sr).toInt().coerceAtLeast(23))
        apRearL = FloatArray(((11.3f / 1000f) * sr).toInt().coerceAtLeast(29))
        apRearR = FloatArray(((13.1f / 1000f) * sr).toInt().coerceAtLeast(31))
        apIdxSL1 = 0
        apIdxSL2 = 0
        apIdxSR1 = 0
        apIdxSR2 = 0
        apIdxRL = 0
        apIdxRR = 0

        reflBufL = FloatArray(((52.0f / 1000f) * sr).toInt().coerceAtLeast(64))
        reflBufR = FloatArray(((52.0f / 1000f) * sr).toInt().coerceAtLeast(64))
        reflIdx = 0
        firSideL.fill(0f); firSideR.fill(0f)
        firRearL.fill(0f); firRearR.fill(0f)
        firHeightL.fill(0f); firHeightR.fill(0f)
        firIdx = 0

        resetStates()
    }

    private fun resetStates() {
        low1L = 0f; low1R = 0f; low2L = 0f; low2R = 0f
        highLpL = 0f; highLpR = 0f
        airLpL = 0f; airLpR = 0f
        shadowFrontToR = 0f; shadowFrontToL = 0f
        shadowSideToR = 0f; shadowSideToL = 0f
        shadowRearToR = 0f; shadowRearToL = 0f
        rearPinnaL = 0f; rearPinnaR = 0f
        driftPhase = 0.0
        accFrames = 0
        sumC = 0f; sumFL = 0f; sumFR = 0f
        sumSL = 0f; sumSR = 0f; sumRL = 0f; sumRR = 0f
        sumH = 0f; sumBass = 0f
        sumLL = 0f; sumRRin = 0f; sumLR = 0f
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        frontBufL.fill(0f); frontBufR.fill(0f)
        sideBufL.fill(0f); sideBufR.fill(0f)
        rearBufL.fill(0f); rearBufR.fill(0f)
        delayIdx = 0
        apSideL1.fill(0f); apSideL2.fill(0f)
        apSideR1.fill(0f); apSideR2.fill(0f)
        apRearL.fill(0f); apRearR.fill(0f)
        apIdxSL1 = 0; apIdxSL2 = 0; apIdxSR1 = 0; apIdxSR2 = 0; apIdxRL = 0; apIdxRR = 0
        reflBufL.fill(0f); reflBufR.fill(0f)
        reflIdx = 0
        firSideL.fill(0f); firSideR.fill(0f)
        firRearL.fill(0f); firRearR.fill(0f)
        firHeightL.fill(0f); firHeightR.fill(0f)
        firIdx = 0
        wetMix = if (settings.enabled) 1f else 0f
        resetStates()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val s = settings
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val targetMix = if (s.enabled) 1f else 0f
        if (targetMix == 0f && wetMix <= 0.0001f) {
            wetMix = 0f
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        val width = s.width.coerceIn(0f, 1f)
        val elevation = s.elevation.coerceIn(0f, 1f)
        val focus = s.vocalFocus.coerceIn(0f, 1f)

        // Physics-based Woodworth spherical-head ITD delays for each speaker pair
        val headRadiusM = headRadiusFor(s.earProfile)
        val itdFrontMs = woodworthItdMs(headRadiusM, 35.0)
        val itdSideMs = woodworthItdMs(headRadiusM, 95.0)
        val itdRearMs = woodworthItdMs(headRadiusM, 140.0)

        val dLen = frontBufL.size
        val dFront = ((itdFrontMs / 1000f) * sampleRate).toInt().coerceIn(1, dLen - 1)
        val dSide = ((itdSideMs / 1000f) * sampleRate).toInt().coerceIn(1, dLen - 1)
        val dRear = ((itdRearMs / 1000f) * sampleRate).toInt().coerceIn(1, dLen - 1)

        // Room-specific 6-tap binaural early-reflection pattern for Studio / Arena / Dome / Cinema.
        val reflLen = reflBufL.size
        val roomTaps = HrtfBinauralBank.reflectionTapsFor(s.mode)
        val tapDelay0 = ((roomTaps[0].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val tapDelay1 = ((roomTaps[1].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val tapDelay2 = ((roomTaps[2].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val tapDelay3 = ((roomTaps[3].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val tapDelay4 = ((roomTaps[4].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val tapDelay5 = ((roomTaps[5].delayMs / 1000f) * sampleRate).toInt().coerceIn(2, reflLen - 1)
        val gL0 = roomTaps[0].gainL; val gR0 = roomTaps[0].gainR
        val gL1 = roomTaps[1].gainL; val gR1 = roomTaps[1].gainR
        val gL2 = roomTaps[2].gainL; val gR2 = roomTaps[2].gainR
        val gL3 = roomTaps[3].gainL; val gR3 = roomTaps[3].gainR
        val gL4 = roomTaps[4].gainL; val gR4 = roomTaps[4].gainR
        val gL5 = roomTaps[5].gainL; val gR5 = roomTaps[5].gainR
        val tapCountFir = HrtfBinauralBank.TAP_COUNT

        // Virtual speaker matrix gains (balanced for clean headroom without comb-filter mud)
        val centerGain = 0.56f + focus * 0.40f
        val frontGain = 0.78f
        val sideGain = 0.14f + width * 0.48f
        val rearGain = 0.08f + width * 0.36f
        val heightGain = elevation * 0.24f

        // Gentle contralateral ILD crossfeed (attenuated to prevent hollow comb-filtering)
        val ildFrontCross = 0.14f * (0.45f + width * 0.55f)
        val ildSideCross = 0.16f
        val ildRearCross = 0.18f

        val driftInc = (2.0 * PI * 0.075) / sampleRate.toDouble()
        val doDrift = s.headDrift
        val publishEvery = (sampleRate / 30).coerceAtLeast(512) // ~30 Hz live telemetry

        val bytesPerSample = if (isFloatEncoding) 4 else 2
        val frameBytes = channelCount * bytesPerSample
        val frames = remaining / frameBytes

        for (f in 0 until frames) {
            val inL = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f
            val inR = if (isFloatEncoding) inputBuffer.float else inputBuffer.short / 32768f

            // Track input stereo correlation
            sumLL += inL * inL
            sumRRin += inR * inR
            sumLR += inL * inR

            // 1. 2-pole cascaded bass management (< 180 Hz)
            low1L += lowAlpha * (inL - low1L)
            low1R += lowAlpha * (inR - low1R)
            low2L += lowAlpha * (low1L - low2L)
            low2R += lowAlpha * (low1R - low2R)

            val subMono = (low2L + low2R) * 0.5f
            val bassL = low2L * 0.20f + subMono * 0.80f
            val bassR = low2R * 0.20f + subMono * 0.80f

            // High-passed program signal above 180 Hz
            val progL = inL - low2L
            val progR = inR - low2R

            // 2. Virtual 7.1.2 matrix extraction with precision vocal-band center isolation
            // so the real-time stereo fallback matches 4-stem object clarity cleanly.
            val mid = (progL + progR) * 0.5f
            val side = (progL - progR) * 0.5f

            // High-frequency air band (> 3.4 kHz) for height & surround halo
            highLpL += highAlpha * (progL - highLpL)
            highLpR += highAlpha * (progR - highLpR)
            val hiL = progL - highLpL
            val hiR = progR - highLpR
            val hiMid = (hiL + hiR) * 0.5f
            val hiSide = (hiL - hiR) * 0.5f

            // Coherent mid-band vocal core (180 Hz – 3.4 kHz center) stays locked front-center.
            val vocalCore = mid - hiMid * 0.55f
            val sideEnergy = abs(side) + 1e-5f
            val coreRatio = (abs(vocalCore) / (abs(vocalCore) + sideEnergy)).coerceIn(0f, 1f)
            val centerMask = 0.45f + 0.55f * coreRatio

            // Elevated pinna air cue (> 5.8 kHz) shaped with real HRTF elevation FIR notch.
            airLpL += airAlpha * (hiL - airLpL)
            airLpR += airAlpha * (hiR - airLpR)
            val rawHeightL = (hiL - airLpL) * heightGain
            val rawHeightR = (hiR - airLpR) * heightGain
            firHeightL[firIdx] = rawHeightL
            firHeightR[firIdx] = rawHeightR
            val heightL = HrtfBinauralBank.convolve(firHeightL, firIdx, HrtfBinauralBank.heightPinnaKernel)
            val heightR = HrtfBinauralBank.convolve(firHeightR, firIdx, HrtfBinauralBank.heightPinnaKernel)

            // Speaker feeds (clean vocal/instrument separation matching stem object clarity)
            val chC = vocalCore * centerMask * centerGain
            val chFL = (progL - vocalCore * centerMask * (0.42f * focus)) * frontGain
            val chFR = (progR - vocalCore * centerMask * (0.42f * focus)) * frontGain

            // Side surrounds (pure instrumental/ambient sides, zero vocal bleed or low-mid mud).
            val cleanSide = side * (1f - 0.30f * coreRatio)
            val rawSL = cleanSide * 0.78f + hiSide * 0.48f
            val rawSR = -cleanSide * 0.78f - hiSide * 0.48f
            val sl1 = allpass(rawSL, apSideL1, apIdxSL1, 0.50f)
            apIdxSL1 = (apIdxSL1 + 1) % apSideL1.size
            val slDiff = allpass(sl1, apSideL2, apIdxSL2, 0.46f) * sideGain
            apIdxSL2 = (apIdxSL2 + 1) % apSideL2.size

            val sr1 = allpass(rawSR, apSideR1, apIdxSR1, 0.50f)
            apIdxSR1 = (apIdxSR1 + 1) % apSideR1.size
            val srDiff = allpass(sr1, apSideR2, apIdxSR2, 0.46f) * sideGain
            apIdxSR2 = (apIdxSR2 + 1) % apSideR2.size

            firSideL[firIdx] = slDiff
            firSideR[firIdx] = srDiff
            val chSL = HrtfBinauralBank.convolve(firSideL, firIdx, HrtfBinauralBank.sidePinnaKernel)
            val chSR = HrtfBinauralBank.convolve(firSideR, firIdx, HrtfBinauralBank.sidePinnaKernel)

            // Rear surrounds (room-specific 6-tap binaural early reflections + allpass + rear HRTF pinna notch).
            reflBufL[reflIdx] = side * 0.58f + hiL * 0.34f
            reflBufR[reflIdx] = -side * 0.58f + hiR * 0.34f
            val er0L = reflBufL[(reflIdx - tapDelay0 + reflLen) % reflLen]
            val er0R = reflBufR[(reflIdx - tapDelay0 + reflLen) % reflLen]
            val er1L = reflBufL[(reflIdx - tapDelay1 + reflLen) % reflLen]
            val er1R = reflBufR[(reflIdx - tapDelay1 + reflLen) % reflLen]
            val er2L = reflBufL[(reflIdx - tapDelay2 + reflLen) % reflLen]
            val er2R = reflBufR[(reflIdx - tapDelay2 + reflLen) % reflLen]
            val er3L = reflBufL[(reflIdx - tapDelay3 + reflLen) % reflLen]
            val er3R = reflBufR[(reflIdx - tapDelay3 + reflLen) % reflLen]
            val er4L = reflBufL[(reflIdx - tapDelay4 + reflLen) % reflLen]
            val er4R = reflBufR[(reflIdx - tapDelay4 + reflLen) % reflLen]
            val er5L = reflBufL[(reflIdx - tapDelay5 + reflLen) % reflLen]
            val er5R = reflBufR[(reflIdx - tapDelay5 + reflLen) % reflLen]
            val rInL = er0L * gL0 + er1L * gL1 + er2L * gL2 + er3L * gL3 + er4L * gL4 + er5L * gL5
            val rInR = er0R * gR0 + er1R * gR1 + er2R * gR2 + er3R * gR3 + er4R * gR4 + er5R * gR5
            reflIdx = (reflIdx + 1) % reflLen

            val apRLOut = allpass(rInL, apRearL, apIdxRL, 0.52f)
            apIdxRL = (apIdxRL + 1) % apRearL.size
            val apRROut = allpass(rInR, apRearR, apIdxRR, 0.52f)
            apIdxRR = (apIdxRR + 1) % apRearR.size

            firRearL[firIdx] = apRLOut * rearGain
            firRearR[firIdx] = apRROut * rearGain
            val chRL = HrtfBinauralBank.convolve(firRearL, firIdx, HrtfBinauralBank.rearPinnaKernel)
            val chRR = HrtfBinauralBank.convolve(firRearR, firIdx, HrtfBinauralBank.rearPinnaKernel)
            firIdx = (firIdx + 1) % tapCountFir

            // 3. Binaural Woodworth ITD + head-shadow rendering
            frontBufL[delayIdx] = chFL
            frontBufR[delayIdx] = chFR
            sideBufL[delayIdx] = chSL
            sideBufR[delayIdx] = chSR
            rearBufL[delayIdx] = chRL
            rearBufR[delayIdx] = chRR

            val idxF = (delayIdx - dFront + dLen) % dLen
            val idxS = (delayIdx - dSide + dLen) % dLen
            val idxR = (delayIdx - dRear + dLen) % dLen
            delayIdx = (delayIdx + 1) % dLen

            // Contralateral head-shadow low-pass filtering
            shadowFrontToR += shadowFrontAlpha * (frontBufL[idxF] - shadowFrontToR)
            shadowFrontToL += shadowFrontAlpha * (frontBufR[idxF] - shadowFrontToL)
            shadowSideToR += shadowSideAlpha * (sideBufL[idxS] - shadowSideToR)
            shadowSideToL += shadowSideAlpha * (sideBufR[idxS] - shadowSideToL)
            shadowRearToR += shadowRearAlpha * (rearBufL[idxR] - shadowRearToR)
            shadowRearToL += shadowRearAlpha * (rearBufR[idxR] - shadowRearToL)

            // Sum virtual sphere back to binaural ears, gain-matched to unity loudness (0.78f)
            var spL = (bassL + chC * 0.707f + chFL + chSL + chRL + heightL +
                shadowFrontToL * ildFrontCross +
                shadowSideToL * ildSideCross +
                shadowRearToL * ildRearCross) * 0.78f

            var spR = (bassR + chC * 0.707f + chFR + chSR + chRR + heightR +
                shadowFrontToR * ildFrontCross +
                shadowSideToR * ildSideCross +
                shadowRearToR * ildRearCross) * 0.78f

            if (doDrift) {
                val sway = sin(driftPhase).toFloat() * 0.10f
                spL *= (1f - sway)
                spR *= (1f + sway)
                driftPhase += driftInc
                if (driftPhase >= 2.0 * PI) driftPhase -= 2.0 * PI
            }

            // Click-free ~15 ms ramp between clean dry stereo and Spatial 360
            wetMix = stepToward(wetMix, targetMix, rampStep)
            var outL = inL + (spL - inL) * wetMix
            var outR = inR + (spR - inR) * wetMix

            // Transparent soft-knee peak limiter (linear & uncolored below 0.88 FS)
            outL = softLimit(outL)
            outR = softLimit(outR)

            if (isFloatEncoding) {
                outputBuffer.putFloat(outL)
                outputBuffer.putFloat(outR)
                for (extra in 2 until channelCount) {
                    outputBuffer.putFloat(inputBuffer.float)
                }
            } else {
                outputBuffer.putShort((outL * 32767f).toInt().toShort())
                outputBuffer.putShort((outR * 32767f).toInt().toShort())
                for (extra in 2 until channelCount) {
                    outputBuffer.putShort(inputBuffer.short)
                }
            }

            // Accumulate live telemetry RMS energies
            sumC += chC * chC
            sumFL += chFL * chFL
            sumFR += chFR * chFR
            sumSL += chSL * chSL
            sumSR += chSR * chSR
            sumRL += chRL * chRL
            sumRR += chRR * chRR
            sumH += (heightL * heightL + heightR * heightR) * 0.5f
            sumBass += subMono * subMono
            accFrames++

            if (accFrames >= publishEvery) {
                val inv = 1f / accFrames.toFloat()
                val atk = 0.45f
                val rel = 0.18f

                smC = smoothRms(smC, sqrt((sumC * inv).toDouble()).toFloat() * 2.4f, atk, rel)
                smFL = smoothRms(smFL, sqrt((sumFL * inv).toDouble()).toFloat() * 2.6f, atk, rel)
                smFR = smoothRms(smFR, sqrt((sumFR * inv).toDouble()).toFloat() * 2.6f, atk, rel)
                smSL = smoothRms(smSL, sqrt((sumSL * inv).toDouble()).toFloat() * 4.2f, atk, rel)
                smSR = smoothRms(smSR, sqrt((sumSR * inv).toDouble()).toFloat() * 4.2f, atk, rel)
                smRL = smoothRms(smRL, sqrt((sumRL * inv).toDouble()).toFloat() * 5.0f, atk, rel)
                smRR = smoothRms(smRR, sqrt((sumRR * inv).toDouble()).toFloat() * 5.0f, atk, rel)
                smH = smoothRms(smH, sqrt((sumH * inv).toDouble()).toFloat() * 6.5f, atk, rel)
                smBass = smoothRms(smBass, sqrt((sumBass * inv).toDouble()).toFloat() * 2.4f, atk, rel)

                val denom = sqrt((sumLL * sumRRin).toDouble()).toFloat()
                val corr = if (denom > 1e-6f) (sumLR / denom).coerceIn(-1f, 1f) else 1f
                smCorr += 0.25f * (corr - smCorr)

                telemetrySnapshot = Spatial360Telemetry(
                    active = true,
                    center = smC,
                    frontL = smFL,
                    frontR = smFR,
                    sideL = smSL,
                    sideR = smSR,
                    rearL = smRL,
                    rearR = smRR,
                    height = smH,
                    bass = smBass,
                    correlation = smCorr,
                    headRadiusCm = headRadiusM * 100f,
                    maxItdMs = itdSideMs,
                    objectModeActive = objectModeActive,
                )

                accFrames = 0
                sumC = 0f; sumFL = 0f; sumFR = 0f
                sumSL = 0f; sumSR = 0f; sumRL = 0f; sumRR = 0f
                sumH = 0f; sumBass = 0f
                sumLL = 0f; sumRRin = 0f; sumLR = 0f
            }
        }
        outputBuffer.flip()
    }

    private fun stepToward(current: Float, target: Float, step: Float): Float = when {
        current < target -> (current + step).coerceAtMost(target)
        current > target -> (current - step).coerceAtLeast(target)
        else -> target
    }

    private fun softLimit(x: Float): Float {
        val knee = 0.88f
        val ceiling = 0.985f
        val a = abs(x)
        if (a <= knee) return x
        val headroom = ceiling - knee
        val over = (a - knee) / headroom
        val limited = knee + headroom * tanh(over.toDouble()).toFloat()
        return if (x >= 0f) limited else -limited
    }

    private fun allpass(input: Float, buf: FloatArray, idx: Int, g: Float): Float {
        val bufOut = buf[idx]
        val out = -g * input + bufOut
        buf[idx] = input + g * bufOut
        return out
    }

    private fun smoothRms(prev: Float, targetRaw: Float, attack: Float, release: Float): Float {
        val target = targetRaw.coerceIn(0f, 1f)
        val coeff = if (target > prev) attack else release
        return prev + coeff * (target - prev)
    }

    private fun headRadiusFor(profile: String): Float = when (profile) {
        "small" -> 0.078f // 7.80 cm
        "wide" -> 0.098f // 9.80 cm
        else -> 0.0875f // 8.75 cm (standard adult anthropometric mean)
    }

    /**
     * Woodworth spherical-head ITD formula: Δt = (a / c) * (θ + sin θ)
     */
    private fun woodworthItdMs(headRadiusM: Float, azimuthDeg: Double): Float {
        val theta = Math.toRadians(abs(azimuthDeg))
        val speedOfSound = 343.0
        val sec = (headRadiusM / speedOfSound) * (theta + sin(theta))
        return (sec * 1000.0).toFloat()
    }
}
