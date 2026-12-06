package pushkar.chorus.music.ui.player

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
        showTonearm: Boolean = false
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
        showTonearm: Boolean
    ) {
        val tint = if (accentColor != Color.Unspecified) accentColor else Color(0xFF71717A)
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

            // Optional stationary turntable tonearm in top-right quadrant
            if (showTonearm) {
                val pivot = Offset(size.width * 0.87f, size.height * 0.15f)
                val elbow = Offset(size.width * 0.84f, size.height * 0.51f)
                val head = Offset(size.width * 0.70f, size.height * 0.71f)

                // Soft arm shadow
                val shadowOffset = Offset(3.dp.toPx(), 4.dp.toPx())
                val armShadowPath = Path().apply {
                    moveTo(pivot.x + shadowOffset.x, pivot.y + shadowOffset.y)
                    lineTo(elbow.x + shadowOffset.x, elbow.y + shadowOffset.y)
                    lineTo(head.x + shadowOffset.x, head.y + shadowOffset.y)
                }
                drawPath(
                    path = armShadowPath,
                    color = Color.Black.copy(alpha = 0.38f),
                    style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Pivot base & counterweight
                val pivotR = r * 0.078f
                drawCircle(color = Color(0xFF27272A), radius = pivotR, center = pivot)
                drawCircle(
                    color = lerp(Color(0xFFA1A1AA), tint, 0.20f),
                    radius = pivotR,
                    center = pivot,
                    style = Stroke(width = 1.4.dp.toPx())
                )
                drawCircle(color = Color(0xFFD4D4D8), radius = pivotR * 0.48f, center = pivot)
                drawCircle(color = Color(0xFF18181B), radius = pivotR * 0.18f, center = pivot)

                // Arm tube
                val armPath = Path().apply {
                    moveTo(pivot.x, pivot.y)
                    lineTo(elbow.x, elbow.y)
                    lineTo(head.x, head.y)
                }
                drawPath(
                    path = armPath,
                    color = lerp(Color(0xFFE4E4E7), tint, 0.15f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Headshell + album-blended cartridge accent
                rotate(degrees = 32f, pivot = head) {
                    val shellW = r * 0.065f
                    val shellH = r * 0.115f
                    drawRoundRect(
                        color = Color(0xFF27272A),
                        topLeft = Offset(head.x - shellW / 2f, head.y - shellH * 0.15f),
                        size = Size(shellW, shellH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx())
                    )
                    drawRoundRect(
                        color = lerp(Color(0xFFA1A1AA), tint, 0.25f),
                        topLeft = Offset(head.x - shellW / 2f, head.y - shellH * 0.15f),
                        size = Size(shellW, shellH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()),
                        style = Stroke(width = 1.dp.toPx())
                    )
                    drawRoundRect(
                        color = lerp(Color(0xFFF43F5E), tint, 0.55f),
                        topLeft = Offset(head.x - shellW * 0.28f, head.y + shellH * 0.62f),
                        size = Size(shellW * 0.56f, shellH * 0.28f),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.dp.toPx())
                    )
                }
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
    PlayerArtworkStyle.VINYL -> VinylCoverStyle
    PlayerArtworkStyle.CLOVER -> CloverCoverStyle
}

private const val CoverRotationMillis = 20_000L

@Composable
internal fun rememberCoverRotation(style: PlayerCoverStyle, isPlaying: Boolean): State<Float> =
    if (isPlaying && style.spins) {
        val angle = remember { mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            while (true) {
                withFrameMillis { frame ->
                    angle.floatValue = (frame % CoverRotationMillis) / CoverRotationMillis.toFloat() * 360f
                }
            }
        }
        angle
    } else {
        remember { mutableFloatStateOf(0f) }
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
