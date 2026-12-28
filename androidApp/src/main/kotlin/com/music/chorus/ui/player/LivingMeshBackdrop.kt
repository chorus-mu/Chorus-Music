package pushkar.chorus.music.ui.player

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import android.util.LruCache
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.core.graphics.ColorUtils
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import pushkar.chorus.music.playback.audio.VocalEnergyMonitor
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val LIVING_SRC_PX = 120
private const val LIVING_GRID = 6
private const val LIVING_TEX = 64
private const val LIVING_BLUR_PASSES = 4
private const val LIVING_BLUR_RADIUS = 2
private const val LIVING_SAMPLE_MAX = 128
private const val LIVING_FADE_MS = 900
private const val LIVING_LIVE_FADE_MS = 360
private const val LIVING_TICK_FULL_MS = 16L
private const val LIVING_TICK_BALANCED_MS = 33L
private const val LIVING_PERIOD_SEC = 18f
private const val LIVING_ORBIT_AMP = 0.24f
private const val LIVING_FALLOFF_STOPS = 16
private const val LIVING_POCKET_A_ALPHA = 0.58f
private const val LIVING_POCKET_B_ALPHA = 0.48f
private const val LIVING_POCKET_C_ALPHA = 0.38f
private const val LIVING_DEFAULT_VIBRANCE = 1.12f
private const val LIVING_FLOOR = 0.045f
private const val LIVING_ATTEMPTS = 4
private const val LIVING_RETRY_DELAY_MS = 1_500L
private const val GOLDEN_RATIO = 1.618034f
private const val SQRT_2 = 1.4142135f
private const val TWO_PI = (PI * 2.0).toFloat()

/**
 * Full-bleed edge-to-edge 5-stem fluid mesh shader (API 33+):
 * - ZERO center droplet, ZERO circular beat ring, ZERO metaball dots.
 * - Full-frequency Bass (<250 Hz), Drums/Beats, Instruments/Mids (300-900 Hz),
 *   and High/Air (>4 kHz) ALL run at full dynamic range across all 4 corners.
 * - Vocals are strictly excluded (uVocal ignored) per live-wallpaper design.
 * - Soft Reinhard tone rolloff eliminates harsh additive clipping / eyesore flashes.
 * - Pure fast trig/polynomials (zero exp/pow/hash21), zero bitmaps,
 *   zero pixelation, zero boxes, IGN anti-banding dither (±0.5/255).
 */
private const val LIVING_MESH_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uBass;
uniform float uMid;
uniform float uVocal;
uniform float uHigh;
uniform float uEnergy;
uniform float uBeat;
uniform float uBeatPhase;
layout(color) uniform half4 uBase;
layout(color) uniform half4 uColorA;
layout(color) uniform half4 uColorB;
layout(color) uniform half4 uColorC;
uniform float2 uAnchorA;
uniform float2 uAnchorB;
uniform float2 uAnchorC;
uniform float3 uStrengths;

