@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.content.Context
import pushkar.chorus.music.ui.utils.rememberIsForeground
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.LyricsConvertedSyllableKey
import pushkar.chorus.music.constants.LyricsConvertedSyncedKey
import pushkar.chorus.music.constants.LyricsRomanizeEnabledKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.PlayerHorizontalPadding
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.extensions.move
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.extensions.toggleRepeatMode
import pushkar.chorus.music.lyrics.LyricsUtils
import pushkar.chorus.music.lyrics.synced.EnhancedLrc
import pushkar.chorus.music.lyrics.synced.LrcLib
import pushkar.chorus.music.lyrics.synced.LrcToTtmlConverter
import pushkar.chorus.music.lyrics.synced.PlainTextToTtmlConverter
import pushkar.chorus.music.lyrics.synced.withInstrumentalGaps
import pushkar.chorus.music.lyrics.synced.LyricWord
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.playback.LyricsAvailability
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.SweptLyricLine
import pushkar.chorus.music.ui.component.parseChorusLyricsToSynced
import pushkar.chorus.music.ui.component.LyricClock
import pushkar.chorus.music.ui.component.LyricClockReading
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.menu.QueueMenu
import pushkar.chorus.music.ui.menu.SelectionMediaMetadataMenu
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.utils.makeTimeString
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

@Composable
internal fun DefaultPlayPauseButton(
    effectiveIsPlaying: Boolean,
    isBuffering: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val morphPhase = remember { Animatable(if (effectiveIsPlaying) 1f else 0f, visibilityThreshold = 0.0001f) }
    LaunchedEffect(effectiveIsPlaying) {
        morphPhase.animateTo(
            targetValue = if (effectiveIsPlaying) 1f else 0f,
            animationSpec = spring(
                dampingRatio = 0.68f,
                stiffness = 170f,
                visibilityThreshold = 0.0001f
            )
        )
    }
    val isPressed by interactionSource.collectIsPressedAsState()
    val defaultPressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.90f else 1f,
        animationSpec = tween(durationMillis = 100),
        label = "defaultPlayPausePress"
    )
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val iconTint = if (isNothing) nothingTokens.textPrimary else Color.White
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(84.dp)
            .then(
                if (isNothing && effectiveIsPlaying) {
                    Modifier
                        .border(2.dp, NothingRed, CircleShape)
                        .padding(3.dp)
                } else {
                    Modifier
                }
            )
            .graphicsLayer {
                scaleX = defaultPressScale
                scaleY = defaultPressScale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
    ) {
        if (isBuffering && effectiveIsPlaying) {
            CircularProgressIndicator(
                color = iconTint,
                modifier = Modifier.size(36.dp),
                strokeWidth = 3.dp
            )
        } else {
            val p = morphPhase.value.coerceIn(0f, 1f)
            for (isPauseIcon in listOf(false, true)) {
                val w = if (isPauseIcon) p else 1f - p
                val smoothAlpha = w * w * (3f - 2f * w)
                val iconScale = w.coerceIn(0.35f, 1.08f)
                if (smoothAlpha > 0.01f) {
                    Icon(
                        painter = painterResource(if (isPauseIcon) R.drawable.pause else R.drawable.play),
                        contentDescription = if (isPauseIcon) stringResource(R.string.pause) else stringResource(R.string.play),
                        tint = iconTint,
                        modifier = Modifier
                            .size(44.dp)
                            .graphicsLayer {
                                alpha = smoothAlpha
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                }
            }
        }
    }
}

@Composable
internal fun DefaultPlayerBottomBar(
    showInlineLyrics: Boolean,
    showInlineQueue: Boolean,
    repeatMode: Int,
    onToggleLyrics: () -> Unit,
    onToggleQueue: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    sleepTimerEnabled: Boolean = false,
    sleepTimerTimeLeft: Long = 0L,
    onOpenSleepTimer: () -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val context = LocalContext.current

    val useChrome = LocalDefaultChrome.current
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val rowInk = when {
        isNothing -> nothingTokens.textPrimary
        useChrome -> defaultBrightRowInk()
        else -> Color.White
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerHorizontalPadding),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        DefaultBottomGlyph(
            iconRes = R.drawable.lyrics,
            contentDescription = stringResource(R.string.lyrics),
            highlighted = showInlineLyrics,
            useChrome = useChrome,
            inkColor = rowInk,
            onClick = onToggleLyrics,
        )

        AnimatedContent(
            targetState = showInlineQueue,
            label = "DefaultBottomCenter"
        ) { queueOpen ->
            if (queueOpen) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.16f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = {
                            playerConnection.player.shuffleModeEnabled = !playerConnection.player.shuffleModeEnabled
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.shuffle),
                            contentDescription = null,
                            tint = when {
                                isNothing && playerConnection.player.shuffleModeEnabled -> NothingRed
                                isNothing -> rowInk.copy(alpha = 0.72f)
                                playerConnection.player.shuffleModeEnabled -> Color.White
                                else -> Color.White.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    IconButton(
                        onClick = playerConnection.player::toggleRepeatMode,
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painter = painterResource(
                                if (repeatMode == Player.REPEAT_MODE_ONE) R.drawable.repeat_one else R.drawable.repeat
                            ),
                            contentDescription = null,
                            tint = when {
                                isNothing && repeatMode != Player.REPEAT_MODE_OFF -> NothingRed
                                isNothing -> rowInk.copy(alpha = 0.72f)
                                repeatMode != Player.REPEAT_MODE_OFF -> Color.White
                                else -> Color.White.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                val activeOutput = pushkar.chorus.music.chorusmusic.rememberActiveAudioOutput()
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        IconButton(
                            onClick = onOpenAudioOutput,
                            modifier = Modifier.size(36.dp),
                        ) {
                            pushkar.chorus.music.chorusmusic.AudioOutputIcon(
                                kind = activeOutput.kind,
                                contentDescription = "Audio output",
                                tint = if (isNothing || useChrome) rowInk else Color.White.copy(alpha = 0.88f),
                                modifier = Modifier.size(22.dp).vibrantChrome(useChrome),
                            )
                        }
                        if (sleepTimerEnabled && sleepTimerTimeLeft > 0L) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable(onClick = onOpenSleepTimer)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.bedtime),
                                    contentDescription = stringResource(R.string.sleep_timer),
                                    tint = if (MaterialTheme.isNothingTheme) NothingRed else Color.White,
                                    modifier = Modifier.size(18.dp).vibrantChrome(useChrome),
                                )
                                Text(
                                    text = pushkar.chorus.music.utils.makeTimeString(sleepTimerTimeLeft),
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = if (MaterialTheme.isNothingTheme) NothingRed else Color.White,
                                    maxLines = 1,
                                    modifier = Modifier.vibrantChrome(useChrome),
                                )
                            }
                        } else {
                            IconButton(
                                onClick = onOpenSleepTimer,
                                modifier = Modifier.size(36.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.bedtime),
                                    contentDescription = stringResource(R.string.sleep_timer),
                                    tint = when {
                                        sleepTimerEnabled && isNothing -> NothingRed
                                        sleepTimerEnabled -> Color.White
                                        isNothing || useChrome -> rowInk
                                        else -> Color.White.copy(alpha = 0.88f)
                                    },
                                    modifier = Modifier.size(22.dp).vibrantChrome(useChrome),
                                )
                            }
                        }
                    }

                    Text(
                        text = activeOutput.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isNothing || useChrome) rowInk.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.72f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.vibrantChrome(useChrome),
                    )
                }
            }
        }

        DefaultBottomGlyph(
            iconRes = R.drawable.queue_music,
            contentDescription = stringResource(R.string.queue),
            highlighted = showInlineQueue,
            useChrome = useChrome,
            inkColor = rowInk,
            onClick = onToggleQueue,
        )
    }
}

