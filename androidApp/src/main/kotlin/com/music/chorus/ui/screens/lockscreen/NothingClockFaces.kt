package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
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
import kotlin.math.min
import kotlin.math.sin

private val NothingDialRed = Color(0xFFD71921)

/**
 * 5×7 dot-matrix / pixel glyph bitmaps for digits 0–9.
 * Used by NOTHING_DOT_TWO_TONE, NOTHING_NDOT_META, and NOTHING_PIXEL_ROUNDED.
 */
private val DotGlyph5x7: Array<Array<String>> = arrayOf(
    arrayOf("01110", "10001", "10001", "10001", "10001", "10001", "01110"), // 0
    arrayOf("00100", "01100", "00100", "00100", "00100", "00100", "01110"), // 1
    arrayOf("01110", "10001", "00001", "00110", "01000", "10000", "11111"), // 2
    arrayOf("01110", "10001", "00001", "00110", "00001", "10001", "01110"), // 3
    arrayOf("00010", "00110", "01010", "10010", "11111", "00010", "00010"), // 4
    arrayOf("11111", "10000", "11110", "00001", "00001", "10001", "01110"), // 5
    arrayOf("01110", "10000", "11110", "10001", "10001", "10001", "01110"), // 6
    arrayOf("11111", "00001", "00010", "00100", "01000", "01000", "01000"), // 7
    arrayOf("01110", "10001", "10001", "01110", "10001", "10001", "01110"), // 8
    arrayOf("01110", "10001", "10001", "01111", "00001", "00010", "01100"), // 9
)

/**
 * Compact 3×5 bitmap for chunky stepped pixel silhouettes (NOTHING_PIXEL_ROUNDED)
 * and sliced block-grid silhouettes (NOTHING_SEGMENT_GRID).
 */
private val GridGlyph3x5: Array<Array<String>> = arrayOf(
    arrayOf("111", "101", "101", "101", "111"), // 0
    arrayOf("010", "110", "010", "010", "111"), // 1
    arrayOf("111", "001", "111", "100", "111"), // 2
    arrayOf("111", "001", "011", "001", "111"), // 3
    arrayOf("101", "101", "111", "001", "001"), // 4
    arrayOf("111", "100", "111", "001", "111"), // 5
    arrayOf("111", "100", "111", "101", "111"), // 6
    arrayOf("111", "001", "001", "010", "010"), // 7
    arrayOf("111", "101", "111", "101", "111"), // 8
    arrayOf("111", "101", "111", "001", "111"), // 9
)

/**
 * Vector polylines in normalized [0..1] × [0..1] space for wide geometric / angular wireframe digits.
 * Each digit is a list of connected strokes (List<Offset>).
 */
