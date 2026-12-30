@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package pushkar.chorus.music.ui.screens.playlist

import androidx.compose.foundation.clickable
import androidx.compose.material3.OutlinedButton

import pushkar.chorus.music.ui.utils.resize
import pushkar.chorus.music.ui.utils.refreshPlaylistSongsMetadataAndArtwork
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarIconButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.util.fastForEachIndexed
import androidx.compose.ui.util.fastForEachReversed
import androidx.compose.ui.util.fastSumBy
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.utils.completed
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.LocalSyncUtils
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.PlaylistEditLockKey
import pushkar.chorus.music.constants.PlaylistSongSortDescendingKey
import pushkar.chorus.music.constants.PlaylistSongSortType
import pushkar.chorus.music.constants.PlaylistSongSortTypeKey
import pushkar.chorus.music.constants.SwipeToRemoveSongKey
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.PlaylistSong
import pushkar.chorus.music.db.entities.PlaylistSongMap
import pushkar.chorus.music.extensions.move
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.playback.queues.ListQueue
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.component.ActionPromptDialog
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.DraggableScrollbar
import pushkar.chorus.music.ui.component.EmptyPlaceholder
import pushkar.chorus.music.ui.component.IconButton
import androidx.compose.foundation.layout.systemBars
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.component.LocalMenuState
import pushkar.chorus.music.ui.component.OnlineBlur
import pushkar.chorus.music.ui.component.OverlayEditButton
import pushkar.chorus.music.ui.component.SongListItem
import pushkar.chorus.music.ui.component.YouTubeListItem
import pushkar.chorus.music.ui.component.SortHeader
import pushkar.chorus.music.ui.component.TextFieldDialog
import pushkar.chorus.music.ui.menu.CustomThumbnailMenu
import pushkar.chorus.music.ui.component.ExpandableText
import pushkar.chorus.music.ui.menu.LocalPlaylistMenu
import pushkar.chorus.music.ui.menu.SelectionSongMenu
import pushkar.chorus.music.ui.menu.SongMenu
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.listItemShape
import pushkar.chorus.music.utils.makeTimeString
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import android.widget.Toast
import pushkar.chorus.music.utils.reportException
import pushkar.chorus.music.viewmodels.LocalPlaylistViewModel
import com.yalantis.ucrop.UCrop
import io.ktor.client.plugins.ClientRequestException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.LocalDateTime

