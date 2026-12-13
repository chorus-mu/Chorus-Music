package pushkar.chorus.music.ui.screens

import androidx.compose.runtime.remember
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.unit.dp
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.YTItem
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.navigation.AppNavigator
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.viewmodels.BrowseViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    navigator: AppNavigator,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: BrowseViewModel,
    gridItemSize: GridItemSize = GridItemSize.BIG,
    isPlaying: Boolean = false,
    itemContent: @Composable (item: YTItem, isPlaying: Boolean, modifier: Modifier) -> Unit,
    itemMenuContent: @Composable (item: YTItem, onDismiss: () -> Unit) -> Unit,
) {
     val menuState = LocalMenuState.current

     val title by viewModel.title.collectAsState()
     val items by viewModel.items.collectAsState()

     val hazeState = remember { dev.chrisbanes.haze.HazeState() }

     Box(modifier = Modifier.fillMaxSize()) {
         LazyVerticalGrid(
             columns = GridCells.Adaptive(minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp),
             contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
             modifier = Modifier.hazeSource(state = hazeState),
         ) {
             items?.let { items ->
                 items(
                     items = items.distinctBy { it.id },
                     key = { it.id }
                 ) { item ->
                     itemContent(
                         item,
                         isPlaying,
                         Modifier
                             .combinedClickable(
                                 onClick = {
                                     when (item) {
                                         is AlbumItem -> navigator.openAlbum(item.id)
                                         is PlaylistItem -> navigator.openOnlinePlaylist(item.id)
                                         is ArtistItem -> navigator.openArtist(item.id)
                                         else -> {}
                                     }
                                 },
                                 onLongClick = {
                                     menuState.show {
                                         itemMenuContent(item, menuState::dismiss)
                                     }
                                 }
                             )
                     )
                 }

                 if (items.isEmpty()) {
                     items(8) {
                         ShimmerHost {
                             GridItemPlaceHolder(fillMaxWidth = true, gridItemSize = gridItemSize)
                         }
                     }
                 }
             }
         }

         pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

         CenterAlignedTopAppBar(
             title = { pushkar.chorus.music.ui.component.AppTopBarTitle(title ?: "") },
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
