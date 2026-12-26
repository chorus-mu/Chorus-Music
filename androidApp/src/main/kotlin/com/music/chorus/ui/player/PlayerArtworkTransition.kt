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
import pushkar.chorus.music.utils.rememberEmbeddedAudioArtwork
import kotlin.math.roundToInt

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

    var fullBleedTarget by mutableStateOf(false)
        private set

    fun updateFullBleedTarget(fullBleed: Boolean) {
        fullBleedTarget = fullBleed
    }

    fun reportMiniArt(coordinates: LayoutCoordinates, circular: Boolean) {
        if (miniCoordinates !== coordinates) miniCoordinates = coordinates
        miniBounds = coordinates.unclippedBoundsInRoot()
        if (miniIsCircular != circular) miniIsCircular = circular
    }

    fun releaseMiniArt(coordinates: LayoutCoordinates) {
        if (miniCoordinates === coordinates) miniCoordinates = null
    }

    fun reportPlayerArt(
        coordinates: LayoutCoordinates,
        fullBleed: Boolean,
        cornerRadiusPx: Float,
    ) {
        if (fullBleed) {
            if (fullBleedCoordinates !== coordinates) fullBleedCoordinates = coordinates
        } else {
            if (cardCoordinates !== coordinates) cardCoordinates = coordinates
            if (cardCornerRadiusPx != cornerRadiusPx) cardCornerRadiusPx = cornerRadiusPx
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

        val mini = miniCoordinates
            ?.takeIf { it.isAttached }
            ?.unclippedBoundsInRoot()
            ?: miniBounds
            ?: return null
        val player = (if (fullBleedTarget) fullBleedCoordinates else cardCoordinates)
            ?.takeIf { it.isAttached }
            ?.unclippedBoundsInRoot()
            ?: return null

        val offset = sheetOffsetPx()
        val sheetTravel = (mini.top - player.top).coerceAtLeast(1f)
        val ride = ((mini.top + offset - player.top) / sheetTravel).coerceIn(0f, 1f)
        val unridden = offset * (1f - ride)
        val target = player.translate(0f, -unridden)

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
        val mini = miniCoordinates?.takeIf { it.isAttached }?.unclippedBoundsInRoot() ?: miniBounds ?: return 0f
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
            .size(1200)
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
    val isClover = artworkStyle == PlayerArtworkStyle.CLOVER && !dock.fullBleedTarget && !isVideo
    val vinylAccentColor = rememberVinylAccentColor(
        artworkUri = artworkUrl,
        enabled = isVinyl,
        fallback = MaterialTheme.colorScheme.primary,
    )
    val cloverMorph = remember {
        Morph(
            start = MaterialShapes.Square,
            end = MaterialShapes.Clover8Leaf,
        )
    }

    val cachedShapes = remember { HashMap<Int, RoundedCornerShape>(64) }

    Layout(
        content = {
            Box(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val pose = dock.currentPose()
                            if (pose != null) {
                                shape = if (isClover) {
                                    CloverMorphShape(cloverMorph, pose.fraction)
                                } else {
                                    val radiusDp = with(density) { dock.cornerRadiusPx(pose).toDp() }
                                    val bucket = (radiusDp.value * 2f).roundToInt().coerceAtLeast(0)
                                    cachedShapes.getOrPut(bucket) { RoundedCornerShape((bucket * 0.5f).dp) }
                                }
                                clip = true
                            }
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
                    }
                }
            }
        },
        modifier = Modifier.fillMaxSize(),
    ) { measurables, constraints ->
        val pose = dock.currentPose()
        val width = constraints.maxWidth.takeUnless { it == Constraints.Infinity }
            ?: constraints.minWidth
        val height = constraints.maxHeight.takeUnless { it == Constraints.Infinity }
            ?: constraints.minHeight
        if (pose == null) {
            layout(width, height) {}
        } else {
            val bounds = pose.bounds
            val childWidth = bounds.width.roundToInt().coerceAtLeast(1)
            val childHeight = bounds.height.roundToInt().coerceAtLeast(1)
            val placeable = measurables.single().measure(
                Constraints.fixed(childWidth, childHeight),
            )
            layout(width, height) {
                placeable.place(
                    IntOffset(bounds.left.roundToInt(), bounds.top.roundToInt()),
                )
            }
        }
    }
}
