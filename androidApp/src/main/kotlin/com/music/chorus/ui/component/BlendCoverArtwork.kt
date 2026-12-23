package pushkar.chorus.music.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.blend.BlendStore

data class BlendPalette(
    val name: String,
    val base: Color,
    val colors: List<Color>,
)

/**
 * Curated high-contrast palette bank assigned collision-free per Blend via [BlendStore.getOrAssignPaletteIndex].
 */
val BLEND_PALETTES: List<BlendPalette> = listOf(
    BlendPalette("Coral Pulse", Color(0xFF16101E), listOf(Color(0xFFFF4D6D), Color(0xFFFF9E00), Color(0xFF5B6CFF), Color(0xFF00D4AA))),
    BlendPalette("Acid Aurora", Color(0xFF0D1A1C), listOf(Color(0xFF00F5A0), Color(0xFF00D9F5), Color(0xFF9B5DE5), Color(0xFFF15BB5))),
    BlendPalette("Solar Berry", Color(0xFF1D0E17), listOf(Color(0xFFFF5E7E), Color(0xFF8A2BE2), Color(0xFFFFD166), Color(0xFF06D6A0))),
    BlendPalette("Cobalt Dusk", Color(0xFF0B132B), listOf(Color(0xFF3A86FF), Color(0xFFFF006E), Color(0xFFFFBE0B), Color(0xFF8338EC))),
    BlendPalette("Emerald Riot", Color(0xFF091815), listOf(Color(0xFF10B981), Color(0xFFF59E0B), Color(0xFFEC4899), Color(0xFF38BDF8))),
    BlendPalette("Crimson Volt", Color(0xFF190B0E), listOf(Color(0xFFE11D48), Color(0xFFFB7185), Color(0xFF6366F1), Color(0xFFFACC15))),
    BlendPalette("Tangerine Haze", Color(0xFF1D120C), listOf(Color(0xFFFF6B35), Color(0xFFF7C59F), Color(0xFF2EC4B6), Color(0xFF7B2CBF))),
    BlendPalette("Indigo Mint", Color(0xFF0D1022), listOf(Color(0xFF667EEA), Color(0xFF764BA2), Color(0xFF43E97B), Color(0xFF38F9D7))),
    BlendPalette("Berry Teal", Color(0xFF13111E), listOf(Color(0xFFD946EF), Color(0xFF06B6D4), Color(0xFFF97316), Color(0xFF84CC16))),
    BlendPalette("Ochre Plum", Color(0xFF1A0F14), listOf(Color(0xFFF43F5E), Color(0xFFEAB308), Color(0xFF14B8A6), Color(0xFF8B5CF6))),
)

@Composable
fun rememberBlendPalette(token: String): BlendPalette {
    val context = LocalContext.current
    return remember(token) {
        val idx = BlendStore.getOrAssignPaletteIndex(context, token)
        BLEND_PALETTES[idx.mod(BLEND_PALETTES.size)]
    }
}

/**
 * Dynamic geometric Chorus Blend playlist cover card (no user avatars).
 * Renders distinct compositions for 2, 3, and 4+ members using the Blend's persisted collision-free palette.
 */
