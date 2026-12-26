package pushkar.chorus.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.musicflow.MusicFlowFeedState
import pushkar.chorus.music.musicflow.MusicFlowItem

/**
 * Top-bar three-dot sheet for Music Flow
 * using Chorus's Material3MenuGroup so Normal, Monochrome, and Nothing OS stay unified.
 */
@Composable
fun MusicFlowTopMenu(
    state: MusicFlowFeedState,
    selectedItem: MusicFlowItem?,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onOpenPlayer: () -> Unit,
    onRestoreQueue: () -> Unit,
    onNotInterested: (MusicFlowItem, Boolean) -> Unit,
    onLessLikeThis: (MusicFlowItem) -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 24.dp)
            .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 4.dp),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_music_flow_swipe),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Flow",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Swipe discovery controls",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Unified actions group
        val items = buildList {
            add(
                Material3MenuItemData(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.expand_less),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = { Text("Open player") },
                    description = { Text("Return to full player") },
                    onClick = {
                        onDismiss()
                        onOpenPlayer()
                    },
                ),
            )

            if (state.canRestorePreviousQueue) {
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.history),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Restore previous queue") },
                        description = { Text("Resume where you left off") },
                        onClick = {
                            onDismiss()
                            onRestoreQueue()
                        },
                    ),
                )
            }

            if (state.selectedIndex > 0) {
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.skip_previous),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Previous") },
                        onClick = {
                            onDismiss()
                            onPrevious()
                        },
                    ),
                )
            }

            if (state.selectedIndex < state.items.lastIndex) {
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.skip_next),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Next") },
                        onClick = {
                            onDismiss()
                            onNext()
                        },
                    ),
                )
            }

            selectedItem?.let { item ->
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.remove),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Less like this") },
                        description = { Text("Tune recommendations") },
                        onClick = {
                            onDismiss()
                            onLessLikeThis(item)
                        },
                    ),
                )
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Not interested") },
                        description = { Text("Skip this track") },
                        onClick = {
                            onDismiss()
                            onNotInterested(item, false)
                        },
                    ),
                )
                add(
                    Material3MenuItemData(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.delete),
                                contentDescription = null,
                                modifier = Modifier.size(24.dp),
                            )
                        },
                        title = { Text("Never recommend") },
                        description = { Text("Remove from this feed") },
                        onClick = {
                            onDismiss()
                            onNotInterested(item, true)
                        },
                    ),
                )
            }

            add(
                Material3MenuItemData(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.settings),
                            contentDescription = null,
                            modifier = Modifier.size(24.dp),
                        )
                    },
                    title = { Text(stringResource(R.string.settings)) },
                    description = { Text("Music Flow preferences") },
                    onClick = {
                        onDismiss()
                        onSettings()
                    },
                ),
            )
        }

        Material3MenuGroup(items = items)
    }
}
