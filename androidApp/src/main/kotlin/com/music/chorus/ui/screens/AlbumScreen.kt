package pushkar.chorus.music.ui.screens
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum

import androidx.activity.compose.BackHandler
import pushkar.chorus.music.ui.utils.resize
import dev.chrisbanes.haze.ExperimentalHazeApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import pushkar.chorus.music.constants.AppBarHeight
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastForEachReversed
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.exoplayer.offline.Download
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.AlbumMotionArtEnabledKey
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.playback.queues.LocalAlbumRadio
import pushkar.chorus.music.ui.component.AlbumGradient
import pushkar.chorus.music.ui.component.ExpandableText
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarActionGroup
import pushkar.chorus.music.ui.component.TopBarActionGroupItem
import pushkar.chorus.music.ui.component.TopBarIconButton
import pushkar.chorus.music.ui.component.LinkSegment
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.NavigationTitle
import pushkar.chorus.music.ui.component.SongListItem
import pushkar.chorus.music.ui.component.YouTubeGridItem
import pushkar.chorus.music.ui.menu.AlbumMenu
import pushkar.chorus.music.ui.menu.SelectionSongMenu
import pushkar.chorus.music.ui.menu.SongMenu
import pushkar.chorus.music.ui.menu.OnlineAlbumMenu
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.ui.utils.fadingEdge
import pushkar.chorus.music.ui.player.MotionArtPlayer
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.AlbumViewModel
import pushkar.chorus.music.viewmodels.HiltAlbumViewModel

