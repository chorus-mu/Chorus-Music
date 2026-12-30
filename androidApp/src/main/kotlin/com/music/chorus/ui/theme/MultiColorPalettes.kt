package pushkar.chorus.music.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils

data class MultiColorThemePreset(
    val id: String,
    val name: String,
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val angleDegrees: Float = 135f,
)

val MultiColorPresets: List<MultiColorThemePreset> = listOf(
    MultiColorThemePreset(
        id = "blurple_dusk",
        name = "Blurple Dusk",
        primary = Color(0xFF5865F2),
        secondary = Color(0xFFEB459E),
        tertiary = Color(0xFFFEE75C),
    ),
    MultiColorThemePreset(
        id = "cyber_neon",
        name = "Cyberpunk",
        primary = Color(0xFFFF1B6B),
        secondary = Color(0xFF9B5DE5),
        tertiary = Color(0xFF45CAFF),
    ),
    MultiColorThemePreset(
        id = "cosmic_space",
        name = "Deep Space",
        primary = Color(0xFF40C9FF),
        secondary = Color(0xFF7B2CBF),
        tertiary = Color(0xFFE81CFF),
    ),
    MultiColorThemePreset(
        id = "sunset_candy",
        name = "Sunset Candy",
        primary = Color(0xFFFF0F7B),
        secondary = Color(0xFFF89B29),
        tertiary = Color(0xFFFFD166),
    ),
    MultiColorThemePreset(
        id = "lavender_dream",
        name = "Lavender Dream",
        primary = Color(0xFF696EFF),
        secondary = Color(0xFFB388EB),
        tertiary = Color(0xFFF8ACFF),
    ),
    MultiColorThemePreset(
        id = "mint_aurora",
        name = "Mint Aurora",
        primary = Color(0xFF00FF87),
        secondary = Color(0xFF00B4D8),
        tertiary = Color(0xFF60EFFF),
    ),
    MultiColorThemePreset(
        id = "crimson_midnight",
        name = "Crimson Night",
        primary = Color(0xFFED4245),
        secondary = Color(0xFFB5179E),
        tertiary = Color(0xFF3A0CA3),
    ),
    MultiColorThemePreset(
        id = "ocean_chroma",
        name = "Ocean Chroma",
        primary = Color(0xFF0077B6),
        secondary = Color(0xFF00F5D4),
        tertiary = Color(0xFF7209B7),
    ),
    MultiColorThemePreset(
        id = "cotton_cloud",
        name = "Cotton Cloud",
        primary = Color(0xFFFFAFCC),
        secondary = Color(0xFFBDE0FE),
        tertiary = Color(0xFFCDB4DB),
    ),
    MultiColorThemePreset(
        id = "solar_flare",
        name = "Solar Flare",
        primary = Color(0xFFFF4D00),
        secondary = Color(0xFFFF9E00),
        tertiary = Color(0xFFFF006E),
    ),
)

const val DEFAULT_MULTI_COLOR_PRESET_ID = "cyber_neon"
const val DEFAULT_MULTI_COLOR_INTENSITY = 0.22f

val LocalMultiColorTheme = staticCompositionLocalOf<MultiColorThemePreset?> { null }
val LocalGradientWashPreset = staticCompositionLocalOf<MultiColorThemePreset?> { null }
val LocalMultiColorIntensity = staticCompositionLocalOf { DEFAULT_MULTI_COLOR_INTENSITY }

fun findMultiColorPreset(id: String?): MultiColorThemePreset =
    MultiColorPresets.firstOrNull { it.id == id } ?: MultiColorPresets.first { it.id == DEFAULT_MULTI_COLOR_PRESET_ID }

fun buildCustomColorPreset(
    primary: Color,
    secondary: Color?,
    tertiary: Color?,
): MultiColorThemePreset? {
    if (secondary == null && tertiary == null) return null
    val resolvedSecondary = secondary ?: primary
    val resolvedTertiary = tertiary ?: resolvedSecondary
    return MultiColorThemePreset(
        id = "custom_blend",
        name = "Custom Blend",
        primary = primary,
        secondary = resolvedSecondary,
        tertiary = resolvedTertiary,
    )
}

