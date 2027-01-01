package pushkar.chorus.music.ui.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.constants.PlayerArtworkStyle

@Stable
internal interface PlayerCoverStyle {
    val spins: Boolean
    val artSpinsWithShape: Boolean

    @Composable
    fun shape(cornerRadius: Dp): Shape

    @Composable
    fun Decoration(modifier: Modifier, accentColor: Color = Color.Unspecified)

    @Composable
    fun OverlayDecoration(
        modifier: Modifier,
        accentColor: Color = Color.Unspecified,
        showTonearm: Boolean = false,
        isPlaying: Boolean = false,
    ) = Unit
}

internal object CardCoverStyle : PlayerCoverStyle {
    override val spins = false
    override val artSpinsWithShape = true

    @Composable
    override fun shape(cornerRadius: Dp): Shape = RoundedCornerShape(cornerRadius)

    @Composable
    override fun Decoration(modifier: Modifier, accentColor: Color) = Unit
}

internal object VinylCoverStyle : PlayerCoverStyle {
    override val spins = true
    override val artSpinsWithShape = true

    @Composable
    override fun shape(cornerRadius: Dp): Shape = CircleShape

    @Composable
    override fun Decoration(modifier: Modifier, accentColor: Color) {
        val tint = if (accentColor != Color.Unspecified) accentColor else Color(0xFF71717A)
        Canvas(modifier) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val labelR = r * 0.34f
            val ringCenterR = r * 0.67f
            val ringWidth = r * 0.66f
            val darkVinylTint = lerp(Color(0xFF0A080A), tint, 0.14f)
            val discBrush = Brush.radialGradient(
                0.34f to darkVinylTint.copy(alpha = 0.72f),
                0.55f to darkVinylTint.copy(alpha = 0.68f),
                0.88f to darkVinylTint.copy(alpha = 0.72f),
                1.00f to darkVinylTint.copy(alpha = 0.80f),
                center = c,
                radius = r
            )
            drawCircle(
                brush = discBrush,
                radius = ringCenterR,
                center = c,
                style = Stroke(width = ringWidth)
            )

            drawCircle(
                color = Color.Black.copy(alpha = 0.28f),
                radius = labelR + 2.dp.toPx(),
                center = c,
                style = Stroke(width = 4.dp.toPx())
            )
            drawCircle(
                color = lerp(Color.White, tint, 0.30f).copy(alpha = 0.16f),
                radius = labelR,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )

            val grooveTint = lerp(Color.White, tint, 0.35f)
            val grooveCount = 14
            val startR = r * 0.39f
            val endR = r * 0.96f
            val step = (endR - startR) / grooveCount
            for (i in 0..grooveCount) {
                val rad = startR + i * step
                drawCircle(
                    color = grooveTint.copy(alpha = 0.08f),
                    radius = rad,
                    center = c,
                    style = Stroke(width = 0.75.dp.toPx())
                )
            }

            // Clean black spindle hole with a subtle punched-edge rim
            val holeR = (r * 0.052f).coerceAtLeast(5.dp.toPx())
            drawCircle(
                color = Color(0xFF060608),
                radius = holeR,
                center = c
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.14f),
                radius = holeR,
                center = c,
                style = Stroke(width = 0.8.dp.toPx())
            )
        }
    }

    @Composable
    override fun OverlayDecoration(
        modifier: Modifier,
        accentColor: Color,
        showTonearm: Boolean,
        isPlaying: Boolean,
    ) {
        val tint = if (accentColor != Color.Unspecified) accentColor else Color(0xFF9CA3AF)
        // Blend every chrome tone with the active mesh / album accent so it harmonizes on all themes.
        val pearlLight = lerp(Color(0xFFFFFDF9), tint, 0.10f)
        val pearlMid = lerp(Color(0xFFE7DAC8), tint, 0.22f)
        val pearlDeep = lerp(Color(0xFF9F8C76), tint, 0.34f)
        val brushedLight = lerp(Color(0xFFFDFAF4), tint, 0.12f)
        val brushedMid = lerp(Color(0xFFD8CCBA), tint, 0.24f)
        val brushedEdge = lerp(Color(0xFF8B7D6C), tint, 0.36f)
        val stylusGlow = lerp(tint, Color.White, 0.32f)
        val darkHousing = lerp(Color(0xFF1D1916), tint, 0.18f)

        val tonearmAngle by animateFloatAsState(
            targetValue = if (isPlaying) 23f else -7f,
            animationSpec = tween(
                durationMillis = if (ChorusMotion.isThermalSafe) 260 else 720,
                easing = ChorusMotion.EaseGlide,
            ),
            label = "vinylTonearmAngle",
        )

        Canvas(modifier) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val ringCenterR = r * 0.67f
            val ringWidth = r * 0.66f
            val sheenColor = lerp(Color.White, tint, 0.22f)
            val sheenBrush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.06f to sheenColor.copy(alpha = 0.12f),
                0.11f to sheenColor.copy(alpha = 0.04f),
                0.18f to Color.Transparent,
                0.45f to Color.Transparent,
                0.56f to sheenColor.copy(alpha = 0.13f),
                0.62f to sheenColor.copy(alpha = 0.05f),
                0.69f to Color.Transparent,
                1.00f to Color.Transparent,
                center = c
            )
            rotate(degrees = -35f, pivot = c) {
                drawCircle(
                    brush = sheenBrush,
                    radius = ringCenterR,
                    center = c,
                    style = Stroke(width = ringWidth)
                )
            }

            val rimWidth = 1.3.dp.toPx()
            drawCircle(
                color = lerp(Color.White, tint, 0.32f).copy(alpha = 0.24f),
                radius = r - rimWidth / 2f,
                center = c,
                style = Stroke(width = rimWidth)
            )

            if (showTonearm) {
                // Seated right at the upper-right rim of the vinyl disc so the stylus lands
                // cleanly on the spinning groove track on Play and parks just off-rim on Pause.
                val pivot = Offset(size.width * 0.905f, size.height * 0.145f)
                val unit = size.minDimension / 300f
                val rodStroke = (4.4f * unit).coerceAtLeast(2.6.dp.toPx())
                val armPath = Path().apply {
                    moveTo(pivot.x, pivot.y + 14f * unit)
                    cubicTo(
                        pivot.x - 1f * unit, pivot.y + 56f * unit,
                        pivot.x - 8f * unit, pivot.y + 92f * unit,
                        pivot.x - 16f * unit, pivot.y + 126f * unit,
                    )
                    cubicTo(
                        pivot.x - 21f * unit, pivot.y + 148f * unit,
                        pivot.x - 24f * unit, pivot.y + 160f * unit,
                        pivot.x - 36f * unit, pivot.y + 176f * unit,
                    )
                }

                rotate(degrees = tonearmAngle, pivot = pivot) {
                    // Compact dark anodized counterweight with mesh-tinted trim line
                    val cwW = 14.5f * unit
                    val cwH = 15.5f * unit
                    val cwTop = pivot.y - 31f * unit
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.32f),
                        topLeft = Offset(pivot.x - cwW / 2f + 1f * unit, cwTop + 2f * unit),
                        size = Size(cwW, cwH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.8f * unit),
                    )
                    drawRoundRect(
                        color = darkHousing,
                        topLeft = Offset(pivot.x - cwW / 2f, cwTop),
                        size = Size(cwW, cwH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.8f * unit),
                    )
                    drawRoundRect(
                        color = pearlMid.copy(alpha = 0.42f),
                        topLeft = Offset(pivot.x - cwW / 2f, cwTop),
                        size = Size(cwW, cwH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(3.8f * unit),
                        style = Stroke(width = 1f * unit),
                    )
                    drawLine(
                        color = stylusGlow.copy(alpha = 0.65f),
                        start = Offset(pivot.x - cwW / 2f + 1f * unit, cwTop + cwH / 2f),
                        end = Offset(pivot.x + cwW / 2f - 1f * unit, cwTop + cwH / 2f),
                        strokeWidth = 1.2f * unit,
                    )

                    // Soft drop shadow for the brushed S/J tube
                    val shadowPath = Path().apply {
                        addPath(armPath, offset = Offset(1.5f * unit, 4f * unit))
                    }
                    drawPath(
                        path = shadowPath,
                        color = Color.Black.copy(alpha = 0.30f),
                        style = Stroke(width = rodStroke + 1.2f * unit, cap = StrokeCap.Round),
                    )

                    // Main brushed-metal tube softly tinted with active mesh accent
                    drawPath(
                        path = armPath,
                        brush = Brush.linearGradient(
                            colors = listOf(brushedLight, brushedMid, brushedLight, brushedEdge),
                            start = Offset(pivot.x - 36f * unit, pivot.y + 14f * unit),
                            end = Offset(pivot.x + 4f * unit, pivot.y + 176f * unit),
                        ),
                        style = Stroke(width = rodStroke, cap = StrokeCap.Round),
                    )

                    // Crisp specular highlight along top edge of tube
                    val hiPath = Path().apply {
                        addPath(armPath, offset = Offset(0.9f * unit, -0.2f * unit))
                    }
                    drawPath(
                        path = hiPath,
                        color = Color.White.copy(alpha = 0.62f),
                        style = Stroke(width = (1.1f * unit).coerceAtLeast(0.75.dp.toPx()), cap = StrokeCap.Round),
                    )

                    // Minimalist pill headshell + lift tab + glowing mesh-tinted stylus dot
                    val hsOrigin = Offset(pivot.x - 38f * unit, pivot.y + 178f * unit)
                    rotate(degrees = 36f, pivot = hsOrigin) {
                        val hsW = 12f * unit
                        val hsH = 22.5f * unit
                        // Bayonet collar
                        drawRoundRect(
                            color = darkHousing,
                            topLeft = Offset(hsOrigin.x - 3.2f * unit, hsOrigin.y - 3f * unit),
                            size = Size(6.4f * unit, 5f * unit),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f * unit),
                        )
                        // Headshell shadow
                        drawRoundRect(
                            color = Color.Black.copy(alpha = 0.34f),
                            topLeft = Offset(hsOrigin.x - hsW / 2f + 1f * unit, hsOrigin.y + 3f * unit),
                            size = Size(hsW, hsH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hsW / 2f),
                        )
                        // Dark anodized pill capsule
                        drawRoundRect(
                            color = darkHousing,
                            topLeft = Offset(hsOrigin.x - hsW / 2f, hsOrigin.y + 1f * unit),
                            size = Size(hsW, hsH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hsW / 2f),
                        )
                        drawRoundRect(
                            color = pearlLight.copy(alpha = 0.56f),
                            topLeft = Offset(hsOrigin.x - hsW / 2f, hsOrigin.y + 1f * unit),
                            size = Size(hsW, hsH),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(hsW / 2f),
                            style = Stroke(width = 1.05f * unit),
                        )
                        // Subtle Rega-style finger lift tab
                        drawLine(
                            color = pearlLight.copy(alpha = 0.90f),
                            start = Offset(hsOrigin.x + hsW / 2f, hsOrigin.y + 8.5f * unit),
                            end = Offset(hsOrigin.x + hsW / 2f + 4f * unit, hsOrigin.y + 6.8f * unit),
                            strokeWidth = 1.4f * unit,
                            cap = StrokeCap.Round,
                        )
                        // Mesh-tinted stylus tip dot resting on the vinyl grooves
                        drawCircle(
                            color = stylusGlow,
                            radius = 2.6f * unit,
                            center = Offset(hsOrigin.x, hsOrigin.y + 18f * unit),
                        )
                    }
                }

                // Braun-inspired warm pearl gimbal pivot puck blended with mesh chrome
                val puckR = 17.5f * unit
                drawCircle(
                    color = Color.Black.copy(alpha = 0.30f),
                    radius = puckR * 1.08f,
                    center = pivot + Offset(1f * unit, 2.5f * unit),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to pearlLight,
                        0.58f to pearlMid,
                        1.00f to pearlDeep,
                        center = pivot - Offset(puckR * 0.28f, puckR * 0.32f),
                        radius = puckR * 1.3f,
                    ),
                    radius = puckR,
                    center = pivot,
                )
                drawCircle(
                    color = darkHousing,
                    radius = puckR * 0.60f,
                    center = pivot,
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        colors = listOf(brushedLight, brushedEdge),
                        start = pivot - Offset(4f * unit, 4f * unit),
                        end = pivot + Offset(4f * unit, 4f * unit),
                    ),
                    radius = puckR * 0.25f,
                    center = pivot,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal object CloverCoverStyle : PlayerCoverStyle {
    override val spins = true
    override val artSpinsWithShape = false

    @Composable
    override fun shape(cornerRadius: Dp): Shape = MaterialShapes.Clover8Leaf.toShape()

    @Composable
    override fun Decoration(modifier: Modifier, accentColor: Color) = Unit
}


