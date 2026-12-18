package pushkar.chorus.music.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import pushkar.chorus.music.constants.DefaultPlayerTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Enables additive / dodge chrome blending for Default player controls so the
 * underlying gradient colors shine through naturally.
 */
val LocalDefaultChrome = compositionLocalOf { false }

/**
 * Softens ColorDodge ink over bright mesh backdrops (main view) and steps it back up
 * when Lyrics or Queue crossfades to the darker pre-blurred cover backdrop.
 */
val LocalChromeSoftened = compositionLocalOf { false }

val LocalDefaultGradientColors = compositionLocalOf<List<Color>> { emptyList() }

/**
 * Animated average relative luminance (0f..1f) of the active player backdrop,
 * used to dynamically scale lyric chrome brightness against dark vs. vibrant meshes.
 */
val LocalBackdropLuminance = compositionLocalOf { 0.18f }

const val DEFAULT_CHROME_FULL_ALPHA = 0.73f
private const val DEFAULT_CHROME_ALPHA_DROP = 0.15f
private const val VIBRANT_CHROME_FLOOR = 0.12f
private const val CIRCLE_DISC_DODGE_GAIN = 2.5f

val DefaultVibrantChromeInk = Color(0xFF999999)
val BrightChromeInk = Color(0xFFAAAAAA)
val SoftenedChromeInk = Color(0xFFA2A2A2)
val SliderChromeInk = Color(0xFFB0B0B0)
val SoftenedSliderInk = Color(0xFFA8A8A8)

@Composable
@ReadOnlyComposable
fun defaultBrightRowInk(): Color =
    if (LocalChromeSoftened.current) SoftenedChromeInk else BrightChromeInk

@Composable
@ReadOnlyComposable
fun defaultSliderInk(): Color =
    if (LocalChromeSoftened.current) SoftenedSliderInk else SliderChromeInk

fun defaultDiscFill(chrome: Boolean, alpha: Float): Color =
    if (chrome) {
        DefaultVibrantChromeInk.copy(alpha = (alpha * CIRCLE_DISC_DODGE_GAIN).coerceAtMost(1f))
    } else {
        Color.White.copy(alpha = alpha)
    }

fun defaultChromeWhite(alpha: Float = DEFAULT_CHROME_FULL_ALPHA): Color =
    Color.White.copy(alpha = (alpha - DEFAULT_CHROME_ALPHA_DROP).coerceIn(0f, 1f))

fun Modifier.additiveChrome(enabled: Boolean): Modifier =
    if (!enabled) {
        this
    } else {
        drawWithCache {
            val layer = obtainGraphicsLayer().apply { blendMode = BlendMode.Plus }
            onDrawWithContent {
                layer.record { this@onDrawWithContent.drawContent() }
                drawLayer(layer)
            }
        }
    }

fun Modifier.vibrantChrome(enabled: Boolean): Modifier =
    if (!enabled || !BlendMode.ColorDodge.isSupported()) {
        additiveChrome(enabled)
    } else {
        drawWithCache {
            val floor = obtainGraphicsLayer().apply {
                blendMode = BlendMode.Plus
                alpha = VIBRANT_CHROME_FLOOR
            }
            val dodge = obtainGraphicsLayer().apply { blendMode = BlendMode.ColorDodge }
            onDrawWithContent {
                floor.record { this@onDrawWithContent.drawContent() }
                dodge.record { this@onDrawWithContent.drawContent() }
                drawLayer(floor)
                drawLayer(dodge)
            }
        }
    }

/**
 * Adaptive chrome blending for synced lyrics over dynamic artwork meshes.
 * Combines a luminance-scaled additive [BlendMode.Plus] floor with [BlendMode.ColorDodge]
 * so active lyrics stay crisp white on dark meshes (e.g. dark album covers) while still
 * blending naturally with brighter, colorful meshes.
 */
