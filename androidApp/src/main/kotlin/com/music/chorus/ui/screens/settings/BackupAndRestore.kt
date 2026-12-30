package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.Switch
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.navigation.NavController
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.menu.AddToPlaylistDialogOnline
import pushkar.chorus.music.ui.menu.CsvColumnMappingDialog
import pushkar.chorus.music.ui.menu.CsvImportProgressDialog
import pushkar.chorus.music.ui.menu.LoadingScreen
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.viewmodels.BackupRestoreViewModel
import pushkar.chorus.music.viewmodels.ConvertedSongLog
import pushkar.chorus.music.viewmodels.CsvImportState
import pushkar.chorus.music.utils.rememberPreference
import android.app.backup.BackupManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding

enum class BackupSubScreen { MAIN, IMPORT }

@Composable
fun BackupAndRestore(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
    highlightKey: String? = null,
) {
    var importedTitle by remember { mutableStateOf("") }
    val importedSongs = remember { mutableStateListOf<Song>() }
    var showChoosePlaylistDialogOnline by rememberSaveable {
        mutableStateOf(false)
    }

    var isProgressStarted by rememberSaveable {
        mutableStateOf(false)
    }

    var progressPercentage by rememberSaveable {
        mutableIntStateOf(0)
    }

    var csvImportState by remember { mutableStateOf<CsvImportState?>(null) }
    var showCsvColumnMapping by rememberSaveable { mutableStateOf(false) }
    var showCsvImportProgress by rememberSaveable { mutableStateOf(false) }
    var csvImportProgress by rememberSaveable { mutableIntStateOf(0) }
    val csvRecentLogs = remember { mutableStateListOf<ConvertedSongLog>() }
    var pendingCsvUri by remember { mutableStateOf<android.net.Uri?>(null) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val backupLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
            if (uri != null) {
                coroutineScope.launch {
                    viewModel.backup(context, uri)
                }
            }
        }
    var isRestoring by rememberSaveable { mutableStateOf(false) }
    val pendingPortBackup by viewModel.pendingPortBackup.collectAsState()
    val activeChorusAccount by remember(context) {
        com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    var pendingPlaylistMerge by remember { mutableStateOf<Pair<String, Uri>?>(null) }

    val startCsvImport: (Uri) -> Unit = { uri ->
        pendingCsvUri = uri
        coroutineScope.launch {
            val previewState = viewModel.previewCsvFile(context, uri)
            csvImportState = previewState
            showCsvColumnMapping = true
        }
    }
    val startM3uImport: (Uri) -> Unit = { uri ->
        coroutineScope.launch {
            val result = viewModel.loadM3UOnline(context, uri)
            importedSongs.clear()
            importedSongs.addAll(result)
            if (importedSongs.isNotEmpty()) {
                showChoosePlaylistDialogOnline = true
            }
        }
    }

    pendingPlaylistMerge?.let { (kind, uri) ->
        val username = activeChorusAccount?.username.orEmpty()
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingPlaylistMerge = null },
            title = { Text("Merge $kind playlist into @$username?") },
            text = {
                Text(
                    "This $kind playlist file is not tied to any Chorus account. " +
                        "Merge it into your @$username library?"
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        pendingPlaylistMerge = null
                        if (kind == "CSV") startCsvImport(uri) else startM3uImport(uri)
                    },
                ) {
                    Text("Merge")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { pendingPlaylistMerge = null }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
    val restoreLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                isRestoring = true
                coroutineScope.launch {
                    try {
                        viewModel.restore(context, uri)
                    } finally {
                        isRestoring = false
                    }
                }
            }
        }
    pendingPortBackup?.let { pending ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { viewModel.dismissPortBackup() },
            title = { Text("Merge backup into @${pending.ownerUsername}?") },
            text = {
                Text(
                    "This is a guest or legacy backup. Merge its playlists and liked songs into your Chorus workspace without replacing your Account stats?",
                )
            },
            confirmButton = {
                androidx.compose.material3.TextButton(
                    onClick = {
                        isRestoring = true
                        coroutineScope.launch {
                            try {
                                viewModel.confirmPortBackup(context)
                            } finally {
                                isRestoring = false
                            }
                        }
                    },
                ) {
                    Text("Merge into account")
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { viewModel.dismissPortBackup() }) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }
    val importPlaylistFromCsv =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri == null) return@rememberLauncherForActivityResult
            if (!activeChorusAccount?.username.isNullOrBlank()) {
                pendingPlaylistMerge = "CSV" to uri
            } else {
                startCsvImport(uri)
            }
        }
    val importM3uLauncherOnline = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        if (!activeChorusAccount?.username.isNullOrBlank()) {
            pendingPlaylistMerge = "M3U" to uri
        } else {
            startM3uImport(uri)
        }
    }

    var currentScreen by rememberSaveable { mutableStateOf(BackupSubScreen.MAIN) }

    BackHandler(enabled = currentScreen != BackupSubScreen.MAIN) {
        currentScreen = BackupSubScreen.MAIN
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    Crossfade(targetState = currentScreen, label = "BackupSubScreen") { screen ->
        Column(
            Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
        ) {
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Top
                    )
                )
            )

            when (screen) {
                BackupSubScreen.MAIN -> {
                    Material3SettingsGroup(
                        items = listOf(
                            Material3SettingsItem(
                                title = { Text("Local Backup") },
                                description = { Text("Create a manual zip backup of your data") },
                                icon = painterResource(R.drawable.backup),
                                onClick = {
                                    val safeUsername = activeChorusAccount?.username
                                        ?.trim()
                                        ?.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                                        ?.takeIf { it.isNotBlank() }
                                    val fileName = if (safeUsername != null) {
                                        "Chorus_${safeUsername}.backup"
                                    } else {
                                        "Chorus_Guest.backup"
                                    }
                                    backupLauncher.launch(fileName)
                                }
                            ),
                            Material3SettingsItem(
                                title = { Text("Import") },
                                description = { Text("Restore data from backups or other sources") },
                                icon = painterResource(R.drawable.restore),
                                onClick = { currentScreen = BackupSubScreen.IMPORT }
                            ),
                            Material3SettingsItem(
                                title = { Text("Import from other apps") },
                                icon = painterResource(R.drawable.ic_import_apps),
                                onClick = { navController.navigate("settings/spotify_import") }
                            )
                        )
                    )
                }
                BackupSubScreen.IMPORT -> {
                    Material3SettingsGroup(
                        title = "Import Data",
                        items = listOf(
                            Material3SettingsItem(
                                title = { Text(if (isRestoring) "Restoring backup..." else "Import from local file") },
                                icon = painterResource(R.drawable.restore),
                                onClick = {
                                    if (!isRestoring) {
                                        restoreLauncher.launch(arrayOf("application/octet-stream", "application/zip", "*/*"))
                                    }
                                }
                            ),
                            Material3SettingsItem(
                                title = { Text("Import 'm3u' Playlist") },
                                icon = painterResource(R.drawable.playlist_add),
                                onClick = {
                                    importM3uLauncherOnline.launch(arrayOf("audio/*"))
                                }
                            ),
                            Material3SettingsItem(
                                title = { Text("Import 'csv' Playlist") },
                                icon = painterResource(R.drawable.playlist_add),
                                onClick = {
                                    importPlaylistFromCsv.launch(arrayOf("text/csv", "text/comma-separated-values", "application/csv", "text/plain"))
                                }
                            )
                        )
                    )
                }
            }

        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }
    }
    val titleRes = when (currentScreen) {
        BackupSubScreen.MAIN -> stringResource(R.string.backup_restore)
        BackupSubScreen.IMPORT -> "Import"
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    androidx.compose.material3.CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = titleRes,
            )
        },
        navigationIcon = {
            pushkar.chorus.music.ui.component.TopBarBackButton(
                onClick = {
                    if (currentScreen != BackupSubScreen.MAIN) {
                        currentScreen = BackupSubScreen.MAIN
                    } else {
                        navController.navigateUp()
                    }
                },
                onLongClick = { navController.backToMain() },
            )
        },
        actions = {},
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
        )
    )
    }

    AddToPlaylistDialogOnline(
        isVisible = showChoosePlaylistDialogOnline,
        allowSyncing = false,
        initialTextFieldValue = importedTitle,
        songs = importedSongs,
        onDismiss = { showChoosePlaylistDialogOnline = false },
        onProgressStart = { newVal -> isProgressStarted = newVal },
        onPercentageChange = { newPercentage -> progressPercentage = newPercentage }
    )

    LaunchedEffect(progressPercentage, isProgressStarted) {
        if (isProgressStarted && progressPercentage == 99) {
            delay(10000)
            if (progressPercentage == 99) {
                isProgressStarted = false
                progressPercentage = 0
            }
        }
    }

    LoadingScreen(
        isVisible = isProgressStarted,
        value = progressPercentage,
    )

    csvImportState?.let { state ->
        CsvColumnMappingDialog(
            isVisible = showCsvColumnMapping,
            csvState = state,
            onDismiss = {
                showCsvColumnMapping = false
                csvImportState = null
            },
            onConfirm = { mappingState ->
                showCsvColumnMapping = false
                csvImportState = mappingState
                pendingCsvUri?.let { uri ->
                    showCsvImportProgress = true
                    coroutineScope.launch(Dispatchers.Default) {
                        val result = viewModel.importPlaylistFromCsv(
                            context,
                            uri,
                            mappingState,
                            onProgress = { progress ->
                                csvImportProgress = progress
                            },
                            onLogUpdate = { logs ->
                                csvRecentLogs.clear()
                                csvRecentLogs.addAll(logs)
                            },
                        )
                        importedSongs.clear()
                        importedSongs.addAll(result)
                        if (result.isNotEmpty()) {
                            showCsvImportProgress = false
                            csvImportProgress = 0
                            csvRecentLogs.clear()
                            showChoosePlaylistDialogOnline = true
                        }
                    }
                }
            },
        )
    }

    CsvImportProgressDialog(
        isVisible = showCsvImportProgress,
        progress = csvImportProgress,
        recentLogs = csvRecentLogs.toList(),
        onDismiss = {

        },
    )
}

