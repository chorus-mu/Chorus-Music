package pushkar.chorus.music.ui.screens.search
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.SuggestionItemHeight
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.YouTubeListItem
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.getGroupedShape
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import coil3.compose.AsyncImage
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.utils.YouTubeUrlParser
import pushkar.chorus.music.constants.PauseSearchHistoryKey
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.db.entities.toSearchHistory
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.menu.YouTubeArtistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.viewmodels.OnlineSearchSuggestionViewModel
import pushkar.chorus.music.viewmodels.HiltOnlineSearchSuggestionViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop

@OptIn(FlowPreview::class)
@Composable
fun OnlineSearchScreen(
    query: String,
    onQueryChange: (TextFieldValue) -> Unit,
    navController: NavController,
    onSearch: (String) -> Unit,
    onDismiss: () -> Unit,
    pureBlack: Boolean,
    topPadding: androidx.compose.ui.unit.Dp = 0.dp,
    viewModel: OnlineSearchSuggestionViewModel = hiltViewModel<HiltOnlineSearchSuggestionViewModel>(),
) {
    val database = LocalDatabase.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val menuState = LocalMenuState.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val scope = rememberCoroutineScope()

    val haptic = LocalHapticFeedback.current
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val pauseSearchHistory by rememberPreference(PauseSearchHistoryKey, defaultValue = false)

    val coroutineScope = rememberCoroutineScope()
    val viewState by viewModel.viewState.collectAsState()

    LaunchedEffect(viewState.items) {
        val songIds = viewState.items.filterIsInstance<SongItem>().take(4).map { it.id }
        if (songIds.isNotEmpty()) {
            playerConnection.prewarmTracks(songIds)
        }
    }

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
        if (lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0) {
            lazyListState.scrollToItem(0)
        }
    }

    val sortedItems = remember(viewState.items) {
        // Keep songs (non-video) first, then videos/other items, preserving relative order inside each group.
        viewState.items.sortedBy { item ->
            when {
                item is SongItem && !item.isVideoSong -> 0
                item is SongItem && item.isVideoSong -> 1
                else -> 2
            }
        }
    }

    LaunchedEffect(sortedItems.firstOrNull()?.id) {
        if (sortedItems.isNotEmpty() && !lazyListState.isScrollInProgress) {
            lazyListState.scrollToItem(0)
        }
    }

    val playedHistory = remember(viewState.history) {
        viewState.history.filter { it.entityId != null && it.title != null }
    }
    val queryHistory = remember(viewState.history) {
        viewState.history.filter { it.entityId == null || it.title == null }
    }

    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()

    val hasGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    LazyColumn(
        state = lazyListState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            top = topPadding,
            bottom = bottomInset,
        ),
        modifier = Modifier
            .fillMaxSize()
            .background(if (hasGradientWash) Color.Transparent else if (pureBlack) Color.Black else MaterialTheme.colorScheme.background)
    ) {
        if (playedHistory.isNotEmpty()) {
            item(key = "played_history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val isNothingSearch = MaterialTheme.isNothingTheme
                    if (isNothingSearch) {
                        pushkar.chorus.music.ui.component.NothingSectionHeader(
                            title = "Played from search",
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Text(
                            text = "Played from search",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (query.isEmpty()) {
                        TextButton(
                            onClick = {
                                database.query {
                                    playedHistory.forEach { delete(it) }
                                }
                            },
                        ) {
                            Text(text = stringResource(R.string.spotify_clear_selection))
                        }
                    }
                }
            }

            val validPlayedHistory = playedHistory.filter { !it.entityId.isNullOrBlank() && !it.title.isNullOrBlank() }
            itemsIndexed(validPlayedHistory, key = { _, it -> "played_history_${it.id}_${it.entityId}" }) { index, history ->
                RecentSearchEntityItem(
                    history = history,
                    shape = getGroupedShape(index, validPlayedHistory.size),
                    pureBlack = pureBlack,
                    onClick = {
                        if (!pauseSearchHistory) {
                            database.query {
                                insert(history.copy(id = 0))
                            }
                        }
                        when (history.entityType) {
                            "SONG" -> {
                                val entityId = history.entityId!!
                                if (entityId == mediaMetadata?.id) {
                                    playerConnection.togglePlayPause()
                                } else {
                                    playerConnection.playQueue(
                                        YouTubeQueue(
                                            endpoint = WatchEndpoint(videoId = entityId),
                                            preloadItem = MediaMetadata(
                                                id = entityId,
                                                title = history.title!!,
                                                artists = history.subtitle
                                                    ?.split(", ")
                                                    ?.filter { it.isNotBlank() }
                                                    ?.map { MediaMetadata.Artist(id = null, name = it) }
                                                    .orEmpty(),
                                                duration = -1,
                                                thumbnailUrl = history.thumbnailUrl,
                                            ),
                                        )
                                    )
                                }
                            }
                            "ALBUM" -> navController.navigateToAlbum(
                                albumId = history.entityId,
                                title = history.title,
                                subtitle = history.subtitle,
                                thumbnailUrl = history.thumbnailUrl,
                            )
                            "ARTIST" -> navController.navigateToArtist(
                                artistId = history.entityId,
                                title = history.title,
                                thumbnailUrl = history.thumbnailUrl,
                            )
                            "PLAYLIST" -> {
                                history.entityId?.let { pid ->
                                    pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                                        id = pid,
                                        title = history.title,
                                        subtitle = history.subtitle,
                                        thumbnailUrl = history.thumbnailUrl,
                                    )
                                }
                                navController.navigate("online_playlist/${history.entityId}")
                            }
                        }
                        onDismiss()
                    },
                    onLongClick = if (history.entityType == "SONG" && !history.entityId.isNullOrBlank() && !history.title.isNullOrBlank()) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            val songItem = SongItem(
                                id = history.entityId!!,
                                title = history.title!!,
                                artists = history.subtitle
                                    ?.split(", ")
                                    ?.filter { it.isNotBlank() }
                                    ?.map { com.music.innertube.models.Artist(name = it, id = null) }
                                    .orEmpty(),
                                thumbnail = history.thumbnailUrl.orEmpty(),
                                explicit = false,
                            )
                            menuState.show {
                                YouTubeSongMenu(
                                    song = songItem,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        }
                    } else null,
                    onDelete = {
                        database.query {
                            delete(history)
                        }
                    },
                )
            }
        }

        if (playedHistory.isNotEmpty() && queryHistory.isNotEmpty()) {
            item(key = "played_query_spacer") {
                Spacer(modifier = Modifier.height(12.dp))
            }
        }

        if (queryHistory.isNotEmpty()) {
            item(key = "query_history_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 16.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.search_history),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    if (query.isEmpty()) {
                        TextButton(
                            onClick = {
                                database.query {
                                    queryHistory.forEach { delete(it) }
                                }
                            },
                        ) {
                            Text(text = stringResource(R.string.spotify_clear_selection))
                        }
                    }
                }
            }

            itemsIndexed(queryHistory, key = { _, it -> "query_history_${it.id}_${it.query}" }) { index, history ->
                SuggestionItem(
                    query = history.query,
                    online = false,
                    shape = getGroupedShape(index, queryHistory.size),
                    onClick = {
                        onSearch(history.query)
                        onDismiss()
                    },
                    onDelete = {
                        database.query {
                            delete(history)
                        }
                    },
                    onFillTextField = {
                        onQueryChange(TextFieldValue(history.query, TextRange(history.query.length)))
                    },
                    modifier = Modifier,
                    pureBlack = pureBlack
                )
            }
        }

        if (viewState.history.isNotEmpty() && (viewState.items.isNotEmpty() || viewState.suggestions.isNotEmpty())) {
            item(key = "history_suggestion_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (viewState.items.isNotEmpty()) {
            item(key = "search_divider") {
                Text(
                    text = stringResource(if (viewState.isFromLink) R.string.parsed_from_link else R.string.top_result),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp)
                )
            }
            item(key = "search_divider_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }

        itemsIndexed(sortedItems, key = { _, it -> "item_${it.id}" }) { index, item ->
            YouTubeListItem(
                item = item,
                isActive = when (item) {
                    is SongItem -> mediaMetadata?.id == item.id
                    is AlbumItem -> mediaMetadata?.album?.id == item.id
                    else -> false
                },
                isPlaying = isPlaying,
                shape = listItemShape(index, sortedItems.size),
                trailingContent = {
                    IconButton(
                        onClick = {
                            menuState.show {
                                when (item) {
                                    is SongItem -> YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is AlbumItem -> OnlineAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is ArtistItem -> YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is PlaylistItem -> YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = scope,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.more_vert),
                            contentDescription = null
                        )
                    }
                },
                modifier = Modifier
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
                                            YouTubeQueue.radio(item.toMediaMetadata())
                                        )
                                        onDismiss()
                                    }
                                }
                                is AlbumItem -> {
                                    navController.navigateToAlbum(
                                        albumId = item.id,
                                        title = item.title,
                                        subtitle = item.artists?.joinToString(", ") { it.name },
                                        thumbnailUrl = item.thumbnail,
                                    )
                                    onDismiss()
                                }
                                is ArtistItem -> {
                                    navController.navigateToArtist(
                                        artistId = item.id,
                                        title = item.title,
                                        thumbnailUrl = item.thumbnail,
                                    )
                                    onDismiss()
                                }
                                is PlaylistItem -> {
                                    pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                                        id = item.id,
                                        title = item.title,
                                        subtitle = item.author?.name,
                                        thumbnailUrl = item.thumbnail,
                                    )
                                    navController.navigate("online_playlist/${item.id}")
                                    onDismiss()
                                }
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                when (item) {
                                    is SongItem -> YouTubeSongMenu(
                                        song = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is AlbumItem -> OnlineAlbumMenu(
                                        albumItem = item,
                                        navController = navController,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is ArtistItem -> YouTubeArtistMenu(
                                        artist = item,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                    is PlaylistItem -> YouTubePlaylistMenu(
                                        playlist = item,
                                        coroutineScope = coroutineScope,
                                        onDismiss = {
                                            menuState.dismiss()
                                            onDismiss()
                                        }
                                    )
                                }
                            }
                        }
                    )
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
            )
        }

        if (viewState.items.isNotEmpty() && viewState.suggestions.isNotEmpty()) {
            item(key = "suggestions_top_spacer") {
                Spacer(modifier = Modifier.height(16.dp))
            }
        }

        if (viewState.suggestions.isNotEmpty()) {
            item(key = "suggestions_header") {
                Text(
                    text = stringResource(R.string.suggestions),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp)
                )
            }
        }

        itemsIndexed(viewState.suggestions, key = { index, it -> "suggestion_${index}_$it" }) { index, query ->
            SuggestionItem(
                query = query,
                online = true,
                shape = getGroupedShape(index, viewState.suggestions.size),
                onClick = {
                    onSearch(query)
                    onDismiss()
                },
                onFillTextField = {
                    onQueryChange(TextFieldValue(query, TextRange(query.length)))
                },
                modifier = Modifier,
                pureBlack = pureBlack
            )
        }
    }
}

