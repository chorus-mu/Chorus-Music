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
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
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
import kotlinx.coroutines.withTimeoutOrNull
import pushkar.chorus.music.ui.utils.FailsafeCacheHandler
import pushkar.chorus.music.ui.utils.RenderQualityTier
import pushkar.chorus.music.ui.theme.ChorusMotion
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

// Smooth symmetric S-curve so the AGSL liquid-ink melt lingers through the middle (0.3-0.7)
// instead of rushing 85% in the first 110ms like EaseGlide did.
internal val ArtworkMorphEasing = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

private const val MELT_INTENSITY = 0.55f
private const val MELT_SCALE = 2.4f
private const val MELT_ABERRATION = 0.35f
private const val MORPH_STYLE_COUNT = 8
private const val MESH_GRID = 8
private const val RIPPLE_RINGS = 3.0f
private const val RIPPLE_MAX_DP = 14f

// All-in-one AGSL transition shader supporting 8 distinct rotating morph styles:
//   0 = Melt (organic fBm reveal)
//   1 = Liquid Ripple (expanding concentric water shockwave)
//   2 = Vortex Swirl (spiral twist cross-dissolve)
//   3 = Glass Wipe (diagonal refractive prism lens sweep)
//   4 = Radial Zoom Iris (feathered zoom whip reveal)
//   5 = Ribbon Curtain (silky vertical prism slats sweep)
//   6 = Ink Wave Horizon (bottom-to-top arc liquid melt)
//   7 = Liquid Fold (smooth directional wave fold reveal)
// AGSL forbids `shader` function parameters: uniform shaders are .eval()'d directly in main().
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
uniform float uStyle;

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
    for (int i = 0; i < 4; i++) {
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

half4 main(float2 fragCoord) {
    float2 uv = fragCoord / max(uSize, float2(1.0, 1.0));
    float p = clamp(uProgress, 0.0, 1.0);
    float env = sin(p * 3.14159265359);

    float2 fromUv = uv;
    float2 toUv = uv;
    float m = p;
    float2 caOffset = float2(uAberration * env * 0.03, 0.0);

    if (uStyle < 0.5) {
        // 0: Organic fBm Melt
        float nn = fbm(uv * uScale + uTime * 0.03);
        float warp = fbm(uv * uScale * 1.7 - uTime * 0.02);
        float2 g = float2(nn, warp) - 0.5;
        fromUv = uv + g * uIntensity * 0.5 * p;
        toUv = uv - g * uIntensity * 0.5 * (1.0 - p);
        m = smoothstep(nn - 0.15, nn + 0.15, p);
    } else if (uStyle < 1.5) {
        // 1: Expanding Liquid Ripple (true-to-size gentle displacement)
        float2 d = uv - 0.5;
        float dist = length(d) + 0.0001;
        float2 dir = d / dist;
        float front = p * 0.92;
        float ring = exp(-pow((dist - front) * 9.0, 2.0));
        float wave = sin((dist - front) * 28.0 - uTime * 2.0) * ring * 0.032 * env;
        fromUv = uv + dir * wave;
        toUv = uv - dir * wave * 0.85;
        m = 1.0 - smoothstep(front - 0.10, front + 0.10, dist);
        caOffset = dir * (uAberration * ring * 0.018);
    } else if (uStyle < 2.5) {
        // 2: Vortex Swirl
        float2 d = uv - 0.5;
        float dist = length(d);
        float falloff = smoothstep(0.75, 0.0, dist);
        float angleFrom = falloff * env * 1.8 * p;
        float angleTo = -falloff * env * 1.8 * (1.0 - p);
        float sF = sin(angleFrom);
        float cF = cos(angleFrom);
        float sT = sin(angleTo);
        float cT = cos(angleTo);
        fromUv = float2(d.x * cF - d.y * sF, d.x * sF + d.y * cF) + 0.5;
        toUv = float2(d.x * cT - d.y * sT, d.x * sT + d.y * cT) + 0.5;
        m = smoothstep(0.08, 0.92, p);
        caOffset = normalize(d + float2(0.0001, 0.0001)) * (uAberration * env * 0.018 * falloff);
    } else if (uStyle < 3.5) {
        // 3: Diagonal Liquid Glass Wipe (crisp true-to-size prism band)
        float diag = (uv.x * 0.72 + uv.y * 0.28);
        float edge = mix(-0.18, 1.18, p);
        float band = exp(-pow((diag - edge) * 7.5, 2.0));
        float2 refr = float2(0.72, 0.28) * (band * 0.042 * sin(uv.y * 10.0 + uTime * 1.4));
        fromUv = uv + refr;
        toUv = uv - refr * 0.8;
        m = 1.0 - smoothstep(edge - 0.09, edge + 0.09, diag);
        caOffset = float2(0.72, 0.28) * (uAberration * band * 0.020);
    } else if (uStyle < 4.5) {
        // 4: Clean Radial Feathered Iris (micro <=3% breath so the card never looks zoomed/oversized)
        float2 d = uv - 0.5;
        float dist = length(d);
        float zoomFrom = 1.0 - 0.03 * p;
        float zoomTo = 1.0 + 0.03 * (1.0 - p);
        fromUv = d * zoomFrom + 0.5;
        toUv = d * zoomTo + 0.5;
        float radius = mix(-0.08, 0.82, p);
        m = 1.0 - smoothstep(radius - 0.14, radius + 0.14, dist);
        caOffset = normalize(d + float2(0.0001, 0.0001)) * (uAberration * env * 0.016);
    } else if (uStyle < 5.5) {
        // 5: Ribbon Curtain (silky vertical prism slats sweeping left to right)
        float bandIndex = floor(uv.x * 7.0) / 7.0;
        float localP = clamp((p * 1.45) - (bandIndex * 0.45), 0.0, 1.0);
        float wave = sin(uv.y * 6.28318 + uTime * 1.8) * 0.018 * sin(localP * 3.14159);
        fromUv = float2(uv.x + wave, uv.y - 0.025 * localP);
        toUv = float2(uv.x - wave, uv.y + 0.025 * (1.0 - localP));
        m = smoothstep(0.0, 1.0, localP);
        caOffset = float2(uAberration * sin(localP * 3.14159) * 0.014, 0.0);
    } else if (uStyle < 6.5) {
        // 6: Ink Wave Horizon (bottom-to-top silky arc liquid melt)
        float arc = (1.0 - uv.y) + 0.12 * sin(uv.x * 3.14159265);
        float wobble = sin(uv.x * 16.0 + uTime * 1.5) * 0.028 * env;
        float edge = mix(-0.18, 1.24, p);
        m = 1.0 - smoothstep(edge - 0.12, edge + 0.12, arc + wobble);
        float band = exp(-pow((arc - edge) * 6.5, 2.0));
        fromUv = float2(uv.x, uv.y - band * 0.032);
        toUv = float2(uv.x, uv.y + band * 0.032);
        caOffset = float2(0.0, uAberration * band * 0.016);
    } else {
        // 7: Liquid Fold (soft horizontal ripple wave fold cross-dissolve)
        float sx = sin(uv.y * 12.0 + p * 6.28318) * 0.035 * env;
        float sy = cos(uv.x * 9.0 - p * 4.5) * 0.022 * env;
        fromUv = uv + float2(sx, sy);
        toUv = uv - float2(sx, sy) * 0.85;
        float sweep = uv.x * 0.5 + 0.5 * (1.0 - uv.y);
        float edge = mix(-0.16, 1.16, p);
        m = 1.0 - smoothstep(edge - 0.14, edge + 0.14, sweep + sx * 1.6);
        caOffset = float2(uAberration * env * 0.015, uAberration * env * 0.008);
    }

    float2 fR = coverUV(clamp(fromUv + caOffset, 0.001, 0.999), uSize, uFromSize) * uFromSize;
    float2 fG = coverUV(clamp(fromUv, 0.001, 0.999), uSize, uFromSize) * uFromSize;
    float2 fB = coverUV(clamp(fromUv - caOffset, 0.001, 0.999), uSize, uFromSize) * uFromSize;

    float2 tR = coverUV(clamp(toUv + caOffset, 0.001, 0.999), uSize, uToSize) * uToSize;
    float2 tG = coverUV(clamp(toUv, 0.001, 0.999), uSize, uToSize) * uToSize;
    float2 tB = coverUV(clamp(toUv - caOffset, 0.001, 0.999), uSize, uToSize) * uToSize;

    half3 fromCol = half3(
        uFrom.eval(fR).r,
        uFrom.eval(fG).g,
        uFrom.eval(fB).b
    );
    half3 toCol = half3(
        uTo.eval(tR).r,
        uTo.eval(tG).g,
        uTo.eval(tB).b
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
    onMorphActiveChange: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val resolvedMorphMillis = crossfadeMillis.coerceIn(1_200, 8_000)
    val morphEnabledHere = enabled && tier != RenderQualityTier.THERMAL_SAFE
    val morphSizePx = if (tier == RenderQualityTier.FULL) 512 else 384

    var currentKey by remember { mutableStateOf(contentKey) }
    var currentUrl by remember { mutableStateOf(artworkUrl) }
    var outgoingUrl by remember { mutableStateOf<String?>(null) }
    var fromBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var toBitmap by remember { mutableStateOf<Bitmap?>(null) }
    // Keep the active track's decoded bitmap warm in RAM so Frame 0 of any track change
    // holds Song A synchronously while Song B loads (zero flash, zero backtrack).
    var retainedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isMorphRunning by remember { mutableStateOf(false) }
    var morphStyleIndex by remember { mutableStateOf(((System.nanoTime() and 0xFF).toInt()) % MORPH_STYLE_COUNT) }
    val morphProgress = remember { Animatable(1f) }

    val trackChangedPending = morphEnabledHere &&
        contentKey != null &&
        currentKey != null &&
        contentKey != currentKey &&
        !isUserDragging()

    val isActiveNow = isMorphRunning || trackChangedPending
    LaunchedEffect(isActiveNow) {
        onMorphActiveChange(isActiveNow)
    }
    DisposableEffect(Unit) {
        onDispose { onMorphActiveChange(false) }
    }

    LaunchedEffect(morphEnabledHere, preloadUrls, morphSizePx) {
        if (!morphEnabledHere) return@LaunchedEffect
        preloadUrls.forEach { url ->
            loadMorphBitmap(context, url, morphSizePx)
        }
    }

    // Warm the initial track's bitmap so the very first song change has zero backtrack too.
    LaunchedEffect(morphEnabledHere, artworkUrl, morphSizePx) {
        if (!morphEnabledHere || artworkUrl.isNullOrBlank()) return@LaunchedEffect
        if (retainedBitmap == null && !isMorphRunning) {
            retainedBitmap = loadMorphBitmap(context, artworkUrl, morphSizePx)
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
            retainedBitmap = artworkUrl?.let { loadMorphBitmap(context, it, morphSizePx) }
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
            retainedBitmap = loadMorphBitmap(context, artworkUrl, morphSizePx)
            return@LaunchedEffect
        }

        val interrupted = isMorphRunning && outgoingUrl != null
        val outUrl = if (!interrupted || morphProgress.value >= 0.5f) {
            currentUrl
        } else {
            outgoingUrl
        }
        val inUrl = artworkUrl

        // Prefer the already-warm retained bitmap for Song A so we never wait on disk/decode for it.
        // Guard Song B decode with a timeout so the old card can NEVER stay frozen on top of the new song.
        val fromBmp = retainedBitmap?.takeIf { !it.isRecycled && outUrl == currentUrl }
            ?: outUrl?.let { withTimeoutOrNull(1_500L) { loadMorphBitmap(context, it, morphSizePx) } }
        val toBmp = withTimeoutOrNull(2_500L) {
            loadMorphBitmap(context, inUrl, morphSizePx)
        }

        // Advance currentKey/currentUrl immediately once decode completes or times out so rapid skips never stick.
        currentKey = contentKey
        currentUrl = inUrl
        if (fromBmp != null && toBmp != null) {
            // True non-repeating random pick across all 8 AGSL morph styles on every track change.
            morphStyleIndex = (morphStyleIndex + 1 + kotlin.random.Random.nextInt(MORPH_STYLE_COUNT - 1)) % MORPH_STYLE_COUNT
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
                retainedBitmap = toBmp
                isMorphRunning = false
                outgoingUrl = null
                fromBitmap = null
                toBitmap = null
            }
        } else {
            retainedBitmap = toBmp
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
            styleIndex = morphStyleIndex,
            modifier = modifier,
        )
    } else if (trackChangedPending && retainedBitmap?.isRecycled == false) {
        // Hold Song A synchronously on Frame 0 while Song B decodes (zero flash / zero backtrack).
        Image(
            bitmap = retainedBitmap!!.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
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
    styleIndex: Int = 0,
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
            styleIndex = styleIndex,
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
    styleIndex: Int = 0,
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
        shader.setFloatUniform("uStyle", (styleIndex % MORPH_STYLE_COUNT).toFloat())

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
