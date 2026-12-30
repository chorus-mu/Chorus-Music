package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.ui.platform.LocalContext
import com.music.chorus.auth.ChorusAccountManager
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.YtmLinkedToChorusKey
import com.music.innertube.utils.parseCookieString
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.YTItem
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.ChipsRow
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.component.YouTubeGridItem
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.menu.YouTubeArtistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.AccountContentType
import pushkar.chorus.music.viewmodels.HiltAccountViewModel
import pushkar.chorus.music.viewmodels.HomeViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeMusicProfileScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    accountViewModel: HiltAccountViewModel = hiltViewModel(),
    homeViewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()
    val hazeState = remember { HazeState() }
    val showHazeOverlay by remember {
        derivedStateOf {
            gridState.firstVisibleItemIndex > 0 || gridState.firstVisibleItemScrollOffset > 0
        }
    }

    val context = LocalContext.current
    val (gridItemSize) = rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
    val (accountEmail) = rememberPreference(AccountEmailKey, "")
    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val (ytmLinkedToChorus) = rememberPreference(YtmLinkedToChorusKey, false)
    val isYtmLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val isLinked = isYtmLoggedIn && !chorusAccount?.username.isNullOrBlank() && ytmLinkedToChorus
    val accountName by homeViewModel.accountName.collectAsState()
    val avatarUrl by homeViewModel.accountImageUrl.collectAsState()

    val playlists by accountViewModel.playlists.collectAsState()
    val albums by accountViewModel.albums.collectAsState()
    val artists by accountViewModel.artists.collectAsState()
    val selectedContentType by accountViewModel.selectedContentType.collectAsState()

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val hasWash = !isNothing && LocalGradientWashPreset.current != null
    val cardColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    val cardBorder = if (isNothing) BorderStroke(1.dp, tokens.border) else null
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)

    val showItemMenu: (YTItem) -> Unit = { item ->
        menuState.show {
            when (item) {
                is PlaylistItem -> YouTubePlaylistMenu(
                    playlist = item,
                    coroutineScope = coroutineScope,
                    onDismiss = menuState::dismiss,
                )
                is AlbumItem -> OnlineAlbumMenu(
                    albumItem = item,
                    navController = navController,
                    onDismiss = menuState::dismiss,
                )
                is ArtistItem -> YouTubeArtistMenu(
                    artist = item,
                    onDismiss = menuState::dismiss,
                )
                else -> Unit
            }
        }
    }

    Scaffold(
        topBar = {
            Box(modifier = Modifier.fillMaxWidth()) {
                TopBarHazeOverlay(hazeState = hazeState, visible = showHazeOverlay)
                CenterAlignedTopAppBar(
                    title = { AppTopBarTitle(text = "YouTube Music Profile") },
                    navigationIcon = { TopBarBackButton(navController) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            }
        },
    ) { padding ->
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(
                minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp,
            ),
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = LocalPlayerAwareWindowInsets.current.asPaddingValues().calculateBottomPadding() + 24.dp,
                start = 12.dp,
                end = 12.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal),
                ),
        ) {
            // Hero avatar & identity card (matches ChorusProfileScreen parity)
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = cardShape,
                    color = if (hasWash) Color.Transparent else cardColor,
                    border = cardBorder,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                        .then(
                            if (hasWash) {
                                Modifier.subtleButtonWash(
                                    baseColor = cardColor,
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
                            .padding(vertical = 24.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(modifier = Modifier.size(92.dp)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(CircleShape)
                                    .background(accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (!avatarUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = avatarUrl,
                                        contentDescription = "YouTube Music avatar",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.account),
                                        contentDescription = null,
                                        tint = accent,
                                        modifier = Modifier.size(40.dp),
                                    )
                                }
                            }
                            if (isLinked) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    border = BorderStroke(1.dp, if (isNothing) tokens.border else MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .size(28.dp)
                                        .align(Alignment.BottomEnd),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Link,
                                            contentDescription = "Linked with Chorus account",
                                            tint = accent,
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = accountName.ifBlank { "YouTube Music" },
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = accountEmail.ifBlank { "Connected with YouTube Music" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Spacer(Modifier.height(2.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            ProfileStatCell(
                                value = playlists?.size?.toString() ?: "—",
                                label = stringResource(R.string.filter_playlists),
                            )
                            ProfileStatCell(
                                value = albums?.size?.toString() ?: "—",
                                label = stringResource(R.string.filter_albums),
                            )
                            ProfileStatCell(
                                value = artists?.size?.toString() ?: "—",
                                label = stringResource(R.string.filter_artists),
                            )
                        }
                    }
                }
            }

            // History & Stats shortcuts
            item(span = { GridItemSpan(maxLineSpan) }) {
                Box(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Material3SettingsGroup(
                        title = null,
                        compact = true,
                        items = listOf(
                            Material3SettingsItem(
                                title = { Text(stringResource(R.string.history)) },
                                description = { Text("Recently played songs & YouTube Music activity") },
                                icon = painterResource(R.drawable.history),
                                onClick = { navController.navigate("history") },
                            ),
                            Material3SettingsItem(
                                title = { Text(stringResource(R.string.stats)) },
                                description = { Text("Listening time, top songs & artists") },
                                icon = painterResource(R.drawable.stats),
                                onClick = { navController.navigate("stats") },
                            ),
                        ),
                    )
                }
            }

            // Library filter chips
            item(span = { GridItemSpan(maxLineSpan) }) {
                ChipsRow(
                    chips = listOf(
                        AccountContentType.PLAYLISTS to stringResource(R.string.filter_playlists),
                        AccountContentType.ALBUMS to stringResource(R.string.filter_albums),
                        AccountContentType.ARTISTS to stringResource(R.string.filter_artists),
                    ),
                    currentValue = selectedContentType,
                    onValueUpdate = { accountViewModel.setSelectedContentType(it) },
                )
            }

            // Content grid with clean empty states (no endless skeleton shimmer)
            val currentItems: List<YTItem>? = when (selectedContentType) {
                AccountContentType.PLAYLISTS -> playlists
                AccountContentType.ALBUMS -> albums
                AccountContentType.ARTISTS -> artists
            }
            val emptyMessage = when (selectedContentType) {
                AccountContentType.PLAYLISTS -> "No playlists found"
                AccountContentType.ALBUMS -> "No albums found"
                AccountContentType.ARTISTS -> "No artists found"
            }

            when {
                currentItems == null -> {
                    items(6) {
                        ShimmerHost {
                            GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                        }
                    }
                }
                currentItems.isEmpty() -> {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 40.dp, horizontal = 24.dp),
                        ) {
                            Text(
                                text = emptyMessage,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
                else -> {
                    items(
                        items = currentItems.distinctBy { it.id },
                        key = { it.id },
                    ) { item ->
                        YouTubeGridItem(
                            item = item,
                            fillMaxWidth = true,
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    when (item) {
                                        is PlaylistItem -> navController.navigate("online_playlist/${item.id}")
                                        is AlbumItem -> navController.navigate("album/${item.id}")
                                        is ArtistItem -> navController.navigate("artist/${item.id}")
                                        else -> Unit
                                    }
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    showItemMenu(item)
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileStatCell(
    value: String,
    label: String,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
