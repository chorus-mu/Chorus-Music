@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.screens.library

import pushkar.chorus.music.utils.listItemShape

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.ui.text.font.FontWeight
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarIconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.ArtistSortDescendingKey
import pushkar.chorus.music.constants.ArtistSortType
import pushkar.chorus.music.constants.ArtistSortTypeKey
import pushkar.chorus.music.constants.ArtistViewTypeKey
import pushkar.chorus.music.constants.CONTENT_TYPE_ARTIST
import pushkar.chorus.music.constants.CONTENT_TYPE_HEADER
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.constants.LibraryViewType
import pushkar.chorus.music.ui.component.EmptyPlaceholder
import pushkar.chorus.music.ui.component.LibraryArtistGridItem
import pushkar.chorus.music.ui.component.LibraryArtistListItem
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.SortHeader
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.LibraryArtistsViewModel
import pushkar.chorus.music.viewmodels.HiltLibraryArtistsViewModel

@Composable
fun FollowedArtistsScreen(
    navController: NavController,
    viewModel: LibraryArtistsViewModel = hiltViewModel<HiltLibraryArtistsViewModel>(),
) {
    val menuState = LocalMenuState.current
    val coroutineScope = rememberCoroutineScope()
    var viewType by rememberEnumPreference(ArtistViewTypeKey, LibraryViewType.GRID)

    val (sortType, onSortTypeChange) = rememberEnumPreference(
        ArtistSortTypeKey,
        ArtistSortType.CREATE_DATE
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(ArtistSortDescendingKey, true)
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val allArtists by viewModel.allArtists.collectAsState()
    val followedArtists = remember(allArtists, searchQuery) {
        allArtists
            .filter { it.artist.bookmarkedAt != null }
            .filter { it.artist.name.contains(searchQuery, ignoreCase = true) }
    }

    val lazyListState = rememberLazyListState()
    val lazyGridState = rememberLazyGridState()
    val showCollapsedTitle by remember(viewType) {
        derivedStateOf {
            when (viewType) {
                LibraryViewType.LIST -> lazyListState.firstVisibleItemIndex > 0
                LibraryViewType.GRID -> lazyGridState.firstVisibleItemIndex > 0
            }
        }
    }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            when (viewType) {
                LibraryViewType.LIST -> lazyListState.animateScrollToItem(0)
                LibraryViewType.GRID -> lazyGridState.animateScrollToItem(0)
            }
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val isScrolled by remember(viewType) {
        derivedStateOf {
            when (viewType) {
                LibraryViewType.LIST -> lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0
                LibraryViewType.GRID -> lazyGridState.firstVisibleItemIndex > 0 || lazyGridState.firstVisibleItemScrollOffset > 0
            }
        }
    }
    val topBlurAlpha by animateFloatAsState(
        targetValue = if (isScrolled || isSearching) 1f else 0f,
        animationSpec = tween(durationMillis = 220),
        label = "followedArtistsTopBlurAlpha",
    )

    Box(modifier = Modifier.fillMaxSize()) {
        val headerContent = @Composable {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 16.dp),
            ) {
                SortHeader(
                    sortType = sortType,
                    sortDescending = sortDescending,
                    onSortTypeChange = onSortTypeChange,
                    onSortDescendingChange = onSortDescendingChange,
                    sortTypeText = { type ->
                        when (type) {
                            ArtistSortType.CREATE_DATE -> R.string.sort_by_create_date
                            ArtistSortType.NAME -> R.string.sort_by_name
                            ArtistSortType.SONG_COUNT -> R.string.sort_by_song_count
                            ArtistSortType.PLAY_TIME -> R.string.sort_by_play_time
                        }
                    },
                )

                Spacer(Modifier.weight(1f))

                Text(
                    text = pluralStringResource(
                        R.plurals.n_artist,
                        followedArtists.size,
                        followedArtists.size
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )

                FlowRow(
                    modifier = Modifier.padding(start = 12.dp, end = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    LibraryViewType.entries.forEachIndexed { index, type ->
                        ToggleButton(
                            checked = viewType == type,
                            onCheckedChange = { viewType = type },
                            shapes = when (index) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                LibraryViewType.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            modifier = Modifier.semantics { role = Role.RadioButton },
                        ) {
                            Icon(
                                painter = painterResource(
                                    when (type) {
                                        LibraryViewType.LIST -> R.drawable.list
                                        LibraryViewType.GRID -> R.drawable.grid_view
                                    }
                                ),
                                contentDescription = null,
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier.fillMaxSize(),
        ) {
            when (viewType) {
                LibraryViewType.LIST ->
                    LazyColumn(
                        state = lazyListState,
                        userScrollEnabled = followedArtists.isNotEmpty(),
                        contentPadding = LocalPlayerAwareWindowInsets.current
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                            .asPaddingValues(),
                        modifier = Modifier.hazeSource(state = hazeState),
                    ) {
                        item(
                            key = "hero_banner",
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            FollowedArtistsHeroBanner()
                        }

                        item(
                            key = "header",
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            headerContent()
                        }

                        if (followedArtists.isEmpty()) {
                            item(key = "empty_placeholder") {
                                EmptyPlaceholder(
                                    icon = R.drawable.artist,
                                    text = "No followed artists found",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        val uniqueFollowed = followedArtists.distinctBy { it.id }
                        items(
                            count = uniqueFollowed.size,
                            key = { uniqueFollowed[it].id },
                            contentType = { CONTENT_TYPE_ARTIST },
                        ) { index ->
                            val artist = uniqueFollowed[index]
                            LibraryArtistListItem(
                                navController = navController,
                                menuState = menuState,
                                coroutineScope = coroutineScope,
                                modifier = Modifier.animateItem(),
                                artist = artist,
                                shape = listItemShape(index, uniqueFollowed.size),
                            )
                        }
                    }

                LibraryViewType.GRID ->
                    LazyVerticalGrid(
                        state = lazyGridState,
                        userScrollEnabled = followedArtists.isNotEmpty(),
                        columns = GridCells.Adaptive(
                            minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp,
                        ),
                        contentPadding = LocalPlayerAwareWindowInsets.current
                            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                            .asPaddingValues(),
                        modifier = Modifier.hazeSource(state = hazeState),
                    ) {
                        item(
                            key = "hero_banner",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            FollowedArtistsHeroBanner()
                        }

                        item(
                            key = "header",
                            span = { GridItemSpan(maxLineSpan) },
                            contentType = CONTENT_TYPE_HEADER,
                        ) {
                            headerContent()
                        }

                        if (followedArtists.isEmpty()) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                EmptyPlaceholder(
                                    icon = R.drawable.artist,
                                    text = "No followed artists found",
                                    modifier = Modifier.animateItem()
                                )
                            }
                        }

                        items(
                            items = followedArtists.distinctBy { it.id },
                            key = { it.id },
                            contentType = { CONTENT_TYPE_ARTIST },
                        ) { artist ->
                            LibraryArtistGridItem(
                                navController = navController,
                                menuState = menuState,
                                coroutineScope = coroutineScope,
                                modifier = Modifier.animateItem(),
                                artist = artist
                            )
                        }
                    }
            }
        }

        if (topBlurAlpha > 0.01f) {
            pushkar.chorus.music.ui.component.TopFadeBlur(
                hazeState = hazeState,
                pageColor = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop + AppBarHeight + 16.dp)
                    .graphicsLayer { alpha = topBlurAlpha },
            )
        }

        CenterAlignedTopAppBar(
            title = {
                if (isSearching) {
                    TextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search followed artists...",
                                style = MaterialTheme.typography.titleLarge
                            )
                        },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester)
                    )
                    LaunchedEffect(Unit) {
                        focusRequester.requestFocus()
                    }
                } else {
                    AnimatedVisibility(
                        visible = showCollapsedTitle,
                        enter = fadeIn(spring(stiffness = Spring.StiffnessMediumLow)),
                        exit = fadeOut(spring(stiffness = Spring.StiffnessMediumLow)),
                    ) {
                        pushkar.chorus.music.ui.component.AppTopBarTitle("Followed Artists")
                    }
                }
            },
            navigationIcon = {
                TopBarBackButton(
                    onClick = {
                        if (isSearching) {
                            isSearching = false
                            searchQuery = ""
                            focusManager.clearFocus()
                        } else {
                            navController.navigateUp()
                        }
                    },
                )
            },
            actions = {
                if (isSearching) {
                    if (searchQuery.isNotEmpty()) {
                        TopBarIconButton(
                            onClick = { searchQuery = "" },
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear",
                        )
                    }
                } else {
                    TopBarIconButton(
                        onClick = { isSearching = true },
                        imageVector = Icons.Rounded.Search,
                        contentDescription = "Search",
                    )
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }
}

@Composable
private fun FollowedArtistsHeroBanner(
    modifier: Modifier = Modifier,
) {
    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        pushkar.chorus.music.ui.component.LibraryCardBlurBackground(
            style = pushkar.chorus.music.ui.component.LibraryCardStyle.FOLLOWED_ARTISTS,
            modifier = Modifier.matchParentSize(),
        )
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        ) {
            Spacer(Modifier.height(systemBarsTopPadding + 64.dp + 8.dp))
            pushkar.chorus.music.ui.component.LibraryPlaylistHeroCard(
                style = pushkar.chorus.music.ui.component.LibraryCardStyle.FOLLOWED_ARTISTS,
                icon = R.drawable.subscribed,
                modifier = Modifier.size(
                    if (LocalConfiguration.current.screenWidthDp > 600) 240.dp else 200.dp
                ),
            )
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Followed Artists",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 32.dp),
            )
        }
    }
}
