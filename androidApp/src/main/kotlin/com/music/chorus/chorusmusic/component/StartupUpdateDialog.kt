@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Observer
import androidx.work.WorkInfo
import androidx.work.WorkManager
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.ChangelogSection
import pushkar.chorus.music.chorusmusic.updater.enqueueUpdateDownload
import pushkar.chorus.music.chorusmusic.updater.installDownloadedApk
import pushkar.chorus.music.chorusmusic.updater.parseMarkdownToSections
import pushkar.chorus.music.chorusmusic.updater.parseSimpleMarkdown
import pushkar.chorus.music.chorusmusic.updater.splitChangelogItem
import pushkar.chorus.music.ui.theme.NothingFonts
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

    return UpdateSummary(added, fixed, other, fallback, omitted)
}

private fun shortenChangelogItem(raw: String): String {
    val clean = raw.removePrefix("* ").removePrefix("- ").replace("**", "").trim()
    val colonIndex = clean.indexOf(':')
    if (colonIndex in 8..48) return clean.substring(0, colonIndex).trim()
    return shortenText(clean, 85)
}

private fun shortenText(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    val cut = text.lastIndexOf(' ', maxChars - 1).takeIf { it > maxChars / 2 } ?: (maxChars - 1)
    return text.substring(0, cut).trimEnd() + "…"
}

/**
 * Action-focused centered "Update Available" dialog.
 * Shows the release date (no APK size badge), visible grouped highlights, live download progress,
 * and a clean 2-tier action footer.
 */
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
                    val file = workInfo.outputData.getString("file_path")?.let(::File)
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
        onDispose { liveData.removeObserver(observer) }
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
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val buttonShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(18.dp, 60)
    val itemBg = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerLow

    val (effectiveDescription, effectiveSections) = remember(changelog, description) {
        if (changelog.isNotEmpty()) {
            Pair(description?.takeIf { it.isNotBlank() }, changelog)
        } else if (!description.isNullOrBlank()) {
            parseMarkdownToSections(description)
        } else {
            Pair(null, emptyList())
        }
    }

    UpdateModalShell(onDismissRequest = onLater) {
        UpdateHeroHeader(
            badgeText = stringResource(R.string.update_available_title),
            titleText = "Version $version is available",
            subtitleText = effectiveDescription?.let { shortenText(it.replace("**", ""), 140) },
            dateChip = releaseDate.takeIf { it.isNotBlank() },
            onClose = onLater,
            accentIcon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            },
        )

        // Visible grouped highlights directly inside the tall modal (scrolls only if extremely long)
        if (effectiveSections.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                effectiveSections.take(4).forEachIndexed { sIdx, section ->
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (section.title.isNotBlank()) {
                            UpdateSectionHeading(title = section.title, accent = accent)
                        }
                        val items = section.items.take(3)
                        items.forEachIndexed { idx, raw ->
                            val itemShape = when {
                                isNothing -> RoundedCornerShape(12.dp)
                                items.size == 1 -> RoundedCornerShape(14.dp)
                                idx == 0 -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 5.dp, bottomEnd = 5.dp)
                                idx == items.lastIndex -> RoundedCornerShape(topStart = 5.dp, topEnd = 5.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                                else -> RoundedCornerShape(5.dp)
                            }
                            Surface(
                                shape = itemShape,
                                color = itemBg,
                                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 6.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                    val (itemTitle, itemDetail) = splitChangelogItem(raw)
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        if (itemTitle != null) {
                                            Text(
                                                text = itemTitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                            Text(
                                                text = parseSimpleMarkdown(itemDetail, accent),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        } else {
                                            Text(
                                                text = parseSimpleMarkdown(itemDetail, accent),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (sIdx == 3 && effectiveSections.size > 4) {
                        Text(
                            text = "+${effectiveSections.size - 4} more sections in Update tab",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 6.dp),
                        )
                    }
                }
            }
        }

        if (isDownloading || downloadFailed) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = if (downloadFailed) MaterialTheme.colorScheme.errorContainer else itemBg,
                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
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
                                color = accent,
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

        // Clean 2-tier action footer
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
                        enqueueUpdateDownload(context, version, size, apkUrl)
                        isDownloading = true
                    }
                },
                enabled = !isDownloading || isDownloadComplete,
                shape = buttonShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accent,
                    contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(
                    text = when {
                        isDownloadComplete -> stringResource(R.string.install)
                        isDownloading -> "${(downloadProgress * 100).toInt()}%"
                        isNothing -> stringResource(R.string.update_popup_update_now).uppercase()
                        else -> stringResource(R.string.update_popup_update_now)
                    },
                    fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onLater, shape = buttonShape) {
                    Text(
                        text = stringResource(R.string.update_popup_later),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenUpdateTab, shape = buttonShape) {
                    Text(
                        text = "Open Update Tab",
                        color = accent,
                    )
                }
            }
        }
    }
}
