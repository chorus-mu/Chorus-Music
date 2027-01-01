package pushkar.chorus.music.ui.screens.lockscreen

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextGeometricTransform
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.constants.ClockFaceStyle
import pushkar.chorus.music.constants.LockscreenClockAlignment
import pushkar.chorus.music.constants.LockscreenClockColorMode
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import pushkar.chorus.music.ui.player.LocalDefaultChrome
import pushkar.chorus.music.ui.player.additiveChrome
import pushkar.chorus.music.ui.theme.isNothingTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Resolved color palette for a clock face across Lock Screen and AOD surfaces.
 */
@Immutable
data class ClockFaceColors(
    val primary: Color,
    val secondary: Color,
    val accent: Color,
    val contrastOutline: Color,
    val label: Color,
    val pillBackground: Color,
    val pillContent: Color,
    val dividerAccent: Color,
)

/**
 * Immutable snapshot passed to every registered clock face renderer.
 */
@Immutable
data class ClockFaceRenderContext(
    val hoursDisplay: String,
    val hoursPadded: String,
    val minutes: String,
    val dayFull: String,
    val dayShort: String,
    val dayFullUpper: String = "",
    val dayShortUpper: String = "",
    val dayOfMonthPadded: String,
    val dayOfMonthShort: String,
    val monthShort: String,
    val monthShortUpper: String = "",
    val monthFull: String,
    val monthFullUpper: String,
    val monthNumberShort: String,
    val dateSlashShort: String,
    val classicDateLine: String,
    val nothingDateLine: String = "",
    val nothingDateUpper: String = "",
    val subTimeLabel: String,
    val amPmUpper: String = "",
    val colors: ClockFaceColors,
    val isAodMode: Boolean,
    val scale: Float,
    val heightScale: Float,
    val widthScale: Float,
    val letterSpacingSp: Float,
    val numberWidth: Float = 1.0f,
    val optionalLabel: String?,
    val alignment: LockscreenClockAlignment = LockscreenClockAlignment.CENTER,
    val aodProgress: Float = if (isAodMode) 1f else 0f,
) {
    val compactTimeFourDigits: String
        get() = "$hoursPadded$minutes"

    val horizontalAlignment: Alignment.Horizontal
        get() = when (alignment) {
            LockscreenClockAlignment.START -> Alignment.Start
            LockscreenClockAlignment.CENTER -> Alignment.CenterHorizontally
            LockscreenClockAlignment.END -> Alignment.End
        }

    val boxAlignment: Alignment
        get() = when (alignment) {
            LockscreenClockAlignment.START -> Alignment.CenterStart
            LockscreenClockAlignment.CENTER -> Alignment.Center
            LockscreenClockAlignment.END -> Alignment.CenterEnd
        }

    val textAlign: TextAlign
        get() = when (alignment) {
            LockscreenClockAlignment.START -> TextAlign.Start
            LockscreenClockAlignment.CENTER -> TextAlign.Center
            LockscreenClockAlignment.END -> TextAlign.End
        }

    val pivotX: Float
        get() = when (alignment) {
            LockscreenClockAlignment.START -> 0f
            LockscreenClockAlignment.CENTER -> 0.5f
            LockscreenClockAlignment.END -> 1f
        }
}

/**
 * Declarative registry entry describing a clock face and its shared composable renderer.
 * To add a new clock face in a future batch:
 * 1. Append a new entry to [ClockFaceStyle].
 * 2. Append one [ClockFaceSpec] below in [ChorusClockFaceRegistry.all].
 */
@Immutable
data class ClockFaceSpec(
    val style: ClockFaceStyle,
    val displayName: String,
    val shortLabel: String,
    val usesOutlineInAod: Boolean = true,
    val supportsDualTone: Boolean = false,
    val previewScaleFactor: Float = 0.24f,
    val renderer: @Composable (ClockFaceRenderContext) -> Unit,
)

/**
 * Single source of truth registry mapping [ClockFaceStyle] values to their metadata and renderer.
 * Note: [ClockFaceStyle.CLASSIC_CENTER] is intentionally excluded from the visible list while
 * kept in the enum for DataStore backward compatibility.
 */
