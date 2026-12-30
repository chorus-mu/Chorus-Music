package pushkar.chorus.music.ui.utils

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private const val WARMUP_AGSL = """
uniform float2 uSize;
half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0, 1.0));
    return half4(uv.x, uv.y, 0.5, 0.0);
}
"""

@Composable
fun GpuStartupWarmup() {
    val tier = RenderQualityController.tier.value
    if (tier == RenderQualityTier.THERMAL_SAFE) return

    var phase by remember { mutableStateOf(0) }
    var done by remember { mutableStateOf(false) }
    if (done) return

    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val tinyBmp = remember { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }
    androidx.compose.runtime.DisposableEffect(tinyBmp) {
        onDispose {
            if (!tinyBmp.isRecycled) tinyBmp.recycle()
        }
    }
    val bmpShader = remember(tinyBmp) {
        BitmapShader(tinyBmp, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    val runtimeShader = remember(tier) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && tier == RenderQualityTier.FULL) {
            runCatching {
                RuntimeShader(WARMUP_AGSL).apply {
                    setFloatUniform("uSize", 1f, 1f)
                }
            }.getOrNull()
        } else {
            null
        }
    }

    LaunchedEffect(Unit) {
        // Stagger Skia shader compilations across separate idle frames so Mali/Adreno GPUs
        // never choke on 5 heavy pipelines in one command buffer (prevents 4950ms cold-start stalls).
        withFrameNanos { }
        delay(80L)
        phase = 1
        withFrameNanos { }
        delay(48L)
        phase = 2
        withFrameNanos { }
        delay(48L)
        phase = 3
        withFrameNanos { }
        withFrameNanos { }
        done = true
    }

    if (phase == 0) return

    val useBlurLayer = phase >= 3 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    Canvas(
        modifier = Modifier
            .size(if (phase >= 3) 4.dp else 8.dp)
            .graphicsLayer {
                alpha = 0.004f
                shape = RoundedCornerShape(2.dp)
                clip = true
                compositingStrategy = if (phase >= 2) CompositingStrategy.Offscreen else CompositingStrategy.Auto
                if (useBlurLayer) {
                    renderEffect = android.graphics.RenderEffect.createBlurEffect(
                        8f,
                        8f,
                        Shader.TileMode.CLAMP,
                    ).asComposeRenderEffect()
                }
            },
    ) {
        if (phase == 1) {
            drawRoundRect(
                brush = Brush.linearGradient(
                    colors = listOf(Color.White, Color.Gray, Color.Transparent),
                ),
                cornerRadius = CornerRadius(2f, 2f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color.White, Color(0xFF444466), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.5f),
                    radius = size.maxDimension.coerceAtLeast(1f),
                ),
                blendMode = BlendMode.SrcOver,
            )
        } else if (phase == 2) {
            // Warm DstIn fade-mask & BitmapShader pipeline on its own light frame
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color.Black, Color.Transparent),
                ),
                blendMode = BlendMode.DstIn,
            )
            paint.shader = bmpShader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
            // Warm AGSL RuntimeShader + RenderEffect blur on its own frame
            paint.shader = runtimeShader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
        }
    }
}
