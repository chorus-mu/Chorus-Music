package pushkar.chorus.music.ui.screens.lockscreen

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import kotlin.math.max

/**
 * Clean-room AGSL optical Liquid Glass shader for Android 13+ (API 33+).
 *
 * Expects premultiplied alpha glyph content via [RenderEffect.createRuntimeShaderEffect]
 * and an album-artwork [backdrop] shader. Estimates curved glass surface normals from
 * finite-difference glyph alpha gradients, refracts and disperses the backdrop near glyph
 * edges, absorbs ambient palette color inside the glass volume, and renders top-left
 * specular rim reflections with bottom-right caustic bounce.
 */
private const val LIQUID_GLASS_CLOCK_AGSL = """
    uniform shader content;
    uniform shader backdrop;
    uniform float2 uResolution;
    uniform float uIntensity;
    uniform float uScaleX;
    uniform float uScaleY;
    uniform half4 uTintColor;
    uniform half4 uHighlightColor;

    half4 main(float2 fragCoord) {
        half4 src = content.eval(fragCoord);
        float alpha = float(src.a);
        if (alpha <= 0.002) {
            return half4(0.0);
        }

        // Aspect-compensated isotropic 8-way + wide dome sampling eliminates cross-axis stair-stepping
        float sx = 1.6 / clamp(uScaleX, 0.55, 1.8);
        float sy = 1.6 / clamp(uScaleY, 0.55, 1.8);
        float d1x = sx * 0.7071;
        float d1y = sy * 0.7071;

        float aE  = float(content.eval(fragCoord + float2(sx, 0.0)).a);
        float aW  = float(content.eval(fragCoord - float2(sx, 0.0)).a);
        float aS  = float(content.eval(fragCoord + float2(0.0, sy)).a);
        float aN  = float(content.eval(fragCoord - float2(0.0, sy)).a);
        float aSE = float(content.eval(fragCoord + float2(d1x, d1y)).a);
        float aNW = float(content.eval(fragCoord - float2(d1x, d1y)).a);
        float aSW = float(content.eval(fragCoord + float2(-d1x, d1y)).a);
        float aNE = float(content.eval(fragCoord + float2(d1x, -d1y)).a);

        // Wide ring for smooth convex dome curvature toward glyph interior
        float wx = sx * 2.4;
        float wy = sy * 2.4;
        float aWE = float(content.eval(fragCoord + float2(wx, 0.0)).a);
        float aWW = float(content.eval(fragCoord - float2(wx, 0.0)).a);
        float aWS = float(content.eval(fragCoord + float2(0.0, wy)).a);
        float aWN = float(content.eval(fragCoord - float2(0.0, wy)).a);

        float2 gradNear = float2(
            (aW - aE) + (aNW - aSE + aSW - aNE) * 0.5,
            (aN - aS) + (aNW - aSE + aNE - aSW) * 0.5
        ) * 0.5;
        float2 gradWide = float2(aWW - aWE, aWN - aWS);
        float2 grad = gradNear * 0.58 + gradWide * 0.42;
        float gradLen = length(grad);

        float2 smoothNormal = (gradLen > 0.005) ? (grad / gradLen) : float2(0.0, 0.0);
        float domeCurve = smoothstep(0.03, 0.92, clamp(gradLen * 0.80, 0.0, 1.0));
        float interiorFactor = smoothstep(0.18, 0.96, alpha) * (1.0 - domeCurve * 0.42);

        // Smooth lens displacement from glyph edges into interior
        float2 center = uResolution * 0.5;
        float2 fromCenter = fragCoord - center;
        float refractMag = (2.6 + 6.4 * uIntensity) * domeCurve;
        float2 refractCoord = fragCoord - smoothNormal * refractMag - fromCenter * (0.02 * uIntensity);

        // 5-tap center-weighted silky frosted disk sample + hardware bilinear BitmapShader (zero interior pixel blocks)
        float frostR = 5.5 + 8.5 * uIntensity;
        float disp = (0.30 + 0.55 * uIntensity) * domeCurve;
        float3 bCenter = float3(backdrop.eval(refractCoord).rgb);
        float3 b0 = float3(backdrop.eval(refractCoord + float2( frostR,  frostR)).rgb);
        float3 b1 = float3(backdrop.eval(refractCoord + float2(-frostR,  frostR)).rgb);
        float3 b2 = float3(backdrop.eval(refractCoord + float2( frostR, -frostR)).rgb);
        float3 b3 = float3(backdrop.eval(refractCoord + float2(-frostR, -frostR)).rgb);
        float3 bgFrost = bCenter * 0.28 + (b0 + b1 + b2 + b3) * 0.18;

        float rSplit = float(backdrop.eval(refractCoord + smoothNormal * disp).r);
        float bSplit = float(backdrop.eval(refractCoord - smoothNormal * disp).b);
        bgFrost = mix(bgFrost, float3(rSplit, bgFrost.g, bSplit), 0.28 * domeCurve);

        // Subtle continuous vertical optical sheen + ambient palette absorption
        float vertSheen = smoothstep(0.95, 0.10, clamp(fragCoord.y / max(uResolution.y, 1.0), 0.0, 1.0));
        float3 glassBody = mix(bgFrost, float3(uTintColor.rgb), 0.22 + 0.14 * uIntensity);
        glassBody = mix(glassBody, float3(0.96, 0.98, 1.0), 0.30 + 0.12 * interiorFactor + 0.10 * vertSheen);

        // Soft directional specular highlights rolled off smoothly with screen blend
        float topLeftSpec = pow(max(dot(smoothNormal, float2(-0.62, -0.78)), 0.0), 2.2) * domeCurve;
        float bottomRightCaustic = pow(max(dot(smoothNormal, float2(0.56, 0.83)), 0.0), 2.8) * domeCurve;
        float rimGlow = smoothstep(0.18, 0.90, domeCurve) * (0.12 + 0.12 * uIntensity);

        float3 specAdd = float3(1.0) * (topLeftSpec * (0.50 + 0.26 * uIntensity))
            + float3(uHighlightColor.rgb) * (bottomRightCaustic * (0.26 * uIntensity))
            + float3(rimGlow);

        float3 finalRgb = 1.0 - (1.0 - glassBody) * (1.0 - clamp(specAdd, 0.0, 0.90));
        float finalAlpha = clamp(alpha * mix(0.86, 0.97, max(topLeftSpec, domeCurve * 0.5)), 0.0, 1.0);

        return half4(half3(finalRgb * finalAlpha), half(finalAlpha));
    }
"""

