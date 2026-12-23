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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.text.style.TextAlign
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
import pushkar.chorus.music.ui.theme.nothing

/**
 * Dedicated Android Library Imports hub (Spotify, YouTube Music, Apple Music, Amazon Music, CSV/M3U).
 * Zero hard-coded colors: reads strictly from MaterialTheme.colorScheme / MaterialTheme.nothing.
 */
@Composable
fun LibraryImportsScreen(
    navController: NavController,
    headerContent: @Composable () -> Unit = {},
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme

    var query by remember { mutableStateOf("") }
    var showYoutubeImportDialog by remember { mutableStateOf(false) }
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) { "SAPISID" in parseCookieString(innerTubeCookie) }
    val playlists by database.playlistsByCreateDateAsc().collectAsState(initial = emptyList())
    val filteredPlaylists = remember(playlists, query) {
        if (query.isBlank()) playlists
        else playlists.filter { it.playlist.name.contains(query, ignoreCase = true) }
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
                Surface(
                    shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
                    color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
                    border = BorderStroke(
                        if (isNothing) tokens.borderWidth else 1.dp,
                        if (isNothing) tokens.border else colors.primary.copy(alpha = 0.25f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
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
                                    painter = painterResource(R.drawable.library_add),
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
                            Text("Go to Import Page")
                        }
                    }
                }
            }
        }

        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filter imported playlists") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (filteredPlaylists.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 20.dp),
                    color = if (isNothing) tokens.surface1 else colors.surfaceContainerLow,
                    border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = "No imported playlists yet",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                        )
                        Text(
                            text = "Import your playlists from Account or the Import page to see them here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        } else {
            item {
                Material3SettingsGroup(
                    title = "Imported Playlists (${filteredPlaylists.size})",
                    items = filteredPlaylists.map { pl ->
                        val sourceLabel = when {
                            pl.playlist.browseId?.startsWith("SP") == true -> "Spotify"
                            pl.playlist.browseId?.startsWith("VL") == true -> "YouTube"
                            pl.playlist.browseId != null -> "Synced"
                            else -> "Local"
                        }
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.playlist_play),
                            title = { Text(pl.playlist.name) },
                            description = { Text("${pl.songCount} songs") },
                            trailingContent = {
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
                            },
                            onClick = { navController.navigate("my_playlist/${pl.id}") },
                        )
                    },
                )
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
