package pushkar.chorus.music.ui.player

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.utils.rememberEmbeddedAudioArtwork
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.roundToInt

private const val MAX_VALID_MINI_COORD_PX = 10_000f

private fun Rect.isValidMiniBounds(): Boolean =
    width > 0f && height > 0f && top > -MAX_VALID_MINI_COORD_PX && top < MAX_VALID_MINI_COORD_PX

@Stable
internal class PlayerArtworkDock(
    private val progress: () -> Float,
    private val sheetOffsetPx: () -> Float,
    private val density: Density,
) {
    private var miniCoordinates by mutableStateOf<LayoutCoordinates?>(null)
    private var miniBounds by mutableStateOf<Rect?>(null)
    private var cardCoordinates by mutableStateOf<LayoutCoordinates?>(null)
    private var fullBleedCoordinates by mutableStateOf<LayoutCoordinates?>(null)
    private var miniIsCircular by mutableStateOf(false)
    private var cardCornerRadiusPx by mutableFloatStateOf(0f)
    // Snapshot the sheet offset at the exact placement pass when player coordinates are reported
    // so draw-phase subtraction never mixes two different animation frames (eliminates settle jitter).
    private var cardOffsetAtReportPx by mutableFloatStateOf(0f)
    private var fullBleedOffsetAtReportPx by mutableFloatStateOf(0f)
    private var cardRestingBounds by mutableStateOf<Rect?>(null)
    private var fullBleedRestingBounds by mutableStateOf<Rect?>(null)

    var fullBleedTarget by mutableStateOf(false)
        private set

    fun updateFullBleedTarget(fullBleed: Boolean) {
        fullBleedTarget = fullBleed
    }

    fun reportMiniArt(coordinates: LayoutCoordinates, circular: Boolean) {
        if (miniCoordinates !== coordinates) miniCoordinates = coordinates
        val bounds = coordinates.unclippedBoundsInRoot()
        if (bounds.isValidMiniBounds()) {
            miniBounds = bounds
        }
        if (miniIsCircular != circular) miniIsCircular = circular
    }

    private fun resolveMiniBounds(): Rect? {
        val live = miniCoordinates
            ?.takeIf { it.isAttached }
            ?.unclippedBoundsInRoot()
            ?.takeIf { it.isValidMiniBounds() }
        return live ?: miniBounds?.takeIf { it.isValidMiniBounds() }
    }

    fun releaseMiniArt(coordinates: LayoutCoordinates) {
        if (miniCoordinates === coordinates) miniCoordinates = null
    }

    fun reportPlayerArt(
        coordinates: LayoutCoordinates,
        fullBleed: Boolean,
        cornerRadiusPx: Float,
    ) {
        val currentOffset = sheetOffsetPx().coerceAtLeast(0f)
        val liveBounds = coordinates.takeIf { it.isAttached }?.unclippedBoundsInRoot()
        val resting = liveBounds?.translate(0f, -currentOffset)?.takeIf { it.width > 0f && it.height > 0f }
        if (fullBleed) {
            if (fullBleedCoordinates !== coordinates) fullBleedCoordinates = coordinates
            fullBleedOffsetAtReportPx = currentOffset
            if (resting != null) fullBleedRestingBounds = resting
        } else {
            if (cardCoordinates !== coordinates) cardCoordinates = coordinates
            if (cardCornerRadiusPx != cornerRadiusPx) cardCornerRadiusPx = cornerRadiusPx
            cardOffsetAtReportPx = currentOffset
            if (resting != null) cardRestingBounds = resting
        }
    }

    fun releasePlayerArt(coordinates: LayoutCoordinates) {
        if (cardCoordinates === coordinates) cardCoordinates = null
        if (fullBleedCoordinates === coordinates) fullBleedCoordinates = null
    }

    fun isTransitioning(): Boolean {
        val fraction = progress().coerceIn(0f, 1f)
        if (fraction <= 0f || fraction >= 1f) return false
        val hasMini = miniCoordinates?.isAttached == true || miniBounds != null
        val hasPlayer = (if (fullBleedTarget) fullBleedCoordinates else cardCoordinates)?.isAttached == true
        return hasMini && hasPlayer
    }

    fun currentPose(): ArtworkDockPose? {
        val fraction = progress().coerceIn(0f, 1f)
        if (fraction <= 0f || fraction >= 1f) return null

        val mini = resolveMiniBounds() ?: return null
        val cachedResting = if (fullBleedTarget) fullBleedRestingBounds else cardRestingBounds
        val target = cachedResting ?: run {
            val player = (if (fullBleedTarget) fullBleedCoordinates else cardCoordinates)
                ?.takeIf { it.isAttached }
                ?.unclippedBoundsInRoot()
                ?: return null
            val offsetAtReport = if (fullBleedTarget) fullBleedOffsetAtReportPx else cardOffsetAtReportPx
            player.translate(0f, -offsetAtReport)
        }

        return ArtworkDockPose(
            bounds = Rect(
                left = lerp(mini.left, target.left, fraction),
                top = lerp(mini.top, target.top, fraction),
                right = lerp(mini.right, target.right, fraction),
                bottom = lerp(mini.bottom, target.bottom, fraction),
            ),
            fraction = fraction,
        )
    }

    fun cornerRadiusPx(pose: ArtworkDockPose): Float {
        val mini = resolveMiniBounds() ?: return 0f
        val start = if (miniIsCircular) {
            minOf(mini.width, mini.height) / 2f
        } else {
            with(density) { 10.dp.toPx() }
        }
        val end = if (fullBleedTarget) 0f else cardCornerRadiusPx
        return lerp(start, end, pose.fraction)
            .coerceIn(0f, minOf(pose.bounds.width, pose.bounds.height) / 2f)
    }
}

