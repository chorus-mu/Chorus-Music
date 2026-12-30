package pushkar.chorus.music.ui.theme

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.graphics.Color
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private const val TAU = (2.0 * PI).toFloat()
private const val BINS = 24
private const val SAMPLES = 6000
private const val MIN_ALPHA = 128
private const val MIN_SATURATION = 0.14f
private const val MIN_LIGHTNESS = 0.10f
private const val MAX_LIGHTNESS = 0.94f
private const val MIN_SHARE = 0.01f
private const val MIN_WEIGHT = 25f
private const val SECONDARY_SHARE = 0.02f
private const val SECONDARY_WEIGHT = 10f
private const val SECONDARY_GAP = 3
private const val SECONDARY_HUE = 0.05f
private const val SECONDARY_SPREAD = 0.05f
private const val SECONDARY_VIVID = 0.35f

private const val MIN_ACCENT_SATURATION = 0.60f
private const val MAX_ACCENT_SATURATION = 0.85f
private const val MAX_BITMAP_EDGE = 128

data class Hsla(
    val h: Float,
    val s: Float,
    val l: Float,
    val a: Float = 1f,
) {
    fun toComposeColor(): Color {
        val safeH = if (h.isNaN()) 0f else ((h % 1f) + 1f) % 1f
        val safeS = if (s.isNaN()) 0f else s.coerceIn(0f, 1f)
        val safeL = if (l.isNaN()) 0f else l.coerceIn(0f, 1f)
        val safeA = if (a.isNaN()) 1f else a.coerceIn(0f, 1f)
        val hueDeg = safeH * 360f
        return Color.hsl(
            hue = if (hueDeg >= 360f) 0f else hueDeg,
            saturation = safeS,
            lightness = safeL,
            alpha = safeA,
        )
    }
}

/**
 * Result of a single-pass artwork color extraction:
 * - [primary]: dominant circular-mean hue, or null for greyscale/B&W sleeves.
 * - [secondary]: runner-up hue when a distinct second color family exists.
 * - [meanLightness]: mean lightness across all opaque pixels (tells black sleeves from white ones).
 */