private val AngularDigitPaths: Array<List<List<Offset>>> = arrayOf(
    // 0
    listOf(listOf(Offset(0.18f, 0.04f), Offset(0.82f, 0.04f), Offset(0.96f, 0.22f), Offset(0.96f, 0.78f), Offset(0.82f, 0.96f), Offset(0.18f, 0.96f), Offset(0.04f, 0.78f), Offset(0.04f, 0.22f), Offset(0.18f, 0.04f))),
    // 1
    listOf(listOf(Offset(0.24f, 0.22f), Offset(0.56f, 0.04f), Offset(0.56f, 0.96f)), listOf(Offset(0.18f, 0.96f), Offset(0.88f, 0.96f))),
    // 2
    listOf(listOf(Offset(0.06f, 0.16f), Offset(0.22f, 0.04f), Offset(0.82f, 0.04f), Offset(0.94f, 0.20f), Offset(0.94f, 0.40f), Offset(0.06f, 0.96f), Offset(0.96f, 0.96f))),
    // 3
    listOf(listOf(Offset(0.08f, 0.04f), Offset(0.82f, 0.04f), Offset(0.94f, 0.20f), Offset(0.94f, 0.36f), Offset(0.76f, 0.48f), Offset(0.32f, 0.48f)), listOf(Offset(0.76f, 0.48f), Offset(0.94f, 0.62f), Offset(0.94f, 0.78f), Offset(0.78f, 0.96f), Offset(0.08f, 0.96f))),
    // 4
    listOf(listOf(Offset(0.54f, 0.04f), Offset(0.04f, 0.30f), Offset(0.04f, 0.56f), Offset(0.96f, 0.56f)), listOf(Offset(0.94f, 0.04f), Offset(0.94f, 0.96f))),
    // 5
    listOf(listOf(Offset(0.94f, 0.04f), Offset(0.06f, 0.04f), Offset(0.06f, 0.48f), Offset(0.84f, 0.48f), Offset(0.96f, 0.62f), Offset(0.96f, 0.76f), Offset(0.52f, 0.96f), Offset(0.06f, 0.96f))),
    // 6
    listOf(listOf(Offset(0.78f, 0.04f), Offset(0.24f, 0.04f), Offset(0.06f, 0.26f), Offset(0.06f, 0.78f), Offset(0.22f, 0.96f), Offset(0.80f, 0.96f), Offset(0.94f, 0.78f), Offset(0.94f, 0.62f), Offset(0.80f, 0.48f), Offset(0.06f, 0.48f))),
    // 7
    listOf(listOf(Offset(0.06f, 0.04f), Offset(0.94f, 0.04f), Offset(0.94f, 0.16f), Offset(0.38f, 0.96f))),
    // 8
    listOf(listOf(Offset(0.22f, 0.04f), Offset(0.78f, 0.04f), Offset(0.92f, 0.20f), Offset(0.92f, 0.36f), Offset(0.76f, 0.48f), Offset(0.24f, 0.48f), Offset(0.08f, 0.36f), Offset(0.08f, 0.20f), Offset(0.22f, 0.04f)), listOf(Offset(0.24f, 0.48f), Offset(0.06f, 0.62f), Offset(0.06f, 0.78f), Offset(0.22f, 0.96f), Offset(0.78f, 0.96f), Offset(0.94f, 0.78f), Offset(0.94f, 0.62f), Offset(0.76f, 0.48f))),
    // 9
    listOf(listOf(Offset(0.94f, 0.50f), Offset(0.20f, 0.50f), Offset(0.06f, 0.36f), Offset(0.06f, 0.20f), Offset(0.22f, 0.04f), Offset(0.80f, 0.04f), Offset(0.94f, 0.22f), Offset(0.94f, 0.76f), Offset(0.72f, 0.96f), Offset(0.20f, 0.96f))),
)

/**
 * Wide, flat-ended geometric/cyber stroke paths (in [0..1] × [0..1]) for NOTHING_WIDE_CYBER.
 */
private val WideCyberDigitPaths: Array<List<List<Offset>>> = arrayOf(
    // 0
    listOf(listOf(Offset(0.16f, 0.14f), Offset(0.84f, 0.14f), Offset(0.84f, 0.86f), Offset(0.16f, 0.86f), Offset(0.16f, 0.14f))),
    // 1
    listOf(listOf(Offset(0.30f, 0.14f), Offset(0.54f, 0.14f), Offset(0.54f, 0.86f)), listOf(Offset(0.20f, 0.86f), Offset(0.84f, 0.86f))),
    // 2
    listOf(listOf(Offset(0.08f, 0.14f), Offset(0.86f, 0.14f), Offset(0.86f, 0.50f), Offset(0.14f, 0.50f), Offset(0.14f, 0.86f), Offset(0.92f, 0.86f))),
    // 3
    listOf(listOf(Offset(0.08f, 0.14f), Offset(0.86f, 0.14f), Offset(0.86f, 0.86f), Offset(0.08f, 0.86f)), listOf(Offset(0.22f, 0.50f), Offset(0.86f, 0.50f))),
    // 4
    listOf(listOf(Offset(0.14f, 0.12f), Offset(0.14f, 0.52f), Offset(0.92f, 0.52f)), listOf(Offset(0.82f, 0.12f), Offset(0.82f, 0.88f))),
    // 5
    listOf(listOf(Offset(0.92f, 0.14f), Offset(0.14f, 0.14f), Offset(0.14f, 0.50f), Offset(0.86f, 0.50f), Offset(0.86f, 0.86f), Offset(0.08f, 0.86f))),
    // 6
    listOf(listOf(Offset(0.88f, 0.14f), Offset(0.14f, 0.14f), Offset(0.14f, 0.86f), Offset(0.86f, 0.86f), Offset(0.86f, 0.50f), Offset(0.14f, 0.50f))),
    // 7
    listOf(listOf(Offset(0.08f, 0.14f), Offset(0.90f, 0.14f), Offset(0.68f, 0.88f))),
    // 8
    listOf(listOf(Offset(0.14f, 0.14f), Offset(0.86f, 0.14f), Offset(0.86f, 0.86f), Offset(0.14f, 0.86f), Offset(0.14f, 0.14f)), listOf(Offset(0.14f, 0.50f), Offset(0.86f, 0.50f))),
    // 9
    listOf(listOf(Offset(0.86f, 0.50f), Offset(0.14f, 0.50f), Offset(0.14f, 0.14f), Offset(0.86f, 0.14f), Offset(0.86f, 0.86f), Offset(0.12f, 0.86f))),
)

