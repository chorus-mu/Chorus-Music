package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.NothingMotion
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.nothing
import kotlin.random.Random

/**
 * Original Chorus Nothing OS indicator: symmetrical 5x3 center-out stepped LED wave
 * inspired by industrial hardware dot-matrix boards, with a Nothing Red center heartbeat dot.
 */
@Composable
fun NothingDotEqualizer(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    columns: Int = 5,
    rows: Int = 3,
    dotSize: Dp = 3.dp,
    dotSpacing: Dp = 2.5.dp,
    activeColor: Color = MaterialTheme.nothing.textPrimary,
    inactiveColor: Color = MaterialTheme.nothing.textMuted.copy(alpha = 0.25f),
    peakColor: Color = NothingRed,
) {
    val stepIndex = remember { Animatable(0f) }
    LaunchedEffect(isPlaying) {
        if (!isPlaying) {
            stepIndex.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            stepIndex.animateTo(
                targetValue = 4f,
                animationSpec = tween(durationMillis = 880, easing = androidx.compose.animation.core.LinearEasing),
            )
            stepIndex.snapTo(0f)
        }
    }

    val centerCol = columns / 2
    val centerRow = rows / 2
    val phase = stepIndex.value.toInt().coerceIn(0, 3)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(dotSpacing),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(columns) { col ->
            val colDist = kotlin.math.abs(col - centerCol)
            Column(
                verticalArrangement = Arrangement.spacedBy(dotSpacing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                repeat(rows) { row ->
                    val rowDist = kotlin.math.abs(row - centerRow)
                    val isCenter = col == centerCol && row == centerRow
                    val waveDist = (phase - colDist + 4) % 4
                    val litAlpha = when {
                        !isPlaying -> if (isCenter) 0.55f else 0.18f
                        isCenter -> if (phase % 2 == 0) 1f else 0.62f
                        waveDist == 0 && rowDist == 0 -> 1f
                        waveDist == 0 && rowDist == 1 -> 0.72f
                        waveDist == 1 && rowDist == 0 -> 0.52f
                        else -> 0.18f
                    }
                    Box(
                        modifier = Modifier
                            .size(dotSize)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isCenter -> peakColor.copy(alpha = litAlpha)
                                    litAlpha > 0.3f -> activeColor.copy(alpha = litAlpha)
                                    else -> inactiveColor
                                },
                            ),
                    )
                }
            }
        }
    }
}

/**
 * Red-dot status pill with uppercase JetBrains Mono label.
 */
@Composable
fun NothingStatusPill(
    label: String,
    modifier: Modifier = Modifier,
    dotColor: Color = NothingRed,
    showDot: Boolean = true,
) {
    val tokens = MaterialTheme.nothing
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = tokens.surface1,
        border = BorderStroke(tokens.borderWidth, tokens.border),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
            }
            Text(
                text = label.uppercase(),
                style = NothingTextStyles.monoBadge,
                color = tokens.textPrimary,
                maxLines = 1,
            )
        }
    }
}

/**
 * DotGothic16 uppercase section header with a subtle Nothing Red indicator dot.
 */
@Composable
fun NothingSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    showRedDot: Boolean = true,
    showDivider: Boolean = true,
) {
    val tokens = MaterialTheme.nothing
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (showRedDot) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(NothingRed),
                )
            }
            Text(
                text = title.uppercase(),
                style = NothingTextStyles.sectionHeader,
                color = tokens.textSecondary,
            )
        }
        if (showDivider) {
            Spacer(modifier = Modifier.height(6.dp))
            NothingDottedDivider(color = tokens.border)
        }
    }
}

/**
 * Flat hairline-bordered Nothing OS card container.
 */
@Composable
fun NothingSurfaceCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val tokens = MaterialTheme.nothing
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(tokens.cardRadius),
        color = tokens.surface1,
        border = BorderStroke(tokens.borderWidth, tokens.border),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun NothingDivider(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(MaterialTheme.nothing.borderWidth)
            .background(MaterialTheme.nothing.border),
    )
}
