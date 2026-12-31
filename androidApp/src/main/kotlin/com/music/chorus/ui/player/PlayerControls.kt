package pushkar.chorus.music.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.view.WindowManager
import android.widget.Toast
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.layout.layout
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.IconButton
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.produceState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import coil3.size.Size as CoilSize
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import pushkar.chorus.music.extensions.metadata
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AudioQuality
import pushkar.chorus.music.constants.AudioQualityKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.HideStatusBarOnFullscreenKey
import pushkar.chorus.music.constants.EnableLyricsThumbnailPlayPauseKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyle
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyleKey
import pushkar.chorus.music.constants.PlayerHorizontalPadding
import pushkar.chorus.music.constants.QueuePeekHeight
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.constants.SwipeLyricsKey
import pushkar.chorus.music.constants.ThumbnailCornerRadius

import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.extensions.SwipeGesture
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.extensions.toggleRepeatMode
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.constants.ShowBestPartKey
import pushkar.chorus.music.playback.BestPartDetector
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.chorusmusic.getConnectedBluetoothDeviceName
import pushkar.chorus.music.chorusmusic.isBuds
import pushkar.chorus.music.chorusmusic.isSpeaker
import pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet
import android.graphics.Bitmap
import pushkar.chorus.music.constants.PlayerStaticColorKey
import pushkar.chorus.music.constants.PlayerGradientStopsKey
import pushkar.chorus.music.constants.PlayerGradientAngleKey
import pushkar.chorus.music.ui.theme.decodeGradientStops
import pushkar.chorus.music.ui.theme.tiltedGradient
import pushkar.chorus.music.ui.component.BottomSheet
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.CastButton
import pushkar.chorus.music.ui.component.ChorusSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.ResizableIconButton
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.component.rememberBottomSheetState
import pushkar.chorus.music.ui.menu.PlayerMenu
import pushkar.chorus.music.ui.component.VolumeSlider
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.ui.utils.ShowOffsetDialog
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.isLocalMediaId
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import dagger.hilt.android.EntryPointAccessors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.platform.LocalClipboardManager
import pushkar.chorus.music.ui.component.Icon as MIcon

