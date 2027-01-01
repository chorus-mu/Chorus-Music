package pushkar.chorus.music.ui.screens.settings

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.chorus.auth.AccountStatsStore
import com.music.chorus.auth.ChorusAccountManager
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.utils.backToMain

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountStatsScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val version by AccountStatsStore.version.collectAsState()

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val cardColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainer
    val cardBorder = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 22.dp)

    val userId = chorusAccount?.userId
    val totalPlayMs = remember(userId, version) {
        if (userId != null) AccountStatsStore.getTotalPlayTimeMs(context, userId) else 0L
    }
    val topSongs = remember(userId, version) {
        if (userId != null) AccountStatsStore.getTopSongs(context, userId, 10) else emptyList()
    }
    val topArtists = remember(userId, version) {
        if (userId != null) AccountStatsStore.getTopArtists(context, userId, 8) else emptyList()
    }
    val history = remember(userId, version) {
        if (userId != null) AccountStatsStore.getHistory(context, userId, 40) else emptyList()
    }

    val listState = rememberLazyListState()
    val hazeState = remember { HazeState() }
    val showTopHaze by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pushkar.chorus.music.ui.theme.pageContainerColor())
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal)),
    ) {
        if (chorusAccount == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(32.dp),
            ) {
                Text(
                    text = "Sign in to a Chorus account to view account-only stats and history.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
        val hours = totalPlayMs / 3_600_000L
        val mins = (totalPlayMs % 3_600_000L) / 60_000L

        val bottomInset = LocalPlayerAwareWindowInsets.current
            .asPaddingValues()
            .calculateBottomPadding()

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = AppBarHeight + 12.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState),
        ) {
            item(key = "acct_stats_summary") {
                Surface(
                    shape = cardShape,
                    color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.primaryContainer,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "@${chorusAccount?.username.orEmpty()}",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isNothing) accent else MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (hours > 0) "${hours}h ${mins}m listened" else "${mins}m listened",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "Your personal listening summary",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
                        )
                    }
                }
            }

            if (topSongs.isNotEmpty()) {
                item(key = "acct_top_songs_hdr") {
                    Text(
                        text = if (isNothing) "TOP SONGS" else "Top Songs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(topSongs, key = { "ts_${it.key}" }) { item ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(12.dp),
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHigh),
                            ) {
                                if (!item.thumbnailUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = item.thumbnailUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(Icons.Rounded.MusicNote, contentDescription = null)
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = item.subtitle.ifBlank { "Unknown artist" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${item.playCount}x",
                                style = MaterialTheme.typography.labelLarge,
                                color = accent,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            if (topArtists.isNotEmpty()) {
                item(key = "acct_top_artists_hdr") {
                    Text(
                        text = if (isNothing) "TOP ARTISTS" else "Top Artists",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                items(topArtists, key = { "ta_${it.key}" }) { artist ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = artist.title,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = artist.subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                            )
                        }
                    }
                }
            }

            item(key = "acct_hist_hdr") {
                Text(
                    text = if (isNothing) "RECENT HISTORY" else "Recent History",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            if (history.isEmpty()) {
                item(key = "acct_hist_empty") {
                    Text(
                        text = "Plays recorded while signed in to @${chorusAccount?.username.orEmpty()} will appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                items(history, key = { "h_${it.id}" }) { entry ->
                    val ago = DateUtils.getRelativeTimeSpanString(entry.playedAtMs).toString()
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = cardColor,
                        border = cardBorder,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                Text(
                                    text = "${entry.artist.ifBlank { "Unknown" }} · $ago",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(12.dp)) }
        }
        }
        TopBarHazeOverlay(
            hazeState = hazeState,
            visible = showTopHaze,
        )
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle(text = "Account stats & history") },
            navigationIcon = { TopBarBackButton(navController) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }
}
