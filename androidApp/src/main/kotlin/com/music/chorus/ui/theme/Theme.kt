package pushkar.chorus.music.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.ColorUtils
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.rememberDynamicColorScheme

val DefaultThemeColor = Color.Black

private const val THEME_FADE_DURATION_MS = ChorusMotion.COLOR_SWITCH_MS
private val ThemeFadeEasing = ChorusMotion.EaseGlide

@Composable
fun chorusmusicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = true,
    isMonochrome: Boolean = false,
    isNothingTheme: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    coverPalette: CoverPalette? = null,
    multiColorEnabled: Boolean = false,
    multiColorPresetId: String? = null,
    multiColorIntensity: Float = DEFAULT_MULTI_COLOR_INTENSITY,
    gradientWashEnabled: Boolean = false,
    customSecondaryColor: Color? = null,
    customTertiaryColor: Color? = null,
    dynamicSingleColor: Boolean = true,
    dynamicColorMode: String = if (dynamicSingleColor) "SINGLE" else "MULTI",
    content: @Composable () -> Unit,
) {
    val activeMultiColorPreset = remember(
        multiColorEnabled,
        multiColorPresetId,
        coverPalette,
        themeColor,
        customSecondaryColor,
        customTertiaryColor,
        dynamicColorMode,
        darkTheme,
        isNothingTheme,
        isMonochrome,
    ) {
        when {
            isNothingTheme || isMonochrome -> null
            customSecondaryColor != null || customTertiaryColor != null ->
                buildCustomColorPreset(themeColor, customSecondaryColor, customTertiaryColor)
            multiColorEnabled -> findMultiColorPreset(multiColorPresetId)
            coverPalette != null -> when (dynamicColorMode) {
                "DUAL" -> coverPalette.toDualColorPreset(darkTheme)
                "MULTI" -> coverPalette.toMultiColorPreset(darkTheme)
                else -> null
            }
            else -> null
        }
    }

    val activeGradientPreset = remember(
        gradientWashEnabled,
        isNothingTheme,
        isMonochrome,
        activeMultiColorPreset,
        coverPalette,
        dynamicColorMode,
        themeColor,
        darkTheme,
    ) {
        when {
            !gradientWashEnabled || isNothingTheme -> null
            isMonochrome -> IdleGrayGradientPreset
            activeMultiColorPreset != null -> activeMultiColorPreset
            coverPalette != null -> when (dynamicColorMode) {
                "SINGLE" -> coverPalette.toSingleColorPreset(darkTheme) ?: IdleGrayGradientPreset
                "DUAL" -> coverPalette.toDualColorPreset(darkTheme) ?: IdleGrayGradientPreset
                else -> coverPalette.toMultiColorPreset(darkTheme) ?: IdleGrayGradientPreset
            }
            themeColor != DefaultThemeColor -> {
                val hsl = FloatArray(3)
                ColorUtils.colorToHSL(themeColor.toArgb(), hsl)
                val h = ((hsl[0] % 360f) + 360f) % 360f
                val s = hsl[1].coerceIn(0.45f, 0.82f)
                val l = if (darkTheme) 0.52f else 0.46f
                MultiColorThemePreset(
                    id = "single_seed_tonal_wash",
                    name = "Selected Color",
                    primary = Color.hsl(h, s, l),
                    secondary = Color.hsl(h, (s * 0.88f).coerceIn(0.38f, 0.78f), (l + 0.06f).coerceIn(0.28f, 0.68f)),
                    tertiary = Color.hsl(h, (s * 0.76f).coerceIn(0.30f, 0.70f), (l - 0.10f).coerceIn(0.20f, 0.58f)),
                )
            }
            else -> IdleGrayGradientPreset
        }
    }

    val (effectiveSeed, style) = remember(coverPalette, themeColor, darkTheme, isMonochrome, activeMultiColorPreset) {
        if (isMonochrome) {
            Color(0xFF808080) to PaletteStyle.Monochrome
        } else if (activeMultiColorPreset != null) {
            activeMultiColorPreset.primary to PaletteStyle.Expressive
        } else if (coverPalette != null) {
            val extractedSeed = coverPalette.toThemeSeedColor(darkTheme)
            if (extractedSeed == null) {
                Color.Black to PaletteStyle.Monochrome
            } else {
                extractedSeed to PaletteStyle.TonalSpot
            }
        } else {
            val paletteStyle = if (themeColor == DefaultThemeColor) {
                PaletteStyle.Monochrome
            } else {
                PaletteStyle.TonalSpot
            }
            themeColor to paletteStyle
        }
    }

    val baseColorScheme = if (isNothingTheme) {
        val dynamicAccent = coverPalette?.toThemeSeedColor(darkTheme)
        val baseNothing = remember(darkTheme) { nothingColorScheme(darkTheme) }
        remember(baseNothing, dynamicAccent) {
            if (dynamicAccent != null) {
                baseNothing.copy(
                    primary = dynamicAccent,
                    onPrimary = if (darkTheme) Color.Black else Color.White,
                    primaryContainer = dynamicAccent.copy(alpha = 0.22f),
                )
            } else {
                baseNothing
            }
        }
    } else {
        val dynamicScheme = rememberDynamicColorScheme(
            seedColor = effectiveSeed,
            isDark = darkTheme,
            specVersion = ColorSpec.SpecVersion.SPEC_2025,
            style = if (activeMultiColorPreset != null) PaletteStyle.Vibrant else style,
        )
        val secondaryM3Scheme = activeMultiColorPreset?.let { preset ->
            rememberDynamicColorScheme(
                seedColor = preset.secondary,
                isDark = darkTheme,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
                style = PaletteStyle.Vibrant,
            )
        }
        val tertiaryM3Scheme = activeMultiColorPreset?.let { preset ->
            rememberDynamicColorScheme(
                seedColor = preset.tertiary,
                isDark = darkTheme,
                specVersion = ColorSpec.SpecVersion.SPEC_2025,
                style = PaletteStyle.Vibrant,
            )
        }
        remember(dynamicScheme, secondaryM3Scheme, tertiaryM3Scheme, isMonochrome) {
            when {
                isMonochrome -> dynamicScheme.toGrayscaleColorScheme()
                secondaryM3Scheme != null && tertiaryM3Scheme != null -> dynamicScheme.copy(
                    secondary = secondaryM3Scheme.primary,
                    onSecondary = secondaryM3Scheme.onPrimary,
                    secondaryContainer = secondaryM3Scheme.primaryContainer,
                    onSecondaryContainer = secondaryM3Scheme.onPrimaryContainer,
                    tertiary = tertiaryM3Scheme.primary,
                    onTertiary = tertiaryM3Scheme.onPrimary,
                    tertiaryContainer = tertiaryM3Scheme.primaryContainer,
                    onTertiaryContainer = tertiaryM3Scheme.onPrimaryContainer,
                )
                else -> dynamicScheme
            }
        }
    }

    val targetColorScheme = remember(baseColorScheme, pureBlack, darkTheme, isMonochrome, isNothingTheme) {
        if (!isNothingTheme && darkTheme && (pureBlack || isMonochrome)) {
            baseColorScheme.pureBlack(true)
        } else {
            baseColorScheme
        }
    }

    // Smoothly crossfade the entire Material 3 ColorScheme across song, mode, and theme switches.
    val animatedColorScheme = rememberAnimatedColorScheme(targetColorScheme)

    // Keep the Ambient Gradient Wash locked to the resolved Material 3 tokens (never raw pre-M3 HSL)
    // and smoothly animate its 3 stops using ChorusMotion.
    val m3GradientTarget = remember(
        activeGradientPreset,
        targetColorScheme.primary,
        targetColorScheme.secondary,
        targetColorScheme.tertiary,
        isMonochrome,
        dynamicColorMode,
    ) {
        when {
            activeGradientPreset == null -> null
            isMonochrome -> IdleGrayGradientPreset
            activeGradientPreset.id == "idle_gray_wash" -> IdleGrayGradientPreset
            dynamicColorMode == "SINGLE" && activeMultiColorPreset == null -> MultiColorThemePreset(
                id = "m3_single_wash",
                name = "Material 3 Single",
                primary = targetColorScheme.primary,
                secondary = targetColorScheme.primaryContainer,
                tertiary = targetColorScheme.surfaceContainerHighest,
            )
            dynamicColorMode == "DUAL" -> MultiColorThemePreset(
                id = activeGradientPreset.id,
                name = activeGradientPreset.name,
                primary = targetColorScheme.primary,
                secondary = targetColorScheme.secondary,
                tertiary = androidx.compose.ui.graphics.lerp(targetColorScheme.primary, targetColorScheme.secondary, 0.5f),
            )
            else -> MultiColorThemePreset(
                id = activeGradientPreset.id,
                name = activeGradientPreset.name,
                primary = targetColorScheme.primary,
                secondary = targetColorScheme.secondary,
                tertiary = targetColorScheme.tertiary,
            )
        }
    }
    val smoothGradientPreset = m3GradientTarget?.let { target ->
        val p by animateColorAsState(
            targetValue = target.primary,
            animationSpec = tween(ChorusMotion.COLOR_SWITCH_MS, easing = ChorusMotion.EaseGlide),
            label = "gradientWashPrimary",
        )
        val s by animateColorAsState(
            targetValue = target.secondary,
            animationSpec = tween(ChorusMotion.COLOR_SWITCH_MS, easing = ChorusMotion.EaseGlide),
            label = "gradientWashSecondary",
        )
        val t by animateColorAsState(
            targetValue = target.tertiary,
            animationSpec = tween(ChorusMotion.COLOR_SWITCH_MS, easing = ChorusMotion.EaseGlide),
            label = "gradientWashTertiary",
        )
        MultiColorThemePreset(target.id, target.name, p, s, t)
    }

    val nothingTokens = remember(darkTheme) {
        if (darkTheme) NothingDarkTokens else NothingLightTokens
    }

    val nothingBorderSpec = remember(isNothingTheme, nothingTokens) {
        if (isNothingTheme) NothingBorderSpec(nothingTokens.border, nothingTokens.borderWidth) else null
    }

    CompositionLocalProvider(
        LocalIsNothingTheme provides isNothingTheme,
        LocalNothingTokens provides nothingTokens,
        LocalNothingBorderSpec provides nothingBorderSpec,
        LocalMultiColorTheme provides activeMultiColorPreset,
        LocalGradientWashPreset provides smoothGradientPreset,
        LocalMultiColorIntensity provides multiColorIntensity,
    ) {
        MaterialTheme(
            colorScheme = animatedColorScheme,
            typography = if (isNothingTheme) nothingTypography() else AppTypography,
            shapes = if (isNothingTheme) nothingShapes() else MaterialTheme.shapes,
            content = content,
        )
    }
}

