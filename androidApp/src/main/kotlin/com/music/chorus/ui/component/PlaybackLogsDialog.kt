package pushkar.chorus.music.ui.component

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.PlaybackLogEntry
import pushkar.chorus.music.utils.PlaybackLogLevel

private enum class LogFilter(val label: String, val match: (PlaybackLogLevel) -> Boolean) {
    ALL("All", { true }),
    ERROR("Errors", { it == PlaybackLogLevel.ERROR }),
    WARNING("Warnings", { it == PlaybackLogLevel.WARNING }),
    INFO("Info", { it == PlaybackLogLevel.INFO || it == PlaybackLogLevel.BOT }),
    DEBUG("Debug", { it == PlaybackLogLevel.DEBUG }),
}

@Composable
fun PlaybackLogsDialog(
    logs: List<PlaybackLogEntry>,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val context = LocalContext.current
    var activeFilter by remember { mutableStateOf(LogFilter.ALL) }

    val filtered = remember(logs, activeFilter) {
        logs.filter { activeFilter.match(it.level) }
    }
    val errorCount = remember(logs) { logs.count { it.level == PlaybackLogLevel.ERROR } }
    val warnCount = remember(logs) { logs.count { it.level == PlaybackLogLevel.WARNING } }
    val listState = rememberLazyListState()

    LaunchedEffect(filtered.size) {
        if (filtered.isNotEmpty()) {
            listState.animateScrollToItem(filtered.size - 1)
        }
    }

    DefaultDialog(
        onDismiss = onDismiss,
        icon = {
            Icon(
                painterResource(R.drawable.bug_report),
                contentDescription = null,
                tint = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = if (isNothing) stringResource(R.string.playback_logs_title).uppercase()
                    else stringResource(R.string.playback_logs_title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (errorCount > 0) Color(0xFFEF4444) else if (isNothing) NothingRed else Color(0xFF22C55E)),
                )
            }
        },
        buttons = {
            TextButton(
                onClick = {
                    val textToCopy = filtered.joinToString("\n") { log ->
                        buildString {
                            append(log.timestamp)
                            append(" [")
                            append(log.level.name)
                            append("] ")
                            append(log.message)
                            log.details?.let { d -> append(" -- $d") }
                        }
                    }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("PlaybackLogs", textToCopy))
                    Toast.makeText(context, R.string.copied_to_clipboard, Toast.LENGTH_SHORT).show()
                },
                enabled = filtered.isNotEmpty(),
            ) {
                Text(stringResource(R.string.copy))
            }
            TextButton(onClick = onClear, enabled = logs.isNotEmpty()) {
                Text(stringResource(R.string.clear))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Button(onClick = onDismiss) {
                Text(stringResource(android.R.string.ok))
            }
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Summary badges
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SummaryChip("${logs.size} events", if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant)
                if (errorCount > 0) SummaryChip("$errorCount err", Color(0xFFEF4444))
                if (warnCount > 0) SummaryChip("$warnCount warn", Color(0xFFF59E0B))
            }

            // Filter pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LogFilter.entries.forEach { filter ->
                    val selected = activeFilter == filter
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = when {
                            selected && isNothing -> NothingRed
                            selected -> MaterialTheme.colorScheme.primary
                            isNothing -> tokens.surface1
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = if (isNothing) {
                            BorderStroke(1.dp, if (selected) NothingRed else tokens.border)
                        } else null,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .clickable { activeFilter = filter },
                    ) {
                        Text(
                            text = if (isNothing) filter.label.uppercase() else filter.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = when {
                                selected -> Color.White
                                isNothing -> tokens.textSecondary
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }

            // Log stream container
            Surface(
                shape = RoundedCornerShape(if (isNothing) 18.dp else 16.dp),
                color = if (isNothing) tokens.canvas else MaterialTheme.colorScheme.surfaceContainerLowest,
                border = BorderStroke(
                    1.dp,
                    if (isNothing) tokens.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(360.dp),
            ) {
                if (filtered.isEmpty()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.bug_report),
                            contentDescription = null,
                            tint = (if (isNothing) tokens.textMuted else MaterialTheme.colorScheme.onSurfaceVariant).copy(alpha = 0.5f),
                            modifier = Modifier.size(32.dp),
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.no_playback_logs),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        items(filtered) { log ->
                            PlaybackLogEntryCard(log = log, isNothing = isNothing)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryChip(text: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = color.copy(alpha = 0.14f),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun PlaybackLogEntryCard(
    log: PlaybackLogEntry,
    isNothing: Boolean,
) {
    val tokens = MaterialTheme.nothing
    val accent = when (log.level) {
        PlaybackLogLevel.ERROR -> Color(0xFFEF4444)
        PlaybackLogLevel.WARNING -> Color(0xFFF59E0B)
        PlaybackLogLevel.BOT -> Color(0xFFA855F7)
        PlaybackLogLevel.INFO -> if (isNothing) NothingRed else Color(0xFF3B82F6)
        PlaybackLogLevel.DEBUG -> if (isNothing) tokens.textMuted else Color(0xFF71717A)
    }

    Surface(
        shape = RoundedCornerShape(if (isNothing) 14.dp else 12.dp),
        color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(accent),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = log.timestamp,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (isNothing) NothingFonts.Mono else androidx.compose.ui.text.font.FontFamily.Monospace,
                        ),
                        color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = accent.copy(alpha = 0.16f),
                    ) {
                        Text(
                            text = log.level.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = if (isNothing) NothingFonts.Mono else androidx.compose.ui.text.font.FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                            ),
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = log.message,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = if (isNothing) NothingFonts.Mono else androidx.compose.ui.text.font.FontFamily.Monospace,
                        fontWeight = if (log.level == PlaybackLogLevel.BOT) FontWeight.Bold else FontWeight.Normal,
                    ),
                    color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface,
                )
                log.details?.let { details ->
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = details,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = if (isNothing) NothingFonts.Mono else androidx.compose.ui.text.font.FontFamily.Monospace,
                        ),
                        color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
