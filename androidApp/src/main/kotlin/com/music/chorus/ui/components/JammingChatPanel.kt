package pushkar.chorus.music.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import coil3.compose.AsyncImage
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.sync.ServerMessage.ChatMessage
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.sqrt

private val QUICK_REACTIONS = listOf("🔥", "❤️", "😂", "🎵", "👏", "😮")

private data class KeyedChatMessage(
    val key: String,
    val message: ChatMessage,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun JammingChatPanel(
    messages: List<ChatMessage>,
    myUserId: String?,
    isConnected: Boolean,
    chatInput: String,
    typingUsers: List<String> = emptyList(),
    mentionMembers: List<String> = emptyList(),
    replyLookup: Map<String, ChatMessage> = emptyMap(),
    currentTrackTitle: String? = null,
    nextTrackTitle: String? = null,
    currentTrackArtwork: String? = null,
    isRoomPlaying: Boolean = false,
    latestPlaybackEvent: String? = null,
    lyricsContent: (@Composable (Modifier) -> Unit)? = null,
    onInputChange: (String) -> Unit,
    onSend: (text: String, replyTo: ChatMessage?) -> Unit,
    onReact: (messageId: String, emoji: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // Separate list states so the inline card and expanded Dialog never fight over one LazyListState.
    val inlineListState = rememberLazyListState()
    val expandedListState = rememberLazyListState()

    var replyingTo by remember { mutableStateOf<ChatMessage?>(null) }
    var reactingToId by remember { mutableStateOf<String?>(null) }
    var highlightedMessageKey by remember { mutableStateOf<String?>(null) }
    var isExpanded by remember { mutableStateOf(false) }
    var isClosingExpanded by remember { mutableStateOf(false) }
    var activeChatTab by remember { mutableStateOf(0) } // 0 = All, 1 = Replies, 2 = Lyrics
    var inlineCardBounds by remember { mutableStateOf<Rect?>(null) }
    val expandProgress = remember { Animatable(0f) }

    // Selection, local delete-for-me, and Undo state (matching WhatsApp/Telegram UX).
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var deletedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var lastDeletedBatch by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    // Per-message reaction counts and the current user's selected emoji for toggle/switch behavior.
    val localReactions = remember { mutableStateMapOf<String, Map<String, Int>>() }
    val myReactions = remember { mutableStateMapOf<String, String>() }
    val timeFormatter = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }

    // Build stable, guaranteed-unique keys independent of deletions.
    val keyedMessages = remember(messages) {
        val seen = HashMap<String, Int>(messages.size)
        messages.mapIndexed { idx, msg ->
            val base = msg.id.ifBlank { "${msg.userId}_${msg.sentAtMs}_${msg.text.hashCode()}" }
            val count = seen.getOrDefault(base, 0)
            seen[base] = count + 1
            val uniqueKey = if (count == 0 && msg.id.isNotBlank()) base else "${base}_#${count}_${idx}"
            KeyedChatMessage(key = uniqueKey, message = msg)
        }
    }

    val visibleMessages = remember(keyedMessages, deletedKeys) {
        keyedMessages.filterNot {
            it.key in deletedKeys ||
                it.message.text.startsWith("__EVENT__:") ||
                it.message.text.startsWith("__TYPING__:") ||
                it.message.text.startsWith("__RTC__:")
        }
    }

    fun requestCollapse() {
        if (isClosingExpanded || !isExpanded) return
        isClosingExpanded = true
        scope.launch {
            expandProgress.animateTo(
                targetValue = 0f,
                animationSpec = if (ChorusMotion.isThermalSafe) {
                    tween(durationMillis = 150, easing = ChorusMotion.EaseGlide)
                } else {
                    spring(
                        dampingRatio = 0.86f,
                        stiffness = 420f,
                        visibilityThreshold = 0.002f,
                    )
                },
            )
            isExpanded = false
            isClosingExpanded = false
        }
    }

    LaunchedEffect(isExpanded) {
        if (isExpanded) {
            isClosingExpanded = false
            expandProgress.snapTo(0f)
            val totalItems = visibleMessages.size + if (typingUsers.isNotEmpty()) 1 else 0
            if (totalItems > 0) {
                expandedListState.scrollToItem(totalItems - 1)
            }
            expandProgress.animateTo(
                targetValue = 1f,
                animationSpec = if (ChorusMotion.isThermalSafe) {
                    tween(durationMillis = 180, easing = ChorusMotion.EaseGlide)
                } else {
                    ChorusMotion.OverlaySpring
                },
            )
        }
    }

    LaunchedEffect(visibleMessages.size, typingUsers.isNotEmpty(), isExpanded) {
        val totalItems = visibleMessages.size + if (typingUsers.isNotEmpty()) 1 else 0
        if (totalItems > 0) {
            val activeState = if (isExpanded) expandedListState else inlineListState
            activeState.animateScrollToItem(totalItems - 1)
        }
    }

    LaunchedEffect(highlightedMessageKey) {
        if (highlightedMessageKey != null) {
            delay(1_100L)
            highlightedMessageKey = null
        }
    }

    LaunchedEffect(lastDeletedBatch) {
        if (lastDeletedBatch.isNotEmpty()) {
            delay(4_500L)
            lastDeletedBatch = emptySet()
        }
    }

    fun toggleReaction(messageId: String, emoji: String) {
        val current = myReactions[messageId]
        val counts = localReactions[messageId].orEmpty().toMutableMap()
        if (current == emoji) {
            myReactions.remove(messageId)
            val next = (counts[emoji] ?: 1) - 1
            if (next <= 0) counts.remove(emoji) else counts[emoji] = next
        } else {
            if (current != null) {
                val oldNext = (counts[current] ?: 1) - 1
                if (oldNext <= 0) counts.remove(current) else counts[current] = oldNext
            }
            myReactions[messageId] = emoji
            counts[emoji] = (counts[emoji] ?: 0) + 1
        }
        localReactions[messageId] = counts
        onReact(messageId, emoji)
    }

    fun copySelectedMessages() {
        val chosen = visibleMessages.filter { it.key in selectedKeys }.map { it.message }
        if (chosen.isEmpty()) return
        val text = if (chosen.size == 1) {
            chosen.first().text
        } else {
            chosen.joinToString("\n") { "${it.username}: ${it.text}" }
        }
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("Chat messages", text))
        Toast.makeText(
            context,
            if (chosen.size == 1) "Message copied" else "${chosen.size} messages copied",
            Toast.LENGTH_SHORT,
        ).show()
        selectedKeys = emptySet()
        reactingToId = null
    }

    val isSelectionMode = selectedKeys.isNotEmpty()

    if (showDeleteConfirm && selectedKeys.isNotEmpty()) {
        val count = selectedKeys.size
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = {
                Text(
                    text = if (count == 1) "Delete message?" else "Delete $count messages?",
                )
            },
            text = {
                Text(
                    text = if (count == 1) {
                        "This message will be removed from your view in this chat."
                    } else {
                        "These messages will be removed from your view in this chat."
                    },
                )
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val batch = selectedKeys
                        deletedKeys = deletedKeys + batch
                        lastDeletedBatch = batch
                        selectedKeys = emptySet()
                        reactingToId = null
                        showDeleteConfirm = false
                    },
                ) {
                    Text(
                        text = "Delete for me",
                        color = if (isNothing) NothingRed else colors.error,
                    )
                }
            },
        )
    }

    val chatBody: @Composable (fullScreen: Boolean, listState: LazyListState) -> Unit = { fullScreen, listState ->
        Column(
            modifier = Modifier
                .then(if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth())
                .padding(14.dp),
        ) {
            // Header — transforms into contextual selection bar when messages are selected
            if (isSelectionMode) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        IconButton(
                            onClick = {
                                selectedKeys = emptySet()
                                reactingToId = null
                            },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Cancel selection",
                                tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Text(
                            text = if (selectedKeys.size == 1) "1 Selected" else "${selectedKeys.size} Selected",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (selectedKeys.size == 1) {
                            val singleMsg = visibleMessages.firstOrNull { it.key in selectedKeys }?.message
                            if (singleMsg != null) {
                                IconButton(
                                    onClick = {
                                        replyingTo = singleMsg
                                        selectedKeys = emptySet()
                                        reactingToId = null
                                    },
                                    modifier = Modifier.size(34.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Reply,
                                        contentDescription = "Reply",
                                        tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = { copySelectedMessages() },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = "Copy",
                                tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        IconButton(
                            onClick = { showDeleteConfirm = true },
                            modifier = Modifier.size(34.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Delete,
                                contentDescription = "Delete for me",
                                tint = if (isNothing) NothingRed else colors.error,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                }
            } else {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isConnected) (if (isNothing) NothingRed else Color(0xFF22C55E))
                                    else colors.outline,
                                ),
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
                        if (fullScreen) {
                            Surface(
                                onClick = { requestCollapse() },
                                shape = RoundedCornerShape(999.dp),
                                color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Collapse chat",
                                        tint = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = "Collapse",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            if (lyricsContent != null) {
                                Surface(
                                    onClick = {
                                        activeChatTab = 2
                                        isExpanded = true
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = "♪ Lyrics",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                            if (visibleMessages.isNotEmpty() || typingUsers.isNotEmpty() || lyricsContent != null) {
                                Surface(
                                    onClick = {
                                        if (activeChatTab == 2) activeChatTab = 0
                                        isExpanded = true
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = "Expand",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Read-only live room playback strip (fixed height, smooth crossfade — never pops or jumps).
            if (!currentTrackTitle.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (isNothing) tokens.surface2 else colors.surfaceContainerLow,
                    border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    AnimatedContent(
                        targetState = Triple(currentTrackTitle, nextTrackTitle, isRoomPlaying),
                        contentKey = { it.first },
                        transitionSpec = {
                            fadeIn(tween(200)).togetherWith(fadeOut(tween(150)))
                        },
                        label = "chatPlaybackStrip",
                    ) { (title, next, playing) ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .padding(horizontal = 10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (isNothing) tokens.surface1 else colors.surfaceContainerHigh),
                            ) {
                                if (!currentTrackArtwork.isNullOrBlank()) {
                                    AsyncImage(
                                        model = currentTrackArtwork,
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize(),
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isNothing) tokens.textPrimary else colors.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                if (!next.isNullOrBlank()) {
                                    Text(
                                        text = "Next: $next",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (playing) (if (isNothing) NothingRed else Color(0xFF22C55E))
                                                else colors.outline,
                                            ),
                                    )
                                    Text(
                                        text = if (playing) "Playing" else "Paused",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(
                visible = !latestPlaybackEvent.isNullOrBlank(),
                enter = fadeIn(tween(if (ChorusMotion.isThermalSafe) 120 else 220, easing = ChorusMotion.EaseGlide)),
                exit = fadeOut(tween(if (ChorusMotion.isThermalSafe) 100 else 160, easing = ChorusMotion.EaseGlide)),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerLow,
                    ) {
                        Text(
                            text = latestPlaybackEvent.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (fullScreen && (visibleMessages.isNotEmpty() || lyricsContent != null)) {
                val replyCount = remember(visibleMessages, replyLookup) {
                    visibleMessages.count {
                        replyLookup[it.message.id] != null || replyLookup[it.message.text] != null
                    }
                }
                val tabItems = buildList {
                    add(Triple(0, "All", visibleMessages.size))
                    add(Triple(1, "Replies", replyCount))
                    if (lyricsContent != null) add(Triple(2, "Lyrics", 0))
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                ) {
                    tabItems.forEach { (tabIdx, label, count) ->
                        val selected = activeChatTab == tabIdx
                        Surface(
                            onClick = { activeChatTab = tabIdx },
                            shape = RoundedCornerShape(999.dp),
                            color = when {
                                selected && isNothing -> NothingRed
                                selected -> colors.primary
                                isNothing -> tokens.surface2
                                else -> colors.surfaceContainerHigh
                            },
                        ) {
                            Text(
                                text = if (count > 0) "$label · $count" else label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    selected && isNothing -> Color.White
                                    selected -> colors.onPrimary
                                    isNothing -> tokens.textSecondary
                                    else -> colors.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }

            val showingLyricsTab = fullScreen && activeChatTab == 2 && lyricsContent != null
            if (showingLyricsTab) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (isNothing) tokens.canvas else colors.surfaceVariant.copy(alpha = 0.25f)),
                ) {
                    lyricsContent(Modifier.fillMaxSize())
                }
            } else if (visibleMessages.isEmpty() && typingUsers.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fullScreen) Modifier.weight(1f) else Modifier.height(110.dp))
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
                val maxSwipePx = with(density) { 64.dp.toPx() }
                val triggerSwipePx = with(density) { 44.dp.toPx() }
                val displayMessages = remember(visibleMessages, activeChatTab, replyLookup) {
                    if (activeChatTab == 1) {
                        visibleMessages.filter {
                            replyLookup[it.message.id] != null || replyLookup[it.message.text] != null
                        }
                    } else {
                        visibleMessages
                    }
                }

                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (fullScreen) Modifier.weight(1f) else Modifier.height(240.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isNothing) tokens.canvas.copy(alpha = 0.45f) else colors.surfaceContainerLow),
                ) {
                    itemsIndexed(
                        items = displayMessages,
                        key = { _, item -> item.key },
                        contentType = { _, _ -> "chat_bubble" },
                    ) { idx, item ->
                        val msg = item.message
                        val msgKey = item.key
                        val isMine = msg.userId == myUserId
                        val prevSame = idx > 0 && displayMessages[idx - 1].message.userId == msg.userId
                        val nextSame = idx < displayMessages.lastIndex && displayMessages[idx + 1].message.userId == msg.userId
                        val topGap = if (idx == 0) 0.dp else if (prevSame) 1.5.dp else 5.dp
                        val isSelected = msgKey in selectedKeys

                        val bubbleShape = RoundedCornerShape(
                            topStart = if (!isMine && !prevSame) 4.dp else if (!isMine) 5.dp else 14.dp,
                            topEnd = if (isMine && !prevSame) 4.dp else if (isMine) 5.dp else 14.dp,
                            bottomStart = if (!isMine && nextSame) 5.dp else 14.dp,
                            bottomEnd = if (isMine && nextSame) 5.dp else 14.dp,
                        )
                        val baseBubbleBg = if (isMine) {
                            if (isNothing) NothingRed else colors.primaryContainer
                        } else {
                            if (isNothing) tokens.surface2 else colors.surfaceContainerHighest
                        }
                        val bubbleBg = if (highlightedMessageKey == msgKey) {
                            (if (isNothing) NothingRed else colors.primary).copy(alpha = 0.32f)
                        } else {
                            baseBubbleBg
                        }
                        val rowHighlightBg = if (isSelected) {
                            (if (isNothing) NothingRed else colors.primary).copy(alpha = 0.14f)
                        } else {
                            Color.Transparent
                        }
                        val bubbleFg = if (isMine) {
                            if (isNothing) Color.White else colors.onPrimaryContainer
                        } else {
                            if (isNothing) tokens.textPrimary else colors.onSurface
                        }
                        val ts = remember(msg.sentAtMs) {
                            if (msg.sentAtMs > 0L) timeFormatter.format(Date(msg.sentAtMs)) else ""
                        }
                        val quotedMsg = replyLookup[msg.id] ?: replyLookup[msg.text]
                        val reactions = localReactions[msgKey].orEmpty()
                        val myEmoji = myReactions[msgKey]

                        val swipeOffsetX = remember(msgKey) { Animatable(0f) }
                        var hapticFired by remember(msgKey) { mutableStateOf(false) }
                        val swipeProgress = (swipeOffsetX.value / triggerSwipePx).coerceIn(0f, 1f)
                        val entryProgress = remember(msgKey) { Animatable(if (idx >= displayMessages.lastIndex) 0f else 1f) }
                        LaunchedEffect(msgKey) {
                            if (entryProgress.value < 1f) {
                                entryProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = ChorusMotion.jammingChatSpec(),
                                )
                            }
                        }

                        Column(
                            horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = topGap)
                                .graphicsLayer {
                                    val p = entryProgress.value
                                    val scale = 0.88f + 0.12f * p
                                    translationY = (1f - p) * 24.dp.toPx()
                                    scaleX = scale
                                    scaleY = scale
                                    transformOrigin = TransformOrigin(if (isMine) 1f else 0f, 1f)
                                    alpha = 1f
                                }
                                .clip(RoundedCornerShape(8.dp))
                                .background(rowHighlightBg)
                                .animateItem(
                                    fadeInSpec = tween(durationMillis = 60, easing = ChorusMotion.EaseGlide),
                                    fadeOutSpec = tween(durationMillis = if (ChorusMotion.isThermalSafe) 80 else 120, easing = ChorusMotion.EaseGlide),
                                    placementSpec = tween(durationMillis = if (ChorusMotion.isThermalSafe) 110 else 180, easing = ChorusMotion.EaseGlide),
                                ),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                        indication = null,
                                        enabled = isSelectionMode,
                                        onClick = {
                                            selectedKeys = if (isSelected) selectedKeys - msgKey else selectedKeys + msgKey
                                            reactingToId = null
                                        },
                                        onLongClick = {},
                                    )
                                    .then(
                                        if (!isSelectionMode) {
                                            Modifier.pointerInput(msgKey) {
                                                awaitEachGesture {
                                                    val down = awaitFirstDown(requireUnconsumed = false)
                                                    var lockedHorizontal = false
                                                    var totalX = 0f
                                                    val slop = viewConfiguration.touchSlop
                                                    while (!lockedHorizontal) {
                                                        val event = awaitPointerEvent()
                                                        val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                                        if (!ch.pressed) return@awaitEachGesture
                                                        val diff = ch.position - down.position
                                                        if (diff.getDistance() >= slop) {
                                                            if (diff.x > 0f && abs(diff.x) > abs(diff.y) * 1.25f) {
                                                                lockedHorizontal = true
                                                                ch.consume()
                                                            } else {
                                                                return@awaitEachGesture
                                                            }
                                                        }
                                                    }
                                                    hapticFired = false
                                                    horizontalDrag(down.id) { change ->
                                                        val dx = change.positionChange().x
                                                        totalX = (totalX + dx).coerceAtLeast(0f)
                                                        change.consume()
                                                        val damped = (maxSwipePx * (sqrt(1f + totalX / 48f) - 1f) * 0.55f)
                                                            .coerceIn(0f, maxSwipePx)
                                                        scope.launch { swipeOffsetX.snapTo(damped) }
                                                        if (damped >= triggerSwipePx && !hapticFired) {
                                                            hapticFired = true
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    }
                                                    val triggered = swipeOffsetX.value >= triggerSwipePx
                                                    scope.launch {
                                                        swipeOffsetX.animateTo(
                                                            targetValue = 0f,
                                                            animationSpec = spring(
                                                                dampingRatio = 0.65f,
                                                                stiffness = Spring.StiffnessMediumLow,
                                                            ),
                                                        )
                                                    }
                                                    if (triggered) {
                                                        replyingTo = msg
                                                    }
                                                }
                                            }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            ) {
                                // Scaling circular reply indicator behind the left edge while swiping right.
                                if (swipeProgress > 0.04f) {
                                    Surface(
                                        shape = CircleShape,
                                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                        border = BorderStroke(
                                            1.dp,
                                            if (swipeProgress >= 1f) {
                                                if (isNothing) NothingRed else colors.primary
                                            } else {
                                                if (isNothing) tokens.border else colors.outlineVariant
                                            },
                                        ),
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .padding(start = 6.dp)
                                            .size(30.dp)
                                            .graphicsLayer {
                                                val s = 0.55f + 0.45f * swipeProgress
                                                scaleX = s
                                                scaleY = s
                                                alpha = swipeProgress
                                            },
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                                contentDescription = "Reply",
                                                tint = if (swipeProgress >= 1f) {
                                                    if (isNothing) NothingRed else colors.primary
                                                } else {
                                                    if (isNothing) tokens.textSecondary else colors.onSurfaceVariant
                                                },
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = if (isSelectionMode) 2.dp else 0.dp)
                                        .graphicsLayer { translationX = swipeOffsetX.value },
                                ) {
                                    // Telegram-style circular selection checkbox on the left edge
                                    if (isSelectionMode) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .padding(start = 4.dp, end = 6.dp)
                                                .size(20.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (isSelected) (if (isNothing) NothingRed else colors.primary)
                                                    else Color.Transparent,
                                                )
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (isSelected) {
                                                        if (isNothing) NothingRed else colors.primary
                                                    } else {
                                                        (if (isNothing) tokens.textSecondary else colors.outline)
                                                    },
                                                    shape = CircleShape,
                                                ),
                                        ) {
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Check,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(13.dp),
                                                )
                                            }
                                        }
                                    }

                                    Row(
                                        verticalAlignment = Alignment.Top,
                                        horizontalArrangement = if (isMine) Arrangement.End else Arrangement.Start,
                                        modifier = Modifier.weight(1f),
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

                                        Box(contentAlignment = if (isMine) Alignment.BottomEnd else Alignment.BottomStart) {
                                            Surface(
                                                shape = bubbleShape,
                                                color = bubbleBg,
                                                border = if (isNothing && !isMine) BorderStroke(1.dp, tokens.border) else null,
                                                modifier = Modifier
                                                    .widthIn(min = 56.dp, max = 276.dp)
                                                    .combinedClickable(
                                                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                                        indication = null,
                                                        onClick = {
                                                            if (isSelectionMode) {
                                                                selectedKeys = if (isSelected) selectedKeys - msgKey else selectedKeys + msgKey
                                                                reactingToId = null
                                                            } else if (reactingToId == msgKey) {
                                                                reactingToId = null
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            if (!isSelectionMode) {
                                                                selectedKeys = setOf(msgKey)
                                                                reactingToId = msgKey
                                                            } else {
                                                                selectedKeys = if (isSelected) selectedKeys - msgKey else selectedKeys + msgKey
                                                            }
                                                        },
                                                    ),
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(
                                                        start = 7.dp,
                                                        end = 6.dp,
                                                        top = 4.dp,
                                                        bottom = if (reactions.isNotEmpty()) 9.dp else 4.dp,
                                                    ),
                                                ) {
                                                    if (!isMine && !prevSame) {
                                                        Text(
                                                            text = msg.username,
                                                            style = MaterialTheme.typography.labelSmall.copy(
                                                                fontWeight = FontWeight.Bold,
                                                                fontSize = 11.sp,
                                                            ),
                                                            color = if (isNothing) NothingRed else colors.primary,
                                                            modifier = Modifier.padding(bottom = 1.dp),
                                                        )
                                                    }

                                                    // Quoted reply card inside bubble (tap to jump & highlight)
                                                    if (quotedMsg != null) {
                                                        Surface(
                                                            shape = RoundedCornerShape(6.dp),
                                                            color = bubbleFg.copy(alpha = 0.08f),
                                                            modifier = Modifier
                                                                .padding(bottom = 3.dp)
                                                                .clickable {
                                                                    val targetIdx = displayMessages.indexOfFirst {
                                                                        (quotedMsg.id.isNotBlank() && it.message.id == quotedMsg.id) ||
                                                                            (it.message.text == quotedMsg.text && it.message.username == quotedMsg.username)
                                                                    }
                                                                    if (targetIdx >= 0) {
                                                                        highlightedMessageKey = displayMessages[targetIdx].key
                                                                        scope.launch {
                                                                            listState.animateScrollToItem(targetIdx)
                                                                        }
                                                                    }
                                                                },
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                            ) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(2.dp)
                                                                        .height(22.dp)
                                                                        .background(
                                                                            if (isNothing) NothingRed else colors.primary,
                                                                            RoundedCornerShape(999.dp),
                                                                        ),
                                                                )
                                                                Spacer(Modifier.width(5.dp))
                                                                Column {
                                                                    Text(
                                                                        text = quotedMsg.username,
                                                                        fontSize = 10.5.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = if (isNothing && isMine) Color.White else if (isNothing) NothingRed else colors.primary,
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                    Text(
                                                                        text = quotedMsg.text,
                                                                        fontSize = 10.5.sp,
                                                                        color = bubbleFg.copy(alpha = 0.78f),
                                                                        maxLines = 1,
                                                                        overflow = TextOverflow.Ellipsis,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }

                                                    // Message text with bold highlighted @mentions + inline timestamp
                                                    val styledText = remember(msg.text, isMine, isNothing) {
                                                        val mentionRegex = Regex("(@[A-Za-z0-9_.-]+)")
                                                        val matches = mentionRegex.findAll(msg.text).toList()
                                                        if (matches.isEmpty()) {
                                                            null
                                                        } else {
                                                            androidx.compose.ui.text.buildAnnotatedString {
                                                                append(msg.text)
                                                                val accent = if (isMine) {
                                                                    bubbleFg
                                                                } else if (isNothing) {
                                                                    NothingRed
                                                                } else {
                                                                    colors.primary
                                                                }
                                                                matches.forEach { m ->
                                                                    addStyle(
                                                                        style = androidx.compose.ui.text.SpanStyle(
                                                                            fontWeight = FontWeight.ExtraBold,
                                                                            color = accent,
                                                                            background = accent.copy(alpha = 0.16f),
                                                                        ),
                                                                        start = m.range.first,
                                                                        end = m.range.last + 1,
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    Row(
                                                        verticalAlignment = Alignment.Bottom,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                    ) {
                                                        if (styledText != null) {
                                                            Text(
                                                                text = styledText,
                                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                                    lineHeight = 17.sp,
                                                                ),
                                                                color = bubbleFg,
                                                                modifier = Modifier
                                                                    .weight(1f, fill = false)
                                                                    .padding(bottom = 1.dp),
                                                            )
                                                        } else {
                                                            Text(
                                                                text = msg.text,
                                                                style = MaterialTheme.typography.bodyMedium.copy(
                                                                    lineHeight = 17.sp,
                                                                ),
                                                                color = bubbleFg,
                                                                modifier = Modifier
                                                                    .weight(1f, fill = false)
                                                                    .padding(bottom = 1.dp),
                                                            )
                                                        }
                                                        if (ts.isNotEmpty() || isMine) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                                            ) {
                                                                if (ts.isNotEmpty()) {
                                                                    Text(
                                                                        text = ts,
                                                                        fontSize = 10.sp,
                                                                        lineHeight = 12.sp,
                                                                        color = bubbleFg.copy(alpha = 0.68f),
                                                                        maxLines = 1,
                                                                        softWrap = false,
                                                                    )
                                                                }
                                                                if (isMine) {
                                                                    Icon(
                                                                        imageVector = Icons.Rounded.DoneAll,
                                                                        contentDescription = null,
                                                                        tint = bubbleFg.copy(alpha = 0.75f),
                                                                        modifier = Modifier.size(13.dp),
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }

                                            // Floating long-press reaction picker overlay (zero layout shift)
                                            if (reactingToId == msgKey) {
                                                Popup(
                                                    alignment = if (isMine) Alignment.TopEnd else Alignment.TopStart,
                                                    offset = IntOffset(0, with(density) { (-48).dp.roundToPx() }),
                                                    onDismissRequest = { reactingToId = null },
                                                    properties = PopupProperties(focusable = true),
                                                ) {
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                                        shadowElevation = 6.dp,
                                                        border = BorderStroke(1.dp, if (isNothing) tokens.border else colors.outlineVariant),
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                        ) {
                                                            QUICK_REACTIONS.forEach { emoji ->
                                                                val selected = myEmoji == emoji
                                                                Box(
                                                                    contentAlignment = Alignment.Center,
                                                                    modifier = Modifier
                                                                        .size(28.dp)
                                                                        .clip(CircleShape)
                                                                        .background(
                                                                            if (selected) {
                                                                                (if (isNothing) NothingRed else colors.primary).copy(alpha = 0.22f)
                                                                            } else {
                                                                                Color.Transparent
                                                                            },
                                                                        )
                                                                        .clickable {
                                                                            toggleReaction(msgKey, emoji)
                                                                            reactingToId = null
                                                                            selectedKeys = emptySet()
                                                                        },
                                                                ) {
                                                                    Text(text = emoji, fontSize = 18.sp)
                                                                }
                                                            }
                                                            Icon(
                                                                imageVector = Icons.AutoMirrored.Rounded.Reply,
                                                                contentDescription = "Reply",
                                                                tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                                                                modifier = Modifier
                                                                    .size(20.dp)
                                                                    .clickable {
                                                                        replyingTo = msg
                                                                        reactingToId = null
                                                                        selectedKeys = emptySet()
                                                                    },
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            // Overlapping bottom-corner reaction pill
                            if (reactions.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
                                    shadowElevation = 2.dp,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isNothing) tokens.border else colors.surfaceContainerLow,
                                    ),
                                    modifier = Modifier
                                        .padding(
                                            start = if (isMine) 0.dp else 40.dp,
                                            end = if (isMine) 8.dp else 0.dp,
                                        )
                                        .offset(y = (-8).dp)
                                        .clickable {
                                            reactingToId = if (reactingToId == msgKey) null else msgKey
                                        },
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                    ) {
                                        val total = reactions.values.sum()
                                        reactions.keys.forEach { emoji ->
                                            Text(text = emoji, fontSize = 12.sp)
                                        }
                                        if (total > 1) {
                                            Text(
                                                text = "$total",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = if (isNothing) tokens.textPrimary else colors.onSurfaceVariant,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Incoming WhatsApp-style 3-dot staggered typing bubble inside the chat list
                    if (typingUsers.isNotEmpty()) {
                        item(key = "typing_bubble") {
                            val inf = rememberInfiniteTransition(label = "typingDotsBubble")
                            val dot0 by inf.animateFloat(
                                initialValue = 0f,
                                targetValue = -4.5f,
                                animationSpec = infiniteRepeatable(tween(420, delayMillis = 0), RepeatMode.Reverse),
                                label = "typingDot0",
                            )
                            val dot1 by inf.animateFloat(
                                initialValue = 0f,
                                targetValue = -4.5f,
                                animationSpec = infiniteRepeatable(tween(420, delayMillis = 120), RepeatMode.Reverse),
                                label = "typingDot1",
                            )
                            val dot2 by inf.animateFloat(
                                initialValue = 0f,
                                targetValue = -4.5f,
                                animationSpec = infiniteRepeatable(tween(420, delayMillis = 240), RepeatMode.Reverse),
                                label = "typingDot2",
                            )
                            val dotColor = if (isNothing) NothingRed else colors.onSurfaceVariant
                            Row(
                                verticalAlignment = Alignment.Top,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 8.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(if (isNothing) tokens.surface2 else colors.secondaryContainer),
                                ) {
                                    Text(
                                        text = typingUsers.first().trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isNothing) NothingRed else colors.onSecondaryContainer,
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Surface(
                                    shape = RoundedCornerShape(
                                        topStart = 4.dp,
                                        topEnd = 16.dp,
                                        bottomStart = 16.dp,
                                        bottomEnd = 16.dp,
                                    ),
                                    color = if (isNothing) tokens.surface2 else colors.surfaceContainerHighest,
                                    border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                    ) {
                                        Box(
                                            Modifier
                                                .size(7.dp)
                                                .offset(y = dot0.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                        Box(
                                            Modifier
                                                .size(7.dp)
                                                .offset(y = dot1.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                        Box(
                                            Modifier
                                                .size(7.dp)
                                                .offset(y = dot2.dp)
                                                .clip(CircleShape)
                                                .background(dotColor),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // WhatsApp-style inline Undo banner after deleting messages locally
            AnimatedVisibility(visible = lastDeletedBatch.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                val count = lastDeletedBatch.size
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isNothing) tokens.surface2 else colors.inverseSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(
                            text = if (count == 1) "Message deleted for me" else "$count messages deleted for me",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textPrimary else colors.inverseOnSurface,
                        )
                        Text(
                            text = "UNDO",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (isNothing) NothingRed else colors.inversePrimary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    deletedKeys = deletedKeys - lastDeletedBatch
                                    lastDeletedBatch = emptySet()
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            // Reply preview bar above composer
            AnimatedVisibility(visible = replyingTo != null, enter = fadeIn(), exit = fadeOut()) {
                val target = replyingTo
                if (target != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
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

            if (!showingLyricsTab) {
                val mentionMatch = remember(chatInput) {
                    Regex("(^|\\s)@([A-Za-z0-9_.-]*)$").find(chatInput)
                }
                val mentionQuery = mentionMatch?.groupValues?.getOrNull(2)?.lowercase()
                val mentionSuggestions = remember(mentionQuery, mentionMembers) {
                    if (mentionQuery == null) {
                        emptyList()
                    } else {
                        buildList {
                            if ("all".startsWith(mentionQuery)) {
                                add("all" to "Notify everyone in the room")
                            }
                            mentionMembers
                                .map { it.trim() }
                                .filter { it.isNotEmpty() && !it.equals("all", ignoreCase = true) }
                                .distinctBy { it.lowercase() }
                                .filter { it.lowercase().startsWith(mentionQuery) || mentionQuery.isEmpty() }
                                .take(5)
                                .forEach { name ->
                                    add(name to "Mention member")
                                }
                        }
                    }
                }
                AnimatedVisibility(visible = mentionSuggestions.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                        border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                        tonalElevation = 4.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp),
                    ) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            mentionSuggestions.forEach { (handle, subtitle) ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            val match = mentionMatch ?: return@clickable
                                            val prefixEnd = match.range.first + match.groupValues[1].length
                                            val updated = chatInput.substring(0, prefixEnd) + "@$handle "
                                            onInputChange(updated)
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                ) {
                                    Text(
                                        text = "@$handle",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (handle == "all") {
                                            if (isNothing) NothingRed else colors.primary
                                        } else {
                                            colors.onSurface
                                        },
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Multi-line rounded message composer
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TextField(
                        value = chatInput,
                        onValueChange = onInputChange,
                        placeholder = { Text("Message…") },
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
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

    // Inline card view (uses inlineListState)
    val inlineHasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val inlineShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)
    val inlineBaseColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.3f)
    Surface(
        shape = inlineShape,
        color = if (inlineHasWash) Color.Transparent else inlineBaseColor,
        border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (inlineHasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = inlineBaseColor,
                        shape = inlineShape,
                        isPrimary = false,
                    )
                } else {
                    Modifier
                }
            )
            .onGloballyPositioned { coords ->
                val bounds = coords.boundsInRoot()
                if (bounds.width > 0f && bounds.height > 0f) {
                    inlineCardBounds = bounds
                }
            },
    ) {
        chatBody(false, inlineListState)
    }

    // Full-screen spring-animated overlay (uses expandedListState)
    if (isExpanded) {
        val cardRadius = if (isNothing) tokens.cardRadius else 24.dp
        Dialog(
            onDismissRequest = {
                if (isSelectionMode) {
                    selectedKeys = emptySet()
                    reactingToId = null
                } else {
                    requestCollapse()
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
            ),
        ) {
            var overlayWidth by remember { mutableStateOf(0f) }
            var overlayHeight by remember { mutableStateOf(0f) }
            Surface(
                color = if (isNothing) tokens.canvas else colors.background,
                modifier = Modifier
                    .fillMaxSize()
                    .onSizeChanged { sz ->
                        overlayWidth = sz.width.toFloat()
                        overlayHeight = sz.height.toFloat()
                    }
                    .graphicsLayer {
                        val p = expandProgress.value.coerceIn(-0.08f, 1.12f)
                        val clampedP = p.coerceIn(0f, 1f)
                        val rect = inlineCardBounds
                        if (rect != null && overlayWidth > 0f && overlayHeight > 0f) {
                            val startScaleX = (rect.width / overlayWidth).coerceIn(0.25f, 1f)
                            val startScaleY = (rect.height / overlayHeight).coerceIn(0.20f, 1f)
                            val startTx = rect.center.x - overlayWidth / 2f
                            val startTy = rect.center.y - overlayHeight / 2f
                            scaleX = startScaleX + (1f - startScaleX) * p
                            scaleY = startScaleY + (1f - startScaleY) * p
                            translationX = startTx * (1f - p)
                            translationY = startTy * (1f - p)
                        } else {
                            val s = 0.94f + 0.06f * p
                            scaleX = s
                            scaleY = s
                            translationY = (1f - p) * 64.dp.toPx()
                        }
                        alpha = if (isClosingExpanded) {
                            ((clampedP - 0.04f) / 0.16f).coerceIn(0f, 1f)
                        } else {
                            (clampedP * 3.0f).coerceIn(0f, 1f)
                        }
                        val cornerPx = (cardRadius * (1f - clampedP)).toPx()
                        shape = RoundedCornerShape(cornerPx)
                        clip = cornerPx > 0.5f
                        compositingStrategy = CompositingStrategy.Auto
                    },
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .imePadding(),
                ) {
                    chatBody(true, expandedListState)
                }
            }
        }
    }
}
