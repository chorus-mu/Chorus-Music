package pushkar.chorus.music.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import pushkar.chorus.music.ui.utils.FailsafeCacheHandler
import pushkar.chorus.music.ui.utils.RenderQualityTier
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

internal val ArtworkMorphEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

private const val MELT_INTENSITY = 0.55f
private const val MELT_SCALE = 2.4f
private const val MELT_ABERRATION = 0.35f
private const val MESH_GRID = 8
private const val RIPPLE_RINGS = 3.0f
private const val RIPPLE_MAX_DP = 14f

private const val ARTWORK_MELT_AGSL = """
uniform shader uFrom;
uniform shader uTo;
uniform float2 uSize;
uniform float2 uFromSize;
uniform float2 uToSize;
uniform float uProgress;
uniform float uTime;
uniform float uIntensity;
uniform float uScale;
uniform float uAberration;

float hash21(float2 p) {
    p = fract(p * float2(123.34, 456.21));
    p += dot(p, p + 45.32);
    return fract(p.x * p.y);
}

float valueNoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    float2 u = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
}

float fbm(float2 p) {
    float value = 0.0;
    float amp = 0.5;
    float2 shift = float2(19.1, 47.7);
    for (int i = 0; i < 5; i++) {
        value += amp * valueNoise(p);
        p = p * 2.02 + shift;
        amp *= 0.5;
    }
    return value;
}

float2 coverUV(float2 uv, float2 viewSize, float2 texSize) {
    float viewAspect = max(viewSize.x, 1.0) / max(viewSize.y, 1.0);
    float texAspect = max(texSize.x, 1.0) / max(texSize.y, 1.0);
    float2 scale = float2(1.0, 1.0);
    if (texAspect > viewAspect) {
        scale.x = viewAspect / texAspect;
    } else {
        scale.y = texAspect / viewAspect;
    }
    return (uv - 0.5) * scale + 0.5;
}

half4 sampleClamped(shader s, float2 uv, float2 viewSize, float2 texSize) {
    float2 mapped = coverUV(clamp(uv, 0.001, 0.999), viewSize, texSize);
    return s.eval(mapped * texSize);
}

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0, 1.0));
    float p = clamp(uProgress, 0.0, 1.0);
    float env = sin(p * 3.14159265359);

    float nn = fbm(uv * uScale + uTime * 0.03);
    float warp = fbm(uv * uScale * 1.7 - uTime * 0.02);
    float2 g = float2(nn, warp) - 0.5;

    float2 fromUv = uv + g * uIntensity * 0.5 * p;
    float2 toUv = uv - g * uIntensity * 0.5 * (1.0 - p);
    float m = smoothstep(nn - 0.15, nn + 0.15, p);

    float ca = uAberration * env * 0.03;

    half3 fromCol = half3(
        sampleClamped(uFrom, fromUv + float2(ca, 0.0), uSize, uFromSize).r,
        sampleClamped(uFrom, fromUv, uSize, uFromSize).g,
        sampleClamped(uFrom, fromUv - float2(ca, 0.0), uSize, uFromSize).b
    );
    half3 toCol = half3(
        sampleClamped(uTo, toUv + float2(ca, 0.0), uSize, uToSize).r,
        sampleClamped(uTo, toUv, uSize, uToSize).g,
        sampleClamped(uTo, toUv - float2(ca, 0.0), uSize, uToSize).b
    );

    half3 color = mix(fromCol, toCol, half(m));
    return half4(color, 1.0);
}
"""

internal suspend fun loadMorphBitmap(
    context: Context,
    url: String,
    targetSizePx: Int,
): Bitmap? = withContext(Dispatchers.IO) {
    val cacheKey = "morph_art_${targetSizePx}_${url.hashCode()}"
    FailsafeCacheHandler.getBitmap(context, cacheKey)?.let { cached ->
        if (!cached.isRecycled) return@withContext cached
    }
    val decoded = runCatching {
        val request = ImageRequest.Builder(context)
            .data(url)
            .size(targetSizePx)
            .allowHardware(false)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .networkCachePolicy(CachePolicy.ENABLED)
            .build()
        val result = SingletonImageLoader.get(context).execute(request)
        val raw = result.image?.toBitmap() ?: return@runCatching null
        if (raw.config == Bitmap.Config.ARGB_8888 && !raw.isMutable) {
            raw
        } else {
            raw.copy(Bitmap.Config.ARGB_8888, false)
        }
    }.getOrNull() ?: return@withContext null

    FailsafeCacheHandler.putBitmap(context, cacheKey, decoded)
    decoded
}

/**
 * Reusable song-to-song artwork morph host shared by [Thumbnail] and the full-bleed hero.
 * Reads animation progress only in the Canvas draw phase so parents recompose only at start/end.
 */