fun seedToGradientPreset(seed: Color, darkTheme: Boolean): MultiColorThemePreset {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(seed.toArgb(), hsl)
    val baseHue = ((hsl[0] % 360f) + 360f) % 360f
    val sat = hsl[1].coerceIn(0.45f, 0.82f)
    val light = if (darkTheme) 0.52f else 0.46f
    val p = Color.hsl(baseHue, sat, light)
    val s = Color.hsl((baseHue + 48f) % 360f, (sat * 0.92f).coerceIn(0.42f, 0.78f), light)
    val t = Color.hsl((baseHue + 125f) % 360f, (sat * 0.88f).coerceIn(0.40f, 0.76f), light)
    return MultiColorThemePreset(
        id = "single_seed_wash",
        name = "Selected Color",
        primary = p,
        secondary = s,
        tertiary = t,
    )
}

private fun bestOnColor(background: Color): Color {
    val bgArgb = background.toArgb()
    val blackContrast = ColorUtils.calculateContrast(Color.Black.toArgb(), bgArgb)
    val whiteContrast = ColorUtils.calculateContrast(Color.White.toArgb(), bgArgb)
    return if (whiteContrast >= blackContrast) Color.White else Color.Black
}

private fun ensureContrastAccent(raw: Color, isDark: Boolean): Color {
    val surfaceArgb = (if (isDark) Color(0xFF0E0E13) else Color(0xFFFBF9FF)).toArgb()
    if (ColorUtils.calculateContrast(raw.toArgb(), surfaceArgb) >= 4.5) return raw
    val target = if (isDark) Color.White else Color.Black
    for (step in 1..10) {
        val candidate = lerp(raw, target, step * 0.08f)
        if (ColorUtils.calculateContrast(candidate.toArgb(), surfaceArgb) >= 4.5) return candidate
    }
    return lerp(raw, target, 0.5f)
}

fun ColorScheme.withMultiColorAccents(
    preset: MultiColorThemePreset,
    isDark: Boolean,
): ColorScheme {
    val p = ensureContrastAccent(preset.primary, isDark)
    val s = ensureContrastAccent(preset.secondary, isDark)
    val t = ensureContrastAccent(preset.tertiary, isDark)

    val pContainer = if (isDark) lerp(Color(0xFF14141B), preset.primary, 0.30f) else lerp(Color.White, preset.primary, 0.20f)
    val sContainer = if (isDark) lerp(Color(0xFF14141B), preset.secondary, 0.28f) else lerp(Color.White, preset.secondary, 0.20f)
    val tContainer = if (isDark) lerp(Color(0xFF14141B), preset.tertiary, 0.26f) else lerp(Color.White, preset.tertiary, 0.20f)

    return copy(
        primary = p,
        onPrimary = bestOnColor(p),
        primaryContainer = pContainer,
        onPrimaryContainer = bestOnColor(pContainer),
        secondary = s,
        onSecondary = bestOnColor(s),
        secondaryContainer = sContainer,
        onSecondaryContainer = bestOnColor(sContainer),
        tertiary = t,
        onTertiary = bestOnColor(t),
        tertiaryContainer = tContainer,
        onTertiaryContainer = bestOnColor(tContainer),
    )
}

val IdleGrayGradientPreset = MultiColorThemePreset(
    id = "idle_gray_wash",
    name = "Neutral Slate",
    primary = Color(0xFF70707C),
    secondary = Color(0xFF4C4C58),
    tertiary = Color(0xFF2E2E38),
)

fun MultiColorThemePreset.backdropBrush(
    isDark: Boolean,
    intensity: Float,
): Brush {
    val alphaScale = if (isDark) {
        (intensity * 1.45f).coerceIn(0.14f, 0.52f)
    } else {
        (intensity * 0.72f).coerceIn(0.06f, 0.28f)
    }
    val neutralBase = if (isDark) Color(0xFF0A0A0F) else Color(0xFFF6F5FA)
    val softPrimary = lerp(primary, neutralBase, if (isDark) 0.04f else 0.12f)
    val softSecondary = lerp(secondary, neutralBase, if (isDark) 0.06f else 0.14f)
    val softTertiary = lerp(tertiary, neutralBase, if (isDark) 0.08f else 0.16f)
    return Brush.linearGradient(
        0.00f to softPrimary.copy(alpha = alphaScale),
        0.34f to softSecondary.copy(alpha = alphaScale * 0.74f),
        0.65f to softTertiary.copy(alpha = alphaScale * 0.40f),
        0.90f to Color.Transparent,
        1.00f to Color.Transparent,
        start = Offset.Zero,
        end = Offset(550f, 1950f),
    )
}

