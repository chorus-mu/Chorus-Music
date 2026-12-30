package pushkar.chorus.music.ui.player

import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.isNothingTheme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.compose.ui.unit.sp
import android.util.Size
import androidx.activity.compose.BackHandler
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.crossfade
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.PlayerHorizontalPadding
import android.graphics.Bitmap
import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.PlayerArtworkStyleKey
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.RotatingThumbnailKey
import pushkar.chorus.music.constants.SwipeThumbnailKey
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey
import pushkar.chorus.music.constants.ThumbnailCornerRadius
import pushkar.chorus.music.ui.component.CastButton
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.motionart.BoiduMotionArtProvider
import pushkar.chorus.music.motionart.MotionArt
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.ui.utils.RenderQualityController
import pushkar.chorus.music.ui.utils.RenderQualityTier
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.utils.OfflineArtworkPlaceholder
import pushkar.chorus.music.utils.isLocalMediaId
import pushkar.chorus.music.utils.rememberEmbeddedAudioArtwork
import pushkar.chorus.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import pushkar.chorus.music.applemotionart.AppleMusicMotionArtProvider
import java.util.Locale

@Immutable
data class ThumbnailDimensions(
    val itemWidth: Dp,
    val containerSize: Dp,
    val thumbnailSize: Dp,
    val cornerRadius: Dp
)

@Immutable
data class MediaItemsData(
    val items: List<MediaItem>,
    val currentIndex: Int
)

@Stable
private fun calculateThumbnailDimensions(
    containerWidth: Dp,
    containerHeight: Dp = containerWidth,
    horizontalPadding: Dp = PlayerHorizontalPadding,
    cornerRadius: Dp = ThumbnailCornerRadius,
    isLandscape: Boolean = false
): ThumbnailDimensions {

    val effectiveSize = if (isLandscape) {
        minOf(containerWidth, containerHeight) - (horizontalPadding * 2)
    } else {
        minOf(containerWidth - (horizontalPadding * 2), containerHeight)
    }
    return ThumbnailDimensions(
        itemWidth = containerWidth,
        containerSize = containerWidth,
        thumbnailSize = effectiveSize,
        cornerRadius = cornerRadius
    )
}

@Stable
private fun getMediaItems(
    player: Player,
    swipeThumbnail: Boolean
): MediaItemsData {
    val timeline = player.currentTimeline
    val currentIndex = player.currentMediaItemIndex
    val shuffleModeEnabled = player.shuffleModeEnabled

    val currentMediaItem = try {
        player.currentMediaItem
    } catch (e: Exception) {
        null
    }

    val previousMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val previousIndex = timeline.getPreviousWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (previousIndex != C.INDEX_UNSET) {
            try {
                player.getMediaItemAt(previousIndex)
            } catch (e: Exception) {
                null
            }
        } else null
    } else null

    val nextMediaItem = if (swipeThumbnail && !timeline.isEmpty) {
        val nextIndex = timeline.getNextWindowIndex(
            currentIndex,
            Player.REPEAT_MODE_OFF,
            shuffleModeEnabled
        )
        if (nextIndex != C.INDEX_UNSET) {
            try {
                player.getMediaItemAt(nextIndex)
            } catch (e: Exception) {
                null
            }
        } else null
    } else null

    val items = listOfNotNull(previousMediaItem, currentMediaItem, nextMediaItem)
    val currentMediaIndex = items.indexOf(currentMediaItem)

    return MediaItemsData(items, currentMediaIndex)
}

@Stable
@Composable
private fun getTextColor(playerBackground: PlayerBackgroundStyle): Color {
    return when (playerBackground) {
        PlayerBackgroundStyle.DEFAULT -> MaterialTheme.colorScheme.onBackground
        PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED,
        PlayerBackgroundStyle.LIVE_MESH,
        PlayerBackgroundStyle.STATIC, PlayerBackgroundStyle.CUSTOM_GRADIENT -> Color.White
    }
}

object MotionArtPlaybackCache {
    private const val defaultMaxSize = 256
    private val map = LinkedHashMap<String, MotionArt>(defaultMaxSize, 0.75f, true)
    @Volatile
    private var maxSize = defaultMaxSize

    @Synchronized
    fun get(mediaId: String): MotionArt? {
        if (maxSize <= 0) return null
        return map[mediaId]
    }

    @Synchronized
    fun put(mediaId: String, artwork: MotionArt) {
        val limit = maxSize
        if (limit <= 0) return
        if (mediaId.isBlank()) return
        // Always overwrite cleanly so updated provider/canvas URLs replace stale entries immediately.
        map.remove(mediaId)
        map[mediaId] = artwork
        while (map.size > limit) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                val _ = it.next()
                it.remove()
            }
        }
    }

    @Synchronized
    fun clear() {
        map.clear()
    }

    @Synchronized
    fun setMaxSize(value: Int) {
        maxSize = value.coerceAtLeast(0)
        if (maxSize == 0) {
            map.clear()
            return
        }
        while (map.size > maxSize) {
            val it = map.entries.iterator()
            if (it.hasNext()) {
                val _ = it.next()
                it.remove()
            } else {
                break
            }
        }
    }
}