@Composable
private fun NothingDateLabel(
    text: String,
    ctx: ClockFaceRenderContext,
    color: Color = ctx.colors.label,
    fontSizeSp: Float = 17f,
    letterSpacingSp: Float = 0.2f,
    uppercaseFont: Boolean = false,
) {
    val font = remember(uppercaseFont) {
        LockscreenFontRegistry.fontFamilyFor(
            if (uppercaseFont) LockscreenClockFontFamily.DOTGOTHIC16 else LockscreenClockFontFamily.OUTFIT
        )
    }
    val shadow = rememberClockShadow(ctx.isAodMode, ctx.scale)
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium.copy(
            fontFamily = font,
            fontWeight = if (uppercaseFont) FontWeight.Normal else FontWeight.Medium,
            fontSize = (fontSizeSp * ctx.scale).sp,
            letterSpacing = (letterSpacingSp * ctx.scale).sp,
            shadow = shadow,
        ),
        color = color,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * Nothing - 2: NOTHING_DOT_TWO_TONE
 * Centered date above circular dot-matrix numerals (`hmm`, no colon):
 * hour digit(s) in full primary color, minute digits in dimmed secondary opacity (~0.55f).
 */
@Composable
internal fun NothingDotTwoToneClockFace(ctx: ClockFaceRenderContext) {
    val hourDigits = remember(ctx.hoursDisplay) { ctx.hoursDisplay.filter { it.isDigit() } }
    val minuteDigits = remember(ctx.minutes) { ctx.minutes.filter { it.isDigit() } }
    val totalDigits = hourDigits.length + minuteDigits.length
    val baseCell = (11.5f * ctx.scale * ctx.numberWidth.coerceIn(0.72f, 1.25f)).dp
    val digitGap = ((14f + ctx.letterSpacingSp * 1.4f).coerceAtLeast(4f) * ctx.scale).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp
    val hourColor = ctx.colors.primary
    val minuteColor = ctx.colors.primary.copy(alpha = (ctx.colors.primary.alpha * 0.55f).coerceAtLeast(0.32f))
    val canvasWidth: Dp = baseCell * (5 * totalDigits) + digitGap * (totalDigits - 1).coerceAtLeast(0)
    val canvasHeight: Dp = baseCell * 7

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Box(
            modifier = Modifier
                .clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f)),
        ) {
            Canvas(modifier = Modifier.size(width = canvasWidth, height = canvasHeight)) {
                val cellPx = baseCell.toPx()
                val gapPx = digitGap.toPx()
                val radius = cellPx * if (ctx.isAodMode) 0.44f else 0.54f
                val strokeOnly = ctx.isAodMode
                val strokeW = (cellPx * 0.16f).coerceAtLeast(1f)
                var xCursor = 0f

                fun drawDotDigit(ch: Char, color: Color) {
                    val idx = (ch - '0').coerceIn(0, 9)
                    val rows = DotGlyph5x7[idx]
                    for (r in rows.indices) {
                        val rowStr = rows[r]
                        for (c in rowStr.indices) {
                            if (rowStr[c] == '1') {
                                val cx = xCursor + (c + 0.5f) * cellPx
                                val cy = (r + 0.5f) * cellPx
                                if (strokeOnly) {
                                    drawCircle(
                                        color = color,
                                        radius = radius,
                                        center = Offset(cx, cy),
                                        style = Stroke(width = strokeW),
                                    )
                                } else {
                                    drawCircle(color = color, radius = radius, center = Offset(cx, cy))
                                }
                            }
                        }
                    }
                    xCursor += 5f * cellPx + gapPx
                }

                hourDigits.forEach { drawDotDigit(it, hourColor) }
                minuteDigits.forEach { drawDotDigit(it, minuteColor) }
            }
        }
    }
}