data class CoverPalette(
    val primary: Hsla? = null,
    val secondary: Hsla? = null,
    val meanLightness: Float = 0f,
) {
    /**
     * Resolves the accent color for seeding Material 3 in Dark or Light mode,
     * or null when the artwork is neutral/achromatic (triggers Monochrome style).
     */
    fun toThemeSeedColor(darkTheme: Boolean): Color? {
        val tint = primary ?: return null
        return Hsla(
            h = tint.h,
            s = tint.s.coerceIn(MIN_ACCENT_SATURATION, MAX_ACCENT_SATURATION),
            l = if (darkTheme) 0.44f else 0.50f,
            a = 1f,
        ).toComposeColor()
    }

    /**
     * Derives a cover-faithful 3-tone [MultiColorThemePreset] without bizarre synthetic hue jumps:
     * - [primary]: real dominant hue extracted from the cover.
     * - [secondary]: real runner-up hue from the cover when present, otherwise a gentle analogous +28° shift.
     * - [tertiary]: harmonious deep bridge tone between primary and secondary (never a blind +125°/+240° neon jump).
     */
    fun toMultiColorPreset(darkTheme: Boolean): MultiColorThemePreset? {
        val p = primary ?: return null
        val accentL = if (darkTheme) 0.50f else 0.45f
        val sat = p.s.coerceIn(0.54f, 0.82f)
        val secHsla = secondary
        val secondaryHue = secHsla?.h ?: ((p.h + 28f / 360f) % 1f)
        val secondarySat = (secHsla?.s ?: (sat * 0.88f)).coerceIn(0.46f, 0.80f)

        // Shortest-arc midpoint between primary and secondary hues (with slight depth shift)
        val diff = ((secondaryHue - p.h + 1.5f) % 1f) - 0.5f
        val tertiaryHue = if (secHsla != null) {
            ((p.h + diff * 0.5f) % 1f + 1f) % 1f
        } else {
            ((p.h - 24f / 360f) % 1f + 1f) % 1f
        }
        val tertiarySat = ((sat + secondarySat) * 0.46f).coerceIn(0.38f, 0.72f)
        val tertiaryL = if (darkTheme) 0.36f else 0.34f

        return MultiColorThemePreset(
            id = "dynamic_cover",
            name = "Current Song (Multi)",
            primary = Hsla(p.h, sat, accentL, 1f).toComposeColor(),
            secondary = Hsla(secondaryHue, secondarySat, accentL, 1f).toComposeColor(),
            tertiary = Hsla(tertiaryHue, tertiarySat, tertiaryL, 1f).toComposeColor(),
        )
    }

    /**
     * Derives a pure single-hue tonal [MultiColorThemePreset] (no hue rotation).
     * Used when Dynamic Color Mode is SINGLE so gradients stay strictly monochromatic to the song hue.
     */
    fun toSingleColorPreset(darkTheme: Boolean): MultiColorThemePreset? {
        val p = primary ?: return null
        val sat = p.s.coerceIn(0.55f, 0.84f)
        val baseL = if (darkTheme) 0.52f else 0.46f
        return MultiColorThemePreset(
            id = "dynamic_cover_single",
            name = "Current Song (Single)",
            primary = Hsla(p.h, sat, baseL, 1f).toComposeColor(),
            secondary = Hsla(p.h, (sat * 0.88f).coerceIn(0.42f, 0.78f), (baseL + 0.06f).coerceIn(0.28f, 0.68f), 1f).toComposeColor(),
            tertiary = Hsla(p.h, (sat * 0.76f).coerceIn(0.32f, 0.70f), (baseL - 0.10f).coerceIn(0.20f, 0.58f), 1f).toComposeColor(),
        )
    }

    /**
     * Derives a 2-hue [MultiColorThemePreset] (dominant + real runner-up or gentle +28° analogous shift).
     * Tertiary mirrors secondary so the UI stays strictly dual-tone.
     */
    fun toDualColorPreset(darkTheme: Boolean): MultiColorThemePreset? {
        val p = primary ?: return null
        val accentL = if (darkTheme) 0.50f else 0.45f
        val secondaryHue = secondary?.h ?: ((p.h + 28f / 360f) % 1f)
        val secondarySat = (secondary?.s ?: (p.s * 0.88f)).coerceIn(0.46f, 0.80f)
        val secondaryColor = Hsla(secondaryHue, secondarySat, accentL, 1f).toComposeColor()
        return MultiColorThemePreset(
            id = "dynamic_cover_dual",
            name = "Current Song (Dual)",
            primary = Hsla(p.h, p.s.coerceIn(0.54f, 0.82f), accentL, 1f).toComposeColor(),
            secondary = secondaryColor,
            tertiary = secondaryColor,
        )
    }

    /**
     * Derives a 5-color ambient/glow palette from [primary] and [secondary].
     */
    fun toAmbientColors(fallbackColor: Color): List<Color> {
        val neutral = { light: Float ->
            Hsla(h = 0.06f, s = 0.12f, l = light, a = 1f).toComposeColor()
        }
        val floor = 0.16f
        val tint = primary
            ?: return listOf(
                neutral(floor),
                neutral(floor + 0.025f),
                neutral(floor + 0.05f),
                neutral(floor + 0.015f),
                neutral(floor + 0.04f),
            )

        val accentS = tint.s.coerceIn(MIN_ACCENT_SATURATION, MAX_ACCENT_SATURATION)
        val accentL = 0.44f
        val base = Hsla(
            h = tint.h,
            s = (accentS * 0.9f + 0.04f).coerceIn(0.45f, 0.75f),
            l = (0.40f + (accentL - 0.45f) * 0.5f).coerceIn(0.28f, 0.52f),
            a = 1f,
        )
        val secondColor = secondary?.let { sec ->
            Hsla(
                h = sec.h,
                s = (sec.s * 0.9f).coerceIn(0.40f, 0.72f),
                l = (0.38f + (sec.l - 0.45f) * 0.5f).coerceIn(0.28f, 0.50f),
                a = 1f,
            ).toComposeColor()
        } ?: neutral(floor + 0.03f)

        return listOf(
            base.toComposeColor(),
            base.copy(
                l = (base.l + 0.14f).coerceIn(0.30f, 0.62f),
                s = (base.s - 0.08f).coerceIn(0.40f, 0.75f),
            ).toComposeColor(),
            secondColor,
            base.copy(
                l = (base.l - 0.13f).coerceIn(0.18f, 0.45f),
                s = (base.s + 0.04f).coerceIn(0.45f, 0.80f),
            ).toComposeColor(),
            base.copy(
                h = (base.h + 0.97f) % 1f,
                l = (base.l - 0.16f).coerceIn(0.16f, 0.40f),
                s = (base.s - 0.02f).coerceIn(0.40f, 0.78f),
            ).toComposeColor(),
        ).ifEmpty { listOf(fallbackColor) }
    }

    /**
     * Derives a 3-stop gradient (primary, secondary/complementary, deep shadow) for
     * Player, MiniPlayer, and AlbumGradient.
     */
    fun toGradientColors(fallbackColor: Color): List<Color> {
        val ambient = toAmbientColors(fallbackColor)
        return listOf(ambient[0], ambient[2], ambient[3])
    }
}

