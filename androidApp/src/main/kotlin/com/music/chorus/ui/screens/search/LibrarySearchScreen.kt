package pushkar.chorus.music.ui.screens.search
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import kotlinx.coroutines.flow.drop
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.CONTENT_TYPE_HEADER
import pushkar.chorus.music.constants.CONTENT_TYPE_LIST
import pushkar.chorus.music.constants.ListItemHeight
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.ui.component.AlbumListItem
import pushkar.chorus.music.ui.component.ArtistListItem
import pushkar.chorus.music.ui.component.ChipsRow
import pushkar.chorus.music.ui.component.EmptyPlaceholder
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.PlaylistListItem
import pushkar.chorus.music.ui.component.SongListItem
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.ArtistMenu
import pushkar.chorus.music.ui.menu.PlaylistMenu
import pushkar.chorus.music.ui.menu.SongMenu
import pushkar.chorus.music.ui.component.NothingDottedDivider
import pushkar.chorus.music.ui.component.NothingSectionHeader
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.viewmodels.LibrarySearchFilter
import pushkar.chorus.music.viewmodels.LibrarySearchViewModel
import pushkar.chorus.music.viewmodels.HiltLibrarySearchViewModel

private sealed interface LibraryChipOption {
    data class Filter(val filter: LibrarySearchFilter) : LibraryChipOption
    data class PlaylistChip(val playlistId: String) : LibraryChipOption
}

