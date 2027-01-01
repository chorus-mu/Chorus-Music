package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private fun buildScallopedPath(
    cx: Float,
    cy: Float,
    baseRadius: Float,
    amplitude: Float,
    lobes: Int,
    steps: Int = 144,
): Path = Path().apply {
    for (i in 0..steps) {
        val theta = (i.toFloat() / steps.toFloat()) * 2.0 * PI
        val r = baseRadius + amplitude * sin(lobes * theta).toFloat()
        val x = cx + r * cos(theta).toFloat()
        val y = cy + r * sin(theta).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

/**
 * Pixel 1: PIXEL_SQUIRCLE_DUAL
 * `HH` inside filled squircle + `mm` inside outlined wavy scalloped badge, date below.
 */
@Composable
internal fun PixelSquircleDualClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val shadow = rememberClockShadow(ctx.isAodMode, ctx.scale)
    val badgeSize = (82f * ctx.scale).dp
    val squircleShape = RoundedCornerShape((22f * ctx.scale).dp)
    val gap = ((14f + ctx.letterSpacingSp * 0.8f).coerceAtLeast(6f) * ctx.scale).dp
    val strokeW = ((3.4f * ctx.scale).coerceAtLeast(1.2f)).dp
    val digitStyle = MaterialTheme.typography.headlineLarge.copy(
        fontFamily = font,
        fontWeight = FontWeight.Bold,
        fontSize = (36f * ctx.scale).sp,
        lineHeight = (38f * ctx.scale).sp,
        shadow = null,
    ).applyClockNumberWidth(ctx.numberWidth)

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
        Row(
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(badgeSize)
                    .clip(squircleShape)
                    .then(
                        if (ctx.isAodMode) {
                            Modifier.border(strokeW * 0.7f, ctx.colors.primary, squircleShape)
                        } else {
                            Modifier.background(ctx.colors.primary)
                        }
                    ),
            ) {
                Text(
                    text = ctx.hoursPadded,
                    style = digitStyle,
                    color = if (ctx.isAodMode) ctx.colors.primary else Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Box(contentAlignment = Alignment.Center, modifier = Modifier.size(badgeSize)) {
                Canvas(modifier = Modifier.size(badgeSize)) {
                    val path = buildScallopedPath(
                        cx = size.width / 2f,
                        cy = size.height / 2f,
                        baseRadius = size.minDimension * 0.43f,
                        amplitude = size.minDimension * 0.042f,
                        lobes = 6,
                    )
                    drawPath(
                        path = path,
                        color = ctx.colors.primary,
                        style = Stroke(width = strokeW.toPx(), join = StrokeJoin.Round),
                    )
                }
                Text(
                    text = ctx.minutes,
                    style = digitStyle,
                    color = if (ctx.isAodMode) ctx.colors.primary else Color.White,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFullUpper} · ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = (13f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
                shadow = shadow,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Pixel 2: PIXEL_STICKER_LIME
 * Expressive skewed bold `HH:mm` with angled day pill badge + circular date badge.
 */
@Composable
internal fun PixelStickerLimeClockFace(ctx: ClockFaceRenderContext) {
    val displayFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.ANTON) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val strokeW = remember(ctx.scale) { (2.0f * ctx.scale).coerceAtLeast(1.0f) }
    val numStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = displayFont,
        fontWeight = FontWeight.Normal,
        fontSize = (78f * ctx.scale).sp,
        lineHeight = (74f * ctx.scale).sp,
        letterSpacing = ((-1.5f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
        drawStyle = if (ctx.isAodMode) Stroke(width = strokeW * 2f, join = StrokeJoin.Round) else null,
    ).applyClockNumberWidth(ctx.numberWidth)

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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy((8f * ctx.scale).dp),
        ) {
            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = numStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.graphicsLayer { rotationZ = -6f },
            )
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((4f * ctx.scale).dp),
            ) {
                Text(
                    text = ctx.monthFullUpper,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = labelFont,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = (13f * ctx.scale).sp,
                        letterSpacing = (0.8f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size((30f * ctx.scale).coerceAtLeast(10f).dp)
                        .clip(CircleShape)
                        .border((1.8f * ctx.scale).coerceAtLeast(0.8f).dp, ctx.colors.primary, CircleShape),
                ) {
                    Text(
                        text = ctx.dayOfMonthShort,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = labelFont,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = (14f * ctx.scale).sp,
                        ),
                        color = ctx.colors.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Box(
            modifier = Modifier
                .graphicsLayer { rotationZ = -5f }
                .clip(RoundedCornerShape(percent = 50))
                .then(
                    if (ctx.isAodMode) {
                        Modifier.border((1.2f * ctx.scale).coerceAtLeast(0.7f).dp, ctx.colors.primary, RoundedCornerShape(percent = 50))
                    } else {
                        Modifier.background(Color.White.copy(alpha = 0.94f))
                    }
                )
                .padding(horizontal = (12f * ctx.scale).dp, vertical = (3f * ctx.scale).dp),
        ) {
            Text(
                text = ctx.dayFullUpper,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = labelFont,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = (11f * ctx.scale).sp,
                    letterSpacing = (1.1f * ctx.scale).sp,
                ),
                color = if (ctx.isAodMode) ctx.colors.primary else Color(0xFF121214),
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

/**
 * Pixel 3: PIXEL_STACKED_CONDENSED_DAY
 * Tight left-aligned block: `HHmm` (dual-tone) / `WEDNESDAY` / `30/4`.
 */
@Composable
internal fun PixelStackedCondensedDayClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val strokeW = remember(ctx.scale) { (1.9f * ctx.scale).coerceAtLeast(0.95f) }
    val rowSize = (54f * ctx.scale).sp
    val rowStyle = MaterialTheme.typography.displayMedium.copy(
        fontFamily = condensedFont,
        fontWeight = FontWeight.Normal,
        fontSize = rowSize,
        lineHeight = rowSize * 0.84f,
        letterSpacing = ((0.5f + ctx.letterSpacingSp * 0.4f) * ctx.scale).sp,
        drawStyle = if (ctx.isAodMode) Stroke(width = strokeW * 2f, join = StrokeJoin.Round) else null,
    ).applyClockNumberWidth(ctx.numberWidth)
    val rowGap = ((ctx.letterSpacingSp * 0.3f).coerceAtLeast(1.5f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        verticalArrangement = Arrangement.spacedBy(rowGap),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.50f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = ctx.hoursPadded, style = rowStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
            Text(text = ctx.minutes, style = rowStyle, color = ctx.colors.secondary, maxLines = 1, softWrap = false)
        }
        Text(text = ctx.dayFullUpper, style = rowStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
        Text(text = ctx.dateSlashShort, style = rowStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
    }
}

/**
 * Pixel 4: PIXEL_FRAMED_AMPM
 * Rounded dark container with tall `HH`, stacked `mm` + vertical `AM/PM` pill, and date below.
 */
@Composable
internal fun PixelFramedAmPmClockFace(ctx: ClockFaceRenderContext) {
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.BEBAS_NEUE) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val cardShape = RoundedCornerShape((22f * ctx.scale).dp)
    val hourStyle = MaterialTheme.typography.displayLarge.copy(
        fontFamily = condensedFont,
        fontSize = (94f * ctx.scale).sp,
        lineHeight = (88f * ctx.scale).sp,
        letterSpacing = (ctx.letterSpacingSp * 0.35f * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)
    val minStyle = MaterialTheme.typography.displaySmall.copy(
        fontFamily = condensedFont,
        fontSize = (46f * ctx.scale).sp,
        lineHeight = (44f * ctx.scale).sp,
        letterSpacing = (ctx.letterSpacingSp * 0.25f * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)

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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(cardShape)
                .background(if (ctx.isAodMode) Color.Transparent else Color.White.copy(alpha = 0.08f))
                .border((1.4f * ctx.scale).coerceAtLeast(0.7f).dp, ctx.colors.primary.copy(alpha = 0.28f), cardShape)
                .padding(horizontal = (18f * ctx.scale).dp, vertical = (10f * ctx.scale).dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((10f * ctx.scale).dp),
            ) {
                Text(text = ctx.hoursPadded, style = hourStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy((4f * ctx.scale).dp),
                ) {
                    Text(text = ctx.minutes, style = minStyle, color = ctx.colors.primary, maxLines = 1, softWrap = false)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .clip(RoundedCornerShape((6f * ctx.scale).dp))
                            .background(ctx.colors.primary.copy(alpha = if (ctx.isAodMode) 0.12f else 0.22f))
                            .padding(horizontal = (7f * ctx.scale).dp, vertical = (2f * ctx.scale).dp),
                    ) {
                        Text(
                            text = ctx.amPmUpper,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = labelFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = (11f * ctx.scale).sp,
                            ),
                            color = ctx.colors.primary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height((8f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFullUpper} · ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = (12.5f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Pixel 5: PIXEL_CAPSULE_PILL
 * Bold `HH:mm` inside a crisp pill outline with date below.
 */
@Composable
internal fun PixelCapsulePillClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val pillShape = RoundedCornerShape(percent = 50)
    val timeStyle = MaterialTheme.typography.displayMedium.copy(
        fontFamily = font,
        fontWeight = FontWeight.ExtraBold,
        fontSize = (50f * ctx.scale).sp,
        letterSpacing = ((0.5f + ctx.letterSpacingSp * 0.45f) * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)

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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(pillShape)
                .border((2.4f * ctx.scale).coerceAtLeast(1.0f).dp, ctx.colors.primary, pillShape)
                .padding(horizontal = (24f * ctx.scale).dp, vertical = (10f * ctx.scale).dp),
        ) {
            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = timeStyle,
                color = ctx.colors.primary,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFullUpper} · ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = font,
                fontWeight = FontWeight.SemiBold,
                fontSize = (12.5f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
            ),
            color = ctx.colors.label,
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * Pixel 6: PIXEL_TELEMETRY_PILL
 * Compact filled `HH:mm` pill header above left-aligned stacked date lines (no fake battery/weather).
 */
@Composable
internal fun PixelTelemetryPillClockFace(ctx: ClockFaceRenderContext) {
    val font = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val condensedFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD) }
    val pillShape = RoundedCornerShape(percent = 50)
    val timeStyle = MaterialTheme.typography.headlineMedium.copy(
        fontFamily = font,
        fontWeight = FontWeight.ExtraBold,
        fontSize = (28f * ctx.scale).sp,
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
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(pillShape)
                .then(
                    if (ctx.isAodMode) {
                        Modifier.border((1.4f * ctx.scale).coerceAtLeast(0.8f).dp, ctx.colors.primary, pillShape)
                    } else {
                        Modifier.background(ctx.colors.primary)
                    }
                )
                .padding(horizontal = (14f * ctx.scale).dp, vertical = (4f * ctx.scale).dp),
        ) {
            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = timeStyle,
                color = if (ctx.isAodMode) ctx.colors.primary else Color(0xFF121214),
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy((8f * ctx.scale).dp)) {
            Box(
                modifier = Modifier
                    .padding(top = (4f * ctx.scale).dp)
                    .size((5f * ctx.scale).coerceAtLeast(2f).dp)
                    .clip(CircleShape)
                    .background(ctx.colors.primary)
            )
            Column(verticalArrangement = Arrangement.spacedBy((2f * ctx.scale).dp)) {
                Text(
                    text = "${ctx.monthFullUpper} ${ctx.dayOfMonthPadded}",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = condensedFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = (18f * ctx.scale).sp,
                        letterSpacing = (0.8f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label,
                    maxLines = 1,
                    softWrap = false,
                )
                Text(
                    text = ctx.dayFullUpper,
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = font,
                        fontWeight = FontWeight.Medium,
                        fontSize = (12.5f * ctx.scale).sp,
                        letterSpacing = (1.2f * ctx.scale).sp,
                    ),
                    color = ctx.colors.label.copy(alpha = ctx.colors.label.alpha * 0.72f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * Pixel 7: PIXEL_SCALLOPED_CHECK
 * Wavy scalloped circular analog dial with thick check-style hour/minute hands and optional second dot.
 */
@Composable
internal fun PixelScallopedCheckClockFace(ctx: ClockFaceRenderContext) {
    val liveSeconds by produceState(initialValue = 0, ctx.isAodMode) {
        while (isActive) {
            val cal = Calendar.getInstance()
            value = cal.get(Calendar.HOUR) * 3600 + cal.get(Calendar.MINUTE) * 60 + cal.get(Calendar.SECOND)
            delay(if (ctx.isAodMode) 15_000L else 1000L)
        }
    }
    val dialSize: Dp = (188f * ctx.scale * ctx.heightScale.coerceIn(0.72f, 1.38f)).dp
    val handMul = ctx.numberWidth.coerceIn(0.72f, 1.38f)

    Box(
        contentAlignment = ctx.boxAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Canvas(modifier = Modifier.size(dialSize)) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val r = size.minDimension * 0.43f
            val scalloped = buildScallopedPath(cx, cy, r, size.minDimension * 0.032f, lobes = 10)
            drawPath(
                path = scalloped,
                color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.52f else 0.72f),
                style = Stroke(width = (1.8f * ctx.scale).coerceAtLeast(0.8f).dp.toPx()),
            )

            val hourAngle = ((liveSeconds / 3600f) % 12f) * 30.0 * PI / 180.0
            val minAngle = ((liveSeconds % 3600) / 60f) * 6.0 * PI / 180.0
            val secAngle = (liveSeconds % 60) * 6.0 * PI / 180.0

            val hourEnd = Offset(cx + sin(hourAngle).toFloat() * r * 0.48f, cy - cos(hourAngle).toFloat() * r * 0.48f)
            val minEnd = Offset(cx + sin(minAngle).toFloat() * r * 0.68f, cy - cos(minAngle).toFloat() * r * 0.68f)
            val handStroke = (10f * ctx.scale * handMul).coerceAtLeast(2.4f).dp.toPx()

            drawLine(ctx.colors.primary, Offset(cx, cy), hourEnd, strokeWidth = handStroke, cap = StrokeCap.Round)
            drawLine(ctx.colors.primary, Offset(cx, cy), minEnd, strokeWidth = handStroke, cap = StrokeCap.Round)

            if (!ctx.isAodMode) {
                val dotCenter = Offset(cx + sin(secAngle).toFloat() * r * 0.80f, cy - cos(secAngle).toFloat() * r * 0.80f)
                drawCircle(ctx.colors.accent, radius = (4.8f * ctx.scale).coerceAtLeast(1.8f).dp.toPx(), center = dotCenter)
            }
        }
    }
}
