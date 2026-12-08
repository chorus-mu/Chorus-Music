@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.navigation.NavController
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.EnableMusicVideoKey
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.menu.PlayerMenu
import pushkar.chorus.music.ui.utils.ShowMediaInfo
import pushkar.chorus.music.ui.utils.ShowOffsetDialog
import pushkar.chorus.music.utils.rememberPreference

@Composable
fun MoreActionsButton(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    textButtonColor: Color,
    iconButtonColor: Color
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current

    val onActionClick: () -> Unit = {
        menuState.show {
            PlayerMenu(
                mediaMetadata = mediaMetadata,
                navController = navController,
                playerBottomSheetState = state,
                onShowDetailsDialog = {
                    mediaMetadata.id.let {
                        bottomSheetPageState.show {
                            ShowMediaInfo(it)
                        }
                    }
                },
                onDismiss = menuState::dismiss
            )
        }
    }

    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(textButtonColor)
            .clickable(onClick = onActionClick)
    ) {
        Image(
            painter = painterResource(R.drawable.more_vert),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconButtonColor)
        )
    }
}

@Composable
internal fun PlayerMoreMenuButton(
    mediaMetadata: MediaMetadata,
    navController: NavController,
    state: BottomSheetState,
    textButtonColor: Color,
    iconButtonColor: Color,
    usePopover: Boolean = false,
    popoverSurfaceColor: Color = Color(0xFF1C1C1E).copy(alpha = 0.94f),
    popoverContentColor: Color = Color.White,
    popoverBorderColor: Color = Color.White.copy(alpha = 0.14f),
    popoverDividerColor: Color = Color.White.copy(alpha = 0.08f),
    onOpenLyricsOptions: (() -> Unit)? = null,
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val playerConnection = LocalPlayerConnection.current
    val currentSong by playerConnection?.currentSong?.collectAsState(initial = null)
        ?: remember { mutableStateOf(null) }
    val context = LocalContext.current
    var showPopover by remember { mutableStateOf(false) }
    val manualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
    val manualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
    val hasVideo by MusicVideoEngine.hasVideo.collectAsState()
    val shownVideoId by MusicVideoEngine.shownVideoId.collectAsState()
    val isVideoActive = mediaMetadata.id !in manualAudioIds &&
        ((hasVideo && shownVideoId == mediaMetadata.id) || mediaMetadata.id in manualVideoIds)

    val openFullSheet: () -> Unit = {
        menuState.show {
            PlayerMenu(
                mediaMetadata = mediaMetadata,
                navController = navController,
                playerBottomSheetState = state,
                onShowDetailsDialog = {
                    mediaMetadata.id.let {
                        bottomSheetPageState.show {
                            ShowMediaInfo(it)
                        }
                    }
                },
                onDismiss = menuState::dismiss,
                onOpenLyricsOptions = onOpenLyricsOptions,
            )
        }
    }

    val onMenuClick: () -> Unit = {
        if (usePopover) {
            showPopover = true
        } else {
            openFullSheet()
        }
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(textButtonColor)
                .clickable(onClick = onMenuClick),
    ) {
        Image(
            painter = painterResource(R.drawable.more_horiz),
            contentDescription = null,
            colorFilter = ColorFilter.tint(iconButtonColor),
            modifier = Modifier.size(22.dp),
        )
        if (usePopover && showPopover) {
            val shape = RoundedCornerShape(18.dp)
            val useChrome = LocalDefaultChrome.current
            val meshColors = LocalDefaultGradientColors.current
            val rowContentColor = if (useChrome) defaultChromeWhite(0.95f) else popoverContentColor
            Popup(
                alignment = Alignment.TopEnd,
                onDismissRequest = { showPopover = false },
                properties = PopupProperties(focusable = true)
            ) {
                Surface(
                    shape = shape,
                    color = popoverSurfaceColor,
                    shadowElevation = 16.dp,
                    modifier = Modifier
                        .width(240.dp)
                        .border(0.5.dp, popoverBorderColor, shape)
                ) {
                    Box(
                        modifier = Modifier.drawBehind {
                            if (useChrome && meshColors.isNotEmpty()) {
                                val c0 = meshColors.getOrElse(0) { popoverSurfaceColor }
                                val c1 = meshColors.getOrElse(1) { c0 }
                                val c2 = meshColors.getOrElse(2) { c1 }
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            c0.copy(alpha = 0.34f),
                                            c1.copy(alpha = 0.22f),
                                            c2.copy(alpha = 0.28f),
                                        )
                                    )
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(c0.copy(alpha = 0.42f), Color.Transparent),
                                        center = Offset(size.width * 0.18f, size.height * 0.22f),
                                        radius = size.maxDimension * 0.72f,
                                    ),
                                    center = Offset(size.width * 0.18f, size.height * 0.22f),
                                    radius = size.maxDimension * 0.72f,
                                )
                                drawCircle(
                                    brush = Brush.radialGradient(
                                        colors = listOf(c1.copy(alpha = 0.36f), Color.Transparent),
                                        center = Offset(size.width * 0.85f, size.height * 0.82f),
                                        radius = size.maxDimension * 0.68f,
                                    ),
                                    center = Offset(size.width * 0.85f, size.height * 0.82f),
                                    radius = size.maxDimension * 0.68f,
                                )
                            }
                        }
                    ) {
                    Column(modifier = Modifier.padding(vertical = 4.dp)) {
                        PopoverMenuRow(
                            label = stringResource(R.string.play_next),
                            iconRes = R.drawable.playlist_play,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                playerConnection?.playNext(listOf(mediaMetadata.toMediaItem()))
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = stringResource(R.string.add_to_queue),
                            iconRes = R.drawable.queue_music,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                playerConnection?.addToQueue(listOf(mediaMetadata.toMediaItem()))
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = stringResource(R.string.start_radio),
                            iconRes = R.drawable.radio,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                playerConnection?.startRadioSeamlessly()
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = stringResource(R.string.details),
                            iconRes = R.drawable.info,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                bottomSheetPageState.show {
                                    ShowMediaInfo(mediaMetadata.id)
                                }
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = stringResource(R.string.share),
                            iconRes = R.drawable.share,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${mediaMetadata.id}")
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = if (isVideoActive) "Switch to audio-only" else "Switch to video",
                            iconRes = R.drawable.play,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                if (isVideoActive) {
                                    playerConnection?.switchToAudioOnly()
                                } else {
                                    playerConnection?.switchToVideo()
                                }
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = "Lyrics sync offset",
                            iconRes = R.drawable.lyrics,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                bottomSheetPageState.show {
                                    ShowOffsetDialog(
                                        songProvider = { currentSong?.song }
                                    )
                                }
                            }
                        )
                        PopoverDivider(popoverDividerColor)
                        PopoverMenuRow(
                            label = stringResource(R.string.more_options),
                            iconRes = R.drawable.more_horiz,
                            contentColor = rowContentColor,
                            useChrome = useChrome,
                            onClick = {
                                showPopover = false
                                openFullSheet()
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}

@Composable
private fun PopoverMenuRow(
    label: String,
    iconRes: Int,
    contentColor: Color,
    useChrome: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp)
            .additiveChrome(useChrome)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontSize = 15.sp,
                fontWeight = FontWeight.Normal
            ),
            color = contentColor,
            maxLines = 1
        )
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = contentColor.copy(alpha = 0.85f),
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PopoverDivider(dividerColor: Color) {
    HorizontalDivider(
        thickness = 0.5.dp,
        color = dividerColor
    )
}