private fun LayoutCoordinates.unclippedBoundsInRoot(): Rect {
    val topLeft = localToRoot(Offset.Zero)
    val bottomRight = localToRoot(Offset(size.width.toFloat(), size.height.toFloat()))
    return Rect(
        left = minOf(topLeft.x, bottomRight.x),
        top = minOf(topLeft.y, bottomRight.y),
        right = maxOf(topLeft.x, bottomRight.x),
        bottom = maxOf(topLeft.y, bottomRight.y),
    )
}

private class CloverMorphShape(
    private val morph: Morph,
    private val progress: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = morph.toPath(progress = progress.coerceIn(0f, 1f)).asComposePath()
        val matrix = androidx.compose.ui.graphics.Matrix().apply {
            scale(size.width, size.height)
        }
        path.transform(matrix)
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is CloverMorphShape && other.morph === morph && other.progress == progress

    override fun hashCode(): Int = 31 * morph.hashCode() + progress.hashCode()
}

private fun dockSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

internal data class ArtworkDockPose(
    val bounds: Rect,
    val fraction: Float,
)

internal val LocalPlayerArtworkDock = staticCompositionLocalOf<PlayerArtworkDock?> { null }

@Composable
internal fun Modifier.playerArtworkDockTarget(
    dock: PlayerArtworkDock?,
    fullBleed: Boolean = false,
    cornerRadius: Dp = 8.dp,
): Modifier {
    if (dock == null) return this

    val density = LocalDensity.current
    val currentFullBleed by rememberUpdatedState(fullBleed)
    val currentCornerRadiusPx by rememberUpdatedState(with(density) { cornerRadius.toPx() })
    val coordinates = remember(dock) { arrayOfNulls<LayoutCoordinates>(1) }

    DisposableEffect(dock) {
        onDispose { coordinates[0]?.let(dock::releasePlayerArt) }
    }
    SideEffect {
        coordinates[0]?.let {
            dock.reportPlayerArt(it, fullBleed, with(density) { cornerRadius.toPx() })
        }
    }

    return onGloballyPositioned { placed ->
        coordinates[0] = placed
        dock.reportPlayerArt(placed, currentFullBleed, currentCornerRadiusPx)
    }.graphicsLayer {
        alpha = if (dock.isTransitioning()) 0f else 1f
    }
}

