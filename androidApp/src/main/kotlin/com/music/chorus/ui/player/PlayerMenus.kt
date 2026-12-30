@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.player

import android.content.Intent
import android.os.Build
import android.view.WindowManager
import kotlinx.coroutines.launch
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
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
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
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

internal val LocalPlayerMenuHazeState = staticCompositionLocalOf<HazeState?> { null }

@OptIn(ExperimentalHazeApi::class)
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

    val useButtonChrome = LocalDefaultChrome.current
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClick = onMenuClick),
    ) {
        if (isNothing) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(nothingTokens.surface1)
                    .border(
                        width = nothingTokens.borderWidth,
                        color = nothingTokens.border,
                        shape = RoundedCornerShape(24.dp),
                    )
            )
        } else if (useButtonChrome) {
            Box(
                Modifier
                    .matchParentSize()
                    .vibrantChrome(true)
                    .background(defaultDiscFill(true, 0.18f))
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
                        shape = RoundedCornerShape(24.dp),
                    )
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(textButtonColor)
            )
        }
        Image(
            painter = painterResource(R.drawable.more_horiz),
            contentDescription = null,
            colorFilter = ColorFilter.tint(
                when {
                    isNothing -> nothingTokens.textPrimary
                    useButtonChrome -> Color.White
                    else -> iconButtonColor
                },
            ),
            modifier = Modifier.size(22.dp),
        )
        var popoverMounted by remember { mutableStateOf(false) }
        val scaleAnim = remember { Animatable(0.72f) }
        val alphaAnim = remember { Animatable(0f) }
        LaunchedEffect(usePopover, showPopover) {
            if (!usePopover) {
                popoverMounted = false
                return@LaunchedEffect
            }
            if (showPopover) {
                popoverMounted = true
                kotlinx.coroutines.coroutineScope {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
                        )
                    }
                    launch {
                        alphaAnim.animateTo(
                            targetValue = 1f,
                            animationSpec = tween(
                                durationMillis = if (ChorusMotion.isThermalSafe) 90 else 140,
                                easing = ChorusMotion.EaseGlide,
                            ),
                        )
                    }
                }
            } else if (popoverMounted) {
                kotlinx.coroutines.coroutineScope {
                    launch {
                        scaleAnim.animateTo(
                            targetValue = 0.72f,
                            animationSpec = tween(
                                durationMillis = if (ChorusMotion.isThermalSafe) 100 else 160,
                                easing = ChorusMotion.EaseGlide,
                            ),
                        )
                    }
                    launch {
                        alphaAnim.animateTo(
                            targetValue = 0f,
                            animationSpec = tween(
                                durationMillis = if (ChorusMotion.isThermalSafe) 90 else 150,
                                easing = ChorusMotion.EaseGlide,
                            ),
                        )
                    }
                }
                popoverMounted = false
            }
        }
        if (usePopover && popoverMounted) {
            val shape = RoundedCornerShape(22.dp)
            val useChrome = LocalDefaultChrome.current
            val meshColors = LocalDefaultGradientColors.current
            val hazeState = LocalPlayerMenuHazeState.current
            val rowContentColor = if (useChrome) defaultChromeWhite(0.95f) else popoverContentColor
            val effectiveSurfaceColor = if (hazeState != null) Color.Transparent else popoverSurfaceColor
            Popup(
                alignment = Alignment.TopEnd,
                onDismissRequest = { showPopover = false },
                properties = PopupProperties(focusable = true)
            ) {
                Box(
                    modifier = Modifier
                        .width(240.dp)
                        .graphicsLayer {
                            val s = scaleAnim.value
                            scaleX = s
                            scaleY = s
                            alpha = alphaAnim.value
                            transformOrigin = TransformOrigin(0.90f, 0f)
                        }
                        .clip(shape)
                        .background(effectiveSurfaceColor)
                        .then(
                            if (hazeState != null) {
                                Modifier.hazeBlur(
                                    input = HazeInput.Sources(hazeState),
                                    style = HazeBlurStyle {
                                        backgroundColor(Color(0xFF141418))
                                        colorEffects(listOf(HazeColorEffect.tint(Color.Black.copy(alpha = 0.24f))))
                                        blurRadius(28.dp)
                                        noiseFactor(0f)
                                    },
                                )
                            } else {
                                Modifier.drawBehind {
                                    if (meshColors.isNotEmpty()) {
                                        val c0 = meshColors[0]
                                        val c1 = meshColors.getOrElse(1) { c0 }
                                        val c2 = meshColors.getOrElse(2) { c1 }
                                        val c3 = meshColors.getOrElse(3) { c0 }
                                        drawRect(
                                            brush = Brush.linearGradient(
                                                colors = listOf(
                                                    c0.copy(alpha = 0.90f),
                                                    c1.copy(alpha = 0.86f),
                                                    c2.copy(alpha = 0.90f),
                                                    c3.copy(alpha = 0.92f),
                                                ),
                                                start = Offset(0f, 0f),
                                                end = Offset(size.width, size.height),
                                            )
                                        )
                                    }
                                }
                            }
                        )
                        .border(
                            width = 0.75.dp,
                            brush = Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.16f),
                                1f to Color.White.copy(alpha = 0.06f),
                            ),
                            shape = shape,
                        )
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