internal fun PlayerArtworkStyle.coverStyle(): PlayerCoverStyle = when (this) {
    PlayerArtworkStyle.CARD -> CardCoverStyle
    PlayerArtworkStyle.FULL_BLEED -> CardCoverStyle
    PlayerArtworkStyle.VINYL -> VinylCoverStyle
    PlayerArtworkStyle.CLOVER -> CloverCoverStyle
}

@Composable
internal fun PeekingVinylDisc(
    rotation: Float,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    val tint = if (accentColor != Color.Unspecified) accentColor else Color(0xFF71717A)
    Canvas(modifier = modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val discBrush = Brush.radialGradient(
            0.00f to lerp(Color(0xFF1A1A20), tint, 0.25f),
            0.30f to lerp(Color(0xFF101014), tint, 0.16f),
            0.68f to lerp(Color(0xFF070709), tint, 0.10f),
            0.94f to lerp(Color(0xFF121216), tint, 0.16f),
            1.00f to lerp(Color(0xFF27272E), tint, 0.24f),
            center = c,
            radius = r,
        )
        drawCircle(brush = discBrush, radius = r, center = c)

        rotate(degrees = rotation, pivot = c) {
            val grooveTint = lerp(Color.White, tint, 0.45f)
            val grooveCount = 18
            val startR = r * 0.34f
            val endR = r * 0.94f
            for (i in 0 until grooveCount) {
                val frac = i / (grooveCount - 1f)
                val gr = startR + (endR - startR) * frac
                drawCircle(
                    color = grooveTint.copy(alpha = if (i % 5 == 0) 0.14f else 0.055f),
                    radius = gr,
                    center = c,
                    style = Stroke(width = if (i % 5 == 0) 1.0.dp.toPx() else 0.6.dp.toPx()),
                )
            }

            val arcTint = lerp(Color.White, tint, 0.2f)
            for (band in listOf(0.46f, 0.62f, 0.78f, 0.90f)) {
                val arcR = r * band
                drawArc(
                    color = arcTint.copy(alpha = 0.42f),
                    startAngle = 15f,
                    sweepAngle = 55f,
                    useCenter = false,
                    topLeft = Offset(c.x - arcR, c.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 2.0.dp.toPx(), cap = StrokeCap.Round),
                )
                drawArc(
                    color = arcTint.copy(alpha = 0.30f),
                    startAngle = 195f,
                    sweepAngle = 45f,
                    useCenter = false,
                    topLeft = Offset(c.x - arcR, c.y - arcR),
                    size = Size(arcR * 2f, arcR * 2f),
                    style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
                )
            }
        }

        val sheenHighlight = lerp(Color.White, tint, 0.12f)
        drawArc(
            brush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.04f to sheenHighlight.copy(alpha = 0.42f),
                0.08f to Color.Transparent,
                0.12f to sheenHighlight.copy(alpha = 0.30f),
                0.17f to Color.Transparent,
                0.50f to Color.Transparent,
                0.56f to sheenHighlight.copy(alpha = 0.18f),
                0.62f to Color.Transparent,
                1.00f to Color.Transparent,
                center = c,
            ),
            startAngle = -55f,
            sweepAngle = 360f,
            useCenter = true,
            topLeft = Offset(c.x - r * 0.96f, c.y - r * 0.96f),
            size = Size(r * 1.92f, r * 1.92f),
        )

        // Subtle outer rim blended with accent
        drawCircle(
            color = lerp(Color.White, tint, 0.35f).copy(alpha = 0.22f),
            radius = r - 0.75.dp.toPx(),
            center = c,
            style = Stroke(width = 1.2.dp.toPx()),
        )
    }
}