fun Modifier.adaptiveLyricChrome(
    enabled: Boolean,
    backdropLuminance: () -> Float,
): Modifier =
    if (!enabled || !BlendMode.ColorDodge.isSupported()) {
        this
    } else {
        drawWithCache {
            val floor = obtainGraphicsLayer().apply {
                blendMode = BlendMode.Plus
            }
            val dodge = obtainGraphicsLayer().apply {
                blendMode = BlendMode.ColorDodge
            }
            onDrawWithContent {
                val luma = backdropLuminance().coerceIn(0f, 1f)
                val darkness = ((0.32f - luma) / 0.28f).coerceIn(0f, 1f)
                floor.alpha = 0.14f + darkness * 0.56f
                val brightness = ((luma - 0.35f) / 0.45f).coerceIn(0f, 1f)
                dodge.alpha = 0.76f - brightness * 0.14f

                floor.record { this@onDrawWithContent.drawContent() }
                dodge.record { this@onDrawWithContent.drawContent() }
                drawLayer(floor)
                drawLayer(dodge)
            }
        }
    }

/**
 * Computes average relative luminance (0f..1f) from a small [ImageBitmap] such as the
 * 32x32 artwork mesh, striding larger bitmaps to stay well within a single frame budget.
 */
fun computeImageLuminance(bitmap: ImageBitmap?): Float? {
    val bmp = bitmap?.asAndroidBitmap() ?: return null
    val w = bmp.width
    val h = bmp.height
    if (w <= 0 || h <= 0) return null
    val stepX = (w / 16).coerceAtLeast(1)
    val stepY = (h / 16).coerceAtLeast(1)
    var sum = 0.0
    var count = 0
    var y = 0
    while (y < h) {
        var x = 0
        while (x < w) {
            val px = bmp.getPixel(x, y)
            val r = ((px ushr 16) and 0xFF) / 255f
            val g = ((px ushr 8) and 0xFF) / 255f
            val b = (px and 0xFF) / 255f
            sum += 0.2126f * r + 0.7152f * g + 0.0722f * b
            count++
            x += stepX
        }
        y += stepY
    }
    return if (count > 0) (sum / count).toFloat().coerceIn(0f, 1f) else null
}

fun computeGradientLuminance(colors: List<Color>): Float {
    if (colors.isEmpty()) return 0.12f
    var sum = 0f
    for (c in colors) {
        sum += 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    }
    return (sum / colors.size).coerceIn(0f, 1f)
}

private val fullBlurCache = LruCache<String, ImageBitmap>(8)

/**
 * Pre-blurs a 128px copy of the cover artwork once on [Dispatchers.IO] so
 * crossfading to full-cover blur on Lyrics/Queue runs at 120 Hz with zero
 * per-frame Modifier.blur overhead.
 */
@Composable
fun rememberPreBlurredArtworkBackdrop(
    artworkUrl: String?,
): ImageBitmap? {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = artworkUrl?.let { fullBlurCache.get(it) },
        key1 = artworkUrl,
    ) {
        if (artworkUrl.isNullOrBlank()) {
            value = null
            return@produceState
        }
        fullBlurCache.get(artworkUrl)?.let {
            value = it
            return@produceState
        }
        val blurred = withContext(Dispatchers.IO) {
            runCatching {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(128, 128)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request)
                val raw = result.image?.toBitmap() ?: return@runCatching null
                val soft = raw.copy(Bitmap.Config.ARGB_8888, true) ?: return@runCatching null
                val radius = (min(soft.width, soft.height) / 12).coerceAtLeast(2)
                repeat(3) {
                    fastBoxBlurInPlace(soft, radius)
                }
                soft.asImageBitmap()
            }.getOrNull()
        }
        if (blurred != null) {
            fullBlurCache.put(artworkUrl, blurred)
        }
        value = blurred
    }
    return bitmap
}

/**
 * Unified player backdrop with smooth color & section transition rules across
 * both Default and Classic player styles, and both Full-Bleed and Card art modes:
 * - [DefaultPlayerTheme.MESH]: Seam-anchored 32x32 [ArtworkMeshBackdrop] on main view,
 *   crossfading (`360ms`) to [FullArtworkBlurBackdrop] when Lyrics or Queue opens
 *   (if [blurOnOverlay] is true), holding the mesh at `alpha = 1f` until the blur
 *   reaches `1f` so there is no dark dip.
 * - [DefaultPlayerTheme.LEGACY]: Four quantised drifting radial-gradient blobs across
 *   Main, Lyrics, and Queue (never crossfading to blurred cover).
 * - [DefaultPlayerTheme.SIMPLE]: Pre-blurred 128px [FullArtworkBlurBackdrop] across all views.
 * - Full-screen Spotify Canvas ([spotifyCanvasActive]): Canvas owns the main view, and
 *   crossfades to [FullArtworkBlurBackdrop] when Lyrics or Queue opens.
 */
