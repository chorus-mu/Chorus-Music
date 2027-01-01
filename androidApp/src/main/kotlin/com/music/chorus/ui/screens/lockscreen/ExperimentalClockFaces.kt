package pushkar.chorus.music.ui.screens.lockscreen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import pushkar.chorus.music.constants.LockscreenClockFontFamily
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@Composable
private fun rememberLiveClockSeconds(ctx: ClockFaceRenderContext): Triple<Int, Int, Int> {
    val staticHour = ctx.hoursPadded.toIntOrNull() ?: 1
    val staticMinute = ctx.minutes.toIntOrNull() ?: 12
    val shouldTick = !ctx.isAodMode && ctx.scale >= 0.45f
    val state by produceState(
        initialValue = Triple(staticHour, staticMinute, 0),
        shouldTick,
        staticHour,
        staticMinute,
    ) {
        if (!shouldTick) {
            value = Triple(staticHour, staticMinute, 0)
            return@produceState
        }
        while (isActive) {
            val cal = Calendar.getInstance()
            value = Triple(
                cal.get(Calendar.HOUR_OF_DAY),
                cal.get(Calendar.MINUTE),
                cal.get(Calendar.SECOND),
            )
            delay(1_000L)
        }
    }
    return state
}

private fun formatTwoDigits(value: Int): String = value.coerceIn(0, 99).toString().padStart(2, '0')

/**
 * More - 1: EXP_TICK_DIAL_LIME
 * Full-height rectangular/oval tick dial with bright 12 / 3 / 6 / 9 numerals,
 * date label below 12, slender hands, and second hand hidden in AOD.
 */
@Composable
internal fun ExpTickDialLimeClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (hour24, minute, second) = rememberLiveClockSeconds(ctx)
    val dialW = (176f * ctx.scale * ctx.widthScale.coerceIn(0.75f, 1.25f)).dp
    val dialH = (264f * ctx.scale * ctx.heightScale.coerceIn(0.72f, 1.45f)).dp
    val cardinalColor = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.78f) else ctx.colors.primary
    val tickMajorColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.85f)
    val tickMinorColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.44f)
    val secondAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
    val secondColor = if (ctx.isAodMode) Color.Transparent else ctx.colors.primary.copy(alpha = ctx.colors.primary.alpha * secondAlpha)
    val cardinalStyle = MaterialTheme.typography.titleLarge.copy(
        fontFamily = sansFont,
        fontWeight = FontWeight.Bold,
        fontSize = (20f * ctx.scale).sp,
        lineHeight = (20f * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = dialW, height = dialH),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rx = size.width * 0.46f
            val ry = size.height * 0.46f
            val outerStroke = (1.8f * ctx.scale).coerceAtLeast(0.7f).dp.toPx()
            val innerStroke = (0.9f * ctx.scale).coerceAtLeast(0.5f).dp.toPx()

            for (i in 0 until 60) {
                val angle = Math.toRadians(i * 6.0 - 90.0)
                val cosA = cos(angle).toFloat()
                val sinA = sin(angle).toFloat()
                val isCardinal = i % 15 == 0
                val isHour = i % 5 == 0
                val outerScale = 1.0f
                val innerScale = when {
                    isCardinal -> 0.80f
                    isHour -> 0.70f
                    else -> 0.89f
                }
                val start = Offset(cx + rx * cosA * outerScale, cy + ry * sinA * outerScale)
                val end = Offset(cx + rx * cosA * innerScale, cy + ry * sinA * innerScale)
                if (!isCardinal) {
                    drawLine(
                        color = if (isHour) tickMajorColor else tickMinorColor,
                        start = start,
                        end = end,
                        strokeWidth = if (isHour) outerStroke else innerStroke,
                        cap = StrokeCap.Round,
                    )
                }
            }

            val hourAngle = Math.toRadians(((hour24 % 12) + minute / 60f) * 30.0 - 90.0)
            val minuteAngle = Math.toRadians((minute + second / 60f) * 6.0 - 90.0)
            val handRadius = min(rx, ry)

            drawLine(
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.72f) else Color.White,
                start = Offset(cx, cy),
                end = Offset(
                    cx + cos(hourAngle).toFloat() * handRadius * 0.62f,
                    cy + sin(hourAngle).toFloat() * handRadius * 0.62f,
                ),
                strokeWidth = (3.6f * ctx.scale).coerceAtLeast(1.2f).dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.80f) else Color.White,
                start = Offset(cx, cy),
                end = Offset(
                    cx + cos(minuteAngle).toFloat() * handRadius * 0.90f,
                    cy + sin(minuteAngle).toFloat() * handRadius * 0.90f,
                ),
                strokeWidth = (2.4f * ctx.scale).coerceAtLeast(1.0f).dp.toPx(),
                cap = StrokeCap.Round,
            )

            if (!ctx.isAodMode && secondAlpha > 0.01f) {
                val secondAngle = Math.toRadians(second * 6.0 - 90.0)
                drawLine(
                    color = secondColor,
                    start = Offset(
                        cx - cos(secondAngle).toFloat() * handRadius * 0.22f,
                        cy - sin(secondAngle).toFloat() * handRadius * 0.22f,
                    ),
                    end = Offset(
                        cx + cos(secondAngle).toFloat() * handRadius * 0.95f,
                        cy + sin(secondAngle).toFloat() * handRadius * 0.95f,
                    ),
                    strokeWidth = (1.3f * ctx.scale).coerceAtLeast(0.6f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawCircle(
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.75f) else Color.White,
                radius = (3.6f * ctx.scale).coerceAtLeast(1.3f).dp.toPx(),
                center = Offset(cx, cy),
            )
        }

        Text(
            text = "12",
            style = cardinalStyle,
            color = cardinalColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = (22f * ctx.scale).dp),
        )
        Text(
            text = "${ctx.dayShortUpper} ${ctx.dayOfMonthPadded}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.SemiBold,
                fontSize = (9.5f * ctx.scale).sp,
                letterSpacing = (1.0f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.58f else 0.82f),
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = (58f * ctx.scale).dp),
        )
        Text(
            text = "6",
            style = cardinalStyle,
            color = cardinalColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = (22f * ctx.scale).dp),
        )
        Text(
            text = "9",
            style = cardinalStyle,
            color = cardinalColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = (18f * ctx.scale).dp),
        )
        Text(
            text = "3",
            style = cardinalStyle,
            color = cardinalColor,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = (18f * ctx.scale).dp),
        )
    }
}