@Composable
private fun DefaultBottomGlyph(
    iconRes: Int,
    contentDescription: String,
    highlighted: Boolean,
    useChrome: Boolean,
    inkColor: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .then(
                if (highlighted) {
                    (if (useChrome) Modifier.vibrantChrome(true)
                    else Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen })
                        .drawWithContent {
                            drawContent()
                            drawRoundRect(
                                color = inkColor,
                                cornerRadius = CornerRadius(10.dp.toPx()),
                                blendMode = BlendMode.SrcOut,
                            )
                        }
                } else {
                    Modifier.vibrantChrome(useChrome)
                }
            )
            .clickable(onClick = onClick),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = if (highlighted) inkColor else inkColor.copy(alpha = 0.75f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
internal fun MorphingTrackHeaderRow(
    mediaMetadata: MediaMetadata,
    currentSong: Song?,
    navController: NavController,
    state: BottomSheetState,
    textColor: Color,
    buttonBg: Color,
    buttonTint: Color,
    popoverSurfaceColor: Color,
    popoverContentColor: Color,
    popoverBorderColor: Color,
    popoverDividerColor: Color,
    onReturnToArtwork: () -> Unit,
    collapseProgress: () -> Float = { 1f },
    showThumbnail: Boolean = false,
    isVideo: Boolean = false,
    isClassic: Boolean = false,
    fullBleedSwipeEnabled: Boolean = false,
    canSkipPrevious: Boolean = true,
    canSkipNext: Boolean = true,
    skipDirectionOverride: Int = 1,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val isOverlayOpen = collapseProgress() > 0.5f
    val headerScope = rememberCoroutineScope()
    val swipeOffset = remember { Animatable(0f) }
    var skipDirection by remember(skipDirectionOverride) { mutableIntStateOf(skipDirectionOverride) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerHorizontalPadding, vertical = 8.dp)
    ) {
        if (showThumbnail) {
            AnimatedContent(
                targetState = mediaMetadata.id to mediaMetadata.thumbnailUrl,
                contentKey = { it.first },
                transitionSpec = {
                    val dir = skipDirection
                    val dur = if (ChorusMotion.isThermalSafe) 140 else 240
                    (slideInHorizontally(
                        animationSpec = tween(dur, easing = ChorusMotion.EaseGlide),
                        initialOffsetX = { (it * 0.65f * dir).toInt() },
                    ) + fadeIn(tween(dur, easing = ChorusMotion.EaseGlide)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(dur, easing = ChorusMotion.EaseGlide),
                                targetOffsetX = { (-it * 0.65f * dir).toInt() },
                            ) + fadeOut(tween((dur * 0.85f).toInt(), easing = ChorusMotion.EaseGlide)),
                        )
                        .using(SizeTransform(clip = true))
                },
                label = "morphHeaderThumb",
            ) { (_, thumbUrl) ->
                AsyncImage(
                    model = thumbUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .width(if (isVideo) 64.dp else 48.dp)
                        .height(if (isVideo) 36.dp else 48.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onReturnToArtwork)
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        val titleSwipeModifier = if (fullBleedSwipeEnabled && !isOverlayOpen) {
            Modifier.pointerInput(canSkipPrevious, canSkipNext) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val dragStartMs = System.currentTimeMillis()
                    var totalDx = 0f
                    var initialOver = 0f
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        change.consume()
                        initialOver = over
                    } ?: return@awaitEachGesture

                    fun applyHorizontalDrag(delta: Float) {
                        val allow = (delta < 0f && canSkipNext) ||
                            (delta > 0f && canSkipPrevious) ||
                            (delta > 0f && swipeOffset.value < 0f) ||
                            (delta < 0f && swipeOffset.value > 0f)
                        val scaled = delta * (if (allow) 1f else 0.25f)
                        totalDx += kotlin.math.abs(scaled)
                        headerScope.launch {
                            swipeOffset.snapTo(swipeOffset.value + scaled)
                        }
                    }

                    if (initialOver != 0f) applyHorizontalDrag(initialOver)

                    val completed = horizontalDrag(slop.id) { change ->
                        val dx = change.positionChange().x
                        change.consume()
                        if (dx != 0f) applyHorizontalDrag(dx)
                    }

                    if (completed) {
                        val elapsed = (System.currentTimeMillis() - dragStartMs).coerceAtLeast(1L)
                        val velocity = totalDx / elapsed
                        val offset = swipeOffset.value
                        val minDistance = 64.dp.toPx()
                        val shouldSkip = kotlin.math.abs(offset) > minDistance ||
                            (kotlin.math.abs(offset) > 28.dp.toPx() && velocity > 0.45f)
                        if (shouldSkip) {
                            if (offset < 0f && canSkipNext) {
                                skipDirection = 1
                                playerConnection.seekToNext()
                            } else if (offset > 0f && canSkipPrevious) {
                                skipDirection = -1
                                playerConnection.seekToPrevious()
                            }
                        }
                    }
                    headerScope.launch {
                        swipeOffset.animateTo(
                            targetValue = 0f,
                            animationSpec = spring(dampingRatio = 0.85f, stiffness = 420f),
                        )
                    }
                }
            }
        } else {
            Modifier
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .clipToBounds()
                .then(titleSwipeModifier)
                .graphicsLayer {
                    val scale = 1f - 0.14f * collapseProgress()
                    scaleX = scale
                    scaleY = scale
                    translationX = swipeOffset.value
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                }
                .then(
                    if (isOverlayOpen) Modifier.clickable(onClick = onReturnToArtwork) else Modifier
                )
        ) {
            AnimatedContent(
                targetState = mediaMetadata,
                contentKey = { it.id },
                transitionSpec = {
                    val dir = skipDirection
                    (slideInHorizontally(
                        animationSpec = tween(
                            durationMillis = if (ChorusMotion.isThermalSafe) 140 else 240,
                            easing = ChorusMotion.EaseGlide,
                        ),
                        initialOffsetX = { (it * 0.45f * dir).toInt() },
                    ) + fadeIn(tween(durationMillis = if (ChorusMotion.isThermalSafe) 120 else 220, easing = ChorusMotion.EaseGlide)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = if (ChorusMotion.isThermalSafe) 120 else 200,
                                    easing = ChorusMotion.EaseGlide,
                                ),
                                targetOffsetX = { (-it * 0.45f * dir).toInt() },
                            ) + fadeOut(tween(durationMillis = if (ChorusMotion.isThermalSafe) 100 else 180, easing = ChorusMotion.EaseGlide))
                        )
                        .using(SizeTransform(clip = true))
                },
                label = "groupedTitleArtistSlide",
            ) { trackMeta ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    val metadataScope = rememberCoroutineScope()
                    val primaryArtist = trackMeta.artists.firstOrNull { it.name.isNotBlank() }
                    Text(
                        text = trackMeta.title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                        ),
                        color = textColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, velocity = 30.dp)
                            .then(
                                if (!isOverlayOpen) {
                                    Modifier.clickable {
                                        pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToAlbum(
                                            navController = navController,
                                            bottomSheetState = state,
                                            mediaMetadata = trackMeta,
                                            coroutineScope = metadataScope,
                                        )
                                    }
                                } else Modifier,
                            ),
                    )
                    val headerArtists = remember(trackMeta.artists) {
                        trackMeta.artists.filter { it.name.isNotBlank() }
                    }
                    val headerArtistScrollState = rememberScrollState(0)
                    LaunchedEffect(trackMeta.id) {
                        headerArtistScrollState.scrollTo(0)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(headerArtistScrollState),
                    ) {
                        headerArtists.forEachIndexed { index, artist ->
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.W500,
                                    fontSize = 20.sp,
                                ),
                                color = textColor.copy(alpha = 0.55f),
                                maxLines = 1,
                                softWrap = false,
                                modifier = if (!isOverlayOpen) {
                                    Modifier.clickable(
                                        interactionSource = remember(artist.id, artist.name) { MutableInteractionSource() },
                                        indication = null,
                                    ) {
                                        pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToArtist(
                                            navController = navController,
                                            bottomSheetState = state,
                                            artistName = artist.name,
                                            artistId = artist.id,
                                            mediaMetadata = trackMeta,
                                            coroutineScope = metadataScope,
                                        )
                                    }
                                } else Modifier,
                            )
                            if (index != headerArtists.lastIndex) {
                                Text(
                                    text = ", ",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.W500,
                                        fontSize = 20.sp,
                                    ),
                                    color = textColor.copy(alpha = 0.55f),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        if (isClassic) {
            val isNothing = MaterialTheme.isNothingTheme
            val nothingTokens = MaterialTheme.nothing
            val liked = currentSong?.song?.liked == true
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = playerConnection::toggleLike,
                        ),
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clip(CircleShape)
                            .background(if (isNothing) nothingTokens.surface1 else buttonBg)
                            .then(
                                if (isNothing) Modifier.border(nothingTokens.borderWidth, nothingTokens.border, CircleShape)
                                else Modifier
                            )
                    )
                    pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                        liked = liked,
                        iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                        iconSize = 20.dp,
                        likedTint = if (isNothing) nothingTokens.accentRed else null,
                        unlikedTint = if (isNothing) nothingTokens.textPrimary else buttonTint,
                    )
                }
        } else {
            val useChrome = LocalDefaultChrome.current
            val liked = currentSong?.song?.liked == true
            val isNothing = MaterialTheme.isNothingTheme
            val nothingTokens = MaterialTheme.nothing
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = playerConnection::toggleLike,
                    ),
            ) {
                Box(
                    Modifier
                        .matchParentSize()
                        .clip(CircleShape)
                        .vibrantChrome(useChrome && !isNothing)
                        .background(
                            if (isNothing) {
                                if (liked) nothingTokens.accentRed.copy(alpha = 0.14f) else nothingTokens.surface1
                            } else {
                                defaultDiscFill(useChrome, if (liked) 0.34f else 0.18f)
                            },
                        ),
                )
                Box(
                    Modifier
                        .matchParentSize()
                        .border(
                            width = if (isNothing) nothingTokens.borderWidth else 0.5.dp,
                            color = if (isNothing) {
                                if (liked) nothingTokens.accentRed else nothingTokens.border
                            } else {
                                Color.White.copy(alpha = 0.18f)
                            },
                            shape = CircleShape,
                        ),
                )
                pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                    liked = liked,
                    iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.STAR,
                    iconSize = 22.dp,
                    likedTint = if (isNothing) nothingTokens.accentRed else null,
                    unlikedTint = if (isNothing) nothingTokens.textPrimary else Color.White,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        val flowManualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
        val flowManualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
        val flowHasVideo by MusicVideoEngine.hasVideo.collectAsState()
        val flowShownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
        val isFlowVideoActive = mediaMetadata.id !in flowManualAudioIds &&
            ((flowHasVideo && flowShownVideoId == mediaMetadata.id) || mediaMetadata.id in flowManualVideoIds)
        if (!isFlowVideoActive) {
            if (isClassic) {
                val isNothing = MaterialTheme.isNothingTheme
                val nothingTokens = MaterialTheme.nothing
                val cuesBtnContext = LocalContext.current
                val jamStateCues by com.music.chorus.sync.ChorusSyncManager.ltState.collectAsState()
                val inJamRoomCues = jamStateCues.role != pushkar.chorus.music.sync.LtRole.NONE &&
                    !jamStateCues.roomCode.isNullOrBlank()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer { alpha = if (inJamRoomCues) 0.4f else 1f }
                        .clip(CircleShape)
                        .background(if (isNothing) nothingTokens.surface1 else buttonBg)
                        .then(
                            if (isNothing) Modifier.border(nothingTokens.borderWidth, nothingTokens.border, CircleShape)
                            else Modifier
                        )
                        .clickable {
                            if (inJamRoomCues) {
                                android.widget.Toast.makeText(
                                    cuesBtnContext,
                                    "Leave the Jamming room first to switch to Chorus Cues",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                pushkar.chorus.music.ChorusCues.ChorusCuesSession.startFromCurrentTrack()
                                state.collapseSoft()
                                navController.navigate("chorus_cues")
                            }
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chorus_cues),
                        contentDescription = "Chorus Cues",
                        tint = if (isNothing) nothingTokens.textPrimary else buttonTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                val useChrome = LocalDefaultChrome.current
                val cuesBtnContext = LocalContext.current
                val jamStateCues by com.music.chorus.sync.ChorusSyncManager.ltState.collectAsState()
                val inJamRoomCues = jamStateCues.role != pushkar.chorus.music.sync.LtRole.NONE &&
                    !jamStateCues.roomCode.isNullOrBlank()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .graphicsLayer { alpha = if (inJamRoomCues) 0.4f else 1f }
                        .clip(CircleShape)
                        .clickable {
                            if (inJamRoomCues) {
                                android.widget.Toast.makeText(
                                    cuesBtnContext,
                                    "Leave the Jamming room first to switch to Chorus Cues",
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                            } else {
                                pushkar.chorus.music.ChorusCues.ChorusCuesSession.startFromCurrentTrack()
                                state.collapseSoft()
                                navController.navigate("chorus_cues")
                            }
                        },
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .vibrantChrome(useChrome)
                            .background(
                                if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.surface1
                                else defaultDiscFill(useChrome, 0.18f),
                            ),
                    )
                    Box(
                        Modifier
                            .matchParentSize()
                            .border(
                                0.5.dp,
                                if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.border
                                else Color.White.copy(alpha = 0.18f),
                                CircleShape,
                            ),
                    )
                    Icon(
                        painter = painterResource(R.drawable.ic_chorus_cues),
                        contentDescription = "Chorus Cues",
                        tint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
        }
        PlayerMoreMenuButton(
            mediaMetadata = mediaMetadata,
            navController = navController,
            state = state,
            textButtonColor = buttonBg,
            iconButtonColor = buttonTint,
            usePopover = !isClassic,
            popoverSurfaceColor = popoverSurfaceColor,
            popoverContentColor = popoverContentColor,
            popoverBorderColor = popoverBorderColor,
            popoverDividerColor = popoverDividerColor,
            onOpenLyricsOptions = if (isClassic) {
                {
                    menuState.show {
                        pushkar.chorus.music.ui.menu.LyricsMenu(
                            lyricsProvider = { currentLyrics },
                            songProvider = { currentSong?.song },
                            mediaMetadataProvider = { mediaMetadata },
                            onDismiss = menuState::dismiss,
                            onShowOffsetDialog = {
                                bottomSheetPageState.show {
                                    pushkar.chorus.music.ui.utils.ShowOffsetDialog(
                                        songProvider = { currentSong?.song }
                                    )
                                }
                            }
                        )
                    }
                }
            } else null,
        )
    }
}

private val previewIntroCache = android.util.LruCache<String, String>(64)
private val previewLoadingCache = android.util.LruCache<String, String>(64)

private data class PreviewStripState(
    val songId: String?,
    val phase: Int,
    val lineIndex: Int,
    val displayText: String,
    val isInstrumental: Boolean,
)

private const val PREVIEW_PHASE_CHECKING = 0
private const val PREVIEW_PHASE_UNAVAILABLE = 1
private const val PREVIEW_PHASE_INTRO = 2
private const val PREVIEW_PHASE_INSTRUMENTAL = 3
private const val PREVIEW_PHASE_UNSYNCED = 4
private const val PREVIEW_PHASE_SYNCED_LINE = 5

@Composable
internal fun DefaultLyricPreviewStrip(
    positionProvider: () -> Long,
    textColor: Color,
    onClick: () -> Unit,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val romanizationEnabled by rememberPreference(LyricsRomanizeEnabledKey, true)
    val convertedSyllable by rememberPreference(LyricsConvertedSyllableKey, false)
    val convertedSynced by rememberPreference(LyricsConvertedSyncedKey, false)
    val effectiveRomanization = romanizationEnabled && (currentSong?.song?.romanizeLyrics ?: true)
    val isPlaying by playerConnection.isPlaying.collectAsState()
    val lyricsAvailability by playerConnection.lyricsAvailability.collectAsState()
    val raw = currentLyrics?.lyrics?.trim()
    val trackDurationMs = ((currentSong?.song?.duration ?: 0) * 1000L).coerceAtLeast(0L)

    val previewContext = LocalContext.current
    val neuralForcedAlignment by rememberPreference(pushkar.chorus.music.constants.NeuralForcedAlignmentKey, defaultValue = true)
    val vocalSeparationEnabled by rememberPreference(pushkar.chorus.music.constants.VocalSeparationModelEnabledKey, defaultValue = true)
    val beatTrackerEnabled by rememberPreference(pushkar.chorus.music.constants.BeatTrackerModelEnabledKey, defaultValue = true)
    val mmsForcedAlignment by rememberPreference(pushkar.chorus.music.constants.MmsForcedAlignmentEnabledKey, defaultValue = false)
    val alignedVersion by pushkar.chorus.music.lyrics.synced.LrcToTtmlConverter.alignedCacheVersion.collectAsState()
    val parsedLines = remember(
        raw,
        convertedSyllable,
        convertedSynced,
        trackDurationMs,
        currentSong?.song?.id,
        alignedVersion,
        neuralForcedAlignment,
        vocalSeparationEnabled,
        beatTrackerEnabled,
        mmsForcedAlignment,
    ) {
        if (raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
        } else {
            val cachedAligned = if (convertedSyllable || convertedSynced) {
                val modelSig = (if (neuralForcedAlignment) 1 else 0) or
                    (if (vocalSeparationEnabled) 2 else 0) or
                    (if (beatTrackerEnabled) 4 else 0) or
                    (if (mmsForcedAlignment) 8 else 0)
                val sharedHash = pushkar.chorus.music.lyrics.cantus.CantusCacheKey.compute(
                    rawLyrics = raw,
                    modelSignature = modelSig,
                    alignmentVersion = pushkar.chorus.music.lyrics.synced.MmsForcedAligner.ALIGNMENT_VERSION,
                )
                pushkar.chorus.music.lyrics.synced.LrcToTtmlConverter.loadCachedTtml(
                    cacheDir = previewContext.cacheDir,
                    songId = currentSong?.song?.id,
                    rawHash = sharedHash,
                    wordByWord = convertedSyllable,
                )?.withInstrumentalGaps()
                    ?: pushkar.chorus.music.lyrics.synced.LrcToTtmlConverter.loadCachedTtml(
                        cacheDir = previewContext.cacheDir,
                        songId = currentSong?.song?.id,
                        rawHash = raw.hashCode(),
                        wordByWord = convertedSyllable,
                    )?.withInstrumentalGaps()
            } else {
                null
            }
            if (cachedAligned != null) {
                cachedAligned
            } else {
                val base = parseChorusLyricsToSynced(raw)
                PlainTextToTtmlConverter.resolveLines(
                    rawText = raw,
                    base = base,
                    trackDurationMs = trackDurationMs,
                    convertedSyllable = convertedSyllable,
                    convertedSynced = convertedSynced,
                )
            }
        }
    }
    val isSynced = remember(parsedLines) { parsedLines.any { it.timeMs > 0L } }
    val offsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()
    val cantusScore by pushkar.chorus.music.lyrics.cantus.CantusConductor.activeScore.collectAsState()
    val effectiveCantusScore = cantusScore?.takeIf {
        it.trackId == currentSong?.song?.id && it.mode != pushkar.chorus.music.lyrics.cantus.CantusMode.OFF
    }
    val latestCantusScore by rememberUpdatedState(effectiveCantusScore)

    val initialLivePos = remember {
        (playerConnection.player.currentPosition.takeIf { it > 0L } ?: positionProvider()) + offsetMs
    }
    val clock = remember { mutableLongStateOf(initialLivePos) }
    val lyricClock = remember { LyricClock(initialLivePos) }
    var lastPos by remember { mutableLongStateOf(initialLivePos) }
    var lastSampledAt by remember { mutableStateOf(0.0) }
    var discontinuity by remember { mutableLongStateOf(0L) }
    val latestPositionProvider by rememberUpdatedState(positionProvider)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    val isForeground = rememberIsForeground()
    LaunchedEffect(parsedLines, isSynced, isForeground, visible) {
        if (!isSynced || !isForeground || !visible) return@LaunchedEffect
        lastSampledAt = 0.0
        while (isActive) {
            withFrameNanos { frameNanos ->
                val providedPos = latestPositionProvider()
                val directPos = playerConnection.player.currentPosition
                val basePos = if (kotlin.math.abs(directPos - providedPos) < 2_000L) directPos else providedPos
                val baseRawPos = (basePos + offsetMs).coerceAtLeast(0L)
                val activeScore = latestCantusScore
                val rawPos = if (activeScore != null && activeScore.warpMap.isNotEmpty()) {
                    activeScore.mapAudioToLyricMs(baseRawPos)
                } else {
                    baseRawPos
                }
                val sysNanos = System.nanoTime()
                val nowNanos = if (kotlin.math.abs(sysNanos - frameNanos) < 250_000_000L) frameNanos else sysNanos
                val nowMs = nowNanos / 1_000_000.0
                val isJump = kotlin.math.abs(rawPos - lastPos) > 1_000L || rawPos < lastPos - 50L
                if (lastSampledAt == 0.0 || isJump || (nowMs - lastSampledAt >= 250.0 && rawPos != lastPos)) {
                    if (isJump) discontinuity++
                    lastPos = rawPos
                    lastSampledAt = nowMs
                }
                val isActuallyPlaying = latestIsPlaying &&
                    playerConnection.player.playbackState == androidx.media3.common.Player.STATE_READY
                clock.longValue = lyricClock.frame(
                    nowMs = nowMs,
                    reading = LyricClockReading(
                        positionMs = lastPos,
                        sampledAtMs = lastSampledAt,
                        discontinuity = discontinuity,
                        isPlaying = isActuallyPlaying,
                    )
                )
            }
        }
    }

    val activeIndex by remember(parsedLines, isSynced) {
        derivedStateOf {
            if (!isSynced) -1 else parsedLines.indexOfLast { it.timeMs <= clock.longValue }
        }
    }
    val previewIndex by remember(parsedLines, isSynced) {
        derivedStateOf {
            if (!isSynced) -1 else parsedLines.indexOfLast { it.timeMs <= clock.longValue + 140L }
        }
    }
    val songId = currentSong?.song?.id
    var lastSongId by remember { mutableStateOf(songId) }
    LaunchedEffect(songId) {
        if (lastSongId != songId) {
            lastSongId = songId
            val livePos = (playerConnection.player.currentPosition.takeIf { it > 0L } ?: latestPositionProvider()) + offsetMs
            clock.longValue = if (livePos < 250L) 0L else livePos
            lastPos = clock.longValue
            lastSampledAt = 0.0
            discontinuity++
        }
    }
    val introLines = androidx.compose.ui.res.stringArrayResource(R.array.lyrics_intro_lines)
    val loadingLines = androidx.compose.ui.res.stringArrayResource(R.array.lyrics_loading_lines)
    val introLine = remember(songId) {
        val key = songId ?: "__none__"
        previewIntroCache.get(key) ?: introLines.random().also { previewIntroCache.put(key, it) }
    }
    val loadingLine = remember(songId) {
        val key = songId ?: "__none__"
        previewLoadingCache.get(key) ?: loadingLines.random().also { previewLoadingCache.put(key, it) }
    }
    val firstSungIndex = remember(parsedLines) { parsedLines.indexOfFirst { !it.isGap } }
    val isCheckingLyrics = parsedLines.isEmpty() && lyricsAvailability is LyricsAvailability.Checking
    val isUnavailable = parsedLines.isEmpty() && !isCheckingLyrics
    var unavailableVisible by remember(songId, isUnavailable) { mutableStateOf(isUnavailable) }
    LaunchedEffect(songId, isUnavailable) {
        if (isUnavailable) {
            unavailableVisible = true
            kotlinx.coroutines.delay(4_000L)
            unavailableVisible = false
        } else {
            unavailableVisible = false
        }
    }
    val unavailableAlpha by animateFloatAsState(
        targetValue = if (isUnavailable && !unavailableVisible) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 180 else 420,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "previewUnavailableFade",
    )

    val currentLine = parsedLines.getOrNull(activeIndex)
    val currentBg = currentLine?.background?.takeIf { it.text.isNotBlank() }
    val instrumental = isSynced && (currentLine == null || (currentLine.isGap && currentBg == null))
    val isIntro = instrumental && firstSungIndex >= 0 && activeIndex < firstSungIndex
    val rawFallbackText = when {
        isCheckingLyrics -> loadingLine
        isUnavailable -> stringResource(R.string.no_lyrics_for_track)
        !isSynced -> parsedLines.firstOrNull { !it.isGap }?.text ?: stringResource(R.string.lyrics)
        isIntro -> introLine
        instrumental -> "Instrumental"
        currentLine!!.isGap && currentBg != null -> currentBg.text
        else -> currentLine.text
    }
    val targetLineIndex = when {
        parsedLines.isEmpty() || instrumental -> -1
        !isSynced -> parsedLines.indexOfFirst { !it.isGap }
        else -> activeIndex
    }
    val previewSlots = remember(parsedLines) {
        buildList {
            parsedLines.forEachIndexed { idx, line ->
                if (!line.isGap && line.text.isNotBlank()) {
                    add(LyricsUtils.RomanizeSlot(idx, background = false, line.text))
                }
                line.background?.text?.takeIf { it.isNotBlank() }?.let { bgText ->
                    add(LyricsUtils.RomanizeSlot(idx, background = true, bgText))
                }
            }
        }
    }
    val translationActive = songId != null && LyricsUtils.activeTranslationSongId == songId
    val targetLanguage = remember { java.util.Locale.getDefault().language.ifBlank { "en" } }

    val cachedTranslatedMap = remember(previewSlots, translationActive, targetLanguage) {
        if (translationActive && previewSlots.isNotEmpty()) {
            LyricsUtils.getCachedTranslatedLines(previewSlots, targetLanguage)?.mainLines
        } else {
            null
        }
    }
    var translatedMap by remember(previewSlots, translationActive, targetLanguage) {
        mutableStateOf(cachedTranslatedMap ?: emptyMap())
    }
    var translationResolved by remember(previewSlots, translationActive, targetLanguage) {
        mutableStateOf(!translationActive || previewSlots.isEmpty() || cachedTranslatedMap != null)
    }
    LaunchedEffect(previewSlots, translationActive, targetLanguage) {
        if (!translationActive || previewSlots.isEmpty()) {
            translatedMap = emptyMap()
            translationResolved = true
            return@LaunchedEffect
        }
        if (cachedTranslatedMap != null) {
            translatedMap = cachedTranslatedMap
            translationResolved = true
            return@LaunchedEffect
        }
        translationResolved = false
        translatedMap = LyricsUtils.translateBatch(previewSlots, targetLanguage)?.mainLines ?: emptyMap()
        translationResolved = true
    }

    val cachedRomanizedMap = remember(previewSlots, effectiveRomanization, translationActive) {
        if (!translationActive && effectiveRomanization && previewSlots.isNotEmpty()) {
            LyricsUtils.getCachedRomanizedLines(previewSlots)?.mainLines
        } else {
            null
        }
    }
    var romanizedMap by remember(previewSlots, effectiveRomanization, translationActive) {
        mutableStateOf(cachedRomanizedMap ?: emptyMap())
    }
    var romanizationResolved by remember(previewSlots, effectiveRomanization, translationActive) {
        mutableStateOf(translationActive || !effectiveRomanization || previewSlots.isEmpty() || cachedRomanizedMap != null)
    }
    LaunchedEffect(previewSlots, effectiveRomanization, translationActive) {
        if (translationActive || !effectiveRomanization || previewSlots.isEmpty()) {
            romanizedMap = emptyMap()
            romanizationResolved = true
            return@LaunchedEffect
        }
        if (cachedRomanizedMap != null) {
            romanizedMap = cachedRomanizedMap
            romanizationResolved = true
            return@LaunchedEffect
        }
        romanizationResolved = false
        romanizedMap = LyricsUtils.romanizeBatch(previewSlots)?.mainLines ?: emptyMap()
        romanizationResolved = true
    }

    val activeTranslatedMap = cachedTranslatedMap ?: translatedMap
    val activeRomanizedMap = cachedRomanizedMap ?: romanizedMap

    val fallbackText = when {
        targetLineIndex < 0 -> rawFallbackText
        translationActive -> activeTranslatedMap[targetLineIndex]?.takeIf { it.isNotBlank() } ?: rawFallbackText
        effectiveRomanization -> activeRomanizedMap[targetLineIndex]?.takeIf { it.isNotBlank() } ?: rawFallbackText
        else -> rawFallbackText
    }
    val unsyncedLabel = if (!isSynced && parsedLines.isNotEmpty()) "Open lyrics" else fallbackText
    val previewLine = parsedLines.getOrNull(previewIndex)
    val previewBg = previewLine?.background?.takeIf { it.text.isNotBlank() }
    val previewIsInstrumental = isSynced && (previewLine == null || (previewLine.isGap && previewBg == null))
    val previewIsIntro = previewIsInstrumental && firstSungIndex >= 0 && previewIndex < firstSungIndex
    val previewBaseText = if (previewLine?.isGap == true && previewBg != null) {
        previewBg.text
    } else {
        previewLine?.text ?: fallbackText
    }
    val waitingForTranslation = translationActive &&
        !translationResolved &&
        isSynced &&
        !previewIsInstrumental
    val waitingForRomanization = !translationActive &&
        effectiveRomanization &&
        !romanizationResolved &&
        isSynced &&
        !previewIsInstrumental &&
        previewBaseText.any { ch -> ch.code > 0x024F }
    val waitingForTransform = waitingForTranslation || waitingForRomanization
    val previewPhase = when {
        isCheckingLyrics -> PREVIEW_PHASE_CHECKING
        isUnavailable -> PREVIEW_PHASE_UNAVAILABLE
        !isSynced -> PREVIEW_PHASE_UNSYNCED
        previewIsIntro -> PREVIEW_PHASE_INTRO
        previewIsInstrumental -> PREVIEW_PHASE_INSTRUMENTAL
        waitingForTransform -> PREVIEW_PHASE_CHECKING
        else -> PREVIEW_PHASE_SYNCED_LINE
    }
    val previewDisplayText = when (previewPhase) {
        PREVIEW_PHASE_CHECKING -> loadingLine
        PREVIEW_PHASE_UNAVAILABLE -> stringResource(R.string.no_lyrics_for_track)
        PREVIEW_PHASE_UNSYNCED -> unsyncedLabel
        PREVIEW_PHASE_INTRO -> introLine
        PREVIEW_PHASE_INSTRUMENTAL -> "Instrumental"
        else -> {
            when {
                translationActive -> activeTranslatedMap[previewIndex]?.takeIf { it.isNotBlank() } ?: previewBaseText
                effectiveRomanization -> activeRomanizedMap[previewIndex]?.takeIf { it.isNotBlank() } ?: previewBaseText
                else -> previewBaseText
            }
        }
    }
    val showNoteIcon = previewPhase != PREVIEW_PHASE_SYNCED_LINE
    val stripRtl = remember(previewDisplayText) {
        var rtl = 0
        var ltr = 0
        for (ch in previewDisplayText) {
            if (ch.code in 0xFB1D..0xFB4F) {
                rtl = 1; ltr = 0; break
            }
            when (Character.getDirectionality(ch)) {
                Character.DIRECTIONALITY_RIGHT_TO_LEFT,
                Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> rtl++
                Character.DIRECTIONALITY_LEFT_TO_RIGHT -> ltr++
            }
        }
        rtl > ltr
    }
    val targetPreviewState = PreviewStripState(
        songId = songId,
        phase = previewPhase,
        lineIndex = if (previewPhase == PREVIEW_PHASE_SYNCED_LINE) previewIndex else -1,
        displayText = previewDisplayText,
        isInstrumental = previewPhase == PREVIEW_PHASE_INTRO || previewPhase == PREVIEW_PHASE_INSTRUMENTAL,
    )
    val transitionDuration = if (ChorusMotion.isThermalSafe) 160 else 340

    val visibilityProgress by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 140 else 240,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "previewStripVisibility",
    )
    if (visibilityProgress <= 0.001f && !visible) {
        return
    }

    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides
            if (stripRtl) androidx.compose.ui.unit.LayoutDirection.Rtl
            else androidx.compose.ui.unit.LayoutDirection.Ltr
    ) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (stripRtl) Arrangement.End else Arrangement.Start,
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp * visibilityProgress)
            .clipToBounds()
            .padding(horizontal = PlayerHorizontalPadding)
            .graphicsLayer { alpha = unavailableAlpha * visibilityProgress }
            .additiveChrome(LocalDefaultChrome.current)
            .clickable(enabled = visible && unavailableAlpha > 0.1f, onClick = onClick)
    ) {
        AnimatedVisibility(
            visible = showNoteIcon,
            enter = expandHorizontally(
                animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide),
                expandFrom = Alignment.Start,
            ) + fadeIn(animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide)),
            exit = shrinkHorizontally(
                animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide),
                shrinkTowards = Alignment.Start,
            ) + fadeOut(animationSpec = tween(if (ChorusMotion.isThermalSafe) 120 else 220, easing = ChorusMotion.EaseGlide)),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = textColor.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        AnimatedContent(
            targetState = targetPreviewState,
            contentKey = { Triple(it.songId, it.phase, it.lineIndex) },
            contentAlignment = Alignment.CenterStart,
            transitionSpec = {
                val trackChanged = initialState.songId != targetState.songId
                if (trackChanged) {
                    fadeIn(animationSpec = tween(if (ChorusMotion.isThermalSafe) 100 else 180, easing = ChorusMotion.EaseGlide))
                        .togetherWith(fadeOut(animationSpec = tween(if (ChorusMotion.isThermalSafe) 80 else 100, easing = ChorusMotion.EaseGlide)))
                        .using(SizeTransform(clip = true))
                } else {
                    (fadeIn(animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide)) +
                        slideInVertically(
                            animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide)
                        ) { height -> (height * 0.35f).toInt() })
                        .togetherWith(
                            fadeOut(animationSpec = tween(if (ChorusMotion.isThermalSafe) 120 else 220, easing = ChorusMotion.EaseGlide)) +
                                slideOutVertically(
                                    animationSpec = tween(transitionDuration, easing = ChorusMotion.EaseGlide)
                                ) { height -> -(height * 0.35f).toInt() }
                        )
                        .using(
                            SizeTransform(
                                clip = false,
                                sizeAnimationSpec = { _, _ -> tween(transitionDuration, easing = ChorusMotion.EaseGlide) }
                            )
                        )
                }
            },
            modifier = Modifier.weight(1f, fill = false),
            label = "DefaultLyricPreviewStrip"
        ) { itemState ->
            val isCurrentItem = itemState.songId == targetPreviewState.songId &&
                itemState.phase == targetPreviewState.phase &&
                itemState.lineIndex == targetPreviewState.lineIndex
            val itemIndex = itemState.lineIndex
            val lineItem = if (itemState.phase == PREVIEW_PHASE_SYNCED_LINE) parsedLines.getOrNull(itemIndex) else null
            val itemBg = lineItem?.background?.takeIf { it.text.isNotBlank() }
            val activeLineForDisplay = if (lineItem?.isGap == true && itemBg != null) itemBg else lineItem
            val lineText = if (itemState.phase == PREVIEW_PHASE_SYNCED_LINE && isCurrentItem) {
                targetPreviewState.displayText
            } else {
                // Keep outgoing placeholder/intro/instrumental/lyric text frozen during exit
                // so "Warming up..." never flashes into "Instrumental" mid-transition.
                itemState.displayText
            }
            val itemInstrumental = itemState.isInstrumental
            val itemIsPlaceholder = itemState.phase == PREVIEW_PHASE_CHECKING || itemState.phase == PREVIEW_PHASE_UNAVAILABLE
            val swept = if (
                isCurrentItem &&
                itemState.phase == PREVIEW_PHASE_SYNCED_LINE &&
                isSynced &&
                activeLineForDisplay?.isWordSynced == true
            ) {
                if (lineText == activeLineForDisplay.text) {
                    activeLineForDisplay
                } else {
                    remember(activeLineForDisplay, lineText) {
                        activeLineForDisplay.copy(
                            text = lineText,
                            words = listOf(
                                LyricWord(
                                    activeLineForDisplay.words.first().startMs,
                                    activeLineForDisplay.words.last().endMs,
                                    lineText,
                                )
                            ),
                            timingSource = activeLineForDisplay,
                        )
                    }
                }
            } else null

            val durationMs = (currentSong?.song?.duration?.toLong() ?: 0L) * 1000L
            val lineAlpha: () -> Float = {
                if (!isSynced || parsedLines.isEmpty()) {
                    if (parsedLines.isEmpty()) 0.55f else 0.88f
                } else {
                    val start = parsedLines.getOrNull(itemIndex)?.timeMs ?: 0L
                    val end = parsedLines.getOrNull(itemIndex + 1)?.timeMs
                        ?: durationMs.takeIf { it > start }
                        ?: (start + 4_000L)
                    val fade = ((end - start) * 0.28f).coerceIn(160f, 700f)
                    val remaining = (end - clock.longValue).toFloat()
                    (remaining / fade).coerceIn(0f, 1f)
                }
            }

            val stripStyle = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = if (MaterialTheme.isNothingTheme) {
                    pushkar.chorus.music.ui.theme.NothingFonts.DotMatrix
                } else {
                    pushkar.chorus.music.ui.theme.SFProDisplay
                },
                fontWeight = FontWeight.SemiBold,
                lineHeight = 22.sp,
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(
                    alignment = androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center,
                    trim = androidx.compose.ui.text.style.LineHeightStyle.Trim.None,
                ),
            )
            if (swept != null) {
                SweptLyricLine(
                    line = swept,
                    clock = clock,
                    color = textColor,
                    dimAlpha = 0.55f,
                    glowAlpha = if (itemIndex == previewIndex && !MaterialTheme.isNothingTheme) 0.52f else 0f,
                    glowLayerOutset = 0.dp,
                    style = stripStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    feather = itemIndex == previewIndex,
                    rise = false,
                    modifier = Modifier.graphicsLayer { alpha = lineAlpha() },
                )
            } else {
                Text(
                    text = lineText,
                    style = stripStyle,
                    color = if (itemInstrumental || itemIsPlaceholder) textColor.copy(alpha = 0.55f) else textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        if (!itemInstrumental && !itemIsPlaceholder) alpha = lineAlpha()
                    },
                )
            }
        }
        Spacer(Modifier.width(6.dp))
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = textColor.copy(alpha = 0.5f),
            modifier = Modifier.size(16.dp)
        )
    }
    }
}