/**
 * Nothing - 3: NOTHING_RADIAL_ANALOG
 * Centered date above a horizontal stadium/pill-shaped radial tick dial (60 ticks),
 * thick rounded white hour/minute hands, and a thin red second hand with red center cap
 * (second hand hidden in AOD mode for power savings).
 */
@Composable
internal fun NothingRadialAnalogClockFace(ctx: ClockFaceRenderContext) {
    val liveSeconds by produceState(initialValue = 0, ctx.isAodMode) {
        while (isActive) {
            val cal = Calendar.getInstance()
            value = cal.get(Calendar.HOUR) * 3600 +
                cal.get(Calendar.MINUTE) * 60 +
                cal.get(Calendar.SECOND)
            delay(if (ctx.isAodMode) 15_000L else 1000L)
        }
    }

    val dialWidth = (248f * ctx.scale * ctx.widthScale.coerceIn(0.76f, 1.24f)).dp
    val dialHeight = (118f * ctx.scale * ctx.heightScale.coerceIn(0.74f, 1.40f)).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.45f).coerceAtLeast(4f) * ctx.scale).dp
    val handWeightMul = ctx.numberWidth.coerceIn(0.72f, 1.38f)

    val hourTickColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.94f)
    val minuteTickColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.36f)
    val handColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.78f) else Color.White
    val redAccent = if (ctx.isAodMode) NothingDialRed.copy(alpha = 0.70f) else NothingDialRed

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier.fillMaxWidth(),
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Canvas(
            modifier = Modifier
                .width(dialWidth)
                .height(dialHeight),
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val halfW = size.width * 0.48f
            val halfH = size.height * 0.48f
            val cornerR = min(halfW, halfH)
            val straightHalf = (halfW - cornerR).coerceAtLeast(0f)

            // Parametric point on stadium contour for angle theta (0 = 12 o'clock, clockwise)
            fun stadiumPoint(angleRad: Double, insetFraction: Float): Offset {
                val dx = sin(angleRad).toFloat()
                val dy = -cos(angleRad).toFloat()
                // Ray-box intersection with capsule via iterative scaling
                val innerHalfW = (halfW * insetFraction)
                val innerHalfH = (halfH * insetFraction)
                val innerR = min(innerHalfW, innerHalfH)
                val innerStraight = (innerHalfW - innerR).coerceAtLeast(0f)
                // Compute distance along ray to rounded rect boundary
                var lo = 0f
                var hi = halfW * 1.2f
                repeat(14) {
                    val mid = (lo + hi) * 0.5f
                    val px = kotlin.math.abs(dx * mid)
                    val py = kotlin.math.abs(dy * mid)
                    val qx = (px - innerStraight).coerceAtLeast(0f)
                    val sdf = kotlin.math.hypot(qx.toDouble(), py.toDouble()).toFloat() - innerR
                    if (sdf <= 0f) lo = mid else hi = mid
                }
                val dist = (lo + hi) * 0.5f
                return Offset(cx + dx * dist, cy + dy * dist)
            }

            // 60 radial ticks pointing inward from the stadium perimeter
            for (i in 0 until 60) {
                val isHour = (i % 5 == 0)
                val angle = (i * 6.0) * PI / 180.0
                val outer = stadiumPoint(angle, 1.0f)
                val inner = stadiumPoint(angle, if (isHour) 0.72f else 0.80f)
                drawLine(
                    color = if (isHour) hourTickColor else minuteTickColor,
                    start = outer,
                    end = inner,
                    strokeWidth = ((if (isHour) 3.0f else 1.4f) * ctx.scale * handWeightMul).coerceAtLeast(0.8f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            val hourTotal = (liveSeconds / 3600f) % 12f
            val minuteTotal = ((liveSeconds % 3600) / 60f)
            val secondVal = (liveSeconds % 60).toFloat()

            val hourAngle = (hourTotal * 30.0) * PI / 180.0
            val minuteAngle = (minuteTotal * 6.0) * PI / 180.0
            val secondAngle = (secondVal * 6.0) * PI / 180.0

            val hourEnd = stadiumPoint(hourAngle, 0.54f)
            val minuteEnd = stadiumPoint(minuteAngle, 0.78f)
            val baseHandStroke = (ctx.scale * handWeightMul).dp.toPx()

            // Hour hand (thick rounded white with short tail)
            val hourTail = Offset(
                cx - sin(hourAngle).toFloat() * (8f * ctx.scale).dp.toPx(),
                cy + cos(hourAngle).toFloat() * (8f * ctx.scale).dp.toPx(),
            )
            drawLine(
                color = handColor,
                start = hourTail,
                end = hourEnd,
                strokeWidth = (5.2f * baseHandStroke).coerceAtLeast(1.8f),
                cap = StrokeCap.Round,
            )

            // Minute hand
            drawLine(
                color = handColor,
                start = Offset(cx, cy),
                end = minuteEnd,
                strokeWidth = (3.4f * baseHandStroke).coerceAtLeast(1.3f),
                cap = StrokeCap.Round,
            )

            // Red second hand smoothly fades out when entering AOD
            val secondAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
            if (!ctx.isAodMode && secondAlpha > 0.01f) {
                val secEnd = stadiumPoint(secondAngle, 0.84f)
                val secTail = Offset(
                    cx - sin(secondAngle).toFloat() * (14f * ctx.scale).dp.toPx(),
                    cy + cos(secondAngle).toFloat() * (14f * ctx.scale).dp.toPx(),
                )
                drawLine(
                    color = redAccent.copy(alpha = redAccent.alpha * secondAlpha),
                    start = secTail,
                    end = secEnd,
                    strokeWidth = (1.6f * baseHandStroke).coerceAtLeast(0.8f),
                    cap = StrokeCap.Round,
                )
            }

            // Center cap
            drawCircle(
                color = redAccent,
                radius = (4.2f * ctx.scale * handWeightMul).coerceAtLeast(1.5f).dp.toPx(),
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * Nothing - 4: NOTHING_SEGMENT_GRID
 * Left-aligned date above bold block-grid numerals (`hmm`, no colon) composed of rounded
 * outer silhouettes sliced by crisp transparent gridlines/diagonal cuts.
 */
@Composable
internal fun NothingSegmentGridClockFace(ctx: ClockFaceRenderContext) {
    val digits = remember(ctx.hoursDisplay, ctx.minutes) {
        (ctx.hoursDisplay + ctx.minutes).filter { it.isDigit() }
    }
    val cellW = (17f * ctx.scale * ctx.numberWidth.coerceIn(0.70f, 1.32f)).dp
    val cellH = (16f * ctx.scale).dp
    val digitGap = ((12f + ctx.letterSpacingSp * 1.2f).coerceAtLeast(3f) * ctx.scale).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp
    val totalW = cellW * (3 * digits.length) + digitGap * (digits.length - 1).coerceAtLeast(0)
    val totalH = cellH * 5
    val fgColor = ctx.colors.primary

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Box(
            modifier = Modifier
                .clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            Canvas(modifier = Modifier.size(width = totalW, height = totalH)) {
                val cw = cellW.toPx()
                val ch = cellH.toPx()
                val gap = digitGap.toPx()
                val cut = (1.6f * ctx.scale).coerceAtLeast(0.7f).dp.toPx()
                val corner = CornerRadius(min(cw, ch) * 0.24f, min(cw, ch) * 0.24f)
                val strokeOnly = ctx.isAodMode
                val strokeW = (1.5f * ctx.scale).coerceAtLeast(0.8f).dp.toPx()
                var xCursor = 0f

                digits.forEach { chDigit ->
                    val rows = GridGlyph3x5[(chDigit - '0').coerceIn(0, 9)]
                    for (r in rows.indices) {
                        for (c in rows[r].indices) {
                            if (rows[r][c] == '1') {
                                val left = xCursor + c * cw
                                val top = r * ch
                                if (strokeOnly) {
                                    drawRoundRect(
                                        color = fgColor,
                                        topLeft = Offset(left + cut * 0.5f, top + cut * 0.5f),
                                        size = Size(cw - cut, ch - cut),
                                        cornerRadius = corner,
                                        style = Stroke(width = strokeW),
                                    )
                                } else {
                                    drawRoundRect(
                                        color = fgColor,
                                        topLeft = Offset(left, top),
                                        size = Size(cw, ch),
                                        cornerRadius = CornerRadius.Zero,
                                    )
                                }
                            }
                        }
                    }

                    // Slice filled silhouette with crisp transparent gridlines for the stencil look
                    if (!strokeOnly) {
                        for (c in 1..2) {
                            val gx = xCursor + c * cw
                            drawLine(
                                color = Color.Transparent,
                                start = Offset(gx, 0f),
                                end = Offset(gx, size.height),
                                strokeWidth = cut,
                                blendMode = BlendMode.Clear,
                            )
                        }
                        for (r in 1..4) {
                            val gy = r * ch
                            drawLine(
                                color = Color.Transparent,
                                start = Offset(xCursor, gy),
                                end = Offset(xCursor + 3 * cw, gy),
                                strokeWidth = cut,
                                blendMode = BlendMode.Clear,
                            )
                        }
                        // Crisp outer diagonal cut accent on bottom-right corner
                        val cutPath = Path().apply {
                            moveTo(xCursor + 3 * cw - cw * 0.35f, 5 * ch)
                            lineTo(xCursor + 3 * cw, 5 * ch)
                            lineTo(xCursor + 3 * cw, 5 * ch - ch * 0.35f)
                            close()
                        }
                        drawPath(cutPath, color = Color.Transparent, blendMode = BlendMode.Clear)
                    }
                    xCursor += 3f * cw + gap
                }
            }
        }
    }
}

/**
 * Nothing - 5: NOTHING_NDOT_META
 * Left-aligned large circular dot-matrix `h:mm` with colon, followed below by uppercase
 * NDot-style date (`EEE d MMM`) and optional compact dot-matrix status line.
 */
@Composable
internal fun NothingNdotMetaClockFace(ctx: ClockFaceRenderContext) {
    val hourDigits = remember(ctx.hoursDisplay) { ctx.hoursDisplay.filter { it.isDigit() } }
    val minuteDigits = remember(ctx.minutes) { ctx.minutes.filter { it.isDigit() } }
    val baseCell = (9.5f * ctx.scale * ctx.numberWidth.coerceIn(0.72f, 1.25f)).dp
    val digitGap = ((10f + ctx.letterSpacingSp * 1.1f).coerceAtLeast(3f) * ctx.scale).dp
    val colonWidth = (12f * ctx.scale).dp
    val totalDigits = hourDigits.length + minuteDigits.length
    val totalW = baseCell * (5 * totalDigits) + digitGap * totalDigits + colonWidth
    val totalH = baseCell * 7
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Box(modifier = Modifier.clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))) {
            Canvas(modifier = Modifier.size(width = totalW, height = totalH)) {
                val cellPx = baseCell.toPx()
                val gapPx = digitGap.toPx()
                val radius = cellPx * if (ctx.isAodMode) 0.44f else 0.54f
                val strokeOnly = ctx.isAodMode
                val strokeW = (cellPx * 0.16f).coerceAtLeast(1f)
                var xCursor = 0f

                fun drawDotDigit(ch: Char) {
                    val rows = DotGlyph5x7[(ch - '0').coerceIn(0, 9)]
                    for (r in rows.indices) {
                        for (c in rows[r].indices) {
                            if (rows[r][c] == '1') {
                                val center = Offset(xCursor + (c + 0.5f) * cellPx, (r + 0.5f) * cellPx)
                                if (strokeOnly) {
                                    drawCircle(ctx.colors.primary, radius, center, style = Stroke(width = strokeW))
                                } else {
                                    drawCircle(ctx.colors.primary, radius, center)
                                }
                            }
                        }
                    }
                    xCursor += 5f * cellPx + gapPx
                }

                hourDigits.forEach { drawDotDigit(it) }
                // Two stacked round colon dots
                val colonX = xCursor + colonWidth.toPx() * 0.25f
                val c1 = Offset(colonX, 2.2f * cellPx)
                val c2 = Offset(colonX, 4.8f * cellPx)
                if (strokeOnly) {
                    drawCircle(ctx.colors.primary, radius, c1, style = Stroke(width = strokeW))
                    drawCircle(ctx.colors.primary, radius, c2, style = Stroke(width = strokeW))
                } else {
                    drawCircle(ctx.colors.primary, radius, c1)
                    drawCircle(ctx.colors.primary, radius, c2)
                }
                xCursor += colonWidth.toPx()
                minuteDigits.forEach { drawDotDigit(it) }
            }
        }
        Spacer(Modifier.height(rowGap))
        NothingDateLabel(
            text = ctx.nothingDateUpper,
            ctx = ctx,
            fontSizeSp = 15.5f,
            letterSpacingSp = 1.6f,
            uppercaseFont = true,
        )
        val label = ctx.optionalLabel
        if (!label.isNullOrBlank() && ctx.scale >= 0.45f) {
            Spacer(Modifier.height((4f * ctx.scale).dp))
            NothingDateLabel(
                text = label,
                ctx = ctx,
                color = ctx.colors.label.copy(alpha = ctx.colors.label.alpha * 0.85f),
                fontSizeSp = 13.5f,
                letterSpacingSp = 1.2f,
                uppercaseFont = true,
            )
        }
    }
}

/**
 * Nothing - 6: NOTHING_WIDE_CYBER
 * Left-aligned date above wide, heavy, flat-ended geometric/futuristic numerals (`hmm`, no colon).
 */
@Composable
internal fun NothingWideCyberClockFace(ctx: ClockFaceRenderContext) {
    val digits = remember(ctx.hoursDisplay, ctx.minutes) {
        (ctx.hoursDisplay + ctx.minutes).filter { it.isDigit() }
    }
    val digitW = (70f * ctx.scale * ctx.numberWidth.coerceIn(0.72f, 1.32f)).dp
    val digitH = (64f * ctx.scale).dp
    val digitGap = ((10f + ctx.letterSpacingSp * 1.2f).coerceAtLeast(3f) * ctx.scale).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp
    val totalW = digitW * digits.length + digitGap * (digits.length - 1).coerceAtLeast(0)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Box(modifier = Modifier.clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))) {
            Canvas(modifier = Modifier.size(width = totalW, height = digitH)) {
                val dw = digitW.toPx()
                val dh = digitH.toPx()
                val gap = digitGap.toPx()
                val strokeW = (if (ctx.isAodMode) 3.2f else 13.5f) * ctx.scale * ctx.numberWidth.coerceIn(0.75f, 1.25f)
                var xCursor = 0f

                digits.forEach { chDigit ->
                    drawPolylineDigit(
                        strokes = WideCyberDigitPaths[(chDigit - '0').coerceIn(0, 9)],
                        offsetX = xCursor,
                        width = dw,
                        height = dh,
                        color = ctx.colors.primary,
                        strokeWidth = strokeW.dp.toPx().coerceAtLeast(1.4f),
                        cap = StrokeCap.Butt,
                        join = StrokeJoin.Round,
                    )
                    xCursor += dw + gap
                }
            }
        }
    }
}