/**
 * More - 2: EXP_RADIAL_CONCENTRIC
 * Centered `HH` inside concentric minute/second tick rings with horizontal pill readout
 * and date below.
 */
@Composable
internal fun ExpRadialConcentricClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (_, minute, second) = rememberLiveClockSeconds(ctx)
    val dialSize = (188f * ctx.scale).dp
    val ringColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.26f) else Color.White.copy(alpha = 0.46f)
    val markerColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.75f)
    val centerColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.82f) else Color.White
    val pillBorder = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.65f)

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
            modifier = Modifier.size(dialSize),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rOuter = size.minDimension * 0.47f
                val rMid = size.minDimension * 0.34f
                val rInner = size.minDimension * 0.22f
                val thinStroke = (0.8f * ctx.scale).coerceAtLeast(0.45f).dp.toPx()
                val thickStroke = (1.5f * ctx.scale).coerceAtLeast(0.7f).dp.toPx()

                drawCircle(color = ringColor.copy(alpha = ringColor.alpha * 0.55f), radius = rOuter, center = Offset(cx, cy), style = Stroke(thinStroke))
                drawCircle(color = ringColor.copy(alpha = ringColor.alpha * 0.45f), radius = rMid, center = Offset(cx, cy), style = Stroke(thinStroke))
                drawCircle(color = ringColor.copy(alpha = ringColor.alpha * 0.35f), radius = rInner, center = Offset(cx, cy), style = Stroke(thinStroke))

                for (i in 0 until 60) {
                    val angle = Math.toRadians(i * 6.0 - 90.0)
                    val isFive = i % 5 == 0
                    val startR = if (isFive) rOuter * 0.90f else rOuter * 0.95f
                    drawLine(
                        color = if (isFive) markerColor else ringColor,
                        start = Offset(cx + cos(angle).toFloat() * startR, cy + sin(angle).toFloat() * startR),
                        end = Offset(cx + cos(angle).toFloat() * rOuter, cy + sin(angle).toFloat() * rOuter),
                        strokeWidth = if (isFive) thickStroke else thinStroke,
                        cap = StrokeCap.Round,
                    )
                }

                // Minute indicator arc
                val minAngle = (minute / 60f) * 360f - 90f
                drawArc(
                    color = ctx.colors.primary.copy(alpha = if (ctx.isAodMode) 0.55f else 0.92f),
                    startAngle = -90f,
                    sweepAngle = (minAngle + 90f).coerceAtLeast(18f),
                    useCenter = false,
                    topLeft = Offset(cx - rMid, cy - rMid),
                    size = Size(rMid * 2f, rMid * 2f),
                    style = Stroke(width = thickStroke * 1.3f, cap = StrokeCap.Round),
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy((6f * ctx.scale).dp),
                modifier = Modifier.padding(start = (32f * ctx.scale).dp),
            ) {
                Text(
                    text = ctx.hoursPadded,
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontFamily = sansFont,
                        fontWeight = FontWeight.Bold,
                        fontSize = (32f * ctx.scale).sp,
                        lineHeight = (32f * ctx.scale).sp,
                    ).applyClockNumberWidth(ctx.numberWidth),
                    color = centerColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (ctx.isAodMode) Color.Transparent else Color(0xFF0E0E12).copy(alpha = 0.85f))
                        .border(
                            width = (1.1f * ctx.scale).coerceAtLeast(0.6f).dp,
                            color = pillBorder,
                            shape = RoundedCornerShape(50),
                        )
                        .padding(horizontal = (8f * ctx.scale).dp, vertical = (3f * ctx.scale).dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((5f * ctx.scale).dp),
                    ) {
                        Text(
                            text = formatTwoDigits(minute),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontFamily = sansFont,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = (13f * ctx.scale).sp,
                                lineHeight = (13f * ctx.scale).sp,
                            ),
                            color = centerColor,
                            maxLines = 1,
                            softWrap = false,
                        )
                        if (!ctx.isAodMode) {
                            Text(
                                text = formatTwoDigits(second),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = sansFont,
                                    fontWeight = FontWeight.Normal,
                                    fontSize = (10f * ctx.scale).sp,
                                    lineHeight = (10f * ctx.scale).sp,
                                ),
                                color = ctx.colors.label.copy(alpha = 0.72f),
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height((6f * ctx.scale).dp))
        Text(
            text = "${ctx.dayOfMonthPadded} ${ctx.monthFullUpper}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (11f * ctx.scale).sp,
                letterSpacing = (1.4f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.78f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * More - 3: EXP_RADIAL_SPIRAL
 * Rotated radial numeral spiral dial with current hour highlighted and date below.
 */
@Composable
internal fun ExpRadialSpiralClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.SPACE_GROTESK) }
    val (hour24, minute, _) = rememberLiveClockSeconds(ctx)
    val dialSize = (196f * ctx.scale).dp
    val hour12 = ((hour24 + 11) % 12) + 1
    val outerLabels = remember { listOf("12", "1", "2", "3", "4", "5", "6", "7", "8", "9", "10", "11") }
    val innerLabels = remember { listOf("00", "05", "10", "15", "20", "25", "30", "35", "40", "45", "50", "55") }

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
            modifier = Modifier.size(dialSize),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val rOuter = size.minDimension * 0.45f
                val rInner = size.minDimension * 0.27f
                val ringStroke = (0.8f * ctx.scale).coerceAtLeast(0.45f).dp.toPx()
                drawCircle(
                    color = Color.White.copy(alpha = if (ctx.isAodMode) 0.14f else 0.24f),
                    radius = rOuter * 0.85f,
                    center = Offset(cx, cy),
                    style = Stroke(ringStroke),
                )
                drawCircle(
                    color = Color.White.copy(alpha = if (ctx.isAodMode) 0.10f else 0.18f),
                    radius = rInner * 0.86f,
                    center = Offset(cx, cy),
                    style = Stroke(ringStroke),
                )
                val spokeAngle = Math.toRadians((minute / 60f) * 360.0 - 90.0)
                drawLine(
                    color = ctx.colors.primary.copy(alpha = if (ctx.isAodMode) 0.50f else 0.85f),
                    start = Offset(cx + cos(spokeAngle).toFloat() * rInner * 0.5f, cy + sin(spokeAngle).toFloat() * rInner * 0.5f),
                    end = Offset(cx + cos(spokeAngle).toFloat() * rOuter * 0.96f, cy + sin(spokeAngle).toFloat() * rOuter * 0.96f),
                    strokeWidth = (1.6f * ctx.scale).coerceAtLeast(0.7f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            // Place outer hour numerals around the spiral ring
            outerLabels.forEachIndexed { idx, label ->
                val angleRad = Math.toRadians(idx * 30.0 - 90.0)
                val radiusDp = 76f * ctx.scale
                val ox = (cos(angleRad) * radiusDp).dp
                val oy = (sin(angleRad) * radiusDp).dp
                val isCurrent = (idx == 0 && hour12 == 12) || idx == hour12
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = sansFont,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                        fontSize = ((if (isCurrent) 14f else 11.5f) * ctx.scale).sp,
                        lineHeight = (14f * ctx.scale).sp,
                    ),
                    color = if (isCurrent) {
                        ctx.colors.primary
                    } else {
                        Color.White.copy(alpha = if (ctx.isAodMode) 0.45f else 0.78f)
                    },
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        translationX = ox.toPx()
                        translationY = oy.toPx()
                        rotationZ = idx * 30f
                    },
                )
            }

            // Place inner minute ring numerals
            innerLabels.forEachIndexed { idx, label ->
                val angleRad = Math.toRadians(idx * 30.0 - 90.0 + 15.0)
                val radiusDp = 46f * ctx.scale
                val ox = (cos(angleRad) * radiusDp).dp
                val oy = (sin(angleRad) * radiusDp).dp
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = sansFont,
                        fontWeight = FontWeight.Normal,
                        fontSize = (8.5f * ctx.scale).sp,
                        lineHeight = (9f * ctx.scale).sp,
                    ),
                    color = Color.White.copy(alpha = if (ctx.isAodMode) 0.30f else 0.56f),
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier.graphicsLayer {
                        translationX = ox.toPx()
                        translationY = oy.toPx()
                        rotationZ = idx * 30f + 15f
                    },
                )
            }
        }

        Spacer(Modifier.height((6f * ctx.scale).dp))
        Text(
            text = "${ctx.dayOfMonthPadded} ${ctx.monthFullUpper}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (10.5f * ctx.scale).sp,
                letterSpacing = (1.3f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.55f else 0.75f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * More - 4: EXP_ORBITAL_RINGS
 * Centered `HH:mm` inside three thin concentric orbital rings with softly colored orbital dots.
 */
@Composable
internal fun ExpOrbitalRingsClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (hour24, minute, second) = rememberLiveClockSeconds(ctx)
    val dialSize = (196f * ctx.scale).dp
    val ringBase = if (ctx.isAodMode) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.34f)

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
            modifier = Modifier.size(dialSize),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r1 = size.minDimension * 0.26f
                val r2 = size.minDimension * 0.36f
                val r3 = size.minDimension * 0.46f
                val lineW = (1.0f * ctx.scale).coerceAtLeast(0.5f).dp.toPx()

                drawCircle(ringBase, radius = r1, center = Offset(cx, cy), style = Stroke(lineW))
                drawCircle(ringBase, radius = r2, center = Offset(cx, cy), style = Stroke(lineW))
                drawCircle(ringBase, radius = r3, center = Offset(cx, cy), style = Stroke(lineW))

                val hourAngle = Math.toRadians(((hour24 % 12) + minute / 60f) * 30.0 - 90.0)
                val minAngle = Math.toRadians(minute * 6.0 - 90.0)
                val secAngle = Math.toRadians(second * 6.0 - 90.0)

                val hourDot = Offset(cx + cos(hourAngle).toFloat() * r1, cy + sin(hourAngle).toFloat() * r1)
                val minDot = Offset(cx + cos(minAngle).toFloat() * r2, cy + sin(minAngle).toFloat() * r2)
                drawCircle(
                    color = if (ctx.isAodMode) ctx.colors.dividerAccent.copy(alpha = 0.65f) else ctx.colors.dividerAccent,
                    radius = (5.0f * ctx.scale).coerceAtLeast(1.8f).dp.toPx(),
                    center = hourDot,
                )
                drawCircle(
                    color = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.62f) else ctx.colors.primary,
                    radius = (3.8f * ctx.scale).coerceAtLeast(1.4f).dp.toPx(),
                    center = minDot,
                )
                val secDotAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
                if (!ctx.isAodMode && secDotAlpha > 0.01f) {
                    val secDot = Offset(cx + cos(secAngle).toFloat() * r3, cy + sin(secAngle).toFloat() * r3)
                    drawCircle(
                        color = ctx.colors.secondary.copy(alpha = 0.92f * secDotAlpha),
                        radius = (3.0f * ctx.scale).coerceAtLeast(1.2f).dp.toPx(),
                        center = secDot,
                    )
                }
            }

            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontFamily = sansFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (22f * ctx.scale).sp,
                    lineHeight = (22f * ctx.scale).sp,
                    letterSpacing = ((2.2f + ctx.letterSpacingSp * 0.35f) * ctx.scale).sp,
                ).applyClockNumberWidth(ctx.numberWidth),
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.80f) else Color.White,
                maxLines = 1,
                softWrap = false,
            )
        }

        Spacer(Modifier.height((6f * ctx.scale).dp))
        Text(
            text = "${ctx.dayOfMonthPadded} ${ctx.monthFullUpper}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (10.5f * ctx.scale).sp,
                letterSpacing = (1.5f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.78f),
            maxLines = 1,
            softWrap = false,
        )
    }
}

