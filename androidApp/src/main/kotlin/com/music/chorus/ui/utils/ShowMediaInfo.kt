@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package pushkar.chorus.music.ui.utils

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.Formatter
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.MediaInfo
import pushkar.chorus.metadata.TrackVersionClassifier
import pushkar.chorus.metadata.TrackVersionType
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.db.entities.FormatEntity
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.NothingDottedDivider
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.component.shimmer.TextPlaceholder
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

private fun copyText(context: Context, label: String, value: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText(label, value))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}

private val URL_REGEX = Regex("""(?i)\b(?:https?://|www\.)\S+|\b(?:youtu\.be|bit\.ly|linktr\.ee|smarturl\.it|ffm\.to|open\.spotify\.com)/\S+""")
private val BOILERPLATE_LINE_REGEX = Regex(
    """(?i)(?:^\s*(?:subscribe|follow\s+(?:me|us)|listen\s+(?:on|now|here)|stream\s*(?:/|&|and)?\s*download|download\s+(?:now|here)|out\s+now|available\s+(?:on|now|everywhere)|click\s+here|turn\s+on\s+notifications|buy\s+(?:now|merch|tickets)|pre-?save|connect\s+with|find\s+us\s+on|official\s+(?:website|store|merch))\b|^\s*#\S+(?:\s+#\S+)*\s*$)"""
)