@Composable
fun rememberTrackMotionArt(
    mediaId: String?,
    songTitle: String?,
    artistName: String?,
    albumName: String?,
    canvasSource: MotionArtSource,
    enabled: Boolean,
    albumArtistName: String? = null,
): MotionArt? {
    val cacheKey = remember(mediaId, canvasSource) {
        if (!mediaId.isNullOrBlank()) "$mediaId:${canvasSource.name}" else null
    }
    var artwork by remember(cacheKey, enabled) {
        mutableStateOf(if (enabled && cacheKey != null) MotionArtPlaybackCache.get(cacheKey) else null)
    }
    val storefront = remember { MotionArtResolver.defaultStorefront() }

    LaunchedEffect(cacheKey, songTitle, artistName, albumName, albumArtistName, enabled) {
        if (!enabled || cacheKey == null) {
            artwork = null
            return@LaunchedEffect
        }
        val cached = MotionArtPlaybackCache.get(cacheKey)
        if (cached != null) {
            if (artwork != cached) {
                artwork = cached
            }
            return@LaunchedEffect
        }
        artwork = null
        val resolved = MotionArtResolver.resolveTrackCanvas(
            mediaId = mediaId,
            songTitle = songTitle,
            artistName = artistName,
            albumName = albumName,
            albumArtistName = albumArtistName,
            canvasSource = canvasSource,
            storefront = storefront,
        )
        artwork = resolved
    }
    return artwork
}

