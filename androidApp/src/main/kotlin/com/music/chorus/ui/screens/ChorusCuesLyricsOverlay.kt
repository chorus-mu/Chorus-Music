package pushkar.chorus.music.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.ui.player.InlineLyricsView
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Isolated full-screen Lyrics overlay for Chorus Cues, mirroring [pushkar.chorus.music.ui.player.PlayerLyricsOverlayHost].
 * Keeps its animation state completely local so opening, closing, and sweeping lyrics never
 * recompose or relayout the underlying VerticalPager, artwork, or controls.
 */
@Composable
fun ChorusCuesLyricsOverlay(
    mounted: Boolean,
    expanded: Boolean,
    mediaMetadata: MediaMetadata?,
    positionProvider: () -> Long,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!mounted && !expanded) return

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val bgColor = if (isNothing) nothingTokens.canvas else Color.Black.copy(alpha = 0.94f)
    val closeBg = if (isNothing) nothingTokens.surface1 else Color.White.copy(alpha = 0.12f)
    val closeBorder = if (isNothing) nothingTokens.border else Color.White.copy(alpha = 0.18f)
    val closeTint = if (isNothing) nothingTokens.textPrimary else Color.White

    val progressState = animateFloatAsState(
        targetValue = if (expanded) 1f else 0f,
        animationSpec = tween(
            durationMillis = if (ChorusMotion.isThermalSafe) 150 else 220,
            easing = ChorusMotion.EaseGlide,
        ),
        label = "chorusCuesLyricsOverlayProgress",
    )

    val isOverlayVisible = expanded || progressState.value > 0.01f
    if (!isOverlayVisible) return
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.ModulateAlpha
                val f = progressState.value.coerceIn(0f, 1f)
                alpha = f
                translationY = (1f - f) * 18.dp.toPx()
            }
            .background(bgColor)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(top = 56.dp),
        ) {
            InlineLyricsView(
                mediaMetadata = mediaMetadata,
                showLyrics = isOverlayVisible,
                positionProvider = positionProvider,
                showFullscreenButton = false,
            )
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(16.dp)
                .size(40.dp)
                .clip(CircleShape)
                .background(closeBg)
                .border(1.dp, closeBorder, CircleShape)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClose,
                ),
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = stringResource(R.string.close),
                tint = closeTint,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