@Composable
fun DefaultPlayerBackdrop(
    artworkUrl: String?,
    gradientColors: List<Color>,
    p: () -> Float,
    theme: DefaultPlayerTheme = DefaultPlayerTheme.MESH,
    seamY: () -> Float = { 0f },
    overlayOpen: Boolean = false,
    blurOnOverlay: Boolean = true,
    vibranceMultiplier: Float = 1.0f,
    fadeDurationMs: Int = 900,
    reduceMotion: Boolean = false,
    trackKey: Any? = artworkUrl,
    canvasFrame: android.graphics.Bitmap? = null,
    spotifyCanvasActive: Boolean = false,
    precomputedMesh: ImageBitmap? = null,
    modifier: Modifier = Modifier,
) {
    val blurredCover = rememberPreBlurredArtworkBackdrop(
        artworkUrl = artworkUrl,
    )

    val legacyMeshBackdrop = !spotifyCanvasActive && theme == DefaultPlayerTheme.LEGACY
    val artworkMeshBackdrop = theme == DefaultPlayerTheme.MESH
    val shouldShowBlur = !legacyMeshBackdrop &&
        blurredCover != null &&
        (!spotifyCanvasActive || overlayOpen) &&
        (!artworkMeshBackdrop || (overlayOpen && blurOnOverlay))

    val fullArtworkBackdropAlpha by animateFloatAsState(
        targetValue = if (shouldShowBlur) 1f else 0f,
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "defaultBackdropBlurCrossfade",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FallbackBackdropColor),
    ) {
        if (legacyMeshBackdrop) {
            LegacyMeshGradientBackdrop(
                paletteColors = gradientColors,
                trackKey = trackKey,
                reduceMotion = reduceMotion,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - fullArtworkBackdropAlpha },
            )
        }
        if (artworkMeshBackdrop) {
            val mesh = precomputedMesh ?: rememberArtworkMesh(
                artworkUrl = artworkUrl,
                vibranceMultiplier = vibranceMultiplier,
                canvasFrame = canvasFrame,
            )
            ArtworkMeshBackdrop(
                mesh = mesh,
                seamY = seamY,
                fadeDurationMs = fadeDurationMs,
                isLiveCanvas = canvasFrame != null,
                reduceMotion = reduceMotion,
                alpha = {
                    if (spotifyCanvasActive || fullArtworkBackdropAlpha >= 1f) 0f else 1f
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (fullArtworkBackdropAlpha > 0f && blurredCover != null) {
            FullArtworkBlurBackdrop(
                blurredCover = blurredCover,
                reduceMotion = reduceMotion,
                alpha = { fullArtworkBackdropAlpha },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

private val LegacyFallbackColors = listOf(
    Color(0xFF3A1C71),
    Color(0xFFD76D77),
    Color(0xFF2B5876),
    Color(0xFFFFAF7B),
)

private const val LEGACY_BLOB_ALPHA = 0.85f
private const val LEGACY_DRIFT_RADIANS = 2.4f
private const val LEGACY_FADE_CURVE_STOPS = 12

@Composable
private fun LegacyMeshGradientBackdrop(
    paletteColors: List<Color>,
    trackKey: Any?,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier,
) {
    val tuned = remember(paletteColors) {
        (paletteColors.ifEmpty { LegacyFallbackColors } + LegacyFallbackColors)
            .take(4)
            .map { it.legacyTuned() }
    }
    val colorSpec = if (reduceMotion) snap<Color>() else tween<Color>(durationMillis = 1400)
    val animatedColors = tuned.mapIndexed { index, color ->
        animateColorAsState(color, colorSpec, label = "legacyMeshColor$index")
    }
    val baseColor by animateColorAsState(
        targetValue = tuned.first().legacyDimmed(),
        animationSpec = colorSpec,
        label = "legacyMeshBase",
    )

    val phase = remember { Animatable(0f) }
    LaunchedEffect(trackKey, reduceMotion) {
        if (reduceMotion) {
            phase.snapTo(0f)
        } else {
            phase.animateTo(
                targetValue = phase.value + LEGACY_DRIFT_RADIANS,
                animationSpec = tween(durationMillis = 8_000, easing = FastOutSlowInEasing),
            )
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .graphicsLayer {
                scaleX = 1.3f
                scaleY = 1.3f
            }
            .background(baseColor)
            .blur(64.dp),
    ) {
        val anchors = listOf(
            Offset(0.20f, 0.25f),
            Offset(0.80f, 0.20f),
            Offset(0.75f, 0.80f),
            Offset(0.25f, 0.75f),
        )
        val speeds = listOf(1f, -0.7f, 0.85f, -1.15f)
        val drift = phase.value

        animatedColors.forEachIndexed { index, slot ->
            val color = slot.value
            val anchor = anchors[index]
            val center = Offset(
                x = (anchor.x + 0.16f * cos(drift * speeds[index] + index * 1.7f)) * size.width,
                y = (anchor.y + 0.16f * sin(drift * speeds[index] * 0.9f + index * 2.3f)) * size.height,
            )
            val radius = size.maxDimension * 0.62f
            drawCircle(
                brush = Brush.radialGradient(
                    colorStops = Array(LEGACY_FADE_CURVE_STOPS + 1) { i ->
                        val t = i / LEGACY_FADE_CURVE_STOPS.toFloat()
                        val smooth = t * t * t * (t * (t * 6f - 15f) + 10f)
                        t to color.copy(alpha = LEGACY_BLOB_ALPHA * (1f - smooth))
                    },
                    center = center,
                    radius = radius,
                ),
                radius = radius,
                center = center,
            )
        }

        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.10f),
                    Color.Black.copy(alpha = 0.38f),
                ),
            ),
        )
    }
}

private fun Color.legacyTuned(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[1] = (hsl[1] * 1.35f).coerceAtMost(1f)
    hsl[2] = hsl[2].coerceIn(0.28f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsl))
}

private fun Color.legacyDimmed(): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(toArgb(), hsl)
    hsl[2] = 0.12f
    return Color(ColorUtils.HSLToColor(hsl))
}