/**
 * More - 5: EXP_SCRAMBLED_ANALOG
 * Playful overlapping chunky `12`, `9`, `3`, `6` analog numerals with rounded clock hands.
 */
@Composable
internal fun ExpScrambledAnalogClockFace(ctx: ClockFaceRenderContext) {
    val chunkyFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.RUBIK_BUBBLES) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (hour24, minute, second) = rememberLiveClockSeconds(ctx)
    val dialSize = (162f * ctx.scale).dp
    val numColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.72f) else Color.White
    val numStyle = MaterialTheme.typography.displaySmall.copy(
        fontFamily = chunkyFont,
        fontWeight = FontWeight.Black,
        fontSize = (46f * ctx.scale).sp,
        lineHeight = (46f * ctx.scale).sp,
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
        Text(
            text = "${ctx.dayShort}, ${ctx.dayOfMonthShort} ${ctx.monthShort}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.Medium,
                fontSize = (12f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.58f else 0.85f),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(dialSize),
        ) {
            Text(
                text = "12",
                style = numStyle,
                color = numColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .graphicsLayer { rotationZ = -6f },
            )
            Text(
                text = "6",
                style = numStyle,
                color = numColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .graphicsLayer { rotationZ = 8f },
            )
            Text(
                text = "9",
                style = numStyle,
                color = numColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = (12f * ctx.scale).dp)
                    .graphicsLayer { rotationZ = -10f },
            )
            Text(
                text = "3",
                style = numStyle,
                color = numColor,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = (12f * ctx.scale).dp)
                    .graphicsLayer { rotationZ = 6f },
            )

            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension * 0.42f
                val hourAngle = Math.toRadians(((hour24 % 12) + minute / 60f) * 30.0 - 90.0)
                val minuteAngle = Math.toRadians(minute * 6.0 - 90.0)
                val handDark = Color.Black.copy(alpha = if (ctx.isAodMode) 0.55f else 0.32f)
                val handW = (7.2f * ctx.scale).coerceAtLeast(2.4f).dp.toPx()

                drawLine(
                    color = handDark,
                    start = Offset(cx, cy),
                    end = Offset(cx + cos(hourAngle).toFloat() * r * 0.62f, cy + sin(hourAngle).toFloat() * r * 0.62f),
                    strokeWidth = handW + (3.2f * ctx.scale).coerceAtLeast(1.0f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.78f) else ctx.colors.primary,
                    start = Offset(cx, cy),
                    end = Offset(cx + cos(hourAngle).toFloat() * r * 0.62f, cy + sin(hourAngle).toFloat() * r * 0.62f),
                    strokeWidth = handW,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = handDark,
                    start = Offset(cx, cy),
                    end = Offset(cx + cos(minuteAngle).toFloat() * r * 0.88f, cy + sin(minuteAngle).toFloat() * r * 0.88f),
                    strokeWidth = handW * 0.72f + (3.0f * ctx.scale).coerceAtLeast(1.0f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = if (ctx.isAodMode) 0.78f else 0.96f),
                    start = Offset(cx, cy),
                    end = Offset(cx + cos(minuteAngle).toFloat() * r * 0.88f, cy + sin(minuteAngle).toFloat() * r * 0.88f),
                    strokeWidth = handW * 0.72f,
                    cap = StrokeCap.Round,
                )
                val secHandAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
                if (!ctx.isAodMode && secHandAlpha > 0.01f) {
                    val secondAngle = Math.toRadians(second * 6.0 - 90.0)
                    drawLine(
                        color = ctx.colors.dividerAccent.copy(alpha = ctx.colors.dividerAccent.alpha * secHandAlpha),
                        start = Offset(cx, cy),
                        end = Offset(cx + cos(secondAngle).toFloat() * r * 0.96f, cy + sin(secondAngle).toFloat() * r * 0.96f),
                        strokeWidth = (1.6f * ctx.scale).coerceAtLeast(0.7f).dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = Color.Black,
                    radius = (4.2f * ctx.scale).coerceAtLeast(1.5f).dp.toPx(),
                    center = Offset(cx, cy),
                )
            }
        }
    }
}