@SuppressLint("RememberReturnType")
@Composable
fun MyPlaylistScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: LocalPlaylistViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val menuState = LocalMenuState.current
    val database = LocalDatabase.current
    val haptic = LocalHapticFeedback.current
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()

    val playlist by viewModel.playlist.collectAsState()
    val songs by viewModel.playlistSongs.collectAsState()

    val mutableSongs = remember { mutableStateListOf<PlaylistSong>() }
    val playlistLength =
        remember(songs) {
            songs.fastSumBy { it.song.song.duration }
        }
    val (sortType, onSortTypeChange) = rememberEnumPreference(
        PlaylistSongSortTypeKey,
        PlaylistSongSortType.CUSTOM
    )
    val (sortDescending, onSortDescendingChange) = rememberPreference(
        PlaylistSongSortDescendingKey,
        true
    )
    var locked by rememberPreference(PlaylistEditLockKey, defaultValue = true)

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var isSearching by rememberSaveable { mutableStateOf(false) }

    var query by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue())
    }

    val filteredSongs =
        remember(songs, query) {
            if (query.text.isEmpty()) {
                songs
            } else {
                songs.filter { song ->
                    song.song.song.title
                        .contains(query.text, ignoreCase = true) ||
                            song.song.artists
                                .fastAny { it.name.contains(query.text, ignoreCase = true) }
                }
            }
        }

    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
        if (isSearching) {
            focusRequester.requestFocus()
        }
    }

    LaunchedEffect(songs) {
        if (songs.isNotEmpty()) {
            viewModel.fetchSuggestions()
        }
    }

    var inSelectMode by rememberSaveable { mutableStateOf(false) }
    val selection = rememberSaveable(
        saver = listSaver<MutableList<Int>, Int>(
            save = { it.toList() },
            restore = { it.toMutableStateList() }
        )
    ) { mutableStateListOf() }
    val onExitSelectionMode = {
        inSelectMode = false
        selection.clear()
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            coroutineScope.launch(Dispatchers.IO) {
                try {
                    context.contentResolver.openOutputStream(uri)?.use { outputStream ->
                        outputStream.bufferedWriter().use { writer ->
                            writer.write("Title,Artist,Album,Duration,URL\n")
                            songs.forEach { playlistSong ->
                                val song = playlistSong.song
                                val title = song.song.title.replace("\"", "\"\"")
                                val artist = song.artists.joinToString(", ") { it.name }.replace("\"", "\"\"")
                                val album = song.album?.title?.replace("\"", "\"\"") ?: ""
                                val duration = song.song.duration
                                val url = "https://music.youtube.com/watch?v=${song.song.id}"
                                writer.write("\"$title\",\"$artist\",\"$album\",$duration,$url\n")
                            }
                        }
                    }
                    withContext(Dispatchers.Main) {
                        snackbarHostState.showSnackbar(context.getString(R.string.export_successful))
                    }
                } catch (e: Exception) {
                    reportException(e)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }
    }

    if (isSearching) {
        BackHandler {
            isSearching = false
            query = TextFieldValue()
        }
    } else if (inSelectMode) {
        BackHandler(onBack = onExitSelectionMode)
    }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    val isBlendPlaylist = playlist?.playlist?.id?.startsWith("chorus_blend_") == true
    val editable: Boolean = playlist?.playlist?.isEditable == true && !isBlendPlaylist

    LaunchedEffect(songs) {
        selection.fastForEachReversed { mapId ->
            if (songs.find { it.map.id == mapId } == null) {
                selection.remove(Integer.valueOf(mapId))
            }
        }
    }

    LaunchedEffect(songs) {
        mutableSongs.apply {
            clear()
            addAll(songs)
        }
        if (songs.isEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it.song.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it.song.id]?.state == Download.STATE_QUEUED ||
                                downloads[it.song.id]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it.song.id]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    var showEditDialog by remember {
        mutableStateOf(false)
    }

    if (showEditDialog && !isBlendPlaylist) {
        playlist?.playlist?.let { playlistEntity ->
            TextFieldDialog(
                icon = {
                    Icon(
                        painter = painterResource(R.drawable.edit),
                        contentDescription = null
                    )
                },
                title = { Text(text = stringResource(R.string.edit_playlist)) },
                onDismiss = { showEditDialog = false },
                initialTextFieldValue = TextFieldValue(
                    playlistEntity.name,
                    TextRange(playlistEntity.name.length)
                ),
                onDone = { name ->
                    database.query {
                        update(
                            playlistEntity.copy(
                                name = name,
                                lastUpdateTime = LocalDateTime.now()
                            )
                        )
                    }
                    viewModel.viewModelScope.launch(Dispatchers.IO) {
                        playlistEntity.browseId?.let { YouTube.renamePlaylist(it, name) }
                    }
                },
            )
        }
    }

    var showRemoveDownloadDialog by remember {
        mutableStateOf(false)
    }

    if (showRemoveDownloadDialog) {
        DefaultDialog(
            onDismiss = { showRemoveDownloadDialog = false },
            content = {
                Text(
                    text = stringResource(
                        R.string.remove_download_playlist_confirm,
                        playlist?.playlist!!.name
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp),
                )
            },
            buttons = {
                TextButton(
                    onClick = { showRemoveDownloadDialog = false },
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }

                TextButton(
                    onClick = {
                        showRemoveDownloadDialog = false
                        if (!editable) {
                            database.transaction {
                                playlist?.id?.let { clearPlaylist(it) }
                            }
                        }
                        songs.forEach { song ->
                            DownloadService.sendRemoveDownload(
                                context,
                                ExoDownloadService::class.java,
                                song.song.id,
                                false
                            )
                        }
                    }
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            },
        )
    }

    var showDeletePlaylistDialog by remember {
        mutableStateOf(false)
    }
    if (showDeletePlaylistDialog && !isBlendPlaylist) {
        DefaultDialog(
            onDismiss = { showDeletePlaylistDialog = false },
            content = {
                Text(
                    text = stringResource(
                        R.string.delete_playlist_confirm,
                        playlist?.playlist!!.name
                    ),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = 18.dp)
                )
            },
            buttons = {
                TextButton(
                    onClick = {
                        showDeletePlaylistDialog = false
                    }
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showDeletePlaylistDialog = false
                        database.query {
                            playlist?.let { delete(it.playlist) }
                        }
                        viewModel.viewModelScope.launch(Dispatchers.IO) {
                            playlist?.playlist?.browseId?.let { YouTube.deletePlaylist(it) }
                        }
                        navController.popBackStack()
                    }
                ) {
                    Text(text = stringResource(android.R.string.ok))
                }
            }
        )
    }

    val headerItems = 2
    val lazyListState = rememberLazyListState()
    var dragInfo by remember {
        mutableStateOf<Pair<Int, Int>?>(null)
    }
    val reorderableState = rememberReorderableLazyListState(
        lazyListState = lazyListState,
        scrollThresholdPadding = LocalPlayerAwareWindowInsets.current.asPaddingValues()
    ) { from, to ->
        if (to.index >= headerItems && from.index >= headerItems) {
            val currentDragInfo = dragInfo
            dragInfo = if (currentDragInfo == null) {
                (from.index - headerItems) to (to.index - headerItems)
            } else {
                currentDragInfo.first to (to.index - headerItems)
            }

            mutableSongs.move(from.index - headerItems, to.index - headerItems)
        }
    }

    LaunchedEffect(reorderableState.isAnyItemDragging) {
        if (!reorderableState.isAnyItemDragging) {
            dragInfo?.let { (from, to) ->
                database.transaction {
                    move(viewModel.playlistId, from, to)
                }

                if (viewModel.playlist.value?.playlist?.browseId != null) {
                    viewModel.viewModelScope.launch(Dispatchers.IO) {
                        val playlistSongMap = database.playlistSongMaps(viewModel.playlistId, 0)
                        val successorIndex = if (from > to) to else to + 1
                        val successorSetVideoId = playlistSongMap.getOrNull(successorIndex)?.setVideoId

                        playlistSongMap.getOrNull(from)?.setVideoId?.let { setVideoId ->
                            val browseId = viewModel.playlist.value?.playlist?.browseId
                            if (browseId != null) {
                                YouTube.moveSongPlaylist(
                                    browseId,
                                    setVideoId,
                                    successorSetVideoId
                                )
                            }
                        }
                    }
                }

                dragInfo = null
            }
        }
    }

    val showTopBarTitle by remember {
        derivedStateOf {
            lazyListState.firstVisibleItemIndex > 0
        }
    }

    val hazeState = remember { HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = lazyListState,
            modifier = Modifier.hazeSource(state = hazeState),
            contentPadding = if (isSearching || playlist == null) {
                LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime).asPaddingValues()
            } else {
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
                    .union(WindowInsets.ime)
                    .asPaddingValues()
            },
        ) {
            playlist?.let { playlist ->
                if (!isSearching) {
                    item(key = "playlist_header") {
                        MyPlaylistHeader(
                            playlist = playlist,
                            songs = songs,
                            onShowEditDialog = { if (!isBlendPlaylist) showEditDialog = true },
                            onShowRemoveDownloadDialog = { showRemoveDownloadDialog = true },
                            onshowDeletePlaylistDialog = { if (!isBlendPlaylist) showDeletePlaylistDialog = true },
                            onStartSearch = { isSearching = true },
                            onExport = { exportCsvLauncher.launch("${playlist.playlist.name}_export.csv") },
                            onSync = {
                                viewModel.syncPlaylist(
                                    onDone = {
                                        coroutineScope.launch(Dispatchers.Main) {
                                            snackbarHostState.showSnackbar(context.getString(R.string.playlist_synced))
                                        }
                                    }
                                )
                            },
                            snackbarHostState = snackbarHostState,
                            modifier = Modifier.animateItem()
                        )
                    }

                    // Inline Chorus Blend member bar inside the existing playlist screen
                    if (playlist.playlist.id.startsWith("chorus_blend_")) {
                        item(key = "blend_member_bar") {
                            val blendVersion by pushkar.chorus.music.blend.BlendStore.version.collectAsState()
                            val blendToken = playlist.playlist.id.removePrefix("chorus_blend_")
                            val blend = remember(blendToken, blendVersion) {
                                pushkar.chorus.music.blend.BlendStore.loadCachedBlend(context, blendToken)
                            }
                            var showAllMembers by remember { mutableStateOf(false) }
                            var refreshing by remember { mutableStateOf(false) }
                            val blendSyncScope = androidx.compose.runtime.rememberCoroutineScope()
                            if (blend != null) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { showAllMembers = true },
                                    ) {
                                        pushkar.chorus.music.ui.component.BlendAvatarStack(
                                            members = blend.members,
                                            maxVisible = 3,
                                            avatarSize = 26.dp,
                                            onOverflowClick = { showAllMembers = true },
                                        )
                                        Column {
                                            Text(
                                                text = if (blend.members.size > 3) {
                                                    "+${blend.members.size - 3} others · View all"
                                                } else {
                                                    blend.members.joinToString(", ") { it.displayName }
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                            )
                                            Text(
                                                text = "Updates daily",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (!refreshing) {
                                                refreshing = true
                                                blendSyncScope.launch {
                                                    val _ = runCatching {
                                                        val snap = pushkar.chorus.music.blend.BlendApi.buildLocalSnapshot(context, database)
                                                        pushkar.chorus.music.blend.BlendApi.syncBlend(context, blendToken, snap)
                                                            .onSuccess { fresh ->
                                                                pushkar.chorus.music.blend.BlendApi.ensureLocalPlaylist(database, fresh)
                                                            }
                                                    }
                                                    refreshing = false
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    ) {
                                        Text(if (refreshing) "Syncing..." else "Sync")
                                    }
                                    androidx.compose.material3.Button(
                                        onClick = { navController.navigate("blend_story/${blend.token}") },
                                        shape = RoundedCornerShape(999.dp),
                                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                    ) {
                                        Text("${blend.story.matchScore}% Story")
                                    }
                                }
                                if (showAllMembers) {
                                    androidx.compose.ui.window.Dialog(onDismissRequest = { showAllMembers = false }) {
                                        Surface(
                                            shape = RoundedCornerShape(24.dp),
                                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(20.dp),
                                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Text(
                                                    text = "Blend Members (${blend.members.size}/10)",
                                                    style = MaterialTheme.typography.titleMedium,
                                                )
                                                blend.members.forEach { member ->
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                                    ) {
                                                        pushkar.chorus.music.ui.component.BlendMemberAvatar(member, size = 34.dp)
                                                        Text(member.displayName, style = MaterialTheme.typography.bodyMedium)
                                                    }
                                                }
                                                OutlinedButton(
                                                    onClick = { showAllMembers = false },
                                                    shape = RoundedCornerShape(999.dp),
                                                    modifier = Modifier.fillMaxWidth(),
                                                ) {
                                                    Text("Close")
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (playlist.songCount == 0 && playlist.playlist.remoteSongCount == 0) {
                    item(key = "empty_placeholder") {
                        EmptyPlaceholder(
                            icon = R.drawable.music_note,
                            text = stringResource(R.string.playlist_is_empty),
                            modifier = Modifier.animateItem()
                        )
                    }
                } else {

                    item(key = "controls_row") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .animateItem(),
                        ) {
                            SortHeader(
                                sortType = sortType,
                                sortDescending = sortDescending,
                                onSortTypeChange = onSortTypeChange,
                                onSortDescendingChange = onSortDescendingChange,
                                sortTypeText = { sortType ->
                                    when (sortType) {
                                        PlaylistSongSortType.CUSTOM -> R.string.sort_by_custom
                                        PlaylistSongSortType.CREATE_DATE -> R.string.sort_by_create_date
                                        PlaylistSongSortType.NAME -> R.string.sort_by_name
                                        PlaylistSongSortType.ARTIST -> R.string.sort_by_artist
                                        PlaylistSongSortType.PLAY_TIME -> R.string.sort_by_play_time
                                    }
                                },
                                modifier = Modifier.weight(1f),
                            )
                            if (editable) {
                                val description = if (locked) "Unlock playlist" else "Lock playlist"
                                TooltipBox(
                                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                                    tooltip = { PlainTooltip { Text(description) } },
                                    state = rememberTooltipState(),
                                ) {
                                    FilledIconToggleButton(
                                        checked = locked,
                                        onCheckedChange = { locked = it },
                                        colors = if (MaterialTheme.isNothingTheme) {
                                            IconButtonDefaults.filledIconToggleButtonColors(
                                                checkedContainerColor = NothingRed,
                                                checkedContentColor = Color.White,
                                            )
                                        } else {
                                            IconButtonDefaults.filledIconToggleButtonColors()
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp),
                                    ) {
                                        if (locked) {
                                            Icon(
                                                painter = painterResource(R.drawable.lock),
                                                contentDescription = description,
                                            )
                                        } else {
                                            Icon(
                                                painter = painterResource(R.drawable.lock_open),
                                                contentDescription = description,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = if (isSearching) filteredSongs else mutableSongs,
                key = { _, song -> song.map.id },
            ) { index, song ->
                ReorderableItem(
                    state = reorderableState,
                    key = song.map.id,
                ) {
                    val currentItem by rememberUpdatedState(song)

                    fun deleteFromPlaylist() {
                        database.transaction {
                            coroutineScope.launch {
                                playlist?.playlist?.browseId?.let { browseId ->
                                    val setVideoId = getSetVideoId(currentItem.map.songId)
                                    setVideoId?.setVideoId?.let { setVideoIdValue ->
                                        YouTube.removeFromPlaylist(
                                            browseId,
                                            currentItem.map.songId,
                                            setVideoIdValue
                                        )
                                    }
                                }
                            }
                            move(
                                currentItem.map.playlistId,
                                currentItem.map.position,
                                Int.MAX_VALUE
                            )
                            delete(currentItem.map.copy(position = Int.MAX_VALUE))
                        }
                    }

                    val swipeRemoveEnabled by rememberPreference(SwipeToRemoveSongKey, defaultValue = false)
                    val canSwipeRemove = swipeRemoveEnabled && !isBlendPlaylist
                    val dismissBoxState =
                        rememberSwipeToDismissBoxState(
                            positionalThreshold = { totalDistance -> totalDistance }
                        )
                    var processedDismiss by remember { mutableStateOf(false) }
                    LaunchedEffect(dismissBoxState.currentValue) {
                        val dv = dismissBoxState.currentValue
                        if (canSwipeRemove && !processedDismiss && (
                                dv == SwipeToDismissBoxValue.StartToEnd ||
                                dv == SwipeToDismissBoxValue.EndToStart
                            )
                        ) {
                            processedDismiss = true
                            deleteFromPlaylist()
                        }
                        if (dv == SwipeToDismissBoxValue.Settled) {
                            processedDismiss = false
                        }
                    }

                    val onCheckedChange: (Boolean) -> Unit = {
                        if (it) {
                            selection.add(song.map.id)
                        } else {
                            selection.remove(Integer.valueOf(song.map.id))
                        }
                    }

                    val content: @Composable () -> Unit = {
                        SongListItem(
                            song = song.song,
                            isActive = song.song.id == mediaMetadata?.id,
                            isPlaying = isPlaying,
                            showInLibraryIcon = true,
                            shape = listItemShape(
                                index = index,
                                count = if (isSearching) filteredSongs.size else mutableSongs.size
                            ),
                            trailingContent = {
                                if (inSelectMode) {
                                    Checkbox(
                                        checked = selection.contains(song.map.id),
                                        onCheckedChange = onCheckedChange
                                    )
                                } else {
                                    // Per-song Blend member attribution avatars (1, 2, 3 overlapping + clickable +N)
                                    if (playlist?.playlist?.id?.startsWith("chorus_blend_") == true) {
                                        val cachedBlend = remember(playlist?.playlist?.id) {
                                            pushkar.chorus.music.blend.BlendStore.loadCachedBlend(
                                                context,
                                                playlist?.playlist?.id?.removePrefix("chorus_blend_"),
                                            )
                                        }
                                        val blendTrack = remember(cachedBlend, song.song.id) {
                                            cachedBlend?.tracks?.firstOrNull { it.track.id == song.song.id }
                                        }
                                        if (cachedBlend != null && blendTrack != null) {
                                            val memberMap = remember(cachedBlend.members) {
                                                cachedBlend.members.associateBy { it.userId }
                                            }
                                            val contributors = remember(blendTrack, memberMap) {
                                                blendTrack.fromUserIds.mapNotNull { memberMap[it] }.ifEmpty {
                                                    blendTrack.fromNames.mapIndexed { idx, n ->
                                                        cachedBlend.members.firstOrNull { it.displayName.equals(n, ignoreCase = true) }
                                                            ?: pushkar.chorus.music.blend.BlendMember("n_$idx", n)
                                                    }
                                                }
                                            }
                                            if (contributors.isNotEmpty()) {
                                                pushkar.chorus.music.ui.component.BlendAvatarStack(
                                                    members = contributors,
                                                    maxVisible = 3,
                                                    avatarSize = 22.dp,
                                                )
                                            }
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            menuState.show {
                                                SongMenu(
                                                    originalSong = song.song,
                                                    playlistSong = song,
                                                    playlistBrowseId = playlist?.playlist?.browseId,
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

                                    if (sortType == PlaylistSongSortType.CUSTOM && !locked && !inSelectMode && !isSearching && editable) {
                                        IconButton(
                                            onClick = { },
                                            modifier = Modifier.draggableHandle(),
                                        ) {
                                            Icon(
                                                painter = painterResource(R.drawable.drag_handle),
                                                contentDescription = null,
                                            )
                                        }
                                    }
                                }
                            },
                            modifier =
                            Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectMode) {
                                            onCheckedChange(!selection.contains(song.map.id))
                                        } else if (song.song.id == mediaMetadata?.id) {
                                            playerConnection.togglePlayPause()
                                        } else {
                                            playerConnection.playQueue(
                                                ListQueue(
                                                    title = playlist?.playlist?.name.orEmpty(),
                                                    items = songs.map { it.song.toMediaItem() },
                                                    startIndex = songs.indexOfFirst { it.map.id == song.map.id },
                                                ),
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

                    if (locked || inSelectMode || !canSwipeRemove) {
                        Box(modifier = Modifier.animateItem()) {
                            content()
                        }
                    } else {
                        SwipeToDismissBox(
                            state = dismissBoxState,
                            backgroundContent = {},
                            modifier = Modifier.animateItem()
                        ) {
                            content()
                        }
                    }
                }
            }

            item(key = "bottom_spacer") {
                Spacer(Modifier.height(50.dp))
            }
        }

        DraggableScrollbar(
            modifier = Modifier
                .padding(
                    LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime)
                        .asPaddingValues()
                )
                .align(Alignment.CenterEnd),
            scrollState = lazyListState,
            headerItems = 2
        )

        val isScrolled by remember {
            derivedStateOf {
                lazyListState.firstVisibleItemIndex > 0 || lazyListState.firstVisibleItemScrollOffset > 0
            }
        }
        val topBlurAlpha by androidx.compose.animation.core.animateFloatAsState(
            targetValue = if (isScrolled) 1f else 0f,
            animationSpec = androidx.compose.animation.core.tween(durationMillis = 220),
            label = "localPlaylistTopBlurAlpha",
        )
        if (topBlurAlpha > 0.01f) {
            TopFadeBlur(
                hazeState = hazeState,
                pageColor = MaterialTheme.colorScheme.background,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarTop + AppBarHeight + 16.dp)
                    .graphicsLayer { alpha = topBlurAlpha },
            )
        }

        TopAppBar(
            title = {
                if (inSelectMode) {
                    Text(pluralStringResource(R.plurals.n_selected, selection.size, selection.size))
                } else if (isSearching) {
                    TextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.search),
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
                } else if (showTopBarTitle) {
                    playlist?.let {
                        pushkar.chorus.music.ui.component.AppTopBarTitle(
                            text = it.playlist.name,
                        )
                    }
                }
            },
            navigationIcon = {
                if (inSelectMode) {
                    TopBarIconButton(
                        onClick = onExitSelectionMode,
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(R.string.close),
                    )
                } else {
                    TopBarBackButton(
                        onClick = {
                            if (isSearching) {
                                isSearching = false
                                query = TextFieldValue()
                            } else {
                                navController.navigateUp()
                            }
                        },
                        onLongClick = {
                            if (!isSearching) {
                                navController.backToMain()
                            }
                        },
                    )
                }
            },
            actions = {
                if (inSelectMode) {
                    Checkbox(
                        checked = selection.size == songs.size && selection.isNotEmpty(),
                        onCheckedChange = {
                            if (selection.size == songs.size) {
                                selection.clear()
                            } else {
                                selection.clear()
                                selection.addAll(songs.map { it.map.id })
                            }
                        }
                    )
                    TopBarIconButton(
                        enabled = selection.isNotEmpty(),
                        onClick = {
                            menuState.show {
                                SelectionSongMenu(
                                    songSelection = selection.mapNotNull { mapId ->
                                        songs.find { it.map.id == mapId }?.song
                                    },
                                    songPosition = selection.mapNotNull { mapId ->
                                        songs.find { it.map.id == mapId }?.map
                                    },
                                    onDismiss = menuState::dismiss,
                                    clearAction = onExitSelectionMode
                                )
                            }
                        },
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = stringResource(R.string.more_options),
                    )
                } else if (!isSearching) {
                    TopBarIconButton(
                        onClick = { isSearching = true },
                        painter = painterResource(R.drawable.search),
                        contentDescription = stringResource(R.string.search),
                    )
                }
            },
            scrollBehavior = scrollBehavior,
            colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent
            )
        )

        SnackbarHost(
            hostState = snackbarHostState,
            modifier =
            Modifier
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.union(WindowInsets.ime))
                .align(Alignment.BottomCenter),
        )
    }
}

@Composable
fun MyPlaylistHeader(
    playlist: Playlist,
    songs: List<PlaylistSong>,
    onShowEditDialog: () -> Unit,
    onShowRemoveDownloadDialog: () -> Unit,
    onshowDeletePlaylistDialog: () -> Unit,
    onStartSearch: () -> Unit,
    onExport: () -> Unit,
    onSync: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier,
) {
    val playerConnection = LocalPlayerConnection.current ?: return
    val isPlaying by playerConnection.isEffectivelyPlaying.collectAsState()
    val mediaMetadata by playerConnection.mediaMetadata.collectAsState()
    val context = LocalContext.current
    val database = LocalDatabase.current
    val menuState = LocalMenuState.current
    val syncUtils = LocalSyncUtils.current
    val scope = rememberCoroutineScope()

    val playlistLength =
        remember(songs) {
            songs.fastSumBy { it.song.song.duration }
        }

    val downloadUtil = LocalDownloadUtil.current
    var downloadState by remember {
        mutableIntStateOf(Download.STATE_STOPPED)
    }

    val liked = playlist.playlist.bookmarkedAt != null
    val isBlendPlaylist = playlist.playlist.id.startsWith("chorus_blend_")
    val editable: Boolean = playlist.playlist.isEditable && !isBlendPlaylist

    val overrideThumbnail = remember {mutableStateOf<String?>(null)}
    var isCustomThumbnail: Boolean = (overrideThumbnail.value ?: playlist.thumbnails.firstOrNull())?.let {
        it.contains("studio_square_thumbnail") ||
            it.contains("playlist_thumbnails") ||
            it.contains("content://${context.packageName}") ||
            it.startsWith("file://")
    } ?: false

    val result = remember { mutableStateOf<Uri?>(null) }
    var pendingCropDestUri by remember { mutableStateOf<Uri?>(null) }
    var showEditNoteDialog by remember { mutableStateOf(false) }

    val cropLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == android.app.Activity.RESULT_OK) {
            val output = res.data?.let { UCrop.getOutput(it) } ?: pendingCropDestUri
            if (output != null) result.value = output
        }
    }

    val (darkMode, _) = rememberEnumPreference(
        DarkModeKey,
        defaultValue = DarkMode.AUTO
    )

    val cropColor = MaterialTheme.colorScheme
    val darkTheme = darkMode == DarkMode.ON || (darkMode == DarkMode.AUTO && isSystemInDarkTheme())

    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { sourceUri ->
            val destFile = java.io.File(context.cacheDir, "playlist_cover_crop_${System.currentTimeMillis()}.jpg")
            val destUri = FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", destFile)
            pendingCropDestUri = destUri

            val options = UCrop.Options().apply {
                setCompressionFormat(Bitmap.CompressFormat.JPEG)
                setCompressionQuality(90)
                setHideBottomControls(true)
                setToolbarTitle(context.getString(R.string.edit_playlist_cover))

                setStatusBarLight(!darkTheme)

                setToolbarColor(cropColor.surface.toArgb())
                setToolbarWidgetColor(cropColor.inverseSurface.toArgb())
                setRootViewBackgroundColor(cropColor.surface.toArgb())
                setLogoColor(cropColor.surface.toArgb())
            }

            val intent = UCrop.of(sourceUri, destUri)
                .withAspectRatio(1f, 1f)
                .withOptions(options)
                .getIntent(context)
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            cropLauncher.launch(intent)
        }
    }

    LaunchedEffect(result.value) {
        val uri = result.value ?: return@LaunchedEffect
        val deleteTemporaryCrop = {
            if (uri.toString().contains("playlist_cover_crop_")) {
                uri.lastPathSegment?.let { seg ->
                    java.io.File(context.cacheDir, seg).takeIf { it.exists() }?.delete()
                }
            }
        }
        val bytes = try {
            withContext(Dispatchers.IO) { uriToByteArray(context, uri) }
        } catch (e: java.io.IOException) {
            deleteTemporaryCrop()
            reportException(e)
            snackbarHostState.showSnackbar(context.getString(R.string.playlist_cover_save_failed))
            return@LaunchedEffect
        }
        if (bytes == null) {
            deleteTemporaryCrop()
            snackbarHostState.showSnackbar(context.getString(R.string.playlist_cover_save_failed))
            return@LaunchedEffect
        }

        val persistentUri = try {
            withContext(Dispatchers.IO) {
                val thumbDir = java.io.File(context.filesDir, "playlist_thumbnails").apply { mkdirs() }
                val destFile = java.io.File(thumbDir, "${playlist.id}_${System.currentTimeMillis()}.jpg")
                destFile.writeBytes(bytes)
                thumbDir.listFiles()
                    ?.filter { it != destFile && it.name.startsWith("${playlist.id}_") }
                    ?.forEach { it.delete() }
                Uri.fromFile(destFile).toString()
            }
        } catch (e: java.io.IOException) {
            deleteTemporaryCrop()
            reportException(e)
            snackbarHostState.showSnackbar(context.getString(R.string.playlist_cover_save_failed))
            return@LaunchedEffect
        }

        deleteTemporaryCrop()

        overrideThumbnail.value = persistentUri
        isCustomThumbnail = true
        database.query {
            update(playlist.playlist.copy(thumbnailUrl = persistentUri))
        }

        val remoteBrowseId = playlist.playlist.browseId
        if (remoteBrowseId != null) {
            withContext(Dispatchers.IO) {
                YouTube.uploadCustomThumbnailLink(
                    remoteBrowseId,
                    bytes
                ).onSuccess { newThumbnailUrl ->
                    overrideThumbnail.value = newThumbnailUrl
                    isCustomThumbnail = true

                    database.query {
                        update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                    }
                }.onFailure {
                    if (it is ClientRequestException) {
                        snackbarHostState.showSnackbar("Applied locally (${it.response.status.value} ${it.response.status.description})")
                    }
                    reportException(it)
                }
            }
        }
    }

    LaunchedEffect(songs) {
        if (songs.isEmpty()) return@LaunchedEffect
        downloadUtil.downloads.collect { downloads ->
            downloadState =
                if (songs.all { downloads[it.song.id]?.state == Download.STATE_COMPLETED }) {
                    Download.STATE_COMPLETED
                } else if (songs.all {
                        downloads[it.song.id]?.state == Download.STATE_QUEUED ||
                                downloads[it.song.id]?.state == Download.STATE_DOWNLOADING ||
                                downloads[it.song.id]?.state == Download.STATE_COMPLETED
                    }
                ) {
                    Download.STATE_DOWNLOADING
                } else {
                    Download.STATE_STOPPED
                }
        }
    }

    val systemBarsTopPadding = WindowInsets.systemBars.asPaddingValues().calculateTopPadding()
    val blurThumb = overrideThumbnail.value ?: playlist.thumbnails.firstOrNull()

    Box(modifier = modifier.fillMaxWidth()) {
        OnlineBlur(
            thumbnailUrl = blurThumb?.resize(600, 600),
            modifier = Modifier.matchParentSize()
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(systemBarsTopPadding + AppBarHeight + 8.dp))
        if (showEditNoteDialog) {
            ActionPromptDialog(
                title = stringResource(R.string.edit_playlist_cover),
                onDismiss = { showEditNoteDialog = false },
                onConfirm = {
                    showEditNoteDialog = false
                    if (!isBlendPlaylist) {
                        pickLauncher.launch(
                            PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                },
                onCancel = { showEditNoteDialog = false }
            ) {
                if (playlist.playlist.browseId != null) {
                    Text(
                        text = stringResource(R.string.edit_playlist_cover_note),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    text = stringResource(R.string.edit_playlist_cover_note_wait),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(if (LocalConfiguration.current.screenWidthDp > 600) 240.dp else 200.dp)
                    .clip(RoundedCornerShape(24.dp))
            ) {
            when {
                isBlendPlaylist -> {
                    val token = playlist.playlist.id.removePrefix("chorus_blend_")
                    val cachedBlend = remember(token) {
                        pushkar.chorus.music.blend.BlendStore.loadCachedBlend(context, token)
                    }
                    val subtitle = remember(cachedBlend) {
                        cachedBlend?.members?.joinToString(" + ") { it.displayName.substringBefore(' ') }.orEmpty()
                    }
                    pushkar.chorus.music.ui.component.BlendCoverArtwork(
                        token = token,
                        memberCount = cachedBlend?.members?.size ?: 2,
                        subtitle = subtitle,
                        cornerRadius = 24.dp,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                playlist.thumbnails.isEmpty() && overrideThumbnail.value == null -> Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.queue_music),
                            contentDescription = null,
                            modifier = Modifier.size(80.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                overrideThumbnail.value != null || playlist.thumbnails.size == 1 -> {
                    AsyncImage(
                        model = (overrideThumbnail.value ?: playlist.thumbnails[0]).resize(1200, 1200),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (editable) {
                        OverlayEditButton(
                            visible = true,
                            alignment = Alignment.BottomEnd,
                            onClick = {
                                if (isCustomThumbnail) {
                                    menuState.show(
                                        {
                                            CustomThumbnailMenu(
                                                onEdit = {
                                                    if (!isBlendPlaylist) {
                                                        pickLauncher.launch(
                                                            PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                },
                                                onRemove = {
                                                    java.io.File(context.filesDir, "playlist_thumbnails")
                                                        .listFiles()
                                                        ?.filter { it.name.startsWith("${playlist.id}_") }
                                                        ?.forEach { it.delete() }
                                                    val remoteBrowseId = playlist.playlist.browseId
                                                    when {
                                                        remoteBrowseId == null -> {
                                                            overrideThumbnail.value = null
                                                            database.query {
                                                                update(playlist.playlist.copy(thumbnailUrl = null))
                                                            }
                                                        }
                                                        else -> {
                                                            scope.launch(Dispatchers.IO) {
                                                                YouTube.removeThumbnailPlaylist(remoteBrowseId).onSuccess { newThumbnailUrl ->
                                                                    overrideThumbnail.value = newThumbnailUrl
                                                                    database.query {
                                                                        update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                                                                    }
                                                                }.onFailure {
                                                                    overrideThumbnail.value = null
                                                                    database.query {
                                                                        update(playlist.playlist.copy(thumbnailUrl = null))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    isCustomThumbnail = false
                                                },
                                                onDismiss = menuState::dismiss
                                            )
                                        }
                                    )
                                } else {
                                    showEditNoteDialog = true
                                }
                            }
                        )
                    }
                }
                else -> {
                    Box(modifier = Modifier.fillMaxSize()) {
                        listOf(
                            Alignment.TopStart,
                            Alignment.TopEnd,
                            Alignment.BottomStart,
                            Alignment.BottomEnd,
                        ).fastForEachIndexed { index, alignment ->
                            AsyncImage(
                                model = playlist.thumbnails.getOrNull(index)?.resize(1200, 1200),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .align(alignment)
                                    .fillMaxSize(0.5f)
                            )
                        }
                    }
                    if (editable) {
                        OverlayEditButton(
                            visible = true,
                            alignment = Alignment.BottomEnd,
                            onClick = {
                                if (isCustomThumbnail) {
                                    menuState.show(
                                        {
                                            CustomThumbnailMenu(
                                                onEdit = {
                                                    if (!isBlendPlaylist) {
                                                        pickLauncher.launch(
                                                            PickVisualMediaRequest(mediaType = ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                },
                                                onRemove = {
                                                    java.io.File(context.filesDir, "playlist_thumbnails")
                                                        .listFiles()
                                                        ?.filter { it.name.startsWith("${playlist.id}_") }
                                                        ?.forEach { it.delete() }
                                                    val remoteBrowseId = playlist.playlist.browseId
                                                    when {
                                                        remoteBrowseId == null -> {
                                                            overrideThumbnail.value = null
                                                            database.query {
                                                                update(playlist.playlist.copy(thumbnailUrl = null))
                                                            }
                                                        }
                                                        else -> {
                                                            scope.launch(Dispatchers.IO) {
                                                                YouTube.removeThumbnailPlaylist(remoteBrowseId).onSuccess { newThumbnailUrl ->
                                                                    overrideThumbnail.value = newThumbnailUrl
                                                                    database.query {
                                                                        update(playlist.playlist.copy(thumbnailUrl = newThumbnailUrl))
                                                                    }
                                                                }.onFailure {
                                                                    overrideThumbnail.value = null
                                                                    database.query {
                                                                        update(playlist.playlist.copy(thumbnailUrl = null))
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }
                                                    isCustomThumbnail = false
                                                },
                                                onDismiss = menuState::dismiss
                                            )
                                        }
                                    )
                                } else {
                                    showEditNoteDialog = true
                                }
                            }
                        )
                    }
                }
            }
        }
        }

        Text(
            text = playlist.playlist.name,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 32.dp)
        )

        Spacer(modifier = Modifier.height(12.dp))

        val remoteSongCount = playlist.playlist.remoteSongCount
        val songCount = if (playlist.songCount == 0 && remoteSongCount != null) {
            remoteSongCount
        } else {
            playlist.songCount
        }
        Text(
            text = buildString {
                append(pluralStringResource(R.plurals.n_song, songCount, songCount))
                if (playlistLength > 0) {
                    append(" \u2022 ")
                    append(makeTimeString(playlistLength * 1000L))
                }
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
        )

        Spacer(modifier = Modifier.height(24.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            val isCurrentPlaylistLoaded = mediaMetadata?.let { meta ->
                meta.album?.id == playlist.playlist.id || songs.any { it.song.id == meta.id }
            } == true
            val isCurrentPlaylistPlaying = isPlaying && isCurrentPlaylistLoaded
            TextButton(
                onClick = {
                    if (isCurrentPlaylistLoaded) {
                        playerConnection.togglePlayPause()
                    } else {
                        playerConnection.playQueue(
                            ListQueue(
                                title = playlist.playlist.name,
                                items = songs.map { it.song.toMediaItem() },
                            )
                        )
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    painter = painterResource(if (isCurrentPlaylistPlaying) R.drawable.pause else R.drawable.play),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(if (isCurrentPlaylistPlaying) R.string.pause else R.string.play),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            TextButton(
                onClick = {
                    playerConnection.playQueue(
                        ListQueue(
                            title = playlist.playlist.name,
                            items = songs.shuffled().map { it.song.toMediaItem() },
                        )
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape,
                colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Icon(
                    painter = painterResource(R.drawable.shuffle),
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.shuffle),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                onClick = {
                    menuState.show {
                        LocalPlaylistMenu(
                            playlist = playlist,
                            songs = songs,
                            context = context,
                            downloadState = downloadState,
                            onEdit = onShowEditDialog,
                            onSync = onSync,
                            onDelete = onshowDeletePlaylistDialog,
                            onDownload = {
                                when (downloadState) {
                                    Download.STATE_COMPLETED -> onShowRemoveDownloadDialog()
                                    Download.STATE_DOWNLOADING -> {
                                        songs.forEach { song ->
                                            DownloadService.sendRemoveDownload(
                                                context,
                                                ExoDownloadService::class.java,
                                                song.song.id,
                                                false
                                            )
                                        }
                                    }
                                    else -> {
                                        songs.forEach { song ->
                                            val downloadRequest = DownloadRequest
                                                .Builder(song.song.id, song.song.id.toUri())
                                                .setCustomCacheKey(song.song.id)
                                                .setData(song.song.song.title.toByteArray())
                                                .build()
                                            DownloadService.sendAddDownload(
                                                context,
                                                ExoDownloadService::class.java,
                                                downloadRequest,
                                                false
                                            )
                                        }
                                    }
                                }
                            },
                            onExport = {
                                onExport()
                            },
                            onQueue = {
                                playerConnection.addToQueue(
                                    items = songs.map { it.song.toMediaItem() }
                                )
                            },
                            onRefreshArtwork = {
                                scope.launch(Dispatchers.IO) {
                                    refreshPlaylistSongsMetadataAndArtwork(
                                        context = context,
                                        database = database,
                                        playlistThumbnails = playlist.thumbnails,
                                        songs = songs.map { it.song },
                                    )
                                }
                            },
                            onDismiss = { menuState.dismiss() }
                        )
                    }
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.size(48.dp)
            ) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.more_vert),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        if (isBlendPlaylist) {
            val blendToken = playlist.playlist.id.removePrefix("chorus_blend_")
            val blendVer by pushkar.chorus.music.blend.BlendStore.version.collectAsState()
            val cachedBlend = remember(blendToken, blendVer) {
                pushkar.chorus.music.blend.BlendStore.loadCachedBlend(context, blendToken)
            }
            var showBlendStory by remember { mutableStateOf(false) }
            var showSaveFromBlend by remember { mutableStateOf(false) }
            if (cachedBlend != null) {
                val hasUnseen = remember(cachedBlend, blendVer) {
                    pushkar.chorus.music.blend.BlendStore.hasUnseenStory(context, cachedBlend)
                }
                val isNothingBlend = MaterialTheme.isNothingTheme
                val nothingTokens = MaterialTheme.nothing
                val pillBg = if (isNothingBlend) nothingTokens.surface2 else MaterialTheme.colorScheme.surfaceVariant
                val pillFg = if (isNothingBlend) nothingTokens.textPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                val pillBorder = if (isNothingBlend) BorderStroke(nothingTokens.borderWidth, nothingTokens.border) else null
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    pushkar.chorus.music.ui.component.BlendStoryRingButton(
                        token = cachedBlend.token,
                        hasUnseen = hasUnseen,
                        onClick = { showBlendStory = true },
                    )
                    TextButton(
                        onClick = { showSaveFromBlend = true },
                        shape = RoundedCornerShape(999.dp),
                        border = pillBorder,
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            containerColor = pillBg,
                            contentColor = pillFg,
                        ),
                        modifier = Modifier.weight(1f).height(44.dp),
                    ) {
                        Text(
                            text = "Save songs to playlist",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    TextButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "Join my Chorus Blend (${cachedBlend.playlistTitle}): ${cachedBlend.inviteLink}")
                            }
                            context.startActivity(Intent.createChooser(send, "Invite to Chorus Blend"))
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = pillBorder,
                        colors = androidx.compose.material3.ButtonDefaults.textButtonColors(
                            containerColor = pillBg,
                            contentColor = pillFg,
                        ),
                        modifier = Modifier.height(44.dp),
                    ) {
                        Text("Invite", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    }
                }
                val daysAgo = ((System.currentTimeMillis() - cachedBlend.story.lastUpdatedAt) / (24L * 60L * 60L * 1000L)).coerceAtLeast(0L)
                val updatedText = if (daysAgo == 0L) "Updated today" else "Updated ${daysAgo}d ago"
                Text(
                    text = "${cachedBlend.story.matchScore}% match · $updatedText · ${cachedBlend.members.size}/${cachedBlend.maxMembers} members",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                )
                if (showSaveFromBlend) {
                    pushkar.chorus.music.ui.component.SaveFromBlendSheet(
                        blend = cachedBlend,
                        database = database,
                        onDismiss = { showSaveFromBlend = false },
                    )
                }
                if (showBlendStory) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showBlendStory = false },
                        properties = androidx.compose.ui.window.DialogProperties(
                            usePlatformDefaultWidth = false,
                            decorFitsSystemWindows = false,
                        ),
                    ) {
                        pushkar.chorus.music.ui.screens.BlendStoryViewer(
                            blend = cachedBlend,
                            onPlayBlend = {
                                playerConnection.playQueue(
                                    ListQueue(
                                        title = playlist.playlist.name,
                                        items = songs.map { it.song.toMediaItem() },
                                    )
                                )
                            },
                            onClose = { showBlendStory = false },
                        )
                    }
                }
            }
        }

        val staticDescription = remember(songCount, playlistLength, playlist.playlist.id, playlist.playlist.name) {
            val name = playlist.playlist.name
            val trackCountText = context.resources.getQuantityString(R.plurals.n_song, songCount, songCount)
            if (playlist.playlist.id.startsWith("soundprint_mix")) {
                "$name is built from your listening history and saved on-device, featuring $trackCountText.${
                    if (playlistLength > 0) " Combined duration is ${makeTimeString(playlistLength * 1000L)}." else ""
                }"
            } else {
                "$name is a custom playlist featuring $trackCountText.${
                    if (playlistLength > 0) " Combined duration is ${makeTimeString(playlistLength * 1000L)}." else ""
                }"
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
        ) {
            Text(
                text = stringResource(R.string.about_playlist),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            ExpandableText(
                text = staticDescription,
                runs = null,
                collapsedMaxLines = 3
            )
        }
    }
    }
}

@Composable
private fun MetadataChip(
    icon: Int,
    text: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
        border = if (MaterialTheme.isNothingTheme) {
            BorderStroke(MaterialTheme.nothing.borderWidth, MaterialTheme.nothing.border)
        } else {
            null
        },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

fun uriToByteArray(context: Context, uri: Uri): ByteArray? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    } catch (_: SecurityException) {
        null
    }
}
