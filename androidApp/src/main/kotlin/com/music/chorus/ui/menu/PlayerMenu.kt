package pushkar.chorus.music.ui.menu

import android.content.Context
import android.content.res.Configuration
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.media3.common.PlaybackParameters
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import androidx.navigation.NavController
import com.music.innertube.YouTube
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalDownloadUtil
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.EnableExportAsMp3Key
import pushkar.chorus.music.constants.ExportDirectoryUriKey
import pushkar.chorus.music.constants.ExportedSongIdsKey
import pushkar.chorus.music.constants.ExportingSongIdsKey
import pushkar.chorus.music.constants.ListItemHeight
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.playback.ExoDownloadService
import pushkar.chorus.music.ui.component.BottomSheetState
import pushkar.chorus.music.ui.component.ListDialog
import pushkar.chorus.music.ui.component.Material3MenuGroup
import pushkar.chorus.music.ui.component.Material3MenuItemData
import pushkar.chorus.music.ui.component.NewAction
import pushkar.chorus.music.ui.component.NewActionGrid
import pushkar.chorus.music.ui.component.VolumeSlider
import pushkar.chorus.music.ui.components.DevicePickerSheet
import pushkar.chorus.music.utils.rememberPreference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.round

@Composable
fun PlayerMenu(
    mediaMetadata: MediaMetadata?,
    navController: NavController,
    playerBottomSheetState: BottomSheetState,
    isQueueTrigger: Boolean? = false,
    onShowDetailsDialog: () -> Unit,
    onDismiss: () -> Unit,
    onOpenLyricsOptions: (() -> Unit)? = null,
) {
    mediaMetadata ?: return
    val context = LocalContext.current
    val database = LocalDatabase.current
    val playerConnection = LocalPlayerConnection.current ?: return

    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager }
    var systemVolume by remember {
        androidx.compose.runtime.mutableFloatStateOf(
            audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
        )
    }
    var maxSystemVolume by remember {
        androidx.compose.runtime.mutableFloatStateOf(
            audioManager.getStreamMaxVolume(
                android.media.AudioManager.STREAM_MUSIC
            ).toFloat()
        )
    }

    androidx.compose.runtime.DisposableEffect(context) {
        val volumeChangeReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: android.content.Intent) {
                if (intent.action == "android.media.VOLUME_CHANGED_ACTION") {
                    val streamType = intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1)
                    if (streamType == android.media.AudioManager.STREAM_MUSIC) {
                        systemVolume = audioManager.getStreamVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
                        maxSystemVolume =
                            audioManager.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).toFloat()
                    }
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context,
            volumeChangeReceiver,
            android.content.IntentFilter("android.media.VOLUME_CHANGED_ACTION"),
            androidx.core.content.ContextCompat.RECEIVER_EXPORTED
        )
        onDispose {
            context.unregisterReceiver(volumeChangeReceiver)
        }
    }

    val castHandler = remember(playerConnection) {
        try {
            playerConnection.service.castConnectionHandler
        } catch (e: Exception) {
            null
        }
    }
    val isCasting by castHandler?.isCasting?.collectAsState() ?: remember { mutableStateOf(false) }
    val castVolume by castHandler?.castVolume?.collectAsState() ?: remember { mutableFloatStateOf(1f) }
    val castDeviceName by castHandler?.castDeviceName?.collectAsState() ?: remember { mutableStateOf<String?>(null) }

    val librarySong by database.song(mediaMetadata.id).collectAsState(initial = null)
    val coroutineScope = rememberCoroutineScope()

    val download by LocalDownloadUtil.current.getDownload(mediaMetadata.id)
        .collectAsState(initial = null)

    val artists =
        remember(mediaMetadata.artists) {
            mediaMetadata.artists.filter { it.name.isNotBlank() }
        }

    var showChoosePlaylistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val (enableExportAsMp3) = rememberPreference(key = EnableExportAsMp3Key, defaultValue = false)
    val (exportDirectoryUri) = rememberPreference(key = ExportDirectoryUriKey, defaultValue = "")
    val (exportingSongIds) = rememberPreference(key = ExportingSongIdsKey, defaultValue = "")
    val (exportedSongIds) = rememberPreference(key = ExportedSongIdsKey, defaultValue = "")
    val manualVideoIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualVideoIds.collectAsState()
    val manualAudioIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualAudioIds.collectAsState()
    val hasVideo by pushkar.chorus.music.ui.player.MusicVideoEngine.hasVideo.collectAsState()
    val shownVideoId by pushkar.chorus.music.ui.player.MusicVideoEngine.shownVideoId.collectAsState()
    val isVideoActive = mediaMetadata.id !in manualAudioIds &&
        ((hasVideo && shownVideoId == mediaMetadata.id) || mediaMetadata.id in manualVideoIds)

    val isExporting =
        remember(exportingSongIds, mediaMetadata.id) { exportingSongIds.split(",").contains(mediaMetadata.id) }
    val isExported =
        remember(exportedSongIds, mediaMetadata.id) { exportedSongIds.split(",").contains(mediaMetadata.id) }
    val ringtoneViewModel = pushkar.chorus.music.LocalRingtoneViewModel.current

    AddToPlaylistDialog(
        isVisible = showChoosePlaylistDialog,
        onGetSong = { playlist ->
            database.transaction {
                insert(mediaMetadata)
            }
            coroutineScope.launch(Dispatchers.IO) {
                playlist.playlist.browseId?.let { YouTube.addToPlaylist(it, mediaMetadata.id) }
            }
            listOf(mediaMetadata.id)
        },
        onDismiss = {
            showChoosePlaylistDialog = false
        }
    )

    var showSelectArtistDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showSelectArtistDialog) {
        ListDialog(
            onDismiss = { showSelectArtistDialog = false },
        ) {
            items(artists) { artist ->
                Box(
                    contentAlignment = Alignment.CenterStart,
                    modifier =
                        Modifier
                            .fillParentMaxWidth()
                            .height(ListItemHeight)
                            .clickable {
                                pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToArtist(
                                    navController = navController,
                                    bottomSheetState = playerBottomSheetState,
                                    artistName = artist.name,
                                    artistId = artist.id,
                                    mediaMetadata = mediaMetadata,
                                    coroutineScope = coroutineScope,
                                    onBeforeNavigate = {
                                        showSelectArtistDialog = false
                                        onDismiss()
                                    },
                                )
                            }
                            .padding(horizontal = 24.dp),
                ) {
                    Text(
                        text = artist.name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    var showPitchTempoDialog by rememberSaveable {
        mutableStateOf(false)
    }

    var showEqualizerAudioLabSheet by rememberSaveable {
        mutableStateOf(false)
    }

    if (showEqualizerAudioLabSheet) {
        pushkar.chorus.music.ui.player.EqualizerAudioLabSheet(
            equalizerService = playerConnection.service.equalizerService,
            onDismiss = { showEqualizerAudioLabSheet = false },
            onOpenEqualizerSettings = {
                showEqualizerAudioLabSheet = false
                playerBottomSheetState.collapseSoft()
                navController.navigate("settings/equalizer")
                onDismiss()
            },
            onOpenAudioLabSettings = {
                showEqualizerAudioLabSheet = false
                playerBottomSheetState.collapseSoft()
                navController.navigate("settings/audio_lab")
                onDismiss()
            },
        )
    }
    var showDevicePicker by remember { mutableStateOf(false) }

    if (showPitchTempoDialog) {
        TempoPitchDialog(
            onDismiss = { showPitchTempoDialog = false },
        )
    }

    if (showDevicePicker) {
        DevicePickerSheet(
            onDismiss = { showDevicePicker = false },
            onOpenDevicesSettings = {
                showDevicePicker = false
                navController.navigate("settings/devices")
                playerBottomSheetState.collapseSoft()
                onDismiss()
            },
        )
    }

    if (isQueueTrigger != true) {
        if (isCasting && castDeviceName != null) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(top = 24.dp, bottom = 6.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 16.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.cast),
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = stringResource(R.string.casting_to, castDeviceName ?: ""),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    val configuration = LocalConfiguration.current
    val isPortrait = configuration.orientation == Configuration.ORIENTATION_PORTRAIT

    LazyColumn(
        contentPadding = PaddingValues(
            start = 0.dp,
            top = 0.dp,
            end = 0.dp,
            bottom = 8.dp + WindowInsets.systemBars.asPaddingValues().calculateBottomPadding(),
        ),
    ) {
        item {
            val startingRadioText = stringResource(R.string.starting_radio)
            NewActionGrid(
                actions = listOf(
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.radio),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.start_an_radio),
                        onClick = {
                            Toast.makeText(context, startingRadioText, Toast.LENGTH_SHORT).show()
                            playerConnection.startRadioSeamlessly()
                            onDismiss()
                        }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.playlist_add),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.add_to_an_playlist),
                        onClick = { showChoosePlaylistDialog = true }
                    ),
                    NewAction(
                        icon = {
                            Icon(
                                painter = painterResource(R.drawable.share),
                                contentDescription = null,
                                modifier = Modifier.size(32.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        text = stringResource(R.string.share),
                        onClick = {
                            val intent = android.content.Intent().apply {
                                action = android.content.Intent.ACTION_SEND
                                type = "text/plain"
                                putExtra(
                                    android.content.Intent.EXTRA_TEXT,
                                    "https://music.youtube.com/watch?v=${mediaMetadata.id}"
                                )
                            }
                            context.startActivity(android.content.Intent.createChooser(intent, null))
                            onDismiss()
                        }
                    )
                ),
                columns = 3,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 16.dp)
            )
        }

        item {
            val flowManualAudioIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualAudioIds.collectAsState()
            val flowManualVideoIds by pushkar.chorus.music.ui.player.MusicVideoEngine.manualVideoIds.collectAsState()
            val flowHasVideo by pushkar.chorus.music.ui.player.MusicVideoEngine.hasVideo.collectAsState()
            val flowShownVideoId by pushkar.chorus.music.ui.player.MusicVideoEngine.shownVideoId.collectAsState()
            val isFlowVideoActive = mediaMetadata.id !in flowManualAudioIds &&
                ((flowHasVideo && flowShownVideoId == mediaMetadata.id) || mediaMetadata.id in flowManualVideoIds)
            Material3MenuGroup(
                items = buildList {
                    if (artists.isNotEmpty()) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_artist)) },
                                description = {
                                    Text(
                                        text = artists.joinToString { it.name },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.artist),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    if (artists.size == 1) {
                                        val singleArtist = artists[0]
                                        pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToArtist(
                                            navController = navController,
                                            bottomSheetState = playerBottomSheetState,
                                            artistName = singleArtist.name,
                                            artistId = singleArtist.id,
                                            mediaMetadata = mediaMetadata,
                                            coroutineScope = coroutineScope,
                                            onBeforeNavigate = { onDismiss() },
                                        )
                                    } else {
                                        showSelectArtistDialog = true
                                    }
                                }
                            )
                        )
                    }
                    if (mediaMetadata.album != null || mediaMetadata.title.isNotBlank()) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.view_album)) },
                                description = {
                                    Text(
                                        text = mediaMetadata.album?.title?.takeIf { it.isNotBlank() } ?: mediaMetadata.title,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.album),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    pushkar.chorus.music.ui.utils.MediaMetadataResolver.navigateToAlbum(
                                        navController = navController,
                                        bottomSheetState = playerBottomSheetState,
                                        mediaMetadata = mediaMetadata,
                                        coroutineScope = coroutineScope,
                                        onBeforeNavigate = { onDismiss() },
                                    )
                                }
                            )
                        )
                    }

                    val isInLibrary = librarySong?.song?.inLibrary != null
                    add(
                        Material3MenuItemData(
                            title = {
                                Text(
                                    text = stringResource(
                                        if (isInLibrary) R.string.remove_from_library
                                        else R.string.add_to_library
                                    )
                                )
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(
                                        if (isInLibrary) R.drawable.library_add_check
                                        else R.drawable.library_add
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                playerConnection.toggleLibrary()
                                onDismiss()
                            }
                        )
                    )
                    add(
                        Material3MenuItemData(
                            customComposable = {
                                pushkar.chorus.music.ui.component.CastButton(asMenuItem = true)
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = { Text(text = if (isVideoActive) "Switch to audio-only" else "Switch to video") },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.play),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                if (isVideoActive) {
                                    playerConnection.switchToAudioOnly()
                                } else {
                                    playerConnection.switchToVideo()
                                }
                                onDismiss()
                            }
                        )
                    )
                    if (com.music.chorus.sync.ChorusSyncManager.SHOW_DEVICE_LINK_UI) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = "Connect a device") },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.cast),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                },
                                onClick = {
                                    showDevicePicker = true
                                },
                            ),
                        )
                    }
                    if (!isFlowVideoActive) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = "Chorus Cues") },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_chorus_cues),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp),
                                    )
                                },
                                onClick = {
                                    pushkar.chorus.music.ChorusCues.ChorusCuesSession.startFromCurrentTrack()
                                    navController.navigate("chorus_cues")
                                    playerBottomSheetState.collapseSoft()
                                    onDismiss()
                                },
                            ),
                        )
                    }
                    add(
                        Material3MenuItemData(
                            title = { Text(text = "Ambient Mode") },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.fullscreen),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                navController.navigate("ambient_mode")
                                playerBottomSheetState.collapseSoft()
                                onDismiss()
                            }
                        )
                    )
                    add(
                        when (download?.state) {
                            Download.STATE_COMPLETED -> {
                                Material3MenuItemData(
                                    title = {
                                        Text(
                                            text = stringResource(R.string.remove_download)
                                        )
                                    },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.offline),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        DownloadService.sendRemoveDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            mediaMetadata.id,
                                            false,
                                        )
                                    }
                                )
                            }

                            Download.STATE_QUEUED, Download.STATE_DOWNLOADING -> {
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.downloading)) },
                                    icon = {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
                                        )
                                    },
                                    onClick = {
                                        DownloadService.sendRemoveDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            mediaMetadata.id,
                                            false,
                                        )
                                    }
                                )
                            }

                            else -> {
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.action_download)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.download),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        database.transaction {
                                            insert(mediaMetadata)
                                        }
                                        val downloadRequest =
                                            DownloadRequest
                                                .Builder(mediaMetadata.id, mediaMetadata.id.toUri())
                                                .setCustomCacheKey(mediaMetadata.id)
                                                .setData(mediaMetadata.title.toByteArray())
                                                .build()
                                        DownloadService.sendAddDownload(
                                            context,
                                            ExoDownloadService::class.java,
                                            downloadRequest,
                                            false,
                                        )
                                    }
                                )
                            }
                        }
                    )

                    if (enableExportAsMp3) {
                        add(
                            when {
                                isExporting -> Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.exporting)) },
                                    icon = {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(24.dp),
                                            strokeWidth = 2.dp
                                        )
                                    },
                                    onClick = {}
                                )

                                isExported -> Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.action_exported)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.folder_managed),
                                            contentDescription = null
                                        )
                                    },
                                    onClick = {}
                                )

                                else -> Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.action_export)) },
                                    description = { Text(text = stringResource(R.string.export_desc)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.file_export),
                                            contentDescription = null,
                                        )
                                    },
                                    onClick = {
                                        if (exportDirectoryUri.isBlank()) {
                                            android.widget.Toast.makeText(
                                                context,
                                                context.getString(R.string.export_directory_not_set),
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                            onDismiss()
                                        } else {
                                            onDismiss()
                                            pushkar.chorus.music.playback.AudioExportService.start(
                                                context = context,
                                                songId = mediaMetadata.id,
                                                songTitle = mediaMetadata.title,
                                                songArtist = artists.joinToString(", ") { it.name },
                                                songAlbum = mediaMetadata.album?.title ?: "",
                                                artworkUrl = mediaMetadata.thumbnailUrl ?: "",
                                                targetDirectoryUri = exportDirectoryUri
                                            )
                                        }
                                    }
                                )
                            }
                        )
                    }

                    add(
                        Material3MenuItemData(
                            title = { Text(text = "Set as Ringtone") },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.notification),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                if (ringtoneViewModel.hasSettingsPermission(context)) {
                                    ringtoneViewModel.showTrimmer(
                                        mediaMetadata.id,
                                        mediaMetadata.title,
                                        mediaMetadata.artists.joinToString { it.name },
                                        mediaMetadata.duration
                                    )
                                } else {
                                    ringtoneViewModel.requestSettingsPermission(context)
                                }
                                onDismiss()
                            }
                        )
                    )

                    add(
                        Material3MenuItemData(
                            title = { Text(text = stringResource(R.string.details)) },
                            description = { Text(text = stringResource(R.string.details_desc)) },
                            icon = {
                                Icon(
                                    painter = painterResource(R.drawable.info),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            onClick = {
                                onShowDetailsDialog()
                                onDismiss()
                            }
                        )
                    )

                    if (isQueueTrigger != true) {
                        add(
                            Material3MenuItemData(
                                title = { Text(text = "Audio & Equalizer") },
                                description = { Text(text = "Equalizer, Reverb, Spatial & Widener") },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.equalizer),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showEqualizerAudioLabSheet = true
                                }
                            )
                        )
                        add(
                            Material3MenuItemData(
                                title = { Text(text = stringResource(R.string.advanced)) },
                                description = { Text(text = stringResource(R.string.advanced_desc)) },
                                icon = {
                                    Icon(
                                        painter = painterResource(R.drawable.tune),
                                        contentDescription = null,
                                        modifier = Modifier.size(24.dp)
                                    )
                                },
                                onClick = {
                                    showPitchTempoDialog = true
                                }
                            )
                        )
                        if (onOpenLyricsOptions != null) {
                            add(
                                Material3MenuItemData(
                                    title = { Text(text = stringResource(R.string.lyrics)) },
                                    icon = {
                                        Icon(
                                            painter = painterResource(R.drawable.lyrics),
                                            contentDescription = null,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    },
                                    onClick = {
                                        onDismiss()
                                        onOpenLyricsOptions()
                                    }
                                )
                            )
                        }
                    }
                }
            )
        }
    }
}

