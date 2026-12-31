package pushkar.chorus.music.ui.screens.artist
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEach
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.ShowArtistDescriptionKey
import pushkar.chorus.music.constants.ShowArtistSubscriberCountKey
import pushkar.chorus.music.constants.ShowMonthlyListenersKey
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.queues.ArtistTopSongsQueue
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.screens.NetworkReload
import pushkar.chorus.music.ui.component.AlbumGridItem
import pushkar.chorus.music.ui.component.ExpandableText
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.component.HideOnScrollFAB
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.LinkSegment
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.NavigationTitle
import pushkar.chorus.music.ui.component.SongListItem
import pushkar.chorus.music.ui.component.YouTubeGridItem
import pushkar.chorus.music.ui.component.YouTubeListItem
import pushkar.chorus.music.ui.component.shimmer.ButtonPlaceholder
import pushkar.chorus.music.ui.component.shimmer.ListItemPlaceHolder
import pushkar.chorus.music.ui.component.shimmer.ShimmerHost
import pushkar.chorus.music.ui.component.shimmer.TextPlaceholder
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarActionGroup
import pushkar.chorus.music.ui.component.TopBarActionGroupItem
import pushkar.chorus.music.ui.component.TopBarIconButton
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.SongMenu
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.menu.YouTubeArtistMenu
import pushkar.chorus.music.ui.menu.YouTubePlaylistMenu
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.utils.fadingEdge
import pushkar.chorus.music.ui.utils.isScrollingUp
import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.ArtistViewModel
import pushkar.chorus.music.viewmodels.HiltArtistViewModel
import com.valentinilk.shimmer.shimmer
import pushkar.chorus.music.artistvideo.ArtistVideo
import pushkar.chorus.music.constants.ShowArtistVideoKey
import pushkar.chorus.music.constants.ShowArtistBackgroundVideoKey
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.motionart.AppleMusicArtistBackgroundProvider
import pushkar.chorus.music.ui.component.artist.ArtistHero