@Composable
fun SuggestionItem(
    modifier: Modifier = Modifier,
    query: String,
    online: Boolean,
    shape: Shape,
    onClick: () -> Unit,
    onDelete: () -> Unit = {},
    onFillTextField: () -> Unit,
    pureBlack: Boolean
) {
    val isNothing = MaterialTheme.isNothingTheme
    val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val baseColor = when {
        isNothing -> MaterialTheme.nothing.surface1
        pureBlack -> Color(0xFF141414)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 1.dp)
            .fillMaxWidth()
            .height(SuggestionItemHeight)
            .clip(shape)
            .then(
                if (hasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = baseColor,
                        shape = shape,
                        isPrimary = false,
                    )
                } else {
                    Modifier.background(baseColor)
                }
            )
            .clickable(onClick = onClick)
            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Icon(
            painterResource(if (online) R.drawable.search else R.drawable.history),
            contentDescription = null,
            modifier = Modifier.padding(horizontal = 16.dp).alpha(0.5f)
        )

        Text(
            text = query,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )

        if (!online) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.alpha(0.5f),
            ) {
                Icon(
                    painter = painterResource(R.drawable.close),
                    contentDescription = null,
                )
            }
        }

        IconButton(
            onClick = onFillTextField,
            modifier = Modifier.alpha(0.5f),
        ) {
            Icon(
                painter = painterResource(R.drawable.arrow_top_left),
                contentDescription = null,
            )
        }
    }
}