private const val CoverRotationMillis = 20_000L

@Composable
internal fun rememberCoverRotation(style: PlayerCoverStyle, isPlaying: Boolean): State<Float> {
    val angle = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(style.spins, isPlaying) {
        if (!style.spins) {
            angle.floatValue = 0f
            return@LaunchedEffect
        }
        if (!isPlaying) return@LaunchedEffect
        var lastFrameMs = withFrameMillis { it }
        while (true) {
            withFrameMillis { frameMs ->
                val dt = (frameMs - lastFrameMs).coerceIn(0L, 100L)
                lastFrameMs = frameMs
                angle.floatValue = (angle.floatValue + (dt / CoverRotationMillis.toFloat()) * 360f) % 360f
            }
        }
    }
    return angle
}

private val vinylAccentCache = android.util.LruCache<String, Int>(64)

@Composable
internal fun rememberVinylAccentColor(
    artworkUri: String?,
    enabled: Boolean,
    fallback: Color = Color.Unspecified
): Color {
    if (!enabled || artworkUri.isNullOrBlank()) return fallback
    val context = LocalContext.current
    var accent by remember(artworkUri) {
        val cached = vinylAccentCache.get(artworkUri)
        mutableStateOf(if (cached != null) Color(cached) else fallback)
    }

    LaunchedEffect(artworkUri) {
        if (vinylAccentCache.get(artworkUri) != null) return@LaunchedEffect
        val extracted = withContext(Dispatchers.IO) {
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .size(64, 64)
                .allowHardware(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            val bitmap = runCatching { context.imageLoader.execute(request).image?.toBitmap() }.getOrNull()
                ?: return@withContext null
            withContext(Dispatchers.Default) {
                val palette = Palette.from(bitmap).maximumColorCount(6).generate()
                val swatch = palette.vibrantSwatch
                    ?: palette.lightVibrantSwatch
                    ?: palette.dominantSwatch
                    ?: palette.mutedSwatch
                swatch?.rgb
            }
        }
        if (extracted != null) {
            vinylAccentCache.put(artworkUri, extracted)
            accent = Color(extracted)
        }
    }

    return accent
}