@Composable
fun LibrarySearchScreen(
    query: String,
    navController: NavController,
    onDismiss: () -> Unit,
    isFromCache: Boolean = false,
    pureBlack: Boolean,
    topPadding: Dp = 0.dp,
    viewModel: LibrarySearchViewModel = hiltViewModel<HiltLibrarySearchViewModel>(),
) {
    val context = LocalContext.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val menuState = LocalMenuState.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val searchFilter by viewModel.filter.collectAsState()
    val selectedPlaylistId by viewModel.selectedPlaylistId.collectAsState()
    val result by viewModel.result.collectAsState()

    val lazyListState = rememberLazyListState()

    LaunchedEffect(lazyListState, keyboardController) {
        snapshotFlow {
            lazyListState.firstVisibleItemIndex > 0 ||
                lazyListState.firstVisibleItemScrollOffset > 0
        }
            .drop(1)
            .collect { hasScrolled ->
                if (hasScrolled) keyboardController?.hide()
            }
    }

    LaunchedEffect(query) {
        viewModel.query.value = query
    }

    val configuration = LocalWindowInfo.current
    val isLandscape = configuration.containerSize.width > configuration.containerSize.height

    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()

    val allLabel = stringResource(R.string.filter_all)
    val songsLabel = stringResource(R.string.filter_songs)
    val albumsLabel = stringResource(R.string.filter_albums)
    val artistsLabel = stringResource(R.string.filter_artists)
    val myPlaylistLabel = stringResource(R.string.filter_my_playlist)

    val chipItems = remember(
        allLabel,
        songsLabel,
        albumsLabel,
        artistsLabel,
        myPlaylistLabel,
        result.filteredPlaylistChips,
    ) {
        buildList<Pair<LibraryChipOption, String>> {
            add(LibraryChipOption.Filter(LibrarySearchFilter.ALL) to allLabel)
            add(LibraryChipOption.Filter(LibrarySearchFilter.SONG) to songsLabel)
            add(LibraryChipOption.Filter(LibrarySearchFilter.ALBUM) to albumsLabel)
            add(LibraryChipOption.Filter(LibrarySearchFilter.ARTIST) to artistsLabel)
            add(LibraryChipOption.Filter(LibrarySearchFilter.MY_PLAYLIST) to myPlaylistLabel)
            result.filteredPlaylistChips.forEach { playlist ->
                add(LibraryChipOption.PlaylistChip(playlist.id) to playlist.playlist.name)
            }
        }
    }

    val currentChipValue: LibraryChipOption = remember(searchFilter, selectedPlaylistId) {
        selectedPlaylistId?.let { LibraryChipOption.PlaylistChip(it) }
            ?: LibraryChipOption.Filter(searchFilter)
    }

    val hasGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val searchBgColor = if (hasGradientWash) Color.Transparent else if (pureBlack) Color.Black else MaterialTheme.colorScheme.background
    LazyColumn(
        state = lazyListState,
        contentPadding = PaddingValues(
            top = topPadding,
            bottom = bottomInset,
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(searchBgColor)
            .let { base ->
                if (isLandscape) {
                    base.windowInsetsPadding(
                        WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                    )
                } else {
                    base
                }
            }
    ) {
        stickyHeader(key = "chips_header", contentType = "chips") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(searchBgColor)
            ) {
                ChipsRow(
                    chips = chipItems,
                    currentValue = currentChipValue,
                    onValueUpdate = { option ->
                        when (option) {
                            is LibraryChipOption.Filter -> {
                                viewModel.selectedPlaylistId.value = null
                                viewModel.filter.value = option.filter
                            }

                            is LibraryChipOption.PlaylistChip -> {
                                if (selectedPlaylistId == option.playlistId) {
                                    viewModel.selectedPlaylistId.value = null
                                } else {
                                    viewModel.selectedPlaylistId.value = option.playlistId
                                }
                            }
                        }
                    },
                )
            }
        }

        val showSectionedSongs = selectedPlaylistId != null || searchFilter == LibrarySearchFilter.SONG
        if (showSectionedSongs) {
            result.songSections.forEach { section ->
                item(
                    key = "section_header_${section.key}",
                    contentType = CONTENT_TYPE_HEADER,
                ) {
                    if (MaterialTheme.isNothingTheme) {
                        NothingSectionHeader(
                            title = section.title,
                            subtitle = pluralStringResource(
                                R.plurals.n_song,
                                section.songs.size,
                                section.songs.size,
                            ),
                            showDivider = true,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    } else {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ListItemHeight)
                                .padding(start = 16.dp, end = 18.dp),
                        ) {
                            Text(
                                text = section.title,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = pluralStringResource(
                                    R.plurals.n_song,
                                    section.songs.size,
                                    section.songs.size,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = section.songs,
                    key = { _, song -> "${section.key}_${song.id}" },
                    contentType = { _, _ -> CONTENT_TYPE_LIST },
                ) { index, song ->
                    SongListItem(
                        song = song,
                        showInLibraryIcon = !song.song.isLocal,
                        isActive = song.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        shape = listItemShape(index, section.songs.size),
                        trailingContent = {
                            IconButton(
                                onClick = {
                                    menuState.show {
                                        SongMenu(
                                            originalSong = song,
                                            navController = navController,
                                            onDismiss = {
                                                onDismiss()
                                                menuState.dismiss()
                                            },
                                            isFromCache = isFromCache,
                                        )
                                    }
                                }
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.more_vert),
                                    contentDescription = null,
                                )
                            }
                        },
                        modifier = Modifier.combinedClickable(
                            onClick = {
                                if (song.id == mediaMetadata?.id) {
                                    playerConnection.togglePlayPause()
                                } else {
                                    val queueSongs = section.songs.map { it.toMediaItem() }
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = section.title.ifBlank {
                                                context.getString(R.string.queue_searched_songs)
                                            },
                                            items = queueSongs,
                                            startIndex = queueSongs.indexOfFirst { it.mediaId == song.id }.coerceAtLeast(0),
                                        )
                                    )
                                }
                            },
                            onLongClick = {
                                menuState.show {
                                    SongMenu(
                                        originalSong = song,
                                        navController = navController,
                                        onDismiss = {
                                            onDismiss()
                                            menuState.dismiss()
                                        },
                                        isFromCache = isFromCache,
                                    )
                                }
                            },
                        ),
                    )
                }
            }
        } else {
            result.map.forEach { (filter, items) ->
                val distinctItems = items.distinctBy { it.id }
                if (result.filter == LibrarySearchFilter.ALL) {
                    item(key = "header_$filter", contentType = CONTENT_TYPE_HEADER) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(ListItemHeight)
                                .clickable { viewModel.filter.value = filter }
                                .padding(start = 12.dp, end = 18.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    when (filter) {
                                        LibrarySearchFilter.SONG -> R.string.filter_songs
                                        LibrarySearchFilter.ALBUM -> R.string.filter_albums
                                        LibrarySearchFilter.ARTIST -> R.string.filter_artists
                                        LibrarySearchFilter.MY_PLAYLIST -> R.string.filter_my_playlist
                                        LibrarySearchFilter.ALL -> error("")
                                    }
                                ),
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f),
                            )

                            Icon(
                                painter = painterResource(R.drawable.navigate_next),
                                contentDescription = null,
                            )
                        }
                    }
                }

                itemsIndexed(
                    items = distinctItems,
                    key = { _, item -> "${filter.name}_${item.id}" },
                    contentType = { _, item -> item::class },
                ) { index, item ->
                    val itemShape = listItemShape(index, distinctItems.size)
                    when (item) {
                        is Song -> SongListItem(
                            song = item,
                            showInLibraryIcon = true,
                            isActive = item.id == mediaMetadata?.id,
                            isPlaying = isPlaying,
                            shape = itemShape,
                            trailingContent = {
                                IconButton(
                                    onClick = {
                                        menuState.show {
                                            SongMenu(
                                                originalSong = item,
                                                navController = navController,
                                                onDismiss = {
                                                    onDismiss()
                                                    menuState.dismiss()
                                                },
                                                isFromCache = isFromCache,
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.more_vert),
                                        contentDescription = null,
                                    )
                                }
                            },
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    if (item.id == mediaMetadata?.id) {
                                        playerConnection.togglePlayPause()
                                    } else {
                                        val songs = result.map
                                            .getOrDefault(LibrarySearchFilter.SONG, emptyList())
                                            .filterIsInstance<Song>()
                                            .distinctBy { it.id }
                                            .map { it.toMediaItem() }
                                        playerConnection.playQueue(
                                            ListQueue(
                                                title = context.getString(R.string.queue_searched_songs),
                                                items = songs,
                                                startIndex = songs.indexOfFirst { it.mediaId == item.id }.coerceAtLeast(0),
                                            )
                                        )
                                    }
                                },
                                onLongClick = {
                                    menuState.show {
                                        SongMenu(
                                            originalSong = item,
                                            navController = navController,
                                            onDismiss = {
                                                onDismiss()
                                                menuState.dismiss()
                                            },
                                            isFromCache = isFromCache,
                                        )
                                    }
                                },
                            ),
                        )

                        is Album -> AlbumListItem(
                            album = item,
                            isActive = item.id == mediaMetadata?.album?.id,
                            isPlaying = isPlaying,
                            shape = itemShape,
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
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    onDismiss()
                                    navController.navigateToAlbum(
                                        albumId = item.id,
                                        title = item.album.title,
                                        subtitle = item.artists.joinToString(", ") { it.name },
                                        thumbnailUrl = item.album.thumbnailUrl,
                                    )
                                },
                                onLongClick = {
                                    menuState.show {
                                        AlbumMenu(
                                            originalAlbum = item,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ),
                        )

                        is Artist -> ArtistListItem(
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
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    onDismiss()
                                    navController.navigateToArtist(
                                        artistId = item.id,
                                        title = item.artist.name,
                                        thumbnailUrl = item.artist.thumbnailUrl,
                                    )
                                },
                                onLongClick = {
                                    menuState.show {
                                        ArtistMenu(
                                            originalArtist = item,
                                            coroutineScope = coroutineScope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ),
                        )

                        is Playlist -> PlaylistListItem(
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
                            modifier = Modifier.combinedClickable(
                                onClick = {
                                    onDismiss()
                                    navController.navigate("my_playlist/${item.id}")
                                },
                                onLongClick = {
                                    menuState.show {
                                        PlaylistMenu(
                                            playlist = item,
                                            coroutineScope = coroutineScope,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            ),
                        )
                    }
                }
            }
        }

        val isEmptyResult = if (showSectionedSongs) {
            result.songSections.isEmpty()
        } else {
            result.map.isEmpty()
        }

        if (isEmptyResult && (result.query.isNotEmpty() || selectedPlaylistId != null)) {
            item(key = "no_result") {
                EmptyPlaceholder(
                    icon = R.drawable.search,
                    text = stringResource(R.string.no_results_found),
                )
            }
        }
    }
}