/**
 * Nothing - 7: NOTHING_ANGULAR_WIREFRAME
 * Left-aligned date above ultra-thin single-stroke angular/chamfered wireframe numerals (`hmm`, no colon).
 */
@Composable
internal fun NothingAngularWireframeClockFace(ctx: ClockFaceRenderContext) {
    val digits = remember(ctx.hoursDisplay, ctx.minutes) {
        (ctx.hoursDisplay + ctx.minutes).filter { it.isDigit() }
    }
    val digitW = (58f * ctx.scale * ctx.numberWidth.coerceIn(0.72f, 1.32f)).dp
    val digitH = (68f * ctx.scale).dp
    val digitGap = ((12f + ctx.letterSpacingSp * 1.2f).coerceAtLeast(3f) * ctx.scale).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp
    val totalW = digitW * digits.length + digitGap * (digits.length - 1).coerceAtLeast(0)

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Box(modifier = Modifier.clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))) {
            Canvas(modifier = Modifier.size(width = totalW, height = digitH)) {
                val dw = digitW.toPx()
                val dh = digitH.toPx()
                val gap = digitGap.toPx()
                val strokeW = ((if (ctx.isAodMode) 1.75f else 2.5f) * ctx.scale * ctx.numberWidth.coerceIn(0.70f, 1.40f))
                    .dp.toPx().coerceAtLeast(0.9f)
                var xCursor = 0f

                digits.forEach { chDigit ->
                    drawPolylineDigit(
                        strokes = AngularDigitPaths[(chDigit - '0').coerceIn(0, 9)],
                        offsetX = xCursor,
                        width = dw,
                        height = dh,
                        color = ctx.colors.primary,
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    )
                    xCursor += dw + gap
                }
            }
        }
    }
}

