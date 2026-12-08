package pushkar.chorus.music.ui.player

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import pushkar.chorus.music.constants.DefaultPlayerTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSupported
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.platform.LocalContext
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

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
 * Default player backdrop with smooth color & section transition rules:
 * - [DefaultPlayerTheme.MESH]: Seam-anchored 32x32 [ArtworkMeshBackdrop] on main view,
 *   crossfading (`360ms`) to [FullArtworkBlurBackdrop] when Lyrics or Queue opens
 *   (if [blurOnOverlay] is true), holding the mesh at `alpha = 1f` until the blur
 *   reaches `1f` so there is no dark dip.
 * - [DefaultPlayerTheme.LEGACY]: 4-blob [MeshGradientBackground] across all views.
 * - [DefaultPlayerTheme.SIMPLE]: Pre-blurred 128px [FullArtworkBlurBackdrop] across all views.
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
    modifier: Modifier = Modifier,
) {
    val shouldPrepareBlur = theme == DefaultPlayerTheme.SIMPLE ||
        (theme == DefaultPlayerTheme.MESH && blurOnOverlay)
    val blurredCover = rememberPreBlurredArtworkBackdrop(
        artworkUrl = if (shouldPrepareBlur) artworkUrl else null,
    )

    val fullArtworkBackdropAlpha by animateFloatAsState(
        targetValue = when {
            theme == DefaultPlayerTheme.SIMPLE && blurredCover != null -> 1f
            theme == DefaultPlayerTheme.MESH && blurOnOverlay && overlayOpen && blurredCover != null -> 1f
            else -> 0f
        },
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "defaultBackdropBlurCrossfade",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(FallbackBackdropColor),
    ) {
        when (theme) {
            DefaultPlayerTheme.LEGACY -> {
                val meshPalette = rememberArtworkMeshPalette(
                    imageUrl = artworkUrl,
                    canvasFrame = canvasFrame,
                )
                MeshGradientBackground(
                    palette = meshPalette,
                    trackKey = trackKey,
                    modifier = Modifier.fillMaxSize(),
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = p().coerceIn(0f, 1f) * 0.12f }
                        .background(Color.Black),
                )
            }

            DefaultPlayerTheme.MESH, DefaultPlayerTheme.SIMPLE -> {
                val mesh = rememberArtworkMesh(
                    artworkUrl = if (theme == DefaultPlayerTheme.MESH) artworkUrl else null,
                    vibranceMultiplier = vibranceMultiplier,
                    canvasFrame = if (theme == DefaultPlayerTheme.MESH) canvasFrame else null,
                )
                if (theme == DefaultPlayerTheme.MESH) {
                    ArtworkMeshBackdrop(
                        mesh = mesh,
                        seamY = seamY,
                        fadeDurationMs = fadeDurationMs,
                        reduceMotion = reduceMotion,
                        alpha = { if (fullArtworkBackdropAlpha >= 1f) 0f else 1f },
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
    }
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