@Composable
fun ArtistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: ArtistViewModel = hiltViewModel<HiltArtistViewModel>(),
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return
    val isGuest = false
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val artistPage = viewModel.artistPage
    val libraryArtist by viewModel.libraryArtist.collectAsState()
    val librarySongs by viewModel.librarySongs.collectAsState()
    val libraryAlbums by viewModel.libraryAlbums.collectAsState()
    val artistVideoUrl by viewModel.artistVideoUrl.collectAsState()
    val artistVideoSong by viewModel.artistVideoSong.collectAsState()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val showArtistDescription by rememberPreference(key = ShowArtistDescriptionKey, defaultValue = true)
    val showArtistSubscriberCount by rememberPreference(key = ShowArtistSubscriberCountKey, defaultValue = true)
    val showMonthlyListeners by rememberPreference(key = ShowMonthlyListenersKey, defaultValue = true)
    val dataSaverEnabled by rememberPreference(
        key = pushkar.chorus.music.constants.DataSaverEnabledKey,
        defaultValue = false
    )
    val showArtistVideoPref by rememberPreference(key = ShowArtistVideoKey, defaultValue = true)
    val showArtistVideo = if (dataSaverEnabled) false else showArtistVideoPref
    val showArtistBackgroundVideoPref by rememberPreference(key = ShowArtistBackgroundVideoKey, defaultValue = true)
    val showArtistBackgroundVideo = if (dataSaverEnabled) false else showArtistBackgroundVideoPref

    val lazyListState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    var showLocal by rememberSaveable { mutableStateOf(false) }
    val density = LocalDensity.current

    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val headerOffset = with(density) {
        -(systemBarsTopPadding + AppBarHeight).roundToPx()
    }

    val transparentAppBar by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset < 100
        }
    }

    LaunchedEffect(libraryArtist) {

        showLocal = libraryArtist?.artist?.isLocal == true
    }

    NetworkReload(
        onReload = viewModel::refresh
    )

    val hazeState = remember { HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        val onPlayAllClick: () -> Unit = {
            if (showLocal) {
                if (librarySongs.isNotEmpty()) {
                    playerConnection.playQueue(
                        ListQueue(
                            title = libraryArtist?.artist?.name ?: "Unknown Artist",
                            items = librarySongs.map { it.toMediaItem() }
                        )
                    )
                }
            } else if (artistPage != null) {
                val songSection = artistPage.sections.find { section ->
                    (section.items.firstOrNull() as? SongItem)?.album != null
                }

                val moreEndpoint = songSection?.moreEndpoint
                if (moreEndpoint != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        val result = YouTube.artistItems(moreEndpoint).getOrNull()
                        withContext(Dispatchers.Main) {
                            if (result != null && result.items.isNotEmpty()) {
                                val songs = result.items.filterIsInstance<SongItem>().map { it.toMediaItem() }
                                playerConnection.playQueue(
                                    ArtistTopSongsQueue(
                                        title = artistPage.artist.title,
                                        topSongs = songs,
                                        startIndex = 0,
                                    )
                                )
                            } else {
                                val songs =
                                    songSection.items.filterIsInstance<SongItem>().map { it.toMediaItem() }
                                if (songs.isNotEmpty()) {
                                    playerConnection.playQueue(
                                        ArtistTopSongsQueue(
                                            title = artistPage.artist.title,
                                            topSongs = songs,
                                            startIndex = 0,
                                        )
                                    )
                                }
                            }
                        }
                    }
                } else if (songSection != null) {
                    val songs = songSection.items.filterIsInstance<SongItem>().map { it.toMediaItem() }
                    playerConnection.playQueue(
                        ArtistTopSongsQueue(
                            title = artistPage.artist.title,
                            topSongs = songs,
                            startIndex = 0,
                        )
                    )
                } else {
                    val shuffleEndpoint = artistPage.artist.shuffleEndpoint
                    if (shuffleEndpoint != null) {
                        val endpoint = if (shuffleEndpoint.playlistId != null) {
                            WatchEndpoint(
                                playlistId = shuffleEndpoint.playlistId,
                                params = null,
                                videoId = null
                            )
                        } else {
                            shuffleEndpoint
                        }
                        playerConnection.playQueue(YouTubeQueue(endpoint))
                    }
                }
            }
        }

        val heroThumbnail = artistPage?.artist?.thumbnail?.takeIf { it.isNotBlank() }
            ?: libraryArtist?.artist?.thumbnailUrl?.takeIf { it.isNotBlank() }
        val isAtHeroTop by remember {
            androidx.compose.runtime.derivedStateOf {
                lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
            }
        }
        val baseInsets = LocalPlayerAwareWindowInsets.current
            .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            .asPaddingValues()
        val isRefreshing by viewModel.isRefreshing.collectAsState()
        val pullRefreshState = androidx.compose.material3.pulltorefresh.rememberPullToRefreshState()
        pushkar.chorus.music.BindTopRefreshOverlay(pullRefreshState = pullRefreshState, isRefreshing = isRefreshing)

        androidx.compose.material3.pulltorefresh.PullToRefreshBox(
            state = pullRefreshState,
            isRefreshing = isRefreshing,
            onRefresh = viewModel::refresh,
            indicator = {},
        ) {
        Box(modifier = Modifier.fillMaxSize().hazeSource(state = hazeState)) {
            if (heroThumbnail != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(statusBarTop + AppBarHeight + 210.dp)
                        .clipToBounds()
                        .graphicsLayer {
                            alpha = if (lazyListState.firstVisibleItemIndex > 0) {
                                0f
                            } else {
                                (1f - lazyListState.firstVisibleItemScrollOffset / 360f).coerceIn(0f, 1f)
                            }
                        }
                ) {
                    val hasWashBackdrop = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null &&
                        !MaterialTheme.isNothingTheme
                    AsyncImage(
                        model = heroThumbnail.resize(128, 128),
                        contentDescription = null,
                        contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        alignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Auto }
                            .blur(24.dp)
                            .fadingEdge(top = 0.dp, bottom = 180.dp)
                    )
                    if (!hasWashBackdrop) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.72f to Color.Transparent,
                                        1f to pushkar.chorus.music.ui.theme.pageContainerColor(),
                                    )
                                )
                        )
                    }
                }
            }

            LazyColumn(
                state = lazyListState,
                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                    start = baseInsets.calculateLeftPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
                    top = 0.dp,
                    end = baseInsets.calculateRightPadding(androidx.compose.ui.platform.LocalLayoutDirection.current),
                    bottom = baseInsets.calculateBottomPadding(),
                ),
            ) {
            if (artistPage == null && !showLocal) {
                item(key = "shimmer") {
                    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
                    val isLandscapePhone = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 600
                    val isTablet = configuration.screenWidthDp > 600
                    val artSizeDp = when {
                        isLandscapePhone -> 190.dp
                        isTablet -> 300.dp
                        else -> configuration.screenWidthDp.dp
                    }
                    val heroSeed = remember(viewModel.artistId) {
                        pushkar.chorus.music.ui.utils.PageHeroSeedStore.get(viewModel.artistId)
                    }
                    if (heroSeed != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(artSizeDp),
                        ) {
                            if (!heroSeed.thumbnailUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = heroSeed.thumbnailUrl,
                                    contentDescription = heroSeed.title,
                                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .fadingEdge(top = 0.dp, bottom = 160.dp),
                                )
                            } else {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .fadingEdge(top = 0.dp, bottom = 160.dp),
                                )
                            }
                            if (!heroSeed.title.isNullOrBlank()) {
                                Text(
                                    text = heroSeed.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .align(Alignment.BottomCenter)
                                        .padding(horizontal = 24.dp)
                                        .padding(bottom = 18.dp),
                                )
                            }
                        }
                    }
                    ShimmerHost {
                        if (heroSeed == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(artSizeDp),
                        ) {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shimmer()
                                    .background(MaterialTheme.colorScheme.onSurface)
                                    .fadingEdge(
                                        top = 0.dp,
                                        bottom = 160.dp,
                                    ),
                            )
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 24.dp)
                                    .padding(bottom = 18.dp)
                            ) {
                                TextPlaceholder(
                                    height = 34.dp,
                                    modifier = Modifier.fillMaxWidth(0.58f)
                                )
                                TextPlaceholder(
                                    height = 15.dp,
                                    modifier = Modifier.fillMaxWidth(0.36f)
                                )
                            }
                        }
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp)
                                .padding(top = 12.dp, bottom = 16.dp)
                        ) {
                            repeat(3) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(44.dp)
                                        .clip(CircleShape)
                                        .shimmer()
                                        .background(MaterialTheme.colorScheme.onSurface)
                                )
                            }
                        }

                        // Top Songs section placeholder
                        TextPlaceholder(
                            height = 20.dp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .fillMaxWidth(0.32f)
                        )
                        repeat(5) {
                            ListItemPlaceHolder()
                        }

                        // Albums / Singles horizontal shelf placeholder
                        Spacer(Modifier.height(14.dp))
                        TextPlaceholder(
                            height = 20.dp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .fillMaxWidth(0.28f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            repeat(3) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.onSurface)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    TextPlaceholder(
                                        height = 14.dp,
                                        modifier = Modifier.fillMaxWidth(0.75f)
                                    )
                                }
                            }
                        }

                        // Related Artists circular shelf placeholder
                        Spacer(Modifier.height(18.dp))
                        TextPlaceholder(
                            height = 20.dp,
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .fillMaxWidth(0.38f)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            repeat(3) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .aspectRatio(1f)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.onSurface)
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    TextPlaceholder(
                                        height = 13.dp,
                                        modifier = Modifier.fillMaxWidth(0.65f)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item(key = "header") {
                    val thumbnail = artistPage?.artist?.thumbnail?.takeIf { it.isNotBlank() }
                        ?: libraryArtist?.artist?.thumbnailUrl?.takeIf { it.isNotBlank() }
                    val artistName = artistPage?.artist?.title ?: libraryArtist?.artist?.name

                    var backgroundVideoUrl by remember { mutableStateOf<String?>(null) }
                    LaunchedEffect(artistName, showArtistBackgroundVideo) {
                        if (artistName != null && showArtistBackgroundVideo) {
                            withContext(Dispatchers.IO) {
                                backgroundVideoUrl = AppleMusicArtistBackgroundProvider.getByArtistName(artistName)
                            }
                        }
                    }

                    val canShuffle =
                        if (showLocal) librarySongs.isNotEmpty() && !isGuest else !isGuest && artistPage?.artist?.shuffleEndpoint != null
                    val isFollowed = libraryArtist?.artist?.bookmarkedAt != null

                    val isCurrentArtistLoaded = mediaMetadata?.let { meta ->
                        (viewModel.artistId.isNotBlank() && meta.artists.any { it.id == viewModel.artistId }) ||
                            (!artistName.isNullOrBlank() && meta.artists.any { it.name.equals(artistName, ignoreCase = true) }) ||
                            (!artistName.isNullOrBlank() && meta.album?.title.equals(artistName, ignoreCase = true))
                    } == true
                    val isCurrentArtistPlaying = isPlaying && isCurrentArtistLoaded

                    ArtistHero(
                        thumbnail = thumbnail,
                        artistName = artistName,
                        backgroundVideoUrl = backgroundVideoUrl,
                        showArtistBackgroundVideo = showArtistBackgroundVideo,
                        showArtistVideo = showArtistVideo,
                        artistVideoUrl = artistVideoUrl,
                        isFollowed = isFollowed,
                        canShuffle = canShuffle,
                        isPlaying = isCurrentArtistPlaying,
                        onPlayClick = {
                            if (isCurrentArtistLoaded) {
                                playerConnection.togglePlayPause()
                            } else {
                                onPlayAllClick()
                            }
                        },
                        onShuffle = {
                            if (showLocal) {
                                val shuffledSongs = librarySongs.shuffled()
                                if (shuffledSongs.isNotEmpty()) {
                                    playerConnection.playQueue(
                                        ListQueue(
                                            title = libraryArtist?.artist?.name ?: "Unknown Artist",
                                            items = shuffledSongs.map { it.toMediaItem() }
                                        )
                                    )
                                }
                            } else {
                                artistPage?.artist?.shuffleEndpoint?.let { shuffleEndpoint ->
                                    playerConnection.playQueue(YouTubeQueue(shuffleEndpoint))
                                }
                            }
                        },
                        onToggleFollow = {
                            database.query {
                                val artist = libraryArtist?.artist
                                if (artist != null) {
                                    update(artist.toggleLike())
                                } else {
                                    artistPage?.artist?.let {
                                        insert(
                                            pushkar.chorus.music.db.entities.ArtistEntity(
                                                id = it.id,
                                                name = it.title,
                                                channelId = it.channelId,
                                                thumbnailUrl = it.thumbnail,
                                            ).toggleLike()
                                        )
                                    }
                                }
                            }
                        },
                        onPlayVideo = {
                            val watchEndpoint = artistVideoSong?.endpoint
                                ?: artistPage?.artist?.radioEndpoint
                            watchEndpoint?.let {
                                playerConnection.playQueue(YouTubeQueue(it))
                            }
                        },
                        onStartRadio = artistPage?.artist?.radioEndpoint?.let { radioEndpoint ->
                            {
                                playerConnection.playQueue(YouTubeQueue(radioEndpoint))
                            }
                        },
                        monthlyListenerCount = artistPage?.monthlyListenerCount,
                        showMonthlyListeners = showMonthlyListeners
                    )
                }

                if (showLocal) {
                    if (librarySongs.isNotEmpty()) {
                        item(key = "local_songs_title") {
                            NavigationTitle(
                                title = stringResource(R.string.songs),
                                modifier = Modifier.animateItem(),
                                onClick = {
                                    navController.navigate("artist/${viewModel.artistId}/songs")
                                }
                            )
                        }

                        val filteredLibrarySongs = if (hideExplicit) {
                            librarySongs.filter { !it.song.explicit }
                        } else {
                            librarySongs
                        }
                        itemsIndexed(
                            items = filteredLibrarySongs,
                            key = { index, item -> "local_song_${item.id}_$index" }
                        ) { index, song ->
                            SongListItem(
                                song = song,
                                showInLibraryIcon = true,
                                isActive = song.id == mediaMetadata?.id,
                                isPlaying = isPlaying,
                                shape = listItemShape(index, filteredLibrarySongs.size),
                                trailingContent = {
                                    IconButton(
                                        onClick = {
                                            menuState.show {
                                                SongMenu(
                                                    originalSong = song,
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = {
                                            if (song.id == mediaMetadata?.id) {
                                                playerConnection.togglePlayPause()
                                            } else {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = libraryArtist?.artist?.name ?: "Unknown Artist",
                                                        items = librarySongs.map { it.toMediaItem() },
                                                        startIndex = index
                                                    )
                                                )
                                            }
                                        },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            menuState.show {
                                                SongMenu(
                                                    originalSong = song,
                                                    navController = navController,
                                                    onDismiss = menuState::dismiss,
                                                )
                                            }
                                        },
                                    )
                                    .animateItem(),
                            )
                        }
                    }

                    if (libraryAlbums.isNotEmpty()) {
                        item(key = "local_albums_title") {
                            NavigationTitle(
                                title = stringResource(R.string.albums),
                                modifier = Modifier.animateItem(),
                                onClick = {
                                    navController.navigate("artist/${viewModel.artistId}/albums")
                                }
                            )
                        }

                        item(key = "local_albums_list") {
                            val filteredLibraryAlbums = if (hideExplicit) {
                                libraryAlbums.filter { !it.album.explicit }
                            } else {
                                libraryAlbums
                            }
                            LazyRow(
                                contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                    .asPaddingValues(),
                            ) {
                                items(
                                    items = filteredLibraryAlbums,
                                    key = { "local_album_${it.id}_${filteredLibraryAlbums.indexOf(it)}" }
                                ) { album ->
                                    AlbumGridItem(
                                        album = album,
                                        isActive = mediaMetadata?.album?.id == album.id,
                                        isPlaying = isPlaying,
                                        coroutineScope = coroutineScope,
                                        modifier = Modifier
                                            .combinedClickable(
                                                onClick = {
                                                    navController.navigateToAlbum(album.id)
                                                },
                                                onLongClick = {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    menuState.show {
                                                        AlbumMenu(
                                                            originalAlbum = album,
                                                            navController = navController,
                                                            onDismiss = menuState::dismiss
                                                        )
                                                    }
                                                }
                                            )
                                            .animateItem()
                                    )
                                }
                            }
                        }
                    }
                } else {
                    artistPage?.sections?.fastForEach { section ->
                        if (section.items.isNotEmpty()) {
                            item(key = "section_${section.title}") {
                                NavigationTitle(
                                    title = section.title,
                                    modifier = Modifier.animateItem(),
                                    onClick = section.moreEndpoint?.let {
                                        {
                                            navController.navigate(
                                                "artist/${viewModel.artistId}/items?browseId=${it.browseId}?params=${it.params}",
                                            )
                                        }
                                    } ?: { },
                                )
                            }
                        }

                        if ((section.items.firstOrNull() as? SongItem)?.album != null) {
                            itemsIndexed(
                                items = section.items.distinctBy { it.id },
                                key = { _, it -> "youtube_song_${it.id}" },
                            ) { index, song ->
                                YouTubeListItem(
                                    item = song as SongItem,
                                    isActive = mediaMetadata?.id == song.id,
                                    isPlaying = isPlaying,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    shape = listItemShape(index, section.items.distinctBy { it.id }.size),
                                    trailingContent = {
                                        IconButton(
                                            onClick = {
                                                menuState.show {
                                                    YouTubeSongMenu(
                                                        song = song,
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
                                    modifier = Modifier
                                        .combinedClickable(
                                            onClick = {
                                                if (song.id == mediaMetadata?.id) {
                                                    playerConnection.togglePlayPause()
                                                } else {
                                                    val topSongsSection = artistPage.sections.find { sec ->
                                                        (sec.items.firstOrNull() as? SongItem)?.album != null
                                                    } ?: section
                                                    val topSongItems = topSongsSection.items
                                                        .filterIsInstance<SongItem>()
                                                        .distinctBy { it.id }
                                                    val tappedIndex = topSongItems.indexOfFirst { it.id == song.id }
                                                    if (tappedIndex >= 0 && topSongItems.isNotEmpty()) {
                                                        playerConnection.playQueue(
                                                            ArtistTopSongsQueue(
                                                                title = artistPage.artist.title,
                                                                topSongs = topSongItems.map { it.toMediaItem() },
                                                                startIndex = tappedIndex,
                                                            )
                                                        )
                                                    } else {
                                                        val fallbackSongs = (listOf(song) + topSongItems)
                                                            .distinctBy { it.id }
                                                            .map { it.toMediaItem() }
                                                        playerConnection.playQueue(
                                                            ArtistTopSongsQueue(
                                                                title = artistPage.artist.title,
                                                                topSongs = fallbackSongs,
                                                                startIndex = 0,
                                                            )
                                                        )
                                                    }
                                                }
                                            },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    YouTubeSongMenu(
                                                        song = song,
                                                        navController = navController,
                                                        onDismiss = menuState::dismiss,
                                                    )
                                                }
                                            },
                                        )
                                        .animateItem(),
                                )
                            }
                        } else {
                            item(key = "section_list_${section.title}") {
                                LazyRow(
                                    contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal)
                                        .asPaddingValues(),
                                ) {
                                    items(
                                        items = section.items.distinctBy { it.id },
                                        key = { "youtube_album_${it.id}" },
                                    ) { item ->
                                        YouTubeGridItem(
                                            item = item,
                                            isActive = when (item) {
                                                is SongItem -> mediaMetadata?.id == item.id
                                                is AlbumItem -> mediaMetadata?.album?.id == item.id
                                                else -> false
                                            },
                                            isPlaying = isPlaying,
                                            coroutineScope = coroutineScope,
                                            thumbnailRatio = 1f,
                                            modifier = Modifier
                                                .combinedClickable(
                                                    onClick = {
                                                        when (item) {
                                                            is SongItem ->
                                                                playerConnection.playQueue(
                                                                    YouTubeQueue(
                                                                        WatchEndpoint(videoId = item.id),
                                                                        item.toMediaMetadata()
                                                                    ),
                                                                )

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
                                                    onLongClick = {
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
                                                    },
                                                )
                                                .animateItem(),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (!showLocal && showArtistDescription && artistPage != null) {
                    val description = artistPage.description
                    val descriptionRuns = artistPage.descriptionRuns

                    if (!description.isNullOrEmpty() || !descriptionRuns.isNullOrEmpty()) {
                        item(key = "section_description") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "Description",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(bottom = 8.dp)
                                )

                                ExpandableText(
                                    text = description.orEmpty(),
                                    runs = descriptionRuns?.map {
                                        LinkSegment(
                                            text = it.text,
                                            url = it.navigationEndpoint?.urlEndpoint?.url
                                        )
                                    },
                                    collapsedMaxLines = 3
                                )
                            }
                        }
                    }
                }
            }
        }
        }

        val isScrollingUp = lazyListState.isScrollingUp()
        val showLocalFab = librarySongs.isNotEmpty() && libraryArtist?.artist?.isLocal != true

        HideOnScrollFAB(
            visible = showLocalFab,
            lazyListState = lazyListState,
            icon = if (showLocal) R.drawable.language else R.drawable.library_music,
            onClick = {
                showLocal = showLocal.not()
                if (!showLocal && artistPage == null) viewModel.fetchArtistsFromYTM()
            }
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current)
                .align(Alignment.BottomCenter)
        )
    }
    }

    val heroThumbnailForBar = artistPage?.artist?.thumbnail?.takeIf { it.isNotBlank() }
        ?: libraryArtist?.artist?.thumbnailUrl?.takeIf { it.isNotBlank() }
    val isAtHeroTopForBar by remember {
        androidx.compose.runtime.derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    val topBlurAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isAtHeroTopForBar && heroThumbnailForBar != null) 0f else 1f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "artistTopBlurAlpha",
    )

    TopFadeBlur(
        hazeState = hazeState,
        pageColor = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .height(statusBarTop + AppBarHeight + 16.dp)
            .graphicsLayer { alpha = topBlurAlpha },
    )

    TopAppBar(
        title = { },
        navigationIcon = {
            TopBarBackButton(navController = navController)
        },
        actions = {
            TopBarActionGroup {
                TopBarActionGroupItem(
                    onClick = {
                        val shareUrl = artistPage?.artist?.shareLink
                            ?: "https://music.youtube.com/channel/${viewModel.artistId}"
                        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(android.content.Intent.EXTRA_TEXT, shareUrl)
                        }
                        context.startActivity(android.content.Intent.createChooser(intent, null))
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ios_share),
                        contentDescription = stringResource(R.string.share),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        )
    )
}
