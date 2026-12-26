@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.WhatsNewInfo
import pushkar.chorus.music.chorusmusic.updater.parseMarkdownToSections
import pushkar.chorus.music.chorusmusic.updater.parseSimpleMarkdown
import pushkar.chorus.music.chorusmusic.updater.splitChangelogItem
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Post-update "What's New" dialog displayed once after installing a newer Chorus version.
 * Supports Default M3, Monochrome, and Nothing OS seamlessly.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WhatsNewDialog(
    version: String,
    info: WhatsNewInfo,
    onDismiss: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accentColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val accentContainer = if (isNothing) NothingRed.copy(alpha = 0.14f) else MaterialTheme.colorScheme.primaryContainer
    val onAccentContainer = if (isNothing) NothingRed else MaterialTheme.colorScheme.onPrimaryContainer

    val cardShape = if (isNothing) RoundedCornerShape(24.dp) else AbsoluteSmoothCornerShape(30.dp, 60)
    val blockShape = if (isNothing) RoundedCornerShape(18.dp) else AbsoluteSmoothCornerShape(22.dp, 60)
    val badgeShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(12.dp, 60)
    val buttonShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(18.dp, 60)

    val (effectiveDescription, effectiveSections) = remember(info) {
        if (info.changelog.isNotEmpty()) {
            info.description?.takeIf { it.isNotBlank() } to info.changelog
        } else if (!info.description.isNullOrBlank()) {
            parseMarkdownToSections(info.description)
        } else {
            null to emptyList()
        }
    }

    BasicAlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = cardShape,
            color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = if (isNothing) 0.dp else 6.dp,
            shadowElevation = 0.dp,
            border = BorderStroke(
                width = 1.dp,
                color = if (isNothing) tokens.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f),
            ),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .widthIn(max = 420.dp),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Header card
                Surface(
                    shape = blockShape,
                    color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Surface(shape = badgeShape, color = accentContainer) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.new_release),
                                        contentDescription = null,
                                        tint = onAccentContainer,
                                        modifier = Modifier.size(15.dp),
                                    )
                                    Text(
                                        text = "v$version",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = onAccentContainer,
                                    )
                                }
                            }

                            Surface(
                                onClick = onDismiss,
                                shape = CircleShape,
                                color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(32.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        painter = painterResource(R.drawable.close),
                                        contentDescription = stringResource(android.R.string.cancel),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }

                        Text(
                            text = if (isNothing) "WHAT'S NEW IN v$version" else "What's new in v$version",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )

                        effectiveDescription?.let { desc ->
                            Text(
                                text = parseSimpleMarkdown(desc, accentColor),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Recessed scrollable changelog card
                if (effectiveSections.isNotEmpty()) {
                    Surface(
                        shape = blockShape,
                        color = if (isNothing) tokens.canvas else MaterialTheme.colorScheme.surfaceContainerLow,
                        border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                    ) {
                        val itemBg = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f)

                        LazyColumn(
                            contentPadding = PaddingValues(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                        ) {
                            effectiveSections.forEachIndexed { sectionIdx, section ->
                                if (section.title.isNotBlank()) {
                                    item(key = "whatsnew_sec_$sectionIdx") {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.padding(
                                                top = if (sectionIdx == 0) 2.dp else 12.dp,
                                                bottom = 6.dp,
                                                start = 4.dp,
                                            ),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 3.dp, height = 14.dp)
                                                    .clip(CircleShape)
                                                    .background(accentColor),
                                            )
                                            Text(
                                                text = if (isNothing) section.title.uppercase() else section.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = accentColor,
                                            )
                                        }
                                    }
                                }
                                itemsIndexed(
                                    items = section.items,
                                    key = { itemIdx, _ -> "whatsnew_${sectionIdx}_$itemIdx" },
                                ) { idx, text ->
                                    val size = section.items.size
                                    val itemShape = when {
                                        size == 1 -> RoundedCornerShape(14.dp)
                                        idx == 0 -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp, bottomStart = 4.dp, bottomEnd = 4.dp)
                                        idx == size - 1 -> RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp, bottomStart = 14.dp, bottomEnd = 14.dp)
                                        else -> RoundedCornerShape(4.dp)
                                    }
                                    Surface(
                                        shape = itemShape,
                                        color = itemBg,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .padding(top = 7.dp)
                                                    .size(5.dp)
                                                    .clip(CircleShape)
                                                    .background(accentColor),
                                            )
                                            val (itemTitle, itemDetail) = splitChangelogItem(text)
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
                                                        text = parseSimpleMarkdown(itemDetail, accentColor),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                } else {
                                                    Text(
                                                        text = parseSimpleMarkdown(itemDetail, accentColor),
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = MaterialTheme.colorScheme.onSurface,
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

                // Full-width OK pill button
                Button(
                    onClick = onDismiss,
                    shape = buttonShape,
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text(
                        text = stringResource(android.R.string.ok),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