@Composable
fun Thumbnail(
    sliderPositionProvider: () -> Long?,
    modifier: Modifier = Modifier,
    isPlayerExpanded: () -> Boolean = { true },
    isLandscape: Boolean = false,
    trailingHeaderContent: (@Composable () -> Unit)? = null,
    onFrameSampled: ((Bitmap) -> Unit)? = null,
    enableMusicVideoSurface: Boolean = false,
    onToggleVideoFullscreen: (() -> Unit)? = null,
    onOpenVideoQuality: (() -> Unit)? = null,
    artScale: Float = 1f,
    horizontalPadding: Dp = PlayerHorizontalPadding,
    suppressCanvas: Boolean = false,
    canvasArtworkOverride: MotionArt? = null,
    swipeEnabled: Boolean = true,
    collapseCornerRadiusDp: (() -> Float)? = null,
    artworkMorphEnabled: Boolean = false,
    crossfadeMillis: Int = 450,
    artworkMetadataOverride: pushkar.chorus.music.models.MediaMetadata? = null,
    onMorphActiveChange: (Boolean) -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current

    val liveMediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val mediaMetadata = artworkMetadataOverride ?: liveMediaMetadata
    val error by playerConnection.error.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val showPlaybackError = error != null && !isPlaying
    val queueTitle by playerConnection.queueTitle.collectAsState()
    val canSkipPrevious by playerConnection.canSkipPrevious.collectAsState()
    val canSkipNext by playerConnection.canSkipNext.collectAsState()

    val swipeThumbnail = true
    val playerBackground by rememberEnumPreference(
        key = PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GRADIENT
    )
    val thumbnailCornerRadius = pushkar.chorus.music.constants.PlayerCardCornerRadius.value

    val textBackgroundColor = getTextColor(playerBackground)

    val thumbnailLazyGridState = rememberLazyGridState()

    val mediaItemsData by remember(
        playerConnection.player.currentMediaItemIndex,
        playerConnection.player.shuffleModeEnabled,
        swipeThumbnail,
        mediaMetadata
    ) {
        derivedStateOf {
            getMediaItems(playerConnection.player, swipeThumbnail)
        }
    }

    val mediaItems = mediaItemsData.items
    val currentMediaIndex = mediaItemsData.currentIndex

    val thumbnailSnapLayoutInfoProvider = remember(thumbnailLazyGridState) {
        ThumbnailSnapLayoutInfoProvider(
            lazyGridState = thumbnailLazyGridState,
            positionInLayout = { layoutSize, itemSize ->
                (layoutSize / 2f - itemSize / 2f)
            },
            velocityThreshold = 500f
        )
    }

    val currentItem by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemIndex } }
    val itemScrollOffset by remember { derivedStateOf { thumbnailLazyGridState.firstVisibleItemScrollOffset } }

    // Distinguishes programmatic song-finish scroll resyncs from real user drags so the
    // swipe detector and artwork morph never mistake auto-advance for a manual swipe.
    var isSyncingPosition by remember { mutableStateOf(false) }

    LaunchedEffect(itemScrollOffset) {
        if (!thumbnailLazyGridState.isScrollInProgress || isSyncingPosition || !swipeThumbnail || itemScrollOffset != 0 || currentMediaIndex < 0) return@LaunchedEffect

        if (currentItem > currentMediaIndex && canSkipNext) {
            playerConnection.player.seekToNext()
        } else if (currentItem < currentMediaIndex && canSkipPrevious) {
            playerConnection.player.seekToPreviousMediaItem()
        }
    }

    LaunchedEffect(mediaMetadata, canSkipPrevious, canSkipNext, artworkMorphEnabled) {
        val index = maxOf(0, currentMediaIndex)
        if (index >= 0 && index < mediaItems.size) {
            isSyncingPosition = true
            try {
                if (artworkMorphEnabled) {
                    // When morphing is on, snap silently behind the melt instead of sliding the card.
                    thumbnailLazyGridState.scrollToItem(index)
                } else {
                    thumbnailLazyGridState.animateScrollToItem(index)
                }
            } catch (e: Exception) {
                thumbnailLazyGridState.scrollToItem(index)
            } finally {
                isSyncingPosition = false
            }
        }
    }

    LaunchedEffect(mediaItems, currentMediaIndex) {
        val prioritized = buildList {
            mediaItems.getOrNull(currentMediaIndex)?.let(::add)
            mediaItems.getOrNull(currentMediaIndex + 1)?.let(::add)
            mediaItems.getOrNull(currentMediaIndex - 1)?.let(::add)
            mediaItems.getOrNull(currentMediaIndex + 2)?.let(::add)
            mediaItems.forEachIndexed { idx, item ->
                if (idx != currentMediaIndex && idx != currentMediaIndex + 1 && idx != currentMediaIndex - 1 && idx != currentMediaIndex + 2) {
                    add(item)
                }
            }
        }
        prioritized.take(12).forEach { item ->
            val artworkUri = item.mediaMetadata.artworkUri?.toString()?.resize(720, 720) ?: return@forEach
            val request = ImageRequest.Builder(context)
                .data(artworkUri)
                .size(720)
                .memoryCacheKeyExtra("chorus_player_art_px", "720")
                .crossfade(false)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            SingletonImageLoader.get(context).enqueue(request)
        }
    }

    Box(
        modifier = modifier
    ) {

        AnimatedVisibility(
            visible = showPlaybackError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .padding(32.dp)
                .align(Alignment.Center),
        ) {
            error?.let { playbackError ->
                PlaybackError(
                    error = playbackError,
                    retry = playerConnection.player::prepare,
                )
            }
        }

        AnimatedVisibility(
            visible = !showPlaybackError,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = if (isLandscape) Arrangement.Center else Arrangement.Top
            ) {

                BoxWithConstraints(
                    contentAlignment = Alignment.Center,
                    modifier = (if (isLandscape) {
                        Modifier.weight(1f, false)
                    } else {
                        Modifier.fillMaxSize()
                    }).graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
                ) {

                    val dimensions = remember(maxWidth, maxHeight, isLandscape, thumbnailCornerRadius, horizontalPadding) {
                        calculateThumbnailDimensions(
                            containerWidth = maxWidth,
                            containerHeight = maxHeight,
                            horizontalPadding = horizontalPadding,
                            cornerRadius = thumbnailCornerRadius.dp,
                            isLandscape = isLandscape
                        )
                    }

                    val isScrollEnabled by remember(swipeThumbnail, swipeEnabled, artworkMorphEnabled) {
                        derivedStateOf { swipeEnabled && swipeThumbnail && !artworkMorphEnabled && isPlayerExpanded() }
                    }

                    val renderTier by RenderQualityController.tier.collectAsState()
                    val isNothingTheme = MaterialTheme.isNothingTheme
                    val (rawArtworkStyle) = rememberEnumPreference(PlayerArtworkStyleKey, defaultValue = PlayerArtworkStyle.CARD)
                    val activeArtworkStyle = if (
                        isNothingTheme &&
                        rawArtworkStyle != PlayerArtworkStyle.CARD &&
                        rawArtworkStyle != PlayerArtworkStyle.FULL_BLEED
                    ) {
                        PlayerArtworkStyle.CARD
                    } else {
                        rawArtworkStyle
                    }
                    val activeCoverStyle = activeArtworkStyle.coverStyle()
                    val resolvedMorphMillis = crossfadeMillis.coerceIn(450, 8_000)
                    val hasMusicVideo by MusicVideoEngine.hasVideo.collectAsState()
                    val isMusicVideoPlaying = enableMusicVideoSurface && hasMusicVideo
                    val isMorphSupportedStyle = activeArtworkStyle == PlayerArtworkStyle.CARD ||
                        activeArtworkStyle == PlayerArtworkStyle.FULL_BLEED
                    val morphEnabledHere = artworkMorphEnabled &&
                        isMorphSupportedStyle &&
                        !isMusicVideoPlaying &&
                        renderTier != RenderQualityTier.THERMAL_SAFE
                    var isCurrentCardCanvasReady by remember(mediaMetadata?.id) { mutableStateOf(false) }
                    val morphOverlayAlpha by animateFloatAsState(
                        targetValue = if (isCurrentCardCanvasReady && !suppressCanvas) 0f else 1f,
                        animationSpec = tween(
                            durationMillis = if (ChorusMotion.isThermalSafe) 120 else 220,
                            easing = ChorusMotion.EaseGlide,
                        ),
                        label = "morphOverlayAlpha",
                    )
                    val activeArtworkUrl = mediaMetadata?.thumbnailUrl?.resize(720, 720)
                    val activeMediaId = mediaMetadata?.id
                    val preloadUrls = remember(mediaItems, currentMediaIndex) {
                        buildList {
                            mediaItems.getOrNull(currentMediaIndex - 1)?.mediaMetadata?.artworkUri?.toString()?.resize(1200, 1200)?.let(::add)
                            mediaItems.getOrNull(currentMediaIndex + 1)?.mediaMetadata?.artworkUri?.toString()?.resize(1200, 1200)?.let(::add)
                        }.distinct()
                    }

                    LazyHorizontalGrid(
                        state = thumbnailLazyGridState,
                        rows = GridCells.Fixed(1),
                        flingBehavior = rememberSnapFlingBehavior(thumbnailSnapLayoutInfoProvider),
                        userScrollEnabled = isScrollEnabled,
                        modifier = if (isLandscape) {
                            Modifier.size(dimensions.thumbnailSize + (horizontalPadding * 2))
                        } else {
                            Modifier.fillMaxSize()
                        }
                    ) {
                        items(
                            items = mediaItems,
                            key = { item ->
                                item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                            }
                        ) { item ->
                            ThumbnailItem(
                                item = item,
                                dimensions = dimensions,
                                textBackgroundColor = textBackgroundColor,
                                playerConnection = playerConnection,
                                lazyGridState = thumbnailLazyGridState,
                                isLandscape = isLandscape,
                                currentMediaId = mediaMetadata?.id,
                                currentMediaThumbnail = mediaMetadata?.thumbnailUrl,
                                playerBackground = playerBackground,
                                onFrameSampled = onFrameSampled,
                                enableMusicVideoSurface = enableMusicVideoSurface,
                                onToggleVideoFullscreen = onToggleVideoFullscreen,
                                onOpenVideoQuality = onOpenVideoQuality,
                                horizontalPadding = horizontalPadding,
                                suppressCanvas = suppressCanvas,
                                canvasArtworkOverride = canvasArtworkOverride,
                                collapseCornerRadiusDp = collapseCornerRadiusDp,
                                artworkMorphEnabled = false,
                                crossfadeMillis = resolvedMorphMillis,
                                onCanvasReadyChanged = { ready ->
                                    if (item.mediaId == mediaMetadata?.id) {
                                        isCurrentCardCanvasReady = ready
                                    }
                                },
                            )
                        }
                    }

                    if (morphEnabledHere) {
                        val morphShapeCache = remember { HashMap<Int, RoundedCornerShape>() }
                        val morphCardSize = if (isNothingTheme) {
                            (dimensions.thumbnailSize - 12.dp).coerceAtLeast(120.dp)
                        } else {
                            dimensions.thumbnailSize
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(morphCardSize)
                                .graphicsLayer {
                                    alpha = morphOverlayAlpha
                                    if (collapseCornerRadiusDp != null && (activeArtworkStyle == PlayerArtworkStyle.CARD || activeArtworkStyle == PlayerArtworkStyle.VINYL_SLEEVE)) {
                                        val r = collapseCornerRadiusDp().coerceAtLeast(0f)
                                        val bucket = (r * 2f).roundToInt() / 2f
                                        shape = morphShapeCache.getOrPut((bucket * 10f).roundToInt()) { RoundedCornerShape(bucket.dp) }
                                        clip = true
                                    }
                                }
                                .then(
                                    if (collapseCornerRadiusDp != null && (activeArtworkStyle == PlayerArtworkStyle.CARD || activeArtworkStyle == PlayerArtworkStyle.VINYL_SLEEVE)) {
                                        Modifier
                                    } else {
                                        Modifier.clip(activeCoverStyle.shape(dimensions.cornerRadius))
                                    }
                                ),
                        ) {
                            ArtworkMorphHost(
                                contentKey = activeMediaId,
                                artworkUrl = activeArtworkUrl,
                                enabled = morphEnabledHere,
                                tier = renderTier,
                                crossfadeMillis = resolvedMorphMillis,
                                preloadUrls = preloadUrls,
                                isUserDragging = { thumbnailLazyGridState.isScrollInProgress && !isSyncingPosition },
                                aberration = if (isNothingTheme) 0f else 0.35f,
                                onMorphActiveChange = onMorphActiveChange,
                                modifier = Modifier.fillMaxSize().clipToBounds(),
                            )
                        }
                    }

                    // Keep corner brackets fixed in place while album art swipes or shrinks underneath.
                    if (MaterialTheme.isNothingTheme) {
                        val fixedFrameSize = if (isLandscape) dimensions.thumbnailSize else dimensions.thumbnailSize
                        NothingArtworkFrame(
                            showInnerBorder = false,
                            outset = 6.dp,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .size(fixedFrameSize),
                        ) {
                            Spacer(Modifier.fillMaxSize())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ThumbnailHeader(
    queueTitle: String?,
    albumTitle: String?,
    textColor: Color,
    modifier: Modifier = Modifier,
    trailingHeaderContent: (@Composable () -> Unit)? = null
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 48.dp)
        ) {
            Text(
                text = stringResource(R.string.now_playing),
                style = MaterialTheme.typography.titleMedium,
                color = textColor
            )
            val playingFrom = albumTitle ?: queueTitle
            androidx.compose.animation.AnimatedContent(
                targetState = playingFrom,
                transitionSpec = { androidx.compose.animation.fadeIn() togetherWith androidx.compose.animation.fadeOut() },
                label = "NowPlayingAnimation"
            ) { text ->
                if (!text.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = text,
                        style = MaterialTheme.typography.titleMedium,
                        color = textColor.copy(alpha = 0.8f),
                        maxLines = 1,
                        modifier = Modifier.basicMarquee()
                    )
                }
            }
        }

        if (trailingHeaderContent != null) {
            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                trailingHeaderContent()
            }
        }
    }
}

