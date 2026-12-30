package pushkar.chorus.music.ui.player

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class BurnDotSpec(
    val x: Float,
    val y: Float,
    val delay: Float,
    val speed: Float,
    val seed: Float,
)

// Single source of truth shared between the AGSL ember rim shader and the hardware clipPath mask,
// so the incoming Card / Immersive (and its backdrop mesh) reveals inside EVERY burning dot
// from Frame 1 with zero seam and zero 50% midpoint pop.
internal val PAPER_BURN_DOTS = listOf(
    // Inner ring around center trigger (ignites immediately on Frame 1)
    BurnDotSpec(0.32f, 0.36f, 0.00f, 0.64f, 0.7f),
    BurnDotSpec(0.69f, 0.38f, 0.03f, 0.64f, 1.9f),
    BurnDotSpec(0.38f, 0.54f, 0.06f, 0.66f, 3.1f),
    BurnDotSpec(0.66f, 0.53f, 0.09f, 0.66f, 4.3f),
    // Mid scattered dots
    BurnDotSpec(0.20f, 0.24f, 0.13f, 0.68f, 5.2f),
    BurnDotSpec(0.80f, 0.25f, 0.16f, 0.68f, 6.4f),
    BurnDotSpec(0.50f, 0.20f, 0.19f, 0.70f, 7.6f),
    BurnDotSpec(0.20f, 0.66f, 0.21f, 0.70f, 8.8f),
    BurnDotSpec(0.82f, 0.68f, 0.23f, 0.70f, 9.5f),
    BurnDotSpec(0.52f, 0.72f, 0.25f, 0.72f, 10.7f),
    // Outer corners & center bridge
    BurnDotSpec(0.14f, 0.10f, 0.28f, 0.78f, 11.9f),
    BurnDotSpec(0.88f, 0.10f, 0.30f, 0.78f, 12.6f),
    BurnDotSpec(0.24f, 0.88f, 0.32f, 0.80f, 13.8f),
    BurnDotSpec(0.78f, 0.90f, 0.34f, 0.80f, 14.5f),
    BurnDotSpec(0.50f, 0.44f, 0.36f, 0.90f, 15.7f),
)

private fun dotEdgeWarp(ang: Double, seed: Float): Float {
    return (sin(ang * 5.0 + seed) * 0.028 +
        cos(ang * 9.0 - seed * 1.7) * 0.016 +
        sin(ang * 13.0 + seed * 2.3) * 0.009).toFloat()
}

/**
 * Builds the exact union [Path] of all active burning dots in screen coordinates so the incoming
 * scene reveals inside every dot from Frame 1 in real time (zero offscreen layer, safe over TextureView).
 */
fun buildPaperBurnClipPath(
    size: Size,
    progress: Float,
    rootSize: Size = size,
    offsetInRoot: Offset = Offset.Zero,
    invert: Boolean = false,
): Path {
    val w = rootSize.width
    val h = rootSize.height
    if (w <= 0f || h <= 0f || size.width <= 0f || size.height <= 0f) return Path()
    val p = progress.coerceIn(0f, 1f)
    val dotsPath = Path()
    if (p >= 0.998f) {
        dotsPath.addRect(Rect(0f, 0f, size.width, size.height))
    } else if (p > 0.002f) {
        val steps = 32
        val ox = offsetInRoot.x
        val oy = offsetInRoot.y
        for (dot in PAPER_BURN_DOTS) {
            val baseR = (p - dot.delay).coerceAtLeast(0f) * dot.speed
            if (baseR <= 0f) continue
            val cx = dot.x * w - ox
            val cy = dot.y * h - oy
            val dotPath = Path()
            for (i in 0..steps) {
                val ang = (i.toDouble() / steps) * (PI * 2.0)
                val rNorm = (baseR - dotEdgeWarp(ang, dot.seed)).coerceAtLeast(0f)
                val rPx = rNorm * w
                val x = cx + cos(ang).toFloat() * rPx
                val y = cy + sin(ang).toFloat() * rPx
                if (i == 0) dotPath.moveTo(x, y) else dotPath.lineTo(x, y)
            }
            dotPath.close()
            dotsPath.addPath(dotPath)
        }
    }
    if (!invert) return dotsPath
    val fullRect = Path().apply { addRect(Rect(0f, 0f, size.width, size.height)) }
    return Path().apply {
        op(fullRect, dotsPath, PathOperation.Difference)
    }
}

/**
 * Hardware-clipped [Shape] synced 1:1 with [PaperBurnMorphOverlay].
 * Set [invert] = true to punch burning holes out of the outgoing top layer so the incoming layer
 * underneath reveals inside every burning dot from Frame 1.
 */