object ChorusClockFaceRegistry {
    val all: List<ClockFaceSpec> = listOf(
        ClockFaceSpec(
            style = ClockFaceStyle.SERIF_SPACED_INLINE,
            displayName = "Serif Spaced",
            shortLabel = "Serif",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { SerifSpacedInlineClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.STACKED_DATE_SPLIT,
            displayName = "Stacked Split",
            shortLabel = "Split",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { StackedDateSplitClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.TALL_OUTLINE,
            displayName = "Tall Outline",
            shortLabel = "Outline",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.22f,
            renderer = { TallCondensedClockFace(it, alwaysOutline = true, dualTone = true) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.TALL_SOLID,
            displayName = "Tall Solid",
            shortLabel = "Solid",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { TallCondensedClockFace(it, alwaysOutline = false, dualTone = false) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.VERTICAL_STACK_CONDENSED,
            displayName = "Vertical Stack",
            shortLabel = "Vertical",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.21f,
            renderer = { VerticalStackCondensedClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.SPLIT_HALF_FILL,
            displayName = "Split Half Fill",
            shortLabel = "Half Fill",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { SplitHalfFillClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.DUAL_TONE_SOLID,
            displayName = "Dual Tone",
            shortLabel = "Dual Tone",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.22f,
            renderer = { DualToneSolidClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.GIANT_STACK_OUTLINE_SPLIT,
            displayName = "Giant Outline Split",
            shortLabel = "Giant",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.17f,
            renderer = { GiantStackOutlineSplitClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ULTRA_TALL_MONO,
            displayName = "Ultra Tall Mono",
            shortLabel = "Ultra Tall",
            usesOutlineInAod = true,
            previewScaleFactor = 0.18f,
            renderer = { UltraTallMonoClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.GIANT_STACK_SOLID_SPLIT,
            displayName = "Giant Solid Split",
            shortLabel = "Giant Solid",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.17f,
            renderer = { GiantStackSplitClockFace(it, topOutline = false, bottomOutline = false) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.GIANT_STACK_HYBRID_SPLIT,
            displayName = "Giant Hybrid Split",
            shortLabel = "Hybrid",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.17f,
            renderer = { GiantStackSplitClockFace(it, topOutline = false, bottomOutline = true) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF,
            displayName = "Editorial Serif",
            shortLabel = "Editorial",
            usesOutlineInAod = true,
            supportsDualTone = true,
            previewScaleFactor = 0.21f,
            renderer = { EditorialStaggeredSerifClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_DOT_TWO_TONE,
            displayName = "Nothing Dot Two-Tone",
            shortLabel = "Nothing - 2",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { NothingDotTwoToneClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_RADIAL_ANALOG,
            displayName = "Nothing Radial Analog",
            shortLabel = "Nothing - 3",
            usesOutlineInAod = false,
            previewScaleFactor = 0.28f,
            renderer = { NothingRadialAnalogClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_SEGMENT_GRID,
            displayName = "Nothing Segment Grid",
            shortLabel = "Nothing - 4",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { NothingSegmentGridClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_NDOT_META,
            displayName = "Nothing NDot",
            shortLabel = "Nothing - 5",
            usesOutlineInAod = true,
            previewScaleFactor = 0.26f,
            renderer = { NothingNdotMetaClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_WIDE_CYBER,
            displayName = "Nothing Wide Cyber",
            shortLabel = "Nothing - 6",
            usesOutlineInAod = true,
            previewScaleFactor = 0.25f,
            renderer = { NothingWideCyberClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_ANGULAR_WIREFRAME,
            displayName = "Nothing Wireframe",
            shortLabel = "Nothing - 7",
            usesOutlineInAod = true,
            previewScaleFactor = 0.27f,
            renderer = { NothingAngularWireframeClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.NOTHING_PIXEL_ROUNDED,
            displayName = "Nothing Pixel Rounded",
            shortLabel = "Nothing - 8",
            usesOutlineInAod = true,
            previewScaleFactor = 0.27f,
            renderer = { NothingPixelRoundedClockFace(it) },
        ),
        // Pixel family (8 new faces)
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_SQUIRCLE_DUAL,
            displayName = "Pixel Squircle Dual",
            shortLabel = "Pixel - 2",
            usesOutlineInAod = true,
            previewScaleFactor = 0.26f,
            renderer = { PixelSquircleDualClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_STICKER_LIME,
            displayName = "Pixel Sticker",
            shortLabel = "Pixel - 3",
            usesOutlineInAod = true,
            previewScaleFactor = 0.25f,
            renderer = { PixelStickerLimeClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_STACKED_CONDENSED_DAY,
            displayName = "Pixel Condensed Day",
            shortLabel = "Pixel - 4",
            usesOutlineInAod = true,
            previewScaleFactor = 0.23f,
            renderer = { PixelStackedCondensedDayClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_FRAMED_AMPM,
            displayName = "Pixel Framed AM/PM",
            shortLabel = "Pixel - 5",
            usesOutlineInAod = true,
            previewScaleFactor = 0.24f,
            renderer = { PixelFramedAmPmClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_CAPSULE_PILL,
            displayName = "Pixel Capsule Pill",
            shortLabel = "Pixel - 6",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { PixelCapsulePillClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_TELEMETRY_PILL,
            displayName = "Pixel Minimal Pill",
            shortLabel = "Pixel - 7",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { PixelTelemetryPillClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.PIXEL_SCALLOPED_CHECK,
            displayName = "Pixel Scalloped Dial",
            shortLabel = "Pixel - 8",
            usesOutlineInAod = false,
            previewScaleFactor = 0.26f,
            renderer = { PixelScallopedCheckClockFace(it) },
        ),
        // One UI family (8 faces)
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_CONDENSED_VERTICAL,
            displayName = "One UI Condensed Vertical",
            shortLabel = "One UI - 2",
            usesOutlineInAod = true,
            previewScaleFactor = 0.20f,
            renderer = { OneUiCondensedVerticalClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_OUTLINE_GRADIENT_STACK,
            displayName = "One UI Outline Stack",
            shortLabel = "One UI - 3",
            usesOutlineInAod = true,
            previewScaleFactor = 0.19f,
            renderer = { OneUiOutlineGradientStackClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_OUTLINE_GRADIENT_INLINE,
            displayName = "One UI Outline Inline",
            shortLabel = "One UI - 4",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { OneUiOutlineGradientInlineClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_DOT_CENTER_STACK,
            displayName = "One UI Dot Stack",
            shortLabel = "One UI - 5",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { OneUiDotCenterStackClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_THIN_CLEAN_STACK,
            displayName = "One UI Thin Clean",
            shortLabel = "One UI - 6",
            usesOutlineInAod = true,
            previewScaleFactor = 0.21f,
            renderer = { OneUiThinCleanStackClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_FRAMED_SPLIT,
            displayName = "One UI Framed Split",
            shortLabel = "One UI - 7",
            usesOutlineInAod = true,
            previewScaleFactor = 0.24f,
            renderer = { OneUiFramedSplitClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_WORD_CLOCK,
            displayName = "One UI Word Clock",
            shortLabel = "One UI - 8",
            usesOutlineInAod = false,
            previewScaleFactor = 0.26f,
            renderer = { OneUiWordClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.ONEUI_ROTATED_SIDE_RAIL,
            displayName = "One UI Side Rail",
            shortLabel = "One UI - 9",
            usesOutlineInAod = true,
            previewScaleFactor = 0.22f,
            renderer = { OneUiRotatedSideRailClockFace(it) },
        ),
        // Experimental / More family (10 faces)
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_TICK_DIAL_LIME,
            displayName = "Tick Dial",
            shortLabel = "More - 1",
            usesOutlineInAod = false,
            previewScaleFactor = 0.22f,
            renderer = { ExpTickDialLimeClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_RADIAL_CONCENTRIC,
            displayName = "Radial Concentric",
            shortLabel = "More - 2",
            usesOutlineInAod = false,
            previewScaleFactor = 0.24f,
            renderer = { ExpRadialConcentricClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_RADIAL_SPIRAL,
            displayName = "Radial Spiral",
            shortLabel = "More - 3",
            usesOutlineInAod = false,
            previewScaleFactor = 0.24f,
            renderer = { ExpRadialSpiralClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_ORBITAL_RINGS,
            displayName = "Orbital Rings",
            shortLabel = "More - 4",
            usesOutlineInAod = false,
            previewScaleFactor = 0.24f,
            renderer = { ExpOrbitalRingsClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_SCRAMBLED_ANALOG,
            displayName = "Scrambled Analog",
            shortLabel = "More - 5",
            usesOutlineInAod = false,
            previewScaleFactor = 0.25f,
            renderer = { ExpScrambledAnalogClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_LINE_AXIS_DATE,
            displayName = "Line Axis",
            shortLabel = "More - 6",
            usesOutlineInAod = false,
            previewScaleFactor = 0.24f,
            renderer = { ExpLineAxisDateClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_ARC_TICK_RING,
            displayName = "Arc Tick Ring",
            shortLabel = "More - 7",
            usesOutlineInAod = false,
            previewScaleFactor = 0.25f,
            renderer = { ExpArcTickRingClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_HORIZON_HANDS,
            displayName = "Horizon Hands",
            shortLabel = "More - 8",
            usesOutlineInAod = false,
            previewScaleFactor = 0.26f,
            renderer = { ExpHorizonHandsClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_HEART_SEPARATOR,
            displayName = "Heart Separator",
            shortLabel = "More - 9",
            usesOutlineInAod = true,
            previewScaleFactor = 0.28f,
            renderer = { ExpHeartSeparatorClockFace(it) },
        ),
        ClockFaceSpec(
            style = ClockFaceStyle.EXP_FLIP_OUTLINE,
            displayName = "Flip Outline",
            shortLabel = "More - 10",
            usesOutlineInAod = true,
            previewScaleFactor = 0.25f,
            renderer = { ExpFlipOutlineClockFace(it) },
        ),
    )

    private val byStyle: Map<ClockFaceStyle, ClockFaceSpec> = all.associateBy { it.style }

    fun specFor(style: ClockFaceStyle): ClockFaceSpec =
        byStyle[style] ?: byStyle[ClockFaceStyle.EDITORIAL_STAGGERED_SERIF] ?: all.first()
}

/**
 * Lifts muddy or low-luminance dynamic swatches toward off-white so clock numerals
 * always maintain strong WCAG-friendly legibility against the scrimmed backdrop.
 */
private fun ensureClockContrast(color: Color, minLuminance: Float = 0.48f): Color {
    val currentLum = color.luminance()
    if (currentLum >= minLuminance) return color
    val liftAmount = ((minLuminance - currentLum) / (1f - currentLum).coerceAtLeast(0.05f))
        .coerceIn(0.18f, 0.72f)
    return lerp(color, Color(0xFFF5F6FA), liftAmount)
}

/**
 * Resolves Lock Screen and AOD colors for a clock face.
 * Defaults to [LockscreenClockColorMode.ALBUM_ART_DYNAMIC], gracefully falling back to
 * Chorus [MaterialTheme.colorScheme] tokens when no artwork palette color is available.
 */
@Composable
fun rememberClockFaceColors(
    palette: LockscreenArtworkPalette,
    colorMode: LockscreenClockColorMode = LockscreenClockColorMode.ALBUM_ART_DYNAMIC,
    customAccentColor: Color = Color.White,
    colorOverride: Color? = null,
    isAodMode: Boolean = false,
): ClockFaceColors {
    val scheme = MaterialTheme.colorScheme
    val isNothing = MaterialTheme.isNothingTheme
    val hasArtworkPalette = !palette.backdropKey.isNullOrBlank()

    return remember(palette, scheme, isNothing, hasArtworkPalette, colorMode, customAccentColor, colorOverride, isAodMode) {
        val backdropLum = if (hasArtworkPalette) palette.dominant.luminance() else 0.08f
        val isBrightBackdrop = backdropLum >= 0.52f
        val basePrimary = when {
            colorOverride != null -> colorOverride
            isNothing -> Color.White
            colorMode == LockscreenClockColorMode.WHITE -> Color.White
            colorMode == LockscreenClockColorMode.CUSTOM -> customAccentColor
            hasArtworkPalette -> lerp(palette.lightVibrant, Color(0xFFFFF28A), 0.14f)
            else -> scheme.primary
        }
        val baseSecondary = when {
            colorOverride != null -> lerp(colorOverride, Color(0xFFF5D8B5), 0.45f)
            isNothing -> Color(0xFFD0D0D8)
            colorMode == LockscreenClockColorMode.WHITE -> Color.White.copy(alpha = 0.78f)
            colorMode == LockscreenClockColorMode.CUSTOM -> lerp(customAccentColor, Color(0xFFFFE6CC), 0.48f)
            hasArtworkPalette -> lerp(lerp(palette.vibrant, palette.muted, 0.30f), Color(0xFFF6D9B8), 0.45f)
            else -> scheme.secondary
        }
        val baseAccent = when {
            colorOverride != null -> colorOverride
            isNothing -> Color.White
            colorMode == LockscreenClockColorMode.WHITE -> Color.White
            colorMode == LockscreenClockColorMode.CUSTOM -> customAccentColor
            hasArtworkPalette -> palette.lightVibrant
            else -> scheme.primary
        }
        val rawPrimary = if (isAodMode || colorOverride != null || isNothing) {
            basePrimary
        } else {
            ensureClockContrast(
                color = if (isBrightBackdrop) lerp(basePrimary, Color(0xFFF8F9FC), 0.24f) else basePrimary,
                minLuminance = if (isBrightBackdrop) 0.62f else 0.50f,
            )
        }
        val rawSecondary = if (isAodMode || colorOverride != null || isNothing) {
            baseSecondary
        } else {
            ensureClockContrast(
                color = if (isBrightBackdrop) lerp(baseSecondary, Color(0xFFF0F2F7), 0.20f) else baseSecondary,
                minLuminance = if (isBrightBackdrop) 0.52f else 0.42f,
            )
        }
        val rawAccent = if (isAodMode || colorOverride != null || isNothing) {
            baseAccent
        } else {
            ensureClockContrast(
                color = if (isBrightBackdrop) lerp(baseAccent, Color(0xFFF8F9FC), 0.22f) else baseAccent,
                minLuminance = if (isBrightBackdrop) 0.58f else 0.48f,
            )
        }
        val rawContrastOutline = when {
            isNothing -> Color.White.copy(alpha = 0.92f)
            else -> Color(0xFFF6F7FB).copy(alpha = 0.96f)
        }
        val rawDividerAccent = when {
            isNothing -> Color(0xFFD71921)
            colorMode == LockscreenClockColorMode.WHITE -> Color.White.copy(alpha = 0.72f)
            else -> ensureClockContrast(lerp(rawAccent, Color(0xFFE84A3A), 0.55f), minLuminance = 0.36f)
        }

        if (isAodMode) {
            val aodPrimary = clampAodLuminance(rawPrimary).copy(alpha = 0.80f)
            val aodSecondary = clampAodLuminance(rawSecondary).copy(alpha = 0.64f)
            val aodAccent = clampAodLuminance(rawAccent).copy(alpha = 0.78f)
            ClockFaceColors(
                primary = aodPrimary,
                secondary = aodSecondary,
                accent = aodAccent,
                contrastOutline = Color.White.copy(alpha = 0.70f),
                label = Color.White.copy(alpha = 0.68f),
                pillBackground = aodPrimary.copy(alpha = 0.72f),
                pillContent = Color.Black,
                dividerAccent = aodAccent.copy(alpha = 0.70f),
            )
        } else {
            ClockFaceColors(
                primary = rawPrimary,
                secondary = rawSecondary,
                accent = rawAccent,
                contrastOutline = rawContrastOutline,
                label = ensureClockContrast(lerp(rawPrimary, Color.White, 0.44f), minLuminance = 0.66f)
                    .copy(alpha = 0.94f),
                pillBackground = rawPrimary,
                pillContent = Color(0xFF141414),
                dividerAccent = rawDividerAccent,
            )
        }
    }
}

/**
 * Shared renderer for all registered [ClockFaceStyle] templates across Lock Screen,
 * Always-On Display (AOD), and compact Settings preview thumbnails.
 */
@Composable
fun ChorusClockFaceRenderer(
    style: ClockFaceStyle,
    palette: LockscreenArtworkPalette,
    modifier: Modifier = Modifier,
    colorMode: LockscreenClockColorMode = LockscreenClockColorMode.ALBUM_ART_DYNAMIC,
    customAccentColor: Color = Color.White,
    colorOverride: Color? = null,
    isAodMode: Boolean = false,
    applyBurnInShift: Boolean = true,
    previewScaleFactor: Float = 1.0f,
    heightScale: Float = 1.0f,
    widthScale: Float = 1.0f,
    letterSpacingSp: Float = 0f,
    numberWidth: Float = 1.0f,
    optionalLabel: String? = null,
    alignment: LockscreenClockAlignment = LockscreenClockAlignment.CENTER,
    aodTransitionProgress: Float = if (isAodMode) 1f else 0f,
    previewTimeMillis: Long? = null,
) {
    val context = LocalContext.current
    val is24Hour = remember(context) { DateFormat.is24HourFormat(context) }

    val currentTimeMillis by produceState(initialValue = previewTimeMillis ?: System.currentTimeMillis(), previewTimeMillis) {
        if (previewTimeMillis != null) {
            value = previewTimeMillis
            return@produceState
        }
        while (isActive) {
            value = System.currentTimeMillis()
            delay(15_000L)
        }
    }

    val formatters = remember(is24Hour) { ClockFaceFormatters(is24Hour) }
    val renderDate = remember(currentTimeMillis) { Date(currentTimeMillis) }
    val locale = remember { Locale.getDefault() }
    val colors = rememberClockFaceColors(
        palette = palette,
        colorMode = colorMode,
        customAccentColor = customAccentColor,
        colorOverride = colorOverride,
        isAodMode = isAodMode,
    )

    val effectiveAlignment = if (previewScaleFactor < 0.45f) LockscreenClockAlignment.CENTER else alignment
    val clampedAodProgress = aodTransitionProgress.coerceIn(0f, 1f)
    val effectiveIsAodMode = isAodMode || clampedAodProgress >= 0.98f

    val renderContext = remember(
        renderDate,
        formatters,
        locale,
        colors,
        effectiveIsAodMode,
        clampedAodProgress,
        effectiveAlignment,
        previewScaleFactor,
        heightScale,
        widthScale,
        letterSpacingSp,
        numberWidth,
        optionalLabel,
    ) {
        val hoursDisplay = formatters.hourDisplay.format(renderDate)
        val hoursPadded = formatters.hourPadded.format(renderDate)
        val minutes = formatters.minute.format(renderDate)
        val dayFull = formatters.dayFull.format(renderDate)
        val dayShort = formatters.dayShort.format(renderDate)
        val dayFullUpper = dayFull.uppercase(locale)
        val dayShortUpper = dayShort.uppercase(locale)
        val dayOfMonthPadded = formatters.dayOfMonthPadded.format(renderDate)
        val dayOfMonthShort = formatters.dayOfMonthShort.format(renderDate)
        val monthShort = formatters.monthShort.format(renderDate)
        val monthShortUpper = monthShort.uppercase(locale)
        val monthFull = formatters.monthFull.format(renderDate)
        val monthFullUpper = monthFull.uppercase(locale)
        val monthNumberShort = formatters.monthNumberShort.format(renderDate)
        val nothingDateLine = "$dayShort $dayOfMonthShort $monthShort"
        val nothingDateUpper = nothingDateLine.uppercase(locale)
        val subTime = formatters.subTime.format(renderDate)
        val amPmUpper = formatters.amPm.format(renderDate).uppercase(locale)

        ClockFaceRenderContext(
            hoursDisplay = hoursDisplay,
            hoursPadded = hoursPadded,
            minutes = minutes,
            dayFull = dayFull,
            dayShort = dayShort,
            dayFullUpper = dayFullUpper,
            dayShortUpper = dayShortUpper,
            dayOfMonthPadded = dayOfMonthPadded,
            dayOfMonthShort = dayOfMonthShort,
            monthShort = monthShort,
            monthShortUpper = monthShortUpper,
            monthFull = monthFull,
            monthFullUpper = monthFullUpper,
            monthNumberShort = monthNumberShort,
            dateSlashShort = "$monthNumberShort/$dayOfMonthShort",
            classicDateLine = "$dayShort, $dayOfMonthPadded $monthShort",
            nothingDateLine = nothingDateLine,
            nothingDateUpper = nothingDateUpper,
            subTimeLabel = subTime,
            amPmUpper = amPmUpper,
            colors = colors,
            isAodMode = effectiveIsAodMode,
            scale = previewScaleFactor.coerceIn(0.14f, 1.5f),
            heightScale = heightScale.coerceIn(0.70f, 1.6f),
            widthScale = widthScale.coerceIn(0.70f, 1.30f),
            letterSpacingSp = letterSpacingSp.coerceIn(-6f, 16f),
            numberWidth = numberWidth.coerceIn(0.65f, 1.45f),
            optionalLabel = optionalLabel?.takeIf { it.isNotBlank() },
            alignment = effectiveAlignment,
            aodProgress = clampedAodProgress,
        )
    }

    val spec = remember(style) { ChorusClockFaceRegistry.specFor(style) }
    val maxShiftDp = remember(previewScaleFactor) { (6f * previewScaleFactor).coerceAtLeast(1f).dp }

    Box(
        contentAlignment = renderContext.boxAlignment,
        modifier = modifier
            .fillMaxWidth()
            .burnInProtection(
                enabled = isAodMode && applyBurnInShift && previewScaleFactor >= 0.5f,
                maxOffsetDp = maxShiftDp,
            )
            .additiveChrome(LocalDefaultChrome.current && !effectiveIsAodMode && previewScaleFactor >= 0.5f),
    ) {
        spec.renderer(renderContext)
    }
}

private class ClockFaceFormatters(is24Hour: Boolean) {
    private val locale = Locale.getDefault()
    val hourDisplay = SimpleDateFormat(if (is24Hour) "HH" else "h", locale)
    val hourPadded = SimpleDateFormat(if (is24Hour) "HH" else "hh", locale)
    val minute = SimpleDateFormat("mm", locale)
    val dayFull = SimpleDateFormat("EEEE", locale)
    val dayShort = SimpleDateFormat("EEE", locale)
    val dayOfMonthPadded = SimpleDateFormat("dd", locale)
    val dayOfMonthShort = SimpleDateFormat("d", locale)
    val monthShort = SimpleDateFormat("MMM", locale)
    val monthFull = SimpleDateFormat("MMMM", locale)
    val monthNumberShort = SimpleDateFormat("M", locale)
    val subTime = SimpleDateFormat(if (is24Hour) "HH:mm" else "h:mm a", locale)
    val amPm = SimpleDateFormat("a", locale)
}

/**
 * Vertically stretches a composable while reserving its scaled layout height so adjacent
 * date labels never overlap and preview cards never clip the top/bottom of stretched numerals.
 */
private fun Modifier.stretchedVertical(scaleYFactor: Float): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        val scaledHeight = (placeable.height * scaleYFactor).roundToInt().coerceAtLeast(1)
        layout(placeable.width, scaledHeight) {
            val yOffset = (scaledHeight - placeable.height) / 2
            placeable.placeRelative(0, yOffset)
        }
    }
    .graphicsLayer {
        scaleY = scaleYFactor
        transformOrigin = TransformOrigin(0.5f, 0.5f)
    }

/**
 * Applies the Number Width slider cleanly across all static bundled `.ttf` clock fonts
 * using horizontal glyph transform + subtle weight adjustment while preserving tabular numerals.
 */
private fun TextStyle.withNumberWidth(numberWidth: Float): TextStyle {
    val clamped = numberWidth.coerceIn(0.65f, 1.45f)
    val baseWeight = this.fontWeight ?: FontWeight.Normal
    val weightDelta = ((clamped - 1.0f) * 260f).roundToInt()
    val effectiveWeight = FontWeight((baseWeight.weight + weightDelta).coerceIn(100, 900))
    return copy(
        fontWeight = effectiveWeight,
        fontFeatureSettings = "tnum",
        textGeometricTransform = if (abs(clamped - 1.0f) > 0.01f) {
            TextGeometricTransform(scaleX = clamped)
        } else {
            null
        },
    )
}

internal fun Modifier.clockStretchedVertical(scaleYFactor: Float): Modifier = stretchedVertical(scaleYFactor)

internal fun TextStyle.applyClockNumberWidth(numberWidth: Float): TextStyle = withNumberWidth(numberWidth)

@Composable
internal fun rememberClockShadow(isAodMode: Boolean, scale: Float): Shadow? = rememberClockFaceShadow(isAodMode, scale)

@Composable
private fun rememberClockFaceShadow(isAodMode: Boolean, scale: Float): Shadow? {
    return remember(isAodMode, scale) {
        if (isAodMode) {
            null
        } else if (scale < 0.45f) {
            Shadow(
                color = Color.Black.copy(alpha = 0.34f),
                offset = Offset(0f, 1f),
                blurRadius = 4f,
            )
        } else {
            Shadow(
                color = Color.Black.copy(alpha = 0.46f),
                offset = Offset(0f, 1.5f * scale),
                blurRadius = 12f * scale,
            )
        }
    }
}

@Composable
private fun strokePx(widthDp: Float, scale: Float): Float {
    val density = LocalDensity.current
    return remember(widthDp, scale, density) {
        with(density) { (widthDp * scale).coerceAtLeast(0.75f).dp.toPx() }
    }
}

/**
 * Reusable bottom-left two-line date/day stack matching references 3, 4, 7, 8, and 9:
 * Line 1: `1/1`
 * Line 2: `Friday`
 */
@Composable
private fun BottomLeftDateStack(
    ctx: ClockFaceRenderContext,
    modifier: Modifier = Modifier,
) {
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = modifier,
    ) {
        Text(
            text = ctx.dateSlashShort,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = (15f * ctx.scale).sp,
                lineHeight = (17f * ctx.scale).sp,
                shadow = shadow,
            ),
            color = ctx.colors.label,
            maxLines = 1,
        )
        Text(
            text = ctx.dayFull,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.Medium,
                fontSize = (15f * ctx.scale).sp,
                lineHeight = (17f * ctx.scale).sp,
                shadow = shadow,
            ),
            color = ctx.colors.label,
            maxLines = 1,
        )
    }
}

/**
 * 2. SERIF_SPACED_INLINE (Reference 2):
 * `Friday` above wide-distributed serif `0  1  |  1  2` with a thin vertical accent divider
 * between hours and minutes, plus compact `1/1` date caption centered beneath.
 */
@Composable
private fun SerifSpacedInlineClockFace(ctx: ClockFaceRenderContext) {
    val serifFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.PLAYFAIR_DISPLAY) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val outlineStroke = strokePx(widthDp = 1.0f, scale = ctx.scale)
    val digitSize = (46f * ctx.scale).sp
    val d0 = ctx.hoursPadded.getOrElse(0) { '0' }.toString()
    val d1 = ctx.hoursPadded.getOrElse(1) { '0' }.toString()
    val d2 = ctx.minutes.getOrElse(0) { '0' }.toString()
    val d3 = ctx.minutes.getOrElse(1) { '0' }.toString()

    val digitStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = serifFont,
        fontWeight = FontWeight.SemiBold,
        fontSize = digitSize,
        lineHeight = digitSize * 1.05f,
        fontFeatureSettings = "tnum",
        drawStyle = if (ctx.isAodMode) {
            Stroke(width = outlineStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        } else {
            null
        },
        shadow = if (ctx.isAodMode) null else shadow,
    ).withNumberWidth(ctx.numberWidth)
    val digitGapDp = ((14f + ctx.letterSpacingSp * 1.6f).coerceAtLeast(1f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (12f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                scaleY = ctx.heightScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(
            text = ctx.dayFull,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = serifFont,
                fontWeight = FontWeight.Normal,
                fontSize = (18f * ctx.scale).sp,
                letterSpacing = ((2.8f + ctx.letterSpacingSp * 0.25f).coerceAtLeast(-0.5f) * ctx.scale).sp,
                shadow = shadow,
            ),
            color = ctx.colors.label,
            maxLines = 1,
        )
        Spacer(Modifier.height((24f * ctx.scale).dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(digitGapDp, ctx.horizontalAlignment),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = d0, style = digitStyle, color = ctx.colors.primary, maxLines = 1)
            Text(text = d1, style = digitStyle, color = ctx.colors.primary, maxLines = 1)
            // Thin vertical accent hairline divider separating hours & minutes
            Box(
                modifier = Modifier
                    .width((1.4f * ctx.scale).coerceAtLeast(0.7f).dp)
                    .height((32f * ctx.scale).coerceAtLeast(8f).dp)
                    .background(ctx.colors.dividerAccent)
            )
            Text(text = d2, style = digitStyle, color = ctx.colors.primary, maxLines = 1)
            Text(text = d3, style = digitStyle, color = ctx.colors.primary, maxLines = 1)
        }
        Spacer(Modifier.height((28f * ctx.scale).dp))
        Column(horizontalAlignment = ctx.horizontalAlignment) {
            Text(
                text = ctx.dateSlashShort,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = serifFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (13f * ctx.scale).sp,
                    letterSpacing = (1.6f * ctx.scale).sp,
                    shadow = shadow,
                ),
                color = ctx.colors.label,
                maxLines = 1,
            )
            Spacer(Modifier.height((3f * ctx.scale).dp))
            Box(
                modifier = Modifier
                    .width((20f * ctx.scale).coerceAtLeast(6f).dp)
                    .height((1f * ctx.scale).coerceAtLeast(0.5f).dp)
                    .background(ctx.colors.label.copy(alpha = 0.55f))
            )
        }
    }
}

/**
 * 3. STACKED_DATE_SPLIT (Reference 5):
 * Centered `01` over `01 JANUARY` / `FRIDAY` over `12` using clean wide geometric numerals.
 */
@Composable
private fun StackedDateSplitClockFace(ctx: ClockFaceRenderContext) {
    val numeralFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val outlineStroke = strokePx(widthDp = 1.5f, scale = ctx.scale)
    val digitSize = (82f * ctx.scale).sp

    val numeralStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = numeralFont,
        fontWeight = FontWeight.Normal,
        fontSize = digitSize,
        lineHeight = digitSize * 0.90f,
        letterSpacing = ((2.5f + ctx.letterSpacingSp * 0.55f) * ctx.scale).sp,
        fontFeatureSettings = "tnum",
        drawStyle = if (ctx.isAodMode) {
            Stroke(width = outlineStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        } else {
            null
        },
        shadow = if (ctx.isAodMode) null else shadow,
    ).withNumberWidth(ctx.numberWidth)
    val midGapDp = ((6f + ctx.letterSpacingSp * 0.45f).coerceAtLeast(4f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = ctx.widthScale
                scaleY = ctx.heightScale.coerceIn(0.72f, 1.45f)
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(
            text = ctx.hoursPadded,
            style = numeralStyle,
            color = ctx.colors.primary,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height(midGapDp))
        Column(
            horizontalAlignment = ctx.horizontalAlignment,
            verticalArrangement = Arrangement.spacedBy((2f * ctx.scale).dp),
        ) {
            Text(
                text = "${ctx.dayOfMonthPadded} ${ctx.monthFullUpper}",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = numeralFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (13.5f * ctx.scale).sp,
                    letterSpacing = (1.6f * ctx.scale).sp,
                    shadow = shadow,
                ),
                color = if (ctx.isAodMode) ctx.colors.label else Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = ctx.dayFull.uppercase(Locale.getDefault()),
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFamily = numeralFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (13.5f * ctx.scale).sp,
                    letterSpacing = (1.8f * ctx.scale).sp,
                    shadow = shadow,
                ),
                color = if (ctx.isAodMode) ctx.colors.label else Color.White.copy(alpha = 0.94f),
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height(midGapDp))
        Text(
            text = ctx.minutes,
            style = numeralStyle,
            color = ctx.colors.primary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 4. TALL_OUTLINE (Reference 9) & 5. TALL_SOLID (Reference 4):
 * Tall condensed `0112` (hollow dual-tone outline vs. solid single-tone fill) with
 * bottom-left two-line `1/1` / `Friday`.
 * In AOD mode, `TALL_SOLID` automatically switches to crisp low-power outline strokes.
 */
@Composable
private fun TallCondensedClockFace(
    ctx: ClockFaceRenderContext,
    alwaysOutline: Boolean,
    dualTone: Boolean,
) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val useStroke = alwaysOutline || ctx.isAodMode
    val strokeWidth = strokePx(widthDp = if (ctx.isAodMode) 1.35f else 1.85f, scale = ctx.scale)
    val digitSize = (136f * ctx.scale).sp
    val leftColor = ctx.colors.primary
    val rightColor = if (dualTone) ctx.colors.secondary else ctx.colors.primary

    val digitStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontWeight = FontWeight.Normal,
        fontSize = digitSize,
        lineHeight = digitSize * 0.84f,
        letterSpacing = ((1.5f + ctx.letterSpacingSp * 0.5f) * ctx.scale).sp,
        fontFeatureSettings = "tnum",
        drawStyle = if (useStroke) {
            Stroke(width = strokeWidth, join = StrokeJoin.Round, cap = StrokeCap.Round)
        } else {
            null
        },
        shadow = if (useStroke) null else shadow,
    ).withNumberWidth(ctx.numberWidth)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (10f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(((ctx.letterSpacingSp * 0.4f).coerceAtLeast(0f) * ctx.scale).dp, ctx.horizontalAlignment),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .stretchedVertical((1.38f * ctx.heightScale).coerceAtLeast(0.95f)),
        ) {
            Text(text = ctx.hoursPadded, style = digitStyle, color = leftColor, maxLines = 1, softWrap = false)
            Text(text = ctx.minutes, style = digitStyle, color = rightColor, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height((6f * ctx.scale).dp))
        BottomLeftDateStack(ctx = ctx, modifier = Modifier.padding(start = (4f * ctx.scale).dp))
    }
}

/**
 * 6. VERTICAL_STACK_CONDENSED (Reference 6):
 * Left-aligned 3-row tight condensed poster stack:
 * `0112` (left pair primary, right pair secondary tonal)
 * `FRIDAY`
 * `1/1`
 */
@Composable
private fun VerticalStackCondensedClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val outlineStroke = strokePx(widthDp = 1.5f, scale = ctx.scale)
    val rowSize = (86f * ctx.scale).sp

    val rowStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontWeight = FontWeight.Normal,
        fontSize = rowSize,
        lineHeight = rowSize * 0.80f,
        letterSpacing = ((-0.5f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
        fontFeatureSettings = "tnum",
        drawStyle = if (ctx.isAodMode) {
            Stroke(width = outlineStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        } else {
            null
        },
        shadow = if (ctx.isAodMode) null else shadow,
    ).withNumberWidth(ctx.numberWidth)
    val rowGapDp = ((ctx.letterSpacingSp * 0.35f).coerceAtLeast(2f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(rowGapDp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (12f * ctx.scale).dp)
            .stretchedVertical(ctx.heightScale.coerceIn(0.76f, 1.55f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
        ) {
            Text(text = ctx.hoursPadded, style = rowStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
            Text(text = ctx.minutes, style = rowStyle, color = ctx.colors.secondary, maxLines = 1, softWrap = false)
        }
        Text(
            text = ctx.dayFull.uppercase(Locale.getDefault()),
            style = rowStyle.copy(letterSpacing = (0.4f * ctx.scale).sp),
            color = ctx.colors.primary,
            maxLines = 1,
            softWrap = false,
        )
        Text(
            text = ctx.dateSlashShort,
            style = rowStyle,
            color = ctx.colors.primary,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 7. SPLIT_HALF_FILL (Reference 7):
 * Huge tall condensed `0112` with first two digits solid and last two digits outlined,
 * plus bottom-left two-line `1/1` / `Friday`.
 * In AOD mode, both halves switch to low-power luminance-clamped strokes.
 */
@Composable
private fun SplitHalfFillClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val leftAodStroke = strokePx(widthDp = 1.9f, scale = ctx.scale)
    val rightStroke = strokePx(widthDp = if (ctx.isAodMode) 1.2f else 1.85f, scale = ctx.scale)
    val digitSize = (136f * ctx.scale).sp

    val baseStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontWeight = FontWeight.Normal,
        fontSize = digitSize,
        lineHeight = digitSize * 0.84f,
        letterSpacing = ((1.5f + ctx.letterSpacingSp * 0.5f) * ctx.scale).sp,
        fontFeatureSettings = "tnum",
    ).withNumberWidth(ctx.numberWidth)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (10f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(((ctx.letterSpacingSp * 0.4f).coerceAtLeast(0f) * ctx.scale).dp, ctx.horizontalAlignment),
            modifier = Modifier
                .fillMaxWidth()
                .stretchedVertical((1.38f * ctx.heightScale).coerceAtLeast(0.95f)),
        ) {
            Text(
                text = ctx.hoursPadded,
                style = baseStyle.copy(
                    drawStyle = if (ctx.isAodMode) {
                        Stroke(width = leftAodStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
                    } else {
                        null
                    },
                    shadow = if (ctx.isAodMode) null else shadow,
                ),
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = ctx.minutes,
                style = baseStyle.copy(
                    drawStyle = Stroke(width = rightStroke, join = StrokeJoin.Round, cap = StrokeCap.Round),
                    shadow = null,
                ),
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height((6f * ctx.scale).dp))
        BottomLeftDateStack(ctx = ctx, modifier = Modifier.padding(start = (4f * ctx.scale).dp))
    }
}

/**
 * 8. DUAL_TONE_SOLID (Reference 3):
 * Tall condensed `0112` with left pair in primary album color and right pair in softer
 * secondary/tonal album color, plus bottom-left two-line `1/1` / `Friday`.
 * Automatically switches to crisp dual-tone outlines in AOD mode.
 */
@Composable
private fun DualToneSolidClockFace(ctx: ClockFaceRenderContext) {
    TallCondensedClockFace(
        ctx = ctx,
        alwaysOutline = false,
        dualTone = true,
    )
}

/**
 * 9. GIANT_STACK_OUTLINE_SPLIT (Reference 10),
 * 11. GIANT_STACK_SOLID_SPLIT (Batch 2, Ref 2), and
 * 12. GIANT_STACK_HYBRID_SPLIT (Batch 2, Ref 4):
 * Two-row giant tall split with top-right vertically stacked `M / d` and a solid accent
 * rotated `EEE` pill with dark text. In AOD mode, solid rows swap cleanly to single hollow strokes.
 */
@Composable
private fun GiantStackOutlineSplitClockFace(ctx: ClockFaceRenderContext) {
    GiantStackSplitClockFace(ctx = ctx, topOutline = true, bottomOutline = true)
}

@Composable
private fun GiantStackSplitClockFace(
    ctx: ClockFaceRenderContext,
    topOutline: Boolean,
    bottomOutline: Boolean,
) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val effectiveTopOutline = topOutline || ctx.isAodMode
    val effectiveBottomOutline = bottomOutline || ctx.isAodMode
    val accentStroke = strokePx(widthDp = if (ctx.isAodMode) 1.5f else 2.0f, scale = ctx.scale)
    val contrastStroke = strokePx(widthDp = if (ctx.isAodMode) 1.35f else 1.85f, scale = ctx.scale)
    val digitSize = (146f * ctx.scale).sp
    val baseDigitStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontWeight = FontWeight.Normal,
        fontSize = digitSize,
        lineHeight = digitSize * 0.80f,
        letterSpacing = ((3f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
        fontFeatureSettings = "tnum",
    ).withNumberWidth(ctx.numberWidth)
    val rowGapDp = ((6f + ctx.letterSpacingSp * 0.6f).coerceAtLeast(6f) * ctx.scale).dp

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = when (ctx.alignment) {
            LockscreenClockAlignment.START -> Arrangement.Start
            LockscreenClockAlignment.CENTER -> Arrangement.Center
            LockscreenClockAlignment.END -> Arrangement.End
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (12f * ctx.scale).dp),
    ) {
        Column(
            horizontalAlignment = ctx.horizontalAlignment,
            modifier = Modifier
                .weight(1f, fill = false)
                .graphicsLayer {
                    scaleX = ctx.widthScale
                    transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
                },
        ) {
            Box(modifier = Modifier.stretchedVertical((1.42f * ctx.heightScale).coerceAtLeast(0.95f))) {
                Text(
                    text = ctx.hoursPadded,
                    style = baseDigitStyle.copy(
                        drawStyle = if (effectiveTopOutline) {
                            Stroke(width = accentStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
                        } else {
                            null
                        },
                        shadow = if (effectiveTopOutline) null else shadow,
                    ),
                    color = ctx.colors.accent,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
            Spacer(Modifier.height(rowGapDp))
            Box(modifier = Modifier.stretchedVertical((1.42f * ctx.heightScale).coerceAtLeast(0.95f))) {
                Text(
                    text = ctx.minutes,
                    style = baseDigitStyle.copy(
                        drawStyle = if (effectiveBottomOutline) {
                            Stroke(width = contrastStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
                        } else {
                            null
                        },
                        shadow = if (effectiveBottomOutline) null else shadow,
                    ),
                    color = ctx.colors.contrastOutline,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Spacer(Modifier.width((10f * ctx.scale).dp))

        GiantStackDateRail(ctx = ctx, labelFont = labelFont)
    }
}

@Composable
private fun GiantStackDateRail(
    ctx: ClockFaceRenderContext,
    labelFont: FontFamily,
) {
    val verticalDateTokens = remember(ctx.monthNumberShort, ctx.dayOfMonthShort) {
        listOf(ctx.monthNumberShort, "/", ctx.dayOfMonthShort)
    }
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((4f * ctx.scale).dp),
        modifier = Modifier.padding(top = (10f * ctx.scale).dp),
    ) {
        verticalDateTokens.forEach { token ->
            Text(
                text = token,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = labelFont,
                    fontWeight = FontWeight.Bold,
                    fontSize = (13.5f * ctx.scale).sp,
                    lineHeight = (15f * ctx.scale).sp,
                ),
                color = Color.White.copy(alpha = if (ctx.isAodMode) 0.72f else 0.94f),
                maxLines = 1,
            )
        }
        Spacer(Modifier.height((2f * ctx.scale).dp))
        VerticalAccentDayPill(
            text = ctx.dayShort.uppercase(Locale.getDefault()),
            fontFamily = labelFont,
            scale = ctx.scale,
            backgroundColor = ctx.colors.pillBackground,
            contentColor = ctx.colors.pillContent,
        )
    }
}

@Composable
private fun VerticalAccentDayPill(
    text: String,
    fontFamily: FontFamily,
    scale: Float,
    backgroundColor: Color,
    contentColor: Color,
) {
    val pillShape = RoundedCornerShape(percent = 50)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(placeable.height, placeable.width) {
                    placeable.place(
                        x = (placeable.height - placeable.width) / 2,
                        y = (placeable.width - placeable.height) / 2,
                    )
                }
            }
            .graphicsLayer { rotationZ = 90f }
            .clip(pillShape)
            .background(backgroundColor)
            .padding(
                horizontal = (10f * scale).coerceAtLeast(3f).dp,
                vertical = (4f * scale).coerceAtLeast(1.5f).dp,
            ),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = (11.5f * scale).sp,
                letterSpacing = (1.6f * scale).sp,
            ),
            color = contentColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * 10. ULTRA_TALL_MONO (Reference 8):
 * Edge-to-edge ultra-tall stretched condensed `0112` with bottom-left two-line `1/1` / `Friday`.
 * Automatically switches to crisp low-power outline strokes in AOD mode.
 */
@Composable
private fun UltraTallMonoClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val aodStroke = strokePx(widthDp = 1.55f, scale = ctx.scale)
    val digitSize = (138f * ctx.scale).sp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (6f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = (1.02f * ctx.widthScale).coerceIn(0.70f, 1.30f)
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Box(
            contentAlignment = ctx.boxAlignment,
            modifier = Modifier
                .fillMaxWidth()
                .stretchedVertical(2.05f * ctx.heightScale),
        ) {
            Text(
                text = ctx.compactTimeFourDigits,
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = condensedFont,
                    fontWeight = FontWeight.Normal,
                    fontSize = digitSize,
                    lineHeight = digitSize * 0.80f,
                    letterSpacing = ((2.2f + ctx.letterSpacingSp * 0.55f) * ctx.scale).sp,
                    fontFeatureSettings = "tnum",
                    drawStyle = if (ctx.isAodMode) {
                        Stroke(width = aodStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
                    } else {
                        null
                    },
                    shadow = if (ctx.isAodMode) null else shadow,
                ).withNumberWidth(ctx.numberWidth),
                color = ctx.colors.primary,
                textAlign = ctx.textAlign,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height((6f * ctx.scale).dp))
        BottomLeftDateStack(ctx = ctx, modifier = Modifier.padding(start = (8f * ctx.scale).dp))
    }
}

/**
 * 16. EDITORIAL_STAGGERED_SERIF (Batch 2, Ref 6):
 * Top-left stacked `dd MMMM` / `EEEE` in white; centered bold high-contrast serif digits
 * staggered diagonally (`H1` upper-left, `H2` mid-right, `M1` mid-left, `M2` lower-right)
 * in primary/album color with two distinct coral/accent circular colon dots between the rows.
 * Uses explicit bounded positioning to prevent clipping in thumbnail previews and pixel-shift AOD.
 */
@Composable
private fun EditorialStaggeredSerifClockFace(ctx: ClockFaceRenderContext) {
    val serifFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.PLAYFAIR_DISPLAY) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val shadow = rememberClockFaceShadow(ctx.isAodMode, ctx.scale)
    val outlineStroke = strokePx(widthDp = 1.45f, scale = ctx.scale)
    val digitSize = (104f * ctx.scale).sp
    val dotSize = (22f * ctx.scale).coerceAtLeast(4f).dp
    val h1 = ctx.hoursPadded.getOrElse(0) { '0' }.toString()
    val h2 = ctx.hoursPadded.getOrElse(1) { '0' }.toString()
    val m1 = ctx.minutes.getOrElse(0) { '0' }.toString()
    val m2 = ctx.minutes.getOrElse(1) { '0' }.toString()

    val digitStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = serifFont,
        fontWeight = FontWeight.Black,
        fontSize = digitSize,
        lineHeight = digitSize * 0.88f,
        fontFeatureSettings = "tnum",
        drawStyle = if (ctx.isAodMode) {
            Stroke(width = outlineStroke, join = StrokeJoin.Round, cap = StrokeCap.Round)
        } else {
            null
        },
        shadow = if (ctx.isAodMode) null else shadow,
    ).withNumberWidth(ctx.numberWidth)
    val spacingDelta = ctx.letterSpacingSp * 1.4f
    val clusterWidthDp = ((178f + spacingDelta * 1.6f).coerceIn(156f, 236f) * ctx.widthScale.coerceAtLeast(0.85f) * ctx.scale).dp
    // Keep internal stagger bounds collision-free so heightScale compresses glyphs instead of crushing row 2 into row 1
    val clusterHeightDp = ((222f + spacingDelta * 1.8f).coerceIn(204f, 286f) * ctx.scale).dp
    val staggerOffsetDp = ((34f + spacingDelta * 0.35f).coerceIn(22f, 52f) * ctx.scale).dp
    val colonGapDp = ((18f + ctx.letterSpacingSp * 0.7f).coerceAtLeast(10f) * ctx.scale).dp
    val safeHeightScaleY = ctx.heightScale.coerceIn(0.72f, 1.38f)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (14f * ctx.scale).dp),
    ) {
        // Top-aligned stacked `dd MMMM` / `EEEE` in crisp white
        Column(
            horizontalAlignment = ctx.horizontalAlignment,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = "${ctx.dayOfMonthPadded} ${ctx.monthFull}",
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = labelFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (13.5f * ctx.scale).sp,
                    lineHeight = (16f * ctx.scale).sp,
                    shadow = shadow,
                ),
                color = Color.White.copy(alpha = if (ctx.isAodMode) 0.72f else 0.94f),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = ctx.dayFull,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = labelFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (13.5f * ctx.scale).sp,
                    lineHeight = (16f * ctx.scale).sp,
                    shadow = shadow,
                ),
                color = Color.White.copy(alpha = if (ctx.isAodMode) 0.64f else 0.88f),
                maxLines = 1,
                softWrap = false,
            )
        }

        Spacer(Modifier.height((6f * ctx.scale).dp))

        // Bounded staggered 2x2 diagonal serif composition; heightScale scales vertically around center without collapsing rows
        Box(
            modifier = Modifier
                .width(clusterWidthDp)
                .height(clusterHeightDp)
                .stretchedVertical(safeHeightScaleY),
        ) {
            // H1 — upper-left
            Text(
                text = h1,
                style = digitStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(start = (6f * ctx.scale).dp, top = 0.dp),
            )
            // H2 — mid-right
            Text(
                text = h2,
                style = digitStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = (12f * ctx.scale).dp, top = staggerOffsetDp),
            )
            // M1 — mid-left
            Text(
                text = m1,
                style = digitStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = (14f * ctx.scale).dp, bottom = staggerOffsetDp),
            )
            // M2 — lower-right
            Text(
                text = m2,
                style = digitStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = (6f * ctx.scale).dp, bottom = 0.dp),
            )
            // Two contrasting circular colon dots centered vertically between rows
            Column(
                verticalArrangement = Arrangement.spacedBy(colonGapDp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.align(Alignment.Center),
            ) {
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(ctx.colors.dividerAccent)
                )
                Box(
                    modifier = Modifier
                        .size(dotSize)
                        .clip(CircleShape)
                        .background(ctx.colors.dividerAccent)
                )
            }
        }
    }
}
