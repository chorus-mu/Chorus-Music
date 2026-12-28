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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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

    var ready by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    if (done) return

    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    val tinyBmp = remember { Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888) }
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
        // Yield until after the initial visible frames settle before warming shaders.
        withFrameNanos { }
        withFrameNanos { }
        delay(120L)
        ready = true
        withFrameNanos { }
        withFrameNanos { }
        done = true
    }

    if (!ready) return

    Canvas(
        modifier = Modifier
            .size(1.dp)
            .graphicsLayer {
                alpha = 0.004f
                shape = RoundedCornerShape(1.dp)
                clip = true
                compositingStrategy = CompositingStrategy.ModulateAlpha
            },
    ) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color.White, Color.Transparent),
                center = Offset(size.width * 0.5f, size.height * 0.5f),
                radius = size.maxDimension.coerceAtLeast(1f),
            ),
        )
        paint.shader = bmpShader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
            paint.shader = runtimeShader
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
            }
        }
    }
}