@Composable
internal fun Modifier.playerArtworkDockSource(
    dock: PlayerArtworkDock?,
    circular: Boolean,
): Modifier {
    if (dock == null) return this

    val coordinates = remember(dock) { arrayOfNulls<LayoutCoordinates>(1) }
    DisposableEffect(dock) {
        onDispose { coordinates[0]?.let(dock::releaseMiniArt) }
    }
    SideEffect {
        coordinates[0]?.let { dock.reportMiniArt(it, circular) }
    }

    return onGloballyPositioned { placed ->
        coordinates[0] = placed
        dock.reportMiniArt(placed, circular)
    }.graphicsLayer {
        alpha = if (dock.isTransitioning()) 0f else 1f
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PlayerArtworkDockOverlay(
    dock: PlayerArtworkDock,
    artworkUrl: String?,
    localMediaId: String?,
    cropArtwork: Boolean,
    artworkStyle: PlayerArtworkStyle = PlayerArtworkStyle.CARD,
    isPlaying: Boolean = false,
    isVideo: Boolean = false,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var loadFailed by remember(artworkUrl) { mutableStateOf(false) }
    val artworkRequest = remember(context, artworkUrl) {
        ImageRequest.Builder(context)
            .data(artworkUrl)
            .placeholderMemoryCacheKey(artworkUrl)
            .size(768)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .build()
    }
    val embeddedArtwork: ImageBitmap? = rememberEmbeddedAudioArtwork(
        audioUriString = localMediaId?.takeIf { it.startsWith("content://") },
        enabled = artworkUrl.isNullOrBlank() || loadFailed,
    )
    val contentScale = if (cropArtwork) ContentScale.Crop else ContentScale.Fit
    val isVinyl = artworkStyle == PlayerArtworkStyle.VINYL && !dock.fullBleedTarget && !isVideo
    val isVinylSleeve = artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE && !dock.fullBleedTarget && !isVideo
    val isClover = artworkStyle == PlayerArtworkStyle.CLOVER && !dock.fullBleedTarget && !isVideo
    val vinylTonearm by rememberPreference(VinylTonearmKey, defaultValue = true)
    val vinylAccentColor = rememberVinylAccentColor(
        artworkUri = artworkUrl,
        enabled = isVinyl || isVinylSleeve,
        fallback = MaterialTheme.colorScheme.primary,
    )
    val cloverMorph = remember(isClover) {
        if (isClover) {
            Morph(
                start = MaterialShapes.Square,
                end = MaterialShapes.Clover8Leaf,
            )
        } else {
            null
        }
    }

    val cachedShapes = remember { HashMap<Int, RoundedCornerShape>(48) }

    Layout(
        content = {
            if (isVinylSleeve) {
                PeekingVinylDisc(
                    rotation = 0f,
                    accentColor = vinylAccentColor,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pose = dock.currentPose()
                            if (pose == null || size.width <= 0f || size.height <= 0f) {
                                alpha = 0f
                                return@graphicsLayer
                            }
                            val peekProgress = dockSmoothstep(0.20f, 1.0f, pose.fraction)
                            alpha = peekProgress
                            val discScale = ((pose.bounds.height * 0.88f) / size.height).coerceAtLeast(0.01f)
                            val scaledDiscW = size.width * discScale
                            val scaledDiscH = size.height * discScale
                            transformOrigin = TransformOrigin(0f, 0f)
                            translationX = pose.bounds.left + pose.bounds.width * lerp(0.05f, 0.35f, peekProgress)
                            translationY = pose.bounds.top + (pose.bounds.height - scaledDiscH) * 0.5f
                            scaleX = discScale
                            scaleY = discScale
                        },
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val pose = dock.currentPose()
                        if (pose == null || size.width <= 0f || size.height <= 0f) {
                            alpha = 0f
                            return@graphicsLayer
                        }
                        alpha = 1f
                        val sx = (pose.bounds.width / size.width).coerceAtLeast(0.01f)
                        val sy = (pose.bounds.height / size.height).coerceAtLeast(0.01f)
                        // Keep uniform aspect-ratio scaling (no squishing/compression on drag).
                        val uniformScale = if (dock.fullBleedTarget) maxOf(sx, sy) else minOf(sx, sy)
                        val scaledW = size.width * uniformScale
                        val scaledH = size.height * uniformScale
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = pose.bounds.left + (pose.bounds.width - scaledW) * 0.5f
                        translationY = pose.bounds.top + (pose.bounds.height - scaledH) * 0.5f
                        scaleX = uniformScale
                        scaleY = uniformScale
                        shape = if (isClover && cloverMorph != null) {
                            CloverMorphShape(cloverMorph, pose.fraction)
                        } else {
                            val unscaledRadiusPx = dock.cornerRadiusPx(pose) / uniformScale.coerceAtLeast(0.01f)
                            val radiusDp = with(density) { unscaledRadiusPx.toDp() }
                            val bucket = radiusDp.value.roundToInt().coerceAtLeast(0)
                            cachedShapes.getOrPut(bucket) { RoundedCornerShape(bucket.dp) }
                        }
                        clip = true
                    }
                    .artworkBottomFade {
                        val pose = dock.currentPose()
                        if (pose != null && dock.fullBleedTarget) {
                            HERO_FADE_FRACTION * pose.fraction
                        } else {
                            0f
                        }
                    }
                    .background(Color.Transparent),
            ) {
                when {
                    embeddedArtwork != null -> {
                        Image(
                            bitmap = embeddedArtwork,
                            contentDescription = null,
                            contentScale = contentScale,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    !artworkUrl.isNullOrBlank() -> {
                        AsyncImage(
                            model = artworkRequest,
                            contentDescription = null,
                            contentScale = contentScale,
                            onSuccess = { loadFailed = false },
                            onError = { loadFailed = true },
                            error = painterResource(R.drawable.music_note),
                            fallback = painterResource(R.drawable.music_note),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        Image(
                            painter = painterResource(R.drawable.music_note),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (isVinyl) {
                    VinylCoverStyle.Decoration(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val fraction = dock.currentPose()?.fraction ?: 0f
                                alpha = dockSmoothstep(0.15f, 0.85f, fraction)
                            },
                        accentColor = vinylAccentColor,
                    )
                    VinylCoverStyle.OverlayDecoration(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val fraction = dock.currentPose()?.fraction ?: 0f
                                alpha = dockSmoothstep(0.45f, 0.95f, fraction)
                            },
                        accentColor = vinylAccentColor,
                        showTonearm = vinylTonearm,
                        isPlaying = isPlaying,
                    )
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val width = constraints.maxWidth.takeUnless { it == Constraints.Infinity }
            ?: constraints.minWidth
        val height = constraints.maxHeight.takeUnless { it == Constraints.Infinity }
            ?: constraints.minHeight
        val baseSize = minOf(width, height).coerceIn(1, 768)
        val placeables = measurables.map { it.measure(Constraints.fixed(baseSize, baseSize)) }
        layout(width, height) {
            placeables.forEach { it.place(0, 0) }
        }
    }
}