@Composable
private fun ThumbnailItem(
    item: MediaItem,
    dimensions: ThumbnailDimensions,
    textBackgroundColor: Color,
    playerConnection: pushkar.chorus.music.playback.PlayerConnection,
    lazyGridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    isLandscape: Boolean = false,
    currentMediaId: String? = null,
    currentMediaThumbnail: String? = null,
    playerBackground: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT,
    modifier: Modifier = Modifier,
    onFrameSampled: ((Bitmap) -> Unit)? = null,
    enableMusicVideoSurface: Boolean = false,
    onToggleVideoFullscreen: (() -> Unit)? = null,
    onOpenVideoQuality: (() -> Unit)? = null,
    artScale: Float = 1f,
    horizontalPadding: Dp = PlayerHorizontalPadding,
    suppressCanvas: Boolean = false,
    canvasArtworkOverride: MotionArt? = null,
    swipeEnabled: Boolean = true,
    collapseCornerRadiusDp: (() -> Float)? = null,
    artworkMorphEnabled: Boolean = false,
    crossfadeMillis: Int = 450,
    onCanvasReadyChanged: (Boolean) -> Unit = {},
) {
    val (rawArtworkStyle) = rememberEnumPreference(PlayerArtworkStyleKey, defaultValue = PlayerArtworkStyle.CARD)
    val isNothingTheme = pushkar.chorus.music.ui.theme.LocalNothingTokens.current.let { MaterialTheme.isNothingTheme }
    val artworkStyle = if (
        isNothingTheme &&
        rawArtworkStyle != PlayerArtworkStyle.CARD &&
        rawArtworkStyle != PlayerArtworkStyle.FULL_BLEED
    ) {
        PlayerArtworkStyle.CARD
    } else {
        rawArtworkStyle
    }
    val coverStyle = artworkStyle.coverStyle()
    val vinylTonearm by rememberPreference(VinylTonearmKey, defaultValue = true)
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val isCurrentItem = item.mediaId == currentMediaId
    val artworkDock = LocalPlayerArtworkDock.current
    val rotation = rememberCoverRotation(coverStyle, isPlaying && isCurrentItem)
    val artworkUriToUse = if (item.mediaId == currentMediaId && !currentMediaThumbnail.isNullOrBlank()) {
        currentMediaThumbnail
    } else {
        item.mediaMetadata.artworkUri?.toString()
    }
    val vinylAccentColor = rememberVinylAccentColor(
        artworkUri = artworkUriToUse,
        enabled = artworkStyle == PlayerArtworkStyle.VINYL || artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE,
        fallback = MaterialTheme.colorScheme.primary
    )

    val canvasThumbnailAnimation by rememberPreference(MotionArtEnabledKey, defaultValue = false)
    val dataSaverEnabled by rememberPreference(pushkar.chorus.music.constants.DataSaverEnabledKey, defaultValue = false)
    val (canvasSource) = rememberEnumPreference(MotionArtSourceKey, defaultValue = MotionArtSource.AUTO)

    Box(
        modifier = modifier
            .then(
                if (isLandscape) {
                    Modifier.size(dimensions.thumbnailSize + (horizontalPadding * 2))
                } else {
                    Modifier
                        .width(dimensions.itemWidth)
                        .aspectRatio(1f)
                }
            )
            .padding(horizontal = horizontalPadding)
            .graphicsLayer {
                val layoutInfo = lazyGridState.layoutInfo
                val itemKey = item.mediaId.ifEmpty { "unknown_${item.hashCode()}" }
                val visibleItem = layoutInfo.visibleItemsInfo.find { it.key == itemKey }
                if (visibleItem != null) {
                    val center = layoutInfo.viewportEndOffset / 2f
                    val itemCenter = visibleItem.offset.x + (visibleItem.size.width / 2f)
                    val t = if (visibleItem.size.width > 0) {
                        ((itemCenter - center) / visibleItem.size.width.toFloat()).coerceIn(-1.4f, 1.4f)
                    } else 0f

                    // 3D Carousel Morph: Parabolic gravity arc & 3D tilt
                    translationY = 28.dp.toPx() * t * t
                    rotationZ = 7f * t

                    val targetScale = (1f - 0.06f * kotlin.math.abs(t)).coerceIn(0.85f, 1f)
                    scaleX = targetScale
                    scaleY = targetScale
                    alpha = androidx.compose.ui.util.lerp(1f, 0.4f, kotlin.math.abs(t).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val shownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
        val videoAspect by MusicVideoEngine.aspect.collectAsState()
        val videoActive = enableMusicVideoSurface && item.mediaId == currentMediaId && !item.mediaId.isLocalMediaId()
        val videoRendered = videoActive && shownVideoId == item.mediaId
        val videoAlpha by animateFloatAsState(
            targetValue = if (videoRendered) 1f else 0f,
            animationSpec = tween(
                durationMillis = if (ChorusMotion.isThermalSafe) 160 else 320,
                easing = ChorusMotion.EaseGlide,
            ),
            label = "videoSurfaceFade"
        )
        val animatedAspect by animateFloatAsState(
            // Only morph to video aspect ratio when a video frame is actually rendered,
            // so normal song cards always stay 1:1 square.
            targetValue = if (videoRendered) videoAspect.coerceIn(1f, 2.4f) else 1f,
            animationSpec = tween(
                durationMillis = if (ChorusMotion.isThermalSafe) 180 else 380,
                easing = ChorusMotion.EaseGlide,
            ),
            label = "videoAspectMorph"
        )

        val isVinylSleeve = artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE && !videoActive
        val sleeveSize = if (isVinylSleeve) dimensions.thumbnailSize * 0.78f else dimensions.thumbnailSize
        val discOffsetX by animateDpAsState(
            targetValue = if (isVinylSleeve) {
                sleeveSize * if (isPlaying && isCurrentItem) 0.23f else 0.14f
            } else 0.dp,
            animationSpec = ChorusMotion.SheetSpring,
            label = "vinylSleeveDiscOffset"
        )
        val sleeveOffsetX by animateDpAsState(
            targetValue = if (isVinylSleeve) {
                -sleeveSize * if (isPlaying && isCurrentItem) 0.09f else 0.05f
            } else 0.dp,
            animationSpec = ChorusMotion.SheetSpring,
            label = "vinylSleeveOffset"
        )

        if (isVinylSleeve) {
            PeekingVinylDisc(
                rotation = rotation.value,
                accentColor = vinylAccentColor,
                modifier = Modifier
                    .offset(x = discOffsetX)
                    .size(sleeveSize * 0.88f)
            )
        }

        val isNothing = MaterialTheme.isNothingTheme
        val nothingFrameOutset = 6.dp
        val effectiveSleeveSize = if (isNothing) {
            (sleeveSize - nothingFrameOutset * 2).coerceAtLeast(120.dp)
        } else {
            sleeveSize
        }

        val shapeSpins = artworkStyle != PlayerArtworkStyle.VINYL_SLEEVE
        val dockCornerRadius = when (artworkStyle) {
            PlayerArtworkStyle.VINYL -> effectiveSleeveSize / 2f
            PlayerArtworkStyle.CLOVER -> effectiveSleeveSize * 0.22f
            else -> dimensions.cornerRadius
        }
        val activeCardCornerRadius = if (videoActive) 10.dp else dockCornerRadius
        val cachedCollapseShapes = remember { HashMap<Int, RoundedCornerShape>(64) }
        val cardContent: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .width(effectiveSleeveSize)
                    .aspectRatio(animatedAspect)
                    .then(
                        if (isCurrentItem) {
                            Modifier.playerArtworkDockTarget(
                                dock = artworkDock,
                                cornerRadius = activeCardCornerRadius,
                            )
                        } else {
                            Modifier
                        }
                    )
                    .graphicsLayer {
                        rotationZ = if (videoActive || !shapeSpins || !coverStyle.spins) 0f else rotation.value
                        val dynamicDp = collapseCornerRadiusDp?.invoke()
                        if (dynamicDp != null && (videoActive || artworkStyle == PlayerArtworkStyle.CARD || artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE)) {
                            val bucket = dynamicDp.roundToInt().coerceAtLeast(0)
                            shape = cachedCollapseShapes.getOrPut(bucket) { RoundedCornerShape(bucket.dp) }
                            clip = true
                        }
                    }
                    .then(
                        if (collapseCornerRadiusDp != null && (videoActive || artworkStyle == PlayerArtworkStyle.CARD || artworkStyle == PlayerArtworkStyle.VINYL_SLEEVE)) {
                            Modifier
                        } else {
                            Modifier.clip(if (videoActive) RoundedCornerShape(10.dp) else coverStyle.shape(dimensions.cornerRadius))
                        }
                    )
                .then(
                    if (isVinylSleeve) {
                        Modifier.border(
                            width = 0.75.dp,
                            color = vinylAccentColor.copy(alpha = 0.28f),
                            shape = coverStyle.shape(dimensions.cornerRadius),
                        )
                    } else Modifier
                )
                .graphicsLayer {
                    rotationZ = if (videoActive || coverStyle.artSpinsWithShape || !shapeSpins || !coverStyle.spins) 0f else -rotation.value
                }
        ) {
            val canvasEligible = !suppressCanvas &&
                !dataSaverEnabled &&
                canvasThumbnailAnimation &&
                item.mediaId == currentMediaId &&
                (artworkStyle == PlayerArtworkStyle.CARD || artworkStyle == PlayerArtworkStyle.FULL_BLEED) &&
                !videoActive
            val cardCanvasArtwork = if (canvasEligible) {
                val resolvedOverride = canvasArtworkOverride
                    ?.takeIf { !it.preferredAnimationUrl.isNullOrBlank() }
                val albumArtist = item.metadata?.album?.id?.let {
                    pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedAlbumPage(it)
                        ?.album?.artists?.firstOrNull()?.name
                }
                val resolvedArtist = item.metadata?.artists
                    ?.joinToString(", ") { it.name }
                    ?.takeIf { it.isNotBlank() }
                    ?: item.mediaMetadata.artist?.toString()
                resolvedOverride ?: rememberTrackMotionArt(
                    mediaId = item.mediaId,
                    songTitle = (item.metadata?.title ?: item.mediaMetadata.title)?.toString(),
                    artistName = resolvedArtist,
                    albumName = (item.metadata?.album?.title ?: item.mediaMetadata.albumTitle)?.toString(),
                    canvasSource = canvasSource,
                    enabled = true,
                    albumArtistName = albumArtist,
                )
            } else {
                null
            }
            var isCardCanvasReady by remember(item.mediaId, cardCanvasArtwork?.animated, cardCanvasArtwork?.videoUrl) {
                mutableStateOf(false)
            }
            val cardStaticArtAlpha by animateFloatAsState(
                targetValue = if (cardCanvasArtwork != null && isCardCanvasReady) 0f else 1f,
                animationSpec = tween(
                    durationMillis = if (ChorusMotion.isThermalSafe) 120 else 220,
                    easing = ChorusMotion.EaseGlide,
                ),
                label = "cardStaticArtAlpha",
            )

            if (videoAlpha < 0.99f) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = (1f - videoAlpha) * cardStaticArtAlpha }
                ) {
                    ThumbnailImage(
                        artworkUri = artworkUriToUse?.resize(720, 720),
                        rawArtworkUri = artworkUriToUse,
                        cropArtwork = true,
                        crossfadeMillis = crossfadeMillis,
                        fallbackLocalAudioUri = if (item.mediaId.startsWith("content://")) item.mediaId else null,
                    )

                    coverStyle.Decoration(Modifier.fillMaxSize(), accentColor = vinylAccentColor)
                }
            }

            if (videoActive) {
                MusicVideoSurface(
                    videoId = item.mediaId,
                    priority = 1,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = videoAlpha },
                    onFrameSampled = onFrameSampled,
                )
                if (videoAlpha > 0.02f) {
                    VideoCornerControls(
                        fullscreen = false,
                        onToggleFullscreen = { onToggleVideoFullscreen?.invoke() },
                        onOpenQuality = { onOpenVideoQuality?.invoke() },
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .graphicsLayer { alpha = videoAlpha }
                    )
                }
            }

            cardCanvasArtwork?.let { artwork ->
                MotionArtPlayer(
                    primaryUrl = artwork.animated,
                    fallbackUrl = artwork.videoUrl,
                    isPlaying = isPlaying,
                    surfaceTag = "player_card",
                    onReadyChanged = {
                        isCardCanvasReady = it
                        onCanvasReadyChanged(it)
                    },
                    modifier = Modifier.fillMaxSize().clipToBounds(),
                    onFrameSampled = onFrameSampled,
                )
            }
            }
        }

        Box(modifier = Modifier.offset(x = sleeveOffsetX)) {
            cardContent()
        }

        if (!videoActive) {
            coverStyle.OverlayDecoration(
                modifier = Modifier
                    .width(dimensions.thumbnailSize)
                    .aspectRatio(1f),
                accentColor = vinylAccentColor,
                showTonearm = vinylTonearm,
                isPlaying = isPlaying && isCurrentItem,
            )
        }
    }
}