@Composable
private fun RecentSearchEntityItem(
    history: SearchHistory,
    shape: Shape,
    pureBlack: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val thumbShape = if (history.entityType == "ARTIST") CircleShape else RoundedCornerShape(8.dp)
    val subtitleText = history.subtitle?.takeIf { it.isNotBlank() } ?: when (history.entityType) {
        "SONG" -> stringResource(R.string.songs)
        "ALBUM" -> stringResource(R.string.albums)
        "ARTIST" -> stringResource(R.string.artists)
        "PLAYLIST" -> stringResource(R.string.playlists)
        else -> ""
    }

    val isNothing = MaterialTheme.isNothingTheme
    val hasWash = !isNothing && pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
    val baseColor = when {
        isNothing -> MaterialTheme.nothing.surface1
        pureBlack -> Color(0xFF141414)
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 2.dp)
            .clip(shape)
            .then(
                if (hasWash) {
                    Modifier.subtleButtonWash(
                        baseColor = baseColor,
                        shape = shape,
                        isPrimary = false,
                    )
                } else {
                    Modifier.background(baseColor)
                }
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp)
    ) {
        AsyncImage(
            model = history.thumbnailUrl,
            contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
            modifier = Modifier
                .size(52.dp)
                .clip(thumbShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = history.title.orEmpty(),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitleText.isNotEmpty()) {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(
            onClick = onDelete,
            modifier = Modifier.alpha(0.6f),
        ) {
            Icon(
                painter = painterResource(R.drawable.close),
                contentDescription = null,
            )
        }
    }
}
