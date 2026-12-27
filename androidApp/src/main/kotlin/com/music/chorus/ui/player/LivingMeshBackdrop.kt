package pushkar.chorus.music.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
private const val LIVING_LIVE_FADE_MS = 100
private const val LIVING_TICK_FULL_MS = 33L
private const val LIVING_TICK_BALANCED_MS = 32L
private const val LIVING_PERIOD_SEC = 48f
private const val LIVING_ORBIT_AMP = 0.18f
private const val LIVING_FALLOFF_STOPS = 16
private const val LIVING_POCKET_A_ALPHA = 0.36f
private const val LIVING_POCKET_B_ALPHA = 0.28f
private const val LIVING_POCKET_C_ALPHA = 0.20f
private const val LIVING_DEFAULT_VIBRANCE = 1.04f
private const val LIVING_FLOOR = 0.045f
private const val LIVING_ATTEMPTS = 4
private const val LIVING_RETRY_DELAY_MS = 1_500L
private const val GOLDEN_RATIO = 1.618034f
private const val SQRT_2 = 1.4142135f
private const val TWO_PI = (PI * 2.0).toFloat()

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
    val effectiveFadeMs = if (live) LIVING_LIVE_FADE_MS else fadeDurationMs.coerceIn(240, 1400)
    val following by rememberUpdatedState(live)

    val renderTier by pushkar.chorus.music.ui.utils.RenderQualityController.tier.collectAsState()
    val phaseRad = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduceMotion, renderTier) {
        if (reduceMotion || renderTier == pushkar.chorus.music.ui.utils.RenderQualityTier.THERMAL_SAFE) {
            phaseRad.floatValue = 0f
            return@LaunchedEffect
        }
        val tickMs = if (renderTier == pushkar.chorus.music.ui.utils.RenderQualityTier.FULL) {
            LIVING_TICK_FULL_MS
        } else {
            LIVING_TICK_BALANCED_MS
        }
        val startMs = System.currentTimeMillis()
        while (isActive) {
            val elapsedSec = (System.currentTimeMillis() - startMs) / 1000f
            phaseRad.floatValue = (elapsedSec / LIVING_PERIOD_SEC) * TWO_PI
            delay(tickMs)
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
                tween(durationMillis = effectiveFadeMs, easing = FastOutSlowInEasing)
            },
        )
        shown = next
        incoming = null
        fade.snapTo(0f)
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
        val fieldScale = if (reduceMotion) 1f else 1.14f + 0.03f * sin(t * 0.7f)
        val fieldDriftX = if (reduceMotion) 0f else size.width * 0.03f * sin(t * 0.8f)
        val fieldDriftY = if (reduceMotion) 0f else size.height * 0.03f * cos(t * 0.6f)
        val fieldRotDeg = if (reduceMotion) 0f else 1.5f * sin(t * 0.5f)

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
                    filterQuality = FilterQuality.Low,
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
                        filterQuality = FilterQuality.Low,
                    )
                }
            }
        }

        val activePocketA = lerpPocket(shown?.pocketA, incoming?.pocketA, f)
        val activePocketB = lerpPocket(shown?.pocketB, incoming?.pocketB, f)
        val activePocketC = lerpPocket(shown?.pocketC, incoming?.pocketC, f)
        val maxDim = size.maxDimension
        val breatheA = 1f + 0.14f * sin(t * 1.3f)
        val breatheB = 1f + 0.14f * cos(t * 1.1f)
        val breatheC = 1f + 0.12f * sin(t * 0.9f + 1.2f)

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
                0f to Color.Black.copy(alpha = 0.08f),
                0.5f to Color.Black.copy(alpha = 0.18f),
                1f to Color.Black.copy(alpha = 0.36f),
            ),
        )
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
        val strength = (sat / 0.65f).coerceIn(0f, 1f)
        ColorUtils.colorToHSL(cellArgb[index], hsl)
        hsl[1] = (hsl[1] * vibrance).coerceAtMost(0.92f)
        hsl[2] = hsl[2].coerceIn(0.12f, 0.38f)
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

    return LivingMeshData(
        baseField = Bitmap.createBitmap(texels, LIVING_TEX, LIVING_TEX, Bitmap.Config.ARGB_8888).asImageBitmap(),
        pocketA = pocketFromCell(idxA),
        pocketB = pocketFromCell(idxB),
        pocketC = pocketFromCell(idxC),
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
