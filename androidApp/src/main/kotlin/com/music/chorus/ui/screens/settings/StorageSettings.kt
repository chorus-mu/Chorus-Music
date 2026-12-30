@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import pushkar.chorus.music.ui.component.ChorusProgressBar
import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.SingletonImageLoader
import coil3.imageLoader
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.MaxImageCacheSizeKey
import pushkar.chorus.music.constants.MaxSongCacheSizeKey
import pushkar.chorus.music.extensions.tryOrNull
import pushkar.chorus.music.ui.component.ActionPromptDialog
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.ui.utils.formatFileSize
import pushkar.chorus.music.utils.rememberPreference
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.net.toUri
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okio.ByteString.Companion.encodeUtf8
import pushkar.chorus.music.constants.ExportDirectoryUriKey
import pushkar.chorus.music.playback.CacheChangeBus
import pushkar.chorus.music.playback.CacheQualityStore
import pushkar.chorus.music.playback.OfflineBundleManager
import pushkar.chorus.music.playback.SmartCacheEvictor
import timber.log.Timber
import java.io.File
import kotlin.math.roundToInt

@EntryPoint
@InstallIn(SingletonComponent::class)
interface StorageSettingsEntryPoint {
    fun smartCacheEvictor(): SmartCacheEvictor
    fun offlineBundleManager(): OfflineBundleManager
    fun cacheChangeBus(): CacheChangeBus
    fun cacheQualityStore(): CacheQualityStore
}

private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    var sum = 0L
    dir.walkTopDown().forEach { f ->
        if (f.isFile) sum += f.length()
    }
    return sum
}