/**
 * Clean-room 2-pass separable box blur for small (<= 128px) ARGB_8888 bitmaps.
 */
private fun fastBoxBlurInPlace(bitmap: Bitmap, radius: Int) {
    val r = radius.coerceIn(1, 32)
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 1 || h <= 1) return

    val pixels = IntArray(w * h)
    val temp = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

    val window = r * 2 + 1

    // Run two box-blur passes to approximate a smooth Gaussian blur
    repeat(2) {
        // Horizontal pass: pixels -> temp
        for (y in 0 until h) {
            val rowOffset = y * w
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -r..r) {
                val px = pixels[rowOffset + i.coerceIn(0, w - 1)]
                aSum += (px ushr 24) and 0xFF
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }

            for (x in 0 until w) {
                temp[rowOffset + x] =
                    ((aSum / window) shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)

                val outIdx = max(0, x - r)
                val inIdx = min(w - 1, x + r + 1)
                val outPx = pixels[rowOffset + outIdx]
                val inPx = pixels[rowOffset + inIdx]

                aSum += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }

        // Vertical pass: temp -> pixels
        for (x in 0 until w) {
            var aSum = 0
            var rSum = 0
            var gSum = 0
            var bSum = 0

            for (i in -r..r) {
                val px = temp[i.coerceIn(0, h - 1) * w + x]
                aSum += (px ushr 24) and 0xFF
                rSum += (px ushr 16) and 0xFF
                gSum += (px ushr 8) and 0xFF
                bSum += px and 0xFF
            }

            for (y in 0 until h) {
                pixels[y * w + x] =
                    ((aSum / window) shl 24) or
                    ((rSum / window) shl 16) or
                    ((gSum / window) shl 8) or
                    (bSum / window)

                val outIdx = max(0, y - r)
                val inIdx = min(h - 1, y + r + 1)
                val outPx = temp[outIdx * w + x]
                val inPx = temp[inIdx * w + x]

                aSum += ((inPx ushr 24) and 0xFF) - ((outPx ushr 24) and 0xFF)
                rSum += ((inPx ushr 16) and 0xFF) - ((outPx ushr 16) and 0xFF)
                gSum += ((inPx ushr 8) and 0xFF) - ((outPx ushr 8) and 0xFF)
                bSum += (inPx and 0xFF) - (outPx and 0xFF)
            }
        }
    }

    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}
