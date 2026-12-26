@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.ChangelogSection
import pushkar.chorus.music.chorusmusic.updater.enqueueUpdateDownload
import pushkar.chorus.music.chorusmusic.updater.installDownloadedApk
import pushkar.chorus.music.chorusmusic.updater.parseSimpleMarkdown
import pushkar.chorus.music.chorusmusic.updater.splitChangelogItem
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape
import java.io.File

internal data class UpdateSummary(
    val added: List<String>,
    val fixed: List<String>,
    val other: List<String>,
    val descriptionFallback: String?,
    val omittedCount: Int,
)

internal fun summarizeChangelog(
    changelog: List<ChangelogSection>,
    description: String?,
    maxPerCategory: Int = 3,
): UpdateSummary {
    val allAdded = mutableListOf<String>()
    val allFixed = mutableListOf<String>()
    val allOther = mutableListOf<String>()

    changelog.forEach { section ->
        val title = section.title.lowercase()
        when {
            title.contains("fix") || title.contains("bug") || title.contains("refin") || title.contains("patch") ->
                allFixed += section.items
            title.contains("add") || title.contains("new") || title.contains("feature") || title.contains("improv") ->
                allAdded += section.items
            else ->
                allOther += section.items
        }
    }

    val added = allAdded.take(maxPerCategory).map(::shortenChangelogItem)
    val fixed = allFixed.take(maxPerCategory).map(::shortenChangelogItem)
    val other = if (added.isEmpty() && fixed.isEmpty()) {
        allOther.take(maxPerCategory).map(::shortenChangelogItem)
    } else {
        emptyList()
    }

    val shown = added.size + fixed.size + other.size
    val total = allAdded.size + allFixed.size + allOther.size
    val omitted = (total - shown).coerceAtLeast(0)

    val fallback = if (shown == 0) {
        description?.trim()?.takeIf { it.isNotEmpty() }?.let { shortenText(it, 160) }
    } else {
        null
    }

    return UpdateSummary(
        added = added,
        fixed = fixed,
        other = other,
        descriptionFallback = fallback,
        omittedCount = omitted,
    )
}

private fun shortenChangelogItem(raw: String): String {
    val clean = raw
        .removePrefix("* ")
        .removePrefix("- ")
        .replace("**", "")
        .trim()
    val colonIndex = clean.indexOf(':')
    if (colonIndex in 8..48) {
        return clean.substring(0, colonIndex).trim()
    }
    return shortenText(clean, 85)
}

private fun shortenText(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    val cut = text.lastIndexOf(' ', maxChars - 1).takeIf { it > maxChars / 2 } ?: (maxChars - 1)
    return text.substring(0, cut).trimEnd() + "…"
}