@OptIn(ExperimentalHazeApi::class)
@Composable
fun AlbumScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: AlbumViewModel = hiltViewModel<HiltAlbumViewModel>(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val playerConnection = LocalPlayerConnection.current ?: return

    val scope = rememberCoroutineScope()

    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlistId by viewModel.playlistId.collectAsState()
    val albumWithSongs by viewModel.albumWithSongs.collectAsState()
    val otherVersions by viewModel.otherVersions.collectAsState()
    val releasesForYou by viewModel.releasesForYou.collectAsState()
    val description by viewModel.description.collectAsState()
    val descriptionRuns by viewModel.descriptionRuns.collectAsState()
    val hideExplicit by rememberPreference(key = HideExplicitKey, defaultValue = false)
    val dataSaverEnabled by rememberPreference(
        key = pushkar.chorus.music.constants.DataSaverEnabledKey,
        defaultValue = false
    )
    val hideVideoSongsPref by rememberPreference(key = HideVideoSongsKey, defaultValue = false)
    val hideVideoSongs = if (dataSaverEnabled) true else hideVideoSongsPref
    val albumCanvasEnabledPref by rememberPreference(
        key = pushkar.chorus.music.constants.MotionArtEnabledKey,
        defaultValue = false,
    )
    val albumCanvasEnabled = if (dataSaverEnabled) false else albumCanvasEnabledPref

    val canvasArtwork = rememberAlbumMotionArt(
        albumTitle = albumWithSongs?.album?.title,
        artistName = albumWithSongs?.artists?.firstOrNull()?.name,
        firstSongTitle = albumWithSongs?.songs?.firstOrNull()?.song?.title
    )
    val albumMotionArtSource by rememberEnumPreference(
        key = pushkar.chorus.music.constants.MotionArtSourceKey,
        defaultValue = pushkar.chorus.music.constants.MotionArtSource.AUTO,
    )
    DisposableEffect(Unit) {
        pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setAlbumVisible(true)
        onDispose {
            pushkar.chorus.music.ui.player.MotionArtFocusArbiter.setAlbumVisible(false)
        }
    }
    LaunchedEffect(canvasArtwork?.animated, canvasArtwork?.videoUrl, albumCanvasEnabled) {
        if (!albumCanvasEnabled) return@LaunchedEffect
        val primary = canvasArtwork?.animated?.takeIf { it.isNotBlank() }
        val fallback = canvasArtwork?.videoUrl?.takeIf { it.isNotBlank() }
        val url = primary ?: fallback ?: return@LaunchedEffect
        pushkar.chorus.music.ui.player.CanvasVideoEngine.prewarm(
            context = context,
            url = url,
            isPrimary = primary != null && url == primary,
            isFallback = fallback != null && url == fallback,
            surfaceTag = "album",
        )
    }
    LaunchedEffect(albumWithSongs?.album?.id, albumCanvasEnabled, albumMotionArtSource) {
        val albumData = albumWithSongs ?: return@LaunchedEffect
        if (!albumCanvasEnabled) return@LaunchedEffect
        val albumTitle = albumData.album.title
        val albumArtist = albumData.artists.firstOrNull()?.name
        albumData.songs.take(2).forEach { song ->
            val resolved = pushkar.chorus.music.ui.player.MotionArtResolver.resolveTrackCanvas(
                mediaId = song.id,
                songTitle = song.song.title,
                artistName = song.artists.joinToString(", ") { it.name },
                albumName = albumTitle,
                albumArtistName = albumArtist,
                canvasSource = albumMotionArtSource,
            )
            // Keep resolver cache warm without allocating extra player_hero ExoPlayer decoders
            val _ = resolved
        }
    }

    val filteredSongs = remember(albumWithSongs, hideExplicit, hideVideoSongs) {
        var songs = albumWithSongs?.songs ?: emptyList()
        if (hideExplicit) {
            songs = songs.filter { !it.song.explicit }
        }
        if (hideVideoSongs) {
            songs = songs.filter { !it.song.isVideo }
        }
        songs
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<String>, String>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }
    if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    LaunchedEffect(filteredSongs) {
        selection.fastForEachReversed { songId ->
            if (filteredSongs.find { it.id == songId } == null) {
                selection.remove(songId)
            }
        }
    }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    LaunchedEffect(albumWithSongs) {
        val songs = albumWithSongs?.songs?.map { it.id }
        if (songs.isNullOrEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it]?.state == Download.STATE_QUEUED ||
                                downloads[it]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    val hasExplicitContent = remember(albumWithSongs) {
        albumWithSongs?.album?.explicit == true
    }

    val lazyListState = rememberLazyListState()

    val transparentAppBar by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset < 100
        }
    }

    val hazeState = remember { HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val albumThumbnail = albumWithSongs?.album?.thumbnailUrl?.takeIf { it.isNotBlank() }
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
        if (albumThumbnail != null) {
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
                    model = albumThumbnail.resize(128, 128),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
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
        val albumWithSongs = albumWithSongs
        if (albumWithSongs != null && albumWithSongs.songs.isNotEmpty()) {
            item(key = "album_header") {
                val configuration = LocalConfiguration.current
                val isLandscapePhone = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 600
                val isTablet = configuration.screenWidthDp > 600
                val artSizeDp = when {
                    isLandscapePhone -> 190.dp
                    isTablet -> 300.dp
                    else -> configuration.screenWidthDp.dp
                }

                val albumInfoText = buildString {
                    append(stringResource(R.string.album_text))
                    if (albumWithSongs.album.year != null) {
                        append(" \u2022 ${albumWithSongs.album.year}")
                    }
                    append(" \u2022 ${albumWithSongs.songs.size} Tracks")
                    val totalDuration = albumWithSongs.songs.sumOf { it.song.duration }
                    val hours = totalDuration / 3600
                    val minutes = (totalDuration % 3600) / 60
                    if (hours > 0) {
                        append(" \u2022 ${hours}h ${minutes}m")
                    } else {
                        append(" \u2022 ${minutes}m")
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {

                    val isAlbumMotionArtActive = albumCanvasEnabled && canvasArtwork != null
                    val heroHazeState = remember { HazeState() }
                    val bgColor = MaterialTheme.colorScheme.background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(artSizeDp)
                            .clipToBounds()
                    ) {
                        val hasGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .then(
                                    if (hasGradientWash) Modifier.fadingEdge(top = 0.dp, bottom = 180.dp)
                                    else Modifier,
                                )
                                .hazeSource(state = heroHazeState)
                        ) {
                            AsyncImage(
                                model = albumWithSongs.album.thumbnailUrl?.resize(1200, 1200),
                                contentDescription = null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.Center
                            )

                            if (isAlbumMotionArtActive) {
                                val isPlayerSettledExpanded = pushkar.chorus.music.LocalIsPlayerExpanded.current
                                MotionArtPlayer(
                                    primaryUrl = canvasArtwork.animated,
                                    fallbackUrl = canvasArtwork.videoUrl,
                                    isPlaying = !isPlayerSettledExpanded,
                                    surfaceTag = "album",
                                    modifier = Modifier.fillMaxSize().clipToBounds()
                                )
                            }
                        }

                        if (!hasGradientWash) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(150.dp)
                                .align(Alignment.BottomCenter)
                                .hazeBlur(
                                    input = HazeInput.Sources(heroHazeState),
                                    style = HazeBlurStyle {
                                        backgroundColor(bgColor)
                                        colorEffects(listOf(HazeColorEffect.tint(bgColor.copy(alpha = 0.50f))))
                                        blurRadius(24.dp)
                                        noiseFactor(0f)
                                        progressive(
                                            HazeProgressive.verticalGradient(
                                                easing = androidx.compose.animation.core.EaseInOut,
                                                startIntensity = 0f,
                                                endIntensity = 1f,
                                            ),
                                        )
                                    },
                                )
                                .background(
                                    brush = Brush.verticalGradient(
                                        colors = listOf(
                                            Color.Transparent,
                                            bgColor.copy(alpha = 0.45f),
                                            bgColor.copy(alpha = 0.92f),
                                        )
                                    )
                                )
                        )

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .align(Alignment.BottomCenter)
                                .background(
                                    brush = Brush.verticalGradient(
                                        0f to Color.Transparent,
                                        0.5f to bgColor.copy(alpha = 0.6f),
                                        1f to bgColor,
                                    )
                                )
                        )
                        }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .align(Alignment.BottomCenter)
                                    .padding(horizontal = 24.dp)
                                    .padding(bottom = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = albumWithSongs.album.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 30.sp,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (albumWithSongs.artists.size == 1) {
                                    val artist = albumWithSongs.artists.first()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier
                                            .combinedClickable(
                                                onClick = {
                                                    navController.navigateToArtist(artist.id)
                                                }
                                            )
                                    ) {
                                        AsyncImage(
                                            model = artist.thumbnailUrl,
                                            contentDescription = null,
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape),
                                            contentScale = ContentScale.Crop
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = artist.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White.copy(alpha = 0.92f)
                                        )
                                    }
                                }

                                androidx.compose.material3.Surface(
                                    shape = CircleShape,
                                    color = Color.White.copy(alpha = 0.16f),
                                    border = androidx.compose.foundation.BorderStroke(
                                        0.75.dp,
                                        Color.White.copy(alpha = 0.25f)
                                    )
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = albumInfoText,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = Color.White,
                                            textAlign = TextAlign.Center,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hasExplicitContent) {
                                            Text(
                                                text = " \u2022 ",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = Color.White
                                            )
                                            Icon(
                                                painter = painterResource(R.drawable.explicit),
                                                contentDescription = stringResource(R.string.explicit),
                                                modifier = Modifier.size(13.dp),
                                                tint = Color.White
                                            )
                                        }
                                    }
                                }
                            }
                        }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 26.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 32.dp)
                                .padding(bottom = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 32.dp),
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {

                                Surface(
                                    onClick = {
                                        database.query {
                                            update(albumWithSongs.album.toggleLike())
                                        }
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                            liked = albumWithSongs.album.bookmarkedAt != null,
                                            iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                                            iconSize = 22.dp,
                                            unlikedTint = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }

                                val isCurrentAlbumLoaded = mediaMetadata?.let { meta ->
                                    meta.album?.id == albumWithSongs.album.id ||
                                        albumWithSongs.songs.any { it.id == meta.id }
                                } == true
                                val isCurrentAlbumPlaying = isPlaying && isCurrentAlbumLoaded
                                val hasPlayWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current != null &&
                                    !MaterialTheme.isNothingTheme
                                androidx.compose.material3.Button(
                                    onClick = {
                                        if (isCurrentAlbumLoaded) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            playerConnection.service.getAutomix(playlistId)
                                            playerConnection.playQueue(
                                                LocalAlbumRadio(albumWithSongs)
                                            )
                                        }
                                    },
                                    shape = CircleShape,
                                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                        containerColor = when {
                                            MaterialTheme.isNothingTheme -> NothingRed
                                            hasPlayWash -> Color.Transparent
                                            else -> MaterialTheme.colorScheme.primary
                                        },
                                        contentColor = if (MaterialTheme.isNothingTheme) Color.White else MaterialTheme.colorScheme.onPrimary
                                    ),
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                        vertical = 12.dp,
                                        horizontal = 16.dp
                                    ),
                                    modifier = Modifier
                                        .height(48.dp)
                                        .weight(1.5f)
                                        .subtleButtonWash(
                                            baseColor = MaterialTheme.colorScheme.primary,
                                            shape = CircleShape,
                                            isPrimary = true,
                                        )
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(
                                                if (isCurrentAlbumPlaying)
                                                    R.drawable.pause
                                                else
                                                    R.drawable.play
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = if (isCurrentAlbumPlaying)
                                                stringResource(R.string.pause) else stringResource(R.string.play),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                Surface(
                                    onClick = {
                                        playerConnection.service.getAutomix(playlistId)
                                        playerConnection.playQueue(
                                            LocalAlbumRadio(albumWithSongs.copy(songs = albumWithSongs.songs.shuffled())),
                                        )
                                    },
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.fillMaxSize()
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.shuffle),
                                            contentDescription = stringResource(R.string.shuffle_label),
                                            modifier = Modifier.size(20.dp),
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }

                        }

                        Spacer(Modifier.height(5.dp))

                        val staticDescription = remember(albumWithSongs) {
                            "${albumWithSongs.album.title} is an album by ${albumWithSongs.artists.joinToString { it.name }}${
                                if (albumWithSongs.album.year != null) ", released in ${albumWithSongs.album.year}" else ""
                            }. This collection features ${albumWithSongs.songs.size} tracks showcasing their musical artistry."
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.about_album),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )

                            ExpandableText(
                                text = description ?: staticDescription,
                                runs = descriptionRuns?.map {
                                    LinkSegment(
                                        text = it.text,
                                        url = it.navigationEndpoint?.urlEndpoint?.url
                                    )
                                },
                                collapsedMaxLines = 3
                            )
                        }

                        if (albumWithSongs.artists.size > 1) {
                            Spacer(Modifier.height(16.dp))

                            Text(
                                text = buildAnnotatedString {
                                    append(stringResource(R.string.by_text))
                                    append(" ")
                                    albumWithSongs.artists.fastForEachIndexed { index, artist ->
                                        val link = LinkAnnotation.Clickable(artist.id) {
                                            navController.navigateToArtist(artist.id)
                                        }
                                        withLink(link) {
                                            append(artist.name)
                                        }
                                        if (index != albumWithSongs.artists.lastIndex) {
                                            append(", ")
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                textAlign = TextAlign.Start
                            )
                        }
                    }
                }
            }

            if (filteredSongs.isNotEmpty()) {
                item(key = "songs_title") {
                    NavigationTitle(
                        title = stringResource(R.string.songs),
                        modifier = Modifier.animateItem()
                    )
                }

                itemsIndexed(
                    items = filteredSongs,
                    key = { _, song -> song.id },
                ) { index, song ->
                    val onCheckedChange: (Boolean) -> Unit = {
                        if (it) {
                            selection.add(song.id)
                        } else {
                            selection.remove(song.id)
                        }
                    }

                    SongListItem(
                        song = song,

                        isActive = song.id == mediaMetadata?.id,
                        isPlaying = isPlaying,
                        showInLibraryIcon = true,
                        shape = listItemShape(index, filteredSongs.size),
                        trailingContent = {
                            if (inSelectMode) {
                                Checkbox(
                                    checked = song.id in selection,
                                    onCheckedChange = onCheckedChange
                                )
                            } else {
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
                            }
                        },
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .animateItem()
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectMode) {
                                            onCheckedChange(song.id !in selection)
                                        } else if (song.id == mediaMetadata?.id) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            playerConnection.service.getAutomix(playlistId)
                                            playerConnection.playQueue(
                                                LocalAlbumRadio(albumWithSongs, startIndex = index),
                                            )
                                        }
                                    },
                                    onLongClick = {
                                        if (!inSelectMode) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            inSelectMode = true
                                            onCheckedChange(true)
                                        }
                                    },
                                ),
                    )
                }
            }

            if (otherVersions.isNotEmpty()) {
                item(key = "other_versions_title") {
                    NavigationTitle(
                        title = stringResource(R.string.other_versions),
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "other_versions_list") {
                    LazyRow(
                        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                    ) {
                        items(
                            items = otherVersions.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            YouTubeGridItem(
                                item = item,
                                isActive = mediaMetadata?.album?.id == item.id,
                                isPlaying = isPlaying,
                                coroutineScope = scope,
                                modifier =
                                    Modifier
                                        .combinedClickable(
                                            onClick = { navController.navigateToAlbum(item) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    OnlineAlbumMenu(
                                                        albumItem = item,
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
                }
            }

            if (releasesForYou.isNotEmpty()) {
                item(key = "releases_for_you_title") {
                    NavigationTitle(
                        title = stringResource(R.string.releases_for_you),
                        modifier = Modifier.animateItem()
                    )
                }
                item(key = "releases_for_you_list") {
                    LazyRow(
                        contentPadding = WindowInsets.systemBars.only(WindowInsetsSides.Horizontal).asPaddingValues(),
                    ) {
                        items(
                            items = releasesForYou.distinctBy { it.id },
                            key = { it.id },
                        ) { item ->
                            YouTubeGridItem(
                                item = item,
                                isActive = mediaMetadata?.album?.id == item.id,
                                isPlaying = isPlaying,
                                coroutineScope = scope,
                                modifier =
                                    Modifier
                                        .combinedClickable(
                                            onClick = { navController.navigateToAlbum(item) },
                                            onLongClick = {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                menuState.show {
                                                    OnlineAlbumMenu(
                                                        albumItem = item,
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
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(50.dp))
            }
        } else {
            item(key = "loading") {
                val configuration = LocalConfiguration.current
                val isLandscapePhone = configuration.screenWidthDp > configuration.screenHeightDp && configuration.screenHeightDp < 600
                val isTablet = configuration.screenWidthDp > 600
                val artSizeDp = when {
                    isLandscapePhone -> 190.dp
                    isTablet -> 300.dp
                    else -> configuration.screenWidthDp.dp
                }
                val routeAlbumId = remember(navController.currentBackStackEntry) {
                    navController.currentBackStackEntry?.arguments?.getString("albumId")
                }
                val heroSeed = remember(routeAlbumId) {
                    pushkar.chorus.music.ui.utils.PageHeroSeedStore.get(routeAlbumId)
                }
                if (heroSeed != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(artSizeDp)
                    ) {
                        if (!heroSeed.thumbnailUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = heroSeed.thumbnailUrl,
                                contentDescription = heroSeed.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .fadingEdge(bottom = 140.dp)
                            )
                        } else {
                            Spacer(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .fadingEdge(bottom = 140.dp)
                            )
                        }
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 8.dp),
                        ) {
                            if (!heroSeed.title.isNullOrBlank()) {
                                Text(
                                    text = heroSeed.title,
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                )
                            }
                            if (!heroSeed.subtitle.isNullOrBlank()) {
                                Text(
                                    text = heroSeed.subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
                pushkar.chorus.music.ui.component.shimmer.ShimmerHost(
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (heroSeed == null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(artSizeDp)
                    ) {
                        Spacer(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.onSurface)
                                .fadingEdge(bottom = 140.dp)
                        )
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomCenter)
                                .padding(horizontal = 24.dp)
                                .padding(bottom = 4.dp),
                        ) {
                            pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                                height = 30.dp,
                                modifier = Modifier.fillMaxWidth(0.65f)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface)
                                )
                                pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                                    height = 18.dp,
                                    modifier = Modifier.width(120.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .width(160.dp)
                                    .height(26.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurface)
                            )
                        }
                    }
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 32.dp)
                            .padding(top = 26.dp, bottom = 16.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface)
                        )
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.onSurface)
                        )
                    }
                    repeat(7) {
                        pushkar.chorus.music.ui.component.shimmer.ListItemPlaceHolder()
                    }
                    Spacer(Modifier.height(16.dp))
                    pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                        height = 20.dp,
                        modifier = Modifier
                            .padding(horizontal = 16.dp, vertical = 8.dp)
                            .fillMaxWidth(0.4f)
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
                                pushkar.chorus.music.ui.component.shimmer.TextPlaceholder(
                                    height = 14.dp,
                                    modifier = Modifier.fillMaxWidth(0.8f)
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

    val isAtAlbumTop by remember {
        androidx.compose.runtime.derivedStateOf {
            lazyListState.firstVisibleItemIndex == 0 && lazyListState.firstVisibleItemScrollOffset == 0
        }
    }
    val topBlurAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isAtAlbumTop && (albumThumbnail != null || (albumCanvasEnabled && canvasArtwork != null))) 0f else 1f,
        animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
        label = "albumTopBlurAlpha",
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
        title = {
            if (inSelectMode) {
                Text(pluralStringResource(R.plurals.n_selected, selection.size, selection.size))
            }
        },
        navigationIcon = {
            if (inSelectMode) {
                TopBarIconButton(onClick = onExitSelectionMode) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = null,
                    )
                }
            } else {
                TopBarBackButton(navController = navController)
            }
        },
        actions = {
            if (inSelectMode) {
                Checkbox(
                    checked = selection.size == filteredSongs.size && selection.isNotEmpty(),
                    onCheckedChange = {
                        if (selection.size == filteredSongs.size) {
                            selection.clear()
                        } else {
                            selection.clear()
                            selection.addAll(filteredSongs.map { it.id })
                        }
                    }
                )
                TopBarIconButton(
                    enabled = selection.isNotEmpty(),
                    onClick = {
                        menuState.show {
                            SelectionSongMenu(
                                songSelection = selection.mapNotNull { songId ->
                                    filteredSongs.find { it.id == songId }
                                },
                                onDismiss = menuState::dismiss,
                                clearAction = onExitSelectionMode
                            )
                        }
                    }
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null
                    )
                }
            } else {
                albumWithSongs?.let { albumWithSongs ->
                    TopBarActionGroup {
                        TopBarActionGroupItem(
                            onClick = {
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        android.content.Intent.EXTRA_TEXT,
                                        "https://music.youtube.com/playlist?list=${albumWithSongs.album.playlistId}"
                                    )
                                }
                                context.startActivity(
                                    android.content.Intent.createChooser(
                                        intent,
                                        null
                                    )
                                )
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ios_share),
                                contentDescription = stringResource(R.string.share),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        TopBarActionGroupItem(
                            onClick = {
                                menuState.show {
                                    AlbumMenu(
                                        originalAlbum = Album(
                                            albumWithSongs.album,
                                            albumWithSongs.artists
                                        ),
                                        navController = navController,
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            }
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.more_vert),
                                contentDescription = stringResource(R.string.more_options),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        },
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = Color.Transparent,
            scrolledContainerColor = Color.Transparent
        )
    )
}