@Composable
fun TempoPitchDialog(onDismiss: () -> Unit) {
    val playerConnection = LocalPlayerConnection.current ?: return
    var tempo by remember {
        mutableFloatStateOf(playerConnection.player.playbackParameters.speed)
    }
    var transposeValue by remember {
        mutableIntStateOf(round(12 * log2(playerConnection.player.playbackParameters.pitch)).toInt())
    }
    val updatePlaybackParameters = {
        playerConnection.player.playbackParameters =
            PlaybackParameters(tempo, 2f.pow(transposeValue.toFloat() / 12))
    }
    val isInRoom = false

    AlertDialog(
        properties = DialogProperties(usePlatformDefaultWidth = false),
        onDismissRequest = onDismiss,
        title = {
            Text(stringResource(R.string.tempo_and_pitch))
        },
        dismissButton = {
            TextButton(
                onClick = {
                    tempo = 1f
                    transposeValue = 0
                    updatePlaybackParameters()
                },
            ) {
                Text(stringResource(R.string.reset))
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
            ) {
                Text(stringResource(android.R.string.ok))
            }
        },
        text = {
            Column {
                if (!isInRoom) {
                    ValueAdjuster(
                        icon = R.drawable.speed,
                        currentValue = tempo,
                        values = (0..35).map { round((0.25f + it * 0.05f) * 100) / 100 },
                        onValueUpdate = {
                            tempo = it
                            updatePlaybackParameters()
                        },
                        valueText = { "x$it" },
                        modifier = Modifier.padding(bottom = 12.dp),
                    )
                }
                ValueAdjuster(
                    icon = R.drawable.discover_tune,
                    currentValue = transposeValue,
                    values = (-12..12).toList(),
                    onValueUpdate = {
                        transposeValue = it
                        updatePlaybackParameters()
                    },
                    valueText = { "${if (it > 0) "+" else ""}$it" },
                )
            }
        },
    )
}

@Composable
fun <T> ValueAdjuster(
    @DrawableRes icon: Int,
    currentValue: T,
    values: List<T>,
    onValueUpdate: (T) -> Unit,
    valueText: (T) -> String,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
        )

        IconButton(
            enabled = currentValue != values.first(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) - 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.remove),
                contentDescription = null,
            )
        }

        Text(
            text = valueText(currentValue),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.width(80.dp),
        )

        IconButton(
            enabled = currentValue != values.last(),
            onClick = {
                onValueUpdate(values[values.indexOf(currentValue) + 1])
            },
        ) {
            Icon(
                painter = painterResource(R.drawable.add),
                contentDescription = null,
            )
        }
    }
}

