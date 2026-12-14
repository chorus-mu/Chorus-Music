package pushkar.chorus.music.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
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
import com.music.innertube.models.AlbumItem
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.navigation.AppNavigator
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.new_release_albums
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.resources.appString
import pushkar.chorus.music.viewmodels.NewReleaseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NewReleaseScreen(
    navigator: AppNavigator,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: NewReleaseViewModel,
    activeAlbumId: String? = null,
    isPlaying: Boolean = false,
    albumItemContent: @Composable (album: AlbumItem, isActive: Boolean, isPlaying: Boolean, modifier: Modifier) -> Unit,
    albumMenuContent: @Composable (album: AlbumItem, onDismiss: () -> Unit) -> Unit,
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current

    val newReleaseAlbums by viewModel.newReleaseAlbums.collectAsState()
    val gridItemSize by viewModel.gridItemSize.collectAsState()
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp),
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
        modifier = Modifier.hazeSource(state = hazeState),
    ) {
        items(
            items = newReleaseAlbums.distinctBy { it.id },
            key = { it.id },
        ) { album ->
            albumItemContent(
                album,
                activeAlbumId == album.id,
                isPlaying,
                Modifier
                    .combinedClickable(
                        onClick = {
                            navigator.openAlbum(album.id)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                albumMenuContent(album, menuState::dismiss)
                            }
                        },
                    ),
            )
        }

        if (newReleaseAlbums.isEmpty()) {
            items(8) {
                ShimmerHost {
                    GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                }
            }
        }
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = appString(Res.string.new_release_albums),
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