@Composable
internal fun ColumnScope.PlayerControls(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    playerStyle: PlayerStyle,
    sliderStyle: SliderStyle,
    squigglySlider: Boolean,
    playerBackground: PlayerBackgroundStyle,
    useDarkTheme: Boolean,
    popoverSurfaceColor: Color,
    popoverContentColor: Color,
    popoverBorderColor: Color,
    popoverDividerColor: Color,
    showCodecOnPlayer: Boolean,
    TextBackgroundColor: Color,
    textButtonColor: Color,
    iconButtonColor: Color,
    sideButtonContainerColor: Color,
    sideButtonContentColor: Color,
    playbackState: Int,
    isPlaying: Boolean,
    effectiveIsPlaying: Boolean,
    isCasting: Boolean,
    castIsPlaying: Boolean,
    castHandler: pushkar.chorus.music.playback.CastConnectionHandler?,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    repeatMode: Int,
    position: Long,
    onPositionChange: (Long) -> Unit,
    effectivePosition: Long,
    duration: Long,
    sliderPosition: Long?,
    onSliderPositionChange: (Long?) -> Unit,
    onLastManualSeekTimeChange: (Long) -> Unit,
    currentSong: pushkar.chorus.music.db.entities.Song?,
    download: androidx.media3.exoplayer.offline.Download?,
    currentFormatEntity: pushkar.chorus.music.db.entities.FormatEntity?,
    currentAudioFormat: androidx.media3.common.Format?,
    isFullScreen: Boolean,
    onToggleFullScreen: () -> Unit,
    isSwitchingVideo: Boolean = false,
    showInlineLyrics: Boolean,
    onToggleInlineLyrics: () -> Unit,
    showInlineQueue: Boolean,
    onToggleInlineQueue: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    sleepTimerEnabled: Boolean,
    sleepTimerTimeLeft: Long,
    onOpenSleepTimer: () -> Unit,
    defaultCollapseProgress: () -> Float = { 0f },
    showHeaderRow: Boolean = true,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val clipboardManager = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    }
    var lastManualSeekTime by remember { mutableStateOf(0L) }
    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var showAudioDeviceBottomSheet by remember { mutableStateOf(false) }
    LaunchedEffect(showSleepTimerDialog) {
        if (showSleepTimerDialog) {
            showSleepTimerDialog = false
            onOpenSleepTimer()
        }
    }
    LaunchedEffect(showAudioDeviceBottomSheet) {
        if (showAudioDeviceBottomSheet) {
            showAudioDeviceBottomSheet = false
            onOpenAudioOutput()
        }
    }
                val playPauseRoundness by animateDpAsState(
                    targetValue = if (isPlaying) 24.dp else 36.dp,
                    animationSpec = tween(durationMillis = 90, easing = LinearEasing),
                    label = "playPauseRoundness",
                )

                val (showBestPart) = rememberPreference(ShowBestPartKey, defaultValue = true)
                val lyricsForBestPart by playerConnection.currentLyrics.collectAsState(initial = null)
                val isCrossmixTransitioning by playerConnection.isCrossmixTransitioning.collectAsState()
                val bestPartStartMs = rememberBestPartStartMs(
                    songId = mediaMetadata.id,
                    durationMs = duration,
                    lyricsRaw = lyricsForBestPart?.lyrics,
                    enabled = showBestPart,
                )

                if (showHeaderRow) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                            .graphicsLayer {
                                val collapseP = defaultCollapseProgress()
                                alpha = (1f - 2f * collapseP).coerceIn(0f, 1f)
                            },
                    ) {
                        BestPartPill(
                            songId = mediaMetadata.id,
                            bestPartMs = bestPartStartMs,
                            enabled = showBestPart,
                            isMixing = isCrossmixTransitioning,
                            isActive = !state.isCollapsed && !state.isDismissed && !showInlineLyrics && !showInlineQueue,
                            contentColor = TextBackgroundColor,
                            positionProvider = { sliderPosition ?: effectivePosition },
                            onSeek = { targetMs ->
                                onLastManualSeekTimeChange(System.currentTimeMillis())
                                onPositionChange(targetMs)
                                if (isCasting) {
                                    castHandler?.seekTo(targetMs)
                                } else {
                                    playerConnection.player.seekTo(targetMs)
                                }
                            },
                        )
                    }
                }

                if (showHeaderRow) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val collapseP = defaultCollapseProgress()
                                    alpha = (1f - 2f * collapseP).coerceIn(0f, 1f)
                                    translationY = -collapseP * 24.dp.toPx()
                                }
                                .padding(horizontal = PlayerHorizontalPadding),
                    ) {
                    AnimatedContent(
                        targetState = showInlineLyrics,
                        label = "ThumbnailAnimation"
                    ) { showLyrics ->
                        if (showLyrics) {
                            Row {
                                val thumbShape = RoundedCornerShape(ThumbnailCornerRadius)
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(thumbShape)
                                ) {
                                    AsyncImage(
                                        model = mediaMetadata.thumbnailUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                            }
                        } else {
                            Spacer(modifier = Modifier.width(0.dp))
                        }
                    }
                    val infoScope = rememberCoroutineScope()
                    val songInfoTransition = remember(infoScope) { SongInfoTransition(infoScope) }
                    SideEffect { songInfoTransition.observe(mediaMetadata) }
                    DisposableEffect(songInfoTransition) { onDispose { songInfoTransition.clear() } }
                    val currentMediaMetadata by rememberUpdatedState(mediaMetadata)
                    val currentCanSkipNext by rememberUpdatedState(canSkipNext)
                    val currentCanSkipPrev by rememberUpdatedState(canSkipPrevious)
                    val currentSongForArtist by playerConnection.currentSong.collectAsState(initial = null)

                    SlidingSongInfo(
                        metadata = mediaMetadata,
                        transition = songInfoTransition,
                        modifier = Modifier
                            .weight(1f)
                            .pointerInput(Unit) {
                                var totalDrag = 0f
                                var dragging = false
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        totalDrag = 0f
                                        val player = playerConnection.player
                                        val idx = player.currentMediaItemIndex
                                        val count = player.mediaItemCount
                                        val nextMeta = if (currentCanSkipNext && idx in 0 until count) {
                                            val nextIdx = if (idx + 1 < count) idx + 1 else 0
                                            runCatching { player.getMediaItemAt(nextIdx).metadata }.getOrNull()
                                        } else null
                                        val prevMeta = if (currentCanSkipPrev && idx in 0 until count) {
                                            val prevIdx = if (idx - 1 >= 0) idx - 1 else count - 1
                                            runCatching { player.getMediaItemAt(prevIdx).metadata }.getOrNull()
                                        } else null
                                        dragging = songInfoTransition.beginDrag(
                                            current = currentMediaMetadata,
                                            next = nextMeta,
                                            previous = prevMeta,
                                        )
                                    },
                                    onDragCancel = {
                                        if (dragging) songInfoTransition.cancelDrag()
                                        dragging = false
                                    },
                                    onDragEnd = {
                                        if (!dragging) return@detectHorizontalDragGestures
                                        dragging = false
                                        val width = songInfoTransition.width.coerceAtLeast(1f)
                                        val threshold = width * 0.22f
                                        when {
                                            totalDrag < -threshold -> songInfoTransition.finishDrag(
                                                next = true,
                                                currentMetadata = { currentMediaMetadata },
                                                canSlide = { currentCanSkipNext },
                                                action = { playerConnection.seekToNext() },
                                            )
                                            totalDrag > threshold -> songInfoTransition.finishDrag(
                                                next = false,
                                                currentMetadata = { currentMediaMetadata },
                                                canSlide = { currentCanSkipPrev },
                                                action = { playerConnection.seekToPrevious() },
                                            )
                                            else -> songInfoTransition.cancelDrag()
                                        }
                                    },
                                    onHorizontalDrag = { _, delta ->
                                        if (!dragging) return@detectHorizontalDragGestures
                                        totalDrag += delta
                                        songInfoTransition.dragBy(totalDrag)
                                    },
                                )
                            },
                    ) { itemMeta ->
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = itemMeta.title,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = TextBackgroundColor,
                                modifier = Modifier
                                    .combinedClickable(
                                        enabled = itemMeta.id == mediaMetadata.id,
                                        indication = null,
                                        interactionSource = remember(itemMeta.id) { MutableInteractionSource() },
                                        onClick = {
                                            pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToAlbum(
                                                navController = navController,
                                                bottomSheetState = state,
                                                mediaMetadata = itemMeta,
                                                coroutineScope = infoScope,
                                            )
                                        },
                                        onLongClick = {
                                            val clip = ClipData.newPlainText(
                                                context.getString(R.string.copied_title),
                                                itemMeta.title,
                                            )
                                            clipboardManager.setPrimaryClip(clip)
                                            Toast.makeText(
                                                context,
                                                context.getString(R.string.copied_title),
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                        },
                                    )
                                    .basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, velocity = 30.dp),
                            )

                            Spacer(Modifier.height(4.dp))

                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (itemMeta.explicit) MIcon.Explicit()

                                val visibleArtists = remember(itemMeta.id, itemMeta.artists, currentSongForArtist?.artists) {
                                    val fromMeta = itemMeta.artists.filter { it.name.isNotBlank() }
                                    if (fromMeta.isNotEmpty()) fromMeta
                                    else if (itemMeta.id == mediaMetadata.id) {
                                        currentSongForArtist?.artists.orEmpty()
                                            .filter { it.name.isNotBlank() }
                                            .map { pushkar.chorus.music.models.MediaMetadata.Artist(id = it.id, name = it.name) }
                                    } else emptyList()
                                }
                                if (visibleArtists.isNotEmpty()) {
                                    val fullArtistText = remember(visibleArtists) {
                                        visibleArtists.joinToString(", ") { it.name }
                                    }
                                    val copyAllArtists: () -> Unit = {
                                        val clip = ClipData.newPlainText(
                                            context.getString(R.string.copied_artist),
                                            fullArtistText,
                                        )
                                        clipboardManager.setPrimaryClip(clip)
                                        Toast.makeText(
                                            context,
                                            context.getString(R.string.copied_artist),
                                            Toast.LENGTH_SHORT,
                                        ).show()
                                    }

                                    val artistScrollState = rememberScrollState(0)
                                    LaunchedEffect(itemMeta.id) {
                                        artistScrollState.scrollTo(0)
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(end = 12.dp)
                                            .horizontalScroll(artistScrollState),
                                    ) {
                                        visibleArtists.forEachIndexed { index, artist ->
                                            Text(
                                                text = artist.name,
                                                style = MaterialTheme.typography.titleMedium.copy(
                                                    color = TextBackgroundColor,
                                                    fontSize = 16.sp,
                                                ),
                                                maxLines = 1,
                                                softWrap = false,
                                                modifier = Modifier
                                                    .combinedClickable(
                                                        enabled = itemMeta.id == mediaMetadata.id,
                                                        indication = null,
                                                        interactionSource = remember(artist.id, artist.name) { MutableInteractionSource() },
                                                        onClick = {
                                                            pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToArtist(
                                                                navController = navController,
                                                                bottomSheetState = state,
                                                                artistName = artist.name,
                                                                artistId = artist.id,
                                                                mediaMetadata = itemMeta,
                                                                coroutineScope = infoScope,
                                                            )
                                                        },
                                                        onLongClick = copyAllArtists,
                                                    )
                                                    .padding(vertical = 2.dp),
                                            )
                                            if (index != visibleArtists.lastIndex) {
                                                Text(
                                                    text = ", ",
                                                    style = MaterialTheme.typography.titleMedium.copy(
                                                        color = TextBackgroundColor,
                                                        fontSize = 16.sp,
                                                    ),
                                                    maxLines = 1,
                                                    softWrap = false,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    val shareShape = RoundedCornerShape(
                        topStart = 50.dp, bottomStart = 50.dp,
                        topEnd = 3.dp, bottomEnd = 3.dp
                    )

                    val favShape = RoundedCornerShape(
                        topStart = 3.dp, bottomStart = 3.dp,
                        topEnd = 50.dp, bottomEnd = 50.dp
                    )

                    val middleShape = RoundedCornerShape(3.dp)

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (playerStyle == PlayerStyle.DEFAULT) {
                            val useChrome = LocalDefaultChrome.current
                            val liked = currentSong?.song?.liked == true
                            val defaultBtnTint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White
                            val defaultBtnBg = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.surface1 else Color.White.copy(alpha = 0.16f)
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
                                        .vibrantChrome(useChrome)
                                        .background(defaultDiscFill(useChrome, if (liked) 0.34f else 0.18f)),
                                )
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .border(
                                            width = 0.8.dp,
                                            brush = Brush.verticalGradient(
                                                0f to Color.White.copy(alpha = 0.42f),
                                                1f to Color.White.copy(alpha = 0.14f),
                                            ),
                                            shape = CircleShape,
                                        ),
                                )
                                pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                    liked = liked,
                                    iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.STAR,
                                    iconSize = 22.dp,
                                    likedTint = if (MaterialTheme.isNothingTheme) pushkar.chorus.music.ui.theme.NothingRed else null,
                                    unlikedTint = defaultBtnTint,
                                )
                            }
                            val flowManualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
                            val flowManualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
                            val flowHasVideo by MusicVideoEngine.hasVideo.collectAsState()
                            val flowShownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
                            val isFlowVideoActive = mediaMetadata.id !in flowManualAudioIds &&
                                ((flowHasVideo && flowShownVideoId == mediaMetadata.id) || mediaMetadata.id in flowManualVideoIds)
                            if (!isFlowVideoActive) {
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
                                            .background(defaultBtnBg),
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.swipe),
                                        contentDescription = "Chorus Cues",
                                        tint = defaultBtnTint,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            PlayerMoreMenuButton(
                                mediaMetadata = mediaMetadata,
                                navController = navController,
                                state = state,
                                textButtonColor = defaultBtnBg,
                                iconButtonColor = defaultBtnTint,
                                usePopover = true,
                                popoverSurfaceColor = popoverSurfaceColor,
                                popoverContentColor = popoverContentColor,
                                popoverBorderColor = popoverBorderColor,
                                popoverDividerColor = popoverDividerColor,
                            )
                        } else {
                            val useChrome = LocalDefaultChrome.current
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
                                        .vibrantChrome(useChrome)
                                        .background(defaultDiscFill(useChrome, if (liked) 0.34f else 0.18f)),
                                )
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .border(
                                            width = 0.8.dp,
                                            brush = Brush.verticalGradient(
                                                0f to Color.White.copy(alpha = 0.42f),
                                                1f to Color.White.copy(alpha = 0.14f),
                                            ),
                                            shape = CircleShape,
                                        ),
                                )
                                pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                    liked = liked,
                                    iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.STAR,
                                    iconSize = 22.dp,
                                    likedTint = if (MaterialTheme.isNothingTheme) pushkar.chorus.music.ui.theme.NothingRed else null,
                                    unlikedTint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White,
                                )
                            }

                            val flowManualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
                            val flowManualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
                            val flowHasVideo by MusicVideoEngine.hasVideo.collectAsState()
                            val flowShownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
                            val isFlowVideoActive = mediaMetadata.id !in flowManualAudioIds &&
                                ((flowHasVideo && flowShownVideoId == mediaMetadata.id) || mediaMetadata.id in flowManualVideoIds)
                            if (!isFlowVideoActive) {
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
                                                width = 0.8.dp,
                                                brush = Brush.verticalGradient(
                                                    0f to Color.White.copy(alpha = 0.42f),
                                                    1f to Color.White.copy(alpha = 0.14f),
                                                ),
                                                shape = CircleShape,
                                            ),
                                    )
                                    Icon(
                                        painter = painterResource(R.drawable.swipe),
                                        contentDescription = "Chorus Cues",
                                        tint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }

                            val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
                            PlayerMoreMenuButton(
                                mediaMetadata = mediaMetadata,
                                navController = navController,
                                state = state,
                                textButtonColor = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.surface1 else Color.White.copy(alpha = 0.16f),
                                iconButtonColor = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White,
                                usePopover = true,
                                popoverSurfaceColor = popoverSurfaceColor,
                                popoverContentColor = popoverContentColor,
                                popoverBorderColor = popoverBorderColor,
                                popoverDividerColor = popoverDividerColor,
                                onOpenLyricsOptions = {
                                    menuState.show {
                                        pushkar.chorus.music.ui.menu.LyricsMenu(
                                            lyricsProvider = { currentLyrics },
                                            songProvider = { currentSong?.song },
                                            mediaMetadataProvider = { mediaMetadata },
                                            onDismiss = menuState::dismiss,
                                            onShowOffsetDialog = {
                                                bottomSheetPageState.show {
                                                    ShowOffsetDialog(
                                                        songProvider = { currentSong?.song }
                                                    )
                                                }
                                            }
                                        )
                                    }
                                },
                            )
                        }
                    }
                }
                }

                if (playerStyle == PlayerStyle.DEFAULT) {
                    val stripShown = !showInlineLyrics && !showInlineQueue
                    val stripTopGap by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (stripShown) 14.dp else 4.dp,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = if (pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe) 140 else 240,
                            easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                        ),
                        label = "previewStripTopGap",
                    )
                    val stripBottomGap by androidx.compose.animation.core.animateDpAsState(
                        targetValue = if (stripShown) 10.dp else 0.dp,
                        animationSpec = androidx.compose.animation.core.tween(
                            durationMillis = if (pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe) 140 else 240,
                            easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                        ),
                        label = "previewStripBottomGap",
                    )
                    Spacer(Modifier.height(stripTopGap))
                    DefaultLyricPreviewStrip(
                        positionProvider = { effectivePosition },
                        textColor = TextBackgroundColor,
                        onClick = onToggleInlineLyrics,
                        visible = stripShown,
                    )
                    Spacer(Modifier.height(stripBottomGap))
                } else {
                    Spacer(Modifier.height(if (showInlineLyrics) 4.dp else 16.dp))
                }

                if (isSwitchingVideo || (playbackState == Player.STATE_BUFFERING && effectiveIsPlaying && (sliderPosition
                        ?: effectivePosition) <= 0L)
                ) {
                    if (MaterialTheme.isNothingTheme) {
                        NothingDottedBufferingBar(
                            activeColor = pushkar.chorus.music.ui.theme.NothingRed,
                            inactiveColor = MaterialTheme.nothing.textMuted,
                            modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                        )
                    } else {
                        val useBufferingChrome = LocalDefaultChrome.current
                        val bufferingColor = if (useBufferingChrome) defaultSliderInk() else textButtonColor
                        androidx.compose.foundation.layout.Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .padding(horizontal = PlayerHorizontalPadding + 14.dp)
                                .vibrantChrome(useBufferingChrome),
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp)),
                                color = bufferingColor,
                                trackColor = bufferingColor.copy(alpha = 0.2f)
                            )
                        }
                    }
                } else {
                    val useChrome = LocalDefaultChrome.current
                    val seekValue = (sliderPosition ?: effectivePosition).toFloat()
                    val seekRange = 0f..(if (duration == C.TIME_UNSET) 0f else duration.toFloat())
                    val effectiveSliderActiveColor = if (useChrome) defaultSliderInk() else textButtonColor
                    val seekColors = PlayerSliderColors.getSliderColors(
                        activeColor = effectiveSliderActiveColor,
                        playerBackground = playerBackground,
                        useDarkTheme = useDarkTheme
                    )
                    var latestSeekTarget by remember { mutableStateOf<Long?>(null) }
                    val onSeekChange: (Float) -> Unit = {
                        val targetMs = it.toLong()
                        latestSeekTarget = targetMs
                        onSliderPositionChange(targetMs)
                    }
                    val onSeekFinished: () -> Unit = {
                        val targetMs = latestSeekTarget ?: sliderPosition
                        latestSeekTarget = null
                        targetMs?.let {
                            if (isCasting) {
                                castHandler?.seekTo(it)
                                onLastManualSeekTimeChange(System.currentTimeMillis())
                            } else {
                                playerConnection.player.seekTo(it)
                            }
                            onPositionChange(it)
                        }
                        onSliderPositionChange(null)
                    }

                    Box(modifier = Modifier.vibrantChrome(useChrome)) {
                    if (MaterialTheme.isNothingTheme) {
                        NothingDottedSeekbar(
                            value = seekValue,
                            valueRange = seekRange,
                            onValueChange = onSeekChange,
                            onValueChangeFinished = onSeekFinished,
                            activeColor = MaterialTheme.nothing.textPrimary,
                            inactiveColor = MaterialTheme.nothing.textMuted,
                            thumbColor = pushkar.chorus.music.ui.theme.NothingRed,
                            modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                        )
                    } else when (sliderStyle) {
                        SliderStyle.DEFAULT -> {
                            val defaultSliderState = remember(seekRange) {
                                SliderState(
                                    value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive),
                                    trackRange = seekRange,
                                )
                            }
                            if (!defaultSliderState.isDragging) {
                                defaultSliderState.value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive)
                            }
                            Slider(
                                state = defaultSliderState,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                thumb = {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .background(textButtonColor, CircleShape)
                                    )
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = textButtonColor,
                                    activeTrackColor = textButtonColor,
                                    inactiveTrackColor = textButtonColor.copy(alpha = 0.2f)
                                ),
                                track = { sliderState ->
                                    PlayerSliderTrack(
                                        sliderState = sliderState,
                                        trackHeight = 10.dp,
                                        colors = seekColors
                                    )
                                },
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding).height(48.dp),
                            )
                        }

                        SliderStyle.WAVY -> {
                            if (squigglySlider) {
                                SquigglySlider(
                                    value = seekValue,
                                    valueRange = seekRange,
                                    onValueChange = onSeekChange,
                                    onValueChangeFinished = onSeekFinished,
                                    modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                                    colors = seekColors,
                                    isPlaying = effectiveIsPlaying,
                                )
                            } else {
                                WavySlider(
                                    value = seekValue,
                                    valueRange = seekRange,
                                    onValueChange = onSeekChange,
                                    onValueChangeFinished = onSeekFinished,
                                    colors = seekColors,
                                    modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                                    isPlaying = effectiveIsPlaying
                                )
                            }
                        }

                        SliderStyle.SLIM -> {
                            val trackInteractionSource = remember { MutableInteractionSource() }
                            val isTrackDragged by trackInteractionSource.collectIsDraggedAsState()
                            val isTrackPressed by trackInteractionSource.collectIsPressedAsState()
                            val isTrackActive = isTrackDragged || isTrackPressed

                            val trackHeight by animateDpAsState(
                                targetValue = if (isTrackActive) 10.dp else 6.dp,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "trackHeight"
                            )

                            val slimSliderState = remember(seekRange) {
                                SliderState(
                                    value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive),
                                    trackRange = seekRange,
                                )
                            }
                            if (!slimSliderState.isDragging) {
                                slimSliderState.value = seekValue.coerceIn(seekRange.start, seekRange.endInclusive)
                            }

                            Slider(
                                state = slimSliderState,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                interactionSource = trackInteractionSource,
                                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                                colors = SliderDefaults.colors(
                                    thumbColor = textButtonColor,
                                    activeTrackColor = textButtonColor,
                                    inactiveTrackColor = textButtonColor.copy(alpha = 0.2f)
                                ),
                                track = { sliderState ->
                                    PlayerSliderTrack(
                                        sliderState = sliderState,
                                        trackHeight = trackHeight,
                                        colors = seekColors
                                    )
                                },
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding)
                            )
                        }

                        SliderStyle.CAPSULE -> {
                            CapsuleSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                            )
                        }

                        SliderStyle.WAVEFORM -> {
                            WaveformSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                            )
                        }

                        SliderStyle.DOT_MATRIX -> {
                            DotMatrixSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                            )
                        }

                        SliderStyle.MINIMAL -> {
                            MinimalSlider(
                                value = seekValue,
                                valueRange = seekRange,
                                onValueChange = onSeekChange,
                                onValueChangeFinished = onSeekFinished,
                                colors = seekColors,
                                modifier = Modifier.padding(horizontal = PlayerHorizontalPadding),
                            )
                        }
                    }
                    }
                }
                Spacer(Modifier.height(4.dp))

                val useTimeChrome = LocalDefaultChrome.current
                val timeColor = if (useTimeChrome) defaultBrightRowInk() else TextBackgroundColor
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = PlayerHorizontalPadding + 4.dp)
                            .vibrantChrome(useTimeChrome),
                ) {
                    Text(
                        text = makeTimeString(sliderPosition ?: effectivePosition),
                        style = MaterialTheme.typography.labelMedium,
                        color = timeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    ) {
                        val formatText = remember(currentAudioFormat, currentFormatEntity) {
                            val localAudioFormat = currentAudioFormat
                            val localFormatEntity = currentFormatEntity
                            val codecStr = localAudioFormat?.sampleMimeType?.substringAfter("audio/")?.uppercase()
                                ?: localFormatEntity?.codecs?.uppercase() ?: ""
                            var bitrateStr = ""
                            if (localFormatEntity?.bitrate != null && localFormatEntity.bitrate > 0) {
                                bitrateStr = "${localFormatEntity.bitrate / 1000} kbps"
                            } else if (localAudioFormat?.bitrate != null && localAudioFormat.bitrate > 0) {
                                bitrateStr = "${localAudioFormat.bitrate / 1000} kbps"
                            }
                            listOf(codecStr, bitrateStr).filter { it.isNotEmpty() }.joinToString(" \u2022 ")
                        }

                        val isBuffering =
                            playbackState == androidx.media3.common.Player.STATE_BUFFERING && effectiveIsPlaying

                        val shouldShowCodecBox =
                            showCodecOnPlayer && (formatText.isNotEmpty() || isBuffering)
                        if (sleepTimerEnabled || shouldShowCodecBox) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(TextBackgroundColor.copy(alpha = 0.08f))
                                    .border(
                                        width = 0.5.dp,
                                        color = TextBackgroundColor.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .clickable(enabled = sleepTimerEnabled) {
                                        showSleepTimerDialog = true
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                val codecBoxState = when {
                                    sleepTimerEnabled -> 0
                                    isBuffering -> 2
                                    else -> 3
                                }
                                AnimatedContent(
                                    targetState = codecBoxState,
                                    transitionSpec = {
                                        fadeIn(animationSpec = tween(300)) togetherWith fadeOut(
                                            animationSpec = tween(
                                                300
                                            )
                                        )
                                    },
                                    label = "QualityTimerSwitcher"
                                ) { state ->
                                    when (state) {
                                        0 -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.sleep_timer),
                                                    contentDescription = null,
                                                    tint = TextBackgroundColor.copy(alpha = 0.8f),
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Text(
                                                    text = makeTimeString(sleepTimerTimeLeft.coerceAtLeast(0)),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 1.5.sp
                                                    ),
                                                    color = TextBackgroundColor.copy(alpha = 0.8f),
                                                    maxLines = 1,
                                                )
                                            }
                                        }

                                        2 -> {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                androidx.compose.material3.CircularProgressIndicator(
                                                    modifier = Modifier.size(10.dp),
                                                    color = TextBackgroundColor.copy(alpha = 0.8f),
                                                    strokeWidth = 1.5.dp
                                                )
                                                Text(
                                                    text = stringResource(R.string.loading),
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        letterSpacing = 1.sp
                                                    ),
                                                    color = TextBackgroundColor.copy(alpha = 0.8f),
                                                    maxLines = 1,
                                                )
                                            }
                                        }

                                        3 -> {
                                            Text(
                                                text = formatText,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    letterSpacing = 1.sp,
                                                    fontSize = 10.sp
                                                ),
                                                color = TextBackgroundColor.copy(alpha = 0.8f),
                                                maxLines = 1,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = if (duration != C.TIME_UNSET) makeTimeString(duration) else "",
                        style = if (MaterialTheme.isNothingTheme) NothingTextStyles.monoTimer else MaterialTheme.typography.labelMedium,
                        color = TextBackgroundColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.End,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(24.dp))

                PlayerTransportControls(
                    playerStyle = playerStyle,
                    playbackState = playbackState,
                    effectiveIsPlaying = effectiveIsPlaying,
                    isCasting = isCasting,
                    castIsPlaying = castIsPlaying,
                    castHandler = castHandler,
                    canSkipPrevious = canSkipPrevious,
                    canSkipNext = canSkipNext,
                    repeatMode = repeatMode,
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    sideButtonContainerColor = sideButtonContainerColor,
                    sideButtonContentColor = sideButtonContentColor,
                    isFullScreen = isFullScreen,
                    showInlineLyrics = showInlineLyrics,
                    showInlineQueue = showInlineQueue,
                    sleepTimerEnabled = sleepTimerEnabled,
                    sleepTimerTimeLeft = sleepTimerTimeLeft,
                    onToggleInlineLyrics = onToggleInlineLyrics,
                    onToggleInlineQueue = onToggleInlineQueue,
                    onOpenAudioOutput = onOpenAudioOutput,
                    onOpenSleepTimer = onOpenSleepTimer,
                )
}