/**
 * Applies the optical AGSL Liquid Glass shader + proportion scaling on API 33+,
 * or scales cleanly on older APIs while letting [IosLiquidGlassClockText] handle
 * the Compose gradient/rim fallback.
 *
 * Strictly disabled when [isAodMode] is true so AOD never runs heavy refraction shaders.
 */
fun Modifier.iosLiquidGlassClock(
    enabled: Boolean,
    isAodMode: Boolean,
    intensity: Float = 0.25f,
    scaleXFactor: Float,
    scaleYFactor: Float,
    palette: LockscreenArtworkPalette,
    scaleXProvider: () -> Float = { scaleXFactor },
    scaleYProvider: () -> Float = { scaleYFactor },
): Modifier = composed {
    val clampedScaleX = scaleXFactor.coerceIn(0.55f, 1.5f)
    val clampedScaleY = scaleYFactor.coerceIn(0.55f, 1.6f)
    val clampedIntensity = intensity.coerceIn(0f, 1f)

    if (!enabled || isAodMode || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return@composed this.graphicsLayer {
            clip = false
            scaleX = scaleXProvider().coerceIn(0.55f, 1.5f)
            scaleY = scaleYProvider().coerceIn(0.55f, 1.6f)
            transformOrigin = TransformOrigin(0.5f, 0.5f)
        }
    }

    val backdropBitmap = getCachedLockscreenBackdropBitmap(palette.backdropKey)
    val runtimeShader = remember { createLiquidGlassRuntimeShader() }
    var lastSizeW by remember { mutableStateOf(-1f) }
    var lastSizeH by remember { mutableStateOf(-1f) }
    var lastBitmapRef by remember { mutableStateOf<Bitmap?>(null) }
    var lastVibrantArgb by remember { mutableStateOf(0) }
    var lastLightArgb by remember { mutableStateOf(0) }
    var lastMutedArgb by remember { mutableStateOf(0) }
    var cachedBackdropShader by remember { mutableStateOf<Shader?>(null) }

    this.graphicsLayer {
        val effectiveScaleX = scaleXProvider().coerceIn(0.55f, 1.5f)
        val effectiveScaleY = scaleYProvider().coerceIn(0.55f, 1.6f)
        clip = false
        scaleX = effectiveScaleX
        scaleY = effectiveScaleY
        transformOrigin = TransformOrigin(0.5f, 0.5f)

        val width = size.width.coerceAtLeast(1f)
        val height = size.height.coerceAtLeast(1f)
        val vibrantArgb = palette.vibrant.toArgb()
        val lightArgb = palette.lightVibrant.toArgb()
        val mutedArgb = palette.muted.toArgb()
        val darkArgb = palette.darkBase.toArgb()

        val needsBackdropRebuild = cachedBackdropShader == null ||
            lastBitmapRef !== backdropBitmap ||
            lastSizeW != width ||
            lastSizeH != height ||
            (backdropBitmap == null && (
                lastVibrantArgb != vibrantArgb ||
                    lastLightArgb != lightArgb ||
                    lastMutedArgb != mutedArgb
                ))

        if (needsBackdropRebuild) {
            cachedBackdropShader = buildBackdropShader(
                bitmap = backdropBitmap,
                targetWidth = width,
                targetHeight = height,
                vibrantArgb = vibrantArgb,
                lightArgb = lightArgb,
                mutedArgb = mutedArgb,
                darkArgb = darkArgb,
            )
            lastBitmapRef = backdropBitmap
            lastSizeW = width
            lastSizeH = height
            lastVibrantArgb = vibrantArgb
            lastLightArgb = lightArgb
            lastMutedArgb = mutedArgb
        }

        val tintColor = palette.lightVibrant
        val highlightColor = palette.vibrant
        runtimeShader.setFloatUniform("uResolution", width, height)
        runtimeShader.setFloatUniform("uIntensity", clampedIntensity)
        runtimeShader.setFloatUniform("uScaleX", effectiveScaleX)
        runtimeShader.setFloatUniform("uScaleY", effectiveScaleY)
        runtimeShader.setFloatUniform(
            "uTintColor",
            tintColor.red,
            tintColor.green,
            tintColor.blue,
            tintColor.alpha,
        )
        runtimeShader.setFloatUniform(
            "uHighlightColor",
            highlightColor.red,
            highlightColor.green,
            highlightColor.blue,
            highlightColor.alpha,
        )
        cachedBackdropShader?.let { shaderInput ->
            runtimeShader.setInputShader("backdrop", shaderInput)
        }
        renderEffect = RenderEffect
            .createRuntimeShaderEffect(runtimeShader, "content")
            .asComposeRenderEffect()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createLiquidGlassRuntimeShader(): RuntimeShader =
    RuntimeShader(LIQUID_GLASS_CLOCK_AGSL)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildBackdropShader(
    bitmap: Bitmap?,
    targetWidth: Float,
    targetHeight: Float,
    vibrantArgb: Int,
    lightArgb: Int,
    mutedArgb: Int,
    darkArgb: Int,
): Shader {
    if (bitmap != null && !bitmap.isRecycled && bitmap.width > 0 && bitmap.height > 0) {
        val shader = BitmapShader(bitmap, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR)
        shader.setFilterMode(BitmapShader.FILTER_MODE_LINEAR)
        val matrix = Matrix()
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        // Cover the clock area cleanly while retaining artwork proportion
        val scale = max(targetWidth / bw, (targetHeight * 2.2f) / bh)
        val dx = (targetWidth - bw * scale) * 0.5f
        val dy = (targetHeight - bh * scale) * 0.35f
        matrix.setScale(scale, scale)
        matrix.postTranslate(dx, dy)
        shader.setLocalMatrix(matrix)
        return shader
    }

    return LinearGradient(
        0f,
        0f,
        targetWidth,
        targetHeight,
        intArrayOf(vibrantArgb, lightArgb, mutedArgb, darkArgb),
        floatArrayOf(0f, 0.32f, 0.7f, 1f),
        Shader.TileMode.MIRROR,
    )
}