/**
 * More - 6: EXP_LINE_AXIS_DATE
 * Centered `HH:mm` and date anchored along a thin vertical gradient axis line.
 */
@Composable
internal fun ExpLineAxisDateClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val lineColorTop = ctx.colors.primary.copy(alpha = if (ctx.isAodMode) 0.50f else 0.88f)
    val lineColorBottom = ctx.colors.secondary.copy(alpha = if (ctx.isAodMode) 0.42f else 0.82f)
    val lineW = (1.8f * ctx.scale).coerceAtLeast(0.8f).dp
    val lineH = (74f * ctx.scale).dp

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
            modifier = Modifier
                .width(lineW)
                .height(lineH)
                .background(
                    Brush.verticalGradient(listOf(Color.Transparent, lineColorTop))
                )
        )
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Text(
            text = "${ctx.hoursPadded}:${ctx.minutes}",
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (36f * ctx.scale).sp,
                lineHeight = (36f * ctx.scale).sp,
                letterSpacing = ((1.2f + ctx.letterSpacingSp * 0.35f) * ctx.scale).sp,
            ).applyClockNumberWidth(ctx.numberWidth),
            color = if (ctx.isAodMode) Color.White.copy(alpha = 0.80f) else Color.White,
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((4f * ctx.scale).dp))
        Text(
            text = "${ctx.dayFull}, ${ctx.dayOfMonthShort} ${ctx.monthShort}",
            style = MaterialTheme.typography.labelMedium.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Normal,
                fontSize = (12f * ctx.scale).sp,
                letterSpacing = (0.4f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.78f),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((10f * ctx.scale).dp))
        Box(
            modifier = Modifier
                .width(lineW)
                .height(lineH)
                .background(
                    Brush.verticalGradient(listOf(lineColorBottom, Color.Transparent))
                )
        )
    }
}

