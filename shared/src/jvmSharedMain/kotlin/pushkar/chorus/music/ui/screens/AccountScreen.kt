package pushkar.chorus.music.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.ui.graphics.Color
import pushkar.chorus.music.ui.component.TopBarBackButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.music.innertube.models.YTItem
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.navigation.AppNavigator
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.account
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.resources.appString
import pushkar.chorus.music.viewmodels.AccountContentType
import pushkar.chorus.music.viewmodels.AccountViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    navigator: AppNavigator,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AccountViewModel,
    gridItemSize: GridItemSize = GridItemSize.BIG,
    chipsRowContent: @Composable (AccountContentType, (AccountContentType) -> Unit) -> Unit,
    itemContent: @Composable (item: YTItem, modifier: Modifier) -> Unit,
    itemMenuContent: @Composable (item: YTItem, onDismiss: () -> Unit) -> Unit,
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current

    val playlists by viewModel.playlists.collectAsState()
    val albums by viewModel.albums.collectAsState()
    val artists by viewModel.artists.collectAsState()
    val selectedContentType by viewModel.selectedContentType.collectAsState()
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp),
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
        modifier = Modifier.hazeSource(state = hazeState),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            chipsRowContent(selectedContentType) { viewModel.setSelectedContentType(it) }
        }

        when (selectedContentType) {
            AccountContentType.PLAYLISTS -> {
                items(
                    items = playlists.orEmpty().distinctBy { it.id },
                    key = { it.id },
                ) { item ->
                    itemContent(
                        item,
                        Modifier
                            .combinedClickable(
                                onClick = {
                                    navigator.openOnlinePlaylist(item.id)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        itemMenuContent(item, menuState::dismiss)
                                    }
                                },
                            ),
                    )
                }

                if (playlists == null) {
                    items(8) {
                        ShimmerHost {
                            GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                        }
                    }
                }
            }

            AccountContentType.ALBUMS -> {
                items(
                    items = albums.orEmpty().distinctBy { it.id },
                    key = { it.id }
                ) { item ->
                    itemContent(
                        item,
                        Modifier
                            .combinedClickable(
                                onClick = {
                                    navigator.openAlbum(item.id)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        itemMenuContent(item, menuState::dismiss)
                                    }
                                }
                            )
                    )
                }

                if (albums == null) {
                    items(8) {
                        ShimmerHost {
                            GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                        }
                    }
                }
            }

            AccountContentType.ARTISTS -> {
                items(
                    items = artists.orEmpty().distinctBy { it.id },
                    key = { it.id }
                ) { item ->
                    itemContent(
                        item,
                        Modifier
                            .combinedClickable(
                                onClick = {
                                    navigator.openArtist(item.id)
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menuState.show {
                                        itemMenuContent(item, menuState::dismiss)
                                    }
                                }
                            )
                    )
                }

                if (artists == null) {
                    items(8) {
                        ShimmerHost {
                            GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                        }
                    }
                }
            }
        }
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = appString(Res.string.account),
            )
        },
        navigationIcon = {
            TopBarBackButton(navigator = navigator)
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
        scrollBehavior = scrollBehavior,
    )
    }
}