/**
 * Nothing - 8: NOTHING_PIXEL_ROUNDED
 * Left-aligned date above chunky, rounded-corner stepped pixel numerals (`hmm`, no colon).
 */
@Composable
internal fun NothingPixelRoundedClockFace(ctx: ClockFaceRenderContext) {
    val digits = remember(ctx.hoursDisplay, ctx.minutes) {
        (ctx.hoursDisplay + ctx.minutes).filter { it.isDigit() }
    }
    val cellW = (17.5f * ctx.scale * ctx.numberWidth.coerceIn(0.72f, 1.28f)).dp
    val cellH = (16.5f * ctx.scale).dp
    val digitGap = ((13f + ctx.letterSpacingSp * 1.2f).coerceAtLeast(4f) * ctx.scale).dp
    val rowGap = ((10f + ctx.letterSpacingSp * 0.35f).coerceAtLeast(4f) * ctx.scale).dp
    val totalW = cellW * (3 * digits.length) + digitGap * (digits.length - 1).coerceAtLeast(0)
    val totalH = cellH * 5

    Column(
        horizontalAlignment = ctx.horizontalAlignment,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = (16f * ctx.scale).dp)
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        NothingDateLabel(text = ctx.nothingDateLine, ctx = ctx)
        Spacer(Modifier.height(rowGap))
        Box(modifier = Modifier.clockStretchedVertical(ctx.heightScale.coerceIn(0.74f, 1.48f))) {
            Canvas(modifier = Modifier.size(width = totalW, height = totalH)) {
                val cw = cellW.toPx()
                val ch = cellH.toPx()
                val gap = digitGap.toPx()
                val corner = CornerRadius(min(cw, ch) * 0.34f, min(cw, ch) * 0.34f)
                val overlap = if (ctx.isAodMode) 0f else (0.9f * ctx.scale).dp.toPx()
                val strokeW = (1.5f * ctx.scale).coerceAtLeast(0.8f).dp.toPx()
                var xCursor = 0f

                digits.forEach { chDigit ->
                    val rows = GridGlyph3x5[(chDigit - '0').coerceIn(0, 9)]
                    for (r in rows.indices) {
                        for (c in rows[r].indices) {
                            if (rows[r][c] == '1') {
                                val left = xCursor + c * cw - overlap * 0.5f
                                val top = r * ch - overlap * 0.5f
                                val size = Size(cw + overlap, ch + overlap)
                                if (ctx.isAodMode) {
                                    drawRoundRect(
                                        color = ctx.colors.primary,
                                        topLeft = Offset(left + strokeW * 0.5f, top + strokeW * 0.5f),
                                        size = Size(size.width - strokeW, size.height - strokeW),
                                        cornerRadius = corner,
                                        style = Stroke(width = strokeW),
                                    )
                                } else {
                                    drawRoundRect(
                                        color = ctx.colors.primary,
                                        topLeft = Offset(left, top),
                                        size = size,
                                        cornerRadius = corner,
                                    )
                                }
                            }
                        }
                    }
                    xCursor += 3f * cw + gap
                }
            }
        }
    }
}

private fun DrawScope.drawPolylineDigit(
    strokes: List<List<Offset>>,
    offsetX: Float,
    width: Float,
    height: Float,
    color: Color,
    strokeWidth: Float,
    cap: StrokeCap,
    join: StrokeJoin,
) {
    strokes.forEach { points ->
        if (points.size >= 2) {
            val path = Path().apply {
                moveTo(offsetX + points[0].x * width, points[0].y * height)
                for (i in 1 until points.size) {
                    lineTo(offsetX + points[i].x * width, points[i].y * height)
                }
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth, cap = cap, join = join),
            )
        }
    }
}
