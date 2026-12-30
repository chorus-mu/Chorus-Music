@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.annotation.SuppressLint
import pushkar.chorus.music.ui.utils.rememberIsForeground
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PlainTooltip
import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.navigation.NavController
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.pillWashBrush
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.constants.ListItemHeight
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.QueueEditLockKey

import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.extensions.move
import pushkar.chorus.music.extensions.toggleRepeatMode
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.component.ActionPromptDialog
import pushkar.chorus.music.ui.component.BottomSheet
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.MediaMetadataListItem
import pushkar.chorus.music.ui.menu.PlayerMenu
import pushkar.chorus.music.ui.menu.QueueMenu
import pushkar.chorus.music.ui.menu.SelectionMediaMetadataMenu
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.rememberPreference
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.produceState
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.os.Handler
import android.os.Looper
import pushkar.chorus.music.chorusmusic.isBluetoothHeadphoneConnected
import pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import android.widget.Toast
import coil3.compose.AsyncImage
import kotlin.math.roundToInt

@SuppressLint("UnrememberedMutableState")
@Composable
fun Queue(
    state: BottomSheetState,
    playerBottomSheetState: BottomSheetState,
    navController: NavController,
    modifier: Modifier = Modifier,
    background: Color,
    onBackgroundColor: Color,
    TextBackgroundColor: Color,
    textButtonColor: Color,
    iconButtonColor: Color,
    pureBlack: Boolean,
    showInlineLyrics: Boolean,
    hasLyrics: Boolean,
    playerBackground: PlayerBackgroundStyle = PlayerBackgroundStyle.DEFAULT,
    onToggleLyrics: () -> Unit = {},
    isInlineFluid: Boolean = false,
    onScrollHideDeck: () -> Unit = {},
    onScrollRevealDeck: () -> Unit = {},
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val clipboardManager = LocalClipboard.current
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    var showAudioDeviceBottomSheet by remember { mutableStateOf(false) }

    val isBluetoothConnected by produceState(initialValue = isBluetoothHeadphoneConnected(context)) {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                value = isBluetoothHeadphoneConnected(context)
            }
        }

        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            object : android.media.AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = isBluetoothHeadphoneConnected(context)
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out android.media.AudioDeviceInfo>?) {
                    value = isBluetoothHeadphoneConnected(context)
                }
            }
        } else null

        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
            addAction("android.media.AUDIO_BECOMING_NOISY")
        }

        androidx.core.content.ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
            audioManager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        }

        awaitDispose {
            context.unregisterReceiver(receiver)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback != null) {
                audioManager.unregisterAudioDeviceCallback(callback)
            }
        }
    }

    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val repeatMode by playerConnection.repeatMode.collectAsState()

    val currentWindowIndex by playerConnection.currentWindowIndex.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val (djMixEnabled, onDjMixEnabledChange) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    val shuffleModeEnabled by playerConnection.shuffleModeEnabled.collectAsState()

    val currentFormat by playerConnection.currentFormat.collectAsState(initial = null)

    val selectedSongs = remember { mutableStateListOf<MediaMetadata>() }
    val selectedItems = remember { mutableStateListOf<Timeline.Window>() }

    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castIsPlaying by castHandler?.castIsPlaying?.collectAsState() ?: remember { mutableStateOf(false) }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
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

    var locked by rememberPreference(QueueEditLockKey, defaultValue = false)

    val snackbarHostState = remember { SnackbarHostState() }
    var dismissJob: Job? by remember { mutableStateOf(null) }

    var showSleepTimerDialog by remember { mutableStateOf(false) }
    var sleepTimerValue by remember { mutableFloatStateOf(30f) }
    val sleepTimerEnabled = remember(
        playerConnection.service.sleepTimer.triggerTime,
        playerConnection.service.sleepTimer.pauseWhenSongEnd
    ) {
        playerConnection.service.sleepTimer.isActive
    }
    var sleepTimerTimeLeft by remember { mutableLongStateOf(0L) }

    val isForeground = rememberIsForeground()
    LaunchedEffect(sleepTimerEnabled, isForeground) {
        if (sleepTimerEnabled && isForeground) {
            while (isActive) {
                sleepTimerTimeLeft = if (playerConnection.service.sleepTimer.pauseWhenSongEnd) {
                    playerConnection.player.duration - playerConnection.player.currentPosition
                } else {
                    playerConnection.service.sleepTimer.triggerTime - System.currentTimeMillis()
                }
                delay(1000L)
            }
        }
    }

    val queueBody: @Composable () -> Unit = {
        val queueTitle by playerConnection.queueTitle.collectAsState()
        val queueWindows by playerConnection.queueWindows.collectAsState()
        val automix by playerConnection.service.automixItems.collectAsState()
        val mutableQueueWindows = remember { mutableStateListOf<Timeline.Window>() }
        val queueLength =
            remember(queueWindows) {
                queueWindows.sumOf { it.mediaItem.metadata?.duration ?: 0 }
            }

        val coroutineScope = rememberCoroutineScope()

        val headerItems = if (isInlineFluid) 1 else 0
        val lazyListState = rememberLazyListState()
        var dragInfo by remember { mutableStateOf<Pair<Int, Int>?>(null) }

        val currentPlayingUid = remember(currentWindowIndex, queueWindows) {
            if (currentWindowIndex in queueWindows.indices) {
                queueWindows[currentWindowIndex].uid
            } else null
        }

        val reorderableState = rememberReorderableLazyListState(
            lazyListState = lazyListState,
            scrollThresholdPadding = WindowInsets.systemBars.add(
                WindowInsets(
                    top = ListItemHeight,
                    bottom = ListItemHeight
                )
            ).asPaddingValues()
        ) { from, to ->
            val currentDragInfo = dragInfo
            dragInfo = if (currentDragInfo == null) {
                from.index to to.index
            } else {
                currentDragInfo.first to to.index
            }

            val safeFrom = (from.index - headerItems).coerceIn(0, mutableQueueWindows.lastIndex)
            val safeTo = (to.index - headerItems).coerceIn(0, mutableQueueWindows.lastIndex)

            mutableQueueWindows.move(safeFrom, safeTo)
        }

        LaunchedEffect(reorderableState.isAnyItemDragging) {
            if (!reorderableState.isAnyItemDragging) {
                dragInfo?.let { (from, to) ->
                    val safeFrom = (from - headerItems).coerceIn(0, queueWindows.lastIndex)
                    val safeTo = (to - headerItems).coerceIn(0, queueWindows.lastIndex)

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
                    dragInfo = null
                }
            }
        }

        LaunchedEffect(queueWindows, reorderableState.isAnyItemDragging) {
            if (reorderableState.isAnyItemDragging) return@LaunchedEffect
            val currentUids = mutableQueueWindows.map { it.uid }
            val targetUids = queueWindows.map { it.uid }
            if (currentUids != targetUids) {
                mutableQueueWindows.apply {
                    clear()
                    addAll(queueWindows)
                }
            }
        }

        LaunchedEffect(currentWindowIndex) {
            if (currentWindowIndex !in queueWindows.indices) return@LaunchedEffect
            val targetItemIndex = currentWindowIndex + headerItems
            val isVisible = lazyListState.layoutInfo.visibleItemsInfo.any { it.index == targetItemIndex }
            if (!isVisible) {
                lazyListState.scrollToItem(targetItemIndex)
            }
        }

        val queueControlsContent: @Composable () -> Unit = {
            val isNothingCtrl = MaterialTheme.isNothingTheme
            val useFrostedInline = isInlineFluid && !isNothingCtrl
            val queueToggleColors = ToggleButtonDefaults.colors(
                containerColor = when {
                    isNothingCtrl -> MaterialTheme.nothing.surface1
                    useFrostedInline -> onBackgroundColor.copy(alpha = 0.10f)
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = when {
                    isNothingCtrl -> MaterialTheme.nothing.textPrimary
                    useFrostedInline -> onBackgroundColor
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                },
                checkedContainerColor = when {
                    isNothingCtrl -> NothingRed
                    useFrostedInline -> onBackgroundColor.copy(alpha = 0.24f)
                    else -> MaterialTheme.colorScheme.primaryContainer
                },
                checkedContentColor = when {
                    isNothingCtrl -> Color.White
                    useFrostedInline -> onBackgroundColor
                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                },
            )
            val toggleHeight = if (isInlineFluid) 40.dp else 56.dp
            val toggleIconSize = if (isInlineFluid) 18.dp else 22.dp

            FlowRow(
                modifier = Modifier
                    .padding(horizontal = 12.dp, vertical = if (isInlineFluid) 4.dp else 8.dp)
                    .fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                ToggleButton(
                    checked = shuffleModeEnabled,
                    onCheckedChange = {
                        playerConnection.player.shuffleModeEnabled = it
                    },
                    enabled = true,
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    colors = queueToggleColors,
                    modifier = Modifier
                        .weight(1f)
                        .height(toggleHeight),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.shuffle),
                        contentDescription = null,
                        modifier = Modifier.size(toggleIconSize)
                    )
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                    Text(
                        text = stringResource(R.string.shuffle),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ToggleButton(
                    checked = repeatMode != Player.REPEAT_MODE_OFF,
                    onCheckedChange = {
                        playerConnection.player.toggleRepeatMode()
                    },
                    enabled = true,
                    shapes = ButtonGroupDefaults.connectedMiddleButtonShapes(),
                    colors = queueToggleColors,
                    modifier = Modifier
                        .weight(1f)
                        .height(toggleHeight),
                ) {
                    Icon(
                        painter = painterResource(
                            when (repeatMode) {
                                Player.REPEAT_MODE_ALL -> R.drawable.repeat
                                Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                                else -> R.drawable.repeat
                            }
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(toggleIconSize)
                    )
                    Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                    Text(
                        text = stringResource(R.string.repeat),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                ToggleButton(
                    checked = false,
                    onCheckedChange = {
                        Toast.makeText(context, context.getString(R.string.starting_radio), Toast.LENGTH_SHORT)
                            .show()
                        playerConnection.startRadioSeamlessly()
                    },
                    enabled = true,
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    colors = queueToggleColors,
                    modifier = Modifier
                        .weight(1f)
                        .height(toggleHeight),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painter = painterResource(R.drawable.radio),
                            contentDescription = null,
                            modifier = Modifier.size(toggleIconSize)
                        )
                        Spacer(Modifier.size(ToggleButtonDefaults.IconSpacing))
                        Text(
                            text = stringResource(R.string.start_an_radio),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            val (djMixPickBest, onDjMixPickBestChange) = rememberPreference(
                pushkar.chorus.music.constants.DjMixPickBestKey,
                defaultValue = true,
            )
            val mixAnalysis by playerConnection.service.mixAnalysisProgress.collectAsState()
            pushkar.chorus.music.ui.component.MixQueueSwitches(
                enabled = djMixEnabled,
                pickBestNext = djMixPickBest,
                onToggleEnabled = onDjMixEnabledChange,
                onTogglePickBest = onDjMixPickBestChange,
                analyzedCount = mixAnalysis.ready,
                totalCount = mixAnalysis.total,
                currentBpm = mixAnalysis.currentBpm,
                currentKey = mixAnalysis.currentKey,
                nextBpm = mixAnalysis.nextBpm,
                nextKey = mixAnalysis.nextKey,
                isInlineFluid = isInlineFluid,
                onBackgroundColor = onBackgroundColor,
            )

            if (MaterialTheme.isNothingTheme) {
                pushkar.chorus.music.ui.component.NothingDottedDivider(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp),
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = if (isInlineFluid) 6.dp else 8.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (MaterialTheme.isNothingTheme) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(pushkar.chorus.music.ui.theme.NothingRed),
                            )
                        }
                        Text(
                            text = if (MaterialTheme.isNothingTheme) {
                                stringResource(R.string.continue_playing).uppercase()
                            } else {
                                stringResource(R.string.continue_playing)
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = if (useFrostedInline) onBackgroundColor else MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = stringResource(R.string.next_in_queue),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (useFrostedInline) onBackgroundColor.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        horizontalAlignment = Alignment.End,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = pluralStringResource(
                                R.plurals.n_song,
                                queueWindows.size,
                                queueWindows.size
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useFrostedInline) onBackgroundColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = makeTimeString(queueLength * 1000L),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (useFrostedInline) onBackgroundColor.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (isInlineFluid) {
                        IconButton(
                            onClick = { locked = !locked },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                painter = painterResource(if (locked) R.drawable.lock else R.drawable.lock_open),
                                contentDescription = if (locked) stringResource(R.string.unlock_queue) else stringResource(R.string.lock_queue),
                                tint = if (locked && MaterialTheme.isNothingTheme) NothingRed else onBackgroundColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .background(background),
        ) {
            Column(
                modifier =
                    Modifier
                        .clickable(
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ) { }
                        .then(
                            if (isInlineFluid) {
                                Modifier
                            } else {
                                Modifier.windowInsetsPadding(
                                    WindowInsets.systemBars
                                        .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                                )
                            }
                        ),
            ) {
                if (!isInlineFluid) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    AsyncImage(
                        model = mediaMetadata?.thumbnailUrl,
                        contentDescription = null,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { state.collapseSoft() }
                    )

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = mediaMetadata?.title.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = mediaMetadata?.artists?.joinToString { it.name }.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    val likeDescription =
                        if (currentSong?.song?.liked == true) stringResource(R.string.action_remove_like) else stringResource(
                            R.string.action_like
                        )
                    val isLiked = currentSong?.song?.liked == true

                    val isNothingHdr = MaterialTheme.isNothingTheme
                    val nothingHdrTokens = MaterialTheme.nothing
                    val hdrBtnColors = if (isNothingHdr) {
                        androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = nothingHdrTokens.surface1,
                            contentColor = nothingHdrTokens.textPrimary,
                        )
                    } else {
                        androidx.compose.material3.IconButtonDefaults.filledTonalIconButtonColors()
                    }
                    val hdrBtnBorder = if (isNothingHdr) {
                        Modifier.border(nothingHdrTokens.borderWidth, nothingHdrTokens.border, CircleShape)
                    } else {
                        Modifier
                    }

                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = { PlainTooltip { Text(likeDescription) } },
                        state = rememberTooltipState(),
                    ) {
                        FilledTonalIconButton(
                            onClick = playerConnection::toggleLike,
                            colors = hdrBtnColors,
                            modifier = Modifier.padding(end = 8.dp).then(hdrBtnBorder),
                        ) {
                            pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                liked = isLiked,
                                iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                                iconSize = 22.dp,
                                likedTint = if (isNothingHdr) NothingRed else null,
                                unlikedTint = LocalContentColor.current,
                            )
                        }
                    }

                    val lockDescription =
                        if (locked) stringResource(R.string.unlock_queue) else stringResource(R.string.lock_queue)
                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = { PlainTooltip { Text(lockDescription) } },
                        state = rememberTooltipState(),
                    ) {
                        FilledTonalIconButton(
                            onClick = { locked = !locked },
                            colors = hdrBtnColors,
                            modifier = Modifier.padding(end = 8.dp).then(
                                if (isNothingHdr) {
                                    Modifier.border(
                                        nothingHdrTokens.borderWidth,
                                        if (locked) NothingRed else nothingHdrTokens.border,
                                        CircleShape,
                                    )
                                } else {
                                    Modifier
                                }
                            ),
                        ) {
                            Icon(
                                painter = painterResource(if (locked) R.drawable.lock else R.drawable.lock_open),
                                contentDescription = lockDescription,
                                tint = if (isNothingHdr && locked) NothingRed else LocalContentColor.current,
                            )
                        }
                    }

                    TooltipBox(
                        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                        tooltip = { PlainTooltip { Text("More options") } },
                        state = rememberTooltipState(),
                    ) {
                        FilledTonalIconButton(
                            onClick = {
                                menuState.show {
                                    PlayerMenu(
                                        mediaMetadata = mediaMetadata,
                                        navController = navController,
                                        playerBottomSheetState = playerBottomSheetState,
                                        isQueueTrigger = true,
                                        onShowDetailsDialog = {
                                            mediaMetadata?.id?.let { id ->
                                                bottomSheetPageState.show { ShowMediaInfo(id) }
                                            }
                                        },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                            colors = hdrBtnColors,
                            modifier = hdrBtnBorder,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = "More options",
                            )
                        }
                    }

                }

                queueControlsContent()
                }

                AnimatedVisibility(
                    visible = inSelectMode,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    val selectedItems = remember(selection.size, mutableQueueWindows.size) {
                        val selectedIds = selection.toHashSet()
                        mutableQueueWindows.filter { it.mediaItem.mediaId in selectedIds }
                    }
                    val selectedSongs = remember(selectedItems) {
                        selectedItems.mapNotNull { it.mediaItem.metadata }
                    }
                    val count = selection.size
                    Row(
                        modifier =
                            Modifier
                                .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onExitSelectionMode,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                            )
                        }
                        Text(
                            text = pluralStringResource(R.plurals.n_selected, count, count),
                            modifier = Modifier.weight(1f)
                        )
                        Checkbox(
                            checked = count == mutableQueueWindows.size && count > 0,
                            onCheckedChange = {
                                if (count == mutableQueueWindows.size) {
                                    selection.clear()
                                } else {
                                    selection.clear()
                                    mutableQueueWindows.forEach {
                                        selection.add(it.mediaItem.mediaId)
                                    }
                                }
                            }
                        )
                        IconButton(
                            enabled = count > 0,
                            onClick = {
                                menuState.show {
                                    SelectionMediaMetadataMenu(
                                        songSelection = selectedSongs,
                                        onDismiss = menuState::dismiss,
                                        clearAction = onExitSelectionMode,
                                        currentItems = selectedItems,
                                    )
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = null,
                                tint = LocalContentColor.current,
                            )
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f)) {
                val deckScrollSlopPx = with(LocalDensity.current) { 20.dp.toPx() }
                val latestHideDeck by rememberUpdatedState(onScrollHideDeck)
                val latestRevealDeck by rememberUpdatedState(onScrollRevealDeck)
                val queueDeckNestedScroll = remember(isInlineFluid, inSelectMode, deckScrollSlopPx) {
                    var accumulated = 0f
                    object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
                        override fun onPreScroll(
                            available: androidx.compose.ui.geometry.Offset,
                            source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
                        ): androidx.compose.ui.geometry.Offset {
                            if (!isInlineFluid || source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) {
                                return androidx.compose.ui.geometry.Offset.Zero
                            }
                            val dy = available.y
                            if (dy == 0f) return androidx.compose.ui.geometry.Offset.Zero
                            if ((accumulated > 0f && dy < 0f) || (accumulated < 0f && dy > 0f)) {
                                accumulated = 0f
                            }
                            accumulated += dy
                            if (accumulated <= -deckScrollSlopPx) {
                                accumulated = 0f
                                latestHideDeck()
                            } else if (accumulated >= deckScrollSlopPx && !inSelectMode) {
                                accumulated = 0f
                                latestRevealDeck()
                            }
                            return androidx.compose.ui.geometry.Offset.Zero
                        }
                    }
                }
                LaunchedEffect(isInlineFluid, inSelectMode) {
                    if (isInlineFluid && inSelectMode) {
                        latestHideDeck()
                    }
                }
                LazyColumn(
                    state = lazyListState,
                    contentPadding =
                        WindowInsets.systemBars
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                            .add(
                                WindowInsets(
                                    top = 8.dp,
                                    bottom = ListItemHeight + 8.dp,
                                ),
                            ).asPaddingValues(),
                    modifier = Modifier
                        .fillMaxSize()
                        .nestedScroll(queueDeckNestedScroll)
                        .nestedScroll(state.preUpPostDownNestedScrollConnection)
                ) {
                    if (isInlineFluid) {
                        item(key = "inline_queue_controls") {
                            queueControlsContent()
                        }
                    }

                    itemsIndexed(
                        items = mutableQueueWindows,
                        key = { _, item -> item.uid.toString() },
                        contentType = { _, _ -> "queue_item" },
                    ) { index, window ->
                        ReorderableItem(
                            state = reorderableState,
                            key = window.uid.toString(),
                        ) { isDragging ->
                            val currentItem by rememberUpdatedState(window)
                            val isActive = window.uid == currentPlayingUid

                            val onCheckedChange: (Boolean) -> Unit = {
                                if (it) {
                                    selection.add(window.mediaItem.mediaId)
                                } else {
                                    selection.remove(window.mediaItem.mediaId)
                                }
                            }

                            val windowMetadata = window.mediaItem.metadata
                            if (windowMetadata != null) {
                                val content: @Composable () -> Unit = {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                    ) {
                                        MediaMetadataListItem(
                                            mediaMetadata = windowMetadata,
                                            isSelected = false,
                                            isActive = isActive,
                                            isPlaying = isPlaying && isActive,
                                            drawHighlight = !isInlineFluid,
                                            shape = if (isInlineFluid && isDragging) RoundedCornerShape(14.dp) else listItemShape(index, mutableQueueWindows.size),
                                            color = if (isInlineFluid) {
                                                if (isDragging) Color.White.copy(alpha = 0.14f) else Color.Transparent
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainer
                                            },
                                            trailingContent = {
                                                if (inSelectMode) {
                                                    Checkbox(
                                                        checked = window.mediaItem.mediaId in selection,
                                                        onCheckedChange = onCheckedChange
                                                    )
                                                } else {
                                                    IconButton(
                                                        onClick = {
                                                            menuState.show {
                                                                QueueMenu(
                                                                    mediaMetadata = windowMetadata,
                                                                    navController = navController,
                                                                    playerBottomSheetState = playerBottomSheetState,
                                                                    onShowDetailsDialog = {
                                                                        window.mediaItem.mediaId.let {
                                                                            bottomSheetPageState.show {
                                                                                ShowMediaInfo(it)
                                                                            }
                                                                        }
                                                                    },
                                                                    onDismiss = menuState::dismiss,
                                                                )
                                                            }
                                                        }
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.more_vert),
                                                            contentDescription = null,
                                                        )
                                                    }
                                                }
                                                if (!locked) {
                                                    IconButton(
                                                        onClick = { },
                                                        modifier = Modifier.draggableHandle()
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.drag_handle),
                                                            contentDescription = null,
                                                        )
                                                    }
                                                }
                                        },
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .zIndex(if (isDragging) 1f else 0f)
                                                .background(
                                                    if (isInlineFluid && isDragging) Color.Black.copy(alpha = 0.28f) else background
                                                )
                                                .combinedClickable(
                                                    onClick = {
                                                        if (inSelectMode) {
                                                            onCheckedChange(window.mediaItem.mediaId !in selection)
                                                        } else {
                                                            if (index == currentWindowIndex) {
                                                                if (isCasting) {
                                                                    if (castIsPlaying) {
                                                                        castHandler?.pause()
                                                                    } else {
                                                                        castHandler?.play()
                                                                    }
                                                                } else {
                                                                    playerConnection.togglePlayPause()
                                                                }
                                                            } else {
                                                                if (isCasting) {
                                                                    val mediaId =
                                                                        window.mediaItem.mediaId
                                                                    val navigated =
                                                                        castHandler?.navigateToMediaIfInQueue(
                                                                            mediaId
                                                                        ) ?: false
                                                                    if (!navigated) {
                                                                        playerConnection.player.seekToDefaultPosition(
                                                                            window.firstPeriodIndex
                                                                        )
                                                                    }
                                                                } else {
                                                                    playerConnection.player.seekToDefaultPosition(
                                                                        window.firstPeriodIndex,
                                                                    )
                                                                    playerConnection.player.playWhenReady =
                                                                        true
                                                                }
                                                            }
                                                        }
                                                    },
                                                    onLongClick = {
                                                        if (!inSelectMode) {
                                                            haptic.performHapticFeedback(
                                                                HapticFeedbackType.LongPress
                                                            )
                                                            inSelectMode = true
                                                            onCheckedChange(true)
                                                        }
                                                    },
                                                ),
                                    )
                                }
                            }
                            if (locked) {
                                content()
                            } else {
                                val dismissBoxState =
                                    rememberSwipeToDismissBoxState(
                                        positionalThreshold = { totalDistance -> totalDistance }
                                    )
                                var processedDismiss by remember { mutableStateOf(false) }
                                LaunchedEffect(dismissBoxState.currentValue) {
                                    val dv = dismissBoxState.currentValue
                                    if (!processedDismiss && (
                                                dv == SwipeToDismissBoxValue.StartToEnd ||
                                                        dv == SwipeToDismissBoxValue.EndToStart
                                                )
                                    ) {
                                        processedDismiss = true
                                        playerConnection.player.removeMediaItem(currentItem.firstPeriodIndex)
                                        dismissJob?.cancel()
                                        dismissJob = coroutineScope.launch {
                                            val snackbarResult = snackbarHostState.showSnackbar(
                                                message = context.getString(
                                                    R.string.removed_song_from_playlist,
                                                    currentItem.mediaItem.metadata?.title,
                                                ),
                                                actionLabel = context.getString(R.string.undo),
                                                duration = SnackbarDuration.Short,
                                            )
                                            if (snackbarResult == SnackbarResult.ActionPerformed) {
                                                playerConnection.player.addMediaItem(currentItem.mediaItem)
                                                playerConnection.player.moveMediaItem(
                                                    mutableQueueWindows.size,
                                                    currentItem.firstPeriodIndex,
                                                )
                                            }
                                        }
                                    }
                                    if (dv == SwipeToDismissBoxValue.Settled) {
                                        processedDismiss = false
                                    }
                                }
                                SwipeToDismissBox(
                                    state = dismissBoxState,
                                    backgroundContent = {},
                                ) {
                                    content()
                                }
                            }
                        }
                    }
                }

                    if (automix.isNotEmpty()) {
                        item(key = "automix_divider") {

                            Text(
                                text = stringResource(R.string.similar_content),
                                modifier = Modifier.padding(start = 16.dp),
                            )
                        }

                        itemsIndexed(
                            items = automix,
                            key = { _, it -> it.mediaId },
                            contentType = { _, _ -> "automix_item" },
                        ) { index, item ->
                            val itemMetadata = item.metadata
                            if (itemMetadata != null) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                ) {
                                    MediaMetadataListItem(
                                        mediaMetadata = itemMetadata,
                                        drawHighlight = !isInlineFluid,
                                        color = if (isInlineFluid) {
                                            Color.Transparent
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainer
                                        },
                                        shape = listItemShape(index, automix.size),
                                        trailingContent = {
                                            IconButton(
                                                onClick = {
                                                    playerConnection.service.playNextAutomix(
                                                        item,
                                                        index,
                                                    )
                                                },
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.playlist_play),
                                                    contentDescription = null,
                                                )
                                            }
                                            IconButton(
                                                onClick = {
                                                    playerConnection.service.addToQueueAutomix(
                                                        item,
                                                        index,
                                                    )
                                                },
                                            ) {
                                                Icon(
                                                    painter = painterResource(R.drawable.queue_music),
                                                    contentDescription = null,
                                                )
                                            }
                                        },
                                        modifier =
                                            Modifier
                                                .fillMaxWidth()
                                                .combinedClickable(
                                                    onClick = {},
                                                    onLongClick = {
                                                        menuState.show {
                                                            QueueMenu(
                                                                mediaMetadata = itemMetadata,
                                                                navController = navController,
                                                                playerBottomSheetState = playerBottomSheetState,
                                                                onShowDetailsDialog = {
                                                                    item.mediaId.let {
                                                                        bottomSheetPageState.show {
                                                                            ShowMediaInfo(it)
                                                                        }
                                                                    }
                                                                },
                                                                onDismiss = menuState::dismiss,
                                                            )
                                                        }
                                                    },
                                                ),
                                    )
                                }
                            }
                        }
                    }
                }

                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier =
                        Modifier
                            .padding(
                                bottom =
                                    ListItemHeight +
                                            WindowInsets.systemBars
                                                .asPaddingValues()
                                                .calculateBottomPadding(),
                            )
                            .align(Alignment.BottomCenter),
                )
            }
        }
    }
    if (isInlineFluid) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Auto },
        ) {
            MaterialTheme(
                colorScheme = MaterialTheme.colorScheme.copy(
                    onSurface = Color.White,
                    onSurfaceVariant = Color.White.copy(alpha = 0.74f),
                    secondary = Color.White.copy(alpha = 0.78f),
                ),
            ) {
                queueBody()
            }
        }
    } else {
    BottomSheet(
        state = state,
        modifier = modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Auto },
        background = {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = state.progress.coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.Auto
                    }
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.32f)),
            )
        },
        collapsedContent = {

            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 30.dp, vertical = 12.dp)
                    .windowInsetsPadding(
                        WindowInsets.systemBars.only(
                            WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
                        ),
                    ),
            ) {
                val buttonSize = 42.dp
                val iconSize = 24.dp
                val queueShape = RoundedCornerShape(
                    topStart = 50.dp, bottomStart = 50.dp,
                    topEnd = 3.dp, bottomEnd = 3.dp
                )
                val middleShape = RoundedCornerShape(3.dp)
                val repeatShape = RoundedCornerShape(
                    topStart = 3.dp, bottomStart = 3.dp,
                    topEnd = 50.dp, bottomEnd = 50.dp
                )

                PlayerQueueButton(
                    icon = R.drawable.queue_music,
                    onClick = { state.expandSoft() },
                    isActive = false,
                    shape = queueShape,
                    modifier = Modifier.size(buttonSize),
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    iconSize = iconSize,
                    textBackgroundColor = TextBackgroundColor,
                    playerBackground = playerBackground
                )

                PlayerQueueButton(
                    icon = R.drawable.bedtime,
                    onClick = {
                        if (sleepTimerEnabled) {
                            playerConnection.service.sleepTimer.clear()
                        } else {
                            showSleepTimerDialog = true
                        }
                    },
                    isActive = sleepTimerEnabled,
                    enabled = true,
                    shape = middleShape,
                    modifier = Modifier.size(buttonSize),
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    text = if (sleepTimerEnabled) makeTimeString(sleepTimerTimeLeft) else null,
                    iconSize = iconSize,
                    textBackgroundColor = TextBackgroundColor,
                    playerBackground = playerBackground
                )

                PlayerQueueButton(
                    icon = R.drawable.lyrics,
                    onClick = { onToggleLyrics() },
                    isActive = showInlineLyrics,
                    shape = middleShape,
                    modifier = Modifier.size(buttonSize),
                    textButtonColor = textButtonColor,
                    iconButtonColor = if (hasLyrics || showInlineLyrics) iconButtonColor else iconButtonColor.copy(alpha = 0.6f),
                    iconSize = iconSize,
                    textBackgroundColor = TextBackgroundColor,
                    playerBackground = playerBackground
                )

                val shuffleModeEnabledInside by playerConnection.shuffleModeEnabled.collectAsState()
                PlayerQueueButton(
                    icon = R.drawable.shuffle,
                    onClick = {
                        playerConnection.player.shuffleModeEnabled = !shuffleModeEnabledInside
                    },
                    isActive = shuffleModeEnabledInside,
                    enabled = true,
                    shape = middleShape,
                    modifier = Modifier.size(buttonSize),
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    iconSize = iconSize,
                    textBackgroundColor = TextBackgroundColor,
                    playerBackground = playerBackground
                )

                PlayerQueueButton(
                    icon = when (repeatMode) {
                        Player.REPEAT_MODE_ALL -> R.drawable.repeat
                        Player.REPEAT_MODE_ONE -> R.drawable.repeat_one
                        else -> R.drawable.repeat
                    },
                    onClick = {
                        playerConnection.player.toggleRepeatMode()
                    },
                    isActive = repeatMode != Player.REPEAT_MODE_OFF,
                    enabled = true,
                    shape = repeatShape,
                    modifier = Modifier.size(buttonSize),
                    textButtonColor = textButtonColor,
                    iconButtonColor = iconButtonColor,
                    iconSize = iconSize,
                    textBackgroundColor = TextBackgroundColor,
                    playerBackground = playerBackground
                )

            }
            if (showAudioDeviceBottomSheet) {
                AudioDeviceBottomSheet(onDismiss = { showAudioDeviceBottomSheet = false })
            }

            if (showSleepTimerDialog) {
                ActionPromptDialog(
                    titleBar = {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = stringResource(R.string.sleep_timer),
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1,
                                style = MaterialTheme.typography.headlineSmall,
                            )
                        }
                    },
                    onDismiss = { showSleepTimerDialog = false },
                    onConfirm = {
                        showSleepTimerDialog = false
                        playerConnection.service.sleepTimer.start(sleepTimerValue.roundToInt())
                    },
                    onCancel = {
                        showSleepTimerDialog = false
                    },
                    onReset = {
                        sleepTimerValue = 30f
                    },
                    content = {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.minute,
                                    sleepTimerValue.roundToInt(),
                                    sleepTimerValue.roundToInt()
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                            )

                            Spacer(Modifier.height(16.dp))

                            ChorusSlider(
                                value = sleepTimerValue,
                                onValueChange = { sleepTimerValue = it },
                                valueRange = 5f..120f,
                                steps = (120 - 5) / 5 - 1,
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = {
                                    showSleepTimerDialog = false
                                    playerConnection.service.sleepTimer.start(-1)
                                }
                            ) {
                                Text(stringResource(R.string.end_of_song))
                            }
                        }
                    }
                )
            }
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = state.progress.coerceIn(0f, 1f)
                    alpha = p
                    translationY = (1f - p) * 28.dp.toPx()
                    val s = 0.97f + 0.03f * p
                    scaleX = s
                    scaleY = s
                    compositingStrategy = CompositingStrategy.Auto
                },
        ) {
            queueBody()
        }
    }
    }
}