private fun cleanDescriptionText(raw: String): String {
    val cleanedLines = raw
        .replace("\r\n", "\n")
        .split("\n")
        .mapNotNull { line ->
            if (BOILERPLATE_LINE_REGEX.containsMatchIn(line)) return@mapNotNull null
            val stripped = line
                .replace(URL_REGEX, "")
                .replace(Regex("""\s+"""), " ")
                .trim()
                .trim('|', '•', '·', '—', '-', ':', '>', '»', '→')
                .trim()
            if (stripped.isEmpty() || stripped.startsWith("#") || stripped.startsWith("@")) null else stripped
        }
    val collapsed = buildList {
        for (line in cleanedLines) {
            if (isEmpty() || last() != line) add(line)
        }
    }
    return collapsed.joinToString("\n\n").trim()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ShowMediaInfo(videoId: String) {
    if (videoId.isBlank()) return

    val windowInsets = WindowInsets.systemBars
    var info by remember { mutableStateOf<MediaInfo?>(null) }
    val database = LocalDatabase.current
    var song by remember { mutableStateOf<Song?>(null) }
    var currentFormat by remember { mutableStateOf<FormatEntity?>(null) }
    var descriptionExpanded by remember { mutableStateOf(false) }
    val playerConnection = LocalPlayerConnection.current
    val context = LocalContext.current
    val sheetState = LocalBottomSheetPageState.current

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val cardColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainer
    val cardBorder = if (isNothing) {
        BorderStroke(tokens.borderWidth, tokens.border)
    } else {
        BorderStroke(0.dp, androidx.compose.ui.graphics.Color.Transparent)
    }
    val cardShape = RoundedCornerShape(if (isNothing) 16.dp else 18.dp)
    val primaryInk = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface
    val secondaryInk = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant

    LaunchedEffect(videoId) {
        info = YouTube.getMediaInfo(videoId).getOrNull()
    }
    LaunchedEffect(videoId) {
        database.song(videoId).collect { song = it }
    }
    LaunchedEffect(videoId) {
        database.format(videoId).collect { currentFormat = it }
    }

    val durationText = song?.song?.duration?.let { totalSeconds ->
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        "%d:%02d".format(minutes, seconds)
    } ?: stringResource(R.string.unknown)

    val titleText = song?.title ?: info?.title ?: stringResource(R.string.unknown)
    val artistText = song?.artists?.joinToString { it.name }
        ?: info?.author
        ?: stringResource(R.string.unknown)

    val qualityChips = buildList {
        val version = TrackVersionClassifier.classify(titleText)
        if (version != TrackVersionType.ORIGINAL && version != TrackVersionType.OTHER_VERSION) {
            add(version.name.replace('_', ' '))
        }
        currentFormat?.codecs?.substringBefore(".")?.takeIf { it.isNotBlank() }?.let { add(it.uppercase()) }
        currentFormat?.bitrate?.takeIf { it > 0 }?.let { add("${it / 1000} KBPS") }
        currentFormat?.sampleRate?.takeIf { it > 0 }?.let { add("${it / 1000} KHZ") }
    }

    LazyColumn(
        state = rememberLazyListState(),
        modifier = Modifier
            .fillMaxSize()
            .padding(bottom = windowInsets.asPaddingValues().calculateBottomPadding()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (isNothing) stringResource(R.string.song_info).uppercase() else stringResource(R.string.song_info),
                    style = if (isNothing) NothingTextStyles.screenTitle else MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = primaryInk,
                )
                Surface(
                    onClick = { sheetState.dismiss() },
                    shape = CircleShape,
                    color = cardColor,
                    border = cardBorder,
                ) {
                    Text(
                        text = if (isNothing) stringResource(R.string.done).uppercase() else stringResource(R.string.done),
                        style = if (isNothing) NothingTextStyles.monoBadge else MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = primaryInk,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }

        if (song != null || info != null) {
            item {
                Surface(
                    shape = cardShape,
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val imageUrl = song?.thumbnailUrl
                            ?: "https://i.ytimg.com/vi/$videoId/maxresdefault.jpg"
                        val artShape = RoundedCornerShape(if (isNothing) 10.dp else 14.dp)
                        AsyncImage(
                            model = imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(76.dp)
                                .clip(artShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .then(
                                    if (isNothing) Modifier.border(tokens.borderWidth, tokens.border, artShape)
                                    else Modifier,
                                ),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = if (isNothing) titleText.uppercase() else titleText,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = primaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "$artistText · $durationText",
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (qualityChips.isNotEmpty()) {
                                Spacer(Modifier.height(2.dp))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    qualityChips.forEach { chip ->
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isNothing) {
                                                tokens.canvas
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                            border = if (isNothing) {
                                                BorderStroke(1.dp, NothingRed)
                                            } else {
                                                null
                                            },
                                        ) {
                                            Text(
                                                text = chip,
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = if (isNothing) NothingTextStyles.monoBadge.fontFamily else FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold,
                                                ),
                                                color = if (isNothing) NothingRed else MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            item {
                val viewVal = info?.viewCount?.let { shortNumberFormatter(it) } ?: "N/A"
                val likeVal = info?.like?.let { shortNumberFormatter(it) } ?: "N/A"
                val subVal = info?.subscribers ?: "N/A"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    StatCard(
                        label = stringResource(R.string.views),
                        value = viewVal,
                        isNothing = isNothing,
                        cardColor = cardColor,
                        cardBorder = cardBorder,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        label = stringResource(R.string.likes),
                        value = likeVal,
                        isNothing = isNothing,
                        cardColor = cardColor,
                        cardBorder = cardBorder,
                        modifier = Modifier.weight(1f),
                    )
                    StatCard(
                        label = stringResource(R.string.subscribers),
                        value = subVal,
                        isNothing = isNothing,
                        cardColor = cardColor,
                        cardBorder = cardBorder,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // Audio Stream card
            item {
                InfoGroupCard(
                    title = "Audio Stream",
                    isNothing = isNothing,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    cardShape = cardShape,
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoItem(
                            label = stringResource(R.string.codecs),
                            value = currentFormat?.codecs ?: "N/A",
                            modifier = Modifier.weight(1f),
                        )
                        InfoItem(
                            label = stringResource(R.string.mime_type),
                            value = currentFormat?.mimeType?.substringBefore(";") ?: stringResource(R.string.song_info_standard),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoItem(
                            label = stringResource(R.string.song_info_itag_label),
                            value = currentFormat?.itag?.toString() ?: "N/A",
                            modifier = Modifier.weight(1f),
                        )
                        InfoItem(
                            label = stringResource(R.string.loudness),
                            value = currentFormat?.loudnessDb?.let { "$it dB" } ?: "N/A",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoItem(
                            label = stringResource(R.string.file_size),
                            value = currentFormat?.contentLength?.let {
                                Formatter.formatShortFileSize(context, it)
                            } ?: "N/A",
                            modifier = Modifier.weight(1f),
                        )
                        InfoItem(
                            label = stringResource(R.string.volume),
                            value = if (playerConnection != null) {
                                "${(playerConnection.player.volume * 100).toInt()}%"
                            } else {
                                "N/A"
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Identifiers card
            item {
                InfoGroupCard(
                    title = "Identifiers",
                    isNothing = isNothing,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    cardShape = cardShape,
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        InfoItem(
                            label = stringResource(R.string.media_id),
                            value = song?.id ?: videoId,
                            modifier = Modifier.weight(1f),
                        )
                        InfoItem(
                            label = stringResource(R.string.song_info_duration_label),
                            value = durationText,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Collapsible Description card
            item {
                InfoGroupCard(
                    title = stringResource(R.string.description),
                    isNothing = isNothing,
                    cardColor = cardColor,
                    cardBorder = cardBorder,
                    cardShape = cardShape,
                ) {
                    if (info == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LoadingIndicator()
                        }
                    } else {
                        val cleaned = remember(info?.description) {
                            info?.description?.let(::cleanDescriptionText).orEmpty()
                        }
                        val desc = cleaned.ifBlank { stringResource(R.string.song_info_no_description) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize(),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = desc,
                                style = (if (isNothing) NothingTextStyles.body else MaterialTheme.typography.bodyMedium).copy(
                                    lineHeight = 21.sp,
                                ),
                                color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface,
                                maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (desc.length > 140) {
                                Text(
                                    text = when {
                                        descriptionExpanded && isNothing -> "SHOW LESS"
                                        descriptionExpanded -> "Show less"
                                        isNothing -> "READ MORE"
                                        else -> "Read more"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { descriptionExpanded = !descriptionExpanded }
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Quick Copy actions
            item {
                val shareUrl = "https://music.youtube.com/watch?v=${song?.id ?: videoId}"
                val mediaId = song?.id ?: videoId
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { copyText(context, "Link", shareUrl) },
                        shape = CircleShape,
                        border = cardBorder,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = cardColor,
                            contentColor = primaryInk,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (isNothing) "COPY LINK" else "Copy Link",
                            style = if (isNothing) NothingTextStyles.monoBadge else MaterialTheme.typography.labelLarge,
                        )
                    }
                    OutlinedButton(
                        onClick = { copyText(context, "Media ID", mediaId) },
                        shape = CircleShape,
                        border = cardBorder,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = cardColor,
                            contentColor = primaryInk,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = if (isNothing) "COPY ID" else "Copy ID",
                            style = if (isNothing) NothingTextStyles.monoBadge else MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        } else {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    ShimmerHost {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            TextPlaceholder()
                            TextPlaceholder()
                            TextPlaceholder()
                        }
                    }
                }
            }
        }

        item {
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun StatCard(
    label: String,
    value: String,
    isNothing: Boolean,
    cardColor: androidx.compose.ui.graphics.Color,
    cardBorder: BorderStroke,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    Surface(
        onClick = { copyText(context, label, value) },
        shape = RoundedCornerShape(14.dp),
        color = cardColor,
        border = cardBorder,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isNothing) MaterialTheme.nothing.textPrimary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = label.uppercase(),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp, letterSpacing = 0.5.sp),
                color = if (isNothing) MaterialTheme.nothing.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun InfoGroupCard(
    title: String,
    isNothing: Boolean,
    cardColor: androidx.compose.ui.graphics.Color,
    cardBorder: BorderStroke,
    cardShape: RoundedCornerShape,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        shape = cardShape,
        color = cardColor,
        border = cardBorder,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isNothing) {
                    Box(
                        modifier = Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(NothingRed),
                    )
                }
                Text(
                    text = title.uppercase(),
                    style = (if (isNothing) NothingTextStyles.monoBadge else MaterialTheme.typography.labelMedium).copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                    ),
                    color = if (isNothing) MaterialTheme.nothing.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (isNothing) {
                NothingDottedDivider(color = MaterialTheme.nothing.border)
            }
            content()
        }
    }
}

@Composable
fun InfoItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isNothing = MaterialTheme.isNothingTheme
    Column(
        modifier = modifier
            .padding(end = 8.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable { copyText(context, label, value) }
            .padding(vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = if (isNothing) NothingTextStyles.monoBadge.fontFamily else FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.5.sp,
            ),
            color = if (isNothing) MaterialTheme.nothing.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.SemiBold,
            ),
            color = if (isNothing) MaterialTheme.nothing.textPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

fun shortNumberFormatter(count: Int): String {
    return when {
        count < 1000 -> count.toString()
        count < 1_000_000 -> String.format("%.1fk", count / 1000.0)
        else -> String.format("%.1fM", count / 1_000_000.0)
    }
}
