package pushkar.chorus.music.ui.player

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

internal val FallbackBackdropColor = Color(0xFF121212)

private const val MESH_PX = 120
private const val MESH_GRID = 6
private const val MESH_SAMPLE = 120
private const val MESH_TEX = 32
private const val MESH_BLUR_PASSES = 3
private const val MESH_BLUR_RADIUS = 1
private const val MESH_FADE_MS = 900
private const val MESH_LIVE_FADE_MS = 100
private const val MESH_DEFAULT_VIBRANCE = 1.12f
private const val MESH_FLOOR = 0.045f
private const val MESH_ATTEMPTS = 4
private const val MESH_RETRY_DELAY_MS = 1_500L
private const val FADE_CURVE_STOPS = 16
const val HERO_FADE_FRACTION = 0.42f

private val meshCache = LruCache<String, ImageBitmap>(64)

fun cachedArtworkMesh(
    artworkUrl: String?,
    vibranceMultiplier: Float = 1.0f,
): ImageBitmap? {
    if (artworkUrl.isNullOrBlank()) return null
    val vibrance = (MESH_DEFAULT_VIBRANCE * vibranceMultiplier).coerceIn(0.5f, 1.8f)
    return meshCache.get("$artworkUrl|$vibrance")
}

@Composable
fun rememberArtworkMesh(
    artworkUrl: String?,
    vibranceMultiplier: Float = 1.0f,
    liveFrame: ImageBitmap? = null,
): ImageBitmap? {
    val context = LocalContext.current
    val vibrance = (MESH_DEFAULT_VIBRANCE * vibranceMultiplier).coerceIn(0.5f, 1.8f)
    val cacheKey = remember(artworkUrl, vibrance) {
        artworkUrl?.let { "$it|$vibrance" }
    }
    var stillMesh by remember(cacheKey) {
        mutableStateOf(cacheKey?.let { meshCache.get(it) })
    }

    LaunchedEffect(cacheKey, artworkUrl, vibrance) {
        if (cacheKey == null || artworkUrl.isNullOrBlank()) {
            stillMesh = null
            return@LaunchedEffect
        }
        meshCache.get(cacheKey)?.let {
            stillMesh = it
            return@LaunchedEffect
        }
        // Check persistent disk cache via FailsafeCacheHandler before regenerating.
        val diskHit = withContext(Dispatchers.IO) {
            pushkar.chorus.music.ui.utils.FailsafeCacheHandler.getBitmap(context, cacheKey)?.asImageBitmap()
        }
        if (diskHit != null) {
            meshCache.put(cacheKey, diskHit)
            stillMesh = diskHit
            return@LaunchedEffect
        }
        var loaded: ImageBitmap? = null
        for (attempt in 0 until MESH_ATTEMPTS) {
            loaded = withContext(Dispatchers.IO) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(artworkUrl)
                        .size(MESH_PX, MESH_PX)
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
                        meshOf(soft, artworkUrl.hashCode(), vibrance)
                    }
                }.getOrNull()
            }
            if (loaded != null) break
            if (attempt < MESH_ATTEMPTS - 1) delay(MESH_RETRY_DELAY_MS)
        }
        if (loaded != null) {
            meshCache.put(cacheKey, loaded)
            stillMesh = loaded
            withContext(Dispatchers.IO) {
                pushkar.chorus.music.ui.utils.FailsafeCacheHandler.putBitmap(
                    context = context,
                    key = cacheKey,
                    bitmap = loaded.asAndroidBitmap(),
                )
            }
        }
    }

    LaunchedEffect(liveFrame, vibrance) {
        val frame = liveFrame ?: return@LaunchedEffect
        val liveMesh = withContext(Dispatchers.Default) {
            val bmp = runCatching { frame.asAndroidBitmap() }.getOrNull() ?: return@withContext null
            meshOf(bmp, artworkUrl.hashCode(), vibrance)
        }
        if (liveMesh != null) {
            stillMesh = liveMesh
        }
    }

    return stillMesh
}

