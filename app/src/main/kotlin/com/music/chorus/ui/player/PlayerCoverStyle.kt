package pushkar.chorus.music.ui.player

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
            val labelR = r * 0.36f
            val ringCenterR = r * 0.68f
            val ringWidth = r * 0.64f

            // Album-color-blended deep vinyl body (covers 0.36r..1.00r, leaving center label clear)
            val discBrush = Brush.radialGradient(
                0.35f to lerp(Color(0xFF141418), tint, 0.24f),
                0.44f to lerp(Color(0xFF0A0A0D), tint, 0.14f),
                0.72f to lerp(Color(0xFF09090B), tint, 0.10f),
                0.95f to lerp(Color(0xFF121216), tint, 0.16f),
                1.00f to lerp(Color(0xFF222228), tint, 0.22f),
                center = c,
                radius = r
            )
            drawCircle(
                brush = discBrush,
                radius = ringCenterR,
                center = c,
                style = Stroke(width = ringWidth)
            )

            // Soft album-tinted deadwax halo around the center label
            drawCircle(
                color = tint.copy(alpha = 0.20f),
                radius = r * 0.395f,
                center = c,
                style = Stroke(width = r * 0.065f)
            )

            // Fine micro-grooves + track-divider bands
            val grooveTint = lerp(Color.White, tint, 0.45f)
            val grooveCount = 24
            val startR = r * 0.44f
            val endR = r * 0.955f
            val step = (endR - startR) / grooveCount
            for (i in 0..grooveCount) {
                val rad = startR + i * step
                val isTrackGap = i == 6 || i == 13 || i == 20
                drawCircle(
                    color = grooveTint.copy(alpha = if (isTrackGap) 0.10f else 0.04f),
                    radius = rad,
                    center = c,
                    style = Stroke(width = if (isTrackGap) 1.4.dp.toPx() else 0.7.dp.toPx())
                )
            }

            // Deadwax run-out boundary ring
            drawCircle(
                color = grooveTint.copy(alpha = 0.07f),
                radius = r * 0.425f,
                center = c,
                style = Stroke(width = 0.9.dp.toPx())
            )

            // Paper label rim bevel
            drawCircle(
                color = lerp(Color.White, tint, 0.30f).copy(alpha = 0.28f),
                radius = labelR,
                center = c,
                style = Stroke(width = 1.4.dp.toPx())
            )

            // Metallic brushed-chrome spindle collar + bore
            val collarR = r * 0.072f
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFFF4F4F5),
                        lerp(Color(0xFF71717A), tint, 0.25f),
                        Color(0xFFE4E4E7)
                    ),
                    start = Offset(c.x - collarR, c.y - collarR),
                    end = Offset(c.x + collarR, c.y + collarR)
                ),
                radius = collarR,
                center = c
            )
            drawCircle(
                color = Color(0xFF09090B),
                radius = r * 0.042f,
                center = c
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
        val tint = if (accentColor != Color.Unspecified) accentColor else Color(0xFF71717A)
        val tonearmAngle by animateFloatAsState(
            targetValue = if (isPlaying) 34f else 0f,
            animationSpec = tween(
                durationMillis = 750,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            ),
            label = "vinylTonearmAngle",
        )

        Canvas(modifier) {
            val r = size.minDimension / 2f
            val c = Offset(size.width / 2f, size.height / 2f)
            val ringCenterR = r * 0.68f
            val ringWidth = r * 0.64f
            val sheenColor = lerp(Color.White, tint, 0.22f)

            // Stationary dual-lobe conical specular sheen (confined to vinyl grooves)
            val sheenBrush = Brush.sweepGradient(
                0.00f to Color.Transparent,
                0.06f to sheenColor.copy(alpha = 0.16f),
                0.11f to sheenColor.copy(alpha = 0.06f),
                0.18f to Color.Transparent,
                0.45f to Color.Transparent,
                0.56f to sheenColor.copy(alpha = 0.18f),
                0.62f to sheenColor.copy(alpha = 0.07f),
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

            // Outer rim bevel highlight
            val rimWidth = 1.5.dp.toPx()
            drawCircle(
                color = lerp(Color.White, tint, 0.35f).copy(alpha = 0.22f),
                radius = r - rimWidth / 2f,
                center = c,
                style = Stroke(width = rimWidth)
            )

            // Center metallic spindle bushing & authentic spindle hole (Chorus-Deck style)
            val spindleR = (r * 0.095f).coerceAtLeast(8.dp.toPx())
            drawCircle(
                color = Color.Black.copy(alpha = 0.45f),
                radius = spindleR + 1.dp.toPx(),
                center = c,
            )
            drawCircle(
                brush = Brush.radialGradient(
                    0.0f to Color(0xFFF0F0F4),
                    0.55f to Color(0xFFB8B9C2),
                    1.0f to Color(0xFF60626A),
                    center = c,
                    radius = spindleR,
                ),
                radius = spindleR,
                center = c,
            )
            drawCircle(
                color = Color(0xFF08080A),
                radius = spindleR * 0.38f,
                center = c,
            )

            // Chorus-Deck Ceramic Tonearm + 3D Pearl Knob
            if (showTonearm) {
                val pivot = Offset(size.width * 0.883f, size.height * 0.117f)
                val rodLen = size.height * 0.565f
                val rodWidth = 2.4.dp.toPx()
                val cartW = 11.dp.toPx()
                val cartH = 16.dp.toPx()

                rotate(degrees = tonearmAngle, pivot = pivot) {
                    // Subtle arm shadow
                    drawLine(
                        color = Color.Black.copy(alpha = 0.22f),
                        start = pivot + Offset(-0.5.dp.toPx(), 1.5.dp.toPx()),
                        end = Offset(pivot.x - 0.5.dp.toPx(), pivot.y + rodLen + 1.5.dp.toPx()),
                        strokeWidth = rodWidth + 1.dp.toPx(),
                        cap = StrokeCap.Round,
                    )

                    // Slender cylindrical ceramic rod
                    drawLine(
                        brush = Brush.horizontalGradient(
                            colors = listOf(
                                Color(0xFFFFFFFF),
                                Color(0xFFF4ECE4),
                                Color(0xFFD6C8BB),
                            ),
                            startX = pivot.x - rodWidth / 2f,
                            endX = pivot.x + rodWidth / 2f,
                        ),
                        start = pivot,
                        end = Offset(pivot.x, pivot.y + rodLen),
                        strokeWidth = rodWidth,
                        cap = StrokeCap.Round,
                    )

                    // Accent-colored headshell / cartridge capsule
                    val cartTop = pivot.y + rodLen - cartH * 0.22f
                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.24f),
                        topLeft = Offset(pivot.x - cartW / 2f + 0.5.dp.toPx(), cartTop + 1.5.dp.toPx()),
                        size = Size(cartW, cartH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.5.dp.toPx()),
                    )
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                tint.copy(alpha = 0.92f),
                                tint,
                                tint.copy(alpha = 0.82f),
                            ),
                            start = Offset(pivot.x - cartW / 2f, cartTop),
                            end = Offset(pivot.x + cartW / 2f, cartTop + cartH),
                        ),
                        topLeft = Offset(pivot.x - cartW / 2f, cartTop),
                        size = Size(cartW, cartH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4.5.dp.toPx()),
                    )
                }

                // 3D Warm Pearl Spherical Knob over the pivot
                val pearlR = 9.5.dp.toPx()
                drawCircle(
                    color = Color(0xFF3B251A).copy(alpha = 0.22f),
                    radius = pearlR * 1.08f,
                    center = pivot + Offset(0.5.dp.toPx(), 2.dp.toPx()),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to Color(0xFFFCF8F2),
                        0.28f to Color(0xFFF9F0E1),
                        0.58f to Color(0xFFE9DDC8),
                        0.82f to Color(0xFFD8C4AD),
                        1.00f to Color(0xFFB89F88),
                        center = pivot - Offset(pearlR * 0.30f, pearlR * 0.36f),
                        radius = pearlR * 1.35f,
                    ),
                    radius = pearlR,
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

internal object VinylSleeveCoverStyle : PlayerCoverStyle {
    override val spins = true
    override val artSpinsWithShape = false

    @Composable
    override fun shape(cornerRadius: Dp): Shape = RoundedCornerShape(cornerRadius.coerceAtMost(12.dp))

    @Composable
    override fun Decoration(modifier: Modifier, accentColor: Color) = Unit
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

        // Deep vinyl body blended with album/background accent color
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

        // Rotating micro-grooves + visible spin sheen arcs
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
            // Rotating vinyl gleam arcs so spin is clearly visible on the peeking edge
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

        // Glossy white specular light reflections (matching vinyl sheen in reference)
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

internal fun PlayerArtworkStyle.coverStyle(): PlayerCoverStyle = when (this) {
    PlayerArtworkStyle.CARD -> CardCoverStyle
    PlayerArtworkStyle.VINYL -> VinylCoverStyle
    PlayerArtworkStyle.VINYL_SLEEVE -> VinylSleeveCoverStyle
    PlayerArtworkStyle.CLOVER -> CloverCoverStyle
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
