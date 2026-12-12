@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.ChangelogSection
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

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
    onUpdateNow: () -> Unit,
    onLater: () -> Unit,
) {
    val summary = remember(changelog, description) {
        summarizeChangelog(changelog, description)
    }

    val cardShape = AbsoluteSmoothCornerShape(30.dp, 60)
    val blockShape = AbsoluteSmoothCornerShape(20.dp, 60)
    val actionShape = AbsoluteSmoothCornerShape(18.dp, 60)

    BasicAlertDialog(onDismissRequest = onLater) {
        Surface(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .widthIn(max = 360.dp),
            shape = cardShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = blockShape,
                    color = MaterialTheme.colorScheme.surfaceContainer,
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
                        if (summary.omittedCount > 0) {
                            Text(
                                text = stringResource(R.string.update_popup_more_changes, summary.omittedCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onLater,
                        shape = actionShape,
                    ) {
                        Text(stringResource(R.string.update_popup_later))
                    }
                    Spacer(modifier = Modifier.size(8.dp))
                    Button(
                        onClick = onUpdateNow,
                        shape = actionShape,
                    ) {
                        Text(stringResource(R.string.update_popup_update_now))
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