// Interleaved Gradient Noise (Jimenez 2014) for artifact-free 8-bit anti-banding.
float ign(float2 fragCoord) {
    return fract(52.9829189 * fract(dot(fragCoord, float2(0.06711056, 0.00583715))));
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0, 1.0));
    float2 uv = fragCoord / res;
    float t = uTime;

    // Song-unique phase offsets so every track breathes with a distinct geometry.
    float pA = uAnchorA.x * 6.2831 + uAnchorA.y * 3.1415;
    float pB = uAnchorB.x * 6.2831 + uAnchorB.y * 3.1415;
    float pC = uAnchorC.x * 6.2831 + uAnchorC.y * 3.1415;

    // Smooth corner/edge weights so full-frequency stems reach all 4 corners cleanly.
    float bottomWeight = smoothstep(0.05, 1.0, uv.y);
    float topWeight = smoothstep(0.95, 0.0, uv.y);
    float sideEdge = smoothstep(0.08, 0.50, abs(uv.x - 0.5));
    float cornerField = smoothstep(0.18, 0.78, length(uv - float2(0.5, 0.5)));

    // 1. FULL BASS (<250 Hz): deep full-strength rolling swell from bottom edges & corners.
    float bassWave = sin(uv.x * 1.9 + t * 0.62 + pA) * 0.5 + 0.5;
    float bassShear = sin(uv.x * 1.7 - t * 0.55 + pA) * (0.24 * uBass) * (0.40 + 0.60 * bottomWeight);
    float bassSwell = (0.40 + 0.60 * bassWave) * (0.45 * bottomWeight + 0.55 * cornerField) * uBass;

    // 2. FULL BEATS / DRUMS: smooth whole-canvas rhythmic expansion & soft swell (no harsh laser bar).
    float beatBreath = uBeat * (0.65 + 0.35 * sin(uBeatPhase * 3.14159));
    float beatSpread = 0.18 * beatBreath;

    // 3. FULL INSTRUMENTS / MIDS (300-900 Hz): liquid broad silk folds across the full screen.
    float2 p = float2(uv.x + bassShear, uv.y);
    float midAmp = 0.24 + uMid * 0.34 + uEnergy * 0.20 + beatSpread;
    float2 w1 = float2(
        sin(p.y * 1.85 + t * 0.44 + pA) + 0.55 * cos(p.x * 1.65 - t * 0.38 + pB),
        cos(p.x * 1.75 - t * 0.42 + pB) + 0.55 * sin(p.y * 1.70 + t * 0.35 + pC)
    );
    float2 q = p + w1 * midAmp;

    // 4. FULL HIGH / AIR (>4 kHz): smooth silky shimmer across the whole field (no busy 6.8x buzz).
    float highFlow = sin(q.x * 2.3 + q.y * 2.1 + t * 0.92 + pC) * (uHigh * 0.14);
    float2 w2 = float2(
        sin(q.y * 2.1 - t * 0.36 + w1.x * 0.72 + highFlow),
        cos(q.x * 1.95 + t * 0.40 + w1.y * 0.72 - highFlow)
    );
    float2 f = q + w2 * (0.20 + uEnergy * 0.16 + uHigh * 0.10);

    // Broad velvet color lobes (vocals strictly excluded).
    float rawA = 0.5 + 0.5 * sin(f.x * 1.75 + f.y * 1.35 + t * 0.30 + pA);
    float rawB = 0.5 + 0.5 * cos(f.x * 1.50 - f.y * 1.85 - t * 0.27 + pB);
    float rawC = 0.5 + 0.5 * sin(f.x * 1.60 - f.y * 1.55 + t * 0.33 + pC);
    float wA = smoothstep(0.16, 0.88, rawA);
    float wB = smoothstep(0.20, 0.88, rawB);
    float wC = smoothstep(0.22, 0.90, rawC);

    float sA = max(uStrengths.x, 0.35);
    float sB = max(uStrengths.y, 0.35);
    float sC = max(uStrengths.z, 0.35);

    // Full-range non-vocal color mixing without neon clipping.
    half3 col = uBase.rgb * half(0.56 + uEnergy * 0.12 + beatBreath * 0.10);
    col = mix(col, uColorA.rgb, half(clamp(wA * sA * (0.68 + bassSwell * 0.42 + beatBreath * 0.22), 0.0, 0.92)));
    col = mix(col, uColorB.rgb, half(clamp(wB * sB * (0.64 + uMid * 0.34 + sideEdge * 0.16), 0.0, 0.90)));
    col = mix(col, uColorC.rgb, half(clamp(wC * sC * (0.58 + uHigh * 0.30 + topWeight * 0.18), 0.0, 0.86)));

    // Gentle full-frequency energy lift (Reinhard soft rolloff prevents any harsh white/neon eyesore).
    float lift = 1.0 + bassSwell * 0.26 + beatBreath * 0.24 + uMid * 0.10 + uHigh * (0.4 + 0.6 * w2.x) * 0.14;
    col *= half(lift);
    col = col / (half3(1.0) + col * half(0.32));
    col *= half(1.22);

    // Subtle vertical depth vignette for effortless readability behind lyrics & controls.
    float scrim = mix(0.03, 0.22, smoothstep(0.0, 1.0, uv.y));
    col *= half(1.0 - scrim);

    // IGN anti-banding dither (±0.5/255).
    float dither = (ign(fragCoord) - 0.5) * (1.0 / 255.0);
    col = clamp(col + half3(dither), half3(0.0), half3(1.0));
    return half4(col, 1.0);
}
"""

/**
 * One dynamic chromatic accent region derived directly from the playing media's own grid.
 * [strength] is 0f for pure monochrome/grayscale covers so zero fake colour is ever invented.
 */
@Immutable
data class LivingMeshPocket(
    val color: Color,
    val anchorX: Float,
    val anchorY: Float,
    val strength: Float,
)

/**
 * Immutable ambient field derived 100% from album art, live canvas frame, or video frame.
 */
@Immutable
data class LivingMeshData(
    val baseField: ImageBitmap,
    val pocketA: LivingMeshPocket,
    val pocketB: LivingMeshPocket,
    val pocketC: LivingMeshPocket = pocketB,
    val baseColor: Color = pocketA.color,
)

private val livingMeshCache = LruCache<String, LivingMeshData>(64)

fun cachedLivingMesh(
    artworkUrl: String?,
    vibranceMultiplier: Float = 1.0f,
): LivingMeshData? {
    if (artworkUrl.isNullOrBlank()) return null
    val vibrance = (LIVING_DEFAULT_VIBRANCE * vibranceMultiplier).coerceIn(0.5f, 1.8f)
    return livingMeshCache.get("$artworkUrl|$vibrance")
}

@Composable
fun rememberLivingMesh(
    artworkUrl: String?,
    liveFrame: ImageBitmap? = null,
    vibranceMultiplier: Float = 1.0f,
): LivingMeshData? {
    val context = LocalContext.current
    val vibrance = (LIVING_DEFAULT_VIBRANCE * vibranceMultiplier).coerceIn(0.5f, 1.8f)
    val cacheKey = remember(artworkUrl, vibrance) {
        artworkUrl?.let { "$it|$vibrance" }
    }
    var meshData by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { livingMeshCache.get(it) })
    }

    LaunchedEffect(cacheKey, artworkUrl, vibrance) {
        if (cacheKey == null || artworkUrl.isNullOrBlank()) {
            meshData = null
            return@LaunchedEffect
        }
        livingMeshCache.get(cacheKey)?.let {
            meshData = it
            return@LaunchedEffect
        }
        var loaded: LivingMeshData? = null
        for (attempt in 0 until LIVING_ATTEMPTS) {
            loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .size(LIVING_SRC_PX, LIVING_SRC_PX)
                        .allowHardware(false)
                        .build()
                    val result = context.imageLoader.execute(request)
                    val raw = result.image?.toBitmap() ?: return@runCatching null
                    val soft = if (raw.config == Bitmap.Config.HARDWARE) {
                        raw.copy(Bitmap.Config.ARGB_8888, false)
                    } else {
                        raw
                    } ?: return@runCatching null
                    withContext(Dispatchers.Default) {
                        extractLivingMesh(soft, vibrance)
                    }
                }.getOrNull()
            }
            if (loaded != null) break
            if (attempt < LIVING_ATTEMPTS - 1) delay(LIVING_RETRY_DELAY_MS)
        }
        if (loaded != null) {
            livingMeshCache.put(cacheKey, loaded)
            meshData = loaded
        }
    }

    LaunchedEffect(liveFrame, vibrance) {
        val frame = liveFrame ?: return@LaunchedEffect
        val computed = withContext(Dispatchers.Default) {
            val bmp = runCatching { frame.asAndroidBitmap() }.getOrNull() ?: return@withContext null
            if (isBlackOrEmptyFrame(bmp)) null else extractLivingMesh(bmp, vibrance)
        }
        if (computed != null) {
            meshData = computed
        }
    }

    return meshData
}

/**
 * Renders the 100% album-driven Living Mesh backdrop:
 * - Upright 6x6 -> 64x64 C2-continuous quintic field blurred via 4 CLT box passes (sigma ~= 2.83)
 *   with TPDF dithering (+/-0.5/255) for zero boxes, zero pixelation, and zero banding.
 * - Up to 2 dynamic chromatic pockets taken from real salient cells in the media grid,
 *   drifting on non-repeating Golden-Ratio / sqrt(2) Lissajous orbits (~55s period, ~20 FPS tick).
 */
@Composable
fun LivingMeshBackdrop(
    data: LivingMeshData?,
    fadeDurationMs: Int = LIVING_FADE_MS,
    reduceMotion: Boolean = false,
    live: Boolean = false,
    alpha: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf(data) }
    var incoming by remember { mutableStateOf<LivingMeshData?>(null) }
    val fade = remember { Animatable(0f) }
    val effectiveFadeMs = if (live) LIVING_LIVE_FADE_MS else fadeDurationMs.coerceIn(240, 8_000)
    val following by rememberUpdatedState(live)

    val renderTier by pushkar.chorus.music.ui.utils.RenderQualityController.tier.collectAsState()
    val useShaderMesh = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        renderTier != pushkar.chorus.music.ui.utils.RenderQualityTier.THERMAL_SAFE
    val audioActive = !reduceMotion && renderTier != pushkar.chorus.music.ui.utils.RenderQualityTier.THERMAL_SAFE
    DisposableEffect(audioActive) {
        if (audioActive) VocalEnergyMonitor.acquire()
        onDispose {
            if (audioActive) VocalEnergyMonitor.release()
        }
    }
    val timeSec = remember { mutableFloatStateOf(0f) }
    val phaseRad = remember { mutableFloatStateOf(0f) }
    val smoothedBass = remember { mutableFloatStateOf(0f) }
    val smoothedMid = remember { mutableFloatStateOf(0f) }
    val smoothedEnergy = remember { mutableFloatStateOf(0f) }
    val smoothedVocal = remember { mutableFloatStateOf(0f) }
    val smoothedHigh = remember { mutableFloatStateOf(0f) }
    val beatPulse = remember { mutableFloatStateOf(0f) }
    val beatPhase = remember { mutableFloatStateOf(1f) }
    LaunchedEffect(reduceMotion, renderTier, useShaderMesh) {
        if (reduceMotion || renderTier == pushkar.chorus.music.ui.utils.RenderQualityTier.THERMAL_SAFE) {
            timeSec.floatValue = 0f
            phaseRad.floatValue = 0f
            smoothedBass.floatValue = 0f
            smoothedMid.floatValue = 0f
            smoothedEnergy.floatValue = 0f
            smoothedVocal.floatValue = 0f
            smoothedHigh.floatValue = 0f
            beatPulse.floatValue = 0f
            beatPhase.floatValue = 1f
            return@LaunchedEffect
        }
        if (useShaderMesh) {
            // Tick at ~36-40 fps (25ms) so slow organic flow stays silky while freeing
            // GPU fill-rate for 120Hz card, Lyrics & Queue click animations.
            var lastNanos = System.nanoTime()
            var lastBeatSeq = VocalEnergyMonitor.beatSequence
            while (isActive) {
                val nowNanos = withFrameNanos { it }
                val elapsedMs = (nowNanos - lastNanos) / 1_000_000L
                if (elapsedMs < 24L) continue
                val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.06f)
                lastNanos = nowNanos
                val live = VocalEnergyMonitor.isLive(nowNanos)
                val targetBass = if (live) VocalEnergyMonitor.bassEnergy.coerceIn(0f, 1f) else 0f
                val targetMid = if (live) VocalEnergyMonitor.midEnergy.coerceIn(0f, 1f) else 0f
                val targetEnergy = if (live) VocalEnergyMonitor.fullEnergy.coerceIn(0f, 1f) else 0f
                val targetHigh = if (live) VocalEnergyMonitor.highEnergy.coerceIn(0f, 1f) else 0f
                val bassRate = if (targetBass > smoothedBass.floatValue) 11f else 3.5f
                val midRate = if (targetMid > smoothedMid.floatValue) 8f else 2.8f
                val energyRate = if (targetEnergy > smoothedEnergy.floatValue) 9f else 3.0f
                val highRate = if (targetHigh > smoothedHigh.floatValue) 10f else 3.8f
                smoothedBass.floatValue += (targetBass - smoothedBass.floatValue) * (dt * bassRate).coerceIn(0f, 1f)
                smoothedMid.floatValue += (targetMid - smoothedMid.floatValue) * (dt * midRate).coerceIn(0f, 1f)
                smoothedEnergy.floatValue += (targetEnergy - smoothedEnergy.floatValue) * (dt * energyRate).coerceIn(0f, 1f)
                // Vocals intentionally excluded from Living Mesh reactivity.
                smoothedVocal.floatValue = 0f
                smoothedHigh.floatValue += (targetHigh - smoothedHigh.floatValue) * (dt * highRate).coerceIn(0f, 1f)
                // Trigger smooth whole-canvas breath whenever a new beat onset fires.
                val curSeq = VocalEnergyMonitor.beatSequence
                if (live && curSeq != lastBeatSeq) {
                    lastBeatSeq = curSeq
                    beatPulse.floatValue = VocalEnergyMonitor.beatStrength.coerceIn(0.45f, 1f)
                    beatPhase.floatValue = 0f
                } else {
                    beatPulse.floatValue = (beatPulse.floatValue - dt * 1.4f).coerceAtLeast(0f)
                    beatPhase.floatValue = (beatPhase.floatValue + dt * 1.4f).coerceAtMost(1f)
                }
                val flowSpeed = if (live) 0.58f + smoothedEnergy.floatValue * 0.72f + smoothedMid.floatValue * 0.34f else 0.36f
                timeSec.floatValue += dt * flowSpeed
            }
        } else {
            val tickMs = if (renderTier == pushkar.chorus.music.ui.utils.RenderQualityTier.FULL) {
                LIVING_TICK_FULL_MS
            } else {
                LIVING_TICK_BALANCED_MS
            }
            var lastMs = System.currentTimeMillis()
            while (isActive) {
                val nowMs = System.currentTimeMillis()
                val dt = ((nowMs - lastMs) / 1000f).coerceIn(0f, 0.1f)
                lastMs = nowMs
                val live = VocalEnergyMonitor.isLive()
                val targetBass = if (live) VocalEnergyMonitor.bassEnergy.coerceIn(0f, 1f) else 0f
                val targetEnergy = if (live) VocalEnergyMonitor.fullEnergy.coerceIn(0f, 1f) else 0f
                smoothedBass.floatValue += (targetBass - smoothedBass.floatValue) * 0.25f
                smoothedEnergy.floatValue += (targetEnergy - smoothedEnergy.floatValue) * 0.20f
                val flowSpeed = if (live) 0.6f + smoothedEnergy.floatValue * 1.2f else 0.35f
                phaseRad.floatValue += (dt * flowSpeed / LIVING_PERIOD_SEC) * TWO_PI
                delay(tickMs)
            }
        }
    }

    LaunchedEffect(data, reduceMotion, effectiveFadeMs) {
        val next = data
        val interrupted = incoming != null
        incoming?.let { pending ->
            val base = shown
            shown = if (base != null) blendLivingMesh(base, pending, fade.value) else pending
        }
        incoming = null
        fade.snapTo(0f)

        if (next == null || next === shown) return@LaunchedEffect
        if (shown == null || reduceMotion || effectiveFadeMs <= 0) {
            shown = next
            return@LaunchedEffect
        }
        incoming = next
        fade.animateTo(
            targetValue = 1f,
            animationSpec = if (interrupted || following) {
                tween(durationMillis = LIVING_LIVE_FADE_MS, easing = LinearEasing)
            } else {
                tween(durationMillis = effectiveFadeMs, easing = ArtworkMorphEasing)
            },
        )
        shown = next
        incoming = null
        fade.snapTo(0f)
    }

    if (useShaderMesh && (shown != null || incoming != null)) {
        LivingMeshShaderCanvas(
            shown = shown,
            incoming = incoming,
            fade = { fade.value },
            timeSeconds = { timeSec.floatValue },
            bass = { smoothedBass.floatValue },
            mid = { smoothedMid.floatValue },
            energy = { smoothedEnergy.floatValue },
            vocal = { smoothedVocal.floatValue },
            high = { smoothedHigh.floatValue },
            beat = { beatPulse.floatValue },
            beatPhase = { beatPhase.floatValue },
            alpha = alpha,
            modifier = modifier,
        )
        return
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() }
            .background(FallbackBackdropColor),
    ) {
        val w = size.width.roundToInt().coerceAtLeast(1)
        val h = size.height.roundToInt().coerceAtLeast(1)
        val f = fade.value.coerceIn(0f, 1f)
        val t = phaseRad.floatValue

        // Subtle whole-field drift/breathe (overscanned so edges never reveal gaps)
        val fieldScale = if (reduceMotion) 1f else 1.16f + 0.04f * sin(t * 0.7f)
        val fieldDriftX = if (reduceMotion) 0f else size.width * 0.045f * sin(t * 0.8f)
        val fieldDriftY = if (reduceMotion) 0f else size.height * 0.045f * cos(t * 0.6f)
        val fieldRotDeg = if (reduceMotion) 0f else 2.2f * sin(t * 0.5f)

        withTransform({
            translate(left = fieldDriftX, top = fieldDriftY)
            rotate(degrees = fieldRotDeg, pivot = center)
            scale(scaleX = fieldScale, scaleY = fieldScale, pivot = center)
        }) {
            shown?.let { base ->
                drawImage(
                    image = base.baseField,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(base.baseField.width, base.baseField.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(w, h),
                    alpha = 1f,
                    filterQuality = FilterQuality.High,
                )
            }
            incoming?.let { next ->
                if (f > 0.001f) {
                    drawImage(
                        image = next.baseField,
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(next.baseField.width, next.baseField.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(w, h),
                        alpha = f,
                        filterQuality = FilterQuality.High,
                    )
                }
            }
        }

        val activePocketA = lerpPocket(shown?.pocketA, incoming?.pocketA, f)
        val activePocketB = lerpPocket(shown?.pocketB, incoming?.pocketB, f)
        val activePocketC = lerpPocket(shown?.pocketC, incoming?.pocketC, f)
        val maxDim = size.maxDimension
        val bassPulse = smoothedBass.floatValue
        val breatheA = 1f + 0.14f * sin(t * 1.3f) + bassPulse * 0.20f
        val breatheB = 1f + 0.14f * cos(t * 1.1f) + bassPulse * 0.16f
        val breatheC = 1f + 0.12f * sin(t * 0.9f + 1.2f) + bassPulse * 0.12f

        if (activePocketA != null && activePocketA.strength > 0.02f) {
            val cx = (activePocketA.anchorX + LIVING_ORBIT_AMP * sin(t)).coerceIn(0.02f, 0.98f) * size.width
            val cy = (activePocketA.anchorY + LIVING_ORBIT_AMP * cos(t * GOLDEN_RATIO)).coerceIn(0.02f, 0.98f) * size.height
            val radius = maxDim * 0.66f * breatheA
            val peakAlpha = LIVING_POCKET_A_ALPHA * activePocketA.strength
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = Array(LIVING_FALLOFF_STOPS + 1) { i ->
                        val u = i / LIVING_FALLOFF_STOPS.toFloat()
                        u to activePocketA.color.copy(alpha = peakAlpha * (1f - quinticSmootherStep(u)))
                    },
                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
            )
        }

        if (activePocketB != null && activePocketB.strength > 0.02f) {
            val cx = (activePocketB.anchorX + LIVING_ORBIT_AMP * cos(t * SQRT_2)).coerceIn(0.02f, 0.98f) * size.width
            val cy = (activePocketB.anchorY + LIVING_ORBIT_AMP * sin(t)).coerceIn(0.02f, 0.98f) * size.height
            val radius = maxDim * 0.60f * breatheB
            val peakAlpha = LIVING_POCKET_B_ALPHA * activePocketB.strength
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = Array(LIVING_FALLOFF_STOPS + 1) { i ->
                        val u = i / LIVING_FALLOFF_STOPS.toFloat()
                        u to activePocketB.color.copy(alpha = peakAlpha * (1f - quinticSmootherStep(u)))
                    },
                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
            )
        }

        if (activePocketC != null && activePocketC.strength > 0.02f) {
            val cx = (activePocketC.anchorX + LIVING_ORBIT_AMP * 0.85f * sin(t * 0.75f + 2.1f)).coerceIn(0.02f, 0.98f) * size.width
            val cy = (activePocketC.anchorY + LIVING_ORBIT_AMP * 0.85f * cos(t * 0.62f + 0.9f)).coerceIn(0.02f, 0.98f) * size.height
            val radius = maxDim * 0.54f * breatheC
            val peakAlpha = LIVING_POCKET_C_ALPHA * activePocketC.strength
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = Array(LIVING_FALLOFF_STOPS + 1) { i ->
                        val u = i / LIVING_FALLOFF_STOPS.toFloat()
                        u to activePocketC.color.copy(alpha = peakAlpha * (1f - quinticSmootherStep(u)))
                    },
                    center = androidx.compose.ui.geometry.Offset(cx, cy),
                    radius = radius,
                ),
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(cx, cy),
            )
        }

        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.06f),
                0.5f to Color.Black.copy(alpha = 0.14f),
                1f to Color.Black.copy(alpha = 0.28f),
            ),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun LivingMeshShaderCanvas(
    shown: LivingMeshData?,
    incoming: LivingMeshData?,
    fade: () -> Float,
    timeSeconds: () -> Float,
    bass: () -> Float,
    mid: () -> Float,
    energy: () -> Float,
    vocal: () -> Float,
    high: () -> Float,
    beat: () -> Float,
    beatPhase: () -> Float,
    alpha: () -> Float,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(LIVING_MESH_AGSL) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val cacheState = remember {
        object {
            var lastW = -1f
            var lastH = -1f
            var lastF = -1f
            var lastShown: LivingMeshData? = null
            var lastIncoming: LivingMeshData? = null
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() }
            .background(FallbackBackdropColor),
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val f = fade().coerceIn(0f, 1f)
        val staticDirty = cacheState.lastW != w ||
            cacheState.lastH != h ||
            cacheState.lastF != f ||
            cacheState.lastShown !== shown ||
            cacheState.lastIncoming !== incoming

        if (staticDirty) {
            val baseColor = when {
                shown == null -> incoming?.baseColor ?: FallbackBackdropColor
                incoming == null || f <= 0.001f -> shown.baseColor
                f >= 0.999f -> incoming.baseColor
                else -> androidx.compose.ui.graphics.lerp(shown.baseColor, incoming.baseColor, f)
            }
            val pocketA = lerpPocket(shown?.pocketA, incoming?.pocketA, f) ?: return@Canvas
            val pocketB = lerpPocket(shown?.pocketB, incoming?.pocketB, f) ?: pocketA
            val pocketC = lerpPocket(shown?.pocketC, incoming?.pocketC, f) ?: pocketB

            shader.setFloatUniform("uResolution", w, h)
            shader.setColorUniform("uBase", baseColor.toArgb())
            shader.setColorUniform("uColorA", pocketA.color.toArgb())
            shader.setColorUniform("uColorB", pocketB.color.toArgb())
            shader.setColorUniform("uColorC", pocketC.color.toArgb())
            shader.setFloatUniform("uAnchorA", pocketA.anchorX, pocketA.anchorY)
            shader.setFloatUniform("uAnchorB", pocketB.anchorX, pocketB.anchorY)
            shader.setFloatUniform("uAnchorC", pocketC.anchorX, pocketC.anchorY)
            shader.setFloatUniform("uStrengths", pocketA.strength, pocketB.strength, pocketC.strength)
            paint.shader = shader

            cacheState.lastW = w
            cacheState.lastH = h
            cacheState.lastF = f
            cacheState.lastShown = shown
            cacheState.lastIncoming = incoming
        }

        shader.setFloatUniform("uTime", timeSeconds())
        shader.setFloatUniform("uBass", bass().coerceIn(0f, 1f))
        shader.setFloatUniform("uMid", mid().coerceIn(0f, 1f))
        shader.setFloatUniform("uEnergy", energy().coerceIn(0f, 1f))
        shader.setFloatUniform("uVocal", vocal().coerceIn(0f, 1f))
        shader.setFloatUniform("uHigh", high().coerceIn(0f, 1f))
        shader.setFloatUniform("uBeat", beat().coerceIn(0f, 1f))
        shader.setFloatUniform("uBeatPhase", beatPhase().coerceIn(0f, 1f))

        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

private fun lerpPocket(from: LivingMeshPocket?, to: LivingMeshPocket?, t: Float): LivingMeshPocket? = when {
    from == null && to == null -> null
    to == null || t <= 0.001f -> from
    from == null || t >= 0.999f -> to
    else -> LivingMeshPocket(
        color = androidx.compose.ui.graphics.lerp(from.color, to.color, t),
        anchorX = from.anchorX + (to.anchorX - from.anchorX) * t,
        anchorY = from.anchorY + (to.anchorY - from.anchorY) * t,
        strength = from.strength + (to.strength - from.strength) * t,
    )
}

private fun blendLivingMesh(from: LivingMeshData, to: LivingMeshData, amount: Float): LivingMeshData {
    val t = amount.coerceIn(0f, 1f)
    if (t >= 1f) return to
    if (t <= 0f) return from
    val a = from.baseField.asAndroidBitmap()
    val b = to.baseField.asAndroidBitmap()
    val blendedBitmap = if (a.width == b.width && a.height == b.height) {
        val w = a.width
        val h = a.height
        val count = w * h
        val left = IntArray(count)
        val right = IntArray(count)
        a.getPixels(left, 0, w, 0, 0, w, h)
        b.getPixels(right, 0, w, 0, 0, w, h)
        val out = IntArray(count) { i -> lerpArgbLinear(left[i], right[i], t) }
        Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
    } else {
        to.baseField
    }
    return LivingMeshData(
        baseField = blendedBitmap,
        pocketA = lerpPocket(from.pocketA, to.pocketA, t) ?: to.pocketA,
        pocketB = lerpPocket(from.pocketB, to.pocketB, t) ?: to.pocketB,
        pocketC = lerpPocket(from.pocketC, to.pocketC, t) ?: to.pocketC,
        baseColor = androidx.compose.ui.graphics.lerp(from.baseColor, to.baseColor, t),
    )
}

/**
 * Extracts a silky, zero-box, zero-banding ambient mesh purely from [source]:
 * 1. Linear-light RGB energy averaging into an upright 6x6 grid.
 * 2. Rec. 709 saliency-weighted extraction of 2 spatially separated colour pockets.
 * 3. C2-continuous quintic smootherStep resampling (6x6 -> 64x64).
 * 4. 4-pass separable box blur (CLT Gaussian approximation, sigma ~= 2.83 texels).
 * 5. Deterministic TPDF dithering (+/-0.5/255) to prevent 8-bit dark contour banding.
 */
internal fun extractLivingMesh(source: Bitmap, vibrance: Float): LivingMeshData? {
    val width = source.width
    val height = source.height
    if (width < 1 || height < 1) return null

    val cols = LIVING_GRID.coerceAtMost(width)
    val rows = LIVING_GRID.coerceAtMost(height)
    val cells = cols * rows
    val sumR = DoubleArray(cells)
    val sumG = DoubleArray(cells)
    val sumB = DoubleArray(cells)
    val count = IntArray(cells)

    val rowStep = (height / LIVING_SAMPLE_MAX).coerceAtLeast(1)
    val colStep = (width / LIVING_SAMPLE_MAX).coerceAtLeast(1)
    val rowBuf = IntArray(width)

    var y = 0
    while (y < height) {
        source.getPixels(rowBuf, 0, width, 0, y, width, 1)
        val cellRow = (y * rows / height) * cols
        var x = 0
        while (x < width) {
            val cell = cellRow + (x * cols / width)
            val px = rowBuf[x]
            sumR[cell] += srgbToLinear(((px ushr 16) and 0xFF) / 255.0)
            sumG[cell] += srgbToLinear(((px ushr 8) and 0xFF) / 255.0)
            sumB[cell] += srgbToLinear((px and 0xFF) / 255.0)
            count[cell]++
            x += colStep
        }
        y += rowStep
    }

    val hsl = FloatArray(3)
    val cellArgb = IntArray(cells)
    val cellSat = FloatArray(cells)
    val cellScore = FloatArray(cells)
    for (i in 0 until cells) {
        val n = count[i].coerceAtLeast(1)
        val linR = (sumR[i] / n).coerceIn(0.0, 1.0)
        val linG = (sumG[i] / n).coerceIn(0.0, 1.0)
        val linB = (sumB[i] / n).coerceIn(0.0, 1.0)
        val r8 = (linearToSrgb(linR) * 255.0).roundToInt().coerceIn(0, 255)
        val g8 = (linearToSrgb(linG) * 255.0).roundToInt().coerceIn(0, 255)
        val b8 = (linearToSrgb(linB) * 255.0).roundToInt().coerceIn(0, 255)
        val raw = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
        ColorUtils.colorToHSL(raw, hsl)
        val rec709 = (0.2126 * linR + 0.7152 * linG + 0.0722 * linB).toFloat()
        cellSat[i] = hsl[1]
        cellScore[i] = hsl[1] * sqrt(max(rec709, 0.08f))

        hsl[1] = (hsl[1] * vibrance).coerceAtMost(1f)
        hsl[2] = hsl[2].coerceAtLeast(LIVING_FLOOR)
        cellArgb[i] = ColorUtils.HSLToColor(hsl)
    }

    // Dynamic pocket A: highest saliency cell directly from the cover grid.
    var idxA = 0
    for (i in 1 until cells) {
        if (cellScore[i] > cellScore[idxA]) idxA = i
    }
    val ax = idxA % cols
    val ay = idxA / cols

    // Dynamic pocket B: highest saliency cell at Euclidean grid distance >= 2 from A.
    var idxB = -1
    var bestB = -1f
    for (i in 0 until cells) {
        val bx = i % cols
        val by = i / cols
        val dx = bx - ax
        val dy = by - ay
        if (dx * dx + dy * dy >= 4 && cellScore[i] > bestB) {
            bestB = cellScore[i]
            idxB = i
        }
    }
    if (idxB < 0) idxB = idxA
    val bx = idxB % cols
    val by = idxB / cols

    // Dynamic pocket C: highest saliency cell separated from both A and B.
    var idxC = -1
    var bestC = -1f
    for (i in 0 until cells) {
        val cx = i % cols
        val cy = i / cols
        val da = (cx - ax) * (cx - ax) + (cy - ay) * (cy - ay)
        val db = (cx - bx) * (cx - bx) + (cy - by) * (cy - by)
        if (da >= 4 && db >= 4 && cellScore[i] > bestC) {
            bestC = cellScore[i]
            idxC = i
        }
    }
    if (idxC < 0) idxC = idxB

    fun pocketFromCell(index: Int): LivingMeshPocket {
        val cx = ((index % cols) + 0.5f) / cols
        val cy = ((index / cols) + 0.5f) / rows
        val sat = cellSat[index]
        val strength = (sat / 0.52f).coerceIn(0f, 1f)
        ColorUtils.colorToHSL(cellArgb[index], hsl)
        hsl[1] = (hsl[1] * vibrance * 1.05f).coerceAtMost(0.90f)
        hsl[2] = hsl[2].coerceIn(0.18f, 0.50f)
        return LivingMeshPocket(
            color = Color(ColorUtils.HSLToColor(hsl)),
            anchorX = cx,
            anchorY = cy,
            strength = strength,
        )
    }

    // C2 quintic smootherStep resampling 6x6 -> 64x64 in linear light.
    val texels = IntArray(LIVING_TEX * LIVING_TEX)
    val workR = DoubleArray(LIVING_TEX * LIVING_TEX)
    val workG = DoubleArray(LIVING_TEX * LIVING_TEX)
    val workB = DoubleArray(LIVING_TEX * LIVING_TEX)
    for (ty in 0 until LIVING_TEX) {
        val fy = (ty + 0.5f) / LIVING_TEX * rows - 0.5f
        val y0 = floor(fy).toInt().coerceIn(0, rows - 1)
        val y1 = min(y0 + 1, rows - 1)
        val wy = quinticSmootherStep(fy - y0)
        for (tx in 0 until LIVING_TEX) {
            val fx = (tx + 0.5f) / LIVING_TEX * cols - 0.5f
            val x0 = floor(fx).toInt().coerceIn(0, cols - 1)
            val x1 = min(x0 + 1, cols - 1)
            val wx = quinticSmootherStep(fx - x0)

            val c00 = cellArgb[y0 * cols + x0]
            val c10 = cellArgb[y0 * cols + x1]
            val c01 = cellArgb[y1 * cols + x0]
            val c11 = cellArgb[y1 * cols + x1]

            fun interpChannel(shift: Int): Double {
                val v00 = srgbToLinear(((c00 ushr shift) and 0xFF) / 255.0)
                val v10 = srgbToLinear(((c10 ushr shift) and 0xFF) / 255.0)
                val v01 = srgbToLinear(((c01 ushr shift) and 0xFF) / 255.0)
                val v11 = srgbToLinear(((c11 ushr shift) and 0xFF) / 255.0)
                val top = v00 + (v10 - v00) * wx
                val bot = v01 + (v11 - v01) * wx
                return top + (bot - top) * wy
            }

            val dst = ty * LIVING_TEX + tx
            workR[dst] = interpChannel(16)
            workG[dst] = interpChannel(8)
            workB[dst] = interpChannel(0)
        }
    }

    // Quantize to ARGB8888, run 4 separable box passes (CLT Gaussian, sigma ~= 2.83 texels),
    // then apply TPDF dithering (+/-0.5/255) during final writeback.
    for (i in texels.indices) {
        val r8 = (linearToSrgb(workR[i]) * 255.0).roundToInt().coerceIn(0, 255)
        val g8 = (linearToSrgb(workG[i]) * 255.0).roundToInt().coerceIn(0, 255)
        val b8 = (linearToSrgb(workB[i]) * 255.0).roundToInt().coerceIn(0, 255)
        texels[i] = (0xFF shl 24) or (r8 shl 16) or (g8 shl 8) or b8
    }
    val scratch = IntArray(texels.size)
    repeat(LIVING_BLUR_PASSES) {
        boxBlurPass1D(texels, scratch, LIVING_TEX, LIVING_TEX, LIVING_BLUR_RADIUS, horizontal = true)
        boxBlurPass1D(scratch, texels, LIVING_TEX, LIVING_TEX, LIVING_BLUR_RADIUS, horizontal = false)
    }
    for (i in texels.indices) {
        val px = texels[i]
        val dither = tpdfHash(i)
        val r = (((px ushr 16) and 0xFF) + dither).roundToInt().coerceIn(0, 255)
        val g = (((px ushr 8) and 0xFF) + dither).roundToInt().coerceIn(0, 255)
        val b = ((px and 0xFF) + dither).roundToInt().coerceIn(0, 255)
        texels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    // Weighted dark base color drawn directly from the cover's average linear luminance/hue.
    var avgR = 0.0
    var avgG = 0.0
    var avgB = 0.0
    for (i in 0 until cells) {
        val px = cellArgb[i]
        avgR += srgbToLinear(((px ushr 16) and 0xFF) / 255.0)
        avgG += srgbToLinear(((px ushr 8) and 0xFF) / 255.0)
        avgB += srgbToLinear((px and 0xFF) / 255.0)
    }
    avgR /= cells.coerceAtLeast(1)
    avgG /= cells.coerceAtLeast(1)
    avgB /= cells.coerceAtLeast(1)
    val baseArgb = (0xFF shl 24) or
        ((linearToSrgb(avgR) * 255.0).roundToInt().coerceIn(0, 255) shl 16) or
        ((linearToSrgb(avgG) * 255.0).roundToInt().coerceIn(0, 255) shl 8) or
        (linearToSrgb(avgB) * 255.0).roundToInt().coerceIn(0, 255)
    ColorUtils.colorToHSL(baseArgb, hsl)
    hsl[1] = (hsl[1] * vibrance).coerceAtMost(0.75f)
    hsl[2] = hsl[2].coerceIn(0.05f, 0.15f)
    val derivedBaseColor = Color(ColorUtils.HSLToColor(hsl))

    return LivingMeshData(
        baseField = Bitmap.createBitmap(texels, LIVING_TEX, LIVING_TEX, Bitmap.Config.ARGB_8888).asImageBitmap(),
        pocketA = pocketFromCell(idxA),
        pocketB = pocketFromCell(idxB),
        pocketC = pocketFromCell(idxC),
        baseColor = derivedBaseColor,
    )
}

private fun boxBlurPass1D(
    src: IntArray,
    dst: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    horizontal: Boolean,
) {
    val major = if (horizontal) width else height
    val minor = if (horizontal) height else width
    val window = radius * 2 + 1
    for (fixed in 0 until minor) {
        var rSum = 0
        var gSum = 0
        var bSum = 0
        fun sample(at: Int): Int {
            val clamped = at.coerceIn(0, major - 1)
            return if (horizontal) src[fixed * width + clamped] else src[clamped * width + fixed]
        }
        for (o in -radius..radius) {
            val c = sample(o)
            rSum += (c ushr 16) and 0xFF
            gSum += (c ushr 8) and 0xFF
            bSum += c and 0xFF
        }
        for (moving in 0 until major) {
            val outIdx = if (horizontal) fixed * width + moving else moving * width + fixed
            dst[outIdx] = (0xFF shl 24) or
                (((rSum + window / 2) / window) shl 16) or
                (((gSum + window / 2) / window) shl 8) or
                ((bSum + window / 2) / window)
            val leaving = sample(moving - radius)
            val entering = sample(moving + radius + 1)
            rSum += ((entering ushr 16) and 0xFF) - ((leaving ushr 16) and 0xFF)
            gSum += ((entering ushr 8) and 0xFF) - ((leaving ushr 8) and 0xFF)
            bSum += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

private fun quinticSmootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

private fun srgbToLinear(c: Double): Double = c.coerceIn(0.0, 1.0).pow(2.2)

private fun linearToSrgb(c: Double): Double = c.coerceIn(0.0, 1.0).pow(1.0 / 2.2)

private fun lerpArgbLinear(from: Int, to: Int, t: Float): Int {
    fun ch(shift: Int): Int {
        val a = srgbToLinear(((from ushr shift) and 0xFF) / 255.0)
        val b = srgbToLinear(((to ushr shift) and 0xFF) / 255.0)
        return (linearToSrgb(a + (b - a) * t) * 255.0).roundToInt().coerceIn(0, 255)
    }
    return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/** Deterministic triangular PDF noise in [-0.5, +0.5] to break 8-bit dark contour banding. */
private fun tpdfHash(index: Int): Float {
    var h1 = index * -1640531535
    h1 = (h1 xor (h1 ushr 16)) * -2048144777
    var h2 = (index + 1013904223) * -1640531535
    h2 = (h2 xor (h2 ushr 16)) * -2048144777
    val u1 = (h1 ushr 24) / 255f
    val u2 = (h2 ushr 24) / 255f
    return (u1 - u2) * 0.5f
}

private fun isBlackOrEmptyFrame(bitmap: Bitmap): Boolean {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return true
    val stepX = (w / 12).coerceAtLeast(1)
    val stepY = (h / 12).coerceAtLeast(1)
    var sumLuma = 0L
    var count = 0
    var y = stepY / 2
    while (y < h) {
        var x = stepX / 2
        while (x < w) {
            val c = bitmap.getPixel(x, y)
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            sumLuma += (r * 77 + g * 150 + b * 29) shr 8
            count++
            x += stepX
        }
        y += stepY
    }
    return count == 0 || (sumLuma.toFloat() / count) < 8f
}
