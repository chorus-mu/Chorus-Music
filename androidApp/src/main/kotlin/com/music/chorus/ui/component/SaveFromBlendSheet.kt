package pushkar.chorus.music.ui.component

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import pushkar.chorus.music.blend.BlendApi
import pushkar.chorus.music.blend.BlendResult
import pushkar.chorus.music.blend.BlendTrack
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Strictly read-only Blend -> Personal Playlist exporter.
 * Users can select songs FROM a Blend and save them to one of their own playlists
 * (or create a brand-new playlist) — never adds songs back into the Blend.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaveFromBlendSheet(
    blend: BlendResult,
    database: MusicDatabase,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val sheetState = androidx.compose.material3.rememberBottomSheetState(initialValue = androidx.compose.material3.SheetValue.Hidden, confirmValueChange = { it != androidx.compose.material3.SheetValue.PartiallyExpanded })
    val allPlaylists by remember(database) { database.playlistsByCreateDateAsc() }.collectAsState(initial = emptyList())
    val editablePlaylists = remember(allPlaylists) {
        allPlaylists.filter { !it.playlist.id.startsWith("chorus_blend_") && it.playlist.isEditable }
    }

    var filter by remember { mutableStateOf("all") } // all | shared | new
    val visibleTracks = remember(blend.tracks, filter) {
        when (filter) {
            "shared" -> blend.tracks.filter { it.isShared }
            "new" -> blend.tracks.filter { it.isNewToday }
            else -> blend.tracks
        }
    }
    var selectedIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showTargetPicker by remember { mutableStateOf(false) }
    var showNewPlaylistDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("${blend.playlistTitle} Picks") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (isNothing) tokens.surface1 else colors.surfaceContainerLow,
        contentColor = if (isNothing) tokens.textPrimary else colors.onSurface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            Text(
                text = "Save songs to your playlist",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = if (isNothing) tokens.textPrimary else colors.onSurface,
            )
            Text(
                text = "Blends refresh automatically. Pick songs you want to keep as your own.",
                style = MaterialTheme.typography.bodySmall,
                color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
            )

            Spacer(Modifier.height(10.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "all", onClick = { filter = "all" }, label = { Text("All (${blend.tracks.size})") })
                FilterChip(
                    selected = filter == "shared",
                    onClick = { filter = "shared" },
                    label = { Text("Shared (${blend.tracks.count { it.isShared }})") },
                )
                if (blend.tracks.any { it.isNewToday }) {
                    FilterChip(
                        selected = filter == "new",
                        onClick = { filter = "new" },
                        label = { Text("New (${blend.tracks.count { it.isNewToday }})") },
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(visibleTracks, key = { it.track.id }) { bt ->
                    val checked = bt.track.id in selectedIds
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable {
                                selectedIds = if (checked) selectedIds - bt.track.id else selectedIds + bt.track.id
                            }
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                    ) {
                        Icon(
                            imageVector = if (checked) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AsyncImage(
                            model = bt.track.thumbnail,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = bt.track.title,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = bt.track.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TextButton(
                    onClick = {
                        selectedIds = if (selectedIds.size == visibleTracks.size) emptySet()
                        else visibleTracks.mapTo(HashSet()) { it.track.id }
                    },
                ) {
                    Text(if (selectedIds.size == visibleTracks.size && visibleTracks.isNotEmpty()) "Clear" else "Select all")
                }
                Button(
                    onClick = { showTargetPicker = true },
                    enabled = selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(999.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = if (isNothing) tokens.accentRed else colors.primary,
                        contentColor = if (isNothing) tokens.canvas else colors.onPrimary,
                    ),
                ) {
                    Text("Save ${selectedIds.size} song${if (selectedIds.size == 1) "" else "s"}")
                }
            }
        }
    }

    if (showTargetPicker) {
        val chosen: List<BlendTrack> = blend.tracks.filter { it.track.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showTargetPicker = false },
            title = { Text("Save to playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                showTargetPicker = false
                                showNewPlaylistDialog = true
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        }
                        Text("Create new playlist", fontWeight = FontWeight.SemiBold)
                    }
                    if (editablePlaylists.isNotEmpty()) {
                        pushkar.chorus.music.ui.component.ChorusSheetDivider()
                        editablePlaylists.take(8).forEach { pl ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showTargetPicker = false
                                        scope.launch {
                                            val count = BlendApi.copyTracksToPlaylist(database, pl.id, chosen)
                                            Toast.makeText(context, "Saved $count songs to ${pl.playlist.name}", Toast.LENGTH_SHORT).show()
                                            onDismiss()
                                        }
                                    }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                            ) {
                                Text(pl.playlist.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Text("${pl.songCount}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTargetPicker = false }) { Text("Cancel") }
            },
        )
    }

    if (showNewPlaylistDialog) {
        val chosen: List<BlendTrack> = blend.tracks.filter { it.track.id in selectedIds }
        AlertDialog(
            onDismissRequest = { showNewPlaylistDialog = false },
            title = { Text("New playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { if (it.length <= 60) newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNewPlaylistDialog = false
                        scope.launch {
                            BlendApi.createPersonalPlaylistFromBlend(database, newPlaylistName, chosen)
                            Toast.makeText(context, "Created \"$newPlaylistName\"", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        }
                    },
                ) { Text("Create & Save") }
            },
            dismissButton = {
                TextButton(onClick = { showNewPlaylistDialog = false }) { Text("Cancel") }
            },
        )
    }
}