@Composable
fun BlendCoverArtwork(
    token: String,
    memberCount: Int,
    subtitle: String = "",
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 14.dp,
    shape: Shape = RoundedCornerShape(cornerRadius),
    showLabels: Boolean = true,
) {
    val palette = rememberBlendPalette(token)
    val count = memberCount.coerceAtLeast(2)

    BoxWithConstraints(
        modifier = modifier
            .clip(shape),
    ) {
        val isCompact = maxWidth < 88.dp
        val isHero = maxWidth >= 180.dp

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen },
        ) {
            val w = size.width
            val h = size.height
            val minDim = minOf(w, h)
            val c0 = palette.colors[0]
            val c1 = palette.colors[1]
            val c2 = palette.colors[2]
            val c3 = palette.colors[3]

            // Base backdrop + soft radial wash
            drawRect(color = palette.base)
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(c0.copy(alpha = 0.36f), palette.base, c1.copy(alpha = 0.30f)),
                    center = Offset(w * 0.28f, h * 0.22f),
                    radius = minDim * 1.1f,
                ),
            )

            // Distinct geometric collision compositions for 2, 3, and 4+ members
            when {
                count <= 2 -> {
                    val r = minDim * 0.30f
                    val cy = h * 0.47f
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c0, c1), Offset(w * 0.1f, h * 0.15f), Offset(w * 0.65f, h * 0.78f)),
                        radius = r,
                        center = Offset(w * 0.37f, cy),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c2, c0), Offset(w * 0.9f, h * 0.15f), Offset(w * 0.35f, h * 0.78f)),
                        radius = r,
                        center = Offset(w * 0.63f, cy),
                        blendMode = BlendMode.Screen,
                    )
                    // Soft luminous overlap lens
                    drawOval(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset(w * 0.50f - minDim * 0.11f, cy - minDim * 0.21f),
                        size = Size(minDim * 0.22f, minDim * 0.42f),
                    )
                }
                count == 3 -> {
                    val r = minDim * 0.26f
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c0, c1)),
                        radius = r,
                        center = Offset(w * 0.50f, h * 0.33f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c2, c0)),
                        radius = r,
                        center = Offset(w * 0.33f, h * 0.59f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c1, c3)),
                        radius = r,
                        center = Offset(w * 0.67f, h * 0.59f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        color = Color.White.copy(alpha = 0.20f),
                        radius = minDim * 0.085f,
                        center = Offset(w * 0.50f, h * 0.50f),
                    )
                }
                else -> {
                    val r = minDim * 0.245f
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c0, c1)),
                        radius = r,
                        center = Offset(w * 0.35f, h * 0.34f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c2, c0)),
                        radius = r,
                        center = Offset(w * 0.65f, h * 0.34f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c1, c3)),
                        radius = r,
                        center = Offset(w * 0.35f, h * 0.62f),
                        blendMode = BlendMode.Screen,
                    )
                    drawCircle(
                        brush = Brush.linearGradient(listOf(c3, c2)),
                        radius = r,
                        center = Offset(w * 0.65f, h * 0.62f),
                        blendMode = BlendMode.Screen,
                    )
                    val core = minDim * 0.19f
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.18f),
                        topLeft = Offset((w - core) / 2f, (h * 0.48f) - core / 2f),
                        size = Size(core, core),
                        cornerRadius = CornerRadius(core / 2f, core / 2f),
                    )
                }
            }

            // Bottom scrim for crisp white wordmark legibility
            if (showLabels && !isCompact) {
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.58f)),
                        startY = h * 0.46f,
                        endY = h,
                    ),
                )
            }
        }

        if (showLabels && !isCompact) {
            val pad = if (isHero) 16.dp else 10.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isHero) 6.dp else 4.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isHero) 7.dp else 5.dp)
                            .clip(CircleShape)
                            .then(Modifier),
                    ) {
                        Canvas(Modifier.fillMaxSize()) { drawCircle(Color.White.copy(alpha = 0.92f)) }
                    }
                    Text(
                        text = "CHORUS",
                        color = Color.White.copy(alpha = 0.92f),
                        fontSize = if (isHero) 11.sp else 8.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        maxLines = 1,
                    )
                }

                Column {
                    Text(
                        text = "Blend",
                        color = Color.White,
                        fontSize = if (isHero) 30.sp else 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        lineHeight = if (isHero) 30.sp else 18.sp,
                        maxLines = 1,
                    )
                    if (subtitle.isNotBlank()) {
                        Text(
                            text = subtitle,
                            color = Color.White.copy(alpha = 0.86f),
                            fontSize = if (isHero) 12.sp else 9.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/**
 * Palette-matched circular Story Ring button for opening a Blend's story.
 * Displays two luminous dots inside a dark ring; subtly highlights when unseen updates exist.
 */
@Composable
fun BlendStoryRingButton(
    token: String,
    hasUnseen: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = rememberBlendPalette(token)
    val ringColor = if (hasUnseen) palette.colors[0] else palette.colors[0].copy(alpha = 0.55f)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(46.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(color = palette.base)
            drawCircle(
                color = ringColor,
                radius = r - 2.dp.toPx(),
                style = androidx.compose.ui.graphics.drawscope.Stroke(
                    width = if (hasUnseen) 2.5.dp.toPx() else 1.5.dp.toPx(),
                ),
            )
            // Two overlapping glowing dots representing blended tastes
            drawCircle(
                color = palette.colors[0],
                radius = r * 0.24f,
                center = Offset(center.x - r * 0.16f, center.y + r * 0.08f),
            )
            drawCircle(
                color = palette.colors[1],
                radius = r * 0.21f,
                center = Offset(center.x + r * 0.17f, center.y - r * 0.10f),
            )
        }
    }
}
