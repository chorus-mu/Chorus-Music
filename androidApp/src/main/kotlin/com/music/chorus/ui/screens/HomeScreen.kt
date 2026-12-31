package pushkar.chorus.music.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import pushkar.chorus.music.ui.utils.bounceClick
import pushkar.chorus.music.ui.utils.combinedBounceClick
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.HorizontalCenteredHeroCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.surfaceColorAtElevation
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.distinctUntilChanged
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import coil3.request.CachePolicy
import coil3.request.crossfade
import coil3.request.ImageRequest
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.utils.completed
import com.music.innertube.utils.parseCookieString
import com.music.innertube.YouTube
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.constants.AutoSlideQuickPicksKey
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.GridThumbnailHeight
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.ListItemHeight
import pushkar.chorus.music.constants.ListThumbnailSize
import pushkar.chorus.music.constants.RandomizeHomeOrderKey
import pushkar.chorus.music.constants.ShowSpeedDialKey
import pushkar.chorus.music.constants.SmallGridThumbnailHeight
import pushkar.chorus.music.constants.ThumbnailCornerRadius
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.LocalItem
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.PlaylistEntity
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.playback.queues.LocalAlbumRadio
import pushkar.chorus.music.playback.queues.YouTubeAlbumRadio
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.AlbumGridItem
import pushkar.chorus.music.ui.component.ArtistGridItem
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.component.ChipsRow
import pushkar.chorus.music.ui.component.HideOnScrollFAB
import pushkar.chorus.music.ui.component.LocalBottomSheetPageState
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.NavigationTitle
import pushkar.chorus.music.ui.component.RandomizeGridItem
import pushkar.chorus.music.ui.component.shimmer.GridItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.component.shimmer.TextPlaceholder
import pushkar.chorus.music.ui.component.SongGridItem
import pushkar.chorus.music.ui.component.SongListItem
import pushkar.chorus.music.ui.component.SpeedDialGridItem
import pushkar.chorus.music.ui.component.YouTubeGridItem
import pushkar.chorus.music.ui.component.YouTubeListItem
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.ArtistMenu
import pushkar.chorus.music.ui.menu.SongMenu
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.menu.YouTubeArtistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.ui.utils.SnapLayoutInfoProvider
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.utils.lineHeightDp
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.CommunityPlaylistItem
import pushkar.chorus.music.viewmodels.HomeViewModel
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.viewmodels.DailyDiscoverItem

private fun NavController.navigateToPlaylistItem(playlist: PlaylistItem) {
    when (val playlistId = playlist.id.removePrefix("VL")) {
        "LM" -> navigate("auto_playlist/liked")
        "SE" -> navigate("auto_playlist/downloaded")
        else -> {
            pushkar.chorus.music.ui.utils.PageHeroSeedStore.record(
                id = playlistId,
                title = playlist.title,
                subtitle = playlist.author?.name,
                thumbnailUrl = playlist.thumbnail,
            )
            navigate("online_playlist/$playlistId")
        }
    }
}

sealed class HomeSection(val id: String, val baseWeight: Int) {
    data object SpeedDial : HomeSection("speed_dial", 100)
    data object QuickPicks : HomeSection("quick_picks", 90)
    data object ChorusCues : HomeSection("chorus_cues", 85)
    data object DailyDiscover : HomeSection("daily_discover", 80)
    data object KeepListening : HomeSection("keep_listening", 50)
    data object AccountPlaylists : HomeSection("account_playlists", 40)
    data object ForgottenFavorites : HomeSection("forgotten_favorites", 30)
    data object FromTheCommunity : HomeSection("from_the_community", 20)
    data class SimilarRecommendation(val index: Int) : HomeSection("similar_recommendation_$index", 10)
    data class HomePageSection(val index: Int) : HomeSection("home_page_section_$index", 10)
    data object MoodAndGenres : HomeSection("mood_and_genres", 5)
}