private fun isLikelyBlackFrame(bitmap: Bitmap): Boolean {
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
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            sumLuma += (r * 77 + g * 150 + b * 29) shr 8
            count++
            x += stepX
        }
        y += stepY
    }
    if (count == 0) return true
    return (sumLuma.toFloat() / count) < 8f
}

/**
 * Renders the artwork mesh backdrop anchored cleanly to the sleeve's bottom edge:
 * - Row 0 (the artwork's bottom edge) is held from `y = 0` down to [seamY]
 *   with zero horizontal or vertical drift so the join stays invisible.
 * - Below [seamY], the pre-blurred 32x32 mesh stretches via hardware bilinear sampling.
 * - Rapid track skips and motion art updates bake the in-flight blend before fading,
 *   preventing flicker or black flashes.
 */
@Composable
fun ArtworkMeshBackdrop(
    mesh: ImageBitmap?,
    seamY: () -> Float,
    fadeDurationMs: Int = MESH_FADE_MS,
    reduceMotion: Boolean = false,
    live: Boolean = false,
    alpha: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf<ImageBitmap?>(mesh) }
    var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(0f) }
    val effectiveFadeMs = if (live) MESH_LIVE_FADE_MS else fadeDurationMs.coerceIn(240, 8_000)
    val following by rememberUpdatedState(live)

    LaunchedEffect(mesh, reduceMotion, effectiveFadeMs) {
        val next = mesh
        val interrupted = incoming != null
        incoming?.let { pending ->
            val base = shown
            shown = if (base != null) blendedMesh(base, pending, fade.value) else pending
        }
        incoming = null
        fade.snapTo(0f)

        if (next == null) {
            return@LaunchedEffect
        }
        if (next === shown) return@LaunchedEffect
        if (shown == null || reduceMotion || effectiveFadeMs <= 0) {
            shown = next
            return@LaunchedEffect
        }
        incoming = next
        fade.animateTo(
            targetValue = 1f,
            animationSpec = if (interrupted || following) {
                tween(durationMillis = MESH_LIVE_FADE_MS, easing = androidx.compose.animation.core.LinearEasing)
            } else {
                tween(durationMillis = effectiveFadeMs, easing = ArtworkMorphEasing)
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
        val currentSeam = seamY().coerceIn(0f, size.height)
        shown?.let { drawMeshImage(it, currentSeam, 1f) }
        incoming?.let { drawMeshImage(it, currentSeam, fade.value) }
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.Black.copy(alpha = 0.06f),
                1f to Color.Black.copy(alpha = 0.30f),
            ),
        )
    }
}

