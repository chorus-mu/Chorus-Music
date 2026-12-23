package pushkar.chorus.music.ui.screens.library

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.component.PillSegmentedControl
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ChipSortTypeKey
import pushkar.chorus.music.constants.LibraryFilter
import pushkar.chorus.music.ui.component.ChipsRow
import pushkar.chorus.music.utils.rememberEnumPreference
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.BindTopRefreshOverlay
import pushkar.chorus.music.constants.FloatingToolbarBottomPadding
import pushkar.chorus.music.constants.MiniPlayerBottomSpacing
import pushkar.chorus.music.constants.MiniPlayerHeight
import pushkar.chorus.music.constants.NavigationBarHeight
import pushkar.chorus.music.ui.component.TextFieldDialog
import pushkar.chorus.music.viewmodels.LibraryViewModel
import pushkar.chorus.music.viewmodels.HiltLibraryViewModel

@Composable
fun LibraryScreen(
    navController: NavController,
    viewModel: LibraryViewModel = hiltViewModel<HiltLibraryViewModel>(),
) {
    var filterType by rememberEnumPreference(ChipSortTypeKey, LibraryFilter.LIBRARY)
    var showCreatePlaylistDialog by rememberSaveable { mutableStateOf(false) }
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
    val scope = rememberCoroutineScope()

    BackHandler(enabled = pagerState.currentPage == 1 || filterType != LibraryFilter.LIBRARY) {
        if (pagerState.currentPage == 1) {
            scope.launch { pagerState.animateScrollToPage(0) }
        } else {
            filterType = LibraryFilter.LIBRARY
        }
    }

    val filterContent = @Composable {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                ChipsRow(
                    chips =
                    listOf(
                        LibraryFilter.PLAYLISTS to stringResource(R.string.filter_playlists),
                        LibraryFilter.SONGS to stringResource(R.string.filter_songs),
                        LibraryFilter.ALBUMS to stringResource(R.string.filter_albums),
                        LibraryFilter.ARTISTS to stringResource(R.string.filter_artists),
                        LibraryFilter.LOCAL to stringResource(R.string.filter_local),
                    ),
                    currentValue = filterType,
                    onValueUpdate = {
                        filterType =
                            if (filterType == it) {
                                LibraryFilter.LIBRARY
                            } else {
                                it
                            }
                        if (pagerState.currentPage != 0) {
                            scope.launch { pagerState.animateScrollToPage(0) }
                        }
                    },
                    modifier = Modifier.weight(1f),
                )
            }
            PillSegmentedControl(
                options = listOf("My Library", "Imports"),
                selectedIndex = pagerState.currentPage,
                onSelect = { idx -> scope.launch { pagerState.animateScrollToPage(idx) } },
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
    }

    val currentInsets = LocalPlayerAwareWindowInsets.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val fabHeightPlusSpacing = if (filterType == LibraryFilter.PLAYLISTS) 140.dp else 0.dp
    val newInsets = remember(currentInsets, density, layoutDirection, fabHeightPlusSpacing) {
        object : WindowInsets {
            override fun getLeft(density: Density, layoutDirection: LayoutDirection) = currentInsets.getLeft(density, layoutDirection)
            override fun getTop(density: Density) = currentInsets.getTop(density)
            override fun getRight(density: Density, layoutDirection: LayoutDirection) = currentInsets.getRight(density, layoutDirection)
            override fun getBottom(density: Density) = currentInsets.getBottom(density) + with(density) { fabHeightPlusSpacing.roundToPx() }
        }
    }

    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()
    BindTopRefreshOverlay(pullRefreshState = pullRefreshState, isRefreshing = isRefreshing)

    CompositionLocalProvider(LocalPlayerAwareWindowInsets provides newInsets) {
        PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            indicator = {},
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
            ) { page ->
                if (page == 1) {
                    LibraryImportsScreen(
                        navController = navController,
                        headerContent = filterContent,
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (filterType) {
                            LibraryFilter.LIBRARY -> LibraryMixScreen(navController, filterContent)
                            LibraryFilter.PLAYLISTS -> LibraryPlaylistsScreen(navController, filterContent)
                            LibraryFilter.SONGS -> LibrarySongsScreen(
                                navController,
                                { filterType = LibraryFilter.LIBRARY })

                            LibraryFilter.ALBUMS -> LibraryAlbumsScreen(
                                navController,
                                { filterType = LibraryFilter.LIBRARY })

                            LibraryFilter.ARTISTS -> LibraryArtistsScreen(
                                navController,
                                { filterType = LibraryFilter.LIBRARY })

                            LibraryFilter.LOCAL -> LocalSongScreen(
                                navController,
                                { filterType = LibraryFilter.LIBRARY },
                                isEmbedded = true
                            )
                        }
                    }
                }
            }
        }
    }

    if (filterType == LibraryFilter.PLAYLISTS) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .padding(
                    end = 16.dp,
                    bottom = FloatingToolbarBottomPadding + NavigationBarHeight + MiniPlayerBottomSpacing + MiniPlayerHeight + 16.dp
                )
        ) {
            Column(
                modifier = Modifier.align(Alignment.BottomEnd),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.End
            ) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.create_playlist)) },
                    icon = { Icon(painter = painterResource(R.drawable.add), contentDescription = "Create playlist") },
                    onClick = { showCreatePlaylistDialog = true },
                    shape = androidx.compose.foundation.shape.CircleShape,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }

    if (showCreatePlaylistDialog) {
        pushkar.chorus.music.ui.component.CreatePlaylistDialog(
            onDismiss = { showCreatePlaylistDialog = false },
            initialTextFieldValue = null,
            allowSyncing = true,
            onPlaylistCreated = { playlistId ->
                showCreatePlaylistDialog = false
                navController.navigate("my_playlist/$playlistId")
            }
        )
    }
}
