package pushkar.chorus.music.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Immutable
internal data class VideoSubtitleLine(
    val startMs: Long,
    val endMs: Long? = null,
    val text: String,
)

private const val SUBTITLE_GAP_HIDE_MS = 5_000L
private const val SUBTITLE_DEFAULT_LINE_MS = 4_000L
private const val SUBTITLE_END_GRACE_MS = 2_000L

/**
 * Draggable, gap-aware synced caption overlay for fullscreen/landscape video playback.
 * Automatically hides during long intros (>5s), instrumental gaps (>5s), and after the final line,
 * and smoothly clears bottom transport controls via [bottomPadding].
 */
@Composable
internal fun VideoSubtitleOverlay(
    lines: List<VideoSubtitleLine>,
    positionMs: Long,
    offset: IntOffset,
    onOffsetChange: (IntOffset) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 120.dp,
) {
    if (lines.isEmpty()) return

    val latestOffset by rememberUpdatedState(offset)
    val latestOnOffsetChange by rememberUpdatedState(onOffsetChange)

    val currentIndex = remember(lines, positionMs) {
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].startMs <= positionMs) idx = i else break
        }
        idx
    }

    val currentLine = lines.getOrNull(currentIndex)
    val nextLine = lines.getOrNull(currentIndex + 1)
    val lineEndMs = currentLine?.let { line ->
        line.endMs?.takeIf { it > line.startMs }
            ?: nextLine?.startMs
            ?: (line.startMs + SUBTITLE_DEFAULT_LINE_MS)
    } ?: 0L

    val inSignificantGap =
        currentLine != null &&
            nextLine != null &&
            positionMs > lineEndMs &&
            (nextLine.startMs - lineEndMs) > SUBTITLE_GAP_HIDE_MS

    val afterLastLine =
        currentLine != null &&
            nextLine == null &&
            positionMs > lineEndMs + SUBTITLE_END_GRACE_MS

    val beforeFirstLine =
        currentIndex == -1 &&
            lines.first().startMs > SUBTITLE_GAP_HIDE_MS &&
            positionMs < lines.first().startMs

    val isVisible = currentLine != null &&
        currentLine.text.isNotBlank() &&
        !inSignificantGap &&
        !afterLastLine &&
        !beforeFirstLine

    Box(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = 24.dp,
                end = 24.dp,
                bottom = bottomPadding.coerceAtLeast(0.dp),
            ),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedVisibility(
            visible = isVisible,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .offset { offset }
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        latestOnOffsetChange(
                            IntOffset(
                                (latestOffset.x + dragAmount.x).roundToInt(),
                                (latestOffset.y + dragAmount.y).roundToInt(),
                            ),
                        )
                    }
                },
        ) {
            Surface(
                color = Color.Black.copy(alpha = 0.78f),
                shape = MaterialTheme.shapes.large,
                modifier = Modifier
                    .wrapContentSize(Alignment.Center)
                    .widthIn(min = 140.dp, max = 680.dp),
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedContent(
                        targetState = currentLine?.text.orEmpty(),
                        transitionSpec = {
                            (fadeIn(tween(180)) + slideInVertically(tween(180)) { it / 4 })
                                .togetherWith(fadeOut(tween(140)))
                        },
                        label = "videoSubtitleSwitch",
                    ) { text ->
                        Text(
                            text = text,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            ),
                            color = Color.White,
                        )
                    }
                }
            }
        }
    }
}