private fun blendedMesh(from: ImageBitmap, to: ImageBitmap, amount: Float): ImageBitmap {
    val t = amount.coerceIn(0f, 1f)
    if (t >= 1f) return to
    if (t <= 0f) return from
    val a = from.asAndroidBitmap()
    val b = to.asAndroidBitmap()
    if (a.width != b.width || a.height != b.height) return to
    val w = a.width
    val h = a.height
    val count = w * h
    val left = IntArray(count)
    val right = IntArray(count)
    a.getPixels(left, 0, w, 0, 0, w, h)
    b.getPixels(right, 0, w, 0, 0, w, h)
    val out = IntArray(count) { i ->
        val l = left[i]
        val r = right[i]
        val ca = (((l ushr 24) and 0xFF) + (((r ushr 24) and 0xFF) - ((l ushr 24) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val cr = (((l ushr 16) and 0xFF) + (((r ushr 16) and 0xFF) - ((l ushr 16) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val cg = (((l ushr 8) and 0xFF) + (((r ushr 8) and 0xFF) - ((l ushr 8) and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        val cb = ((l and 0xFF) + ((r and 0xFF) - (l and 0xFF)) * t).roundToInt().coerceIn(0, 255)
        (ca shl 24) or (cr shl 16) or (cg shl 8) or cb
    }
    return Bitmap.createBitmap(out, w, h, Bitmap.Config.ARGB_8888).asImageBitmap()
}

private fun DrawScope.drawMeshImage(
    image: ImageBitmap,
    seamY: Float,
    alpha: Float,
) {
    if (alpha <= 0.001f) return
    val w = size.width.roundToInt().coerceAtLeast(1)
    val h = size.height.roundToInt().coerceAtLeast(1)
    val seamPx = seamY.roundToInt().coerceIn(0, h)
    if (seamY > 0.5f && seamPx > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, 1),
            dstOffset = IntOffset.Zero,
            dstSize = IntSize(w, seamPx),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }
    val bodyH = (h - seamPx).coerceAtLeast(0)
    if (bodyH > 0) {
        drawImage(
            image = image,
            srcOffset = IntOffset.Zero,
            srcSize = IntSize(image.width, image.height),
            dstOffset = IntOffset(0, seamPx),
            dstSize = IntSize(w, bodyH),
            alpha = alpha,
            filterQuality = FilterQuality.Low,
        )
    }
}

@Composable
fun FullArtworkBlurBackdrop(
    blurredCover: ImageBitmap?,
    reduceMotion: Boolean = false,
    alpha: () -> Float = { 1f },
    modifier: Modifier = Modifier,
) {
    var shown by remember { mutableStateOf<ImageBitmap?>(blurredCover) }
    var incoming by remember { mutableStateOf<ImageBitmap?>(null) }
    val fade = remember { Animatable(0f) }

    LaunchedEffect(blurredCover, reduceMotion) {
        if (blurredCover == null) {
            if (shown == null) return@LaunchedEffect
            incoming = null
            fade.snapTo(0f)
            return@LaunchedEffect
        }
        if (shown == null || reduceMotion) {
            shown = blurredCover
            incoming = null
            fade.snapTo(0f)
            return@LaunchedEffect
        }
        if (blurredCover === shown) return@LaunchedEffect
        if (incoming != null) {
            shown = incoming
            fade.snapTo(0f)
        }
        incoming = blurredCover
        fade.snapTo(0f)
        fade.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (ChorusMotion.isThermalSafe) 160 else 320,
                easing = ChorusMotion.EaseGlide,
            ),
        )
        shown = blurredCover
        incoming = null
        fade.snapTo(0f)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha() }
            .background(FallbackBackdropColor),
    ) {
        shown?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize(),
            )
        }
        incoming?.let {
            Image(
                bitmap = it,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { this.alpha = fade.value },
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.34f),
                        0.55f to Color.Black.copy(alpha = 0.48f),
                        1f to Color.Black.copy(alpha = 0.64f),
                    ),
                ),
        )
    }
}

fun Modifier.artworkBottomFade(fraction: () -> Float): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val f = fraction().coerceIn(0f, 1f)
            if (f > 0f && size.height > 0f) {
                val startY = size.height * (1f - f)
                val endY = size.height
                val stops = Array(FADE_CURVE_STOPS + 1) { i ->
                    val t = i / FADE_CURVE_STOPS.toFloat()
                    t to Color.Black.copy(alpha = 1f - smootherStep(t))
                }
                drawRect(
                    brush = Brush.verticalGradient(
                        colorStops = stops,
                        startY = startY,
                        endY = endY,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

fun Modifier.artworkRightFade(fraction: () -> Float): Modifier =
    this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val f = fraction().coerceIn(0f, 1f)
            if (f > 0f && size.width > 0f) {
                val startX = size.width * (1f - f)
                val endX = size.width
                val stops = Array(FADE_CURVE_STOPS + 1) { i ->
                    val t = i / FADE_CURVE_STOPS.toFloat()
                    t to Color.Black.copy(alpha = 1f - smootherStep(t))
                }
                drawRect(
                    brush = Brush.horizontalGradient(
                        colorStops = stops,
                        startX = startX,
                        endX = endX,
                    ),
                    blendMode = BlendMode.DstIn,
                )
            }
        }

private fun smootherStep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * x * (x * (x * 6f - 15f) + 10f)
}

internal fun meshOf(
    bitmap: Bitmap,
    seed: Int,
    vibrance: Float = MESH_DEFAULT_VIBRANCE,
    scrambleRows: Boolean = true,
): ImageBitmap {
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    val (texPixels, texSize) = meshOfPixels(pixels, w, h, seed, vibrance, scrambleRows)
    return Bitmap.createBitmap(texPixels, texSize, texSize, Bitmap.Config.ARGB_8888).asImageBitmap()
}

internal fun meshOfPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    seed: Int,
    vibrance: Float = MESH_DEFAULT_VIBRANCE,
    scrambleRows: Boolean = true,
): Pair<IntArray, Int> {
    val rows = min(MESH_GRID, height).coerceAtLeast(1)
    val cols = min(MESH_GRID, width).coerceAtLeast(1)
    val sumR = LongArray(rows * cols)
    val sumG = LongArray(rows * cols)
    val sumB = LongArray(rows * cols)
    val counts = IntArray(rows * cols)

    val stepY = (height / MESH_SAMPLE).coerceAtLeast(1)
    val stepX = (width / MESH_SAMPLE).coerceAtLeast(1)

    var y = 0
    while (y < height) {
        val rowBase = ((height - 1 - y) * rows / height) * cols
        val lineOffset = y * width
        var x = 0
        while (x < width) {
            val c = pixels[lineOffset + x]
            val idx = rowBase + (x * cols / width)
            sumR[idx] += (c shr 16) and 0xFF
            sumG[idx] += (c shr 8) and 0xFF
            sumB[idx] += c and 0xFF
            counts[idx]++
            x += stepX
        }
        y += stepY
    }

    val grid = IntArray(rows * cols)
    val hsl = FloatArray(3)
    for (i in grid.indices) {
        val count = counts[i].coerceAtLeast(1)
        val r = (sumR[i] / count).toInt()
        val g = (sumG[i] / count).toInt()
        val b = (sumB[i] / count).toInt()
        val argb = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        grid[i] = liftColor(argb, vibrance, hsl)
    }

    val orderedGrid = if (scrambleRows) rotateBelowSeam(grid, rows, cols, seed) else grid
    val resampled = resampleSmoothstep(orderedGrid, rows, cols, MESH_TEX)
    repeat(MESH_BLUR_PASSES) {
        boxBlurInts(resampled, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = true)
        boxBlurInts(resampled, MESH_TEX, MESH_TEX, MESH_BLUR_RADIUS, horizontal = false)
    }
    return resampled to MESH_TEX
}

private fun liftColor(argb: Int, vibrance: Float, hsl: FloatArray): Int {
    rgbToHsl((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF, hsl)
    hsl[1] = (hsl[1] * vibrance).coerceIn(0f, 1f)
    hsl[2] = hsl[2].coerceAtLeast(MESH_FLOOR).coerceIn(0f, 1f)
    return hslToRgb(hsl)
}

private fun rgbToHsl(rInt: Int, gInt: Int, bInt: Int, outHsl: FloatArray) {
    val r = rInt / 255f
    val g = gInt / 255f
    val b = bInt / 255f
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val d = max - min
    val l = (max + min) * 0.5f
    val s: Float
    var h: Float
    if (d == 0f) {
        h = 0f
        s = 0f
    } else {
        s = if (l > 0.5f) d / (2f - max - min) else d / (max + min)
        h = when (max) {
            r -> ((g - b) / d) + (if (g < b) 6f else 0f)
            g -> ((b - r) / d) + 2f
            else -> ((r - g) / d) + 4f
        }
        h /= 6f
    }
    outHsl[0] = (h * 360f).coerceIn(0f, 360f)
    outHsl[1] = s.coerceIn(0f, 1f)
    outHsl[2] = l.coerceIn(0f, 1f)
}

private fun hslToRgb(hsl: FloatArray): Int {
    val h = hsl[0]
    val s = hsl[1]
    val l = hsl[2]
    val c = (1f - kotlin.math.abs(2f * l - 1f)) * s
    val m = l - 0.5f * c
    val x = c * (1f - kotlin.math.abs((h / 60f) % 2f - 1f))
    val hueSegment = (h / 60f).toInt()
    val (rf, gf, bf) = when (hueSegment) {
        0 -> Triple(c + m, x + m, m)
        1 -> Triple(x + m, c + m, m)
        2 -> Triple(m, c + m, x + m)
        3 -> Triple(m, x + m, c + m)
        4 -> Triple(x + m, m, c + m)
        else -> Triple(c + m, m, x + m)
    }
    val r = (rf * 255f).roundToInt().coerceIn(0, 255)
    val g = (gf * 255f).roundToInt().coerceIn(0, 255)
    val b = (bf * 255f).roundToInt().coerceIn(0, 255)
    return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
}

private fun rotateBelowSeam(grid: IntArray, rows: Int, cols: Int, seed: Int): IntArray {
    if (rows <= 1) return grid
    val out = grid.copyOf()
    val rng = Random(seed)
    val mirror = rng.nextBoolean()
    val shift = rng.nextInt(cols)
    for (r in 1 until rows) {
        val rowStart = r * cols
        for (c in 0 until cols) {
            val srcCol = if (mirror) (cols - 1 - c) else c
            val shifted = (srcCol + shift) % cols
            out[rowStart + c] = grid[rowStart + shifted]
        }
    }
    return out
}

private fun resampleSmoothstep(grid: IntArray, rows: Int, cols: Int, texSize: Int): IntArray {
    val out = IntArray(texSize * texSize)
    for (ty in 0 until texSize) {
        val gy = if (texSize > 1) ty.toFloat() * (rows - 1) / (texSize - 1) else 0f
        val y0 = gy.toInt().coerceIn(0, rows - 1)
        val y1 = (y0 + 1).coerceIn(0, rows - 1)
        val fy = smoothstep(gy - y0)
        for (tx in 0 until texSize) {
            val gx = if (texSize > 1) tx.toFloat() * (cols - 1) / (texSize - 1) else 0f
            val x0 = gx.toInt().coerceIn(0, cols - 1)
            val x1 = (x0 + 1).coerceIn(0, cols - 1)
            val fx = smoothstep(gx - x0)

            val c00 = grid[y0 * cols + x0]
            val c10 = grid[y0 * cols + x1]
            val c01 = grid[y1 * cols + x0]
            val c11 = grid[y1 * cols + x1]

            val r = bilerp((c00 shr 16) and 0xFF, (c10 shr 16) and 0xFF, (c01 shr 16) and 0xFF, (c11 shr 16) and 0xFF, fx, fy)
            val g = bilerp((c00 shr 8) and 0xFF, (c10 shr 8) and 0xFF, (c01 shr 8) and 0xFF, (c11 shr 8) and 0xFF, fx, fy)
            val b = bilerp(c00 and 0xFF, c10 and 0xFF, c01 and 0xFF, c11 and 0xFF, fx, fy)
            out[ty * texSize + tx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
    }
    return out
}

private fun smoothstep(t: Float): Float {
    val x = t.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}

private fun bilerp(v00: Int, v10: Int, v01: Int, v11: Int, fx: Float, fy: Float): Int {
    val top = v00 + (v10 - v00) * fx
    val bot = v01 + (v11 - v01) * fx
    return (top + (bot - top) * fy).roundToInt().coerceIn(0, 255)
}

private fun boxBlurInts(pixels: IntArray, width: Int, height: Int, radius: Int, horizontal: Boolean) {
    val lines = if (horizontal) height else width
    val length = if (horizontal) width else height
    val line = IntArray(length)
    val window = radius * 2 + 1
    for (l in 0 until lines) {
        fun idx(i: Int) = if (horizontal) l * width + i else i * width + l
        for (i in 0 until length) line[i] = pixels[idx(i)]
        var r = 0
        var g = 0
        var b = 0
        for (k in -radius..radius) {
            val p = line[k.coerceIn(0, length - 1)]
            r += (p shr 16) and 0xFF
            g += (p shr 8) and 0xFF
            b += p and 0xFF
        }
        for (i in 0 until length) {
            pixels[idx(i)] = (0xFF shl 24) or ((r / window) shl 16) or ((g / window) shl 8) or (b / window)
            val out = line[(i - radius).coerceIn(0, length - 1)]
            val inn = line[(i + radius + 1).coerceIn(0, length - 1)]
            r += ((inn shr 16) and 0xFF) - ((out shr 16) and 0xFF)
            g += ((inn shr 8) and 0xFF) - ((out shr 8) and 0xFF)
            b += (inn and 0xFF) - (out and 0xFF)
        }
    }
}
