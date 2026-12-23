package pushkar.chorus.music.ui.screens.lockscreen

import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.rememberPreference
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Immutable
data class LockscreenArtworkPalette(
    val vibrant: Color,
    val lightVibrant: Color,
    val muted: Color,
    val dominant: Color,
    val darkBase: Color,
    val aodAccent: Color,
    val backdropKey: String? = null,
)

private val DefaultLockscreenPalette = LockscreenArtworkPalette(
    vibrant = Color(0xFF7C8CFF),
    lightVibrant = Color(0xFFB4C0FF),
    muted = Color(0xFF4A4E69),
    dominant = Color(0xFF242430),
    darkBase = Color(0xFF0A0A0E),
    aodAccent = Color(0xFFB8C2F2),
    backdropKey = null,
)

private val lockscreenPaletteCache = LruCache<String, LockscreenArtworkPalette>(64)
private val lockscreenBackdropBitmapCache = LruCache<String, Bitmap>(24)

fun getCachedLockscreenBackdropBitmap(key: String?): Bitmap? {
    if (key.isNullOrBlank()) return null
    val bmp = lockscreenBackdropBitmapCache.get(key) ?: return null
    return if (bmp.isRecycled) null else bmp
}

private fun cacheKey(trackId: String?, artworkUrl: String?): String? {
    val idPart = trackId?.takeIf { it.isNotBlank() }
    val urlPart = artworkUrl?.takeIf { it.isNotBlank() }
    return when {
        idPart != null && urlPart != null -> "$idPart|$urlPart"
        idPart != null -> idPart
        urlPart != null -> urlPart
        else -> null
    }
}

/**
 * Clamps an extracted accent color to a readable, AMOLED-friendly luminance range
 * so AOD typography and icons stay crisp on #000000 without excessive pixel wear.
 */
fun clampAodLuminance(color: Color): Color {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(color.toArgb(), hsl)
    hsl[1] = hsl[1].coerceIn(0.28f, 0.80f)
    hsl[2] = hsl[2].coerceIn(0.60f, 0.78f)
    return Color(ColorUtils.HSLToColor(hsl)).copy(alpha = 0.88f)
}

private fun createSmoothFrostedBackdrop(source: Bitmap): Bitmap {
    // Two-pass filtered downscale -> upscale eliminates JPEG/codec block noise inside clock refraction
    val down = Bitmap.createScaledBitmap(source, 84, 84, true)
    return try {
        Bitmap.createScaledBitmap(down, 256, 256, true)
    } finally {
        if (down !== source) {
            down.recycle()
        }
    }
}

private fun extractLockscreenPaletteFromBitmap(bitmap: Bitmap): LockscreenArtworkPalette {
    val palette = Palette.from(bitmap)
        .maximumColorCount(24)
        .generate()

    val dominantInt = palette.dominantSwatch?.rgb ?: palette.getDominantColor(0xFF242430.toInt())
    val vibrantInt = palette.vibrantSwatch?.rgb
        ?: palette.lightVibrantSwatch?.rgb
        ?: palette.darkVibrantSwatch?.rgb
        ?: dominantInt
    val lightVibrantInt = palette.lightVibrantSwatch?.rgb
        ?: palette.vibrantSwatch?.rgb
        ?: palette.lightMutedSwatch?.rgb
        ?: vibrantInt
    val mutedInt = palette.mutedSwatch?.rgb
        ?: palette.darkMutedSwatch?.rgb
        ?: dominantInt
    val darkMutedInt = palette.darkMutedSwatch?.rgb
        ?: palette.darkVibrantSwatch?.rgb
        ?: 0xFF0B0B10.toInt()

    val vibrant = Color(vibrantInt)
    val lightVibrant = Color(lightVibrantInt)
    val muted = Color(mutedInt)
    val dominant = Color(dominantInt)
    val darkBase = Color(darkMutedInt).let { base ->
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(base.toArgb(), hsl)
        hsl[2] = hsl[2].coerceAtMost(0.16f)
        Color(ColorUtils.HSLToColor(hsl))
    }

    val aodSource = palette.lightVibrantSwatch?.rgb?.let { Color(it) }
        ?: palette.vibrantSwatch?.rgb?.let { Color(it) }
        ?: dominant

    return LockscreenArtworkPalette(
        vibrant = vibrant,
        lightVibrant = lightVibrant,
        muted = muted,
        dominant = dominant,
        darkBase = darkBase,
        aodAccent = clampAodLuminance(aodSource),
    )
}