@Composable
internal fun ArtworkMorphHost(
    contentKey: String?,
    artworkUrl: String?,
    enabled: Boolean,
    tier: RenderQualityTier,
    crossfadeMillis: Int,
    preloadUrls: List<String> = emptyList(),
    isUserDragging: () -> Boolean = { false },
    aberration: Float = MELT_ABERRATION,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedMorphMillis = crossfadeMillis.coerceIn(450, 8_000)
    val morphEnabledHere = enabled && tier != RenderQualityTier.THERMAL_SAFE
    val morphSizePx = if (tier == RenderQualityTier.FULL) 720 else 512

    var currentKey by remember { mutableStateOf(contentKey) }
    var currentUrl by remember { mutableStateOf(artworkUrl) }
    var outgoingUrl by remember { mutableStateOf<String?>(null) }
    var fromBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var toBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isMorphRunning by remember { mutableStateOf(false) }
    val morphProgress = remember { Animatable(1f) }

    LaunchedEffect(morphEnabledHere, preloadUrls, morphSizePx) {
        if (!morphEnabledHere) return@LaunchedEffect
        preloadUrls.forEach { url ->
            loadMorphBitmap(context, url, morphSizePx)
        }
    }

    LaunchedEffect(contentKey, artworkUrl, morphEnabledHere) {
        if (!morphEnabledHere) {
            currentKey = contentKey
            currentUrl = artworkUrl
            outgoingUrl = null
            fromBitmap = null
            toBitmap = null
            isMorphRunning = false
            morphProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (contentKey == currentKey && artworkUrl == currentUrl) {
            return@LaunchedEffect
        }
        if (contentKey != null && contentKey == currentKey) {
            // Same song, fallback URL rung changed: adopt silently without self-melting.
            currentUrl = artworkUrl
            return@LaunchedEffect
        }
        if (currentKey == null || currentUrl.isNullOrBlank() || artworkUrl.isNullOrBlank()) {
            currentKey = contentKey
            currentUrl = artworkUrl
            outgoingUrl = null
            fromBitmap = null
            toBitmap = null
            isMorphRunning = false
            morphProgress.snapTo(1f)
            return@LaunchedEffect
        }
        if (isUserDragging()) {
            currentKey = contentKey
            currentUrl = artworkUrl
            outgoingUrl = null
            fromBitmap = null
            toBitmap = null
            isMorphRunning = false
            morphProgress.snapTo(1f)
            return@LaunchedEffect
        }

        val interrupted = isMorphRunning && outgoingUrl != null
        val outUrl = if (!interrupted || morphProgress.value >= 0.5f) {
            currentUrl
        } else {
            outgoingUrl
        }
        val inUrl = artworkUrl

        val fromBmp = outUrl?.let { loadMorphBitmap(context, it, morphSizePx) }
        val toBmp = loadMorphBitmap(context, inUrl, morphSizePx)

        currentKey = contentKey
        currentUrl = inUrl
        if (fromBmp != null && toBmp != null) {
            outgoingUrl = outUrl
            fromBitmap = fromBmp
            toBitmap = toBmp
            morphProgress.snapTo(0f)
            isMorphRunning = true
            try {
                morphProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(resolvedMorphMillis, easing = ArtworkMorphEasing),
                )
            } finally {
                isMorphRunning = false
                outgoingUrl = null
                fromBitmap = null
                toBitmap = null
            }
        } else {
            isMorphRunning = false
            outgoingUrl = null
            fromBitmap = null
            toBitmap = null
            morphProgress.snapTo(1f)
        }
    }

    if (morphEnabledHere && isMorphRunning && fromBitmap != null && toBitmap != null) {
        ArtworkMorphOverlay(
            fromBitmap = fromBitmap!!,
            toBitmap = toBitmap!!,
            progress = { morphProgress.value },
            isActive = isMorphRunning,
            tier = tier,
            aberration = aberration,
            modifier = modifier,
        )
    }
}

