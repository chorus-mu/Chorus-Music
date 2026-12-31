package pushkar.chorus.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import pushkar.chorus.music.R
import pushkar.chorus.music.sync.SyncTrack
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing
import java.util.Locale

/**
 * Inline Jamming room player card embedded directly inside [pushkar.chorus.music.ui.screens.JammingScreen].
 * - Always keeps a calm resting state when no track is playing so nothing abruptly pops in.
 * - Host sees full playback controls (Favorite, Prev, Play/Pause, Next, Mute, Scrubber).
 * - Guests see zero playback controls, a friendly "DJ has the aux" message, and a live Favorite
 *   heart button that saves the host's track directly into the guest's own Liked library.
 * - Both Host and Guests can tap the song title or artist name to open it without interrupting the room.
 */
@Composable
fun JammingRoomPlayerCard(
    currentTrack: SyncTrack?,
    nextTrack: SyncTrack?,
    isPlaying: Boolean,
    positionMs: Long,
    listenerCount: Int,
    isHost: Boolean,
    canPlayPause: Boolean = isHost,
    canChangeSong: Boolean = isHost,
    isLiked: Boolean,
    isMuted: Boolean,
    onToggleLike: (SyncTrack) -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleMute: () -> Unit,
    onSeek: (Long) -> Unit,
    onTrackTitleClick: (SyncTrack) -> Unit,
    onArtistClick: (SyncTrack) -> Unit,
    livePositionProvider: (() -> Long)? = null,
    liveDurationProvider: (() -> Long)? = null,
    latencyMs: Long = 0L,
    isConnected: Boolean = true,
    isHostOnline: Boolean = true,
    onSyncTap: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)
    val cardColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.3f)
    val cardBorder = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null
    val accentColor = if (isNothing) NothingRed else colors.primary

    var displayPositionMs by remember(currentTrack?.id) {
        mutableLongStateOf((livePositionProvider?.invoke() ?: positionMs).coerceAtLeast(0L))
    }
    var displayDurationMs by remember(currentTrack?.id) {
        mutableLongStateOf(
            (liveDurationProvider?.invoke()?.takeIf { it > 0L } ?: currentTrack?.durationMs ?: 0L).coerceAtLeast(0L)
        )
    }
    var isDraggingSlider by remember { mutableStateOf(false) }

    LaunchedEffect(currentTrack?.id, positionMs, isPlaying, isDraggingSlider) {
        if (isDraggingSlider) return@LaunchedEffect
        val livePos = livePositionProvider?.invoke()?.takeIf { it >= 0L }
        displayPositionMs = (livePos ?: positionMs).coerceAtLeast(0L)
        val liveDur = liveDurationProvider?.invoke()?.takeIf { it > 0L }
        if (liveDur != null) {
            displayDurationMs = liveDur
        } else if ((currentTrack?.durationMs ?: 0L) > 0L) {
            displayDurationMs = currentTrack!!.durationMs
        }
        if (currentTrack == null) return@LaunchedEffect
        if (livePositionProvider != null) {
            while (true) {
                val p = livePositionProvider.invoke()
                if (p >= 0L) displayPositionMs = p
                val d = liveDurationProvider?.invoke()
                if (d != null && d > 0L) displayDurationMs = d
                if (!isPlaying) break
                delay(300L)
            }
        } else if (isPlaying) {
            val maxMs = displayDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
            while (displayPositionMs < maxMs) {
                delay(1_000L)
                displayPositionMs = (displayPositionMs + 1_000L).coerceAtMost(maxMs)
            }
        }
    }

    val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    Card(
        shape = cardShape,
        colors = CardDefaults.cardColors(
            containerColor = if (hasWash) Color.Transparent else cardColor,
        ),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (hasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = cardColor,
                        shape = cardShape,
                        isPrimary = false,
                    )
                } else {
                    Modifier
                }
            ),
    ) {
        AnimatedContent(
            targetState = currentTrack,
            contentKey = { it?.id ?: "__idle__" },
            transitionSpec = {
                (fadeIn(tween(220)) + scaleIn(
                    initialScale = 0.97f,
                    animationSpec = spring(
                        dampingRatio = 0.85f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )).togetherWith(fadeOut(tween(160)) + scaleOut(targetScale = 0.98f))
            },
            label = "jammingRoomTrackTransition",
        ) { track ->
            if (track == null) {
                // Calm resting state so nothing abruptly expands when the host presses play.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.music_note),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHost) "Ready to play" else "Waiting for host to play a song…",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = if (isHost) {
                                "Pick any track to start jamming with $listenerCount ${if (listenerCount == 1) "listener" else "listeners"}"
                            } else {
                                "The room player will light up once the DJ hits play"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Status header + Tiny Live Sync Pill
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            ) {
                                val waitingForHost = !isHost && !isHostOnline
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                waitingForHost -> Color(0xFFF59E0B)
                                                isPlaying -> if (isNothing) NothingRed else Color(0xFF22C55E)
                                                else -> colors.outline
                                            },
                                        ),
                                )
                                Text(
                                    text = when {
                                        waitingForHost -> "Waiting for host…"
                                        isPlaying -> "Playing in Room"
                                        else -> "Paused in Room"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.onSurface,
                                )
                            }
                        }
                        val syncDotColor = when {
                            !isConnected -> Color(0xFFF59E0B)
                            latencyMs <= 0L -> Color(0xFF22C55E)
                            latencyMs < 80L -> Color(0xFF22C55E)
                            latencyMs < 250L -> Color(0xFFF59E0B)
                            else -> Color(0xFFEF4444)
                        }
                        val syncText = when {
                            !isConnected -> "Reconnecting…"
                            latencyMs <= 0L -> "In Sync"
                            latencyMs < 80L -> "${latencyMs}ms · In Sync"
                            latencyMs < 250L -> "${latencyMs}ms"
                            else -> "${latencyMs}ms · Sync"
                        }
                        Surface(
                            onClick = onSyncTap,
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh.copy(alpha = 0.72f),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(syncDotColor),
                                )
                                Text(
                                    text = syncText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "$listenerCount listening",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.onSurfaceVariant,
                        )
                    }

                    // Artwork + clickable title/artist + Up Next
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(58.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
                        ) {
                            if (!track.thumbnail.isNullOrBlank()) {
                                AsyncImage(
                                    model = track.thumbnail,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize(),
                                )
                            } else {
                                Icon(
                                    painter = painterResource(R.drawable.music_note),
                                    contentDescription = null,
                                    tint = colors.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onTrackTitleClick(track) },
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { onArtistClick(track) },
                            )
                            AnimatedVisibility(
                                visible = nextTrack != null,
                                enter = fadeIn(tween(180)) + expandVertically(),
                                exit = fadeOut(tween(140)) + shrinkVertically(),
                            ) {
                                Text(
                                    text = "Next: ${nextTrack?.title.orEmpty()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp),
                                )
                            }
                        }
                    }

                    // Progress bar (interactive for host, read-only for guests)
                    val durationMs = displayDurationMs.takeIf { it > 0L } ?: track.durationMs.coerceAtLeast(1L)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        if (isHost || canChangeSong) {
                            ChorusSlider(
                                value = (displayPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { frac ->
                                    isDraggingSlider = true
                                    displayPositionMs = (frac * durationMs).toLong()
                                },
                                onValueChangeFinished = {
                                    isDraggingSlider = false
                                    onSeek(displayPositionMs)
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = colors.surfaceContainerHighest,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(24.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHighest),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth((displayPositionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f))
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(accentColor),
                                )
                            }
                        }
                        Row(
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = formatJamTime(displayPositionMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                            Text(
                                text = if (track.durationMs > 0L) formatJamTime(track.durationMs) else "--:--",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }

                    // Role-aware controls row
                    if (isHost || canChangeSong) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            JamFavoriteCircleButton(
                                isLiked = isLiked,
                                isNothing = isNothing,
                                onClick = { onToggleLike(track) },
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                IconButton(
                                    onClick = onPrev,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_previous),
                                        contentDescription = "Previous",
                                        tint = colors.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Surface(
                                    onClick = onPlayPause,
                                    shape = CircleShape,
                                    color = accentColor,
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                            contentDescription = if (isPlaying) "Pause" else "Play",
                                            tint = if (isNothing) Color.White else colors.onPrimary,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = onNext,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.skip_next),
                                        contentDescription = "Next",
                                        tint = colors.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = onToggleMute,
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isNothing) tokens.surface2 else colors.surfaceContainerHigh),
                            ) {
                                Icon(
                                    painter = painterResource(if (isMuted) R.drawable.volume_off else R.drawable.volume_up),
                                    contentDescription = if (isMuted) "Unmute" else "Mute",
                                    tint = colors.onSurface,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    } else {
                        // Guests keep the Favorite heart active; playback stays Host-only with fun copy.
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                            ) {
                                Text(
                                    text = if (canPlayPause) {
                                        "Tap Play/Pause or ♥ to save"
                                    } else {
                                        "DJ has the aux 🎶 — tap ♥ to keep what you love"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                if (canPlayPause) {
                                    Surface(
                                        onClick = onPlayPause,
                                        shape = CircleShape,
                                        color = accentColor,
                                        modifier = Modifier.size(38.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(if (isPlaying) R.drawable.pause else R.drawable.play),
                                                contentDescription = if (isPlaying) "Pause" else "Play",
                                                tint = if (isNothing) Color.White else colors.onPrimary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                                JamFavoriteCircleButton(
                                    isLiked = isLiked,
                                    isNothing = isNothing,
                                    onClick = { onToggleLike(track) },
                                )
                            }
                        }

                        // Friendly, calm note about local playback being paused during the Jam.
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                        ) {
                            Text(
                                text = "🎧",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "You're vibing with the room right now — leave whenever you want to spin your own tracks!",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JamFavoriteCircleButton(
    isLiked: Boolean,
    isNothing: Boolean,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val tokens = MaterialTheme.nothing
    val likedColor = if (isNothing) NothingRed else colors.error
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .border(
                    width = if (isNothing) tokens.borderWidth else 1.dp,
                    color = if (isLiked) likedColor.copy(alpha = 0.55f) else colors.outline.copy(alpha = 0.3f),
                    shape = CircleShape,
                )
                .background(
                    color = if (isLiked) likedColor.copy(alpha = 0.14f) else Color.Transparent,
                    shape = CircleShape,
                ),
        )
        pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
            liked = isLiked,
            iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
            iconSize = 20.dp,
            unlikedTint = colors.onSurfaceVariant,
        )
    }
}

private fun formatJamTime(ms: Long): String {
    val totalSec = (ms / 1_000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.ROOT, "%02d:%02d", min, sec)
}
