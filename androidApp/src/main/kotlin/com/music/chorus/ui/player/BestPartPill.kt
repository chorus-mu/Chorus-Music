package pushkar.chorus.music.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

private const val BEST_PART_AHEAD_SLACK_MS = 400L
private const val BEST_PART_HEARD_WINDOW_MS = 20_000L
private const val BEST_PART_AUTO_HIDE_MS = 8_000L
private const val BEST_PART_FADE_MS = 280

/**
 * Compact, non-persistent full-player pill for the Best Part jump control.
 * Appears while playback is ahead of the detected peak/chorus and not crossmixing;
 * vanishes smoothly on tap, when reaching the best part, or after [BEST_PART_AUTO_HIDE_MS].
 */
@Composable
fun BestPartPill(
    songId: String,
    bestPartMs: Long?,
    enabled: Boolean,
    contentColor: Color,
    positionProvider: () -> Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isMixing: Boolean = false,
) {
    if (!enabled || songId.isBlank() || bestPartMs == null) return

    val haptics = LocalHapticFeedback.current
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val fg = if (isNothing) tokens.textPrimary else contentColor
    val border = if (isNothing) tokens.border else contentColor.copy(alpha = 0.28f)
    val bg = if (isNothing) tokens.surface1 else contentColor.copy(alpha = 0.12f)
    val currentPositionProvider by rememberUpdatedState(positionProvider)

    var heard by remember(songId) { mutableStateOf(false) }
    var expired by remember(songId) { mutableStateOf(false) }
    val isAhead by remember(bestPartMs) {
        derivedStateOf { currentPositionProvider() < bestPartMs - BEST_PART_AHEAD_SLACK_MS }
    }
    val reaching by remember(bestPartMs) {
        derivedStateOf {
            currentPositionProvider() in (bestPartMs - BEST_PART_AHEAD_SLACK_MS)..(bestPartMs + BEST_PART_HEARD_WINDOW_MS)
        }
    }
    LaunchedEffect(reaching) {
        if (reaching) heard = true
    }

    val isVisible = isAhead && !heard && !expired && !isMixing
    LaunchedEffect(songId, isVisible) {
        if (isVisible) {
            delay(BEST_PART_AUTO_HIDE_MS)
            expired = true
        }
    }

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(tween(BEST_PART_FADE_MS)),
        exit = fadeOut(tween(BEST_PART_FADE_MS)),
        modifier = modifier,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = bg,
            border = BorderStroke(1.dp, border),
            modifier = Modifier.clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                heard = true
                onSeek(bestPartMs)
            },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (isNothing) "BEST PART" else "Best Part",
                    color = fg,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}