@Composable
private fun PlayerTransportControls(
    playerStyle: PlayerStyle,
    playbackState: Int,
    effectiveIsPlaying: Boolean,
    isCasting: Boolean,
    castIsPlaying: Boolean,
    castHandler: pushkar.chorus.music.playback.CastConnectionHandler?,
    canSkipPrevious: Boolean,
    canSkipNext: Boolean,
    repeatMode: Int,
    textButtonColor: Color,
    iconButtonColor: Color,
    sideButtonContainerColor: Color,
    sideButtonContentColor: Color,
    isFullScreen: Boolean,
    showInlineLyrics: Boolean,
    showInlineQueue: Boolean,
    sleepTimerEnabled: Boolean,
    sleepTimerTimeLeft: Long,
    onToggleInlineLyrics: () -> Unit,
    onToggleInlineQueue: () -> Unit,
    onOpenAudioOutput: () -> Unit,
    onOpenSleepTimer: () -> Unit,
) {
                val playerConnection = LocalPlayerConnection.current ?: return

                AnimatedVisibility(
                    visible = !isFullScreen,
                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
                    exit = shrinkVertically(shrinkTowards = Alignment.Top) + slideOutVertically(targetOffsetY = { it }) + fadeOut()
                ) {
                    Column {

                        Row(
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = PlayerHorizontalPadding)
                        ) {
                            val backInteractionSource = remember { MutableInteractionSource() }
                            val nextInteractionSource = remember { MutableInteractionSource() }
                            val playPauseInteractionSource = remember { MutableInteractionSource() }

                            val isPlayPausePressed by playPauseInteractionSource.collectIsPressedAsState()
                            val isBackPressed by backInteractionSource.collectIsPressedAsState()
                            val isNextPressed by nextInteractionSource.collectIsPressedAsState()

                            val playPauseScale by animateFloatAsState(
                                targetValue = if (isPlayPausePressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "playPauseScale"
                            )

                            val backButtonScale by animateFloatAsState(
                                targetValue = if (isBackPressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "backButtonScale"
                            )

                            val nextButtonScale by animateFloatAsState(
                                targetValue = if (isNextPressed) 0.9f else 1f,
                                animationSpec = spring(dampingRatio = 0.6f, stiffness = 500f),
                                label = "nextButtonScale"
                            )

                            if (playerStyle == PlayerStyle.DEFAULT) {
                                val skipTint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White
                                IconButton(
                                    onClick = playerConnection::seekToPrevious,
                                    enabled = canSkipPrevious,
                                    interactionSource = backInteractionSource,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .graphicsLayer { scaleX = backButtonScale; scaleY = backButtonScale }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_previous),
                                        contentDescription = null,
                                        tint = skipTint.copy(alpha = if (canSkipPrevious) 1f else 0.4f),
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            } else {
                                val isNothingSkip = MaterialTheme.isNothingTheme
                                val useSideChrome = LocalDefaultChrome.current && sideButtonContentColor == Color.White && !isNothingSkip
                                FilledIconButton(
                                    onClick = playerConnection::seekToPrevious,
                                    enabled = canSkipPrevious,
                                    shape = CircleShape,
                                    interactionSource = backInteractionSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = when {
                                            isNothingSkip -> MaterialTheme.nothing.surface1
                                            useSideChrome -> defaultDiscFill(true, 0.18f)
                                            else -> sideButtonContainerColor
                                        },
                                        contentColor = if (isNothingSkip) MaterialTheme.nothing.textPrimary else sideButtonContentColor,
                                    ),
                                    modifier = Modifier
                                        .size(68.dp)
                                        .graphicsLayer { scaleX = backButtonScale; scaleY = backButtonScale }
                                        .vibrantChrome(useSideChrome)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_previous),
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            val cookieIndent by animateFloatAsState(
                                targetValue = if (effectiveIsPlaying) 0.08f else 0f,
                                animationSpec = tween(durationMillis = 300, easing = LinearEasing),
                                label = "cookieIndent",
                            )

                            val playPauseAction: () -> Unit = {
                                if (isCasting) {
                                    if (castIsPlaying) {
                                        castHandler?.pause()
                                    } else {
                                        castHandler?.play()
                                    }
                                } else if (playbackState == STATE_ENDED) {
                                    playerConnection.player.seekTo(0, 0)
                                    playerConnection.player.playWhenReady = true
                                } else {
                                    playerConnection.togglePlayPause()
                                }
                            }

                            if (playerStyle == PlayerStyle.DEFAULT) {
                                DefaultPlayPauseButton(
                                    effectiveIsPlaying = effectiveIsPlaying,
                                    isBuffering = playbackState == Player.STATE_BUFFERING,
                                    interactionSource = playPauseInteractionSource,
                                    onClick = playPauseAction
                                )
                            } else {
                                val rotation = if (effectiveIsPlaying) {
                                    val infiniteTransition = rememberInfiniteTransition(label = "rotation")
                                    infiniteTransition.animateFloat(
                                        initialValue = 0f,
                                        targetValue = 360f,
                                        animationSpec = infiniteRepeatable(
                                            animation = tween(8000, easing = LinearEasing),
                                            repeatMode = RepeatMode.Restart
                                        ),
                                        label = "rotation"
                                    ).value
                                } else {
                                    0f
                                }
                                val cookieShape = remember(cookieIndent, rotation) {
                                    if (cookieIndent > 0f) WavyShape(9, cookieIndent, rotation) else null
                                }

                                FilledIconButton(
                                    onClick = playPauseAction,
                                    shape = cookieShape ?: CircleShape,
                                    interactionSource = playPauseInteractionSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = textButtonColor,
                                        contentColor = iconButtonColor,
                                    ),
                                    modifier = Modifier
                                        .size(84.dp)
                                        .then(
                                            if (MaterialTheme.isNothingTheme && effectiveIsPlaying && cookieShape == null) {
                                                Modifier
                                                    .border(2.dp, pushkar.chorus.music.ui.theme.NothingRed, CircleShape)
                                                    .padding(3.dp)
                                            } else {
                                                Modifier
                                            }
                                        )
                                        .graphicsLayer { scaleX = playPauseScale; scaleY = playPauseScale }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        if (playbackState == Player.STATE_BUFFERING && effectiveIsPlaying) {
                                            androidx.compose.material3.CircularProgressIndicator(
                                                color = iconButtonColor,
                                                modifier = Modifier.size(36.dp),
                                                strokeWidth = 3.dp
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(
                                                    if (effectiveIsPlaying) R.drawable.pause else R.drawable.play
                                                ),
                                                contentDescription = if (effectiveIsPlaying) stringResource(R.string.pause) else stringResource(
                                                    R.string.play
                                                ),
                                                modifier = Modifier.size(36.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(24.dp))

                            if (playerStyle == PlayerStyle.DEFAULT) {
                                val skipTint = if (MaterialTheme.isNothingTheme) MaterialTheme.nothing.textPrimary else Color.White
                                IconButton(
                                    onClick = playerConnection::seekToNext,
                                    enabled = canSkipNext,
                                    interactionSource = nextInteractionSource,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .graphicsLayer { scaleX = nextButtonScale; scaleY = nextButtonScale }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_next),
                                        contentDescription = null,
                                        tint = skipTint.copy(alpha = if (canSkipNext) 1f else 0.4f),
                                        modifier = Modifier.size(36.dp)
                                    )
                                }
                            } else {
                                val isNothingSkip = MaterialTheme.isNothingTheme
                                val useSideChrome = LocalDefaultChrome.current && sideButtonContentColor == Color.White && !isNothingSkip
                                FilledIconButton(
                                    onClick = playerConnection::seekToNext,
                                    enabled = canSkipNext,
                                    shape = CircleShape,
                                    interactionSource = nextInteractionSource,
                                    colors = IconButtonDefaults.filledIconButtonColors(
                                        containerColor = when {
                                            isNothingSkip -> MaterialTheme.nothing.surface1
                                            useSideChrome -> defaultDiscFill(true, 0.18f)
                                            else -> sideButtonContainerColor
                                        },
                                        contentColor = if (isNothingSkip) MaterialTheme.nothing.textPrimary else sideButtonContentColor,
                                    ),
                                    modifier = Modifier
                                        .size(68.dp)
                                        .graphicsLayer { scaleX = nextButtonScale; scaleY = nextButtonScale }
                                        .vibrantChrome(useSideChrome)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_next),
                                        contentDescription = null,
                                        modifier = Modifier.size(32.dp)
                                    )
                                }
                            }
                        }

                        if (playerStyle == PlayerStyle.DEFAULT) {
                            Spacer(Modifier.height(16.dp))
                            DefaultPlayerBottomBar(
                                showInlineLyrics = showInlineLyrics,
                                showInlineQueue = showInlineQueue,
                                repeatMode = repeatMode,
                                onToggleLyrics = onToggleInlineLyrics,
                                onToggleQueue = onToggleInlineQueue,
                                onOpenAudioOutput = onOpenAudioOutput,
                                sleepTimerEnabled = sleepTimerEnabled,
                                sleepTimerTimeLeft = sleepTimerTimeLeft,
                                onOpenSleepTimer = onOpenSleepTimer,
                            )
                        }
                    }
                }
}
