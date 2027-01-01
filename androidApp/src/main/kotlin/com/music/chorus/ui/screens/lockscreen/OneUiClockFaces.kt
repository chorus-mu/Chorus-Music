package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.constants.LockscreenClockFontFamily

private val HourWords = arrayOf(
    "Twelve", "One", "Two", "Three", "Four", "Five",
    "Six", "Seven", "Eight", "Nine", "Ten", "Eleven",
)
private val OnesWords = arrayOf(
    "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
    "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
    "Seventeen", "Eighteen", "Nineteen",
)
private val TensWords = arrayOf("", "", "Twenty", "Thirty", "Forty", "Fifty")

private fun minuteToWords(minute: Int): String = when {
    minute == 0 -> "O'Clock"
    minute < 10 -> "Oh ${OnesWords[minute]}"
    minute < 20 -> OnesWords[minute]
    minute % 10 == 0 -> TensWords[minute / 10]
    else -> "${TensWords[minute / 10]} ${OnesWords[minute % 10]}"
}

private fun Modifier.rotatedVerticalBox(degrees: Float): Modifier = this
    .layout { measurable, constraints ->
        val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
        layout(placeable.height, placeable.width) {
            placeable.place(
                x = (placeable.height - placeable.width) / 2,
                y = (placeable.width - placeable.height) / 2,
            )
        }
    }
    .graphicsLayer { rotationZ = degrees }

/**
 * One UI - 2: ONEUI_CONDENSED_VERTICAL
 * Tall rotated/vertical condensed sans `HH:mm` with compact rotated date label.
 */