@Composable
fun rememberLockscreenPalette(
    trackId: String?,
    artworkUrl: String?,
    isAodActive: Boolean = false,
    canvasFrame: Bitmap? = null,
): LockscreenArtworkPalette {
    val context = LocalContext.current
    val colorScheme = MaterialTheme.colorScheme
    val isNothing = MaterialTheme.isNothingTheme
    val monochromeMode by rememberPreference(MonochromeModeKey, defaultValue = false)
    val disableDynamicExtraction = isNothing || monochromeMode
    val fallbackPalette = remember(colorScheme, isNothing) {
        if (isNothing) {
            LockscreenArtworkPalette(
                vibrant = Color.White,
                lightVibrant = Color.White,
                muted = Color(0xFF9A9AA4),
                dominant = Color(0xFF141416),
                darkBase = Color.Black,
                aodAccent = Color.White.copy(alpha = 0.86f),
                backdropKey = null,
            )
        } else {
            LockscreenArtworkPalette(
                vibrant = colorScheme.primary,
                lightVibrant = colorScheme.primary,
                muted = colorScheme.secondary,
                dominant = colorScheme.surfaceContainer,
                darkBase = colorScheme.surface,
                aodAccent = colorScheme.primary,
                backdropKey = null,
            )
        }
    }

    if (disableDynamicExtraction) {
        return fallbackPalette
    }

    val key = remember(trackId, artworkUrl) { cacheKey(trackId, artworkUrl) }
    val cached = remember(key) { key?.let(lockscreenPaletteCache::get) }
    var targetPalette by remember(key, fallbackPalette) {
        mutableStateOf(cached ?: fallbackPalette)
    }

    LaunchedEffect(key, artworkUrl, fallbackPalette) {
        if (key == null || artworkUrl.isNullOrBlank()) {
            targetPalette = fallbackPalette
            return@LaunchedEffect
        }
        val hit = lockscreenPaletteCache.get(key)
        val bitmapHit = lockscreenBackdropBitmapCache.get(key)?.takeIf { !it.isRecycled }
        if (hit != null && bitmapHit != null) {
            targetPalette = if (hit.backdropKey == key) hit else hit.copy(backdropKey = key)
            return@LaunchedEffect
        }

        val extracted = withContext(Dispatchers.IO) {
            try {
                val request = ImageRequest.Builder(context)
                    .data(artworkUrl)
                    .size(384)
                    .allowHardware(false)
                    .build()
                val result = SingletonImageLoader.get(context).execute(request)
                val bitmap = (result as? SuccessResult)?.image?.toBitmap() ?: return@withContext null
                withContext(Dispatchers.Default) {
                    val frostedBackdrop = createSmoothFrostedBackdrop(bitmap)
                    lockscreenBackdropBitmapCache.put(key, frostedBackdrop)
                    (hit ?: extractLockscreenPaletteFromBitmap(bitmap)).copy(backdropKey = key)
                }
            } catch (_: Exception) {
                null
            }
        }

        if (extracted != null) {
            lockscreenPaletteCache.put(key, extracted)
            if (canvasFrame == null || canvasFrame.isRecycled || isAodActive) {
                targetPalette = extracted
            }
        } else if (hit != null && (canvasFrame == null || canvasFrame.isRecycled || isAodActive)) {
            targetPalette = hit
        }
    }

    LaunchedEffect(key, canvasFrame, isAodActive) {
        if (key == null || isAodActive || canvasFrame == null || canvasFrame.isRecycled) {
            if (key != null) {
                lockscreenPaletteCache.get(key)?.let { targetPalette = it }
            }
            return@LaunchedEffect
        }
        val liveExtracted = withContext(Dispatchers.Default) {
            runCatching {
                val w = canvasFrame.width
                val h = canvasFrame.height
                if (w <= 0 || h <= 0) return@runCatching null
                val c = canvasFrame.getPixel(w / 2, h / 2)
                val maxCh = maxOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
                val corner = canvasFrame.getPixel(0, 0)
                val maxCorner = maxOf((corner shr 16) and 0xFF, (corner shr 8) and 0xFF, corner and 0xFF)
                if (maxCh <= 2 && maxCorner <= 2) return@runCatching null
                val liveKey = "${key}_live"
                val frostedBackdrop = createSmoothFrostedBackdrop(canvasFrame)
                lockscreenBackdropBitmapCache.put(liveKey, frostedBackdrop)
                extractLockscreenPaletteFromBitmap(canvasFrame).copy(backdropKey = liveKey)
            }.getOrNull()
        }
        if (liveExtracted != null) {
            targetPalette = liveExtracted
        }
    }

    val colorSpec: AnimationSpec<Color> = remember(isAodActive) {
        if (isAodActive) snap() else tween(durationMillis = 450)
    }

    val vibrant by animateColorAsState(targetPalette.vibrant, colorSpec, label = "lsVibrant")
    val lightVibrant by animateColorAsState(targetPalette.lightVibrant, colorSpec, label = "lsLightVibrant")
    val muted by animateColorAsState(targetPalette.muted, colorSpec, label = "lsMuted")
    val dominant by animateColorAsState(targetPalette.dominant, colorSpec, label = "lsDominant")
    val darkBase by animateColorAsState(targetPalette.darkBase, colorSpec, label = "lsDarkBase")
    val aodAccent by animateColorAsState(targetPalette.aodAccent, colorSpec, label = "lsAodAccent")

    return LockscreenArtworkPalette(
        vibrant = vibrant,
        lightVibrant = lightVibrant,
        muted = muted,
        dominant = dominant,
        darkBase = darkBase,
        aodAccent = aodAccent,
        backdropKey = targetPalette.backdropKey,
    )
}
