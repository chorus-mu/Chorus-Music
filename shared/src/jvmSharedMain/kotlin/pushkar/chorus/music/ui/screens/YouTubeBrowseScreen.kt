package pushkar.chorus.music.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import pushkar.chorus.music.ui.component.TopBarBackButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.YTItem
import pushkar.chorus.music.LocalIsOffline
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalSnackbarHostState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.navigation.AppNavigator
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.offline
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.resources.appPainter
import pushkar.chorus.music.viewmodels.YouTubeBrowseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YouTubeBrowseScreen(
    navigator: AppNavigator,
    viewModel: YouTubeBrowseViewModel,
    gridItemSize: GridItemSize = GridItemSize.BIG,
    activeMediaId: String? = null,
    activeAlbumId: String? = null,
    isPlaying: Boolean = false,
    onSongClick: (SongItem) -> Unit,
    itemContent: @Composable (item: YTItem, isActive: Boolean, isPlaying: Boolean, modifier: Modifier) -> Unit,
    itemMenuContent: @Composable (item: YTItem, onDismiss: () -> Unit) -> Unit,
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current

    val browseResult by viewModel.result.collectAsState()
    val isOffline = LocalIsOffline.current
    val snackbarHostState = LocalSnackbarHostState.current

    LaunchedEffect(isOffline, browseResult) {
        if (isOffline && browseResult == null) {
            snackbarHostState?.currentSnackbarData?.dismiss()
            snackbarHostState?.showSnackbar("You need an internet connection")
        }
    }

    val allItems = browseResult?.items?.flatMap { it.items } ?: emptyList()
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    if (isOffline && browseResult == null) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp),
        ) {
            Icon(
                painter = appPainter(Res.drawable.offline),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = "No internet connection",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp),
        contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
        modifier = Modifier.hazeSource(state = hazeState),
    ) {
        if (browseResult == null) {
            items(8) {
                ShimmerHost {
                    GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                }
            }
        }

        items(
            items = allItems.distinctBy { it.id },
            key = { it.id }
        ) { item ->
            val isActive = when (item) {
                is SongItem -> activeMediaId == item.id
                is AlbumItem -> activeAlbumId == item.id
                else -> false
            }
            itemContent(
                item,
                isActive,
                isPlaying,
                Modifier
                    .combinedClickable(
                        onClick = {
                            when (item) {
                                is SongItem -> onSongClick(item)
                                is AlbumItem -> navigator.openAlbum(item.id)
                                is ArtistItem -> navigator.openArtist(item.id)
                                is PlaylistItem -> navigator.openOnlinePlaylist(item.id)
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                itemMenuContent(item, menuState::dismiss)
                            }
                        }
                    )
                    .animateItem()
            )
        }
    }
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    CenterAlignedTopAppBar(
        title = { pushkar.chorus.music.ui.component.AppTopBarTitle(browseResult?.title.orEmpty()) },
        navigationIcon = {
            TopBarBackButton(navigator = navigator)
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent,
        ),
    )
    }
}