@Composable
private fun rememberAnimatedColorScheme(target: ColorScheme): ColorScheme {
    var fromScheme by remember { mutableStateOf(target) }
    var toScheme by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }

    LaunchedEffect(target) {
        if (target == toScheme) return@LaunchedEffect
        fromScheme = lerpColorScheme(fromScheme, toScheme, progress.value)
        toScheme = target
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = THEME_FADE_DURATION_MS, easing = ThemeFadeEasing),
        )
    }

    val fraction = progress.value
    return remember(fromScheme, toScheme, fraction) {
        if (fraction >= 1f) toScheme else lerpColorScheme(fromScheme, toScheme, fraction)
    }
}

private fun lerpColorScheme(from: ColorScheme, to: ColorScheme, fraction: Float): ColorScheme {
    return to.copy(
        primary = lerp(from.primary, to.primary, fraction),
        onPrimary = lerp(from.onPrimary, to.onPrimary, fraction),
        primaryContainer = lerp(from.primaryContainer, to.primaryContainer, fraction),
        onPrimaryContainer = lerp(from.onPrimaryContainer, to.onPrimaryContainer, fraction),
        inversePrimary = lerp(from.inversePrimary, to.inversePrimary, fraction),
        secondary = lerp(from.secondary, to.secondary, fraction),
        onSecondary = lerp(from.onSecondary, to.onSecondary, fraction),
        secondaryContainer = lerp(from.secondaryContainer, to.secondaryContainer, fraction),
        onSecondaryContainer = lerp(from.onSecondaryContainer, to.onSecondaryContainer, fraction),
        tertiary = lerp(from.tertiary, to.tertiary, fraction),
        onTertiary = lerp(from.onTertiary, to.onTertiary, fraction),
        tertiaryContainer = lerp(from.tertiaryContainer, to.tertiaryContainer, fraction),
        onTertiaryContainer = lerp(from.onTertiaryContainer, to.onTertiaryContainer, fraction),
        background = lerp(from.background, to.background, fraction),
        onBackground = lerp(from.onBackground, to.onBackground, fraction),
        surface = lerp(from.surface, to.surface, fraction),
        onSurface = lerp(from.onSurface, to.onSurface, fraction),
        surfaceVariant = lerp(from.surfaceVariant, to.surfaceVariant, fraction),
        onSurfaceVariant = lerp(from.onSurfaceVariant, to.onSurfaceVariant, fraction),
        surfaceTint = lerp(from.surfaceTint, to.surfaceTint, fraction),
        inverseSurface = lerp(from.inverseSurface, to.inverseSurface, fraction),
        inverseOnSurface = lerp(from.inverseOnSurface, to.inverseOnSurface, fraction),
        error = lerp(from.error, to.error, fraction),
        onError = lerp(from.onError, to.onError, fraction),
        errorContainer = lerp(from.errorContainer, to.errorContainer, fraction),
        onErrorContainer = lerp(from.onErrorContainer, to.onErrorContainer, fraction),
        outline = lerp(from.outline, to.outline, fraction),
        outlineVariant = lerp(from.outlineVariant, to.outlineVariant, fraction),
        scrim = lerp(from.scrim, to.scrim, fraction),
        surfaceBright = lerp(from.surfaceBright, to.surfaceBright, fraction),
        surfaceDim = lerp(from.surfaceDim, to.surfaceDim, fraction),
        surfaceContainer = lerp(from.surfaceContainer, to.surfaceContainer, fraction),
        surfaceContainerHigh = lerp(from.surfaceContainerHigh, to.surfaceContainerHigh, fraction),
        surfaceContainerHighest = lerp(from.surfaceContainerHighest, to.surfaceContainerHighest, fraction),
        surfaceContainerLow = lerp(from.surfaceContainerLow, to.surfaceContainerLow, fraction),
        surfaceContainerLowest = lerp(from.surfaceContainerLowest, to.surfaceContainerLowest, fraction),
    )
}