@Composable
fun CommunityPlaylistCard(
    item: CommunityPlaylistItem,
    onClick: () -> Unit,
    onSongClick: (SongItem) -> Unit,
    modifier: Modifier = Modifier
) {
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current
    val scope = rememberCoroutineScope()
    val isDark = isSystemInDarkTheme()

    val containerColor = if (isDark) {
        MaterialTheme.colorScheme.surfaceColorAtElevation(1.dp)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    }

    val dbPlaylist by database.playlistByBrowseId(item.playlist.id).collectAsState(initial = null)
    val isBookmarked = dbPlaylist?.playlist?.bookmarkedAt != null

    Card(
        modifier = modifier
            .width(320.dp)
            .height(420.dp),
        colors = CardDefaults.cardColors(
            containerColor = containerColor
        ),
        shape = RoundedCornerShape(28.dp),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {

                Box(
                    modifier = Modifier
                        .size(100.dp)
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(0)?.thumbnail?.resize(180, 180),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(1)?.thumbnail?.resize(180, 180),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                        Row(modifier = Modifier.weight(1f)) {
                            AsyncImage(
                                model = item.songs.getOrNull(2)?.thumbnail?.resize(180, 180),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                            AsyncImage(
                                model = item.songs.getOrNull(3)?.thumbnail?.resize(180, 180),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = item.playlist.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = item.playlist.author?.name ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 16.dp)
            ) {
                item.songs.take(3).forEach { song ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .combinedBounceClick(onClick = { onSongClick(song) }),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        AsyncImage(
                            model = song.thumbnail.resize(544, 544),
                            contentDescription = null,
                            modifier = Modifier
                                .width(56.dp)
                                .wrapContentHeight()
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.FillWidth
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = song.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = song.artists.joinToString(", ") { it.name },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                IconButton(
                    onClick = {
                        item.playlist.playEndpoint?.let {
                            playerConnection?.playQueue(YouTubeQueue(it))
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.play),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        item.playlist.radioEndpoint?.let {
                            playerConnection?.playQueue(YouTubeQueue(it))
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.radio),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                IconButton(
                    onClick = {
                        scope.launch(Dispatchers.IO) {
                            if (dbPlaylist?.playlist == null) {
                                database.transaction {
                                    val playlistEntity = PlaylistEntity(
                                        name = item.playlist.title,
                                        browseId = item.playlist.id,
                                        thumbnailUrl = item.playlist.thumbnail,
                                        remoteSongCount = item.playlist.songCountText?.split(" ")?.firstOrNull()?.toIntOrNull(),
                                        playEndpointParams = item.playlist.playEndpoint?.params,
                                        shuffleEndpointParams = item.playlist.shuffleEndpoint?.params,
                                        radioEndpointParams = item.playlist.radioEndpoint?.params
                                    ).toggleLike()
                                    insert(playlistEntity)
                                    scope.launch(Dispatchers.IO) {
                                        item.songs.ifEmpty {
                                            YouTube.playlist(item.playlist.id).completed()
                                                .getOrNull()?.songs.orEmpty()
                                        }.map { it.toMediaMetadata() }
                                            .onEach(::insert)
                                            .mapIndexed { index, song ->
                                                PlaylistSongMap(
                                                    songId = song.id,
                                                    playlistId = playlistEntity.id,
                                                    position = index,
                                                    setVideoId = song.setVideoId
                                                )
                                            }
                                            .forEach(::insert)
                                    }
                                }
                            } else {
                                database.transaction {
                                    val currentPlaylist = dbPlaylist!!.playlist
                                    update(currentPlaylist.toggleLike())
                                }
                            }
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f), CircleShape)
                ) {
                    Icon(
                        painter = painterResource(if (isBookmarked) R.drawable.library_add_check else R.drawable.library_add),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DailyDiscoverCard(
    dailyDiscover: pushkar.chorus.music.viewmodels.DailyDiscoverItem,
    onClick: () -> Unit,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val database = LocalDatabase.current
    val playCount by database.getLifetimePlayCount(dailyDiscover.recommendation.id).collectAsState(initial = 0)
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current

    val song = dailyDiscover.recommendation as? SongItem
    val playsString = stringResource(R.string.plays)

    Card(
        modifier = modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(28.dp))
            .combinedBounceClick(
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (song != null) {
                        menuState.show {
                            YouTubeSongMenu(
                                song = song,
                                navController = navController,
                                onDismiss = { menuState.dismiss() }
                            )
                        }
                    }
                }
            ),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
        ),
        shape = RoundedCornerShape(28.dp)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(dailyDiscover.recommendation.thumbnail?.resize(1200, 1200))
                    .crossfade(true)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
            )

            if (maxWidth > 200.dp) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.3f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.6f),
                                    Color.Black.copy(alpha = 0.9f)
                                )
                            )
                        )
                )

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = dailyDiscover.recommendation.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White
                        )
                        Text(
                            text = buildString {
                                append((dailyDiscover.recommendation as? SongItem)?.artists?.joinToString(", ") { it.name } ?: "")
                                if (playCount > 0) {
                                    append(" \u2022 $playCount $playsString")
                                }
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.7f)
                        )
                    }

                    val messages = listOf(
                        R.string.daily_discover_sounds_like,
                        R.string.daily_discover_because_you_listen_to,
                        R.string.daily_discover_similar_to,
                        R.string.daily_discover_based_on,
                        R.string.daily_discover_for_fans_of
                    )
                    val messageRes = remember(dailyDiscover.seed.id) {
                        messages[kotlin.math.abs(dailyDiscover.seed.id.hashCode()) % messages.size]
                    }

                    Text(
                        text = stringResource(messageRes, "${dailyDiscover.seed.title} \u2022 ${dailyDiscover.seed.artists.joinToString(", ") { it.name }}"),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
fun HomeScreen(
    navController: NavController,
    snackbarHostState: SnackbarHostState,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val menuState = LocalMenuState.current
    val bottomSheetPageState = LocalBottomSheetPageState.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val haptic = LocalHapticFeedback.current

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val quickPicks by viewModel.quickPicks.collectAsState()
    val downloadedSongs by viewModel.downloadedSongs.collectAsState()
    val cachedSongs by viewModel.cachedSongs.collectAsState()
    val localSongs by viewModel.localSongs.collectAsState()
    val forgottenFavorites by viewModel.forgottenFavorites.collectAsState()
    val keepListening by viewModel.keepListening.collectAsState()
    val similarRecommendations by viewModel.similarRecommendations.collectAsState()
    val accountPlaylists by viewModel.accountPlaylists.collectAsState()
    val homePage by viewModel.homePage.collectAsState()
    val explorePage by viewModel.explorePage.collectAsState()
    val dailyDiscover by viewModel.dailyDiscover.collectAsState()
    val communityPlaylists by viewModel.communityPlaylists.collectAsState()

    val allLocalItems by viewModel.allLocalItems.collectAsState()
    val allYtItems by viewModel.allYtItems.collectAsState()
    val speedDialItems by viewModel.speedDialItems.collectAsState()
    val rawSpeedDialEntities by database.speedDialDao.getAll().collectAsState(initial = emptyList())
    val pinnedSpeedDialIds = remember(rawSpeedDialEntities) { rawSpeedDialEntities.map { it.id }.toSet() }
    val selectedChip by viewModel.selectedChip.collectAsState()

    val isLoading: Boolean by viewModel.isLoading.collectAsState()
    val isMoodAndGenresLoading = isLoading && explorePage?.moodAndGenres == null
    val isRefreshing by viewModel.isRefreshing.collectAsState()
    val isRandomizing by viewModel.isRandomizing.collectAsState()
    val pullRefreshState = rememberPullToRefreshState()

    val quickPicksLazyGridState = rememberLazyGridState()
    val forgottenFavoritesLazyGridState = rememberLazyGridState()

    val accountName by viewModel.accountName.collectAsState()
    val accountImageUrl by viewModel.accountImageUrl.collectAsState()
    val innerTubeCookie by rememberPreference(InnerTubeCookieKey, "")
    val (randomizeHomeOrder) = rememberPreference(RandomizeHomeOrderKey, true)
    val (showSpeedDial) = rememberPreference(ShowSpeedDialKey, true)
    val (autoSlideQuickPicks) = rememberPreference(AutoSlideQuickPicksKey, true)

    val isLoggedIn = remember(innerTubeCookie) {
        "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val url = if (isLoggedIn) accountImageUrl else null

    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val networkObserver = remember(context) { pushkar.chorus.music.utils.NetworkConnectivityObserver(context) }
    DisposableEffect(networkObserver) {
        onDispose { networkObserver.unregister() }
    }
    val isOnline by networkObserver.networkStatus.collectAsState(initial = networkObserver.isCurrentlyConnected())
    val isOffline = !isOnline
    LaunchedEffect(isOffline, speedDialItems, quickPicks, homePage) {
        if (isOffline) return@LaunchedEffect
        val candidateIds = buildList {
            speedDialItems.filterIsInstance<SongItem>().take(2).forEach { add(it.id) }
            quickPicks?.take(2)?.forEach { add(it.id) }
            homePage?.sections?.firstOrNull()?.items?.filterIsInstance<SongItem>()?.take(2)?.forEach { add(it.id) }
        }.distinct().take(4)
        if (candidateIds.isNotEmpty()) {
            playerConnection.prewarmTracks(candidateIds)
        }
        // Prefetch Quick Picks & first visible Home shelf artwork into Coil memory cache
        // so cards appear instantly and crisp with zero black flash.
        val imageLoader = coil3.SingletonImageLoader.get(context)
        val prefetchUrls = buildList {
            quickPicks?.take(8)?.forEach { add(it.thumbnailUrl) }
            homePage?.sections?.take(2)?.forEach { section ->
                section.items.take(8).forEach { add(it.thumbnail) }
            }
        }.filterNotNull().distinct()
        prefetchUrls.forEach { url ->
            val request = ImageRequest.Builder(context)
                .data(url.replace(Regex("=w\\d+-h\\d+"), "=w544-h544"))
                .size(544, 544)
                .memoryCachePolicy(CachePolicy.ENABLED)
                .diskCachePolicy(CachePolicy.ENABLED)
                .build()
            imageLoader.enqueue(request)
        }
    }
    var randomizeJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val showOfflinePopup: () -> Unit = remember(scope, snackbarHostState) {
        {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar("You need an internet connection")
            }
        }
    }

    val playSongOfflineAware: (Song, String, List<Song>) -> Unit = remember(isOffline, playerConnection, viewModel, showOfflinePopup) {
        { song, queueTitle, fallbackList ->
            if (!isOffline) {
                playerConnection.playQueue(YouTubeQueue.radio(song.toMediaMetadata()))
            } else if (viewModel.isSongAvailableOffline(song.id)) {
                val offlineItems = fallbackList.filter { viewModel.isSongAvailableOffline(it.id) }
                val queueItems = (if (offlineItems.isNotEmpty()) offlineItems else listOf(song)).map { it.toMediaItem() }
                val startIndex = queueItems.indexOfFirst { it.mediaId == song.id }.coerceAtLeast(0)
                playerConnection.playQueue(
                    ListQueue(
                        title = queueTitle,
                        items = queueItems,
                        startIndex = startIndex,
                    )
                )
            } else {
                showOfflinePopup()
            }
        }
    }

    val lazylistState = rememberLazyListState()
    val gridItemSize by rememberEnumPreference(GridItemsSizeKey, GridItemSize.BIG)
    val currentGridHeight = if (gridItemSize == GridItemSize.BIG) GridThumbnailHeight else SmallGridThumbnailHeight
    val backStackEntry by navController.currentBackStackEntryAsState()
    val scrollToTop =
        backStackEntry?.savedStateHandle?.getStateFlow("scrollToTop", false)?.collectAsState()

    var randomSeed by rememberSaveable { mutableLongStateOf(java.time.LocalDate.now().toEpochDay()) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            randomSeed = System.currentTimeMillis()
        }
    }

    val foundInSettings = stringResource(R.string.found_in_settings_content)

    LaunchedEffect(scrollToTop?.value) {
        if (scrollToTop?.value == true) {
            lazylistState.animateScrollToItem(0)
            backStackEntry?.savedStateHandle?.set("scrollToTop", false)
        }
    }

    val currentContinuation by rememberUpdatedState(homePage?.continuation)
    LaunchedEffect(Unit) {
        snapshotFlow {
            val info = lazylistState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@snapshotFlow null
            last to info.totalItemsCount
        }
            .distinctUntilChanged()
            .collect { pair ->
                val (lastVisibleIndex, len) = pair ?: return@collect
                val token = currentContinuation
                if (token != null && len > 0 && lastVisibleIndex >= len - 3) {
                    viewModel.loadMoreYouTubeItems(token)
                }
            }
    }

    NetworkReload(
        onReload = viewModel::refresh
    )

    if (selectedChip != null) {
        BackHandler {

            viewModel.toggleChip(selectedChip)
        }
    }

    val localGridItem: @Composable (LocalItem) -> Unit = {
        when (it) {
            is Song -> SongGridItem(
                song = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            if (it.id == mediaMetadata?.id) {
                                playerConnection.togglePlayPause()
                            } else {
                                playSongOfflineAware(it, it.title, listOf(it))
                            }
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                SongMenu(
                                    originalSong = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
                isActive = it.id == mediaMetadata?.id,
                isPlaying = isPlaying,
            )

            is Album -> AlbumGridItem(
                album = it,
                isActive = it.id == mediaMetadata?.album?.id,
                isPlaying = isPlaying,
                coroutineScope = scope,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            navController.navigateToAlbum(it.id)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuState.show {
                                AlbumMenu(
                                    originalAlbum = it,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    )
            )

            is Artist -> ArtistGridItem(
                artist = it,
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedBounceClick(
                        onClick = {
                            navController.navigateToArtist(it.id)
                        },
                        onLongClick = {
                            haptic.performHapticFeedback(
                                HapticFeedbackType.LongPress,
                            )
                            menuState.show {
                                ArtistMenu(
                                    originalArtist = it,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss,
                                )
                            }
                        },
                    ),
            )

            is Playlist -> {}
        }
    }

    val ytGridItem: @Composable (YTItem) -> Unit = { item ->
        YouTubeGridItem(
            item = item,
            isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
            isPlaying = isPlaying,
            coroutineScope = scope,
            thumbnailRatio = 1f,
            modifier = Modifier
                .combinedBounceClick(
                    onClick = {
                        when (item) {
                            is SongItem -> playerConnection.playQueue(
                                YouTubeQueue(
                                    item.endpoint ?: WatchEndpoint(
                                        videoId = item.id
                                    ), item.toMediaMetadata()
                                )
                            )

                            is AlbumItem -> navController.navigateToAlbum(item)
                            is ArtistItem -> navController.navigateToArtist(item)
                            is PlaylistItem -> navController.navigateToPlaylistItem(item)
                        }
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuState.show {
                            when (item) {
                                is SongItem -> YouTubeSongMenu(
                                    song = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )

                                is AlbumItem -> OnlineAlbumMenu(
                                    albumItem = item,
                                    navController = navController,
                                    onDismiss = menuState::dismiss
                                )

                                is ArtistItem -> YouTubeArtistMenu(
                                    artist = item,
                                    onDismiss = menuState::dismiss
                                )

                                is PlaylistItem -> YouTubePlaylistMenu(
                                    playlist = item,
                                    coroutineScope = scope,
                                    onDismiss = menuState::dismiss
                                )
                            }
                        }
                    }
                )
        )
    }

    val homeSections = remember(
        randomizeHomeOrder,
        randomSeed,
        showSpeedDial,
        isOffline,
        speedDialItems,
        quickPicks,
        dailyDiscover,
        keepListening,
        accountPlaylists,
        forgottenFavorites,
        communityPlaylists,
        similarRecommendations,
        homePage?.sections,
        explorePage?.moodAndGenres
    ) {
        val list = mutableListOf<HomeSection>()

        if (showSpeedDial && speedDialItems.size >= 3) list.add(HomeSection.SpeedDial)
        if ((quickPicks?.size ?: 0) >= 3) list.add(HomeSection.QuickPicks)
        if (!isOffline) list.add(HomeSection.ChorusCues)
        if (communityPlaylists?.isNotEmpty() == true) list.add(HomeSection.FromTheCommunity)
        if (dailyDiscover?.isNotEmpty() == true) list.add(HomeSection.DailyDiscover)
        if (keepListening?.isNotEmpty() == true) list.add(HomeSection.KeepListening)
        if (accountPlaylists?.isNotEmpty() == true) list.add(HomeSection.AccountPlaylists)
        if (forgottenFavorites?.isNotEmpty() == true) list.add(HomeSection.ForgottenFavorites)

        similarRecommendations?.indices?.forEach { i ->
            list.add(HomeSection.SimilarRecommendation(i))
        }

        homePage?.sections?.indices?.forEach { i ->
            list.add(HomeSection.HomePageSection(i))
        }

        if (explorePage?.moodAndGenres != null) list.add(HomeSection.MoodAndGenres)

        if (randomizeHomeOrder) {
            list.sortedByDescending { section ->

                val sectionRandom = Random(randomSeed + section.id.hashCode())

                val base = when (section) {
                    HomeSection.QuickPicks -> 10000
                    HomeSection.SpeedDial -> 9500
                    HomeSection.ChorusCues -> 9000
                    HomeSection.DailyDiscover -> 500

                    HomeSection.KeepListening,
                    HomeSection.AccountPlaylists,
                    HomeSection.ForgottenFavorites,
                    HomeSection.FromTheCommunity -> 300

                    else -> 100
                }

                val modifier = when (section) {
                    HomeSection.QuickPicks,
                    HomeSection.SpeedDial,
                    HomeSection.ChorusCues -> 0
                    HomeSection.DailyDiscover -> sectionRandom.nextInt(-200, 400)

                    HomeSection.KeepListening,
                    HomeSection.AccountPlaylists,
                    HomeSection.ForgottenFavorites,
                    HomeSection.FromTheCommunity -> sectionRandom.nextInt(-100, 400)

                    else -> sectionRandom.nextInt(-50, 50)
                }
                base + modifier
            }
        } else {
            val defaultOrder = mapOf(
                HomeSection.QuickPicks to 1000,
                HomeSection.SpeedDial to 900,
                HomeSection.ChorusCues to 800,
                HomeSection.FromTheCommunity to 80,
                HomeSection.DailyDiscover to 70,
                HomeSection.KeepListening to 60,
                HomeSection.AccountPlaylists to 50,
                HomeSection.ForgottenFavorites to 40,
                HomeSection.MoodAndGenres to 10
            )

            list.sortedByDescending { section ->
                when(section) {
                    is HomeSection.SimilarRecommendation -> 30 - section.index
                    is HomeSection.HomePageSection -> 20 - section.index
                    else -> defaultOrder[section] ?: 0
                }
            }
        }
    }

    val effectiveRefreshing = (isRefreshing || isLoading) && !isOffline

    pushkar.chorus.music.BindTopRefreshOverlay(
        pullRefreshState = pullRefreshState,
        isRefreshing = effectiveRefreshing,
    )

    PullToRefreshBox(
        state = pullRefreshState,
        isRefreshing = effectiveRefreshing,
        onRefresh = viewModel::refresh,
        indicator = {},
    ) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopStart
        ) {
            val horizontalLazyGridItemWidthFactor = if (maxWidth * 0.475f >= 320.dp) 0.475f else 0.9f
            val horizontalLazyGridItemWidth = maxWidth * horizontalLazyGridItemWidthFactor
            val quickPicksSnapLayoutInfoProvider = remember(quickPicksLazyGridState) {
                SnapLayoutInfoProvider(
                    lazyGridState = quickPicksLazyGridState,
                    positionInLayout = { layoutSize, itemSize ->
                        (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                    }
                )
            }
            val forgottenFavoritesSnapLayoutInfoProvider = remember(forgottenFavoritesLazyGridState) {
                SnapLayoutInfoProvider(
                    lazyGridState = forgottenFavoritesLazyGridState,
                    positionInLayout = { layoutSize, itemSize ->
                        (layoutSize * horizontalLazyGridItemWidthFactor / 2f - itemSize / 2f)
                    }
                )
            }

            LazyColumn(
                state = lazylistState,
                contentPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues(),
            ) {
                if (isOffline) {
                    if (downloadedSongs.isNotEmpty()) {
                        item(key = "offline_downloads_title", contentType = "section_title") {
                            NavigationTitle(title = "Downloads")
                        }
                        item(key = "offline_downloads_list", contentType = "horizontal_shelf") {
                            androidx.compose.foundation.lazy.LazyRow(
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(downloadedSongs, key = { _, it -> it.id }) { index, song ->
                                    val songItem = com.music.innertube.models.SongItem(
                                        id = song.id,
                                        title = song.title,
                                        artists = song.artists.map { com.music.innertube.models.Artist(name = it.name, id = it.id) },
                                        thumbnail = song.thumbnailUrl ?: "",
                                        explicit = song.song.explicit
                                    )
                                    pushkar.chorus.music.ui.component.YouTubeGridItem(
                                        item = songItem,
                                        isActive = song.id == mediaMetadata?.id || song.id == mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        coroutineScope = scope,
                                        thumbnailRatio = 1f,
                                        modifier = Modifier
                                            .combinedBounceClick(
                                                onClick = {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection.togglePlayPause()
                                                    } else {
                                                        val resolvedIndex = downloadedSongs.indexOfFirst { it.id == song.id }
                                                            .takeIf { it >= 0 } ?: index
                                                        playerConnection.playQueue(
                                                            pushkar.chorus.music.playback.queues.ListQueue(
                                                                title = "Downloads",
                                                                items = downloadedSongs.map { it.toMediaItem() },
                                                                startIndex = resolvedIndex
                                                            )
                                                        )
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        YouTubeSongMenu(
                                                            song = songItem,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    if (cachedSongs.isNotEmpty()) {
                        item(key = "offline_cached_spacer") {
                            androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(16.dp))
                        }
                        item(key = "offline_cached_title", contentType = "section_title") {
                            NavigationTitle(title = "Cached Songs")
                        }
                        item(key = "offline_cached_list", contentType = "horizontal_shelf") {
                            androidx.compose.foundation.lazy.LazyRow(
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                            ) {
                                itemsIndexed(cachedSongs, key = { _, it -> it.id }) { index, song ->
                                    val songItem = com.music.innertube.models.SongItem(
                                        id = song.id,
                                        title = song.title,
                                        artists = song.artists.map { com.music.innertube.models.Artist(name = it.name, id = it.id) },
                                        thumbnail = song.thumbnailUrl ?: "",
                                        explicit = false
                                    )
                                    pushkar.chorus.music.ui.component.YouTubeGridItem(
                                        item = songItem,
                                        isActive = song.id == mediaMetadata?.id || song.id == mediaMetadata?.album?.id,
                                        isPlaying = isPlaying,
                                        coroutineScope = scope,
                                        thumbnailRatio = 1f,
                                        modifier = Modifier
                                            .combinedBounceClick(
                                                onClick = {
                                                    if (song.id == mediaMetadata?.id) {
                                                        playerConnection.togglePlayPause()
                                                    } else {
                                                        val resolvedIndex = cachedSongs.indexOfFirst { it.id == song.id }
                                                            .takeIf { it >= 0 } ?: index
                                                        playerConnection.playQueue(
                                                            pushkar.chorus.music.playback.queues.ListQueue(
                                                                title = "Cached Songs",
                                                                items = cachedSongs.map { it.toMediaItem() },
                                                                startIndex = resolvedIndex
                                                            )
                                                        )
                                                    }
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        YouTubeSongMenu(
                                                            song = songItem,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            )
                                    )
                                }
                            }
                        }
                    }

                    if (downloadedSongs.isEmpty() && cachedSongs.isEmpty() && speedDialItems.isEmpty() && quickPicks.isNullOrEmpty() && keepListening.isNullOrEmpty() && forgottenFavorites.isNullOrEmpty()) {
                        item(key = "offline_empty_state") {
                            androidx.compose.material3.Surface(
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                                color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = androidx.compose.ui.Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 24.dp),
                            ) {
                                androidx.compose.foundation.layout.Column(
                                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                                    modifier = androidx.compose.ui.Modifier.padding(horizontal = 20.dp, vertical = 32.dp),
                                ) {
                                    androidx.compose.material3.Icon(
                                        painter = androidx.compose.ui.res.painterResource(pushkar.chorus.music.R.drawable.offline),
                                        contentDescription = null,
                                        tint = androidx.compose.material3.MaterialTheme.colorScheme.primary,
                                        modifier = androidx.compose.ui.Modifier.size(48.dp),
                                    )
                                    androidx.compose.material3.Text(
                                        text = "Nothing Saved",
                                        style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
                                        fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                    androidx.compose.material3.Text(
                                        text = "You don't have any downloaded or cached songs to play offline.",
                                        style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
                                        color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
                if (!isOffline) {
                item(key = "home_chips", contentType = "chips") {
                    val isNothingHome = MaterialTheme.isNothingTheme
                    val nothingHomeTokens = MaterialTheme.nothing
                    ChipsRow(
                        chips = homePage?.chips?.filter {
                            !it.title.equals("Podcasts", ignoreCase = true) &&
                                !it.title.equals("Uploaded", ignoreCase = true)
                        }?.map { it to it.title } ?: emptyList(),
                        currentValue = selectedChip,
                        onValueUpdate = {
                            viewModel.toggleChip(it)
                        },
                        leadingContent = {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(32.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (isNothingHome) nothingHomeTokens.surface1
                                        else MaterialTheme.colorScheme.surfaceContainer,
                                    )
                                    .then(
                                        if (isNothingHome) Modifier.border(nothingHomeTokens.borderWidth, nothingHomeTokens.border, CircleShape)
                                        else Modifier,
                                    )
                                    .clickable {
                                        if (isRandomizing) {
                                            randomizeJob?.cancel()
                                        } else {
                                            randomizeJob = scope.launch {
                                                val pool = viewModel.buildHomeShufflePool(
                                                    selectedChip = selectedChip,
                                                    isOffline = isOffline,
                                                )
                                                if (pool.size in 1..3 && !isOffline) {
                                                    playerConnection.playQueue(
                                                        YouTubeQueue(
                                                            endpoint = WatchEndpoint(videoId = pool.first().mediaId),
                                                        ),
                                                    )
                                                } else if (pool.isNotEmpty()) {
                                                    playerConnection.playQueue(
                                                        ListQueue(
                                                            title = selectedChip?.title ?: "Home Shuffle",
                                                            items = pool,
                                                        ),
                                                    )
                                                } else {
                                                    viewModel.getRandomItem()?.let { randomItem ->
                                                        when (randomItem) {
                                                            is SongItem -> playerConnection.playQueue(
                                                                YouTubeQueue(
                                                                    randomItem.endpoint ?: WatchEndpoint(videoId = randomItem.id),
                                                                    randomItem.toMediaMetadata(),
                                                                ),
                                                            )
                                                            is AlbumItem -> navController.navigateToAlbum(randomItem)
                                                            is ArtistItem -> navController.navigateToArtist(randomItem)
                                                            is PlaylistItem -> navController.navigateToPlaylistItem(randomItem)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    },
                            ) {
                                if (isRandomizing) {
                                    androidx.compose.material3.CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = if (isNothingHome) NothingRed else MaterialTheme.colorScheme.onSurface,
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(R.drawable.shuffle),
                                        contentDescription = "Shuffle",
                                        tint = if (isNothingHome) NothingRed else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                }

                if (isLoading && homePage?.chips.isNullOrEmpty()) {
                    item(key = "chips_shimmer", contentType = "shimmer") {
                        ShimmerHost(modifier = Modifier.animateItem()) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                repeat(5) {
                                    TextPlaceholder(
                                        height = 30.dp,
                                        shape = RoundedCornerShape(16.dp),
                                        modifier = Modifier.width(72.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                if (isLoading && (quickPicks?.size ?: 0) < 3 && selectedChip == null) {
                    item(key = "quick_picks_shimmer", contentType = "shimmer") {
                        ShimmerHost(modifier = Modifier.animateItem()) {
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                repeat(3) {
                                    Spacer(
                                        modifier = Modifier
                                            .width(260.dp)
                                            .height(290.dp)
                                            .clip(MaterialTheme.shapes.extraLarge)
                                            .background(MaterialTheme.colorScheme.onSurface),
                                    )
                                }
                            }
                        }
                    }
                }
                }

                val visibleSections = if (isOffline) {
                    homeSections.filter {
                        it is HomeSection.SpeedDial ||
                            it is HomeSection.QuickPicks ||
                            it is HomeSection.KeepListening ||
                            it is HomeSection.ForgottenFavorites
                    }
                } else if (selectedChip != null) {
                    homeSections.filterIsInstance<HomeSection.HomePageSection>().ifEmpty { homeSections }
                } else {
                    homeSections
                }

                visibleSections.forEach { section ->
                    when (section) {
                        HomeSection.SpeedDial -> {
                            speedDialItems.takeIf { it.size >= 3 }?.let { items ->
                                item(key = "speed_dial_title", contentType = "section_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.speed_dial),
                                        modifier = Modifier.animateItem(),
                                    )
                                }

                                item(key = "speed_dial_list", contentType = "horizontal_shelf") {
                                    val targetItemSize = 160.dp
                                    val availableWidth = maxWidth - 32.dp
                                    val columns = (availableWidth / targetItemSize).toInt().coerceAtLeast(3)
                                    val maxRows = if (columns >= 6) 1 else if (columns >= 4) 2 else 3
                                    val totalSlotsNeeded = (items.size + 1).coerceAtLeast(1)
                                    val rows = minOf(maxRows, (totalSlotsNeeded + columns - 1) / columns).coerceAtLeast(1)
                                    val itemsPerPage = columns * rows
                                    val itemWidth = availableWidth / columns

                                    val pagerState = rememberPagerState(pageCount = { (totalSlotsNeeded + itemsPerPage - 1) / itemsPerPage })
                                    val currentPageItemCount = if (pagerState.currentPage == 0) {
                                        minOf(totalSlotsNeeded, itemsPerPage)
                                    } else {
                                        val start = (pagerState.currentPage * itemsPerPage - 1).coerceAtLeast(0)
                                        (items.size - start).coerceIn(1, itemsPerPage)
                                    }
                                    val currentPageRows = minOf(maxRows, (currentPageItemCount + columns - 1) / columns).coerceAtLeast(1)

                                    Column(
                                        modifier =
                                            Modifier
                                                .fillMaxWidth(),
                                    ) {
                                        HorizontalPager(
                                            state = pagerState,
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            pageSpacing = 16.dp,
                                            modifier =
                                                Modifier
                                                    .fillMaxWidth()
                                                    .height(itemWidth * currentPageRows),
                                        ) { page ->
                                            val pageStartIndex = if (page == 0) 0 else (page * itemsPerPage - 1).coerceAtLeast(0)
                                            val pageLimit = if (page == 0 && items.size >= itemsPerPage) itemsPerPage - 1 else itemsPerPage
                                            val pageItems = items.drop(pageStartIndex).take(pageLimit)

                                            Column(modifier = Modifier.fillMaxSize()) {
                                                for (row in 0 until currentPageRows) {
                                                    Row(modifier = Modifier.fillMaxWidth()) {
                                                        for (col in 0 until columns) {
                                                            val itemIndex = row * columns + col

                                                            // Place Randomize immediately after the last song when page 0 isn't full.
                                                            val randomizeSlot = if (items.size < itemsPerPage) items.size else itemsPerPage - 1
                                                            val isRandomizeSlot = (page == 0 && itemIndex == randomizeSlot)

                                                            if (isRandomizeSlot) {
                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(itemWidth)
                                                                        .height(itemWidth)
                                                                        .padding(4.dp)
                                                                ) {
                                                                    RandomizeGridItem(
                                                                        isLoading = isRandomizing,
                                                                        onClick = {
                                                                            if (isRandomizing) {
                                                                                randomizeJob?.cancel()
                                                                            } else {
                                                                                randomizeJob = scope.launch {
                                                                                    val randomItem = viewModel.getRandomItem()
                                                                                    if (randomItem != null) {
                                                                                        when (randomItem) {
                                                                                            is SongItem -> playerConnection.playQueue(
                                                                                                YouTubeQueue(
                                                                                                    randomItem.endpoint ?: WatchEndpoint(videoId = randomItem.id),
                                                                                                    randomItem.toMediaMetadata()
                                                                                                )
                                                                                            )
                                                                                            is AlbumItem -> navController.navigateToAlbum(randomItem)
                                                                                            is ArtistItem -> navController.navigateToArtist(randomItem)
                                                                                            is PlaylistItem -> navController.navigateToPlaylistItem(randomItem)
                                                                                        }
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    )
                                                                }
                                                            } else if (itemIndex < pageItems.size) {
                                                                val item = pageItems[itemIndex]
                                                                val isPinned = item.id in pinnedSpeedDialIds

                                                                Box(
                                                                    modifier = Modifier
                                                                        .width(itemWidth)
                                                                        .height(itemWidth)
                                                                        .padding(4.dp)
                                                                ) {
                                                                    SpeedDialGridItem(
                                                                        item = item,
                                                                        isPinned = isPinned,
                                                                        isActive = item.id in listOf(mediaMetadata?.album?.id, mediaMetadata?.id),
                                                                        isPlaying = isPlaying,
                                                                        modifier = Modifier
                                                                            .fillMaxSize()
                                                                            .combinedBounceClick(
                                                                                onClick = {
                                                                                    when (item) {
                                                                                        is SongItem -> if (!isOffline || viewModel.isSongAvailableOffline(item.id)) {
                                                                                            if (isOffline) {
                                                                                                val offlineSong = (downloadedSongs + cachedSongs).firstOrNull { it.id == item.id }
                                                                                                if (offlineSong != null) {
                                                                                                    playSongOfflineAware(offlineSong, item.title, downloadedSongs + cachedSongs)
                                                                                                } else {
                                                                                                    showOfflinePopup()
                                                                                                }
                                                                                            } else {
                                                                                                playerConnection.playQueue(
                                                                                                    YouTubeQueue(
                                                                                                        item.endpoint ?: WatchEndpoint(videoId = item.id),
                                                                                                        item.toMediaMetadata()
                                                                                                    )
                                                                                                )
                                                                                            }
                                                                                        } else {
                                                                                            showOfflinePopup()
                                                                                        }
                                                                                        is AlbumItem -> navController.navigateToAlbum(item)
                                                                                        is ArtistItem -> navController.navigateToArtist(item)

                                                                                        is PlaylistItem -> navController.navigateToPlaylistItem(item)
                                                                                    }
                                                                                },
                                                                                onLongClick = {
                                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                                    menuState.show {
                                                                                        when (item) {
                                                                                            is SongItem -> YouTubeSongMenu(
                                                                                                song = item,
                                                                                                navController = navController,
                                                                                                onDismiss = menuState::dismiss
                                                                                            )
                                                                                            is AlbumItem -> OnlineAlbumMenu(
                                                                                                albumItem = item,
                                                                                                navController = navController,
                                                                                                onDismiss = menuState::dismiss
                                                                                            )
                                                                                            is ArtistItem -> YouTubeArtistMenu(
                                                                                                artist = item,
                                                                                                onDismiss = menuState::dismiss
                                                                                            )
                                                                                            is PlaylistItem -> YouTubePlaylistMenu(
                                                                                                playlist = item,
                                                                                                coroutineScope = scope,
                                                                                                onDismiss = menuState::dismiss
                                                                                            )
                                                                                        }
                                                                                    }
                                                                                }
                                                                            )
                                                                    )
                                                                }
                                                            } else {
                                                                Spacer(modifier = Modifier.width(itemWidth))
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        if (pagerState.pageCount > 1) {
                                            Row(
                                                modifier = Modifier
                                                    .height(24.dp)
                                                    .fillMaxWidth(),
                                                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                repeat(pagerState.pageCount) { iteration ->
                                                    val color = if (pagerState.currentPage == iteration)
                                                        MaterialTheme.colorScheme.primary
                                                    else
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                                    Box(
                                                        modifier = Modifier
                                                            .padding(4.dp)
                                                            .clip(CircleShape)
                                                            .background(color)
                                                            .size(8.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.ChorusCues -> {
                            item(key = "home_chorus_cues_shelf", contentType = "horizontal_shelf") {
                                val hasAlgorithmTaste = (keepListening?.isNotEmpty() == true) ||
                                    (forgottenFavorites?.isNotEmpty() == true) ||
                                    (similarRecommendations?.isNotEmpty() == true) ||
                                    (dailyDiscover?.isNotEmpty() == true)
                                val flowHeader = if (hasAlgorithmTaste) "Your Cues" else "Fresh Cues"
                                val isNothing = MaterialTheme.isNothingTheme
                                val nothingTokens = MaterialTheme.nothing
                                val excludedIds = remember(quickPicks, speedDialItems, mediaMetadata?.id) {
                                    buildSet {
                                        quickPicks?.forEach { add(it.id) }
                                        speedDialItems.forEach { add(it.id) }
                                        mediaMetadata?.id?.let(::add)
                                    }
                                }
                                val excludedArtKeys = remember(quickPicks, speedDialItems) {
                                    buildSet {
                                        quickPicks?.forEach {
                                            pushkar.chorus.music.home.HomeAlgorithm.normalizeArtworkKey(it.thumbnailUrl)?.let(::add)
                                        }
                                        speedDialItems.forEach {
                                            pushkar.chorus.music.home.HomeAlgorithm.normalizeArtworkKey(it.thumbnail)?.let(::add)
                                        }
                                    }
                                }
                                val cueCandidates = remember(
                                    homePage,
                                    similarRecommendations,
                                    dailyDiscover,
                                    forgottenFavorites,
                                    keepListening,
                                    quickPicks,
                                    excludedIds,
                                    excludedArtKeys,
                                ) {
                                    fun pushkar.chorus.music.db.entities.Song.toCueSongItem(): SongItem = SongItem(
                                        id = id,
                                        title = title,
                                        artists = artists.map {
                                            com.music.innertube.models.Artist(name = it.name, id = it.id)
                                        },
                                        album = album?.let {
                                            com.music.innertube.models.Album(name = it.title, id = it.id)
                                        },
                                        duration = song.duration,
                                        thumbnail = thumbnailUrl.orEmpty(),
                                        explicit = song.explicit,
                                    )

                                    val isCueEligible: (SongItem) -> Boolean = { item ->
                                        val artKey = pushkar.chorus.music.home.HomeAlgorithm.normalizeArtworkKey(item.thumbnail)
                                        val itemAlbum = item.album
                                        val hasProperAlbum = itemAlbum != null && itemAlbum.id.isNotBlank() && itemAlbum.name.isNotBlank()
                                        val validMedia = item.isVideoSong || (hasProperAlbum && !item.thumbnail.contains("ytimg.com", ignoreCase = true))
                                        validMedia &&
                                            item.id !in excludedIds &&
                                            (artKey == null || artKey !in excludedArtKeys) &&
                                            pushkar.chorus.music.home.HomeAlgorithm.isOfficialQuickPickTitle(item.title)
                                    }

                                    // Algorithm-first pool combining personalized history + live recommendations + Home.
                                    val pool = buildList {
                                        similarRecommendations.orEmpty()
                                            .flatMap { it.items }
                                            .filterIsInstance<SongItem>()
                                            .forEach(::add)
                                        dailyDiscover.orEmpty()
                                            .mapNotNull { it.recommendation as? SongItem }
                                            .forEach(::add)
                                        homePage?.sections.orEmpty()
                                            .flatMap { it.items }
                                            .filterIsInstance<SongItem>()
                                            .forEach(::add)
                                        forgottenFavorites.orEmpty()
                                            .map { it.toCueSongItem() }
                                            .forEach(::add)
                                        keepListening.orEmpty()
                                            .filterIsInstance<pushkar.chorus.music.db.entities.Song>()
                                            .map { it.toCueSongItem() }
                                            .forEach(::add)
                                    }.distinctBy { it.id }

                                    val strict = pool.filter(isCueEligible)
                                    val nonExcludedOfficial = pool.filter { item ->
                                        item.id !in excludedIds &&
                                            pushkar.chorus.music.home.HomeAlgorithm.isOfficialQuickPickTitle(item.title)
                                    }
                                    val nonExcludedAny = pool.filter { it.id !in excludedIds }

                                    when {
                                        strict.isNotEmpty() -> strict.take(12)
                                        nonExcludedOfficial.isNotEmpty() -> nonExcludedOfficial.take(12)
                                        nonExcludedAny.isNotEmpty() -> nonExcludedAny.take(12)
                                        pool.isNotEmpty() -> pool.take(12)
                                        else -> quickPicks.orEmpty()
                                            .distinctBy { it.id }
                                            .take(12)
                                            .map { it.toCueSongItem() }
                                    }
                                }

                                if (cueCandidates.isNotEmpty()) {
                                    val homeContext = LocalContext.current
                                    val jamStateHome by com.music.chorus.sync.ChorusSyncManager.ltState.collectAsState()
                                    val inJammingRoomHome = jamStateHome.role != pushkar.chorus.music.sync.LtRole.NONE &&
                                        !jamStateHome.roomCode.isNullOrBlank()
                                    val blockedCueToast: () -> Unit = {
                                        android.widget.Toast.makeText(
                                            homeContext,
                                            "Leave the Jamming room first to open Chorus Cues",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                    }
                                    val openCuesFrom: (SongItem?) -> Unit = { tappedSong ->
                                        if (inJammingRoomHome) {
                                            blockedCueToast()
                                        } else {
                                            val orderedSongs = if (tappedSong != null) {
                                                listOf(tappedSong) + cueCandidates.filterNot { it.id == tappedSong.id }
                                            } else {
                                                cueCandidates
                                            }
                                            val seededItems = orderedSongs.map { candidate ->
                                                pushkar.chorus.music.ChorusCues.ChorusCuesItem(
                                                    song = candidate,
                                                    source = pushkar.chorus.music.ChorusCues.ChorusCuesSource.CATALOG,
                                                )
                                            }
                                            pushkar.chorus.music.ChorusCues.ChorusCuesSession.startDiscovery(
                                                header = flowHeader,
                                                excludedIds = excludedIds,
                                                excludedArtworkKeys = excludedArtKeys,
                                                initialItems = seededItems,
                                            )
                                            navController.navigate("chorus_cues")
                                        }
                                    }
                                    val openCues: () -> Unit = { openCuesFrom(null) }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 8.dp)
                                            .graphicsLayer { alpha = if (inJammingRoomHome) 0.45f else 1f },
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.ic_chorus_cues),
                                                contentDescription = null,
                                                tint = if (isNothing) nothingTokens.accentRed else MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(22.dp),
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = if (isNothing) flowHeader.uppercase() else flowHeader,
                                                    style = MaterialTheme.typography.titleLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                if (inJammingRoomHome) {
                                                    Text(
                                                        text = "Leave Jam room to use Cues",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    )
                                                }
                                            }
                                            Text(
                                                text = "See all",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.clickable(
                                                    enabled = !inJammingRoomHome,
                                                    onClick = openCues,
                                                ),
                                            )
                                        }
                                        LazyRow(
                                            contentPadding = PaddingValues(horizontal = 16.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            items(cueCandidates, key = { "cue_${it.id}" }) { song ->
                                                val localSong by database.song(song.id).collectAsState(initial = null)
                                                val isLiked = localSong?.song?.liked == true
                                                val cardShape = RoundedCornerShape(if (isNothing) 16.dp else 20.dp)
                                                Box(
                                                    modifier = Modifier
                                                        .width(148.dp)
                                                        .height(220.dp)
                                                        .clip(cardShape)
                                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                        .border(
                                                            1.dp,
                                                            if (isNothing) nothingTokens.border else Color.White.copy(alpha = 0.12f),
                                                            cardShape,
                                                        )
                                                        .clickable { openCuesFrom(song) },
                                                ) {
                                                    AsyncImage(
                                                        model = ImageRequest.Builder(LocalContext.current)
                                                            .data(song.thumbnail.replace(Regex("=w\\d+-h\\d+"), "=w544-h544"))
                                                            .size(544, 544)
                                                            .memoryCachePolicy(CachePolicy.ENABLED)
                                                            .diskCachePolicy(CachePolicy.ENABLED)
                                                            .crossfade(true)
                                                            .build(),
                                                        contentDescription = null,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize(),
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(
                                                                Brush.verticalGradient(
                                                                    0.0f to Color.Transparent,
                                                                    0.52f to Color.Black.copy(alpha = 0.15f),
                                                                    1.0f to Color.Black.copy(alpha = 0.82f),
                                                                )
                                                            ),
                                                    )
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .align(Alignment.TopStart)
                                                            .padding(10.dp)
                                                            .size(26.dp)
                                                            .clip(CircleShape)
                                                            .background(Color.Black.copy(alpha = 0.45f)),
                                                    ) {
                                                        Icon(
                                                            painter = painterResource(R.drawable.ic_chorus_cues),
                                                            contentDescription = null,
                                                            tint = Color.White,
                                                            modifier = Modifier.size(15.dp),
                                                        )
                                                    }
                                                    if (isLiked) {
                                                        Box(
                                                            contentAlignment = Alignment.Center,
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(8.dp)
                                                                .size(28.dp)
                                                                .clip(CircleShape)
                                                                .background(Color.Black.copy(alpha = 0.42f)),
                                                        ) {
                                                            Icon(
                                                                painter = painterResource(R.drawable.favorite),
                                                                contentDescription = null,
                                                                tint = if (isNothing) nothingTokens.accentRed else Color(0xFFF91880),
                                                                modifier = Modifier.size(16.dp),
                                                            )
                                                        }
                                                    }
                                                    Column(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomStart)
                                                            .padding(12.dp),
                                                    ) {
                                                        Text(
                                                            text = song.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color.White,
                                                            maxLines = 2,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                        Text(
                                                            text = song.artists.joinToString { it.name },
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = Color.White.copy(alpha = 0.72f),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.QuickPicks -> {
                            quickPicks?.takeIf { it.size >= 3 }?.let { quickPicks ->

                                item(key = "quick_picks_list", contentType = "horizontal_shelf") {
                                    val distinctQuickPicks = quickPicks.distinctBy { it.id }
                                    if (distinctQuickPicks.isNotEmpty()) {
                                        val itemCount = distinctQuickPicks.size
                                        val virtualCount = if (itemCount > 1) 10_000 else itemCount
                                        val initialPage = remember(distinctQuickPicks) {
                                            if (itemCount > 1) (virtualCount / 2) - ((virtualCount / 2) % itemCount) else 0
                                        }
                                        val pagerState = rememberPagerState(
                                            initialPage = initialPage,
                                            pageCount = { virtualCount }
                                        )

                                        LaunchedEffect(pagerState, autoSlideQuickPicks, itemCount) {
                                            if (!autoSlideQuickPicks || itemCount <= 1) return@LaunchedEffect
                                            while (true) {
                                                delay(4000L)
                                                if (pagerState.isScrollInProgress) {
                                                    snapshotFlow { pagerState.isScrollInProgress }
                                                        .filter { !it }
                                                        .first()
                                                    delay(4000L)
                                                }
                                                pagerState.animateScrollToPage(
                                                    page = pagerState.currentPage + 1,
                                                    animationSpec = tween(
                                                        durationMillis = if (ChorusMotion.isThermalSafe) 420 else 720,
                                                        easing = ChorusMotion.EaseGlide,
                                                    )
                                                )
                                            }
                                        }

                                        HorizontalPager(
                                            state = pagerState,
                                            contentPadding = PaddingValues(horizontal = 64.dp),
                                            pageSpacing = 16.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(290.dp)
                                        ) { index ->
                                            val pageOffset = (pagerState.currentPage - index) + pagerState.currentPageOffsetFraction
                                            val scale = androidx.compose.ui.util.lerp(
                                                start = 0.85f,
                                                stop = 1f,
                                                fraction = 1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                                            )
                                            val alpha = androidx.compose.ui.util.lerp(
                                                start = 0.5f,
                                                stop = 1f,
                                                fraction = 1f - kotlin.math.abs(pageOffset).coerceIn(0f, 1f)
                                            )

                                            val originalSong = distinctQuickPicks[index % itemCount]
                                        val localSong by database.song(originalSong.id)
                                            .collectAsState(initial = null)
                                        val song = localSong ?: originalSong
                                        val isActive = song.id == mediaMetadata?.id

                                        Box(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .graphicsLayer {
                                                    scaleX = scale
                                                    scaleY = scale
                                                    this.alpha = alpha
                                                }
                                                .clip(MaterialTheme.shapes.extraLarge)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .border(
                                                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                    MaterialTheme.shapes.extraLarge
                                                )
                                                .focusable()
                                                .combinedBounceClick(
                                                    onClick = {
                                                        if (isActive) {
                                                            playerConnection.togglePlayPause()
                                                        } else {
                                                            playSongOfflineAware(song, "Quick Picks", distinctQuickPicks)
                                                        }
                                                    },
                                                    onLongClick = {
                                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        menuState.show {
                                                            SongMenu(
                                                                originalSong = song,
                                                                navController = navController,
                                                                onDismiss = menuState::dismiss
                                                            )
                                                        }
                                                    }
                                                )
                                        ) {
                                            AsyncImage(
                                                model = coil3.request.ImageRequest.Builder(LocalContext.current)
                                                    .data(song.thumbnailUrl?.replace(Regex("=w\\d+-h\\d+"), "=w544-h544"))
                                                    .size(544, 544)
                                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                                    .diskCachePolicy(CachePolicy.ENABLED)
                                                    .crossfade(true)
                                                    .build(),
                                                contentDescription = null,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.fillMaxSize()
                                            )

                                            Box(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .background(
                                                        Brush.verticalGradient(
                                                            colors = listOf(
                                                                Color.Transparent,
                                                                Color.Transparent,
                                                                Color.Black.copy(alpha = 0.7f)
                                                            )
                                                        )
                                                    )
                                            )

                                            if (isActive && isPlaying) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(12.dp)
                                                        .size(32.dp)
                                                        .background(
                                                            MaterialTheme.colorScheme.primary,
                                                            CircleShape
                                                        ),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        painter = painterResource(R.drawable.volume_up),
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onPrimary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }

                                            Column(
                                                modifier = Modifier
                                                    .align(Alignment.BottomStart)
                                                    .padding(16.dp)
                                            ) {
                                                Text(
                                                    text = song.title,
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = song.artists.joinToString { it.name },
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = Color.White.copy(alpha = 0.7f),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                                }
                            }
                        }
                        HomeSection.FromTheCommunity -> {
                            communityPlaylists?.takeIf { it.isNotEmpty() }?.let { playlists ->
                                item(key = "community_playlists_title", contentType = "section_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.from_the_community),
                                        modifier = Modifier.animateItem(),
                                    )
                                }

                                item(key = "community_playlists_content", contentType = "horizontal_shelf") {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        modifier = Modifier.animateItem(),
                                    ) {
                                        items(playlists, key = { it.playlist.id }) { item ->
                                            CommunityPlaylistCard(
                                                item = item,
                                                onClick = {
                                                    navController.navigateToPlaylistItem(item.playlist)
                                                },
                                                onSongClick = { song ->
                                                    playerConnection.playQueue(
                                                        YouTubeQueue(
                                                            song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                            song.toMediaMetadata()
                                                        )
                                                    )
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.DailyDiscover -> {
                            dailyDiscover?.takeIf { it.isNotEmpty() }?.let { discoverList ->

                                item(key = "daily_discover_title", contentType = "section_title") {
                                    val title = stringResource(R.string.your_daily_discover)
                                    NavigationTitle(
                                        title = title,
                                        modifier = Modifier.animateItem(),
                                        onPlayAllClick = {
                                            val queueItems = discoverList.mapNotNull {
                                                (it.recommendation as? SongItem)?.toMediaMetadata()
                                            }

                                            if (queueItems.isNotEmpty()) {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = title,
                                                        items = queueItems.map { it.toMediaItem() }
                                                    )
                                                )
                                            }
                                        }
                                    )
                                }
                                item(key = "daily_discover_content", contentType = "horizontal_shelf") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(340.dp)
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        val carouselState = rememberCarouselState { discoverList.size }
                                        HorizontalMultiBrowseCarousel(
                                            state = carouselState,
                                            preferredItemWidth = 320.dp,
                                            itemSpacing = 16.dp,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(320.dp)
                                        ) { i ->
                                            val item = discoverList[i]
                                            DailyDiscoverCard(
                                                dailyDiscover = item,
                                                onClick = {
                                                    val song = item.recommendation as? SongItem
                                                    val mediaMetadata = song?.toMediaMetadata()
                                                    if (mediaMetadata != null) {
                                                        playerConnection.playQueue(
                                                            YouTubeQueue(
                                                                song.endpoint ?: WatchEndpoint(videoId = song.id),
                                                                mediaMetadata
                                                            )
                                                        )
                                                    }
                                                },
                                                navController = navController,
                                                modifier = Modifier.maskClip(MaterialTheme.shapes.extraLarge)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.KeepListening -> {
                            keepListening?.takeIf { it.isNotEmpty() }?.let { keepListening ->
                                item(key = "keep_listening_title", contentType = "section_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.keep_listening),
                                        modifier = Modifier.animateItem(),
                                    )
                                }

                                item(key = "keep_listening_list", contentType = "horizontal_shelf") {
                                    val rows = if (keepListening.size > 6) 2 else 1
                                    LazyHorizontalGrid(
                                        state = rememberLazyGridState(),
                                        rows = GridCells.Fixed(rows),
                                        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                            .asPaddingValues(),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height((currentGridHeight + run {
                                                val density = LocalDensity.current
                                                MaterialTheme.typography.bodyLarge.lineHeightDp(density) * 2 +
                                                    MaterialTheme.typography.bodyMedium.lineHeightDp(density) * 2
                                            }) * rows)
                                    ) {
                                        items(keepListening, key = { it.id }) {
                                            localGridItem(it)
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.AccountPlaylists -> {
                            accountPlaylists?.takeIf { it.isNotEmpty() }?.let { accountPlaylists ->
                                item(key = "account_playlists_title", contentType = "section_title") {
                                    NavigationTitle(
                                        label = stringResource(R.string.your_youtube_playlists),
                                        title = accountName,
                                        modifier = Modifier.animateItem(),
                                        thumbnail = {
                                            if (url != null) {
                                                AsyncImage(
                                                    model = ImageRequest.Builder(LocalContext.current)
                                                        .data(url)
                                                        .diskCachePolicy(CachePolicy.ENABLED)
                                                        .diskCacheKey(url)
                                                        .crossfade(false)
                                                        .build(),
                                                    placeholder = painterResource(id = R.drawable.person),
                                                    error = painterResource(id = R.drawable.person),
                                                    contentDescription = null,
                                                    contentScale = ContentScale.FillWidth,
                                                    modifier = Modifier
                                                        .width(ListThumbnailSize)
                                                        .wrapContentHeight()
                                                        .clip(CircleShape)
                                                )
                                            } else {
                                                Icon(
                                                    painter = painterResource(id = R.drawable.person),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(ListThumbnailSize)
                                                )
                                            }
                                        },
                                        onClick = {
                                            navController.navigate("account")
                                        },
                                    )
                                }

                                item(key = "account_playlists_list", contentType = "horizontal_shelf") {
                                    LazyRow(
                                        contentPadding = WindowInsets.systemBars
                                            .only(WindowInsetsSides.Horizontal)
                                            .asPaddingValues(),
                                    ) {
                                        items(
                                            items = accountPlaylists.distinctBy { it.id },
                                            key = { it.id },
                                        ) { item ->
                                            ytGridItem(item)
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.ForgottenFavorites -> {
                            forgottenFavorites?.takeIf { it.isNotEmpty() }?.let { forgottenFavorites ->
                                item(key = "forgotten_favorites_title", contentType = "section_title") {
                                    val forgottenFavoritesTitle = stringResource(R.string.forgotten_favorites)
                                    NavigationTitle(
                                        title = forgottenFavoritesTitle,
                                        modifier = Modifier.animateItem(),
                                        onPlayAllClick = {
                                            playerConnection.playQueue(
                                                ListQueue(
                                                    title = forgottenFavoritesTitle,
                                                    items = forgottenFavorites.distinctBy { it.id }.map { it.toMediaItem() }
                                                )
                                            )
                                        }
                                    )
                                }

                                item(key = "forgotten_favorites_list", contentType = "horizontal_shelf") {

                                    val rows = min(4, forgottenFavorites.size)
                                    LazyHorizontalGrid(
                                        state = forgottenFavoritesLazyGridState,
                                        rows = GridCells.Fixed(rows),
                                        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                            .asPaddingValues(),
                                        flingBehavior = rememberSnapFlingBehavior(
                                            forgottenFavoritesSnapLayoutInfoProvider
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(ListItemHeight * rows)
                                    ) {
                                        itemsIndexed(
                                            items = forgottenFavorites.distinctBy { it.id },
                                            key = { _, it -> it.id }
                                        ) { index, originalSong ->
                                            val song by database.song(originalSong.id)
                                                .collectAsState(initial = originalSong)

                                            SongListItem(
                                                song = song!!,
                                                showInLibraryIcon = true,
                                                isActive = song!!.id == mediaMetadata?.id,
                                                isPlaying = isPlaying,
                                                isSwipeable = false,
                                                shape = listItemShape(index = index % rows, count = rows),
                                                trailingContent = {
                                                    IconButton(
                                                        onClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            menuState.show {
                                                                SongMenu(
                                                                    originalSong = song!!,
                                                                    navController = navController,
                                                                    onDismiss = menuState::dismiss
                                                                )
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
                                                    .width(horizontalLazyGridItemWidth)
                                                    .combinedBounceClick(
                                                        onClick = {
                                                            if (song!!.id == mediaMetadata?.id) {
                                                                playerConnection.togglePlayPause()
                                                            } else {
                                                                playSongOfflineAware(song!!, context.getString(R.string.forgotten_favorites), forgottenFavorites)
                                                            }
                                                        },
                                                        onLongClick = {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                            menuState.show {
                                                                SongMenu(
                                                                    originalSong = song!!,
                                                                    navController = navController,
                                                                    onDismiss = menuState::dismiss
                                                                )
                                                            }
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        is HomeSection.SimilarRecommendation -> {
                            val recommendation = similarRecommendations?.getOrNull(section.index)
                            recommendation?.let {
                                item(key = "similar_to_title_${section.index}", contentType = "section_title") {
                                    NavigationTitle(
                                        label = stringResource(R.string.similar_to),
                                        title = recommendation.title.title,
                                        modifier = Modifier.animateItem(),
                                        thumbnail = recommendation.title.thumbnailUrl?.let { thumbnailUrl ->
                                            {
                                                val shape = RoundedCornerShape(ThumbnailCornerRadius)
                                                AsyncImage(
                                                    model = thumbnailUrl,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .size(ListThumbnailSize)
                                                        .clip(shape)
                                                )
                                            }
                                        },
                                        onClick = {
                                            when (recommendation.title) {
                                                is Song -> recommendation.title.album?.id?.let { navController.navigateToAlbum(it) }
                                                is Album -> navController.navigateToAlbum(recommendation.title.id)
                                                is Artist -> navController.navigateToArtist(recommendation.title.id)
                                                is Playlist -> {}
                                            }
                                        },
                                    )
                                }

                                item(key = "similar_to_list_${section.index}") {
                                    LazyRow(
                                        contentPadding = WindowInsets.systemBars
                                            .only(WindowInsetsSides.Horizontal)
                                            .asPaddingValues(),
                                    ) {
                                        items(recommendation.items, key = { it.id }) { item ->
                                            ytGridItem(item)
                                        }
                                    }
                                }
                            }
                        }
                        is HomeSection.HomePageSection -> {
                            val sectionData = homePage?.sections?.getOrNull(section.index)
                            sectionData?.let {

                                val sectionSongs = sectionData.items.filterIsInstance<SongItem>()
                                val hasPlayableSongs = sectionSongs.isNotEmpty()

                                val isSongsOnlySection = sectionData.items.isNotEmpty() &&
                                        sectionData.items.all { it is SongItem }

                                item(key = "home_section_title_${section.index}", contentType = "section_title") {
                                    NavigationTitle(
                                        title = sectionData.title,
                                        label = sectionData.label,
                                        modifier = Modifier.animateItem(),
                                        thumbnail = sectionData.thumbnail?.let { thumbnailUrl ->
                                            {
                                                val shape = RoundedCornerShape(ThumbnailCornerRadius)
                                                AsyncImage(
                                                    model = thumbnailUrl,
                                                    contentDescription = null,
                                                    modifier = Modifier
                                                        .size(ListThumbnailSize)
                                                        .clip(shape)
                                                )
                                            }
                                        },
                                        onClick = sectionData.endpoint?.let { endpoint ->
                                            {
                                                when {
                                                    endpoint.browseId == "FEmusic_moods_and_genres" ->
                                                        navController.navigate("mood_and_genres")
                                                    endpoint.params != null ->
                                                        navController.navigate("youtube_browse/${endpoint.browseId}?params=${endpoint.params}")
                                                    else ->
                                                        navController.navigate("browse/${endpoint.browseId}")
                                                }
                                            }
                                        },
                                        onPlayAllClick = if (hasPlayableSongs) {
                                            {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = sectionData.title,
                                                        items = sectionSongs.map { it.toMediaMetadata().toMediaItem() }
                                                    )
                                                )
                                            }
                                        } else null,
                                    )
                                }

                                if (isSongsOnlySection) {

                                    item(key = "home_section_list_${section.index}") {
                                        LazyHorizontalGrid(
                                            state = rememberLazyGridState(),
                                            rows = GridCells.Fixed(4),
                                            contentPadding = WindowInsets.systemBars
                                                .only(WindowInsetsSides.Horizontal)
                                                .asPaddingValues(),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(ListItemHeight * 4)
                                        ) {
                                            itemsIndexed(
                                                items = sectionSongs.distinctBy { it.id },
                                                key = { _, it -> it.id }
                                            ) { index, song ->
                                                YouTubeListItem(
                                                    item = song,
                                                    isActive = song.id == mediaMetadata?.id,
                                                    isPlaying = isPlaying,
                                                    isSwipeable = false,
                                                    shape = listItemShape(index = index % 4, count = 4),
                                                    trailingContent = {
                                                        IconButton(
                                                            onClick = {
                                                                menuState.show {
                                                                    YouTubeSongMenu(
                                                                        song = song,
                                                                        navController = navController,
                                                                        onDismiss = menuState::dismiss
                                                                    )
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
                                                        .width(horizontalLazyGridItemWidth)
                                                        .combinedBounceClick(
                                                            onClick = {
                                                                if (song.id == mediaMetadata?.id) {
                                                                    playerConnection.togglePlayPause()
                                                                } else {
                                                                    playerConnection.playQueue(
                                                                        YouTubeQueue.radio(song.toMediaMetadata())
                                                                    )
                                                                }
                                                            },
                                                            onLongClick = {
                                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                menuState.show {
                                                                    YouTubeSongMenu(
                                                                        song = song,
                                                                        navController = navController,
                                                                        onDismiss = menuState::dismiss
                                                                    )
                                                                }
                                                            }
                                                        )
                                                )
                                            }
                                        }
                                    }
                                } else {

                                    item(key = "home_section_list_${section.index}") {
                                        LazyRow(
                                            contentPadding = WindowInsets.systemBars
                                                .only(WindowInsetsSides.Horizontal)
                                                .asPaddingValues(),
                                        ) {
                                            items(sectionData.items, key = { it.id }) { item ->
                                                ytGridItem(item)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        HomeSection.MoodAndGenres -> {
                            explorePage?.moodAndGenres?.let { moodAndGenres ->
                                item(key = "mood_and_genres_title", contentType = "section_title") {
                                    NavigationTitle(
                                        title = stringResource(R.string.mood_and_genres),
                                        modifier = Modifier.animateItem(),
                                        onClick = {
                                            navController.navigate("mood_and_genres")
                                        },
                                    )
                                }
                                item(key = "mood_and_genres_list", contentType = "horizontal_shelf") {
                                    LazyHorizontalGrid(
                                        rows = GridCells.Fixed(4),
                                        contentPadding = PaddingValues(6.dp),
                                        modifier = Modifier
                                            .animateItem()
                                            .height((MoodAndGenresButtonHeight + 12.dp) * 4 + 12.dp)
                                    ) {
                                        items(moodAndGenres.distinctBy { it.title }, key = { it.title }) { mood ->
                                            val isNothingMood = MaterialTheme.isNothingTheme
                                            val moodTokens = MaterialTheme.nothing
                                            if (isNothingMood) {
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = moodTokens.surface1,
                                                    border = BorderStroke(moodTokens.borderWidth, moodTokens.border),
                                                    modifier = Modifier
                                                        .padding(6.dp)
                                                        .width(180.dp)
                                                        .height(MoodAndGenresButtonHeight)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .clickable {
                                                            navController.navigate("youtube_browse/${mood.endpoint.browseId}?params=${mood.endpoint.params}")
                                                        },
                                                ) {
                                                    Box(modifier = Modifier.fillMaxSize()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(8.dp)
                                                                .size(5.dp)
                                                                .clip(CircleShape)
                                                                .background(moodTokens.accentRed),
                                                        )
                                                        Text(
                                                            text = mood.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = moodTokens.textPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .align(Alignment.Center)
                                                                .padding(horizontal = 14.dp),
                                                        )
                                                    }
                                                }
                                            } else {
                                                val moodScheme = MaterialTheme.colorScheme
                                                val moodHash = kotlin.math.abs(mood.title.hashCode())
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
                                                val moodBrush = Brush.linearGradient(
                                                    colors = listOf(
                                                        androidx.compose.ui.graphics.lerp(moodScheme.surfaceContainerHigh, moodAccent, 0.40f),
                                                        androidx.compose.ui.graphics.lerp(moodScheme.surfaceContainer, moodSecondary, 0.24f),
                                                    ),
                                                )
                                                Surface(
                                                    shape = RoundedCornerShape(16.dp),
                                                    color = Color.Transparent,
                                                    border = BorderStroke(
                                                        1.dp,
                                                        moodAccent.copy(alpha = 0.30f),
                                                    ),
                                                    modifier = Modifier
                                                        .padding(6.dp)
                                                        .width(180.dp)
                                                        .height(MoodAndGenresButtonHeight)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(moodBrush)
                                                        .clickable {
                                                            navController.navigate("youtube_browse/${mood.endpoint.browseId}?params=${mood.endpoint.params}")
                                                        },
                                                ) {
                                                    Box(modifier = Modifier.fillMaxSize()) {
                                                        Box(
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .padding(10.dp)
                                                                .size(6.dp)
                                                                .clip(CircleShape)
                                                                .background(moodAccent.copy(alpha = 0.85f)),
                                                        )
                                                        Text(
                                                            text = mood.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = MaterialTheme.colorScheme.onSurface,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis,
                                                            modifier = Modifier
                                                                .align(Alignment.CenterStart)
                                                                .padding(start = 14.dp, end = 24.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                        }
                    }
                }

                if (isLoading || homePage?.continuation != null && homePage?.sections?.isNotEmpty() == true) {
                    item(key = "loading_shimmer", contentType = "shimmer") {
                        ShimmerHost(modifier = Modifier.animateItem()) {
                            // Keep Listening / Album shelf skeleton
                            TextPlaceholder(
                                height = 22.dp,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .width(160.dp),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                repeat(3) {
                                    GridItemPlaceHolder(
                                        modifier = Modifier.weight(1f),
                                        fillMaxWidth = true,
                                    )
                                }
                            }

                            Spacer(Modifier.height(14.dp))

                            // Quick Picks / Song rows skeleton
                            TextPlaceholder(
                                height = 22.dp,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .width(180.dp),
                            )
                            repeat(4) {
                                pushkar.chorus.music.ui.component.shimmer.ListItemPlaceHolder()
                            }

                            Spacer(Modifier.height(14.dp))

                            // Daily Discover / Community cards skeleton
                            TextPlaceholder(
                                height = 22.dp,
                                modifier = Modifier
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .width(150.dp),
                            )
                            Row(
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                repeat(3) {
                                    Spacer(
                                        modifier = Modifier
                                            .width(220.dp)
                                            .height(180.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(MaterialTheme.colorScheme.onSurface)
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(modifier = Modifier.height(30.dp))
                }
            }

        }
    }
}
