package pushkar.chorus.music.ui.screens.library
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import pushkar.chorus.music.utils.listItemShape

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.music.innertube.models.WatchEndpoint
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.blend.BlendApi
import pushkar.chorus.music.blend.BlendResult
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.component.ChorusBlendCard
import pushkar.chorus.music.ui.screens.BlendStoryViewer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AlbumViewTypeKey
import pushkar.chorus.music.constants.CONTENT_TYPE_HEADER
import pushkar.chorus.music.constants.CONTENT_TYPE_PLAYLIST
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.constants.LibraryViewType
import pushkar.chorus.music.constants.MixSortDescendingKey
import pushkar.chorus.music.constants.MixSortType
import pushkar.chorus.music.constants.MixSortTypeKey
import pushkar.chorus.music.constants.ShowCachedPlaylistKey
import pushkar.chorus.music.constants.ShowExportedPlaylistKey
import pushkar.chorus.music.constants.ShowDownloadedPlaylistKey
import pushkar.chorus.music.constants.ShowLikedPlaylistKey
import pushkar.chorus.music.constants.ShowTopPlaylistKey
import pushkar.chorus.music.constants.ShowUploadedPlaylistKey
import pushkar.chorus.music.constants.YtmSyncKey
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.extensions.reversed
import pushkar.chorus.music.ui.component.AlbumGridItem
import pushkar.chorus.music.ui.component.AlbumListItem
import pushkar.chorus.music.ui.component.ArtistGridItem
import pushkar.chorus.music.ui.component.ArtistListItem
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.PlaylistGridItem
import pushkar.chorus.music.ui.component.PlaylistListItem
import pushkar.chorus.music.ui.component.SortHeader
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.ArtistMenu
import pushkar.chorus.music.ui.menu.PlaylistMenu
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.LibraryMixViewModel
import pushkar.chorus.music.viewmodels.HiltLibraryMixViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.time.LocalDateTime
import java.util.Locale
import java.util.UUID
import pushkar.chorus.music.ui.component.LibraryQuickCardsGrid
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.IconButton