/**
 * More - 7: EXP_ARC_TICK_RING
 * Centered `HH:mm` + uppercase date framed by curved left/right radial tick arcs
 * and a compact seconds pill on the right (hidden in AOD).
 */
@Composable
internal fun ExpArcTickRingClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (_, _, second) = rememberLiveClockSeconds(ctx)
    val arcW = (232f * ctx.scale).dp
    val arcH = (126f * ctx.scale).dp
    val primaryColor = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.72f) else ctx.colors.primary

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(width = arcW, height = arcH)
            .clockStretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.48f))
            .graphicsLayer {
                scaleX = ctx.widthScale
                transformOrigin = TransformOrigin(ctx.pivotX, 0.5f)
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val rx = size.width * 0.44f
            val ry = size.height * 0.46f
            val strokeW = (1.3f * ctx.scale).coerceAtLeast(0.6f).dp.toPx()

            val drawArcTicks: (Float, Float) -> Unit = { startDeg, endDeg ->
                val count = 14
                for (i in 0..count) {
                    val deg = startDeg + (endDeg - startDeg) * (i.toFloat() / count.toFloat())
                    val rad = Math.toRadians(deg.toDouble())
                    val innerScale = if (i % 7 == 0) 0.80f else 0.87f
                    drawLine(
                        color = primaryColor.copy(alpha = if (ctx.isAodMode) 0.36f else 0.65f),
                        start = Offset(cx + cos(rad).toFloat() * rx * innerScale, cy + sin(rad).toFloat() * ry * innerScale),
                        end = Offset(cx + cos(rad).toFloat() * rx, cy + sin(rad).toFloat() * ry),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
            }
            drawArcTicks(136f, 224f)
            drawArcTicks(-44f, 44f)
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "${ctx.hoursPadded}:${ctx.minutes}",
                style = MaterialTheme.typography.displaySmall.copy(
                    fontFamily = sansFont,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = (36f * ctx.scale).sp,
                    lineHeight = (36f * ctx.scale).sp,
                    letterSpacing = ((1.2f + ctx.letterSpacingSp * 0.3f) * ctx.scale).sp,
                ).applyClockNumberWidth(ctx.numberWidth),
                color = primaryColor,
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height((2f * ctx.scale).dp))
            Text(
                text = "${ctx.dayShortUpper}, ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = sansFont,
                    fontWeight = FontWeight.Medium,
                    fontSize = (10.5f * ctx.scale).sp,
                    letterSpacing = (1.3f * ctx.scale).sp,
                ),
                color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.80f),
                maxLines = 1,
                softWrap = false,
            )
        }

        val secPillAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
        if (!ctx.isAodMode && secPillAlpha > 0.01f) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = (18f * ctx.scale).dp)
                    .graphicsLayer { alpha = secPillAlpha }
                    .size((24f * ctx.scale).dp)
                    .clip(CircleShape)
                    .background(Color(0xFF0E0E12).copy(alpha = 0.90f))
                    .border(
                        width = (1.1f * ctx.scale).coerceAtLeast(0.6f).dp,
                        color = primaryColor.copy(alpha = 0.78f),
                        shape = CircleShape,
                    ),
            ) {
                Text(
                    text = formatTwoDigits(second),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = sansFont,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = (9f * ctx.scale).sp,
                        lineHeight = (9f * ctx.scale).sp,
                    ),
                    color = primaryColor,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * More - 8: EXP_HORIZON_HANDS
 * Minimalist angled horizon V-hands + subtle accent second line (hidden in AOD).
 */
@Composable
internal fun ExpHorizonHandsClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val (hour24, minute, second) = rememberLiveClockSeconds(ctx)
    val dialW = (204f * ctx.scale).dp
    val dialH = (120f * ctx.scale).dp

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
        Text(
            text = ctx.nothingDateUpper,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (10.5f * ctx.scale).sp,
                letterSpacing = (1.6f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.55f else 0.78f),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Canvas(modifier = Modifier.size(width = dialW, height = dialH)) {
            val cx = size.width / 2f
            val cy = size.height * 0.72f
            val len = min(size.width * 0.44f, size.height * 0.68f)
            val hourAngle = Math.toRadians(((hour24 % 12) + minute / 60f) * 30.0 - 90.0)
            val minuteAngle = Math.toRadians(minute * 6.0 - 90.0)

            // Subtle horizon reference line
            drawLine(
                color = Color.White.copy(alpha = if (ctx.isAodMode) 0.14f else 0.24f),
                start = Offset(size.width * 0.06f, cy),
                end = Offset(size.width * 0.94f, cy),
                strokeWidth = (1.0f * ctx.scale).coerceAtLeast(0.5f).dp.toPx(),
                cap = StrokeCap.Round,
            )

            // Hour & minute V-hands emerging from horizon vertex
            drawLine(
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.68f) else Color.White,
                start = Offset(cx, cy),
                end = Offset(cx + cos(hourAngle).toFloat() * len * 0.78f, cy + sin(hourAngle).toFloat() * len * 0.78f),
                strokeWidth = (5.0f * ctx.scale).coerceAtLeast(1.8f).dp.toPx(),
                cap = StrokeCap.Round,
            )
            drawLine(
                color = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.72f) else ctx.colors.primary,
                start = Offset(cx, cy),
                end = Offset(cx + cos(minuteAngle).toFloat() * len * 1.05f, cy + sin(minuteAngle).toFloat() * len * 1.05f),
                strokeWidth = (3.4f * ctx.scale).coerceAtLeast(1.2f).dp.toPx(),
                cap = StrokeCap.Round,
            )

            val secLineAlpha = (1f - ctx.aodProgress).coerceIn(0f, 1f)
            if (!ctx.isAodMode && secLineAlpha > 0.01f) {
                val secondAngle = Math.toRadians(second * 6.0 - 90.0)
                drawLine(
                    color = ctx.colors.dividerAccent.copy(alpha = ctx.colors.dividerAccent.alpha * secLineAlpha),
                    start = Offset(cx - cos(secondAngle).toFloat() * len * 0.16f, cy - sin(secondAngle).toFloat() * len * 0.16f),
                    end = Offset(cx + cos(secondAngle).toFloat() * len * 1.12f, cy + sin(secondAngle).toFloat() * len * 1.12f),
                    strokeWidth = (1.4f * ctx.scale).coerceAtLeast(0.6f).dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }

            drawCircle(
                color = if (ctx.isAodMode) Color.White.copy(alpha = 0.75f) else Color.White,
                radius = (4.0f * ctx.scale).coerceAtLeast(1.4f).dp.toPx(),
                center = Offset(cx, cy),
            )
        }
    }
}