@Composable
fun StartupUpdateDialog(
    version: String,
    changelog: List<ChangelogSection>,
    description: String?,
    size: String,
    releaseDate: String,
    apkUrl: String?,
    onOpenUpdateTab: () -> Unit,
    onLater: () -> Unit,
) {
    val context = LocalContext.current
    val summary = remember(changelog, description) {
        summarizeChangelog(changelog, description)
    }

    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableFloatStateOf(0f) }
    var isDownloadComplete by remember { mutableStateOf(false) }
    var downloadFailed by remember { mutableStateOf(false) }
    var downloadedFile by remember { mutableStateOf<File?>(null) }

    val workManager = remember(context) { WorkManager.getInstance(context) }
    DisposableEffect(workManager) {
        val liveData = workManager.getWorkInfosForUniqueWorkLiveData("update_download")
        val observer = Observer<List<WorkInfo>?> { workInfos ->
            val workInfo = workInfos?.firstOrNull() ?: return@Observer
            when (workInfo.state) {
                WorkInfo.State.ENQUEUED,
                WorkInfo.State.BLOCKED,
                WorkInfo.State.RUNNING -> {
                    isDownloading = true
                    isDownloadComplete = false
                    downloadFailed = false
                    downloadProgress = workInfo.progress.getFloat("progress", 0f)
                }

                WorkInfo.State.SUCCEEDED -> {
                    isDownloading = false
                    downloadFailed = false
                    val filePath = workInfo.outputData.getString("file_path")
                    val file = filePath?.let(::File)
                    if (file != null && file.exists()) {
                        downloadedFile = file
                        isDownloadComplete = true
                    } else {
                        downloadedFile = null
                        isDownloadComplete = false
                    }
                }

                WorkInfo.State.FAILED -> {
                    isDownloading = false
                    isDownloadComplete = false
                    downloadFailed = true
                    downloadProgress = 0f
                }

                WorkInfo.State.CANCELLED -> {
                    isDownloading = false
                    isDownloadComplete = false
                    downloadFailed = false
                    downloadProgress = 0f
                }
            }
        }
        liveData.observeForever(observer)
        onDispose {
            liveData.removeObserver(observer)
        }
    }

    LaunchedEffect(isDownloadComplete, downloadedFile) {
        if (isDownloadComplete && downloadedFile?.exists() != true) {
            isDownloadComplete = false
            downloadedFile = null
            downloadProgress = 0f
        }
    }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accentColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    var showFullChangelog by remember { mutableStateOf(false) }

    val cardShape = if (isNothing) AbsoluteSmoothCornerShape(24.dp, 0) else AbsoluteSmoothCornerShape(30.dp, 60)
    val blockShape = if (isNothing) AbsoluteSmoothCornerShape(18.dp, 0) else AbsoluteSmoothCornerShape(20.dp, 60)
    val actionShape = if (isNothing) AbsoluteSmoothCornerShape(50.dp, 0) else AbsoluteSmoothCornerShape(18.dp, 60)

    BasicAlertDialog(onDismissRequest = onLater) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 380.dp),
            shape = cardShape,
            color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = if (isNothing) 0.dp else 8.dp,
            border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = blockShape,
                    color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainer,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Surface(
                                shape = AbsoluteSmoothCornerShape(12.dp, 60),
                                color = MaterialTheme.colorScheme.primaryContainer,
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = version,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                            val meta = listOf(size, releaseDate).filter { it.isNotBlank() }.joinToString(" • ")
                            if (meta.isNotBlank()) {
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Text(
                            text = stringResource(R.string.update_available_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }

                if (summary.added.isNotEmpty() || summary.fixed.isNotEmpty() ||
                    summary.other.isNotEmpty() || !summary.descriptionFallback.isNullOrBlank()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (summary.added.isNotEmpty()) {
                            UpdateSummarySection(
                                title = stringResource(R.string.update_popup_added),
                                icon = Icons.Rounded.AddCircleOutline,
                                items = summary.added,
                                shape = blockShape,
                            )
                        }
                        if (summary.fixed.isNotEmpty()) {
                            UpdateSummarySection(
                                title = stringResource(R.string.update_popup_fixed),
                                icon = Icons.Rounded.Build,
                                items = summary.fixed,
                                shape = blockShape,
                            )
                        }
                        if (summary.other.isNotEmpty()) {
                            UpdateSummarySection(
                                title = stringResource(R.string.update_popup_whats_new),
                                icon = Icons.Rounded.NewReleases,
                                items = summary.other,
                                shape = blockShape,
                            )
                        }
                        summary.descriptionFallback?.let { text ->
                            Surface(
                                shape = blockShape,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Text(
                                    text = text,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                )
                            }
                        }
                        if (summary.omittedCount > 0 || showFullChangelog) {
                            TextButton(
                                onClick = { showFullChangelog = !showFullChangelog },
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                            ) {
                                Text(
                                    text = if (showFullChangelog) {
                                        "Hide full changelog"
                                    } else {
                                        stringResource(R.string.update_popup_more_changes, summary.omittedCount) + " · Show all"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                )
                            }
                        }
                        if (showFullChangelog && changelog.isNotEmpty()) {
                            Surface(
                                shape = blockShape,
                                color = if (isNothing) tokens.canvas else MaterialTheme.colorScheme.surfaceContainerLow,
                                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                ) {
                                    changelog.forEach { section ->
                                        if (section.title.isNotBlank()) {
                                            Text(
                                                text = if (isNothing) section.title.uppercase() else section.title,
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = accentColor,
                                            )
                                        }
                                        section.items.forEach { item ->
                                            val (itemTitle, itemDetail) = splitChangelogItem(item)
                                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                                if (itemTitle != null) {
                                                    Text(
                                                        text = "• $itemTitle",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                    )
                                                    Text(
                                                        text = parseSimpleMarkdown(itemDetail, accentColor),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(start = 10.dp),
                                                    )
                                                } else {
                                                    Text(
                                                        text = parseSimpleMarkdown("• $itemDetail", accentColor),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (isDownloading || downloadFailed) {
                    Surface(
                        shape = blockShape,
                        color = if (downloadFailed) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (downloadFailed) {
                                Text(
                                    text = stringResource(R.string.download_failed),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.downloading),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${(downloadProgress * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                pushkar.chorus.music.ui.component.ChorusProgressBar(
                                    progress = downloadProgress.coerceIn(0f, 1f),
                                    height = 6.dp,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onOpenUpdateTab,
                        shape = actionShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = "Update tab",
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = onLater,
                        shape = actionShape,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.update_popup_later),
                            maxLines = 1,
                        )
                    }
                    Spacer(modifier = Modifier.size(6.dp))
                    Button(
                        onClick = {
                            if (isDownloadComplete) {
                                val file = downloadedFile
                                if (file != null && file.exists()) {
                                    installDownloadedApk(context, file)
                                } else {
                                    isDownloadComplete = false
                                    downloadedFile = null
                                    downloadProgress = 0f
                                }
                            } else if (!isDownloading) {
                                downloadFailed = false
                                enqueueUpdateDownload(
                                    context = context,
                                    version = version,
                                    size = size,
                                    apkUrl = apkUrl,
                                )
                                isDownloading = true
                            }
                        },
                        enabled = !isDownloading || isDownloadComplete,
                        shape = actionShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(
                            text = when {
                                isDownloadComplete -> stringResource(R.string.install)
                                isDownloading -> "${(downloadProgress * 100).toInt()}%"
                                else -> stringResource(R.string.update_popup_update_now)
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateSummarySection(
    title: String,
    icon: ImageVector,
    items: List<String>,
    shape: AbsoluteSmoothCornerShape,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            items.forEach { item ->
                Text(
                    text = "• $item",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
