package pushkar.chorus.music.ui.screens

import android.content.Intent
import android.net.ConnectivityManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.withFrameNanos
import pushkar.chorus.music.ui.component.SweptLyricLine
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ChorusCuesAnimatedBackgroundKey
import pushkar.chorus.music.constants.ChorusCuesAutoNextKey
import pushkar.chorus.music.constants.ChorusCuesAutoplayKey
import pushkar.chorus.music.constants.ChorusCuesCellularPrefetchKey
import pushkar.chorus.music.constants.ChorusCuesHideRecentKey
import pushkar.chorus.music.constants.ChorusCuesLyricsKey
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.ChorusCues.ChorusCuesItem
import pushkar.chorus.music.ChorusCues.ChorusCuesSession
import pushkar.chorus.music.ChorusCues.ChorusCuesSource
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.ChorusCuesTopMenu
import pushkar.chorus.music.ui.component.parseChorusLyricsToSynced
import pushkar.chorus.music.ui.menu.AddToPlaylistDialog
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.ui.player.InlineLyricsView
import pushkar.chorus.music.ui.player.NothingDottedSeekbar
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberPreference

private val TOP_BAR_HEIGHT = 56.dp

@Composable
fun ChorusCuesScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val database = LocalDatabase.current
    val downloadUtil = LocalDownloadUtil.current
    val menuState = LocalMenuState.current
    val scope = rememberCoroutineScope()

    val isPlaying by playerConnection.isPlaying.collectAsState()
    val currentMetadata by playerConnection.mediaMetadata.collectAsState()
    val currentSong by playerConnection.currentSong.collectAsState(initial = null)
    val currentLyrics by playerConnection.currentLyrics.collectAsState(initial = null)
    val isLiked = currentSong?.song?.liked == true

    // Hide & exit ChorusCues whenever video playback is active.
    val flowManualAudioIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualAudioIds.collectAsState()
    val flowManualVideoIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualVideoIds.collectAsState()
    val flowHasVideo by pushkar.chorus.music.ui.player.MusicVideoEngine.hasVideo.collectAsState()
    val flowShownVideoId by pushkar.chorus.music.ui.player.MusicVideoEngine.shownVideoId.collectAsState()
    val activeTrackId = currentMetadata?.id
    val flowStateMode by remember {
        androidx.compose.runtime.derivedStateOf { ChorusCuesSession.state.value.mode }
    }
    val isVideoActive = activeTrackId != null &&
        activeTrackId !in flowManualAudioIds &&
        ((flowHasVideo && flowShownVideoId == activeTrackId) || activeTrackId in flowManualVideoIds)
    LaunchedEffect(isVideoActive, flowStateMode) {
        if (isVideoActive && flowStateMode != pushkar.chorus.music.ChorusCues.ChorusCuesMode.DISCOVERY) {
            navController.navigateUp()
            ChorusCuesSession.requestOpenPlayer()
        }
    }
    if (isVideoActive && flowStateMode != pushkar.chorus.music.ChorusCues.ChorusCuesMode.DISCOVERY) return

    val (autoplayOnSwipe) = rememberPreference(ChorusCuesAutoplayKey, defaultValue = true)
    val (autoNext) = rememberPreference(ChorusCuesAutoNextKey, defaultValue = true)
    val (hideRecent) = rememberPreference(ChorusCuesHideRecentKey, defaultValue = true)
    val (animatedBackground) = rememberPreference(ChorusCuesAnimatedBackgroundKey, defaultValue = false)
    val (showLyrics) = rememberPreference(ChorusCuesLyricsKey, defaultValue = true)
    val (cellularPrefetch) = rememberPreference(ChorusCuesCellularPrefetchKey, defaultValue = true)

    val isMeteredNetwork = remember(context) {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm?.isActiveNetworkMetered == true
    }
    val renderTier by pushkar.chorus.music.ui.utils.RenderQualityController.tier.collectAsState()
    val bgScale = if (animatedBackground && renderTier != pushkar.chorus.music.ui.utils.RenderQualityTier.THERMAL_SAFE) {
        val infiniteTransition = rememberInfiniteTransition(label = "flowBg")
        infiniteTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.08f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "flowBgScale",
        ).value
    } else {
        1.0f
    }

    LaunchedEffect(autoNext, playerConnection) {
        playerConnection.player.pauseAtEndOfMediaItems = !autoNext
    }

    val flowState by ChorusCuesSession.state.collectAsState()
    val isDiscoveryMode = flowState.mode == pushkar.chorus.music.ChorusCues.ChorusCuesMode.DISCOVERY
    val flowItems = flowState.items
    val items = remember(flowItems) { flowItems.map { it.song } }
    var isLoading by remember { mutableStateOf(flowItems.isEmpty()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(1L) }

    // Snapshot whatever song is currently in the Mini Player on entry so closing
    // Fresh ChorusCues / Your ChorusCues automatically restores THAT exact song PAUSED.
    androidx.compose.runtime.DisposableEffect(isDiscoveryMode, playerConnection) {
        if (isDiscoveryMode) {
            val player = playerConnection.player
            val count = player.mediaItemCount
            if (count > 0) {
                val snapshotItems = (0 until count).mapNotNull { runCatching { player.getMediaItemAt(it) }.getOrNull() }
                if (snapshotItems.isNotEmpty()) {
                    ChorusCuesSession.saveQueueSnapshotIfNeeded(
                        ChorusCuesSession.QueueSnapshot(
                            items = snapshotItems,
                            index = player.currentMediaItemIndex.coerceIn(0, snapshotItems.lastIndex),
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                        )
                    )
                }
            }
        }
        onDispose {
            if (isDiscoveryMode) {
                val snap = ChorusCuesSession.consumeQueueSnapshot()
                val p = playerConnection.player
                if (snap != null) {
                    p.setMediaItems(snap.items, snap.index, snap.positionMs)
                    p.playWhenReady = false
                    p.pause()
                    p.prepare()
                } else {
                    // Nothing was playing before entering ChorusCues — keep MiniPlayer empty on exit.
                    p.stop()
                    p.clearMediaItems()
                }
            }
        }
    }

    var lyricsExpanded by rememberSaveable { mutableStateOf(false) }
    var playlistTarget by remember { mutableStateOf<SongItem?>(null) }
    BackHandler(enabled = lyricsExpanded) { lyricsExpanded = false }

    LaunchedEffect(playerConnection, isPlaying, showLyrics, lyricsExpanded) {
        val pollMs = if (isPlaying && lyricsExpanded) 100L else 250L
        while (isActive) {
            positionMs = playerConnection.player.currentPosition.coerceAtLeast(0L)
            durationMs = playerConnection.player.duration.takeIf { it > 0L } ?: 1L
            delay(pollMs)
        }
    }

    BackHandler(enabled = !lyricsExpanded && !isDiscoveryMode) {
        navController.navigateUp()
        ChorusCuesSession.requestOpenPlayer()
    }

    LaunchedEffect(Unit) {
        val activeMeta = currentMetadata
        if (isDiscoveryMode) {
            if (flowState.items.isNotEmpty()) {
                isLoading = false
                return@LaunchedEffect
            }
            withContext(Dispatchers.IO) {
                val collected = mutableListOf<ChorusCuesItem>()
                runCatching {
                    YouTube.home().getOrNull()?.sections
                        ?.flatMap { it.items }
                        ?.filterIsInstance<SongItem>()
                        .orEmpty()
                }.getOrNull()?.forEach { s ->
                    collected.add(ChorusCuesItem(song = s, source = ChorusCuesSource.CATALOG))
                }
                if (collected.size < 16) {
                    val today = java.time.LocalDate.now()
                    pushkar.chorus.music.home.HomeAlgorithm
                        .seasonalQuickPickQueries(today.monthValue, today.year)
                        .forEach { query ->
                            runCatching {
                                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                                    ?.items?.filterIsInstance<SongItem>().orEmpty()
                            }.getOrNull()?.forEach { s ->
                                collected.add(ChorusCuesItem(song = s, source = ChorusCuesSource.CATALOG))
                            }
                        }
                }
                if (collected.isNotEmpty()) {
                    ChorusCuesSession.appendCandidates(collected)
                } else if (ChorusCuesSession.state.value.items.isEmpty()) {
                    errorMessage = "Unable to load ${flowState.discoveryHeader} right now."
                }
                isLoading = false
            }
            return@LaunchedEffect
        }
        if (flowState.items.isNotEmpty() && (activeMeta == null || flowState.items.firstOrNull()?.songId == activeMeta.id)) {
            isLoading = false
            return@LaunchedEffect
        }
        if (flowState.items.isNotEmpty() && activeMeta != null) {
            ChorusCuesSession.resetForNewSeed()
        }
        val player = playerConnection.player
        val count = player.mediaItemCount
        if (count > 0) {
            val saved = (0 until count).map { idx -> player.getMediaItemAt(idx) }
            ChorusCuesSession.saveQueueSnapshotIfNeeded(
                ChorusCuesSession.QueueSnapshot(
                    items = saved,
                    index = player.currentMediaItemIndex,
                    positionMs = player.currentPosition.coerceAtLeast(0L),
                ),
            )
        }
        if (activeMeta != null) {
            val seedSong = SongItem(
                id = activeMeta.id,
                title = activeMeta.title,
                artists = activeMeta.artists.map { com.music.innertube.models.Artist(name = it.name, id = it.id) },
                album = activeMeta.album?.let { com.music.innertube.models.Album(name = it.title, id = it.id) },
                duration = activeMeta.duration.takeIf { it > 0 },
                thumbnail = activeMeta.thumbnailUrl.orEmpty(),
                explicit = activeMeta.explicit,
            )
            ChorusCuesSession.appendCandidates(listOf(ChorusCuesItem(seedSong, ChorusCuesSource.NOW_PLAYING)))
            isLoading = false
        }
        withContext(Dispatchers.IO) {
            val collected = mutableListOf<ChorusCuesItem>()
            if (activeMeta != null) {
                runCatching {
                    YouTube.next(com.music.innertube.models.WatchEndpoint(videoId = activeMeta.id)).getOrNull()
                }.getOrNull()?.items?.forEach { s ->
                    collected.add(ChorusCuesItem(song = s, source = ChorusCuesSource.QUICK_PICKS))
                }
            }
            if (collected.size < 12) {
                runCatching {
                    YouTube.home().getOrNull()?.sections
                        ?.flatMap { it.items }
                        ?.filterIsInstance<SongItem>()
                        .orEmpty()
                }.getOrNull()?.forEach { s ->
                    collected.add(ChorusCuesItem(song = s, source = ChorusCuesSource.CATALOG))
                }
            }
            if (collected.isEmpty()) {
                runCatching {
                    YouTube.search("top music hits", YouTube.SearchFilter.FILTER_SONG).getOrNull()
                        ?.items
                        ?.filterIsInstance<SongItem>()
                        .orEmpty()
                }.getOrNull()?.forEach { s ->
                    collected.add(ChorusCuesItem(song = s, source = ChorusCuesSource.CATALOG))
                }
            }
            if (collected.isNotEmpty()) {
                val filtered = if (hideRecent && activeMeta != null) {
                    collected.filter { it.songId != activeMeta.id || it.source == ChorusCuesSource.NOW_PLAYING }
                } else {
                    collected
                }
                ChorusCuesSession.appendCandidates(filtered)
            } else if (ChorusCuesSession.state.value.items.isEmpty()) {
                errorMessage = "Unable to load Chorus Cues right now."
            }
            isLoading = false
        }
    }

    val pagerState = rememberPagerState(
        initialPage = flowState.selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        pageCount = { items.size.coerceAtLeast(1) },
    )
    val selectedItem = flowItems.getOrNull(flowState.selectedIndex)
    val lyricsText = currentLyrics?.lyrics?.takeIf {
        it.isNotBlank() && it != LyricsEntity.LYRICS_NOT_FOUND
    }
    val lyricsAvailable = !lyricsText.isNullOrBlank()

    val isNothingThemeActive = MaterialTheme.isNothingTheme
    val nothingTokensActive = MaterialTheme.nothing
    val flowChromeBg = if (isNothingThemeActive) nothingTokensActive.surface1 else Color.Black.copy(alpha = 0.45f)
    val flowChromeBorder = if (isNothingThemeActive) nothingTokensActive.border else Color.White.copy(alpha = 0.20f)
    val flowChromeInk = if (isNothingThemeActive) nothingTokensActive.textPrimary else Color.White
    val flowAccent = if (isNothingThemeActive) NothingRed else MaterialTheme.colorScheme.error

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Color.White)
                }
            }
            items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = errorMessage ?: "No songs available right now.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            else -> {
                LaunchedEffect(pagerState, items.size) {
                    snapshotFlow { pagerState.currentPage }
                        .distinctUntilChanged()
                        .collect { page ->
                            val reqId = ChorusCuesSession.nextRequestId()
                            ChorusCuesSession.setSelectedIndex(page)
                            delay(120L)
                            if (!ChorusCuesSession.isLatestRequest(reqId)) return@collect
                            val song = items.getOrNull(page) ?: return@collect
                            if (currentMetadata?.id != song.id) {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = "Chorus Cues",
                                        items = items.map { it.toMediaItem() },
                                        startIndex = page,
                                    ),
                                )
                                if (!autoplayOnSwipe) {
                                    playerConnection.player.pause()
                                }
                            }
                            val allowPrefetch = !isMeteredNetwork || cellularPrefetch
                            if (allowPrefetch && page >= items.size - 3) {
                                withContext(Dispatchers.IO) {
                                    runCatching {
                                        YouTube.next(com.music.innertube.models.WatchEndpoint(videoId = song.id)).getOrNull()
                                    }.getOrNull()?.items?.map {
                                        ChorusCuesItem(song = it, source = ChorusCuesSource.QUICK_PICKS)
                                    }?.let { more ->
                                        ChorusCuesSession.appendCandidates(more)
                                    }
                                }
                            }
                        }
                }

                VerticalPager(
                    state = pagerState,
                    userScrollEnabled = !lyricsExpanded,
                    modifier = Modifier.fillMaxSize(),
                ) { page ->
                    val song = items[page]
                    val active = currentMetadata?.id == song.id
                    val download by downloadUtil.getDownload(song.id).collectAsState(initial = null)
                    val liked = active && isLiked
                    val primaryArtistId = song.artists.firstOrNull { it.id != null }?.id

                    var showHeartBurst by remember { mutableStateOf(false) }
                    val heartScale by animateFloatAsState(
                        targetValue = if (showHeartBurst) 1.25f else 0f,
                        animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.OverlaySpring,
                        finishedListener = { if (it > 0f) showHeartBurst = false },
                        label = "flowHeartBurst",
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(active, isPlaying) {
                                detectTapGestures(
                                    onTap = {
                                        if (active) {
                                            if (isPlaying) playerConnection.player.pause() else playerConnection.player.play()
                                        } else {
                                            playerConnection.playQueue(
                                                ListQueue(
                                                    title = "Chorus Cues",
                                                    items = items.map { it.toMediaItem() },
                                                    startIndex = page,
                                                ),
                                            )
                                        }
                                    },
                                    onDoubleTap = {
                                        if (active && !liked) playerConnection.toggleLike()
                                        showHeartBurst = true
                                    },
                                    onLongPress = {
                                        menuState.show {
                                            YouTubeSongMenu(
                                                song = song,
                                                navController = navController,
                                                onDismiss = menuState::dismiss,
                                            )
                                        }
                                    },
                                )
                            },
                    ) {
                        // Crisp full-bleed artwork (no redundant blur underlay racing swipe Z-order)
                        AsyncImage(
                            model = song.thumbnail,
                            contentDescription = song.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    if (animatedBackground) {
                                        scaleX = bgScale
                                        scaleY = bgScale
                                    }
                                },
                        )

                        // Top + bottom legibility gradients
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        0f to Color.Black.copy(alpha = 0.65f),
                                        0.28f to Color.Transparent,
                                        0.62f to Color.Black.copy(alpha = 0.35f),
                                        1f to Color.Black.copy(alpha = 0.94f),
                                    ),
                                ),
                        )

                        // Top floating synced lyric preview capsule
                        if (active && showLyrics && lyricsAvailable) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopCenter)
                                    .fillMaxWidth()
                                    .windowInsetsPadding(WindowInsets.safeDrawing)
                                    .padding(top = TOP_BAR_HEIGHT + 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LyricPreviewCapsule(
                                    lyricsText = lyricsText,
                                    positionMs = positionMs,
                                    isPlaying = isPlaying,
                                    onClick = { lyricsExpanded = true },
                                )
                            }
                        }

                        // Double-tap heart burst
                        if (heartScale > 0.01f) {
                            Icon(
                                painter = painterResource(R.drawable.favorite),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(88.dp)
                                    .graphicsLayer {
                                        scaleX = heartScale
                                        scaleY = heartScale
                                        alpha = (heartScale / 1.25f).coerceIn(0f, 1f)
                                    },
                            )
                        }

                        // Paused indicator badge
                        if (active && !isPlaying) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .size(72.dp)
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.55f))
                                    .border(1.5.dp, Color.White.copy(alpha = 0.30f), CircleShape),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.play),
                                    contentDescription = stringResource(R.string.play),
                                    tint = Color.White,
                                    modifier = Modifier.size(36.dp),
                                )
                            }
                        }

                        // Right-side vertical Reels-style action rail (6 glass buttons)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(end = 16.dp, bottom = 22.dp),
                        ) {
                            // 1. Heart (X-style unclipped burst animation, zero long-press box)
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.Button,
                                        onClick = { if (active) playerConnection.toggleLike() },
                                    ),
                            ) {
                                Box(
                                    Modifier
                                        .matchParentSize()
                                        .clip(CircleShape)
                                        .background(flowChromeBg)
                                        .border(1.dp, if (liked) flowAccent else flowChromeBorder, CircleShape)
                                )
                                pushkar.chorus.music.ui.component.ChorusBurstLikeIcon(
                                    liked = liked,
                                    iconType = pushkar.chorus.music.ui.component.BurstLikeIcon.HEART,
                                    iconSize = 22.dp,
                                    unlikedTint = flowChromeInk,
                                )
                            }
                            // 2. Lyrics
                            FlowGlassIconButton(
                                icon = R.drawable.lyrics,
                                label = stringResource(R.string.lyrics),
                                tint = if (active && lyricsAvailable) flowChromeInk else flowChromeInk.copy(alpha = 0.4f),
                                containerColor = flowChromeBg,
                                borderColor = flowChromeBorder,
                                enabled = active && lyricsAvailable,
                                onClick = { lyricsExpanded = true },
                            )
                            // 3. Add to Playlist
                            FlowGlassIconButton(
                                icon = R.drawable.playlist_add,
                                label = stringResource(R.string.add_to_playlist),
                                tint = flowChromeInk,
                                containerColor = flowChromeBg,
                                borderColor = flowChromeBorder,
                                onClick = { playlistTarget = song },
                            )
                            // 4. Download
                            FlowDownloadGlassButton(
                                downloadState = download?.state,
                                tint = flowChromeInk,
                                containerColor = flowChromeBg,
                                borderColor = flowChromeBorder,
                                onClick = {
                                    if (download?.state == Download.STATE_COMPLETED ||
                                        download?.state == Download.STATE_DOWNLOADING ||
                                        download?.state == Download.STATE_QUEUED
                                    ) {
                                        DownloadService.sendRemoveDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            song.id,
                                            false,
                                        )
                                    } else {
                                        database.transaction { insert(song.toMediaMetadata()) }
                                        val req = DownloadRequest
                                            .Builder(song.id, song.id.toUri())
                                            .setCustomCacheKey(song.id)
                                            .setData(song.title.toByteArray())
                                            .build()
                                        DownloadService.sendAddDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            req,
                                            false,
                                        )
                                    }
                                },
                            )
                            // 5. Share
                            FlowGlassIconButton(
                                icon = R.drawable.share,
                                label = stringResource(R.string.share),
                                tint = flowChromeInk,
                                containerColor = flowChromeBg,
                                borderColor = flowChromeBorder,
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.id}")
                                    }
                                    context.startActivity(Intent.createChooser(share, song.title))
                                },
                            )
                            // 6. Three-dot (music menu sheet)
                            FlowGlassIconButton(
                                icon = R.drawable.more_vert,
                                label = stringResource(R.string.more_options),
                                tint = flowChromeInk,
                                containerColor = flowChromeBg,
                                borderColor = flowChromeBorder,
                                onClick = {
                                    menuState.show {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = menuState::dismiss,
                                        )
                                    }
                                },
                            )
                        }

                        // Bottom metadata overlay offset left of the right-side Reels rail
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .windowInsetsPadding(WindowInsets.safeDrawing)
                                .padding(start = 20.dp, end = 76.dp, bottom = 26.dp),
                        ) {
                            Text(
                                text = song.title,
                                color = Color.White,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .basicMarquee(initialDelayMillis = 1500, velocity = 30.dp),
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = song.artists.joinToString(", ") { it.name },
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .weight(1f)
                                        .basicMarquee(initialDelayMillis = 1500, velocity = 30.dp),
                                )
                                if (primaryArtistId != null) {
                                    Spacer(Modifier.width(12.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(flowChromeBg)
                                            .border(1.dp, flowChromeBorder, RoundedCornerShape(16.dp))
                                            .clickable(
                                                interactionSource = remember { MutableInteractionSource() },
                                                indication = null,
                                                role = Role.Button,
                                            ) {
                                                navController.navigate("artist/$primaryArtistId")
                                            }
                                            .padding(horizontal = 12.dp, vertical = 4.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = if (isNothingThemeActive) stringResource(R.string.view_artist).uppercase() else stringResource(R.string.view_artist),
                                            style = MaterialTheme.typography.labelMedium,
                                            fontFamily = if (isNothingThemeActive) NothingFonts.DotMatrix else null,
                                            fontWeight = FontWeight.SemiBold,
                                            color = flowChromeInk,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating top bar with Back, ChorusCues, and Three-dot ChorusCuesTopMenu
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.80f),
                        0.65f to Color.Black.copy(alpha = 0.35f),
                        1f to Color.Transparent,
                    ),
                )
                .windowInsetsPadding(WindowInsets.safeDrawing),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(TOP_BAR_HEIGHT)
                    .padding(horizontal = 16.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(flowChromeBg)
                        .border(1.dp, flowChromeBorder, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                navController.navigateUp()
                                if (!isDiscoveryMode) {
                                    ChorusCuesSession.requestOpenPlayer()
                                }
                            },
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = stringResource(R.string.back_button_desc),
                        tint = flowChromeInk,
                        modifier = Modifier.size(20.dp),
                    )
                }

                Spacer(Modifier.width(14.dp))

                Text(
                    text = when {
                        isNothingThemeActive && isDiscoveryMode -> flowState.discoveryHeader.uppercase()
                        isNothingThemeActive -> "CHORUS CUES"
                        isDiscoveryMode -> flowState.discoveryHeader
                        else -> "Chorus Cues"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontFamily = if (isNothingThemeActive) NothingFonts.DotMatrix else null,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(flowChromeBg)
                        .border(1.dp, flowChromeBorder, CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                            onClick = {
                                menuState.show {
                                    ChorusCuesTopMenu(
                                        state = flowState,
                                        selectedItem = selectedItem,
                                        isLiked = currentSong?.song?.liked == true,
                                        onToggleLike = { playerConnection.toggleLike() },
                                        onPrevious = {
                                            val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                                            scope.launch { pagerState.animateScrollToPage(target) }
                                        },
                                        onNext = {
                                            val target = (pagerState.currentPage + 1).coerceAtMost((items.size - 1).coerceAtLeast(0))
                                            scope.launch { pagerState.animateScrollToPage(target) }
                                        },
                                        onOpenPlayer = {
                                            navController.navigateUp()
                                            ChorusCuesSession.requestOpenPlayer()
                                        },
                                        onRestoreQueue = {
                                            val snap = ChorusCuesSession.consumeQueueSnapshot()
                                            if (snap != null) {
                                                playerConnection.playQueue(
                                                    ListQueue(
                                                        title = "Restored Queue",
                                                        items = snap.items,
                                                        startIndex = snap.index,
                                                        position = snap.positionMs,
                                                    ),
                                                )
                                                Toast.makeText(context, "Previous queue restored", Toast.LENGTH_SHORT).show()
                                                navController.navigateUp()
                                            } else {
                                                Toast.makeText(context, "No previous queue to restore", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        onNotInterested = { item, _ ->
                                            ChorusCuesSession.removeItem(item.songId)
                                            Toast.makeText(context, "Feedback saved", Toast.LENGTH_SHORT).show()
                                        },
                                        onLessLikeThis = { item ->
                                            ChorusCuesSession.markLessLikeArtist(item.primaryArtistKey)
                                            Toast.makeText(context, "We'll show less like this", Toast.LENGTH_SHORT).show()
                                        },
                                        onResetFeed = {
                                            ChorusCuesSession.startDiscovery(
                                                header = flowState.discoveryHeader,
                                                excludedIds = ChorusCuesSession.excludedDiscoveryIds,
                                                excludedArtworkKeys = ChorusCuesSession.excludedDiscoveryArtworkKeys,
                                            )
                                            Toast.makeText(context, "Generating Fresh ChorusCues", Toast.LENGTH_SHORT).show()
                                        },
                                        onSettings = { navController.navigate("settings/chorus_cues") },
                                        onDismiss = menuState::dismiss,
                                    )
                                }
                            },
                        ),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = stringResource(R.string.more_options),
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }

        // Full-screen expandable lyrics overlay (stays inside ChorusCues)
        val isNothing = MaterialTheme.isNothingTheme
        val nothingTokens = MaterialTheme.nothing
        AnimatedVisibility(
            visible = lyricsExpanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (isNothing) nothingTokens.canvas else Color.Black.copy(alpha = 0.94f))
                    .windowInsetsPadding(WindowInsets.safeDrawing),
            ) {
                InlineLyricsView(
                    mediaMetadata = currentMetadata,
                    showLyrics = true,
                    positionProvider = { playerConnection.player.currentPosition },
                )
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(16.dp)
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(
                            if (isNothing) nothingTokens.surface1 else Color.White.copy(alpha = 0.12f),
                        )
                        .border(
                            1.dp,
                            if (isNothing) nothingTokens.border else Color.White.copy(alpha = 0.18f),
                            CircleShape,
                        )
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button,
                        ) { lyricsExpanded = false },
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.close),
                        tint = if (isNothing) nothingTokens.textPrimary else Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }

    playlistTarget?.let { song ->
        AddToPlaylistDialog(
            isVisible = true,
            onGetSong = { playlist ->
                database.transaction { insert(song.toMediaMetadata()) }
                scope.launch(Dispatchers.IO) {
                    playlist.playlist.browseId?.let { browseId ->
                        YouTube.addToPlaylist(browseId, song.id)
                    }
                }
                listOf(song.id)
            },
            onDismiss = { playlistTarget = null },
        )
    }
}

@Composable
private fun LyricPreviewCapsule(
    lyricsText: String?,
    positionMs: Long,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val parsedLines = remember(lyricsText) {
        if (lyricsText != null && lyricsText.contains("[")) {
            parseChorusLyricsToSynced(lyricsText).filter { !it.isGap && it.text.isNotBlank() }
        } else {
            emptyList()
        }
    }

    // Smooth 60/120fps local clock driven strictly inside the draw phase (exact same tech as Full Player).
    // Eliminates 20Hz root recompositions and choppy whole-word alpha jumps.
    val smoothClock = remember { mutableLongStateOf(positionMs) }
    LaunchedEffect(positionMs, isPlaying) {
        val anchorMs = positionMs
        val anchorNanos = System.nanoTime()
        smoothClock.longValue = anchorMs
        if (isPlaying) {
            while (true) {
                withFrameNanos { frameNanos ->
                    val elapsedMs = ((frameNanos - anchorNanos) / 1_000_000L).coerceAtLeast(0L)
                    smoothClock.longValue = anchorMs + elapsedMs
                }
            }
        }
    }

    val activeLineObj = remember(positionMs, parsedLines) {
        if (parsedLines.isNotEmpty()) {
            val idx = parsedLines.indexOfLast { it.timeMs <= positionMs + 60L }
            parsedLines.getOrNull(if (idx >= 0) idx else 0)
        } else {
            null
        }
    }
    val activeLine = activeLineObj?.text
        ?: lyricsText?.lines()?.firstOrNull { it.isNotBlank() }.orEmpty()
    val capsuleBg = if (isNothing) nothingTokens.surface1 else Color.Black.copy(alpha = 0.50f)
    val capsuleBorder = if (isNothing) nothingTokens.border else Color.White.copy(alpha = 0.20f)
    val capsuleInk = if (isNothing) nothingTokens.textPrimary else Color.White
    val activeWordColor = if (isNothing) NothingRed else Color.White
    val lineStyle = MaterialTheme.typography.bodyLarge.copy(
        fontWeight = FontWeight.Bold,
        fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
    )

    AnimatedVisibility(
        visible = activeLine.isNotBlank(),
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        Box(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(capsuleBg)
                .border(1.dp, capsuleBorder, RoundedCornerShape(22.dp))
                .animateContentSize(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.lyrics),
                    contentDescription = null,
                    tint = capsuleInk.copy(alpha = 0.9f),
                    modifier = Modifier.size(16.dp),
                )
                AnimatedContent(
                    targetState = activeLineObj ?: activeLine,
                    transitionSpec = {
                        (fadeIn(tween(220)) + slideInVertically(tween(260)) { it / 2 })
                            .togetherWith(fadeOut(tween(180)) + slideOutVertically(tween(220)) { -it / 2 })
                            .using(SizeTransform(clip = true))
                    },
                    label = "LyricPreviewText",
                ) { target ->
                    val lineObj = target as? pushkar.chorus.music.lyrics.synced.LyricLine
                    if (lineObj != null) {
                        SweptLyricLine(
                            line = lineObj,
                            clock = smoothClock,
                            color = activeWordColor,
                            dimAlpha = 0.42f,
                            glowAlpha = 0f,
                            style = lineStyle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            feather = true,
                            rise = false,
                        )
                    } else {
                        Text(
                            text = target.toString(),
                            style = lineStyle,
                            color = capsuleInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowGlassIconButton(
    icon: Int,
    label: String,
    tint: Color = Color.White,
    containerColor: Color = Color.Black.copy(alpha = 0.45f),
    borderColor: Color = Color.White.copy(alpha = 0.20f),
    enabled: Boolean = true,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (active) tint.copy(alpha = 0.22f) else containerColor)
            .border(
                1.dp,
                if (active) tint.copy(alpha = 0.65f) else borderColor,
                CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClickLabel = label,
                onClick = onClick,
            )
            .semantics { contentDescription = label },
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = if (enabled) tint else tint.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun FlowDownloadGlassButton(
    downloadState: Int?,
    tint: Color = Color.White,
    containerColor: Color = Color.Black.copy(alpha = 0.45f),
    borderColor: Color = Color.White.copy(alpha = 0.20f),
    onClick: () -> Unit,
) {
    when (downloadState) {
        Download.STATE_COMPLETED -> {
            FlowGlassIconButton(
                icon = R.drawable.offline,
                label = stringResource(R.string.remove_download),
                tint = tint,
                containerColor = containerColor,
                borderColor = borderColor,
                active = true,
                onClick = onClick,
            )
        }
        Download.STATE_QUEUED,
        Download.STATE_DOWNLOADING -> {
            val label = stringResource(R.string.downloading)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(containerColor)
                    .border(1.dp, borderColor, CircleShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                        onClickLabel = label,
                        onClick = onClick,
                    )
                    .semantics { contentDescription = label },
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    strokeWidth = 2.dp,
                    color = tint,
                )
            }
        }
        else -> {
            FlowGlassIconButton(
                icon = R.drawable.download,
                label = stringResource(R.string.action_download),
                tint = tint,
                containerColor = containerColor,
                borderColor = borderColor,
                onClick = onClick,
            )
        }
    }
}
