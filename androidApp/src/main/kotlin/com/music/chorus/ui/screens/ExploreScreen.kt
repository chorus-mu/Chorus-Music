@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.screens
import pushkar.chorus.music.ui.utils.navigateToAlbum

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.theme.isNothingTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.BrowseEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.LocalIsOffline
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.LocalSnackbarHostState
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.NavigationTitle
import pushkar.chorus.music.ui.component.PillSegmentedControl
import pushkar.chorus.music.ui.component.YouTubeGridItem
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.screens.search.suggestions.SuggestionsTabContent
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.viewmodels.ExploreViewModel
import pushkar.chorus.music.viewmodels.HiltExploreViewModel
import pushkar.chorus.music.viewmodels.MoodAndGenresViewModel
import pushkar.chorus.music.viewmodels.HiltMoodAndGenresViewModel
import java.util.concurrent.ConcurrentHashMap

private val moodThumbnailCache = ConcurrentHashMap<String, String>()

private suspend fun fetchMoodThumbnail(endpoint: BrowseEndpoint): String? {
    val key = "${endpoint.browseId}:${endpoint.params.orEmpty()}"
    moodThumbnailCache[key]?.let { return it }
    pushkar.chorus.music.ui.utils.PageCache.getCachedBrowse(endpoint.browseId, endpoint.params)
        ?.items
        ?.asSequence()
        ?.flatMap { it.items.asSequence() }
        ?.mapNotNull { it.thumbnail }
        ?.firstOrNull()
        ?.let { cachedThumb ->
            moodThumbnailCache[key] = cachedThumb
            return cachedThumb
        }
    return withContext(Dispatchers.IO) {
        val result = YouTube.browse(endpoint.browseId, endpoint.params).getOrNull() ?: return@withContext null
        pushkar.chorus.music.ui.utils.PageCache.putCachedBrowse(endpoint.browseId, endpoint.params, result)
        result.items
            .asSequence()
            .flatMap { it.items.asSequence() }
            .mapNotNull { it.thumbnail }
            .firstOrNull()
            ?.also { moodThumbnailCache[key] = it }
    }
}

@Composable
private fun MoodThumbnail(endpoint: BrowseEndpoint, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val key = remember(endpoint) { "${endpoint.browseId}:${endpoint.params.orEmpty()}" }
    var url by remember(key) { mutableStateOf(moodThumbnailCache[key]) }
    LaunchedEffect(key) {
        if (url == null) {
            url = fetchMoodThumbnail(endpoint)
        }
    }
    if (url != null) {
        val request = remember(url, context) {
            coil3.request.ImageRequest.Builder(context)
                .data(url)
                .size(160, 160)
                .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                .build()
        }
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier)
    }
}

