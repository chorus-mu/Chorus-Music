package pushkar.chorus.music.ui.player

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.component.BottomSheetState

/**
 * Isolated Lyrics overlay host. Uses GPU-only graphicsLayer transforms so opening/docking
 * never triggers relayout or recomposition of backdrop/controls/queue.
 */
@Composable
fun PlayerLyricsOverlayHost(
    mounted: Boolean,
    showInlineLyrics: Boolean,
    lyricsVisible: Boolean,
    lyricsFade: () -> Float,
    mediaMetadata: MediaMetadata?,
    positionProvider: () -> Long,
    fullScreenLyrics: Boolean,
    controlsOpen: Boolean,
    onRevealControls: () -> Unit,
    onToggleControls: () -> Unit,
    onSetControlsOpen: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!mounted && !showInlineLyrics) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .offset {
                if (showInlineLyrics || lyricsFade() > 0.01f) IntOffset.Zero else IntOffset(100_000, 0)
            }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val f = lyricsFade().coerceIn(0f, 1f)
                alpha = f
                translationY = (1f - f) * 28.dp.toPx()
                val s = 0.97f + 0.03f * f
                scaleX = s
                scaleY = s
            },
    ) {
        InlineLyricsView(
            mediaMetadata = mediaMetadata,
            showLyrics = showInlineLyrics || lyricsVisible,
            positionProvider = positionProvider,
            onRevealControls = onRevealControls,
            onHideControls = {
                if (fullScreenLyrics) {
                    onToggleControls()
                }
            },
            controlsOpen = controlsOpen,
            onSetControlsOpen = onSetControlsOpen,
        )
    }
}

/**
 * Isolated Queue overlay host. Uses GPU-only graphicsLayer transforms so dragging/opening
 * never triggers relayout or recomposition of backdrop/controls/lyrics.
 */
@Composable
fun PlayerQueueOverlayHost(
    mounted: Boolean,
    queueVisible: Boolean,
    queueDragging: Boolean,
    queueSlide: () -> Float,
    queueFade: () -> Float,
    state: BottomSheetState,
    navController: NavController,
    pureBlack: Boolean,
    hasLyrics: Boolean,
    playerBackground: PlayerBackgroundStyle,
    onScrollHideDeck: () -> Unit,
    onScrollRevealDeck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!mounted && !queueVisible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .offset {
                if (queueVisible || queueFade() > 0.01f) IntOffset.Zero else IntOffset(100_000, 0)
            }
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val f = if (queueDragging) {
                    ((queueSlide() - 0.72f) / 0.28f).coerceIn(0f, 1f)
                } else {
                    queueFade().coerceIn(0f, 1f)
                }
                alpha = f
                translationY = if (queueDragging) {
                    ((1f - queueSlide()).coerceIn(0f, 0.28f) / 0.28f) * 24.dp.toPx()
                } else {
                    (1f - f) * 28.dp.toPx()
                }
                val s = 0.97f + 0.03f * f
                scaleX = s
                scaleY = s
            },
    ) {
        Queue(
            state = state,
            playerBottomSheetState = state,
            navController = navController,
            modifier = Modifier.fillMaxSize(),
            background = Color.Transparent,
            onBackgroundColor = Color.White,
            TextBackgroundColor = Color.White,
            textButtonColor = Color.White.copy(alpha = 0.16f),
            iconButtonColor = Color.White,
            pureBlack = pureBlack,
            showInlineLyrics = false,
            hasLyrics = hasLyrics,
            playerBackground = playerBackground,
            isInlineFluid = true,
            onScrollHideDeck = onScrollHideDeck,
            onScrollRevealDeck = onScrollRevealDeck,
        )
    }
}