@Composable
fun LibraryMixScreen(
    navController: NavController,
    filterContent: @Composable () -> Unit,
    viewModel: LibraryMixViewModel = hiltViewModel<HiltLibraryMixViewModel>(),
) {
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    var viewType by rememberEnumPreference(AlbumViewTypeKey, LibraryViewType.GRID)
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        MixSortTypeKey,
        MixSortType.CREATE_DATE
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(MixSortDescendingKey, true)
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)

    val (ytmSync) = rememberPreference(YtmSyncKey, true)
    val (innerTubeCookie) = rememberPreference(pushkar.chorus.music.constants.InnerTubeCookieKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in com.music.innertube.utils.parseCookieString(innerTubeCookie)
    }

    val topSizeRaw by viewModel.topValue.collectAsState(initial = "50")
    val topSize = topSizeRaw.toIntOrNull() ?: 50
    val likedPlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = stringResource(R.string.liked)
            ),
            songCount = 0,
            songThumbnails = emptyList(),
        )

    val downloadPlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = stringResource(R.string.offline)
            ),
            songCount = 0,
            songThumbnails = emptyList(),
        )

    val topPlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = stringResource(R.string.my_top) + " $topSize"
            ),
            songCount = 0,
            songThumbnails = emptyList(),
        )

    val cachePlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = stringResource(R.string.cached_playlist)
            ),
            songCount = 0,
            songThumbnails = emptyList(),
        )

    val uploadedPlaylist =
        Playlist(
            playlist = PlaylistEntity(
                id = UUID.randomUUID().toString(),
                name = stringResource(R.string.uploaded_playlist)
            ),
            songCount = 0,
            songThumbnails = emptyList(),
        )

    val (showLiked) = rememberPreference(ShowLikedPlaylistKey, true)
    val (showDownloaded) = rememberPreference(ShowDownloadedPlaylistKey, true)
    val (showExported) = rememberPreference(ShowExportedPlaylistKey, true)
    val (showTop) = rememberPreference(ShowTopPlaylistKey, true)
    val (showCached) = rememberPreference(ShowCachedPlaylistKey, true)

    val albums = viewModel.albums.collectAsState()
    val artist = viewModel.artists.collectAsState()
    val playlist = viewModel.playlists.collectAsState()

    var allItems = albums.value + artist.value + playlist.value
    val collator = Collator.getInstance(Locale.getDefault())
    collator.strength = Collator.PRIMARY
    allItems =
        when (sortType) {
            MixSortType.CREATE_DATE ->
                allItems.sortedBy { item ->
                    when (item) {
                        is Album -> item.album.bookmarkedAt
                        is Artist -> item.artist.bookmarkedAt
                        is Playlist -> item.playlist.createdAt
                        else -> LocalDateTime.now()
                    }
                }

            MixSortType.NAME ->
                allItems.sortedWith(
                    compareBy(collator) { item ->
                        when (item) {
                            is Album -> item.album.title
                            is Artist -> item.artist.name
                            is Playlist -> item.playlist.name
                            else -> ""
                        }
                    },
                )

            MixSortType.LAST_UPDATED ->
                allItems.sortedBy { item ->
                    when (item) {
                        is Album -> item.album.lastUpdateTime
                        is Artist -> item.artist.lastUpdateTime
                        is Playlist -> item.playlist.lastUpdateTime
                        else -> LocalDateTime.now()
                    }
                }
        }.reversed(sortDescending)

    allItems = allItems.filter { it is Playlist && it.playlist.isPinned } + allItems.filterNot { it is Playlist && it.playlist.isPinned }

    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val database = LocalDatabase.current

    val blendVersion by BlendStore.version.collectAsState()
    var blendResult by remember(blendVersion) {
        mutableStateOf<BlendResult?>(
            BlendStore.loadCachedBlend(context)?.takeIf { it.members.size >= 2 }
        )
    }
    var showBlendStory by remember { mutableStateOf(false) }

    LaunchedEffect(blendVersion) {
        val snapshot = BlendApi.buildLocalSnapshot(context, database)
        val activeToken = BlendStore.getActiveToken(context)
        if (activeToken != null && snapshot.topTracks.isNotEmpty()) {
            BlendApi.syncBlend(context, activeToken, snapshot)
                .onSuccess { remote ->
                    val _ = runCatching { BlendApi.ensureLocalPlaylist(database, remote) }
                    blendResult = remote.takeIf { it.members.size >= 2 }
                }
        }
    }

    val playBlendAction: () -> Unit = {
        val firstTrack = blendResult?.tracks?.firstOrNull()?.track
        if (firstTrack != null) {
            playerConnection.playQueue(
                YouTubeQueue(endpoint = WatchEndpoint(videoId = firstTrack.id))
            )
        }
    }

    val blendCardContent: @Composable () -> Unit = {
        ChorusBlendCard(
            blend = blendResult,
            onPlayBlend = playBlendAction,
            onOpenStory = {
                val active = blendResult
                if (active == null || !active.isReady) {
                    navController.navigate("create_blend")
                } else {
                    coroutineScope.launch {
                        val plId = BlendApi.ensureLocalPlaylist(database, active)
                        navController.navigate("my_playlist/$plId")
                    }
                }
            },
            onCreateAndShare = { enteredName ->
                val snapshot = BlendApi.buildLocalSnapshot(context, database, enteredName)
                val existingToken = BlendStore.getActiveToken(context)
                val result = if (existingToken != null) {
                    BlendApi.syncBlend(context, existingToken, snapshot)
                        .recoverCatching { BlendApi.createBlend(context, snapshot).getOrThrow() }
                } else {
                    BlendApi.createBlend(context, snapshot)
                }
                result.getOrNull()?.let { remote ->
                    if (remote.isReady) {
                        val _ = runCatching { BlendApi.ensureLocalPlaylist(database, remote) }
                        blendResult = remote
                    }
                    remote.inviteLink
                }
            },
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }

    val lazyListState = rememberLazyListState()
    val lazyGridState = rememberLazyGridState()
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

    LaunchedEffect(Unit) {
         if (ytmSync) {
             withContext(Dispatchers.IO) {
                 val _ = viewModel.syncAllLibrary()
             }
         }
    }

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
                sortTypeText = { sortType ->
                    when (sortType) {
                        MixSortType.CREATE_DATE -> R.string.sort_by_create_date
                        MixSortType.LAST_UPDATED -> R.string.sort_by_last_updated
                        MixSortType.NAME -> R.string.sort_by_name
                    }
                },
            )

            Spacer(Modifier.weight(1f))

            Spacer(modifier = Modifier.width(16.dp))
        }
    }

    when (viewType) {
            LibraryViewType.LIST ->
                LazyColumn(
                    state = lazyListState,
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                ) {
                    item(
                        key = "filter",
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        filterContent()
                    }

                    item(
                        key = "header",
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        headerContent()
                    }

                    item(
                        key = "auto_playlists_grid",
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        LibraryQuickCardsGrid(
                            navController = navController,
                            showLiked = showLiked,
                            showDownloaded = showDownloaded,
                            showExported = showExported,
                            showCached = showCached,
                            showTop = showTop,
                            topSize = topSize,
                            includeLocalAndArtists = true,
                        )
                    }

                    item(
                        key = "playlists_header",
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        pushkar.chorus.music.ui.component.NavigationTitle(
                            title = androidx.compose.ui.res.stringResource(pushkar.chorus.music.R.string.playlists),
                        )
                    }

                    val uniqueItems = allItems.distinctBy { it.id }
                    items(
                        count = uniqueItems.size,
                        key = { uniqueItems[it].id },
                        contentType = { CONTENT_TYPE_PLAYLIST },
                    ) { index ->
                        val item = uniqueItems[index]
                        val itemShape = listItemShape(index, uniqueItems.size)
                        when (item) {
                            is Playlist -> {
                                PlaylistListItem(
                                    playlist = item,
                                    shape = itemShape,
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    PlaylistMenu(
                                                        playlist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null,
                                            )
                                        }
                                    },
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigate("my_playlist/${item.id}")
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    PlaylistMenu(
                                                        playlist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            is Artist -> {
                                ArtistListItem(
                                    artist = item,
                                    shape = itemShape,
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    ArtistMenu(
                                                        originalArtist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null,
                                            )
                                        }
                                    },
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigateToArtist(
                                                    artistId = item.id,
                                                    title = item.artist.name,
                                                    thumbnailUrl = item.artist.thumbnailUrl,
                                                )
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    ArtistMenu(
                                                        originalArtist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            is Album -> {
                                AlbumListItem(
                                    album = item,
                                    shape = itemShape,
                                    isActive = item.id == mediaMetadata?.album?.id,
                                    isPlaying = isPlaying,
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    AlbumMenu(
                                                        originalAlbum = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.more_vert),
                                                contentDescription = null,
                                            )
                                        }
                                    },
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigateToAlbum(
                                                    albumId = item.id,
                                                    title = item.album.title,
                                                    subtitle = item.artists.joinToString(", ") { it.name },
                                                    thumbnailUrl = item.album.thumbnailUrl,
                                                )
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    AlbumMenu(
                                                        originalAlbum = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            else -> {}
                    }
                }
            }

            LibraryViewType.GRID ->
                LazyVerticalGrid(
                    state = lazyGridState,
                    columns =
                    GridCells.Adaptive(
                        minSize = GridThumbnailHeight + if (gridItemSize == GridItemSize.BIG) 24.dp else (-24).dp,
                    ),
                    contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
                ) {
                    item(
                        key = "filter",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        filterContent()
                    }

                    item(
                        key = "header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        headerContent()
                    }

                    item(
                        key = "auto_playlists_grid",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        LibraryQuickCardsGrid(
                            navController = navController,
                            showLiked = showLiked,
                            showDownloaded = showDownloaded,
                            showExported = showExported,
                            showCached = showCached,
                            showTop = showTop,
                            topSize = topSize,
                            includeLocalAndArtists = true,
                        )
                    }

                    item(
                        key = "playlists_header",
                        span = { GridItemSpan(maxLineSpan) },
                        contentType = CONTENT_TYPE_HEADER,
                    ) {
                        pushkar.chorus.music.ui.component.NavigationTitle(
                            title = androidx.compose.ui.res.stringResource(pushkar.chorus.music.R.string.playlists),
                        )
                    }

                    items(
                        items = allItems.distinctBy { it.id },
                        key = { it.id },
                        contentType = { CONTENT_TYPE_PLAYLIST },
                    ) { item ->
                        when (item) {
                            is Playlist -> {
                                PlaylistGridItem(
                                    playlist = item,
                                    fillMaxWidth = true,
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigate("my_playlist/${item.id}")
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    PlaylistMenu(
                                                        playlist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            is Artist -> {
                                ArtistGridItem(
                                    artist = item,
                                    fillMaxWidth = true,
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigateToArtist(
                                                    artistId = item.id,
                                                    title = item.artist.name,
                                                    thumbnailUrl = item.artist.thumbnailUrl,
                                                )
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    ArtistMenu(
                                                        originalArtist = item,
                                                        coroutineScope = coroutineScope,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            is Album -> {
                                AlbumGridItem(
                                    album = item,
                                    isActive = item.id == mediaMetadata?.album?.id,
                                    isPlaying = isPlaying,
                                    coroutineScope = coroutineScope,
                                    fillMaxWidth = true,
                                    modifier =
                                    Modifier
                                        .fillMaxWidth()
                                        .combinedClickable(
                                            onClick = {
                                                navController.navigateToAlbum(
                                                    albumId = item.id,
                                                    title = item.album.title,
                                                    subtitle = item.artists.joinToString(", ") { it.name },
                                                    thumbnailUrl = item.album.thumbnailUrl,
                                                )
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    AlbumMenu(
                                                        originalAlbum = item,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }

                            else -> {}
                    }
                }
        }
    }

    val activeBlend = blendResult
    if (showBlendStory && activeBlend != null) {
        Dialog(
            onDismissRequest = { showBlendStory = false },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            BlendStoryViewer(
                blend = activeBlend,
                onPreviewTrack = { track ->
                    playerConnection.playQueue(
                        YouTubeQueue(endpoint = WatchEndpoint(videoId = track.id))
                    )
                },
                onPlayBlend = {
                    showBlendStory = false
                    playBlendAction()
                },
                onClose = { showBlendStory = false },
            )
        }
    }
}