@Composable
fun ExploreScreen(
    navController: NavController,
) {
    val windowInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    val topPadding = windowInsets.calculateTopPadding()
    val bottomPadding = windowInsets.calculateBottomPadding()

    var selectedTabIndex by rememberSaveable { mutableIntStateOf(0) }
    val safeTabIndex = selectedTabIndex.coerceIn(0, 2)

    val exploreListState = rememberLazyListState()
    val albumsGridState = rememberLazyGridState()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop by backStackEntry?.savedStateHandle
        ?.getStateFlow("scrollToTop", false)?.collectAsState() ?: remember { mutableStateOf(false) }

    LaunchedEffect(scrollToTop) {
        if (scrollToTop) {
            when (safeTabIndex) {
                0 -> exploreListState.animateScrollToItem(0)
                2 -> albumsGridState.animateScrollToItem(0)
            }
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        val tabPadding = PaddingValues(top = topPadding + 52.dp, bottom = bottomPadding)
        Box(modifier = Modifier.fillMaxSize()) {
            when (safeTabIndex) {
                0 -> ExploreTabContent(
                    navController = navController,
                    listState = exploreListState,
                    contentPadding = tabPadding
                )
                1 -> SuggestionsTabContent(
                    navController = navController,
                    contentPadding = tabPadding
                )
                2 -> AlbumsTabContent(
                    navController = navController,
                    gridState = albumsGridState,
                    contentPadding = tabPadding
                )
            }
        }

        PillSegmentedControl(
            options = listOf(
                stringResource(R.string.tab_explore),
                "Chorus Chart",
                stringResource(R.string.tab_album),
            ),
            selectedIndex = safeTabIndex,
            onSelect = { selectedTabIndex = it },
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = topPadding)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoodsOnlyScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val listState = rememberLazyListState()
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val windowInsets = LocalPlayerAwareWindowInsets.current.asPaddingValues()

    Box(modifier = Modifier.fillMaxSize()) {
        ExploreTabContent(
            navController = navController,
            listState = listState,
            contentPadding = windowInsets,
            modifier = Modifier.hazeSource(state = hazeState),
        )

        TopBarHazeOverlay(hazeState = hazeState)

        CenterAlignedTopAppBar(
            title = {
                AppTopBarTitle(text = stringResource(R.string.mood_and_genres))
            },
            navigationIcon = {
                TopBarBackButton(onClick = { navController.navigateUp() })
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            scrollBehavior = scrollBehavior,
        )
    }
}

@Composable
internal fun ExploreTabContent(
    navController: NavController,
    listState: LazyListState,
    viewModel: MoodAndGenresViewModel = hiltViewModel<HiltMoodAndGenresViewModel>(),
    contentPadding: PaddingValues = PaddingValues(0.dp),
    modifier: Modifier = Modifier,
) {
    val moodAndGenresList by viewModel.moodAndGenres.collectAsState()

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = contentPadding
    ) {
        moodAndGenresList?.forEach { section ->
            item {
                NavigationTitle(title = section.title)
            }

            val rows = section.items.chunked(2)
            items(rows) { row ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    row.forEach { item ->
                        val isNothing = MaterialTheme.isNothingTheme
                        val cardShape = RoundedCornerShape(16.dp)
                        val cardBorder = if (isNothing) {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                        }

                        Surface(
                            shape = cardShape,
                            color = Color.Transparent,
                            border = cardBorder,
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(1.55f)
                                .clip(cardShape)
                                .clickable {
                                    navController.navigate(
                                        "youtube_browse/${item.endpoint.browseId}?params=${item.endpoint.params}"
                                    )
                                }
                        ) {
                            val moodScheme = MaterialTheme.colorScheme
                            val moodHash = kotlin.math.abs(item.title.hashCode())
                            val moodAccent = when (moodHash % 3) {
                                0 -> moodScheme.primary
                                1 -> moodScheme.secondary
                                else -> moodScheme.tertiary
                            }
                            val moodSecondary = when ((moodHash + 1) % 3) {
                                0 -> moodScheme.primary
                                1 -> moodScheme.secondary
                                else -> moodScheme.tertiary
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        if (isNothing) {
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    MaterialTheme.colorScheme.surfaceContainerLow,
                                                    MaterialTheme.colorScheme.surfaceContainer,
                                                )
                                            )
                                        } else {
                                            Brush.linearGradient(
                                                colors = listOf(
                                                    androidx.compose.ui.graphics.lerp(moodScheme.surfaceContainerHigh, moodAccent, 0.44f),
                                                    androidx.compose.ui.graphics.lerp(moodScheme.surfaceContainerLow, moodSecondary, 0.26f),
                                                )
                                            )
                                        }
                                    )
                            ) {
                                if (!isNothing) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(
                                                Brush.radialGradient(
                                                    colors = listOf(
                                                        moodAccent.copy(alpha = 0.24f),
                                                        Color.Transparent,
                                                    )
                                                )
                                            )
                                    )
                                }
                                if (isNothing) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(14.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(14.dp)
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(moodAccent.copy(alpha = 0.88f))
                                    )
                                }
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(start = 16.dp, top = 16.dp, end = 52.dp)
                                        .align(Alignment.TopStart)
                                )
                                MoodThumbnail(
                                    endpoint = item.endpoint,
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .offset(x = 10.dp, y = 10.dp)
                                        .size(68.dp)
                                        .graphicsLayer { rotationZ = 10f }
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(
                                            if (isNothing) Color.Black.copy(alpha = 0.18f)
                                            else MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
                                        )
                                )
                            }
                        }
                    }

                    repeat(2 - row.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        if (moodAndGenresList == null) {
            item {
                pushkar.chorus.music.ui.component.shimmer.ShimmerHost(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    repeat(2) {
                        pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                            height = 24.dp,
                            modifier = Modifier
                                .padding(horizontal = 12.dp, vertical = 12.dp)
                                .width(160.dp)
                        )
                        repeat(3) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                repeat(2) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .aspectRatio(1.55f)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.onSurface)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }
}

@Composable
private fun AlbumsTabContent(
    navController: NavController,
    gridState: LazyGridState,
    viewModel: ExploreViewModel = hiltViewModel<HiltExploreViewModel>(),
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current
    val mediaMetadata by (playerConnection?.mediaMetadata?.collectAsState() ?: remember { mutableStateOf(null) })
    val isPlaying by (playerConnection?.isEffectivelyPlaying?.collectAsState() ?: remember { mutableStateOf(false) })
    val coroutineScope = rememberCoroutineScope()

    val explorePage by viewModel.explorePage.collectAsState()
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val pullRefreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
    pushkar.chorus.music.BindTopRefreshOverlay(pullRefreshState = pullRefreshState, isRefreshing = isRefreshing)
    val newReleaseAlbums = explorePage?.newReleaseAlbums
    val isOffline = LocalIsOffline.current
    val snackbarHostState = LocalSnackbarHostState.current

    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)

    LaunchedEffect(isOffline, newReleaseAlbums) {
        if (isOffline && newReleaseAlbums == null) {
            snackbarHostState?.currentSnackbarData?.dismiss()
            snackbarHostState?.showSnackbar("You need an internet connection")
        }
    }

    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        state = pullRefreshState,
        isRefreshing = isRefreshing,
        onRefresh = viewModel::refresh,
        indicator = {},
        modifier = Modifier.fillMaxSize(),
    ) {
    if (newReleaseAlbums == null) {
        if (isOffline) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "No internet connection",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            pushkar.chorus.music.ui.component.shimmer.ShimmerHost(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = contentPadding.calculateTopPadding())
                    .padding(horizontal = 12.dp, vertical = 12.dp)
            ) {
                repeat(3) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        repeat(2) {
                            Column(modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(MaterialTheme.colorScheme.onSurface)
                                )
                                Spacer(Modifier.height(6.dp))
                                pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                                    height = 14.dp,
                                    modifier = Modifier.fillMaxWidth(0.75f)
                                )
                                Spacer(Modifier.height(4.dp))
                                pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                                    height = 12.dp,
                                    modifier = Modifier.fillMaxWidth(0.50f)
                                )
                            }
                        }
                    }
                }
            }
        }
    } else {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp),
            contentPadding = PaddingValues(
                start = 12.dp,
                top = 12.dp + contentPadding.calculateTopPadding(),
                end = 12.dp,
                bottom = 12.dp + contentPadding.calculateBottomPadding()
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            items(
                items = newReleaseAlbums.distinctBy { it.id },
                key = { it.id }
            ) { album ->
                YouTubeGridItem(
                    item = album,
                    isActive = mediaMetadata?.album?.id == album.id,
                    isPlaying = isPlaying,
                    coroutineScope = coroutineScope,
                    fillMaxWidth = true,
                    modifier = Modifier
                        .combinedClickable(
                            onClick = {
                                navController.navigateToAlbum(album)
                            },
                            onLongClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                menuState.show {
                                    OnlineAlbumMenu(
                                        albumItem = album,
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                        )
                )
            }
        }
    }
    }
}
