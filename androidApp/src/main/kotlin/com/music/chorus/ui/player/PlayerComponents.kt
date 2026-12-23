@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.content.Context
import pushkar.chorus.music.ui.utils.rememberIsForeground
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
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
                val audioManager = remember(context) {
                    context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                }
                val activeDeviceName = remember(audioManager) {
                    val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS).orEmpty()
                    devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                    }?.productName?.toString()?.takeIf { it.isNotBlank() } ?: "This phone"
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = if (isNothing || useChrome) rowInk.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(13.dp).vibrantChrome(useChrome),
                        )
                        Text(
                            text = activeDeviceName,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isNothing || useChrome) rowInk.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.vibrantChrome(useChrome),
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        IconButton(
                            onClick = onOpenAudioOutput,
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Headphones,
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
internal fun DefaultInlineQueue(
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    modifier: Modifier = Modifier,
    onScrollHideDeck: () -> Unit = {},
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val context = LocalContext.current

    val queueTitle by playerConnection.queueTitle.collectAsState()
    val queueWindows by playerConnection.queueWindows.collectAsState()
    val automix by playerConnection.service.automixItems.collectAsState()
    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()
    val isPlaying by playerConnection.isPlaying.collectAsState()

    val mutableQueueWindows = remember { mutableStateListOf<Timeline.Window>() }
    val queueLength = remember(queueWindows) {
        queueWindows.sumOf { it.mediaItem.metadata?.duration ?: 0 }
    }
    val currentPlayingUid = remember(currentWindowIndex, queueWindows) {
        if (currentWindowIndex in queueWindows.indices) queueWindows[currentWindowIndex].uid else null
    }

    var locked by rememberSaveable { mutableStateOf(false) }
    val (djMixEnabled, onDjMixEnabledChange) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }
    if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    val listState = rememberLazyListState()
    var isAutoScrolling by remember { mutableStateOf(false) }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress && !isAutoScrolling && mutableQueueWindows.size > 1) {
            onScrollHideDeck()
        }
    }
    var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = listState,
    ) { from, to ->
        val currentDragInfo = dragInfo
        dragInfo = if (currentDragInfo == null) {
            from.index to to.index
        } else {
            currentDragInfo.first to to.index
        }
        if (mutableQueueWindows.isNotEmpty()) {
            val safeFrom = from.index.coerceIn(0, mutableQueueWindows.lastIndex)
            val safeTo = to.index.coerceIn(0, mutableQueueWindows.lastIndex)
            mutableQueueWindows.move(safeFrom, safeTo)
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                if (queueWindows.isNotEmpty()) {
                    val safeFrom = from.coerceIn(0, queueWindows.lastIndex)
                    val safeTo = to.coerceIn(0, queueWindows.lastIndex)
                    if (!playerConnection.player.shuffleModeEnabled) {
                        playerConnection.player.moveMediaItem(safeFrom, safeTo)
                    } else {
                        playerConnection.player.setShuffleOrder(
                            DefaultShuffleOrder(
                                queueWindows.map { it.firstPeriodIndex }
                                    .toMutableList()
                                    .move(safeFrom, safeTo)
                                    .toIntArray(),
                                System.currentTimeMillis()
                            )
                        )
                    }
                }
                dragInfo = null
            }
        }
    }

    LaunchedEffect(queueWindows, reorderableState.isAnyItemDragging) {
        if (reorderableState.isAnyItemDragging) return@LaunchedEffect
        val currentUids = mutableQueueWindows.map { it.uid }
        val targetUids = queueWindows.map { it.uid }
        if (currentUids != targetUids) {
            mutableQueueWindows.clear()
            mutableQueueWindows.addAll(queueWindows)
        }
    }

    LaunchedEffect(currentWindowIndex, queueWindows.size) {
        if (currentWindowIndex !in queueWindows.indices) return@LaunchedEffect
        val visibleItems = listState.layoutInfo.visibleItemsInfo
        if (visibleItems.isEmpty()) return@LaunchedEffect
        val isVisible = visibleItems.any { it.index == currentWindowIndex }
        if (!isVisible) {
            try {
                isAutoScrolling = true
                listState.animateScrollToItem(currentWindowIndex)
            } finally {
                isAutoScrolling = false
            }
        }
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()
    var dismissJob by remember { mutableStateOf<Job?>(null) }

    val queueIsNothing = MaterialTheme.isNothingTheme
    val queueNothingTokens = MaterialTheme.nothing
    val queueInk = if (queueIsNothing) queueNothingTokens.textPrimary else Color.White
    val queueSubInk = if (queueIsNothing) queueNothingTokens.textSecondary else Color.White.copy(alpha = 0.68f)
    val queueCheckMark = if (queueIsNothing) queueNothingTokens.canvas else Color.Black
    val queueHighlight = if (queueIsNothing) queueNothingTokens.surface2 else Color.White.copy(alpha = 0.16f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = PlayerHorizontalPadding, vertical = 10.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                if (inSelectMode) {
                    IconButton(onClick = onExitSelectionMode, modifier = Modifier.size(36.dp)) {
                        Icon(
                            painter = painterResource(R.drawable.close),
                            contentDescription = null,
                            tint = queueInk,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = pluralStringResource(R.plurals.n_selected, selection.size, selection.size),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = queueInk,
                        modifier = Modifier.weight(1f)
                    )
                    Checkbox(
                        checked = selection.size == mutableQueueWindows.size && mutableQueueWindows.isNotEmpty(),
                        onCheckedChange = { checked ->
                            selection.clear()
                            if (checked) {
                                selection.addAll(mutableQueueWindows.map { it.mediaItem.mediaId })
                            }
                        },
                        colors = CheckboxDefaults.colors(
                            checkedColor = queueInk,
                            checkmarkColor = queueCheckMark,
                            uncheckedColor = queueSubInk
                        )
                    )
                    IconButton(
                        enabled = selection.isNotEmpty(),
                        onClick = {
                            val selectedItems = mutableQueueWindows
                                .filter { it.mediaItem.mediaId in selection }
                                .mapNotNull { it.mediaItem.metadata }
                            if (selectedItems.isNotEmpty()) {
                                menuState.show {
                                    SelectionMediaMetadataMenu(
                                        songSelection = selectedItems,
                                        onDismiss = menuState::dismiss,
                                        clearAction = onExitSelectionMode,
                                        currentItems = emptyList()
                                    )
                                }
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null,
                            tint = if (selection.isNotEmpty()) queueInk else queueInk.copy(alpha = 0.4f),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                } else {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = queueTitle?.takeIf { it.isNotBlank() } ?: stringResource(R.string.queue),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = queueInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (queueWindows.isNotEmpty()) {
                            Text(
                                text = "${pluralStringResource(R.plurals.n_song, queueWindows.size, queueWindows.size)} • ${makeTimeString(queueLength * 1000L)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = queueSubInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    var showMixDialog by remember { mutableStateOf(false) }
                    val (_, onDjMixPickBestChange) = rememberPreference(
                        pushkar.chorus.music.constants.DjMixPickBestKey,
                        defaultValue = true,
                    )
                    Surface(
                        onClick = {
                            if (djMixEnabled) onDjMixEnabledChange(false) else showMixDialog = true
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = if (djMixEnabled) {
                            if (queueIsNothing) NothingRed else Color.White
                        } else if (queueIsNothing) {
                            queueNothingTokens.surface1
                        } else {
                            Color.White.copy(alpha = 0.14f)
                        },
                        modifier = Modifier.padding(end = 6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.equalizer),
                                contentDescription = null,
                                tint = when {
                                    djMixEnabled && queueIsNothing -> Color.White
                                    djMixEnabled -> Color.Black
                                    else -> queueInk
                                },
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = if (queueIsNothing) {
                                    if (djMixEnabled) "MIX · ON" else "MIX"
                                } else {
                                    if (djMixEnabled) "Mix · On" else "Mix"
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = when {
                                    djMixEnabled && queueIsNothing -> Color.White
                                    djMixEnabled -> Color.Black
                                    else -> queueInk
                                },
                                maxLines = 1,
                            )
                        }
                    }
                    if (showMixDialog) {
                        pushkar.chorus.music.ui.component.MixStartDialog(
                            onDismiss = { showMixDialog = false },
                            onStart = { best ->
                                showMixDialog = false
                                onDjMixPickBestChange(best)
                                onDjMixEnabledChange(true)
                            },
                        )
                    }
                    IconButton(
                        onClick = { locked = !locked },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            painter = painterResource(if (locked) R.drawable.lock else R.drawable.lock_open),
                            contentDescription = null,
                            tint = if (locked) queueInk else queueSubInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            LazyColumn(
                state = listState,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(vertical = 8.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Transparent,
                                0.05f to Color.Black,
                                0.95f to Color.Black,
                                1f to Color.Transparent
                            ),
                            blendMode = BlendMode.DstIn
                        )
                    }
            ) {
                itemsIndexed(
                    items = mutableQueueWindows,
                    key = { _, item -> item.uid.toString() }
                ) { index, window ->
                    ReorderableItem(
                        state = reorderableState,
                        key = window.uid.toString(),
                    ) {
                        val currentItem by rememberUpdatedState(window)
                        val meta = window.mediaItem.metadata
                        val isCurrent = window.uid == currentPlayingUid
                        val dismissBoxState = rememberSwipeToDismissBoxState(
                            positionalThreshold = { totalDistance -> totalDistance * 0.5f }
                        )
                        var processedDismiss by remember { mutableStateOf(false) }

                        LaunchedEffect(dismissBoxState.currentValue) {
                            val dv = dismissBoxState.currentValue
                            if (!processedDismiss && (dv == SwipeToDismissBoxValue.StartToEnd || dv == SwipeToDismissBoxValue.EndToStart)) {
                                processedDismiss = true
                                playerConnection.player.removeMediaItem(currentItem.firstPeriodIndex)
                                dismissJob?.cancel()
                                dismissJob = coroutineScope.launch {
                                    val result = snackbarHostState.showSnackbar(
                                        message = context.getString(
                                            R.string.removed_song_from_playlist,
                                            currentItem.mediaItem.metadata?.title ?: ""
                                        ),
                                        actionLabel = context.getString(R.string.undo),
                                        duration = SnackbarDuration.Short
                                    )
                                    if (result == SnackbarResult.ActionPerformed) {
                                        playerConnection.player.addMediaItem(currentItem.mediaItem)
                                        playerConnection.player.moveMediaItem(
                                            mutableQueueWindows.size,
                                            currentItem.firstPeriodIndex
                                        )
                                    }
                                }
                            }
                            if (dv == SwipeToDismissBoxValue.Settled) {
                                processedDismiss = false
                            }
                        }

                        val rowBgColor by animateColorAsState(
                            targetValue = if (isCurrent) queueHighlight else Color.Transparent,
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                            label = "queueRowHighlight",
                        )
                        val rowContent: @Composable () -> Unit = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(rowBgColor)
                                    .combinedClickable(
                                        onClick = {
                                            if (inSelectMode) {
                                                val id = window.mediaItem.mediaId
                                                if (id in selection) selection.remove(id) else selection.add(id)
                                            } else if (isCurrent) {
                                                playerConnection.player.togglePlayPause()
                                            } else {
                                                playerConnection.player.seekToDefaultPosition(window.firstPeriodIndex)
                                                playerConnection.player.playWhenReady = true
                                            }
                                        },
                                        onLongClick = {
                                            if (!inSelectMode) {
                                                inSelectMode = true
                                                selection.add(window.mediaItem.mediaId)
                                            }
                                        }
                                    )
                                    .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                AsyncImage(
                                    model = meta?.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = meta?.title ?: window.mediaItem.mediaMetadata.title?.toString().orEmpty(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = queueInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = meta?.artists?.joinToString { it.name }.orEmpty(),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = queueSubInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (inSelectMode) {
                                    Checkbox(
                                        checked = window.mediaItem.mediaId in selection,
                                        onCheckedChange = { checked ->
                                            val id = window.mediaItem.mediaId
                                            if (checked) selection.add(id) else selection.remove(id)
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = queueInk,
                                            checkmarkColor = queueCheckMark,
                                            uncheckedColor = queueSubInk
                                        )
                                    )
                                } else {
                                    if (meta != null) {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    QueueMenu(
                                                        mediaMetadata = meta,
                                                        navController = navController,
                                                        playerBottomSheetState = playerBottomSheetState,
                                                        onShowDetailsDialog = {
                                                            bottomSheetPageState.show {
                                                                ShowMediaInfo(window.mediaItem.mediaId)
                                                            }
                                                        },
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null,
                                                tint = queueSubInk,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    if (!locked) {
                                        IconButton(
                                            onClick = { },
                                            modifier = Modifier
                                                .size(34.dp)
                                                .draggableHandle()
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.drag_handle),
                                                contentDescription = null,
                                                tint = queueSubInk,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (locked) {
                            rowContent()
                        } else {
                            SwipeToDismissBox(
                                state = dismissBoxState,
                                backgroundContent = {},
                            ) {
                                rowContent()
                            }
                        }
                    }
                }

                if (automix.isNotEmpty()) {
                    item(key = "default_automix_header") {
                        Text(
                            text = stringResource(R.string.automix),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = queueInk,
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
                        )
                    }
                    itemsIndexed(
                        items = automix,
                        key = { idx, item -> "automix_${idx}_${item.mediaId}" }
                    ) { index, item ->
                        val meta = item.metadata
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    playerConnection.service.playNextAutomix(item, index)
                                }
                                .padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                        ) {
                            AsyncImage(
                                model = meta?.thumbnailUrl,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(8.dp))
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = meta?.title ?: item.mediaMetadata.title?.toString().orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = queueInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = meta?.artists?.joinToString { it.name }.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = queueSubInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (meta != null) {
                                IconButton(
                                    onClick = {
                                        menuState.show {
                                            QueueMenu(
                                                mediaMetadata = meta,
                                                navController = navController,
                                                playerBottomSheetState = playerBottomSheetState,
                                                onShowDetailsDialog = {
                                                    bottomSheetPageState.show {
                                                        ShowMediaInfo(item.mediaId)
                                                    }
                                                },
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert),
                                        contentDescription = null,
                                        tint = queueSubInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier.align(Alignment.BottomCenter)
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
    modifier: Modifier = Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val isOverlayOpen = collapseProgress() > 0.5f
    val headerScope = rememberCoroutineScope()
    val swipeOffset = remember { Animatable(0f) }
    var skipDirection by remember { mutableIntStateOf(1) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PlayerHorizontalPadding, vertical = 8.dp)
    ) {
        if (showThumbnail) {
            Crossfade(
                targetState = mediaMetadata.thumbnailUrl,
                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
                label = "morphHeaderThumb",
            ) { thumbUrl ->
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
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
                        initialOffsetX = { (it * 0.45f * dir).toInt() },
                    ) + fadeIn(tween(durationMillis = 220)))
                        .togetherWith(
                            slideOutHorizontally(
                                animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
                                targetOffsetX = { (-it * 0.45f * dir).toInt() },
                            ) + fadeOut(tween(durationMillis = 180))
                        )
                        .using(SizeTransform(clip = false))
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 2000, velocity = 30.dp),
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
                                modifier = if (!isOverlayOpen) {
                                    Modifier.clickable {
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
                    .background(if (isNothing) nothingTokens.surface1 else buttonBg)
                    .then(
                        if (isNothing) Modifier.border(nothingTokens.borderWidth, nothingTokens.border, CircleShape)
                        else Modifier
                    )
                    .clickable(onClick = playerConnection::toggleLike),
            ) {
                Icon(
                    painter = painterResource(
                        if (liked) R.drawable.favorite else R.drawable.favorite_border
                    ),
                    contentDescription = null,
                    tint = if (isNothing) {
                        if (liked) nothingTokens.accentRed else nothingTokens.textPrimary
                    } else buttonTint,
                    modifier = Modifier.size(20.dp)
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
                    .clickable(onClick = playerConnection::toggleLike),
            ) {
                Box(
                    Modifier
                        .matchParentSize()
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
                Icon(
                    imageVector = if (liked) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = null,
                    tint = if (isNothing) {
                        if (liked) nothingTokens.accentRed else nothingTokens.textPrimary
                    } else {
                        Color.White
                    },
                    modifier = Modifier.size(22.dp)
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
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isNothing) nothingTokens.surface1 else buttonBg)
                        .then(
                            if (isNothing) Modifier.border(nothingTokens.borderWidth, nothingTokens.border, CircleShape)
                            else Modifier
                        )
                        .clickable {
                            state.collapseSoft()
                            navController.navigate("music_flow")
                        },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.swipe),
                        contentDescription = "Music Flow",
                        tint = if (isNothing) nothingTokens.textPrimary else buttonTint,
                        modifier = Modifier.size(20.dp),
                    )
                }
            } else {
                val useChrome = LocalDefaultChrome.current
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable {
                            state.collapseSoft()
                            navController.navigate("music_flow")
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
                        painter = painterResource(R.drawable.swipe),
                        contentDescription = "Music Flow",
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

@Composable
internal fun DefaultLyricPreviewStrip(
    positionProvider: () -> Long,
    textColor: Color,
    onClick: () -> Unit,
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

    val parsedLines = remember(raw, convertedSyllable, convertedSynced, trackDurationMs) {
        if (raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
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
    val isSynced = remember(parsedLines) { parsedLines.any { it.timeMs > 0L } }
    val offsetMs = (currentSong?.song?.lyricsOffset ?: 0).toLong()

    val clock = remember { mutableLongStateOf(positionProvider()) }
    val lyricClock = remember { LyricClock(positionProvider()) }
    var lastPos by remember { mutableLongStateOf(positionProvider()) }
    var lastSampledAt by remember { mutableStateOf(0.0) }
    var discontinuity by remember { mutableLongStateOf(0L) }
    val latestPositionProvider by rememberUpdatedState(positionProvider)
    val latestIsPlaying by rememberUpdatedState(isPlaying)

    val isForeground = rememberIsForeground()
    LaunchedEffect(parsedLines, isSynced, isForeground) {
        if (!isSynced || !isForeground) return@LaunchedEffect
        lastSampledAt = 0.0
        while (isActive) {
            withFrameNanos { frameNanos ->
                val providedPos = latestPositionProvider()
                val directPos = playerConnection.player.currentPosition
                val basePos = if (kotlin.math.abs(directPos - providedPos) < 2_000L) directPos else providedPos
                val rawPos = basePos + offsetMs
                val sysNanos = System.nanoTime()
                val nowNanos = if (kotlin.math.abs(sysNanos - frameNanos) < 250_000_000L) frameNanos else sysNanos
                val nowMs = nowNanos / 1_000_000.0
                val isJump = kotlin.math.abs(rawPos - lastPos) > 1_000L || rawPos < lastPos - 50L
                if (lastSampledAt == 0.0 || isJump || (nowMs - lastSampledAt >= 250.0 && rawPos != lastPos)) {
                    if (isJump) discontinuity++
                    lastPos = rawPos
                    lastSampledAt = nowMs
                }
                clock.longValue = lyricClock.frame(
                    nowMs = nowMs,
                    reading = LyricClockReading(
                        positionMs = lastPos,
                        sampledAtMs = lastSampledAt,
                        discontinuity = discontinuity,
                        isPlaying = latestIsPlaying,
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
    val currentLine = parsedLines.getOrNull(activeIndex)
    val instrumental = isSynced && (currentLine == null || currentLine.isGap)
    val rawFallbackText = when {
        parsedLines.isEmpty() -> when (lyricsAvailability) {
            is LyricsAvailability.Checking -> "Loading lyrics…"
            else -> "Lyrics"
        }
        !isSynced -> parsedLines.firstOrNull { !it.isGap }?.text ?: "Lyrics"
        instrumental -> "Instrumental"
        else -> currentLine!!.text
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
    val songId = currentSong?.song?.id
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
    LaunchedEffect(previewSlots, translationActive, targetLanguage) {
        if (!translationActive || previewSlots.isEmpty()) {
            translatedMap = emptyMap()
            return@LaunchedEffect
        }
        if (cachedTranslatedMap != null) {
            translatedMap = cachedTranslatedMap
            return@LaunchedEffect
        }
        translatedMap = LyricsUtils.translateBatch(previewSlots, targetLanguage)?.mainLines ?: emptyMap()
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
    LaunchedEffect(previewSlots, effectiveRomanization, translationActive) {
        if (translationActive || !effectiveRomanization || previewSlots.isEmpty()) {
            romanizedMap = emptyMap()
            return@LaunchedEffect
        }
        if (cachedRomanizedMap != null) {
            romanizedMap = cachedRomanizedMap
            return@LaunchedEffect
        }
        romanizedMap = LyricsUtils.romanizeBatch(previewSlots)?.mainLines ?: emptyMap()
    }

    val fallbackText = when {
        targetLineIndex < 0 -> rawFallbackText
        translationActive -> translatedMap[targetLineIndex]?.takeIf { it.isNotBlank() } ?: rawFallbackText
        effectiveRomanization -> romanizedMap[targetLineIndex]?.takeIf { it.isNotBlank() } ?: rawFallbackText
        else -> rawFallbackText
    }
    val showNoteIcon = instrumental || !isSynced || parsedLines.isEmpty()
    val stripRtl = remember(fallbackText) {
        var rtl = 0
        var ltr = 0
        for (ch in fallbackText) {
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
    val unsyncedLabel = if (!isSynced && parsedLines.isNotEmpty()) "Open lyrics" else fallbackText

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
            .height(32.dp)
            .padding(horizontal = PlayerHorizontalPadding)
            .additiveChrome(LocalDefaultChrome.current)
            .clickable(onClick = onClick)
    ) {
        if (showNoteIcon) {
            Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = textColor.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        AnimatedContent(
            targetState = previewIndex,
            contentAlignment = Alignment.CenterStart,
            transitionSpec = {
                val duration = 340
                slideInVertically(
                    animationSpec = tween(duration, easing = FastOutSlowInEasing)
                ) { height -> (height * 0.35f).toInt() }
                    .togetherWith(
                        fadeOut(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                            slideOutVertically(
                                animationSpec = tween(duration, easing = FastOutSlowInEasing)
                            ) { height -> -(height * 0.35f).toInt() }
                    )
                    .using(
                        SizeTransform(
                            clip = false,
                            sizeAnimationSpec = { _, _ -> tween(duration, easing = FastOutSlowInEasing) }
                        )
                    )
            },
            modifier = Modifier.weight(1f, fill = false),
            label = "DefaultLyricPreviewStrip"
        ) { itemIndex ->
            val lineItem = parsedLines.getOrNull(itemIndex)
            val itemInstrumental = isSynced && (lineItem == null || lineItem.isGap)
            val lineText = when {
                parsedLines.isEmpty() -> fallbackText
                !isSynced -> unsyncedLabel
                itemInstrumental -> "Instrumental"
                translationActive -> translatedMap[itemIndex]?.takeIf { it.isNotBlank() } ?: lineItem?.text ?: fallbackText
                effectiveRomanization -> romanizedMap[itemIndex]?.takeIf { it.isNotBlank() } ?: lineItem?.text ?: fallbackText
                else -> lineItem?.text ?: fallbackText
            }
            val swept = if (isSynced && !itemInstrumental && lineItem?.isWordSynced == true) {
                if (lineText == lineItem.text) {
                    lineItem
                } else {
                    remember(lineItem, lineText) {
                        lineItem.copy(
                            text = lineText,
                            words = listOf(
                                LyricWord(
                                    lineItem.words.first().startMs,
                                    lineItem.words.last().endMs,
                                    lineText,
                                )
                            ),
                            timingSource = lineItem,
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
                    glowAlpha = if (itemIndex == previewIndex) 0.62f else 0f,
                    glowLayerOutset = 10.dp,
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
                    color = if (itemInstrumental) textColor.copy(alpha = 0.55f) else textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.graphicsLayer {
                        if (!itemInstrumental) alpha = lineAlpha()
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