@Composable
internal fun OneUiCondensedVerticalClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val strokeW = remember(ctx.scale) { (2.0f * ctx.scale).coerceAtLeast(1.0f) }
    val timeStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontSize = (92f * ctx.scale).sp,
        lineHeight = (88f * ctx.scale).sp,
        letterSpacing = ((1.5f + ctx.letterSpacingSp * 0.4f) * ctx.scale).sp,
        drawStyle = if (ctx.isAodMode) Stroke(width = strokeW * 2f, join = StrokeJoin.Round) else null,
    ).applyClockNumberWidth(ctx.numberWidth)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(
            text = "${ctx.dayShortUpper} ${ctx.dayOfMonthShort}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = (13f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Box(modifier = Modifier.rotatedVerticalBox(-90f)) {
            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = timeStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * One UI - 3: ONEUI_OUTLINE_GRADIENT_STACK
 * Tall outlined vertical-gradient stacked numerals (`HH / mm`) with right-side vertical date rail.
 */
@Composable
internal fun OneUiOutlineGradientStackClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val strokeW = remember(ctx.scale) { (2.5f * ctx.scale).coerceAtLeast(1.15f) }
    val shadow = rememberClockShadow(ctx.isAodMode, ctx.scale)
    val gradient = remember(ctx.colors.primary, ctx.colors.secondary, ctx.isAodMode) {
        Brush.verticalGradient(
            listOf(
                ctx.colors.primary,
                ctx.colors.secondary.copy(alpha = if (ctx.isAodMode) 0.58f else 0.88f),
                Color.White.copy(alpha = if (ctx.isAodMode) 0.42f else 0.78f),
            )
        )
    }
    val style = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontSize = (128f * ctx.scale).sp,
        lineHeight = (108f * ctx.scale).sp,
        letterSpacing = ((2f + ctx.letterSpacingSp * 0.4f) * ctx.scale).sp,
        brush = gradient,
        drawStyle = Stroke(width = strokeW * 2f, join = StrokeJoin.Round, cap = StrokeCap.Round),
        shadow = shadow,
    ).applyClockNumberWidth(ctx.numberWidth)
    val rowGap = ((4f + ctx.letterSpacingSp * 0.4f).coerceAtLeast(3f) * ctx.scale).dp

    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = when (ctx.alignment) {
            pushkar.chorus.music.constants.LockscreenClockAlignment.START -> Arrangement.Start
            pushkar.chorus.music.constants.LockscreenClockAlignment.CENTER -> Arrangement.Center
            pushkar.chorus.music.constants.LockscreenClockAlignment.END -> Arrangement.End
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = (12f * ctx.scale).dp),
    ) {
        Column(
            horizontalAlignment = ctx.horizontalAlignment,
            verticalArrangement = Arrangement.spacedBy(rowGap),
            modifier = Modifier
                .clockStretchedVertical((1.22f * ctx.heightScale).coerceAtLeast(0.92f))
                .graphicsLayer {
                    scaleX = ctx.widthScale
                    transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
                },
        ) {
            Text(text = ctx.hoursPadded, style = style, maxLines = 1, softWrap = false)
            Text(text = ctx.minutes, style = style, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.width((10f * ctx.scale).dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy((4f * ctx.scale).dp),
            modifier = Modifier.padding(top = (8f * ctx.scale).dp),
        ) {
            listOf(ctx.dayOfMonthShort, "/", ctx.monthNumberShort).forEach { token ->
                Text(
                    text = token,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = labelFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = (11f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Box(
                modifier = Modifier
                    .rotatedVerticalBox(90f)
                    .clip(RoundedCornerShape(percent = 50))
                    .border((1f * ctx.scale).coerceAtLeast(0.6f).dp, ctx.colors.label.copy(alpha = 0.55f), RoundedCornerShape(percent = 50))
                    .padding(horizontal = (8f * ctx.scale).dp, vertical = (2.5f * ctx.scale).dp),
            ) {
                Text(
                    text = ctx.dayFullUpper,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = labelFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (9.5f * ctx.scale).sp,
                        letterSpacing = (1.2f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * One UI - 4: ONEUI_OUTLINE_GRADIENT_INLINE
 * Tall outlined inline `HHmm` with vertical gradient fading toward transparent bottom + date below.
 */
@Composable
internal fun OneUiOutlineGradientInlineClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val strokeW = remember(ctx.scale) { (2.5f * ctx.scale).coerceAtLeast(1.15f) }
    val shadow = rememberClockShadow(ctx.isAodMode, ctx.scale)
    val gradient = remember(ctx.colors.primary, ctx.colors.secondary, ctx.isAodMode) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = if (ctx.isAodMode) 0.72f else 0.96f),
                ctx.colors.primary,
                ctx.colors.secondary.copy(alpha = if (ctx.isAodMode) 0.30f else 0.44f),
            )
        )
    }
    val style = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontSize = (118f * ctx.scale).sp,
        lineHeight = (102f * ctx.scale).sp,
        letterSpacing = ((1.2f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
        brush = gradient,
        drawStyle = Stroke(width = strokeW * 2f, join = StrokeJoin.Round, cap = StrokeCap.Round),
        shadow = shadow,
    ).applyClockNumberWidth(ctx.numberWidth)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Box(modifier = Modifier.clockStretchedVertical((1.42f * ctx.heightScale).coerceAtLeast(0.95f))) {
            Text(text = ctx.compactTimeFourDigits, style = style, maxLines = 1, softWrap = false)
        }
        Spacer(Modifier.height((8f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFullUpper} / ${ctx.monthShortUpper} ${ctx.dayOfMonthPadded}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.Medium,
                fontSize = (12f * ctx.scale).sp,
                letterSpacing = (2.0f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * One UI - 5: ONEUI_DOT_CENTER_STACK
 * Clean bold/regular stacked `HH / mm` with subtle center dot accent + date below.
 */
@Composable
internal fun OneUiDotCenterStackClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.JETBRAINS_MONO) }
    val style = MaterialTheme.typography.displayLarge.copy(
        fontFamily = font,
        fontWeight = if (ctx.isAodMode) FontWeight.Normal else FontWeight.Medium,
        fontSize = (64f * ctx.scale).sp,
        lineHeight = (62f * ctx.scale).sp,
        letterSpacing = ((2f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)
    val rowGap = ((6f + ctx.letterSpacingSp * 0.4f).coerceAtLeast(3f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(text = ctx.hoursPadded, style = style, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        Spacer(Modifier.height(rowGap * 0.5f))
        Box(
            modifier = Modifier
                .size((6f * ctx.scale).coerceAtLeast(2f).dp)
                .clip(CircleShape)
                .background(ctx.colors.accent)
        )
        Spacer(Modifier.height(rowGap * 0.5f))
        Text(text = ctx.minutes, style = style, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFullUpper}, ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = font,
                fontSize = (11.5f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * One UI - 6: ONEUI_THIN_CLEAN_STACK
 * Top-left date + ultra-thin tall stacked `HH / mm`.
 */
@Composable
internal fun OneUiThinCleanStackClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.INTER) }
    val shadow = rememberClockShadow(ctx.isAodMode, ctx.scale)
    val style = MaterialTheme.typography.displayLarge.copy(
        fontFamily = font,
        fontWeight = FontWeight.Light,
        fontSize = (84f * ctx.scale).sp,
        lineHeight = (78f * ctx.scale).sp,
        letterSpacing = ((1f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
        shadow = shadow,
    ).applyClockNumberWidth(ctx.numberWidth)
    val rowGap = ((ctx.letterSpacingSp * 0.4f).coerceAtLeast(2f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier.fillMaxWidth().padding(horizontal = (16f * ctx.scale).dp),
    ) {
        Text(
            text = ctx.classicDateLine,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = font,
                fontWeight = FontWeight.Normal,
                fontSize = (14f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.align(ctx.horizontalAlignment),
        )
        Spacer(Modifier.height((8f * ctx.scale).dp))
        Column(
            horizontalAlignment = ctx.horizontalAlignment,
            verticalArrangement = Arrangement.spacedBy(rowGap),
            modifier = Modifier
                .clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))
                .graphicsLayer {
                    scaleX = ctx.widthScale
                    transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
                },
        ) {
            Text(text = ctx.hoursPadded, style = style, color = ctx.colors.primary, maxLines = 1, softWrap = false)
            Text(text = ctx.minutes, style = style, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * One UI - 7: ONEUI_FRAMED_SPLIT
 * Top date above a thin rectangular frame split by a horizontal divider line (`HH / mm`).
 */
@Composable
internal fun OneUiFramedSplitClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val numStyle = MaterialTheme.typography.displayMedium.copy(
        fontFamily = font,
        fontWeight = if (ctx.isAodMode) FontWeight.Normal else FontWeight.SemiBold,
        fontSize = (54f * ctx.scale).sp,
        lineHeight = (54f * ctx.scale).sp,
        letterSpacing = ((1f + ctx.letterSpacingSp * 0.4f) * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)
    val frameBorder = (1.5f * ctx.scale).coerceAtLeast(0.8f).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(
            text = "${ctx.dayFull} ${ctx.dayOfMonthPadded}",
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = font,
                fontWeight = FontWeight.Medium,
                fontSize = (17f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((14f * ctx.scale).dp))
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .border(frameBorder, ctx.colors.primary.copy(alpha = if (ctx.isAodMode) 0.65f else 0.90f))
                .padding(horizontal = (18f * ctx.scale).dp, vertical = (12f * ctx.scale).dp),
        ) {
            Text(text = ctx.hoursPadded, style = numStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
            Spacer(Modifier.height((6f * ctx.scale).dp))
            Box(
                modifier = Modifier
                    .width((62f * ctx.scale).dp)
                    .height(frameBorder)
                    .background(ctx.colors.primary.copy(alpha = 0.72f))
            )
            Spacer(Modifier.height((6f * ctx.scale).dp))
            Text(text = ctx.minutes, style = numStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * One UI - 8: ONEUI_WORD_CLOCK
 * Typographic word clock (`Twelve / Twenty Seven`) with date below.
 */
@Composable
internal fun OneUiWordClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val hourInt = ctx.hoursPadded.toIntOrNull() ?: 12
    val minInt = ctx.minutes.toIntOrNull() ?: 0
    val hourWord = remember(hourInt) { HourWords[hourInt % 12] }
    val minWord = remember(minInt) { minuteToWords(minInt) }
    val wordStyle = MaterialTheme.typography.headlineLarge.copy(
        fontFamily = font,
        fontWeight = if (ctx.isAodMode) FontWeight.Normal else FontWeight.SemiBold,
        fontSize = (36f * ctx.scale).sp,
        lineHeight = (39f * ctx.scale).sp,
        letterSpacing = (ctx.letterSpacingSp * 0.35f * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (18f * ctx.scale).dp)
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Text(text = hourWord, style = wordStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        Text(text = minWord, style = wordStyle, color = ctx.colors.primary.copy(alpha = 0.88f), maxLines = 1, softWrap = false)
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFull}, ${ctx.dayOfMonthPadded} ${ctx.monthFull}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = font,
                fontWeight = FontWeight.Normal,
                fontSize = (13.5f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * One UI - 9: ONEUI_ROTATED_SIDE_RAIL
 * Vertical side-aligned `HH:mm` + uppercase date rail.
 */
@Composable
internal fun OneUiRotatedSideRailClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val timeStyle = MaterialTheme.typography.headlineLarge.copy(
        fontFamily = font,
        fontWeight = if (ctx.isAodMode) FontWeight.Normal else FontWeight.SemiBold,
        fontSize = (36f * ctx.scale).sp,
        letterSpacing = ((0.5f + ctx.letterSpacingSp * 0.35f) * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)

    Box(
        contentAlignment = ctx.boxAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Box(modifier = Modifier.rotatedVerticalBox(-90f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((12f * ctx.scale).dp),
            ) {
                Text(
                    text = "${ctx.hoursPadded}:${ctx.minutes}",
                    style = timeStyle,
                    color = ctx.colors.primary,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = "${ctx.dayShortUpper}, ${ctx.dayOfMonthPadded} ${ctx.monthFullUpper}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = font,
                        fontWeight = FontWeight.Medium,
                        fontSize = (13f * ctx.scale).sp,
                        letterSpacing = (1.6f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}
