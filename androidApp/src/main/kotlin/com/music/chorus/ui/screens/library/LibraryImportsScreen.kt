package pushkar.chorus.music.ui.screens.library

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import com.music.innertube.utils.parseCookieString
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.utils.rememberPreference
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TextFieldDialog
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing

/**
 * Dedicated Android Library Imports hub (Spotify, YouTube Music, Apple Music, Amazon Music, CSV/M3U).
 * Zero hard-coded colors: reads strictly from MaterialTheme.colorScheme / MaterialTheme.nothing.
 */
enum class ImportPlaylistFilter(val label: String) {
    IMPORTED("Imported"),
    LOCAL("Local"),
    ALL("All"),
}

private fun isImportedPlaylist(pl: pushkar.chorus.music.db.entities.Playlist): Boolean =
    !pl.playlist.isLocal && (
        pl.playlist.browseId != null ||
            !pl.playlist.syncUrl.isNullOrBlank() ||
            pl.playlist.id.startsWith("SPOTIFY_PLAYLIST_") ||
            pl.playlist.id == "SPOTIFY_LIKED_SONGS" ||
            pl.playlist.id.startsWith("UNIVERSAL_PLAYLIST_")
    )

@Composable
fun LibraryImportsScreen(
    navController: NavController,
    activeFilter: ImportPlaylistFilter = ImportPlaylistFilter.IMPORTED,
    headerContent: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme

    var showYoutubeImportDialog by remember { mutableStateOf(false) }
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
    val playlists by database.playlistsByCreateDateAsc().collectAsState(initial = emptyList())
    val filteredPlaylists = remember(playlists, activeFilter) {
        playlists.filter { pl ->
            when (activeFilter) {
                ImportPlaylistFilter.IMPORTED -> isImportedPlaylist(pl)
                ImportPlaylistFilter.LOCAL -> !isImportedPlaylist(pl)
                ImportPlaylistFilter.ALL -> true
            }
        }
    }

    val insets = LocalPlayerAwareWindowInsets.current.only(
        WindowInsetsSides.Top + WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    ).asPaddingValues()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = insets.calculateTopPadding() + 8.dp,
            bottom = insets.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { headerContent() }

        if (!isLoggedIn) {
            item {
                val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
                val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)
                val baseColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.3f)
                Surface(
                    shape = cardShape,
                    color = if (hasWash) androidx.compose.ui.graphics.Color.Transparent else baseColor,
                    border = BorderStroke(
                        if (isNothing) tokens.borderWidth else 1.dp,
                        if (isNothing) tokens.border else colors.primary.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (hasWash) {
                                Modifier.subtleButtonWash(
                                    baseColor = baseColor,
                                    shape = cardShape,
                                    isPrimary = false,
                                )
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = if (isNothing) tokens.surface2 else colors.primaryContainer,
                            modifier = Modifier.size(56.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_import_apps),
                                    contentDescription = null,
                                    tint = if (isNothing) tokens.accentRed else colors.onPrimaryContainer,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Text(
                            text = "Sign in to sync your imports",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                            textAlign = TextAlign.Center,
                        )
                        Text(
                            text = "Sign in to sync and import your playlists from anywhere.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = { navController.navigate("settings/spotify_import") },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isNothing) tokens.accentRed else colors.primary,
                                contentColor = colors.onPrimary,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Import from other apps")
                        }
                    }
                }
            }
        }

        if (filteredPlaylists.isEmpty()) {
            item {
                val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
                val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 20.dp)
                val baseColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.3f)
                Surface(
                    shape = cardShape,
                    color = if (hasWash) androidx.compose.ui.graphics.Color.Transparent else baseColor,
                    border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (hasWash) {
                                Modifier.subtleButtonWash(
                                    baseColor = baseColor,
                                    shape = cardShape,
                                    isPrimary = false,
                                )
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = when (activeFilter) {
                                ImportPlaylistFilter.IMPORTED -> "No imported playlists yet"
                                ImportPlaylistFilter.LOCAL -> "No local playlists yet"
                                ImportPlaylistFilter.ALL -> "No playlists yet"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                        )
                        Text(
                            text = if (activeFilter == ImportPlaylistFilter.IMPORTED) {
                                "Import your playlists from Account or the Import page to see them here."
                            } else {
                                "Playlists you create inside Chorus will appear here."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${activeFilter.label} Playlists (${filteredPlaylists.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isNothing) tokens.textSecondary else colors.primary,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                    )
                    filteredPlaylists.forEach { pl ->
                        val sourceLabel = when {
                            pl.playlist.browseId?.startsWith("BLEND:") == true -> "Blend"
                            pl.playlist.browseId?.startsWith("SP") == true ||
                                pl.playlist.id.startsWith("SPOTIFY_PLAYLIST_") ||
                                pl.playlist.id == "SPOTIFY_LIKED_SONGS" -> "Spotify"
                            pl.playlist.browseId?.startsWith("VL") == true || pl.playlist.browseId?.startsWith("PL") == true -> "YouTube"
                            pl.playlist.id.startsWith("UNIVERSAL_PLAYLIST_") -> "Imported"
                            !pl.playlist.syncUrl.isNullOrBlank() || pl.playlist.browseId != null -> "Synced"
                            else -> "Local"
                        }
                        val thumbUrl = pl.playlist.thumbnailUrl?.takeIf { it.isNotBlank() }
                            ?: pl.thumbnails.firstOrNull()
                        val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
                        val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 16.dp)
                        val baseColor = if (isNothing) tokens.surface1 else colors.surfaceVariant.copy(alpha = 0.3f)
                        Surface(
                            onClick = { navController.navigate("my_playlist/${pl.id}") },
                            shape = cardShape,
                            color = if (hasWash) androidx.compose.ui.graphics.Color.Transparent else baseColor,
                            border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (hasWash) {
                                        Modifier.subtleButtonWash(
                                            baseColor = baseColor,
                                            shape = cardShape,
                                            isPrimary = false,
                                        )
                                    } else {
                                        Modifier
                                    }
                                ),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                            ) {
                                if (thumbUrl != null) {
                                    AsyncImage(
                                        model = thumbUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(12.dp)),
                                    )
                                } else {
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isNothing) tokens.surface2 else colors.surfaceContainerHigh,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                painter = painterResource(R.drawable.playlist_play),
                                                contentDescription = null,
                                                tint = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                                                modifier = Modifier.size(22.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = pl.playlist.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isNothing) tokens.textPrimary else colors.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${pl.songCount} songs",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                                        maxLines = 1,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = if (isNothing) tokens.surface2 else colors.secondaryContainer,
                                    border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
                                ) {
                                    Text(
                                        text = sourceLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isNothing) tokens.textPrimary else colors.onSecondaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showYoutubeImportDialog) {
        val url = remember { TextFieldValue("") }
        TextFieldDialog(
            icon = { Icon(painterResource(R.drawable.link), contentDescription = null) },
            title = {
                Column {
                    Text(text = "Import playlist from YouTube Music")
                    Text(
                        text = "Paste the public YouTube Music playlist link below",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            },
            initialTextFieldValue = url,
            autoFocus = true,
            onDismiss = { showYoutubeImportDialog = false },
            onDone = { finalUrl ->
                val listId = Regex("[?&]list=([a-zA-Z0-9_-]+)").find(finalUrl)?.groupValues?.get(1)
                if (listId != null) {
                    navController.navigate("online_playlist/$listId")
                } else {
                    Toast.makeText(context, "Invalid playlist URL", Toast.LENGTH_SHORT).show()
                }
                showYoutubeImportDialog = false
            },
        )
    }
}