object ArtworkPaletteExtractor {

    private class Bin {
        var weight = 0f
        var count = 0f
        var x = 0f
        var y = 0f
        var saturation = 0f
        var lightness = 0f

        fun add(h: Float, s: Float, l: Float, w: Float) {
            val angle = h * TAU
            weight += w
            count += 1f
            x += cos(angle) * w
            y += sin(angle) * w
            saturation += s * w
            lightness += l * w
        }

        fun merge(other: Bin) {
            weight += other.weight
            count += other.count
            x += other.x
            y += other.y
            saturation += other.saturation
            lightness += other.lightness
        }

        fun copy(): Bin = Bin().also { it.merge(this) }

        fun toHsla(): Hsla? {
            if (weight <= 0f) return null
            val angle = atan2(y, x)
            val hue = ((angle % TAU) + TAU) % TAU / TAU
            return Hsla(
                h = if (hue >= 1f) 0f else hue,
                s = (saturation / weight).coerceIn(0f, 1f),
                l = (lightness / weight).coerceIn(0f, 1f),
                a = 1f,
            )
        }
    }

    fun extract(bitmap: Bitmap): CoverPalette {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return CoverPalette()
        }

        var workingBitmap = bitmap
        var needsRecycle = false

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                workingBitmap.config == Bitmap.Config.HARDWARE
            ) {
                workingBitmap = workingBitmap.copy(Bitmap.Config.ARGB_8888, false)
                    ?: return CoverPalette()
                needsRecycle = true
            }

            if (workingBitmap.width > MAX_BITMAP_EDGE || workingBitmap.height > MAX_BITMAP_EDGE) {
                val scale = MAX_BITMAP_EDGE.toFloat() / maxOf(workingBitmap.width, workingBitmap.height)
                val targetW = (workingBitmap.width * scale).toInt().coerceAtLeast(1)
                val targetH = (workingBitmap.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(workingBitmap, targetW, targetH, true)
                if (needsRecycle && workingBitmap !== bitmap) {
                    workingBitmap.recycle()
                }
                workingBitmap = scaled
                needsRecycle = workingBitmap !== bitmap
            }

            val width = workingBitmap.width
            val height = workingBitmap.height
            val pixels = IntArray(width * height)
            workingBitmap.getPixels(pixels, 0, width, 0, 0, width, height)
            return extractFromPixels(pixels)
        } finally {
            if (needsRecycle && workingBitmap !== bitmap && !workingBitmap.isRecycled) {
                workingBitmap.recycle()
            }
        }
    }

    fun extractFromPixels(pixels: IntArray): CoverPalette {
        if (pixels.isEmpty()) return CoverPalette()

        val stride = (pixels.size / SAMPLES).coerceAtLeast(1)
        val bins = Array(BINS) { Bin() }
        var sampled = 0f
        var lightnessSum = 0f

        var i = 0
        while (i < pixels.size) {
            val argb = pixels[i]
            i += stride

            val alpha = (argb ushr 24) and 0xFF
            if (alpha < MIN_ALPHA) continue
            sampled += 1f

            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            val max = maxOf(r, g, b)
            val minVal = minOf(r, g, b)
            val l = (max + minVal) * 0.5f
            lightnessSum += l

            if (max == minVal) continue
            val d = max - minVal
            val s = if (l > 0.5f) d / (2f - max - minVal) else d / (max + minVal)

            if (s < MIN_SATURATION || l < MIN_LIGHTNESS || l > MAX_LIGHTNESS) continue

            val hRaw = when (max) {
                r -> (g - b) / d + (if (g < b) 6f else 0f)
                g -> (b - r) / d + 2f
                else -> (r - g) / d + 4f
            }
            val h = ((hRaw / 6f) % 1f + 1f) % 1f

            val index = min((h * BINS).toInt(), BINS - 1)
            bins[index].add(h, s, l, s * (0.3f + 0.7f * l))
        }

        val meanLightness = if (sampled > 0f) lightnessSum / sampled else 0f

        val peak = (0 until BINS).maxWithOrNull { a, b ->
            score(bins, a).compareTo(score(bins, b))
        }?.takeIf { score(bins, it) >= maxOf(sampled * MIN_SHARE, MIN_WEIGHT) }
            ?: return CoverPalette(meanLightness = meanLightness)

        val primaryCluster = bins[peak].copy().apply {
            merge(bins[(peak + BINS - 1) % BINS])
            merge(bins[(peak + 1) % BINS])
        }
        val primary = primaryCluster.toHsla()

        val runner = (0 until BINS)
            .filter { index ->
                val diff = abs(index - peak)
                val gap = min(diff, BINS - diff)
                gap >= SECONDARY_GAP &&
                    (score(bins, index) >= maxOf(sampled * SECONDARY_SHARE, SECONDARY_WEIGHT) ||
                        vivid(bins, index, sampled))
            }
            .maxWithOrNull { a, b -> score(bins, a).compareTo(score(bins, b)) }

        val secondary = runner
            ?.let { index ->
                bins[index].copy().apply {
                    merge(bins[(index + BINS - 1) % BINS])
                    merge(bins[(index + 1) % BINS])
                }.toHsla()
            }
            ?.takeIf { sec ->
                primary != null &&
                    min(abs(sec.h - primary.h), 1f - abs(sec.h - primary.h)) >= SECONDARY_HUE
            }

        return CoverPalette(
            primary = primary,
            secondary = secondary,
            meanLightness = meanLightness,
        )
    }

    private fun vivid(bins: Array<Bin>, index: Int, sampled: Float): Boolean {
        val cluster = bins[index].copy().apply {
            merge(bins[(index + BINS - 1) % BINS])
            merge(bins[(index + 1) % BINS])
        }
        return cluster.weight > 0f &&
            cluster.count >= sampled * SECONDARY_SPREAD &&
            (cluster.saturation / cluster.weight) >= SECONDARY_VIVID
    }

    private fun score(bins: Array<Bin>, index: Int): Float {
        return bins[index].weight +
            (bins[(index + BINS - 1) % BINS].weight + bins[(index + 1) % BINS].weight) * 0.5f
    }
}