/**
 * More - 9: EXP_HEART_SEPARATOR
 * Centered inline `HH ♥ mm` with an accent heart separator drawn cleanly via [Path].
 */
@Composable
internal fun ExpHeartSeparatorClockFace(ctx: ClockFaceRenderContext) {
    val sansFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val timeSize = (62f * ctx.scale).sp
    val heartSize = (26f * ctx.scale).coerceAtLeast(9f).dp
    val gap = ((10f + ctx.letterSpacingSp * 0.7f).coerceAtLeast(4f) * ctx.scale).dp
    val digitStyle = MaterialTheme.typography.displayMedium.copy(
        fontFamily = sansFont,
        fontWeight = FontWeight.Bold,
        fontSize = timeSize,
        lineHeight = (62f * ctx.scale).sp,
    ).applyClockNumberWidth(ctx.numberWidth)
    val digitColor = if (ctx.isAodMode) Color.White.copy(alpha = 0.80f) else Color.White
    val heartColor = if (ctx.isAodMode) ctx.colors.dividerAccent.copy(alpha = 0.65f) else ctx.colors.dividerAccent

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
        Text(
            text = ctx.classicDateLine,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = sansFont,
                fontWeight = FontWeight.Medium,
                fontSize = (13f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.84f),
            maxLines = 1,
            softWrap = false,
        )
        Spacer(Modifier.height((6f * ctx.scale).dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            Text(text = ctx.hoursPadded, style = digitStyle, color = digitColor, maxLines = 1, softWrap = false)
            Canvas(modifier = Modifier.size(heartSize)) {
                val w = size.width
                val h = size.height
                val path = Path().apply {
                    moveTo(w * 0.5f, h * 0.86f)
                    cubicTo(w * 0.06f, h * 0.56f, w * 0.02f, h * 0.16f, w * 0.30f, h * 0.14f)
                    cubicTo(w * 0.42f, h * 0.14f, w * 0.48f, h * 0.24f, w * 0.50f, h * 0.32f)
                    cubicTo(w * 0.52f, h * 0.24f, w * 0.58f, h * 0.14f, w * 0.70f, h * 0.14f)
                    cubicTo(w * 0.98f, h * 0.16f, w * 0.94f, h * 0.56f, w * 0.50f, h * 0.86f)
                    close()
                }
                if (ctx.isAodMode) {
                    drawPath(
                        path = path,
                        color = heartColor,
                        style = Stroke(
                            width = (1.8f * ctx.scale).coerceAtLeast(0.8f).dp.toPx(),
                            join = StrokeJoin.Round,
                        ),
                    )
                } else {
                    drawPath(path = path, color = heartColor)
                }
            }
            Text(text = ctx.minutes, style = digitStyle, color = digitColor, maxLines = 1, softWrap = false)
        }
    }
}