@Composable
private fun ThumbnailImage(
    artworkUri: String?,
    cropArtwork: Boolean,
    modifier: Modifier = Modifier,
    crossfadeMillis: Int = 450,
    fallbackLocalAudioUri: String? = null,
    rawArtworkUri: String? = null,
) {
    val resolvedCrossfadeMillis = crossfadeMillis.coerceIn(450, 8_000)
    val context = LocalContext.current

    var currentUrl by remember { mutableStateOf(artworkUri) }
    var loadFailed by remember(artworkUri) { mutableStateOf(false) }
    var outgoingUrl by remember { mutableStateOf<String?>(null) }
    val morph = remember { Animatable(1f) }
    val embeddedFallback = rememberEmbeddedAudioArtwork(
        audioUriString = fallbackLocalAudioUri,
        enabled = currentUrl.isNullOrBlank() || loadFailed,
    )

    LaunchedEffect(artworkUri) {
        if (artworkUri == currentUrl) return@LaunchedEffect
        val interrupted = morph.isRunning
        if (currentUrl != null && (!interrupted || morph.value >= 0.5f)) {
            outgoingUrl = currentUrl
        }
        if (currentUrl != null) {
            morph.snapTo(0f)
        }
        loadFailed = false
        currentUrl = artworkUri
        morph.animateTo(
            targetValue = 1f,
            animationSpec = tween(resolvedCrossfadeMillis, easing = ArtworkMorphEasing)
        )
        outgoingUrl = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        val contentScale = if (cropArtwork) ContentScale.Crop else ContentScale.Fit

        val placeholderKey = remember(rawArtworkUri, currentUrl, context) {
            val memoryCache = SingletonImageLoader.get(context).memoryCache
            val raw = rawArtworkUri?.takeIf { it.isNotBlank() }
            val curr = currentUrl?.takeIf { it.isNotBlank() }
            memoryCache?.keys?.firstOrNull { key ->
                (raw != null && (key.key == raw || key.key.startsWith(raw))) ||
                    (curr != null && key.key.startsWith(curr.substringBefore("=")))
            }
        }

        if (outgoingUrl != null && morph.value < 1f) {
            val outgoingRequest = remember(outgoingUrl, context) {
                ImageRequest.Builder(context)
                    .data(outgoingUrl)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = outgoingRequest,
                contentDescription = null,
                contentScale = contentScale,
                error = painterResource(R.drawable.ic_launcher_nobg),
                fallback = painterResource(R.drawable.ic_launcher_nobg),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = 1f - morph.value }
            )
        }

        if (embeddedFallback != null && (currentUrl.isNullOrBlank() || loadFailed)) {
            Image(
                bitmap = embeddedFallback,
                contentDescription = null,
                contentScale = contentScale,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = morph.value }
            )
        } else {
            val currentRequest = remember(currentUrl, placeholderKey, context) {
                ImageRequest.Builder(context)
                    .data(currentUrl)
                    .size(720)
                    .memoryCacheKeyExtra("chorus_player_art_px", "720")
                    .crossfade(false)
                    .apply {
                        if (placeholderKey != null) {
                            placeholderMemoryCacheKey(placeholderKey)
                        }
                    }
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.ENABLED)
                    .networkCachePolicy(CachePolicy.ENABLED)
                    .build()
            }
            AsyncImage(
                model = currentRequest,
                contentDescription = null,
                contentScale = contentScale,
                error = painterResource(R.drawable.ic_launcher_nobg),
                fallback = painterResource(R.drawable.ic_launcher_nobg),
                onSuccess = { loadFailed = false },
                onError = {
                    val fallback = nextThumbnailFallback(currentUrl)
                    if (fallback != null) {
                        currentUrl = fallback
                    } else {
                        loadFailed = true
                    }
                },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = morph.value }
            )
        }
    }
}