@Composable
fun StorageSettings(
    navController: NavController,
    scrollBehavior: Any? = null,
    autoOpenExportPicker: Boolean = false,
    highlightKey: String? = null
) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val context = LocalContext.current
    val database = LocalDatabase.current
    val imageDiskCache = context.imageLoader.diskCache ?: return
    val playerCache = LocalPlayerConnection.current?.service?.playerCache ?: return
    val downloadCache = LocalPlayerConnection.current?.service?.downloadCache ?: return
    val storageEntry = remember(context) {
        EntryPointAccessors.fromApplication(
            context.applicationContext,
            StorageSettingsEntryPoint::class.java,
        )
    }
    val smartCacheEvictor = remember(storageEntry) { storageEntry.smartCacheEvictor() }
    val offlineBundleManager = remember(storageEntry) { storageEntry.offlineBundleManager() }
    val cacheChangeBus = remember(storageEntry) { storageEntry.cacheChangeBus() }
    val cacheQualityStore = remember(storageEntry) { storageEntry.cacheQualityStore() }

    val coroutineScope = rememberCoroutineScope()
    val songCacheString = stringResource(R.string.song_cache).lowercase()
    val imageCacheString = stringResource(R.string.image_cache).lowercase()
    val (maxImageCacheSize, onMaxImageCacheSizeChange) = rememberPreference(
        key = MaxImageCacheSizeKey,
        defaultValue = 256
    )
    val (maxSongCacheSize, onMaxSongCacheSizeChange) = rememberPreference(
        key = MaxSongCacheSizeKey,
        defaultValue = 512
    )
    val (exportDirectoryUri, onExportDirectoryUriChange) = rememberPreference(
        key = ExportDirectoryUriKey,
        defaultValue = "",
    )
    val exportDirectoryLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
            if (uri != null) {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
                onExportDirectoryUriChange(uri.toString())
            }
        }

    val isPickerSupported = remember(context) {
        when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> true
            else -> {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
                context.packageManager
                    .resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY) != null
            }
        }.also { supported ->
            Timber.d("OPEN_DOCUMENT_TREE supported: $supported (API ${Build.VERSION.SDK_INT})")
        }
    }

    val pickerNotAvailableMsg = stringResource(R.string.picker_not_available)
    val exportDirUnavailableMsg = stringResource(R.string.export_directory_unavailable)

    val launchExportPicker: () -> Unit = remember(
        isPickerSupported,
        exportDirectoryLauncher,
        onExportDirectoryUriChange,
        pickerNotAvailableMsg,
        exportDirUnavailableMsg
    ) {
        {
            if (isPickerSupported) {
                try {
                    exportDirectoryLauncher.launch(null)
                } catch (e: android.content.ActivityNotFoundException) {
                    Timber.e(e, "Document picker launch failed despite resolveActivity check")
                    val fallbackDir = context.getExternalFilesDir(null)
                    if (fallbackDir != null) {
                        onExportDirectoryUriChange(fallbackDir.toUri().toString())
                        Toast.makeText(context, pickerNotAvailableMsg, Toast.LENGTH_LONG).show()
                    } else {
                        Timber.e("getExternalFilesDir returned null on catch block")
                        Toast.makeText(context, exportDirUnavailableMsg, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                Timber.w("OPEN_DOCUMENT_TREE not supported on this device, using fallback")
                val fallbackDir = context.getExternalFilesDir(null)
                if (fallbackDir != null) {
                    onExportDirectoryUriChange(fallbackDir.toUri().toString())
                    Toast.makeText(context, pickerNotAvailableMsg, Toast.LENGTH_LONG).show()
                } else {
                    Timber.e("getExternalFilesDir returned null on else block")
                    Toast.makeText(context, exportDirUnavailableMsg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
    var exportPickerAutoOpened by remember { mutableStateOf(false) }
    LaunchedEffect(autoOpenExportPicker) {
        if (autoOpenExportPicker && !exportPickerAutoOpened) {
            exportPickerAutoOpened = true
            Timber.d("Auto-opening export picker, autoOpenExportPicker=$autoOpenExportPicker")
            launchExportPicker()
        }
    }

    var clearDownloads by remember { mutableStateOf(false) }
    var clearCacheDialog by remember { mutableStateOf(false) }
    var clearImageCacheDialog by remember { mutableStateOf(false) }

    var showCacheWarningDialog by remember { mutableStateOf(false) }
    var cacheType by remember { mutableStateOf("") }
    var cacheUsage by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    var onConfirmAction by remember { mutableStateOf<() -> Unit>({}) }

    var imageCacheSize by remember {
        mutableLongStateOf(imageDiskCache.size)
    }
    var playerCacheSize by remember {
        mutableLongStateOf(tryOrNull { playerCache.cacheSpace } ?: 0)
    }
    var downloadCacheSize by remember {
        mutableLongStateOf(tryOrNull { downloadCache.cacheSpace } ?: 0)
    }
    var offlineArtworkSize by remember {
        mutableLongStateOf(offlineBundleManager.getOfflineArtworkBytes())
    }
    var canvasCacheSize by remember {
        mutableLongStateOf(
            directorySizeBytes(File(context.cacheDir, "motion_art_cache")) +
                directorySizeBytes(File(context.cacheDir, "canvas_video_cache")),
        )
    }
    var neuralModelSize by remember {
        mutableLongStateOf(
            pushkar.chorus.music.ml.OnDemandModelManager.totalDownloadedBytes(
                context.filesDir,
                pushkar.chorus.music.ml.OnDemandModelManager.ALL_MODELS,
            ),
        )
    }

    suspend fun refreshStorageStats() = withContext(Dispatchers.IO) {
        imageCacheSize = imageDiskCache.size
        playerCacheSize = tryOrNull { playerCache.cacheSpace } ?: 0L
        downloadCacheSize = tryOrNull { downloadCache.cacheSpace } ?: 0L
        offlineArtworkSize = offlineBundleManager.getOfflineArtworkBytes()
        canvasCacheSize = directorySizeBytes(File(context.cacheDir, "motion_art_cache")) +
            directorySizeBytes(File(context.cacheDir, "canvas_video_cache"))
        neuralModelSize = pushkar.chorus.music.ml.OnDemandModelManager.totalDownloadedBytes(
            context.filesDir,
            pushkar.chorus.music.ml.OnDemandModelManager.ALL_MODELS,
        )
    }

    val imageCacheProgress by animateFloatAsState(
        targetValue = if (maxImageCacheSize <= 0) 0f else (imageCacheSize.toFloat() / (maxImageCacheSize * 1024 * 1024L)).coerceIn(0f, 1f),
        label = "imageCacheProgress",
    )
    val playerCacheProgress by animateFloatAsState(
        targetValue = if (maxSongCacheSize <= 0) 0f else (playerCacheSize.toFloat() / (maxSongCacheSize * 1024 * 1024L)).coerceIn(0f, 1f),
        label = "playerCacheProgress",
    )

    LaunchedEffect(maxImageCacheSize) {
        SingletonImageLoader.reset()
        if (maxImageCacheSize == 0) {
            withContext(Dispatchers.IO) {
                imageDiskCache.clear()
                refreshStorageStats()
            }
        }
    }
    LaunchedEffect(maxSongCacheSize) {
        withContext(Dispatchers.IO) {
            val newBytes = if (maxSongCacheSize < 0) Long.MAX_VALUE else maxSongCacheSize * 1024L * 1024L
            smartCacheEvictor.updateMaxBytes(newBytes)
            if (maxSongCacheSize == 0) {
                val downloadKeys = runCatching { downloadCache.keys.toSet() }.getOrDefault(emptySet())
                playerCache.keys.toList().forEach { key ->
                    if (key !in downloadKeys) {
                        playerCache.removeResource(key)
                        cacheQualityStore.remove(key)
                    }
                }
            }
            refreshStorageStats()
        }
    }

    LaunchedEffect(Unit) {
        refreshStorageStats()
        cacheChangeBus.events.collect {
            refreshStorageStats()
        }
    }

    if (clearDownloads) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_all_downloads),
            onDismiss = { clearDownloads = false },
            onConfirm = {
                androidx.media3.exoplayer.offline.DownloadService.sendRemoveAllDownloads(
                    context,
                    pushkar.chorus.music.playback.ExoDownloadService::class.java,
                    false
                )
                coroutineScope.launch(Dispatchers.IO) {
                    offlineBundleManager.clearAllArtworkBundles()
                    refreshStorageStats()
                }
                clearDownloads = false
            },
            onCancel = { clearDownloads = false },
            content = {
                Text(text = stringResource(R.string.clear_downloads_dialog))
            }
        )
    }
    if (clearCacheDialog) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_song_cache),
            onDismiss = { clearCacheDialog = false },
            onConfirm = {
                coroutineScope.launch(Dispatchers.IO) {
                    val downloadKeys = runCatching { downloadCache.keys.toSet() }.getOrDefault(emptySet())
                    playerCache.keys.toList().forEach { key ->
                        if (key !in downloadKeys) {
                            playerCache.removeResource(key)
                            cacheQualityStore.remove(key)
                        }
                    }
                    cacheChangeBus.notifyChanged()
                    refreshStorageStats()
                }
                clearCacheDialog = false
            },
            onCancel = { clearCacheDialog = false },
            content = {
                Text(text = stringResource(R.string.clear_song_cache_dialog))
            }
        )
    }
    if (clearImageCacheDialog) {
        ActionPromptDialog(
            title = stringResource(R.string.clear_image_cache),
            onDismiss = { clearImageCacheDialog = false },
            onConfirm = {
                coroutineScope.launch(Dispatchers.IO) {
                    val urlsToPreserve = mutableSetOf<String>()
                    val downloadedSongs = try {
                        database.downloadedSongsByNameAsc().first()
                    } catch (e: Exception) {
                        emptyList()
                    }
                    downloadedSongs.forEach { song ->
                        song.thumbnailUrl?.let { urlsToPreserve.add(it.encodeUtf8().sha256().hex()) }
                        song.album?.thumbnailUrl?.let { urlsToPreserve.add(it.encodeUtf8().sha256().hex()) }
                    }
                    val directory = imageDiskCache.directory.toFile()
                    if (directory.exists() && directory.isDirectory) {
                        directory.listFiles()?.forEach { file ->
                            if (file.isFile && !file.name.startsWith("journal")) {
                                val isPreserved = urlsToPreserve.any { hash -> file.name.startsWith(hash) }
                                if (!isPreserved) {
                                    file.delete()
                                }
                            }
                        }
                    }
                    refreshStorageStats()
                }
                clearImageCacheDialog = false
            },
            onCancel = { clearImageCacheDialog = false },
            content = {
                Text(text = stringResource(R.string.clear_image_cache_dialog))
            }
        )
    }

    if (showCacheWarningDialog) {
        AlertDialog(
            onDismissRequest = { showCacheWarningDialog = false },
            shape = AlertDialogDefaults.shape,
            title = { Text(stringResource(R.string.cache_size_warning_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.cache_size_warning_message,
                        formatFileSize(cacheUsage),
                        cacheType
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onConfirmAction()
                        showCacheWarningDialog = false
                    },
                    shape = ButtonDefaults.textShape,
                ) {
                    Text(
                        stringResource(R.string.cache_size_warning_confirm),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCacheWarningDialog = false },
                    shape = ButtonDefaults.textShape,
                ) {
                    Text(stringResource(id = android.R.string.cancel))
                }
            }
        )
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal
                )
            )
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp)
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )
        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.storage),
            items = buildList {
                add(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.downloaded_songs)),
                        icon = painterResource(R.drawable.storage),
                        title = { Text(stringResource(R.string.downloaded_songs)) },
                        description = {
                            Text(text = formatFileSize(downloadCacheSize))
                        }
                    )
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.image),
                        title = { Text("Offline Artwork") },
                        description = {
                            Text(text = formatFileSize(offlineArtworkSize))
                        }
                    )
                )
                add(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.slow_motion_video),
                        title = { Text("Motion Art Cache") },
                        description = {
                            Text(text = formatFileSize(canvasCacheSize))
                        }
                    )
                )
                if (neuralModelSize > 0L) {
                    add(
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.graphic_eq),
                            title = { Text("On-Device Audio ML Models") },
                            description = {
                                Text(text = formatFileSize(neuralModelSize))
                            }
                        )
                    )
                }
                add(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.clear_all_downloads)),
                        icon = painterResource(R.drawable.clear_all),
                        title = { Text(stringResource(R.string.clear_all_downloads)) },
                        onClick = {
                            clearDownloads = true
                        }
                    )
                )
                add(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.export_directory)),
                        icon = painterResource(R.drawable.folder_managed),
                        title = { Text(stringResource(R.string.export_directory)) },
                        description = {
                            Text(
                                text = if (exportDirectoryUri.isBlank()) {
                                    stringResource(R.string.not_set)
                                } else {
                                    exportDirectoryUri
                                }
                            )
                        },
                        onClick = { launchExportPicker() }
                    )
                )
            }
        )

        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.song_cache),
            items = listOf(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.max_song_cache_size)),
                    icon = painterResource(R.drawable.cached),
                    title = { Text(stringResource(R.string.max_song_cache_size)) },
                    description = {
                        val songCacheValues =
                            remember { listOf(0, 128, 256, 512, 1024, 2048, 4096, 8192, -1) }
                        Column {
                            Text(
                                text = when (maxSongCacheSize) {
                                    0 -> stringResource(R.string.disable)
                                    -1 -> stringResource(R.string.unlimited)
                                    else -> formatFileSize(maxSongCacheSize * 1024 * 1024L)
                                }
                            )
                            ChorusSlider(
                                value = songCacheValues.indexOf(maxSongCacheSize).coerceAtLeast(0).toFloat(),
                                onValueChange = {
                                    val newValue = songCacheValues[it.roundToInt()]
                                    val newLimitInBytes = if (newValue == -1) {
                                        Long.MAX_VALUE
                                    } else {
                                        newValue * 1024 * 1024L
                                    }

                                    if (newLimitInBytes < playerCacheSize) {
                                        cacheUsage = playerCacheSize
                                        cacheType = songCacheString
                                        onConfirmAction = { onMaxSongCacheSizeChange(newValue) }
                                        showCacheWarningDialog = true
                                    } else {
                                        onMaxSongCacheSizeChange(newValue)
                                    }
                                },
                                steps = songCacheValues.size - 2,
                                valueRange = 0f..(songCacheValues.size - 1).toFloat()
                            )
                            ChorusProgressBar(
                                progress = playerCacheProgress,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.padding(2.dp))
                            Text(
                                text = if (maxSongCacheSize == -1) {
                                    "${formatFileSize(playerCacheSize)} (auto-LRU)"
                                } else {
                                    "${formatFileSize(playerCacheSize)} / ${
                                        formatFileSize(
                                            maxSongCacheSize * 1024 * 1024L
                                        )
                                    }"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.delete_history),
                    title = { Text("Clean incomplete cache") },
                    description = { Text("Remove partial/corrupted streaming fragments") },
                    onClick = {
                        coroutineScope.launch {
                            val removed = withContext(Dispatchers.IO) {
                                smartCacheEvictor.purgeIncompleteEntries(database, downloadCache)
                            }
                            refreshStorageStats()
                            val msg = if (removed > 0) {
                                "Cleaned $removed incomplete cached ${if (removed == 1) "entry" else "entries"}"
                            } else {
                                "No incomplete cache entries found"
                            }
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.clear_song_cache)),
                    icon = painterResource(R.drawable.clear_all),
                    title = { Text(stringResource(R.string.clear_song_cache)) },
                    onClick = {
                        clearCacheDialog = true
                    }
                )
            )
        )

        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.image_cache),
            items = listOf(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.max_image_cache_size)),
                    icon = painterResource(R.drawable.manage_search),
                    title = { Text(stringResource(R.string.max_image_cache_size)) },
                    description = {
                        val imageCacheValues =
                            remember { listOf(0, 128, 256, 512, 1024, 2048, 4096, 8192) }
                        Column {
                            Text(
                                text = when (maxImageCacheSize) {
                                    0 -> stringResource(R.string.disable)
                                    else -> formatFileSize(maxImageCacheSize * 1024 * 1024L)
                                }
                            )
                            ChorusSlider(
                                value = imageCacheValues.indexOf(maxImageCacheSize).coerceAtLeast(0).toFloat(),
                                onValueChange = {
                                    val newValue = imageCacheValues[it.roundToInt()]
                                    val newLimitInBytes = newValue * 1024 * 1024L

                                    if (newLimitInBytes < imageCacheSize) {
                                        cacheUsage = imageCacheSize
                                        cacheType = imageCacheString
                                        onConfirmAction = { onMaxImageCacheSizeChange(newValue) }
                                        showCacheWarningDialog = true
                                    } else {
                                        onMaxImageCacheSizeChange(newValue)
                                    }
                                },
                                steps = imageCacheValues.size - 2,
                                valueRange = 0f..(imageCacheValues.size - 1).toFloat()
                            )
                            ChorusProgressBar(
                                progress = imageCacheProgress,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Spacer(modifier = Modifier.padding(2.dp))
                            Text(
                                text = "${formatFileSize(imageCacheSize)} / ${
                                    formatFileSize(
                                        maxImageCacheSize * 1024 * 1024L
                                    )
                                }",
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.clear_image_cache)),
                    icon = painterResource(R.drawable.clear_all),
                    title = { Text(stringResource(R.string.clear_image_cache)) },
                    onClick = {
                        clearImageCacheDialog = true
                    }
                )
            )
        )
        Spacer(Modifier.padding(bottom = 30.dp))

        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    androidx.compose.material3.CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = stringResource(R.string.storage),
            )
        },
        navigationIcon = {
            pushkar.chorus.music.ui.component.TopBarBackButton(navController)
        },
        actions = {},
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
        )
    )
    }
}