class PaperBurnRevealShape(
    private val progress: Float,
    private val rootSize: Size,
    private val offsetInRoot: Offset = Offset.Zero,
    private val invert: Boolean = false,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        return Outline.Generic(
            buildPaperBurnClipPath(
                size = size,
                progress = progress,
                rootSize = rootSize,
                offsetInRoot = offsetInRoot,
                invert = invert,
            )
        )
    }
}

/**
 * Convenience modifier for real-time per-dot clipping of an incoming or outgoing layer.
 */
fun Modifier.paperBurnRevealClip(
    active: Boolean,
    progress: () -> Float,
    invert: Boolean = false,
    rootSize: (() -> Size)? = null,
    offsetInRoot: () -> Offset = { Offset.Zero },
): Modifier = if (!active) {
    this
} else {
    this.graphicsLayer {
        val p = progress().coerceIn(0f, 1f)
        if (p < 0.998f) {
            shape = PaperBurnRevealShape(
                progress = p,
                rootSize = rootSize?.invoke() ?: size,
                offsetInRoot = offsetInRoot(),
                invert = invert,
            )
            clip = true
        } else {
            clip = invert
            if (invert) {
                shape = PaperBurnRevealShape(
                    progress = 1f,
                    rootSize = rootSize?.invoke() ?: size,
                    offsetInRoot = offsetInRoot(),
                    invert = true,
                )
            }
        }
    }
}

// Full-GPU Dotted Ember Paper Burn rim shader (matches PAPER_BURN_DOTS & dotEdgeWarp 1:1):
// - Draws ONLY the glowing orange -> gold -> white-hot ember rim, dark charred ash edge, and
//   soft scorch halo around the exact same 15 dots clipped by PaperBurnRevealShape.
// - Inside each dot (d < 0) is crystal clear so the real incoming Card / Immersive / Mesh shows
//   through immediately from Frame 1.
// - Zero pre-darkening veil, zero reverse burn-out, zero 50% midpoint gap.
private const val PAPER_BURN_AGSL = """
uniform float2 uSize;
uniform float uProgress;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm(float2 p) {
    float sum = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 3; i++) {
        sum += amp * vnoise(p);
        p = p * 2.07 + float2(17.1, 31.7);
        amp *= 0.5;
    }
    return sum;
}

float burnDot(float2 p, float2 c, float raw, float delay, float speed, float seed) {
    float t = max(raw - delay, 0.0) * speed;
    if (t <= 0.0) return 10.0;
    float2 diff = p - c;
    float ang = atan(diff.y, diff.x);
    float edgeWarp = sin(ang * 5.0 + seed) * 0.028
                   + cos(ang * 9.0 - seed * 1.7) * 0.016
                   + sin(ang * 13.0 + seed * 2.3) * 0.009;
    return (length(diff) + edgeWarp) - t;
}

half4 main(float2 fragCoord) {
    float2 sizeSafe = max(uSize, float2(1.0, 1.0));
    float2 uv = fragCoord / sizeSafe;
    float aspect = sizeSafe.y / sizeSafe.x;
    float2 p = float2(uv.x, uv.y * aspect);

    float raw = clamp(uProgress, 0.0, 1.0);

    float d = 10.0;
    d = min(d, burnDot(p, float2(0.32, 0.36 * aspect), raw, 0.00, 0.64, 0.7));
    d = min(d, burnDot(p, float2(0.69, 0.38 * aspect), raw, 0.03, 0.64, 1.9));
    d = min(d, burnDot(p, float2(0.38, 0.54 * aspect), raw, 0.06, 0.66, 3.1));
    d = min(d, burnDot(p, float2(0.66, 0.53 * aspect), raw, 0.09, 0.66, 4.3));
    d = min(d, burnDot(p, float2(0.20, 0.24 * aspect), raw, 0.13, 0.68, 5.2));
    d = min(d, burnDot(p, float2(0.80, 0.25 * aspect), raw, 0.16, 0.68, 6.4));
    d = min(d, burnDot(p, float2(0.50, 0.20 * aspect), raw, 0.19, 0.70, 7.6));
    d = min(d, burnDot(p, float2(0.20, 0.66 * aspect), raw, 0.21, 0.70, 8.8));
    d = min(d, burnDot(p, float2(0.82, 0.68 * aspect), raw, 0.23, 0.70, 9.5));
    d = min(d, burnDot(p, float2(0.52, 0.72 * aspect), raw, 0.25, 0.72, 10.7));
    d = min(d, burnDot(p, float2(0.14, 0.10 * aspect), raw, 0.28, 0.78, 11.9));
    d = min(d, burnDot(p, float2(0.88, 0.10 * aspect), raw, 0.30, 0.78, 12.6));
    d = min(d, burnDot(p, float2(0.24, 0.88 * aspect), raw, 0.32, 0.80, 13.8));
    d = min(d, burnDot(p, float2(0.78, 0.90 * aspect), raw, 0.34, 0.80, 14.5));
    d = min(d, burnDot(p, float2(0.50, 0.44 * aspect), raw, 0.36, 0.90, 15.7));

    float env = smoothstep(0.0, 0.03, raw) * smoothstep(1.0, 0.92, raw);

    const float charWidth = 0.036;
    const float emberWidth = 0.028;
    const float scorchWidth = 0.064;

    if (d < 0.0) {
        return half4(0.0);
    } else if (d < charWidth) {
        float t = clamp(d / charWidth, 0.0, 1.0);
        float hotNoise = fbm(p * 20.0 + float2(raw * 1.6, -raw * 1.2));
        float emberMask = smoothstep(0.36, 0.72, hotNoise) * (1.0 - t * t);
        float whiteHot = smoothstep(0.62, 0.88, hotNoise) * smoothstep(0.55, 0.0, t);

        half3 charCol = half3(0.055, 0.028, 0.018);
        half3 orangeCol = half3(1.0, 0.34, 0.04);
        half3 yellowCol = half3(1.0, 0.84, 0.28);
        half3 hotCol = half3(1.0, 0.97, 0.82);

        half3 col = mix(charCol, orangeCol, half(emberMask));
        col = mix(col, yellowCol, half(emberMask * (1.0 - t)));
        col = mix(col, hotCol, half(whiteHot * 0.92));

        float a = (1.0 - smoothstep(0.75, 1.0, t) * 0.14) * env;
        return half4(col * half(a), half(a));
    } else if (d < charWidth + emberWidth) {
        float t = clamp((d - charWidth) / emberWidth, 0.0, 1.0);
        float glowNoise = smoothstep(0.36, 0.80, fbm(p * 15.0 + float2(3.1, raw * 1.2)));
        half3 glow = mix(half3(0.46, 0.14, 0.03), half3(1.0, 0.50, 0.12), half(glowNoise));
        float a = (1.0 - t * t) * (0.55 + 0.35 * glowNoise) * env;
        return half4(glow * half(a), half(a));
    } else if (d < charWidth + emberWidth + scorchWidth) {
        float t = clamp((d - charWidth - emberWidth) / scorchWidth, 0.0, 1.0);
        float a = (1.0 - t) * (1.0 - t) * 0.34 * env;
        return half4(half3(0.15, 0.075, 0.03) * half(a), half(a));
    }
    return half4(0.0);
}
"""