@Composable
fun pageContainerColor(): Color =
    if (LocalGradientWashPreset.current != null) Color.Transparent else MaterialTheme.colorScheme.background

fun MultiColorThemePreset.swatchBrush(): Brush = Brush.linearGradient(
    colors = listOf(primary, secondary, tertiary),
    start = Offset.Zero,
    end = Offset(300f, 160f),
)

/**
 * Subtle gradient tint for floating chrome (Navigation Bar & Mini Player) ONLY when
 * Ambient Gradient Wash is enabled — keeps them harmonious with the page wash while
 * staying crisp and clearly separated above the background.
 */
fun MultiColorThemePreset.chromeWashBrush(
    baseColor: Color,
    isDark: Boolean,
    intensity: Float = DEFAULT_MULTI_COLOR_INTENSITY,
): Brush {
    val alpha = if (isDark) {
        (intensity * 1.05f).coerceIn(0.12f, 0.38f)
    } else {
        (intensity * 0.45f).coerceIn(0.05f, 0.22f)
    }
    return Brush.linearGradient(
        colors = listOf(
            lerp(baseColor, primary, alpha),
            lerp(baseColor, secondary, alpha * 0.85f),
            lerp(baseColor, tertiary, alpha * 0.68f),
        ),
    )
}

/**
 * Distinct complementary gradient for hover pills, selected nav items, chips & FABs
 * (shifted stop order so they blend with — rather than duplicate — the main chrome wash).
 */
fun MultiColorThemePreset.pillWashBrush(
    baseColor: Color,
    isDark: Boolean,
    intensity: Float = DEFAULT_MULTI_COLOR_INTENSITY,
): Brush {
    val alpha = if (isDark) {
        (intensity * 1.35f).coerceIn(0.20f, 0.48f)
    } else {
        (intensity * 0.70f).coerceIn(0.14f, 0.30f)
    }
    return Brush.linearGradient(
        colors = listOf(
            lerp(baseColor, secondary, alpha),
            lerp(baseColor, tertiary, alpha * 0.82f),
            lerp(baseColor, primary, alpha * 0.62f),
        ),
    )
}

/**
 * Subtle, eye-friendly gradient tint for track & component cards so they gently breathe
 * with the active Gradient Wash without feeling loud or harsh on the eyes.
 */
fun MultiColorThemePreset.cardWashBrush(
    baseColor: Color,
    isDark: Boolean,
    intensity: Float = DEFAULT_MULTI_COLOR_INTENSITY,
): Brush {
    val alpha = if (isDark) {
        (intensity * 0.42f).coerceIn(0.05f, 0.14f)
    } else {
        (intensity * 0.25f).coerceIn(0.03f, 0.09f)
    }
    return Brush.linearGradient(
        colors = listOf(
            lerp(baseColor, primary, alpha),
            lerp(baseColor, secondary, alpha * 0.65f),
            lerp(baseColor, tertiary, alpha * 0.35f),
        ),
    )
}

/**
 * Reusable, eye-friendly gradient tint for action buttons across Artist, Album, Playlist,
 * and header rows. Primary buttons (Play) get a richer complementary tint; secondary
 * circular buttons (Radio, Follow, Shuffle) get a softer wash so both stay distinct.
 */
@Composable
fun Modifier.subtleButtonWash(
    baseColor: Color,
    shape: androidx.compose.ui.graphics.Shape = androidx.compose.foundation.shape.CircleShape,
    isPrimary: Boolean = false,
): Modifier {
    val preset = LocalGradientWashPreset.current ?: return this
    if (MaterialTheme.isNothingTheme) return this
    val intensity = LocalMultiColorIntensity.current
    val surface = MaterialTheme.colorScheme.surface
    val isDark = androidx.core.graphics.ColorUtils.calculateLuminance(
        android.graphics.Color.rgb(
            (surface.red * 255).toInt(),
            (surface.green * 255).toInt(),
            (surface.blue * 255).toInt(),
        ),
    ) < 0.5
    val brush = if (isPrimary) {
        preset.pillWashBrush(baseColor = baseColor, isDark = isDark, intensity = (intensity * 1.15f).coerceAtMost(0.62f))
    } else {
        preset.cardWashBrush(baseColor = baseColor, isDark = isDark, intensity = (intensity * 1.35f).coerceAtMost(0.65f))
    }
    return this.background(brush = brush, shape = shape)
}
