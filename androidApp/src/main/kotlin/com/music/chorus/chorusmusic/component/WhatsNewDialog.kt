@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.WhatsNewInfo
import pushkar.chorus.music.chorusmusic.updater.parseMarkdownToSections
import pushkar.chorus.music.chorusmusic.updater.splitChangelogItem
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Distinct celebratory "What's New" showcase displayed after installing a newer Chorus version.
 * Features a 2-column highlight tile grid (instead of StartupUpdateDialog's release list)
 * plus a compact summary strip and a single full-width pill action.
 */
@Composable
fun WhatsNewDialog(
    version: String,
    info: WhatsNewInfo,
    onDismiss: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val secondaryAccent = if (isNothing) NothingRed else MaterialTheme.colorScheme.secondary
    val tertiaryAccent = if (isNothing) NothingRed else MaterialTheme.colorScheme.tertiary
    val buttonShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(18.dp, 60)
    val tileShape = if (isNothing) RoundedCornerShape(16.dp) else AbsoluteSmoothCornerShape(20.dp, 60)
    val tileBg = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerLow

    val (effectiveDescription, effectiveSections) = remember(info) {
        if (info.changelog.isNotEmpty()) {
            info.description?.takeIf { it.isNotBlank() } to info.changelog
        } else if (!info.description.isNullOrBlank()) {
            parseMarkdownToSections(info.description)
        } else {
            null to emptyList()
        }
    }

    val showcaseTiles = remember(effectiveSections) {
        effectiveSections.flatMap { section ->
            section.items.take(1).map { raw ->
                val (h, d) = splitChangelogItem(raw)
                val cleanTitle = section.title
                    .removePrefix("New Feature:")
                    .removePrefix("New:")
                    .trim()
                    .ifBlank { h ?: "Highlight" }
                val cleanDetail = if (h != null && d.isNotBlank()) d else raw.removePrefix("* ").removePrefix("- ").replace("**", "").trim()
                cleanTitle to cleanDetail
            }
        }.take(4)
    }

    val moreItems = remember(effectiveSections) {
        effectiveSections.drop(4).flatMap { it.items }.take(3).map {
            val (h, d) = splitChangelogItem(it)
            h ?: d.removePrefix("* ").removePrefix("- ").replace("**", "").trim()
        }
    }

    UpdateModalShell(onDismissRequest = onDismiss) {
        UpdateHeroHeader(
            badgeText = "v$version",
            titleText = "Welcome to v$version",
            subtitleText = effectiveDescription,
            onClose = onDismiss,
            accentIcon = {
                Icon(
                    painter = painterResource(R.drawable.new_release),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (showcaseTiles.isNotEmpty()) {
                UpdateSectionHeading(title = "Highlights", accent = accent)
                showcaseTiles.chunked(2).forEachIndexed { rowIdx, row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEachIndexed { colIdx, (title, detail) ->
                            val idx = rowIdx * 2 + colIdx
                            val tileAccent = when (idx % 3) {
                                0 -> accent
                                1 -> secondaryAccent
                                else -> tertiaryAccent
                            }
                            Surface(
                                shape = tileShape,
                                color = tileBg,
                                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                                modifier = Modifier.weight(1f),
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(tileAccent.copy(alpha = 0.16f)),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(tileAccent),
                                        )
                                    }
                                    Text(
                                        text = if (isNothing) title.uppercase() else title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = detail,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (row.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (moreItems.isNotEmpty()) {
                Surface(
                    shape = tileShape,
                    color = tileBg,
                    border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        UpdateSectionHeading(title = "More improvements", accent = accent)
                        moreItems.forEach { text ->
                            Text(
                                text = "• $text",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = onDismiss,
            shape = buttonShape,
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        ) {
            Text(
                text = if (isNothing) "LET'S GO" else "Let's go",
                fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