/**
 * Full-GPU Dotted Ember Paper Burn rim overlay (zero startup delay, single continuous pass).
 */
@Composable
fun PaperBurnMorphOverlay(
    progress: () -> Float,
    reverse: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val p = progress().coerceIn(0f, 1f)
    if (p <= 0.002f || p >= 0.998f) return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        PaperBurnAgslCanvas(
            progress = p,
            modifier = modifier,
        )
    } else {
        PaperBurnFallbackCanvas(
            progress = p,
            modifier = modifier,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun PaperBurnAgslCanvas(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(PAPER_BURN_AGSL) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uProgress", progress.coerceIn(0f, 1f))
        paint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

@Composable
private fun PaperBurnFallbackCanvas(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas
        val steps = 28
        for (dot in PAPER_BURN_DOTS) {
            val baseR = (progress - dot.delay).coerceAtLeast(0f) * dot.speed
            if (baseR <= 0f) continue
            val cx = dot.x * w
            val cy = dot.y * h
            val path = Path().apply {
                for (i in 0..steps) {
                    val ang = (i.toDouble() / steps) * (PI * 2.0)
                    val rNorm = (baseR - dotEdgeWarp(ang, dot.seed)).coerceAtLeast(0f)
                    val rPx = rNorm * w
                    val x = cx + cos(ang).toFloat() * rPx
                    val y = cy + sin(ang).toFloat() * rPx
                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                }
                close()
            }
            drawPath(
                path = path,
                color = Color(0xBB0D0806),
                style = Stroke(width = w * 0.055f, cap = StrokeCap.Round),
            )
            drawPath(
                path = path,
                color = Color(0xCCFF7A1C),
                style = Stroke(width = w * 0.022f, cap = StrokeCap.Round),
            )
        }
    }
}