@Composable
private fun PlayerQueueButton(
    icon: Int,
    onClick: () -> Unit,
    isActive: Boolean,
    enabled: Boolean = true,
    shape: Shape,
    modifier: Modifier = Modifier,
    text: String? = null,
    textButtonColor: Color,
    iconButtonColor: Color,
    iconSize: androidx.compose.ui.unit.Dp,
    textBackgroundColor: Color,
    playerBackground: PlayerBackgroundStyle
) {
    val alphaFactor = if (enabled) 1f else 0.35f
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = pushkar.chorus.music.ui.theme.LocalNothingTokens.current
    val resolvedShape = if (isNothing) RoundedCornerShape(50) else shape

    val buttonModifier = Modifier
        .clip(resolvedShape)
        .clickable(enabled = enabled, onClick = onClick)

    val appliedModifier = if (isNothing) {
        modifier.then(
            buttonModifier
                .background(if (isActive) NothingRed.copy(alpha = 0.16f) else nothingTokens.surface1)
                .border(
                    width = 1.dp,
                    color = if (isActive) NothingRed.copy(alpha = 0.75f) else nothingTokens.border,
                    shape = resolvedShape,
                )
        ).graphicsLayer {
            alpha = alphaFactor
            compositingStrategy = CompositingStrategy.Auto
        }
    } else if (isActive) {
        modifier.then(
            buttonModifier.then(
                with(pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current) {
                    if (this != null) {
                        Modifier.background(
                            brush = this.pillWashBrush(
                                baseColor = textButtonColor,
                                isDark = androidx.core.graphics.ColorUtils.calculateLuminance(
                                    android.graphics.Color.rgb(
                                        (textBackgroundColor.red * 255).toInt(),
                                        (textBackgroundColor.green * 255).toInt(),
                                        (textBackgroundColor.blue * 255).toInt(),
                                    ),
                                ) < 0.5,
                                intensity = (pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current * 0.85f).coerceAtMost(0.45f),
                            ),
                        )
                    } else {
                        Modifier.background(textButtonColor)
                    }
                },
            ),
        ).graphicsLayer {
            alpha = alphaFactor
            compositingStrategy = CompositingStrategy.Auto
        }
    } else {
        modifier.then(
            buttonModifier.border(
                width = 1.dp,
                color = textButtonColor.copy(alpha = 0.3f),
                shape = resolvedShape
            )
        ).graphicsLayer {
            alpha = alphaFactor
            compositingStrategy = CompositingStrategy.Auto
        }
    }

    Box(
        modifier = appliedModifier,
        contentAlignment = Alignment.Center
    ) {
        if (text != null) {
            Text(
                text = text,
                color = when {
                    isNothing && isActive -> NothingRed
                    isNothing -> nothingTokens.textPrimary
                    else -> iconButtonColor.copy(alpha = if (enabled) 1f else 0.6f)
                },
                fontSize = 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .basicMarquee()
            )
        } else {
            val baseTint = if (isNothing) {
                if (isActive) NothingRed else nothingTokens.textPrimary
            } else if (isActive) {
                iconButtonColor
            } else {
                when (playerBackground) {
                    PlayerBackgroundStyle.BLUR, PlayerBackgroundStyle.GRADIENT, PlayerBackgroundStyle.GLOW_ANIMATED, PlayerBackgroundStyle.LIVE_MESH, PlayerBackgroundStyle.STATIC, PlayerBackgroundStyle.CUSTOM_GRADIENT ->
                        Color.White

                    PlayerBackgroundStyle.DEFAULT ->
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                }
            }
            val finalTint = if (enabled) baseTint else baseTint.copy(alpha = 0.5f)
            Icon(
                painter = painterResource(id = icon),
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                tint = finalTint
            )
        }
    }
}