/**
 * More - 10: EXP_FLIP_OUTLINE
 * Retro split-flap cards (`HH` / `mm`) with horizontal hinge cut and outlined/striped numerals.
 */
@Composable
internal fun ExpFlipOutlineClockFace(ctx: ClockFaceRenderContext) {
    val monoFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OSWALD) }
    val labelFont = remember { LockscreenFontRegistry.fontFamilyFor(LockscreenClockFontFamily.OUTFIT) }
    val cardW = (76f * ctx.scale).dp
    val cardH = (92f * ctx.scale).dp
    val cardShape = RoundedCornerShape((14f * ctx.scale).dp)
    val gap = ((10f + ctx.letterSpacingSp * 0.7f).coerceAtLeast(4f) * ctx.scale).dp
    val outlinePx = remember(ctx.scale) { (2.35f * ctx.scale).coerceAtLeast(1.1f) * 2f }
    val digitStyle = MaterialTheme.typography.displayMedium.copy(
        fontFamily = monoFont,
        fontWeight = FontWeight.Bold,
        fontSize = (56f * ctx.scale).sp,
        lineHeight = (56f * ctx.scale).sp,
        drawStyle = Stroke(width = outlinePx, join = StrokeJoin.Round, cap = StrokeCap.Round),
    ).applyClockNumberWidth(ctx.numberWidth)
    val borderCol = if (ctx.isAodMode) Color.White.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.45f)
    val digitCol = if (ctx.isAodMode) ctx.colors.primary.copy(alpha = 0.72f) else ctx.colors.primary

    @Composable
    fun FlipCard(value: String, color: Color) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(width = cardW, height = cardH)
                .clip(cardShape)
                .background(if (ctx.isAodMode) Color.Transparent else Color(0xFF141418).copy(alpha = 0.85f))
                .border(
                    width = (1.2f * ctx.scale).coerceAtLeast(0.6f).dp,
                    color = borderCol,
                    shape = cardShape,
                ),
        ) {
            Text(
                text = value,
                style = digitStyle,
                color = color,
                maxLines = 1,
                softWrap = false,
            )
            // Center split-flap hinge line
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height((1.4f * ctx.scale).coerceAtLeast(0.7f).dp)
                    .background(Color.Black.copy(alpha = if (ctx.isAodMode) 0.85f else 0.72f))
            )
        }
    }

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
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            FlipCard(ctx.hoursPadded, digitCol)
            FlipCard(ctx.minutes, if (ctx.isAodMode) Color.White.copy(alpha = 0.68f) else Color.White)
        }
        Spacer(Modifier.height((8f * ctx.scale).dp))
        Text(
            text = "${ctx.dayShortUpper} · ${ctx.dayOfMonthPadded} ${ctx.monthShortUpper}",
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = labelFont,
                fontWeight = FontWeight.Medium,
                fontSize = (11f * ctx.scale).sp,
                letterSpacing = (1.4f * ctx.scale).sp,
            ),
            color = ctx.colors.label.copy(alpha = if (ctx.isAodMode) 0.56f else 0.80f),
            maxLines = 1,
            softWrap = false,
        )
    }
}