fun ColorScheme.pureBlack(apply: Boolean) =
    if (apply) copy(
        surface = Color.Black,
        background = Color.Black,
        surfaceContainerLowest = Color.Black,
        surfaceContainerLow = Color(0xFF0C0C0C),
        surfaceContainer = Color(0xFF141414),
        surfaceContainerHigh = Color(0xFF1B1B1B),
        surfaceContainerHighest = Color(0xFF222222),
    ) else this

fun ColorScheme.toGrayscaleColorScheme(): ColorScheme {
    fun desaturate(color: Color): Color {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color.toArgb(), hsl)
        hsl[1] = 0f
        return Color(ColorUtils.HSLToColor(hsl)).copy(alpha = color.alpha)
    }
    return copy(
        primary = desaturate(primary),
        onPrimary = desaturate(onPrimary),
        primaryContainer = desaturate(primaryContainer),
        onPrimaryContainer = desaturate(onPrimaryContainer),
        inversePrimary = desaturate(inversePrimary),
        secondary = desaturate(secondary),
        onSecondary = desaturate(onSecondary),
        secondaryContainer = desaturate(secondaryContainer),
        onSecondaryContainer = desaturate(onSecondaryContainer),
        tertiary = desaturate(tertiary),
        onTertiary = desaturate(onTertiary),
        tertiaryContainer = desaturate(tertiaryContainer),
        onTertiaryContainer = desaturate(onTertiaryContainer),
        background = desaturate(background),
        onBackground = desaturate(onBackground),
        surface = desaturate(surface),
        onSurface = desaturate(onSurface),
        surfaceVariant = desaturate(surfaceVariant),
        onSurfaceVariant = desaturate(onSurfaceVariant),
        surfaceTint = desaturate(surfaceTint),
        inverseSurface = desaturate(inverseSurface),
        inverseOnSurface = desaturate(inverseOnSurface),
        outline = desaturate(outline),
        outlineVariant = desaturate(outlineVariant),
        surfaceBright = desaturate(surfaceBright),
        surfaceDim = desaturate(surfaceDim),
        surfaceContainer = desaturate(surfaceContainer),
        surfaceContainerHigh = desaturate(surfaceContainerHigh),
        surfaceContainerHighest = desaturate(surfaceContainerHighest),
        surfaceContainerLow = desaturate(surfaceContainerLow),
        surfaceContainerLowest = desaturate(surfaceContainerLowest),
    )
}

val ColorSaver = object : Saver<Color, Int> {
    override fun restore(value: Int): Color = Color(value)
    override fun SaverScope.save(value: Color): Int = value.toArgb()
}
