package pushkar.chorus.music.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.R

val NothingRed = Color(0xFFD71921)

@Immutable
data class NothingTokens(
    val isDark: Boolean,
    val canvas: Color,
    val surface1: Color,
    val surface2: Color,
    val border: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textMuted: Color,
    val accentRed: Color = NothingRed,
    val cardRadius: Dp = 22.dp,
    val sheetRadius: Dp = 26.dp,
    val pillRadius: Dp = 999.dp,
    val borderWidth: Dp = 1.dp,
)

val NothingDarkTokens = NothingTokens(
    isDark = true,
    canvas = Color(0xFF000000),
    surface1 = Color(0xFF111111),
    surface2 = Color(0xFF1C1C1E),
    border = Color(0xFF2A2A2D),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF8E8E93),
    textMuted = Color(0xFF48484A),
)

val NothingLightTokens = NothingTokens(
    isDark = false,
    canvas = Color(0xFFF4F4F4),
    surface1 = Color(0xFFFFFFFF),
    surface2 = Color(0xFFE8E8EA),
    border = Color(0xFFD4D4D8),
    textPrimary = Color(0xFF000000),
    textSecondary = Color(0xFF636366),
    textMuted = Color(0xFFAEAEB2),
)

object NothingMotion {
    const val FastDurationMs = 180
    const val NormalDurationMs = 260
}

/** Uses Chorus's already-bundled OFL fonts — zero APK bloat. */
object NothingFonts {
    val DotMatrix: FontFamily = FontFamily(Font(R.font.font_dotgothic16, FontWeight.Normal))
    val Sans: FontFamily = FontFamily(Font(R.font.font_inter, FontWeight.Normal))
    val Mono: FontFamily = FontFamily(Font(R.font.font_jetbrains_mono, FontWeight.Normal))
}

object NothingTextStyles {
    val displayHeader = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = 0.08.em,
    )

    val screenTitle = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.07.em,
    )

    val sectionHeader = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.09.em,
    )

    val trackTitle = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 20.sp,
    )

    val body = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    )

    val meta = TextStyle(
        fontFamily = NothingFonts.DotMatrix,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )

    val monoBadge = TextStyle(
        fontFamily = NothingFonts.Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.06.em,
    )

    val monoTimer = TextStyle(
        fontFamily = NothingFonts.Mono,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
    )
}

fun nothingColorScheme(darkTheme: Boolean): ColorScheme {
    return if (darkTheme) {
        darkColorScheme(
            primary = NothingRed,
            onPrimary = Color.White,
            primaryContainer = Color(0xFF3A0A0D),
            onPrimaryContainer = Color(0xFFFFDAD6),
            secondary = Color(0xFFE5E5EA),
            onSecondary = Color.Black,
            secondaryContainer = NothingDarkTokens.surface2,
            onSecondaryContainer = Color.White,
            tertiary = Color(0xFF8E8E93),
            onTertiary = Color.Black,
            background = NothingDarkTokens.canvas,
            onBackground = NothingDarkTokens.textPrimary,
            surface = NothingDarkTokens.canvas,
            onSurface = NothingDarkTokens.textPrimary,
            surfaceVariant = NothingDarkTokens.surface2,
            onSurfaceVariant = NothingDarkTokens.textSecondary,
            surfaceContainerLowest = Color.Black,
            surfaceContainerLow = NothingDarkTokens.surface1,
            surfaceContainer = Color(0xFF151517),
            surfaceContainerHigh = NothingDarkTokens.surface2,
            surfaceContainerHighest = Color(0xFF262629),
            outline = NothingDarkTokens.border,
            outlineVariant = Color(0xFF222225),
        )
    } else {
        lightColorScheme(
            primary = NothingRed,
            onPrimary = Color.White,
            primaryContainer = Color(0xFFFFDAD6),
            onPrimaryContainer = Color(0xFF410002),
            secondary = Color(0xFF1C1C1E),
            onSecondary = Color.White,
            secondaryContainer = NothingLightTokens.surface2,
            onSecondaryContainer = Color.Black,
            tertiary = Color(0xFF636366),
            onTertiary = Color.White,
            background = NothingLightTokens.canvas,
            onBackground = NothingLightTokens.textPrimary,
            surface = NothingLightTokens.canvas,
            onSurface = NothingLightTokens.textPrimary,
            surfaceVariant = NothingLightTokens.surface2,
            onSurfaceVariant = NothingLightTokens.textSecondary,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color(0xFFFAFAFA),
            surfaceContainer = NothingLightTokens.surface1,
            surfaceContainerHigh = NothingLightTokens.surface2,
            surfaceContainerHighest = Color(0xFFDDDDE0),
            outline = NothingLightTokens.border,
            outlineVariant = Color(0xFFE0E0E4),
        )
    }
}

fun nothingShapes(): Shapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

fun nothingTypography(): Typography = AppTypography.copy(
    displayLarge = NothingTextStyles.displayHeader.copy(fontSize = 30.sp, lineHeight = 36.sp),
    displayMedium = NothingTextStyles.displayHeader.copy(fontSize = 26.sp, lineHeight = 32.sp),
    displaySmall = NothingTextStyles.displayHeader,
    headlineLarge = NothingTextStyles.screenTitle.copy(fontSize = 22.sp, lineHeight = 28.sp),
    headlineMedium = NothingTextStyles.screenTitle,
    headlineSmall = NothingTextStyles.screenTitle,
    titleLarge = NothingTextStyles.screenTitle,
    titleMedium = NothingTextStyles.trackTitle,
    titleSmall = NothingTextStyles.sectionHeader,
    bodyLarge = NothingTextStyles.body,
    bodyMedium = NothingTextStyles.body,
    bodySmall = NothingTextStyles.meta,
    labelLarge = NothingTextStyles.monoBadge.copy(fontSize = 12.sp),
    labelMedium = NothingTextStyles.monoBadge,
    labelSmall = NothingTextStyles.monoBadge.copy(fontSize = 10.sp),
)

val LocalIsNothingTheme = staticCompositionLocalOf { false }
val LocalNothingTokens = staticCompositionLocalOf { NothingDarkTokens }

val MaterialTheme.isNothingTheme: Boolean
    @Composable
    @ReadOnlyComposable
    get() = LocalIsNothingTheme.current

val MaterialTheme.nothing: NothingTokens
    @Composable
    @ReadOnlyComposable
    get() = LocalNothingTokens.current