@Composable
internal fun ArtworkMorphOverlay(
    fromBitmap: Bitmap,
    toBitmap: Bitmap,
    progress: () -> Float,
    isActive: Boolean,
    tier: RenderQualityTier,
    aberration: Float = MELT_ABERRATION,
    modifier: Modifier = Modifier,
) {
    val timeSeconds = remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isActive, fromBitmap, toBitmap) {
        if (!isActive) return@LaunchedEffect
        val startNanos = withFrameNanos { it }
        while (this.isActive) {
            val now = withFrameNanos { it }
            timeSeconds.floatValue = ((now - startNanos) / 1_000_000_000f)
        }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && tier == RenderQualityTier.FULL) {
        ArtworkMeltShaderCanvas(
            fromBitmap = fromBitmap,
            toBitmap = toBitmap,
            progress = progress,
            timeSeconds = { timeSeconds.floatValue },
            aberration = aberration,
            modifier = modifier.clipToBounds(),
        )
    } else {
        ArtworkRippleMeshCanvas(
            fromBitmap = fromBitmap,
            toBitmap = toBitmap,
            progress = progress,
            modifier = modifier.clipToBounds(),
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun ArtworkMeltShaderCanvas(
    fromBitmap: Bitmap,
    toBitmap: Bitmap,
    progress: () -> Float,
    timeSeconds: () -> Float,
    aberration: Float = MELT_ABERRATION,
    modifier: Modifier = Modifier,
) {
    val shader = remember { RuntimeShader(ARTWORK_MELT_AGSL) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
    val fromShader = remember(fromBitmap) {
        BitmapShader(fromBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }
    val toShader = remember(toBitmap) {
        BitmapShader(toBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
    }

    Canvas(modifier = modifier) {
        if (fromBitmap.isRecycled || toBitmap.isRecycled) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        shader.setInputShader("uFrom", fromShader)
        shader.setInputShader("uTo", toShader)
        shader.setFloatUniform("uSize", w, h)
        shader.setFloatUniform("uFromSize", fromBitmap.width.toFloat(), fromBitmap.height.toFloat())
        shader.setFloatUniform("uToSize", toBitmap.width.toFloat(), toBitmap.height.toFloat())
        shader.setFloatUniform("uProgress", progress().coerceIn(0f, 1f))
        shader.setFloatUniform("uTime", timeSeconds())
        shader.setFloatUniform("uIntensity", MELT_INTENSITY)
        shader.setFloatUniform("uScale", MELT_SCALE)
        shader.setFloatUniform("uAberration", aberration)

        paint.shader = shader
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, w, h, paint)
        }
    }
}

@Composable
private fun ArtworkRippleMeshCanvas(
    fromBitmap: Bitmap,
    toBitmap: Bitmap,
    progress: () -> Float,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val maxDispPx = with(density) { RIPPLE_MAX_DP.dp.toPx() }
    val verts = remember { FloatArray((MESH_GRID + 1) * (MESH_GRID + 1) * 2) }
    val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }

    Canvas(modifier = modifier) {
        if (fromBitmap.isRecycled || toBitmap.isRecycled) return@Canvas
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val p = progress().coerceIn(0f, 1f)
        val env = sin(p * PI).toFloat()

        // Outgoing layer ripples outward and fades out
        fillRippleVertices(
            verts = verts,
            viewW = w,
            viewH = h,
            bmpW = fromBitmap.width.toFloat(),
            bmpH = fromBitmap.height.toFloat(),
            progress = p,
            envelope = env,
            maxDispPx = maxDispPx,
            direction = 1f,
        )
        paint.alpha = ((1f - p) * 255f).toInt().coerceIn(0, 255)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmapMesh(
                fromBitmap,
                MESH_GRID,
                MESH_GRID,
                verts,
                0,
                null,
                0,
                paint,
            )
        }

        // Incoming layer counter-ripples into place and fades in
        fillRippleVertices(
            verts = verts,
            viewW = w,
            viewH = h,
            bmpW = toBitmap.width.toFloat(),
            bmpH = toBitmap.height.toFloat(),
            progress = p,
            envelope = env,
            maxDispPx = maxDispPx,
            direction = -1f,
        )
        paint.alpha = (p * 255f).toInt().coerceIn(0, 255)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawBitmapMesh(
                toBitmap,
                MESH_GRID,
                MESH_GRID,
                verts,
                0,
                null,
                0,
                paint,
            )
        }
    }
}

private fun fillRippleVertices(
    verts: FloatArray,
    viewW: Float,
    viewH: Float,
    bmpW: Float,
    bmpH: Float,
    progress: Float,
    envelope: Float,
    maxDispPx: Float,
    direction: Float,
) {
    // Aspect-preserving center-crop rect for bitmap vertices
    val scale = max(viewW / bmpW.coerceAtLeast(1f), viewH / bmpH.coerceAtLeast(1f))
    val drawW = bmpW * scale
    val drawH = bmpH * scale
    val left = (viewW - drawW) * 0.5f
    val top = (viewH - drawH) * 0.5f

    var index = 0
    val twoPi = (2.0 * PI).toFloat()
    for (row in 0..MESH_GRID) {
        val ny = row.toFloat() / MESH_GRID
        val baseY = top + ny * drawH
        for (col in 0..MESH_GRID) {
            val nx = col.toFloat() / MESH_GRID
            val baseX = left + nx * drawW
            val dx = nx - 0.5f
            val dy = ny - 0.5f
            val dist = hypot(dx, dy).coerceAtLeast(0.0001f)
            val wave = sin(dist * RIPPLE_RINGS * twoPi - progress * twoPi) * envelope * maxDispPx * direction
            val isBorder = row == 0 || row == MESH_GRID || col == 0 || col == MESH_GRID
            val disp = if (isBorder) 0f else wave
            verts[index++] = baseX + (dx / dist) * disp
            verts[index++] = baseY + (dy / dist) * disp
        }
    }
}