private fun nextThumbnailFallback(url: String?): String? = when {
    url == null -> null
    url.contains("maxresdefault.jpg") -> url.replace("maxresdefault.jpg", "sddefault.jpg")
    url.contains("sddefault.jpg") -> url.replace("sddefault.jpg", "hqdefault.jpg")
    url.contains("hqdefault.jpg") -> url.replace("hqdefault.jpg", "mqdefault.jpg")
    else -> null
}

internal fun normalizeCanvasSongTitle(raw: String): String {
    val stripped =
        raw
            .replace(Regex("\\s*\\[[^]]*]"), "")
            .replace(
                Regex(
                    "\\s*\\((?:feat\\.?|ft\\.?|featuring|with)\\b[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*\\((?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)[^)]*\\)",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(
                Regex(
                    "\\s*-\\s*(?:official\\s*)?(?:music\\s*)?(?:video|mv|lyrics?|audio|visualizer|live|remaster(?:ed)?|version|edit|mix|remix)\\b.*$",
                    RegexOption.IGNORE_CASE,
                ),
                "",
            )
            .replace(Regex("\\s+"), " ")
            .trim()

    return stripped
        .trim('-')
        .replace(Regex("\\s+"), " ")
        .trim()
}

internal fun normalizeCanvasArtistName(raw: String): String {
    val first =
        raw
            .split(
                Regex(
                    "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
                    RegexOption.IGNORE_CASE,
                ),
                limit = 2,
            ).firstOrNull().orEmpty()

    return first.replace(Regex("\\s+"), " ").trim()
}

internal fun splitAndNormalizeArtists(raw: String): List<String> {
    return raw.split(
        Regex(
            "(?:\\s*,\\s*|\\s*&\\s*|\\s+×\\s+|\\s+x\\s+|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bfeaturing\\b|\\bwith\\b)",
            RegexOption.IGNORE_CASE,
        )
    ).map { it.replace(Regex("\\s+"), " ").trim() }
        .filter { it.isNotEmpty() }
}
