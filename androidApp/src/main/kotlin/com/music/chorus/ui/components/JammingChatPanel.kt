package pushkar.chorus.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.sync.ServerMessage.ChatMessage
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val QUICK_REACTIONS = listOf("🔥", "❤️", "😂", "🎵", "👏")

/**
 * In-room Jamming Chat panel supporting:
 * - Grouped left/right bubbles with asymmetric tails, avatars, and timestamps
 * - Animated 3-dot live typing indicator
 * - Tap/long-press quick emoji reactions
 * - Reply-to quote bar above the rounded composer
 * - Full Default M3, Monochrome, and Nothing OS styling
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JammingChatPanel(
    messages: List<ChatMessage>,
    myUserId: String?,
    isConnected: Boolean,
    chatInput: String,
    typingUsers: List<String> = emptyList(),
    onInputChange: (String) -> Unit,
    onSend: (text: String, replyTo: ChatMessage?) -> Unit,
    onReact: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var reactingToId by remember { mutableStateOf<String?>(null) }
    var isExpanded by remember { mutableStateOf(false) }
    val localReactions = remember { mutableStateMapOf<String, MutableMap<String, Int>>() }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Surface(
        shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
        color = if (isNothing) tokens.surface1 else colors.surfaceContainer,
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (isConnected) (if (isNothing) NothingRed else Color(0xFF22C55E)) else colors.outline),
                    )
                    Text(
                        text = if (isNothing) "CHAT ROOM" else "Chat Room",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = if (isConnected) "Live" else "Connecting…",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                    )
                    if (messages.isNotEmpty()) {
                        Surface(
                            onClick = { isExpanded = !isExpanded },
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        ) {
                            Text(
                                text = if (isExpanded) "Compact" else "Expand",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            // Messages area
            if (messages.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isNothing) tokens.surface2 else colors.surfaceContainerLow),
                ) {
                    Text(
                        text = "No messages yet. Say hi to your room!",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                    )
                }
            } else {
                val chatHeight by animateDpAsState(
                    targetValue = if (isExpanded) 460.dp else 220.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = 360f,
                    ),
                    label = "jammingChatHeight",
                )
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chatHeight)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isNothing) tokens.canvas.copy(alpha = 0.45f) else colors.surfaceContainerLow)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                ) {
                    itemsIndexed(messages, key = { idx, m -> m.id.ifBlank { "${idx}_${m.sentAtMs}" } }) { idx, msg ->
                        val isMine = msg.userId == myUserId
                        val prevSame = idx > 0 && messages[idx - 1].userId == msg.userId
                        val bubbleShape = RoundedCornerShape(
                            topStart = if (!isMine && prevSame) 6.dp else 18.dp,
                            topEnd = if (isMine && prevSame) 6.dp else 18.dp,
                            bottomStart = if (!isMine) 4.dp else 18.dp,
                            bottomEnd = if (isMine) 4.dp else 18.dp,
                        )
                        val bubbleBg = if (isMine) {
                            if (isNothing) NothingRed else colors.primaryContainer
                        } else {
                            if (isNothing) tokens.surface2 else colors.surfaceContainerHighest
                        }
                        val bubbleFg = if (isMine) {
                            if (isNothing) Color.White else colors.onPrimaryContainer
                        } else {
                            if (isNothing) tokens.textPrimary else colors.onSurface
                        }
                        val ts = remember(msg.sentAtMs) {
                            if (msg.sentAtMs > 0L) timeFormatter.format(Date(msg.sentAtMs)) else ""
                        }
                        val reactions = localReactions[msg.id].orEmpty()

                        Column(
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 140),
                                    placementSpec = spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = 420f,
                                    ),
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                if (!isMine) {
                                    if (!prevSame) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(if (isNothing) tokens.surface2 else colors.secondaryContainer),
                                        ) {
                                            Text(
                                                text = msg.username.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isNothing) NothingRed else colors.onSecondaryContainer,
                                            )
                                        }
                                    } else {
                                        Spacer(Modifier.width(28.dp))
                                    }
                                    Spacer(Modifier.width(6.dp))
                                }

                                Surface(
                                    shape = bubbleShape,
                                    color = bubbleBg,
                                    border = if (isNothing && !isMine) BorderStroke(1.dp, tokens.border) else null,
                                    modifier = Modifier
                                        .widthIn(max = 260.dp)
                                        .combinedClickable(
                                            onClick = {
                                                reactingToId = if (reactingToId == msg.id) null else msg.id
                                            },
                                            onLongClick = { replyingTo = msg },
                                        ),
                                ) {
                                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                        if (!isMine && !prevSame) {
                                            Text(
                                                text = msg.username,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isNothing) NothingRed else colors.primary,
                                            )
                                        }
                                        Text(
                                            text = msg.text,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = bubbleFg,
                                        )
                                        if (ts.isNotEmpty()) {
                                            Text(
                                                text = ts,
                                                fontSize = 10.sp,
                                                color = bubbleFg.copy(alpha = 0.65f),
                                                modifier = Modifier.align(Alignment.End).padding(top = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            // Quick reaction picker on tap
                            AnimatedVisibility(visible = reactingToId == msg.id, enter = fadeIn(), exit = fadeOut()) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, if (isNothing) tokens.border else colors.outlineVariant),
                                    modifier = Modifier.padding(top = 4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        QUICK_REACTIONS.forEach { emoji ->
                                            Text(
                                                text = emoji,
                                                fontSize = 16.sp,
                                                modifier = Modifier.clickable {
                                                    val map = localReactions.getOrPut(msg.id) { mutableMapOf() }
                                                    map[emoji] = (map[emoji] ?: 0) + 1
                                                    onReact(msg.id, emoji)
                                                    reactingToId = null
                                                },
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Reply,
                                            contentDescription = "Reply",
                                            tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clickable {
                                                    replyingTo = msg
                                                    reactingToId = null
                                                },
                                        )
                                    }
                                }
                            }

                            if (reactions.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(top = 3.dp, start = if (isMine) 0.dp else 34.dp),
                                ) {
                                    reactions.forEach { (emoji, count) ->
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                            border = BorderStroke(0.5.dp, if (isNothing) tokens.border else colors.outlineVariant),
                                        ) {
                                            Text(
                                                text = "$emoji $count",
                                                fontSize = 11.sp,
                                                color = if (isNothing) tokens.textPrimary else colors.onSurface,
                                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Live animated typing indicator
            AnimatedVisibility(visible = typingUsers.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                val inf = rememberInfiniteTransition(label = "typingDots")
                val dot0 by inf.animateFloat(0f, -4f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "d0")
                val dot1 by inf.animateFloat(-4f, 0f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "d1")
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Box(Modifier.size(6.dp).offset(y = dot0.dp).clip(CircleShape).background(if (isNothing) NothingRed else colors.primary))
                        Box(Modifier.size(6.dp).offset(y = dot1.dp).clip(CircleShape).background(if (isNothing) NothingRed else colors.primary))
                        Box(Modifier.size(6.dp).offset(y = dot0.dp).clip(CircleShape).background(if (isNothing) NothingRed else colors.primary))
                    }
                    Text(
                        text = "${typingUsers.joinToString(", ")} is typing…",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                    )
                }
            }

            // Reply preview bar
            AnimatedVisibility(visible = replyingTo != null, enter = fadeIn(), exit = fadeOut()) {
                val target = replyingTo
                if (target != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .height(28.dp)
                                    .background(if (isNothing) NothingRed else colors.primary, RoundedCornerShape(999.dp)),
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = target.username,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isNothing) NothingRed else colors.primary,
                                )
                                Text(
                                    text = target.text,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { replyingTo = null }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Close, contentDescription = "Cancel reply", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Rounded message composer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextField(
                    value = chatInput,
                    onValueChange = onInputChange,
                    placeholder = { Text("Message…") },
                    singleLine = true,
                    shape = CircleShape,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        unfocusedContainerColor = if (isNothing) tokens.surface2 else colors.surfaceContainerLow,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = {
                        val trimmed = chatInput.trim()
                        if (trimmed.isNotEmpty() && isConnected) {
                            onSend(trimmed, replyingTo)
                            replyingTo = null
                        }
                    },
                    enabled = chatInput.isNotBlank() && isConnected,
                    shape = CircleShape,
                    color = if (chatInput.isNotBlank() && isConnected) {
                        if (isNothing) NothingRed else colors.primary
                    } else {
                        if (isNothing) tokens.surface2 else colors.surfaceContainerHighest
                    },
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Send",
                            tint = if (chatInput.isNotBlank() && isConnected) {
                                if (isNothing) Color.White else colors.onPrimary
                            } else {
                                colors.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
