package pushkar.chorus.music.ui.screens.search
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_ALBUM
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_ARTIST
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_COMMUNITY_PLAYLIST
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_FEATURED_PLAYLIST
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_SONG
import com.music.innertube.YouTube.SearchFilter.Companion.FILTER_VIDEO
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalIsOffline
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.LocalSnackbarHostState
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.MiniPlayerBottomSpacing
import pushkar.chorus.music.constants.MiniPlayerHeight
import pushkar.chorus.music.constants.NavigationBarHeight
import pushkar.chorus.music.constants.PauseSearchHistoryKey
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.db.entities.toSearchHistory
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.queues.YouTubeQueue
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.ui.component.EmptyPlaceholder
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.NavigationTitle
import pushkar.chorus.music.ui.component.PillSegmentedControl
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.component.YouTubeListItem
import pushkar.chorus.music.ui.component.shimmer.ListItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.menu.YouTubeArtistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.OnlineSearchViewModel
import pushkar.chorus.music.viewmodels.HiltOnlineSearchViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder

@Composable
fun OnlineSearchResult(
    navController: NavController,
    viewModel: OnlineSearchViewModel = hiltViewModel<HiltOnlineSearchViewModel>(),
    pureBlack: Boolean = false
) {
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isOffline = LocalIsOffline.current
    val snackbarHostState = LocalSnackbarHostState.current
    val haptic = LocalHapticFeedback.current
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val coroutineScope = rememberCoroutineScope()
    val lazyListState = rememberLazyListState()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }

    var isSearchFocused by remember { mutableStateOf(false) }
    var showVoiceSearchSheet by rememberSaveable { mutableStateOf(false) }
    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            showVoiceSearchSheet = true
        }
    }

    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)

    BackHandler(enabled = isSearchFocused) {
        isSearchFocused = false
        focusManager.clearFocus()
    }

    val encodedQuery = navController.currentBackStackEntry?.arguments?.getString("query") ?: ""
    val decodedQuery = remember(encodedQuery) {
        try {
            URLDecoder.decode(encodedQuery, "UTF-8")
        } catch (e: Exception) {
            encodedQuery
        }
    }

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(decodedQuery, TextRange(decodedQuery.length)))
    }

    val onSearch: (String) -> Unit = remember {
        { searchQuery ->
            val trimmed = searchQuery.trim()
            if (trimmed.isNotEmpty()) {
                isSearchFocused = false
                focusManager.clearFocus()

                navController.navigate("search/${URLEncoder.encode(trimmed, "UTF-8")}") {
                    popUpTo("search/{query}") {
                        inclusive = true
                    }
                    launchSingleTop = true
                }

                if (!pauseSearchHistory) {
                    coroutineScope.launch(Dispatchers.IO) {
                        try {
                            database.query {
                                insert(SearchHistory(query = trimmed))
                            }
                        } catch (e: Exception) {
                            pushkar.chorus.music.utils.reportException(e)
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(decodedQuery) {
        query = TextFieldValue(decodedQuery, TextRange(decodedQuery.length))
    }

    val searchFilter by viewModel.filter.collectAsState()
    val searchSummary = viewModel.summaryPage
    val itemsPage by remember(searchFilter) {
        derivedStateOf {
            searchFilter?.value?.let {
                viewModel.viewStateMap[it]
            }
        }
    }

    LaunchedEffect(searchSummary, itemsPage) {
        val songIds = buildList {
            searchSummary?.summaries?.forEach { summary ->
                summary.items.filterIsInstance<SongItem>().take(4).forEach { add(it.id) }
            }
            itemsPage?.items?.filterIsInstance<SongItem>()?.take(4)?.forEach { add(it.id) }
        }.distinct()
        if (songIds.isNotEmpty()) {
            playerConnection.prewarmTracks(songIds)
        }
    }

    LaunchedEffect(lazyListState) {
        snapshotFlow {
            lazyListState.layoutInfo.visibleItemsInfo.any { it.key == "loading" }
        }.collect { shouldLoadMore ->
            if (!shouldLoadMore) return@collect
            viewModel.loadMore()
        }
    }

    val ytItemContent: @Composable LazyItemScope.(YTItem, Int, Int) -> Unit = { item: YTItem, index: Int, size: Int ->
        val longClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            menuState.show {
                when (item) {
                    is SongItem ->
                        YouTubeSongMenu(
                            song = item,
                            navController = navController,
                            onDismiss = menuState::dismiss,
                        )

                    is AlbumItem ->
                        OnlineAlbumMenu(
                            albumItem = item,
                            navController = navController,
                            onDismiss = menuState::dismiss,
                        )

                    is ArtistItem ->
                        YouTubeArtistMenu(
                            artist = item,
                            onDismiss = menuState::dismiss,
                        )

                    is PlaylistItem ->
                        YouTubePlaylistMenu(
                            playlist = item,
                            coroutineScope = coroutineScope,
                            onDismiss = menuState::dismiss,
                        )
                }
            }
        }
        YouTubeListItem(
            item = item,
            isActive =
            when (item) {
                is SongItem -> mediaMetadata?.id == item.id
                is AlbumItem -> mediaMetadata?.album?.id == item.id
                else -> false
            },
            isPlaying = isPlaying,
            shape = listItemShape(index, size),
            trailingContent = {
                IconButton(
                    onClick = longClick,
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                    )
                }
            },
            modifier =
            Modifier
                .combinedClickable(
                    onClick = {
                        if (!pauseSearchHistory) {
                            database.query {
                                insert(item.toSearchHistory())
                            }
                        }
                        when (item) {
                            is SongItem -> {
                                if (item.id == mediaMetadata?.id) {
                                    playerConnection.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        YouTubeQueue(
                                            WatchEndpoint(videoId = item.id),
                                            item.toMediaMetadata()
                                        )
                                    )
                                }
                            }

                            is AlbumItem -> navController.navigateToAlbum(
                                albumId = item.id,
                                title = item.title,
                                subtitle = item.artists?.joinToString(", ") { it.name },
                                thumbnailUrl = item.thumbnail,
                            )
                            is ArtistItem -> navController.navigateToArtist(
                                artistId = item.id,
                                title = item.title,
                                thumbnailUrl = item.thumbnail,
                            )
                            is PlaylistItem -> {
                                pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                                    id = item.id,
                                    title = item.title,
                                    subtitle = item.author?.name,
                                    thumbnailUrl = item.thumbnail,
                                )
                                navController.navigate("online_playlist/${item.id}")
                            }
                        }
                    },
                    onLongClick = longClick,
                ),
        )
    }

    val pageColor = if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
    val hazeState = remember { HazeState() }
    val density = LocalDensity.current
    val topBarInset = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    var headerHeightDp by remember { mutableStateOf(topBarInset + 116.dp) }

    val hasGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasGradientWash) Color.Transparent else pageColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
        ) {
            LazyColumn(
                state = lazyListState,
                contentPadding = PaddingValues(
                    top = headerHeightDp,
                    bottom = WindowInsets.systemBars.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding(),
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                if (searchFilter == null) {
                    searchSummary?.summaries?.forEach { summary ->
                        val validSummaryItems = summary.items.filter { it.id.isNotBlank() && it.title.isNotBlank() }
                        if (validSummaryItems.isNotEmpty()) {
                            item(key = "header_${summary.title}", contentType = "header") {
                                val isNothingRes = MaterialTheme.isNothingTheme
                                if (isNothingRes) {
                                    pushkar.chorus.music.ui.component.NothingSectionHeader(
                                        title = summary.title,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                    )
                                } else {
                                    NavigationTitle(summary.title)
                                }
                            }

                            itemsIndexed(
                                items = validSummaryItems,
                                key = { index, item -> "${summary.title}/${item.id}/$index" },
                                contentType = { _, item -> item::class },
                            ) { index, item ->
                                ytItemContent(item, index, validSummaryItems.size)
                            }
                        }
                    }

                    if (searchSummary?.summaries?.isEmpty() == true) {
                        item {
                            EmptyPlaceholder(
                                icon = R.drawable.search,
                                text = stringResource(R.string.no_results_found),
                            )
                        }
                    }
                } else {
                    val validFilteredItems = itemsPage?.items.orEmpty()
                        .filter { it.id.isNotBlank() && it.title.isNotBlank() }
                        .distinctBy { it.id }
                    itemsIndexed(
                        items = validFilteredItems,
                        key = { _, it -> "filtered_${it.id}" },
                        contentType = { _, item -> item::class },
                    ) { index, item ->
                        ytItemContent(item, index, validFilteredItems.size)
                    }

                    if (itemsPage?.continuation != null) {
                        item(key = "loading") {
                            ShimmerHost {
                                repeat(3) {
                                    ListItemPlaceHolder()
                                }
                            }
                        }
                    }

                    if (itemsPage?.items?.isEmpty() == true) {
                        item {
                            EmptyPlaceholder(
                                icon = R.drawable.search,
                                text = stringResource(R.string.no_results_found),
                            )
                        }
                    }
                }

                if (searchFilter == null && searchSummary == null || searchFilter != null && itemsPage == null) {
                    if (isOffline) {
                        item {
                            LaunchedEffect(Unit) {
                                snackbarHostState?.currentSnackbarData?.dismiss()
                                snackbarHostState?.showSnackbar("You need an internet connection to access the search.")
                            }
                            EmptyPlaceholder(
                                icon = R.drawable.offline,
                                text = "No internet connection",
                            )
                        }
                    } else {
                        item {
                            ShimmerHost {
                                repeat(8) {
                                    ListItemPlaceHolder()
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(MiniPlayerHeight + MiniPlayerBottomSpacing + NavigationBarHeight))
                }

            }
        }

        TopFadeBlur(
            hazeState = hazeState,
            pageColor = pageColor,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(headerHeightDp + 16.dp),
        )

        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .onSizeChanged { size ->
                    headerHeightDp = with(density) { size.height.toDp() }
                }
                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
        ) {
            val searchShape = RoundedCornerShape(24.dp)

            androidx.compose.material3.TextField(
                value = query,
                onValueChange = { newQuery ->
                    query = newQuery
                },
                placeholder = {
                    Text(
                        text = stringResource(R.string.search_yt_music),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                leadingIcon = {
                    IconButton(
                        onClick = {
                            if (isSearchFocused) {
                                isSearchFocused = false
                                focusManager.clearFocus()
                            } else {
                                navController.navigateUp()
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.arrow_back),
                            contentDescription = stringResource(R.string.dismiss),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                trailingIcon = {
                    if (query.text.isNotEmpty()) {
                        IconButton(
                            onClick = {
                                query = TextFieldValue("")
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.close),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                keyboardController?.hide()
                                focusManager.clearFocus()
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    showVoiceSearchSheet = true
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.mic),
                                contentDescription = stringResource(R.string.voice_search),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(
                    imeAction = ImeAction.Search
                ),
                keyboardActions = KeyboardActions(
                    onSearch = {
                        onSearch(query.text)
                    }
                ),
                singleLine = true,
                shape = searchShape,
                colors = androidx.compose.material3.TextFieldDefaults.colors(
                    focusedContainerColor = if (pureBlack) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    unfocusedContainerColor = if (pureBlack) {
                        MaterialTheme.colorScheme.surface
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .focusRequester(focusRequester)
                    .onFocusChanged { focusState ->
                        if (focusState.isFocused) {
                            isSearchFocused = true
                        }
                    }
            )

            val filterEntries = listOf(
                null to stringResource(R.string.filter_all),
                FILTER_SONG to stringResource(R.string.filter_songs),
                FILTER_VIDEO to stringResource(R.string.filter_videos),
                FILTER_ALBUM to stringResource(R.string.filter_albums),
                FILTER_ARTIST to stringResource(R.string.filter_artists),
                FILTER_COMMUNITY_PLAYLIST to stringResource(R.string.filter_community_playlists),
                FILTER_FEATURED_PLAYLIST to stringResource(R.string.filter_featured_playlists),
            )
            pushkar.chorus.music.ui.component.ChipsRow(
                chips = filterEntries,
                currentValue = searchFilter,
                onValueUpdate = { nextFilter ->
                    if (viewModel.filter.value != nextFilter) {
                        viewModel.filter.value = nextFilter
                    }
                    coroutineScope.launch {
                        lazyListState.animateScrollToItem(0)
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (showVoiceSearchSheet) {
            pushkar.chorus.music.ui.component.VoiceSearchSheet(
                onDismiss = { showVoiceSearchSheet = false },
                onResult = { spokenText ->
                    showVoiceSearchSheet = false
                    query = TextFieldValue(spokenText, TextRange(spokenText.length))
                    onSearch(spokenText)
                },
            )
        }
    }
}

