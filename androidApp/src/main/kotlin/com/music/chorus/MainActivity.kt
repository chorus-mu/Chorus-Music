@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package pushkar.chorus.music
import pushkar.chorus.music.ui.utils.navigateToArtist
import pushkar.chorus.music.ui.utils.navigateToAlbum
import pushkar.chorus.music.R
import pushkar.chorus.music.BuildConfig
import pushkar.chorus.music.ui.screens.settings.RingtoneViewModel
import pushkar.chorus.music.ui.component.RingtoneTrimmerDialog
import pushkar.chorus.music.ui.component.RingtoneProgressDialog
import pushkar.chorus.music.ui.component.CreatePlaylistDialog

import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
import pushkar.chorus.music.playback.PlayerConnectionController
import pushkar.chorus.music.ui.resources.AndroidAppDrawables
import pushkar.chorus.music.ui.resources.AndroidAppStrings
import pushkar.chorus.music.ui.resources.LocalAppDrawables
import pushkar.chorus.music.ui.resources.LocalAppStrings
import pushkar.chorus.music.ui.theme.backdropBrush
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

import android.Manifest
import android.annotation.SuppressLint
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.flow.first
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.ContentScale
import com.airbnb.lottie.compose.LottieAnimation
import com.airbnb.lottie.compose.LottieCompositionSpec
import com.airbnb.lottie.compose.animateLottieCompositionAsState
import com.airbnb.lottie.compose.rememberLottieComposition
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.changedToDown
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalView
import android.view.HapticFeedbackConstants
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.util.fastAny
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.coroutineScope
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.compose.AsyncImage
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import pushkar.chorus.music.ui.theme.CoverPalette
import com.music.innertube.YouTube
import pushkar.chorus.music.utils.isLocalMediaId
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.AppLanguageKey
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.DefaultOpenTabKey
import pushkar.chorus.music.constants.DisableScreenshotKey
import pushkar.chorus.music.constants.DynamicThemeKey
import pushkar.chorus.music.constants.FloatingToolbarBottomPadding
import pushkar.chorus.music.constants.FloatingToolbarHorizontalPadding
import pushkar.chorus.music.constants.MiniPlayerBottomSpacing
import pushkar.chorus.music.constants.MiniPlayerHeight
import pushkar.chorus.music.constants.NavigationBarAnimationSpec
import pushkar.chorus.music.constants.NavigationBarHeight
import pushkar.chorus.music.chorusmusic.component.StartupUpdateDialog
import pushkar.chorus.music.chorusmusic.updater.ChangelogSection
import pushkar.chorus.music.chorusmusic.updater.autoClearApksOnAppUpdate
import pushkar.chorus.music.chorusmusic.updater.autoClearOldApks
import pushkar.chorus.music.chorusmusic.updater.checkForUpdate
import pushkar.chorus.music.chorusmusic.updater.clearDownloadedApks
import pushkar.chorus.music.chorusmusic.updater.getAutoUpdateCheckSetting
import pushkar.chorus.music.chorusmusic.updater.isNewerVersion
import pushkar.chorus.music.chorusmusic.updater.saveUpdateAvailableState
import pushkar.chorus.music.chorusmusic.updater.getUpdateNotificationsSetting
import pushkar.chorus.music.chorusmusic.UpdateNotificationHelper
import android.util.Log
import androidx.compose.ui.platform.LocalContext
import pushkar.chorus.music.constants.PauseListenHistoryKey
import pushkar.chorus.music.constants.PauseSearchHistoryKey
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.constants.NothingThemeKey
import pushkar.chorus.music.constants.PureBlackKey
import pushkar.chorus.music.constants.SYSTEM_DEFAULT
import pushkar.chorus.music.constants.SelectedThemeColorKey
import pushkar.chorus.music.constants.StopMusicOnTaskClearKey
import pushkar.chorus.music.constants.*
import pushkar.chorus.music.ui.component.shimmer.getShimmerTheme
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.SearchHistory
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.DownloadUtil
import pushkar.chorus.music.playback.MusicService
import pushkar.chorus.music.playback.MusicService.MusicBinder
import pushkar.chorus.music.playback.PlayerConnection
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.ui.component.*
import pushkar.chorus.music.ui.menu.YouTubeSongMenu
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.ui.player.BottomSheetPlayer
import pushkar.chorus.music.ui.player.FullscreenVideoPlayer
import pushkar.chorus.music.ui.player.MusicVideoEngine
import pushkar.chorus.music.ui.player.VideoQualitySheet
import pushkar.chorus.music.ui.player.VideoSubtitleLine
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.lyrics.LyricsUtils
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.screens.SettingDialoge
import pushkar.chorus.music.ui.screens.WelcomeDialog
import pushkar.chorus.music.ui.screens.navigationBuilder
import pushkar.chorus.music.ui.component.AppBottomBar
import pushkar.chorus.music.ui.component.AppNavHost
import pushkar.chorus.music.ui.component.AppTopBar
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.screens.settings.NavigationTab
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.ui.theme.DefaultThemeColor
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.chorusmusicTheme
import pushkar.chorus.music.ui.utils.appBarScrollBehavior
import pushkar.chorus.music.ui.utils.resetHeightOffset
import pushkar.chorus.music.constants.EnableDynamicIconKey
import pushkar.chorus.music.utils.CrashHandler
import pushkar.chorus.music.utils.IconUtils
import pushkar.chorus.music.utils.SeasonalIcon
import pushkar.chorus.music.utils.SyncUtils
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.utils.reportException
import pushkar.chorus.music.utils.setAppLocale
import pushkar.chorus.music.viewmodels.HomeViewModel
import com.valentinilk.shimmer.LocalShimmerTheme
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import pushkar.chorus.music.extensions.toMediaItem
import timber.log.Timber
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import javax.inject.Inject

@Suppress("ASSIGNED_BUT_NEVER_ACCESSED_VARIABLE")
@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_SEARCH = "pushkar.chorus.music.action.SEARCH"
        const val ACTION_LIBRARY = "pushkar.chorus.music.action.LIBRARY"

    }

    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var downloadUtil: DownloadUtil

    @Inject
    lateinit var syncUtils: SyncUtils

    private lateinit var navController: NavHostController
    private var pendingIntent: Intent? = null

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)
    private var isServiceBound = false

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicBinder) {
                try {
                    playerConnection?.dispose()
                    playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                    playerConnection?.let {
                        com.music.chorus.sync.ChorusSyncManager.ensureInitialized(this@MainActivity)
                        com.music.chorus.sync.ChorusSyncManager.attachPlayer(it)
                    }
                    Timber.tag("MainActivity").d("PlayerConnection created successfully")
                } catch (e: Exception) {
                    Timber.tag("MainActivity").e(e, "Failed to create PlayerConnection")

                    lifecycleScope.launch {
                        delay(500)
                        try {
                            playerConnection?.dispose()
                            playerConnection = PlayerConnection(this@MainActivity, service, database, lifecycleScope)
                            playerConnection?.let {
                                com.music.chorus.sync.ChorusSyncManager.ensureInitialized(this@MainActivity)
                                com.music.chorus.sync.ChorusSyncManager.attachPlayer(it)
                            }
                        } catch (e2: Exception) {
                            Timber.tag("MainActivity").e(e2, "Failed to create PlayerConnection on retry")
                        }
                    }
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playerConnection?.dispose()
            playerConnection = null
            isServiceBound = false
        }
    }

    override fun onStart() {
        super.onStart()
        pushkar.chorus.music.ui.components.JammingUnreadState.isAppForeground = true
        pushkar.chorus.music.ui.components.JammingFloatingBubbleService.dismiss(this)
        com.music.chorus.sync.ChorusSyncManager.ensureInitialized(this)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1000)
            }
        }

        val serviceIntent = Intent(this, MusicService::class.java)
        try {
            startService(serviceIntent)
        } catch (e: Exception) {
            Timber.tag("ChorusLifecycle").w(e, "Failed to start MusicService in MainActivity.onStart")
        }
        if (!isServiceBound) {
            isServiceBound = bindService(
                serviceIntent,
                serviceConnection,
                BIND_AUTO_CREATE
            )
        }

        if (!hasRefreshedSeasonalConfig) {
            hasRefreshedSeasonalConfig = true
            lifecycleScope.launch {
                IconUtils.refreshSeasonalConfig(applicationContext)
            }
        }
        // Refresh live Jamming room snapshot whenever returning from background so member
        // joins/leaves and room state are always up to date immediately.
        if (com.music.chorus.sync.ChorusSyncManager.ltState.value.role != pushkar.chorus.music.sync.LtRole.NONE) {
            com.music.chorus.sync.ChorusSyncManager.lt.requestSync()
        }
    }

    override fun onStop() {
        pushkar.chorus.music.ui.components.JammingUnreadState.isAppForeground = false
        if (isServiceBound) {
            try {
                unbindService(serviceConnection)
            } catch (_: Exception) {}
            isServiceBound = false
        }
        val appCtx = applicationContext
        lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val isDynamic = runCatching {
                appCtx.dataStore.data.first()[pushkar.chorus.music.constants.EnableDynamicIconKey] ?: true
            }.getOrDefault(true)
            pushkar.chorus.music.utils.IconUtils.syncSeasonalIconIfNeeded(
                context = appCtx,
                isDynamic = isDynamic,
                isLegacy = false,
            )
        }
        super.onStop()
    }

    @Volatile
    private var stopMusicOnTaskClear = true
    private var hasRefreshedSeasonalConfig = false

    override fun onDestroy() {
        super.onDestroy()
        if (isFinishing) {
            try {
                sendBroadcast(Intent(pushkar.chorus.music.ui.screens.lockscreen.LockscreenActivity.ACTION_DISMISS).setPackage(packageName))
                val nm = getSystemService(android.app.NotificationManager::class.java)
                nm?.cancel(pushkar.chorus.music.playback.LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
            } catch (_: Exception) {}
        }
        if (isServiceBound) {
            try {
                unbindService(serviceConnection)
            } catch (_: Exception) {}
            isServiceBound = false
        }
        playerConnection?.dispose()
        playerConnection = null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (::navController.isInitialized) {
            handleDeepLinkIntent(intent, navController)
            handleAssistantSearchIntent(intent, navController)
            handleUpdateIntent(intent, navController)
        } else {
            pendingIntent = intent
        }
    }

    private var isPlaying = false

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is android.app.ForegroundServiceStartNotAllowedException) {
                Timber.e(e, "Suppressed ForegroundServiceStartNotAllowedException in MainActivity")
                null
            } else {
                throw e
            }
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        if (CrashHandler.hasPendingCrashReport(this)) {
            startActivity(
                Intent(this, pushkar.chorus.music.ui.screens.CrashActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                }
            )
            finish()
            return
        }
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_LTR
        WindowCompat.setDecorFitsSystemWindows(window, false)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val locale = dataStore[AppLanguageKey]
                ?.takeUnless { it == SYSTEM_DEFAULT }
                ?.let { Locale.forLanguageTag(it) }
                ?: Locale.getDefault()
            setAppLocale(this, locale)
        }

        lifecycleScope.launch {
            dataStore.data
                .map { it[StopMusicOnTaskClearKey] ?: true }
                .distinctUntilChanged()
                .collectLatest { stopMusicOnTaskClear = it }
        }

        lifecycleScope.launch {
            dataStore.data
                .map { it[DisableScreenshotKey] ?: false }
                .distinctUntilChanged()
                .collectLatest {
                    if (it) {
                        window.setFlags(
                            WindowManager.LayoutParams.FLAG_SECURE,
                            WindowManager.LayoutParams.FLAG_SECURE,
                        )
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
        }

        setContent {
            Box(modifier = Modifier.fillMaxSize()) {
                chorusmusicApp(
                    playerConnection = playerConnection,
                    database = database,
                    downloadUtil = downloadUtil,
                    syncUtils = syncUtils,
                )
                DynamicSplashOverlay(
                    initialVisible = savedInstanceState == null &&
                        runCatching { IconUtils.resolveActiveSeason(this@MainActivity) != null }.getOrDefault(false),
                )
            }
        }
    }

    @Composable
    private fun DynamicSplashOverlay(initialVisible: Boolean) {
        var visible by rememberSaveable { mutableStateOf(initialVisible) }
        val context = LocalContext.current
        val activeSeason = remember(context) {
            runCatching { IconUtils.resolveActiveSeason(context) }.getOrNull()
        }

        LaunchedEffect(visible) {
            if (visible) {
                kotlinx.coroutines.delay(320L)
                visible = false
            }
        }

        AnimatedVisibility(
            visible = visible,
            exit = fadeOut(animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec),
        ) {
            val containerColor = if (isSystemInDarkTheme()) Color(0xFF000000) else Color(0xFFFFFFFF)
            val iconShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(containerColor),
                contentAlignment = Alignment.Center,
            ) {
                when (activeSeason) {
                    SeasonalIcon.CHRISTMAS -> {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_christmas_src),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(112.dp)
                                .clip(iconShape),
                        )
                    }
                    SeasonalIcon.NEW_YEAR -> {
                        Image(
                            painter = painterResource(R.drawable.ic_launcher_new_year_src),
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(112.dp)
                                .clip(iconShape),
                        )
                    }
                    null -> {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(iconShape)
                                .background(Color(0xFF1D1D1D)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_launcher_foreground),
                                contentDescription = null,
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                                modifier = Modifier.size(112.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    @SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
    @Composable
    private fun chorusmusicApp(
        playerConnection: PlayerConnection?,
        database: MusicDatabase,
        downloadUtil: DownloadUtil,
        syncUtils: SyncUtils,
    ) {
        val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
        val context = LocalContext.current

        var showUpdateDialog by remember { mutableStateOf(false) }
        var latestUpdateVersion by remember { mutableStateOf("") }
        var latestUpdateDescription by remember { mutableStateOf<String?>(null) }
        var latestUpdateChangelog by remember { mutableStateOf<List<ChangelogSection>>(emptyList()) }
        var latestUpdateSize by remember { mutableStateOf("") }
        var latestUpdateDate by remember { mutableStateOf("") }
        var latestUpdateApkUrl by remember { mutableStateOf<String?>(null) }
        var whatsNewInfo by remember { mutableStateOf<pushkar.chorus.music.chorusmusic.updater.WhatsNewInfo?>(null) }

        val networkObserver = remember(context) { pushkar.chorus.music.utils.NetworkConnectivityObserver(context) }
        DisposableEffect(networkObserver) {
            onDispose { networkObserver.unregister() }
        }
        val isOnline by networkObserver.networkStatus.collectAsState(initial = networkObserver.isCurrentlyConnected())
        val isOffline = !isOnline

        LaunchedEffect(Unit) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                autoClearApksOnAppUpdate(context)
                autoClearOldApks(context)
            }
            val prefs = context.dataStore.data.first()

            
            val currentVer = BuildConfig.VERSION_NAME
            val lastSeenVer = pushkar.chorus.music.chorusmusic.updater.getLastSeenChangelogVersion(context)
            if (lastSeenVer.isEmpty()) {
                pushkar.chorus.music.chorusmusic.updater.saveLastSeenChangelogVersion(context, currentVer)
            } else if (lastSeenVer != currentVer) {
                lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                    val info = pushkar.chorus.music.chorusmusic.updater.fetchChangelogForVersion(currentVer)
                    if (info != null) {
                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main) {
                            whatsNewInfo = info
                        }
                    }
                }
            }

            if (getAutoUpdateCheckSetting(context)) {

                delay(2000L)
                checkForUpdate(
                    context = context,
                    onSuccess = { latestVersion, isAvailable, changelog, size, date, description, _, apkUrl ->
                        val currentVersion = BuildConfig.VERSION_NAME
                        Log.d("UpdateCheck", "Startup check success. Latest: $latestVersion, Current: $currentVersion, isAvailable: $isAvailable")
                        saveUpdateAvailableState(context, isAvailable)

                        if (isAvailable && getAutoUpdateCheckSetting(context)) {
                            Log.d("UpdateCheck", "Showing update dialog for $latestVersion")
                            latestUpdateVersion = latestVersion
                            latestUpdateDescription = description
                            latestUpdateChangelog = changelog
                            latestUpdateSize = size
                            latestUpdateDate = date
                            latestUpdateApkUrl = apkUrl
                            showUpdateDialog = true
                            if (getUpdateNotificationsSetting(context)) {
                                UpdateNotificationHelper.showUpdateNotification(context, latestVersion)
                            }
                        } else if (!isAvailable) {
                            lifecycleScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                                val activeDownload = try {
                                    androidx.work.WorkManager.getInstance(context)
                                        .getWorkInfosForUniqueWork("update_download")
                                        .get()
                                        .any {
                                            it.state == androidx.work.WorkInfo.State.RUNNING ||
                                                it.state == androidx.work.WorkInfo.State.ENQUEUED ||
                                                it.state == androidx.work.WorkInfo.State.BLOCKED
                                        }
                                } catch (_: Exception) {
                                    false
                                }
                                if (!activeDownload) {
                                    clearDownloadedApks(context)
                                }
                            }
                        }
                    },
                    onError = {
                        Log.e("UpdateCheck", "Startup check failed")

                    }
                )
            }
        }

        LaunchedEffect(Unit) {
            val window = this@MainActivity.window
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val layoutParams = window.attributes
                val modes = this@MainActivity.display?.supportedModes ?: return@LaunchedEffect
                val maxMode = modes.maxByOrNull { it.refreshRate }
                layoutParams.preferredDisplayModeId = maxMode?.modeId ?: 0
                window.attributes = layoutParams
            } else {
                val params = window.attributes
                val modes = window.decorView.display?.supportedModes ?: return@LaunchedEffect
                params.preferredRefreshRate = modes.maxOfOrNull { it.refreshRate } ?: 0f
                window.attributes = params
            }
        }

        val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
        val isSystemInDarkTheme = isSystemInDarkTheme()
        val useDarkTheme = remember(darkTheme, isSystemInDarkTheme) {
            if (darkTheme == DarkMode.AUTO) isSystemInDarkTheme else darkTheme == DarkMode.ON
        }

        LaunchedEffect(useDarkTheme) {
            setSystemBarAppearance(useDarkTheme)
        }

        val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
        val monochromeMode by rememberPreference(MonochromeModeKey, defaultValue = false)
        val nothingTheme by rememberPreference(NothingThemeKey, defaultValue = false)
        val pureBlack = remember(useDarkTheme, pureBlackEnabled, monochromeMode, nothingTheme) {
            useDarkTheme && (pureBlackEnabled || monochromeMode || nothingTheme)
        }

        val (selectedThemeColorInt) = rememberPreference(SelectedThemeColorKey, defaultValue = DefaultThemeColor.toArgb())
        val selectedThemeColor = Color(selectedThemeColorInt)

        var coverPalette by remember {
            mutableStateOf<CoverPalette?>(null)
        }

        LaunchedEffect(playerConnection, enableDynamicTheme) {
            val connection = playerConnection
            if (!enableDynamicTheme || connection == null) {
                coverPalette = null
                return@LaunchedEffect
            }

            connection.service.currentMediaMetadata.collectLatest { song ->
                val url = song?.thumbnailUrl
                coverPalette = if (url != null) {
                    AlbumThemeRepository.getCached(url)
                        ?: AlbumThemeRepository.getPalette(this@MainActivity, url)
                } else {
                    null
                }
            }
        }

        LaunchedEffect(playerConnection, enableDynamicTheme) {
            val connection = playerConnection
            if (!enableDynamicTheme || connection == null) return@LaunchedEffect

            kotlinx.coroutines.flow.combine(
                connection.queueWindows,
                connection.currentWindowIndex,
            ) { windows, index ->
                val nextIndex = index + 1
                if (nextIndex in windows.indices) {
                    windows[nextIndex].mediaItem.metadata?.thumbnailUrl
                } else {
                    null
                }
            }.collectLatest { nextUrl ->
                AlbumThemeRepository.prefetch(this@MainActivity, nextUrl)
            }
        }

        val (enableHaptics) = rememberPreference(pushkar.chorus.music.constants.EnableHapticsKey, defaultValue = false)
        val (multiColorEnabled) = rememberPreference(
            pushkar.chorus.music.constants.MultiColorThemeEnabledKey,
            defaultValue = false,
        )
        val (multiColorPresetId) = rememberPreference(
            pushkar.chorus.music.constants.MultiColorPresetIdKey,
            defaultValue = pushkar.chorus.music.ui.theme.DEFAULT_MULTI_COLOR_PRESET_ID,
        )
        val (multiColorIntensity) = rememberPreference(
            pushkar.chorus.music.constants.MultiColorBlendIntensityKey,
            defaultValue = pushkar.chorus.music.ui.theme.DEFAULT_MULTI_COLOR_INTENSITY,
        )
        val (gradientWashEnabled) = rememberPreference(
            pushkar.chorus.music.constants.GradientWashEnabledKey,
            defaultValue = false,
        )
        val (customSecondaryColorInt) = rememberPreference(
            pushkar.chorus.music.constants.CustomSecondaryColorKey,
            defaultValue = 0,
        )
        val (customTertiaryColorInt) = rememberPreference(
            pushkar.chorus.music.constants.CustomTertiaryColorKey,
            defaultValue = 0,
        )
        val (dynamicColorMode) = rememberPreference(
            pushkar.chorus.music.constants.DynamicColorModeKey,
            defaultValue = "SINGLE",
        )
        val customSecondaryColor = if (!enableDynamicTheme && customSecondaryColorInt != 0) Color(customSecondaryColorInt) else null
        val customTertiaryColor = if (!enableDynamicTheme && customTertiaryColorInt != 0) Color(customTertiaryColorInt) else null
        val view = LocalView.current
        var lastScrollHapticTime by remember { mutableStateOf(0L) }

        val themeChorusAccount by remember(context) {
            com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context)
        }.collectAsState(initial = null)
        val themeChorusAvatar = remember(themeChorusAccount?.avatarUrl) {
            com.music.chorus.sync.AvatarSync.resolveAvatarUrl(themeChorusAccount?.avatarUrl)
        }
        val themeYtmAvatar by hiltViewModel<HomeViewModel>().accountImageUrl.collectAsState()
        val themeAvatarUrl = when {
            isOffline -> null
            !themeChorusAvatar.isNullOrBlank() -> themeChorusAvatar
            else -> themeYtmAvatar
        }
        var avatarPalette by remember { mutableStateOf<CoverPalette?>(null) }
        LaunchedEffect(themeAvatarUrl, enableDynamicTheme, monochromeMode, nothingTheme) {
            if (!enableDynamicTheme || monochromeMode || nothingTheme || themeAvatarUrl.isNullOrBlank()) {
                avatarPalette = null
                return@LaunchedEffect
            }
            avatarPalette = AlbumThemeRepository.getCached(themeAvatarUrl)
                ?: AlbumThemeRepository.getPalette(this@MainActivity, themeAvatarUrl)
        }

        val effectiveCoverPalette = when {
            !enableDynamicTheme || monochromeMode || nothingTheme || multiColorEnabled -> null
            coverPalette != null -> coverPalette
            else -> avatarPalette
        }

        chorusmusicTheme(
            darkTheme = useDarkTheme,
            pureBlack = pureBlack,
            isMonochrome = monochromeMode,
            isNothingTheme = nothingTheme,
            themeColor = selectedThemeColor,
            coverPalette = effectiveCoverPalette,
            multiColorEnabled = multiColorEnabled,
            multiColorPresetId = multiColorPresetId,
            multiColorIntensity = multiColorIntensity,
            gradientWashEnabled = gradientWashEnabled,
            customSecondaryColor = customSecondaryColor,
            customTertiaryColor = customTertiaryColor,
            dynamicSingleColor = dynamicColorMode == "SINGLE",
            dynamicColorMode = dynamicColorMode,
        ) {
            val activeGradientWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
            val activeMultiColorIntensity = pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(if (pureBlack) Color.Black else MaterialTheme.colorScheme.surface)
                    .then(
                        if (activeGradientWash != null) {
                            Modifier.background(
                                activeGradientWash.backdropBrush(useDarkTheme, activeMultiColorIntensity)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .then(
                        if (enableHaptics) {
                            Modifier.pointerInput(Unit) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val event = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                        val changes = event.changes
                                        var isClick = false
                                        var isScroll = false
                                        for (i in changes.indices) {
                                            val c = changes[i]
                                            if (c.changedToDown()) {
                                                isClick = true
                                                break
                                            }
                                            if (c.pressed && c.positionChange() != Offset.Zero) {
                                                isScroll = true
                                            }
                                        }
                                        if (isClick) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                        } else if (isScroll) {
                                            val currentTime = System.currentTimeMillis()
                                            if (currentTime - lastScrollHapticTime > 100) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                lastScrollHapticTime = currentTime
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            Modifier
                        }
                    )
            ) {
                val focusManager = LocalFocusManager.current
                val density = LocalDensity.current
                val configuration = LocalWindowInfo.current
                val cutoutInsets = WindowInsets.displayCutout
                val windowsInsets = WindowInsets.systemBars
                val bottomInset = with(density) { windowsInsets.getBottom(density).toDp() }
                val bottomInsetDp = WindowInsets.systemBars.asPaddingValues().calculateBottomPadding()

                val navController = rememberNavController()
                val homeViewModel: HomeViewModel = hiltViewModel()
                val accountImageUrl by homeViewModel.accountImageUrl.collectAsState()
                val navBackStackEntry by navController.currentBackStackEntryAsState()
                val (previousTab, setPreviousTab) = rememberSaveable { mutableStateOf("home") }

                val navigationItems = remember { Screens.MainScreens }
                val useNewMiniPlayerDesign = true
                val defaultOpenTab = remember {
                    dataStore[DefaultOpenTabKey].toEnum(defaultValue = NavigationTab.HOME)
                }
                val tabOpenedFromShortcut = remember {
                    when (intent?.action) {
                        ACTION_SEARCH -> NavigationTab.SEARCH
                        ACTION_LIBRARY -> NavigationTab.LIBRARY
                        else -> null
                    }
                }

                val topLevelScreens = remember {
                    listOf(
                        Screens.Home.route,
                        Screens.Explore.route,
                        Screens.Library.route,
                        "settings",
                    )
                }

                val (query, onQueryChange) = rememberSaveable(stateSaver = TextFieldValue.Saver) {
                    mutableStateOf(TextFieldValue())
                }

                val onSearch: (String) -> Unit = remember {
                    { searchQuery ->
                        if (searchQuery.isNotEmpty()) {
                            navController.navigate("search/${URLEncoder.encode(searchQuery, "UTF-8")}")

                            if (dataStore[PauseSearchHistoryKey] != true) {
                                lifecycleScope.launch(Dispatchers.IO) {
                                    database.query {
                                        insert(SearchHistory(query = searchQuery))
                                    }
                                }
                            }
                        }
                    }
                }

                val currentRoute by remember { derivedStateOf { navBackStackEntry?.destination?.route } }

                val inSearchScreen by remember {
                    derivedStateOf { currentRoute?.startsWith("search/") == true }
                }
                val inLockscreenSettings = currentRoute?.startsWith("settings/lockscreen") == true
                val inAmbientMode = currentRoute == "ambient_mode" ||
                    currentRoute == "chorus_cues" ||
                    currentRoute?.startsWith("blend_story/") == true
                val inUpdateScreen = currentRoute == "update"
                val inAuthOrWebViewRoute =
                    currentRoute == "login" ||
                    currentRoute == "settings/spotify_import" ||
                    currentRoute?.startsWith("settings/discord") == true ||
                    currentRoute?.startsWith("settings/lastfm") == true
                val navigationItemRoutes = remember(navigationItems) {
                    navigationItems.map { it.route }.toSet()
                }

                val shouldShowNavigationBar =
                    currentRoute != null &&
                        !inAmbientMode &&
                        !inAuthOrWebViewRoute &&
                        !inUpdateScreen

                val jamRoomState by com.music.chorus.sync.ChorusSyncManager.ltState.collectAsState()
                val isRestoringDiscovery by pushkar.chorus.music.ChorusCues.ChorusCuesSession.discoveryRestoring.collectAsState()
                val currentActiveMediaId = playerConnection?.player?.currentMediaItem?.mediaId
                val hideMiniForDiscoveryLeak = isRestoringDiscovery &&
                    (currentActiveMediaId == null || currentActiveMediaId in pushkar.chorus.music.ChorusCues.ChorusCuesSession.discoveryTrackIds)
                LaunchedEffect(isRestoringDiscovery, currentActiveMediaId) {
                    if (isRestoringDiscovery) {
                        if (currentActiveMediaId != null && currentActiveMediaId !in pushkar.chorus.music.ChorusCues.ChorusCuesSession.discoveryTrackIds) {
                            pushkar.chorus.music.ChorusCues.ChorusCuesSession.finishRestoringFromDiscovery()
                        } else {
                            kotlinx.coroutines.delay(900L)
                            pushkar.chorus.music.ChorusCues.ChorusCuesSession.finishRestoringFromDiscovery()
                        }
                    }
                }
                val shouldShowMiniPlayer =
                    !inAmbientMode &&
                        !inAuthOrWebViewRoute &&
                        !inUpdateScreen &&
                        !hideMiniForDiscoveryLeak &&
                        jamRoomState.role != pushkar.chorus.music.sync.LtRole.GUEST

                val isLandscape = configuration.containerDpSize.width > configuration.containerDpSize.height

                val showRail =
                    isLandscape && !inAmbientMode && !inAuthOrWebViewRoute

                val navPadding = if (shouldShowNavigationBar && !showRail) {
                    NavigationBarHeight + FloatingToolbarBottomPadding
                } else {
                    0.dp
                }

                val navigationBarHeight by animateDpAsState(
                    targetValue = if (shouldShowNavigationBar && !showRail) NavigationBarHeight else 0.dp,
                    animationSpec = NavigationBarAnimationSpec,
                    label = "navBarHeight",
                )

                val (collapseNavBarOnScroll) = rememberPreference(
                    pushkar.chorus.music.constants.CollapseNavBarOnScrollKey,
                    defaultValue = true,
                )
                val floatingNavBarScrollConnection = pushkar.chorus.music.ui.component.rememberFloatingNavBarScrollConnection()
                LaunchedEffect(currentRoute) {
                    floatingNavBarScrollConnection.expand()
                }
                val playerBottomSheetState = rememberBottomSheetState(
                    dismissedBound = 0.dp,
                    collapsedBound = if (!showRail) {
                        bottomInset +
                            MiniPlayerHeight +
                            FloatingToolbarBottomPadding +
                            (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp) +
                            MiniPlayerHeight
                    } else {
                        bottomInset +
                            (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp) +
                            MiniPlayerHeight
                    },
                    expandedBound = maxHeight,
                    playerMotionSpec = PlayerSheetMotionSpec,
                )

                val onShuffleClick: (() -> Unit)? = remember(playerConnection, playerBottomSheetState) {
                    playerConnection?.let { connection ->
                        {
                            if (playerBottomSheetState.isExpanded) {
                                playerBottomSheetState.collapseSoft()
                            }
                            connection.player.shuffleModeEnabled = !connection.player.shuffleModeEnabled
                        }
                    }
                }

                val playerMediaMetadata = playerConnection?.player?.currentMediaItem?.mediaMetadata
                val hasDockedPlayerAccessory =
                    playerMediaMetadata != null && !showRail && shouldShowNavigationBar && !inLockscreenSettings

                val playerAwareWindowInsets = remember(
                    bottomInset,
                    shouldShowNavigationBar,
                    shouldShowMiniPlayer,
                    inLockscreenSettings,
                    playerBottomSheetState.isDismissed,
                    showRail,
                ) {
                    var bottom = bottomInset
                    if (shouldShowNavigationBar && !showRail && !inLockscreenSettings) {
                        bottom += MiniPlayerHeight + FloatingToolbarBottomPadding
                    }
                    if (!playerBottomSheetState.isDismissed && shouldShowMiniPlayer && !inLockscreenSettings) {
                        bottom += MiniPlayerHeight + (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp)
                    }
                    windowsInsets
                        .only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)
                        .add(WindowInsets(top = AppBarHeight, bottom = bottom))
                }

                val topAppBarScrollBehavior = appBarScrollBehavior(
                    canScroll = {
                        !inSearchScreen &&
                            (playerBottomSheetState.isCollapsed || playerBottomSheetState.isDismissed)
                    },
                )

                LaunchedEffect(navBackStackEntry) {
                    if (inSearchScreen) {
                        val searchQuery = withContext(Dispatchers.IO) {
                            val rawQuery = navBackStackEntry?.arguments?.getString("query").orEmpty()
                            try {
                                if (rawQuery.isNotEmpty()) URLDecoder.decode(rawQuery, "UTF-8") else ""
                            } catch (e: Exception) {
                                rawQuery
                            }
                        }
                        onQueryChange(
                            TextFieldValue(
                                searchQuery,
                                TextRange(searchQuery.length)
                            )
                        )
                    } else if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        onQueryChange(TextFieldValue())
                    }

                    if (navigationItems.fastAny { it.route == navBackStackEntry?.destination?.route }) {
                        if (navigationItems.fastAny { it.route == previousTab }) {
                            topAppBarScrollBehavior.state.resetHeightOffset()
                        }
                    }

                    topAppBarScrollBehavior.state.resetHeightOffset()

                    navController.currentBackStackEntry?.destination?.route?.let {
                        setPreviousTab(it)
                    }
                }

                LaunchedEffect(playerConnection) {
                    val player = playerConnection?.player ?: return@LaunchedEffect
                    if (player.currentMediaItem == null) {
                        if (!playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.dismiss()
                        }
                    } else {
                        if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                LaunchedEffect(playerConnection, playerBottomSheetState) {
                    val connection = playerConnection ?: return@LaunchedEffect
                    connection.mediaMetadata.collect { meta ->
                        if (meta == null) {
                            if (!playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.dismiss()
                            }
                        } else if (playerBottomSheetState.isDismissed) {
                            playerBottomSheetState.collapseSoft()
                        }
                    }
                }

                DisposableEffect(playerConnection, playerBottomSheetState) {
                    val player = playerConnection?.player ?: return@DisposableEffect onDispose { }
                    val listener = object : Player.Listener {
                        override fun onMediaItemTransition(
                            mediaItem: MediaItem?,
                            reason: Int,
                        ) {
                            if (mediaItem != null && playerBottomSheetState.isDismissed) {
                                playerBottomSheetState.collapseSoft()
                            }
                        }
                    }
                    player.addListener(listener)
                    onDispose {
                        player.removeListener(listener)
                    }
                }

                val shouldShowTopBar = remember(navBackStackEntry) {
                    val route = navBackStackEntry?.destination?.route
                    route in topLevelScreens && route != "settings"
                }

                val coroutineScope = rememberCoroutineScope()
                var sharedSong: SongItem? by remember {
                    mutableStateOf(null)
                }
                val snackbarHostState = remember { SnackbarHostState() }
                var showSettingDialoge by remember { mutableStateOf(false) }
                var showCreatePlaylistDialog by remember { mutableStateOf(false) }

                val (lastOpenedVersionCode, setLastOpenedVersionCode) = rememberPreference(pushkar.chorus.music.constants.LastOpenedVersionCodeKey, -1)
                var showWelcomeDialog by remember { mutableStateOf(false) }

                LaunchedEffect(lastOpenedVersionCode) {
                    if (lastOpenedVersionCode < BuildConfig.VERSION_CODE) {
                        showWelcomeDialog = true
                    }
                }

                LaunchedEffect(Unit) {
                    if (pendingIntent != null) {
                        handleDeepLinkIntent(pendingIntent!!, navController)
                        handleAssistantSearchIntent(pendingIntent!!, navController)
                        pendingIntent = null
                    } else if (intent != null && (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND)) {
                        handleDeepLinkIntent(intent, navController)

                    } else if (intent != null && intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
                        handleAssistantSearchIntent(intent, navController)

                    } else if (intent != null && intent.action == "pushkar.chorus.music.action.OPEN_UPDATE") {
                        handleUpdateIntent(intent, navController)
                    }
                }

                DisposableEffect(Unit) {
                    val listener = androidx.core.util.Consumer<Intent> { intent ->
                        if (intent.action == Intent.ACTION_VIEW || intent.action == Intent.ACTION_SEND) {
                            handleDeepLinkIntent(intent, navController)

                        } else if (intent.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) {
                            handleAssistantSearchIntent(intent, navController)

                        } else if (intent.action == "pushkar.chorus.music.action.OPEN_UPDATE") {
                            handleUpdateIntent(intent, navController)
                        }
                    }

                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }

                val currentTitle = when (navBackStackEntry?.destination?.route) {
                    Screens.Home.route -> stringResource(R.string.home)
                    Screens.Explore.route -> stringResource(R.string.tab_explore)
                    Screens.Search.route -> stringResource(R.string.search)
                    Screens.Library.route -> stringResource(R.string.filter_library)
                    else -> ""
                }

                val pauseListenHistory by rememberPreference(PauseListenHistoryKey, defaultValue = false)
                val eventCount by database.eventCount().collectAsState(initial = 0)
                val showHistoryButton = remember(pauseListenHistory, eventCount) {
                    !(pauseListenHistory && eventCount == 0)
                }
                val ringtoneViewModel: RingtoneViewModel = viewModel()
                val ringtoneUiState by ringtoneViewModel.uiState.collectAsState()

                val topRefreshOverlayState = remember { TopRefreshOverlayState() }
                LaunchedEffect(currentRoute) {
                    topRefreshOverlayState.pullRefreshState = null
                    topRefreshOverlayState.isRefreshing = false
                }

                // Non-blocking daily auto-sync for all cached Chorus Blends + periodic WorkManager sync
                LaunchedEffect(Unit) {
                    pushkar.chorus.music.blend.BlendSyncWorker.schedule(this@MainActivity)
                    kotlinx.coroutines.delay(2_000L)
                    pushkar.chorus.music.blend.BlendApi.syncAllStaleBlends(this@MainActivity, database)
                }

                // Incoming Chorus Blend invite dialog (works for both logged-in & non-login users)
                val expandPlayerFromFlow by pushkar.chorus.music.ChorusCues.ChorusCuesSession.expandPlayerRequest.collectAsState()
                LaunchedEffect(expandPlayerFromFlow) {
                    if (expandPlayerFromFlow) {
                        pushkar.chorus.music.ChorusCues.ChorusCuesSession.expandPlayerRequest.value = false
                        androidx.compose.runtime.snapshotFlow {
                            navController.currentBackStackEntry?.destination?.route
                        }.first { it != "chorus_cues" }
                        kotlinx.coroutines.delay(140L)
                        if (playerMediaMetadata != null) {
                            playerBottomSheetState.expandSoft()
                        }
                    }
                }
                val pendingBlendToken by pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.collectAsState()
                var pendingBlendInviter by remember { mutableStateOf<String?>(null) }
                var pendingBlendError by remember { mutableStateOf<String?>(null) }
                var pendingBlendJoining by remember { mutableStateOf(false) }
                var showBlendAuthSheet by remember { mutableStateOf(false) }
                val blendJoinScope = rememberCoroutineScope()
                val blendCtx = LocalContext.current
                val blendChorusAccount by remember(blendCtx) {
                    com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(blendCtx)
                }.collectAsState(initial = null)
                val isBlendAccountSignedIn = !blendChorusAccount?.username.isNullOrBlank()
                LaunchedEffect(pendingBlendToken, isBlendAccountSignedIn) {
                    val tok = pendingBlendToken ?: return@LaunchedEffect
                    if (!isBlendAccountSignedIn) {
                        android.widget.Toast.makeText(
                            blendCtx,
                            "Sign in to a Chorus account to join or create a Blend.",
                            android.widget.Toast.LENGTH_LONG,
                        ).show()
                        showBlendAuthSheet = true
                        return@LaunchedEffect
                    }
                    pendingBlendError = null
                    pendingBlendJoining = false
                    pendingBlendInviter = null
                    pushkar.chorus.music.blend.BlendApi.getBlend(tok)
                        .onSuccess { fetched ->
                            pendingBlendInviter = fetched.members.firstOrNull()?.displayName ?: "a friend"
                        }
                        .onFailure { err ->
                            android.widget.Toast.makeText(
                                blendCtx,
                                err.message ?: "Could not open Blend invite.",
                                android.widget.Toast.LENGTH_LONG,
                            ).show()
                            pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.value = null
                        }
                }
                if (showBlendAuthSheet) {
                    pushkar.chorus.music.ui.screens.auth.ChorusAuthPage(
                        onDismiss = {
                            showBlendAuthSheet = false
                            if (!isBlendAccountSignedIn) {
                                pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.value = null
                            }
                        },
                        onAuthenticated = { showBlendAuthSheet = false },
                    )
                }
                if (pendingBlendToken != null && pendingBlendInviter != null) {
                    val tok = pendingBlendToken!!
                    val inviter = pendingBlendInviter!!
                    pushkar.chorus.music.ui.component.BlendNameDialog(
                        inviterName = inviter,
                        initialName = remember(tok) { pushkar.chorus.music.blend.BlendStore.getDisplayName(blendCtx) },
                        isSubmitting = pendingBlendJoining,
                        errorMessage = pendingBlendError,
                        onDismiss = {
                            if (!pendingBlendJoining) {
                                pendingBlendInviter = null
                                pendingBlendError = null
                                pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.value = null
                            }
                        },
                        onConfirm = { enteredName ->
                            if (pendingBlendJoining) return@BlendNameDialog
                            pushkar.chorus.music.blend.BlendStore.setDisplayName(blendCtx, enteredName)
                            pendingBlendJoining = true
                            pendingBlendError = null
                            blendJoinScope.launch {
                                val snapshot = pushkar.chorus.music.blend.BlendApi.buildLocalSnapshot(blendCtx, database, enteredName)
                                pushkar.chorus.music.blend.BlendApi.joinBlend(blendCtx, tok, snapshot)
                                    .onSuccess { joined ->
                                        val plId = runCatching {
                                            pushkar.chorus.music.blend.BlendApi.ensureLocalPlaylist(database, joined)
                                        }.getOrNull()
                                        pendingBlendJoining = false
                                        pendingBlendInviter = null
                                        pendingBlendError = null
                                        pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.value = null
                                        android.widget.Toast.makeText(
                                            blendCtx,
                                            "Joined ${joined.playlistTitle}!",
                                            android.widget.Toast.LENGTH_SHORT,
                                        ).show()
                                        if (plId != null) {
                                            navController.navigate("my_playlist/$plId") {
                                                launchSingleTop = true
                                            }
                                        } else {
                                            navController.navigate(Screens.Library.route) {
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                    .onFailure { err ->
                                        pendingBlendJoining = false
                                        pendingBlendError = err.message ?: "Could not join Blend."
                                        android.widget.Toast.makeText(
                                            blendCtx,
                                            pendingBlendError,
                                            android.widget.Toast.LENGTH_LONG,
                                        ).show()
                                    }
                            }
                        },
                    )
                }

                val sharedChorusAccount by remember(context) {
                    com.music.chorus.auth.ChorusAccountManager.observeActiveAccount(context)
                }.collectAsState(initial = null)
                val sharedChorusAvatar = remember(sharedChorusAccount?.avatarUrl) {
                    com.music.chorus.sync.AvatarSync.resolveAvatarUrl(sharedChorusAccount?.avatarUrl)
                }
                val sharedEffectiveAvatar = when {
                    isOffline -> null
                    !sharedChorusAvatar.isNullOrBlank() -> sharedChorusAvatar
                    else -> accountImageUrl
                }

                CompositionLocalProvider(
                    LocalRingtoneViewModel provides ringtoneViewModel,
                    LocalDatabase provides database,
                    pushkar.chorus.music.ui.screens.LocalNothingMoodCards provides nothingTheme,
                    LocalContentColor provides if (pureBlack) Color.White else contentColorFor(MaterialTheme.colorScheme.surface),
                    LocalPlayerConnection provides playerConnection,
                    LocalPlayerController provides remember(playerConnection) {
                        playerConnection?.let(::PlayerConnectionController)
                    },
                    LocalPlayerAwareWindowInsets provides playerAwareWindowInsets,
                    LocalDownloadUtil provides downloadUtil,
                    LocalShimmerTheme provides getShimmerTheme(),
                    LocalSyncUtils provides syncUtils,
                    LocalSnackbarHostState provides snackbarHostState,
                    LocalIsOffline provides isOffline,
                    LocalIsPlayerExpanded provides remember(playerBottomSheetState) {
                        derivedStateOf {
                            playerBottomSheetState.isExpanded && playerBottomSheetState.progress >= 0.99f
                        }
                    }.value,
                    LocalTopRefreshOverlay provides topRefreshOverlayState,
                    LocalAppStrings provides AndroidAppStrings,
                    LocalAppDrawables provides AndroidAppDrawables,
                ) {

                    val topBarHazeState = remember { HazeState() }

                    Scaffold(
                        containerColor = Color.Transparent,
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .padding(horizontal = 24.dp, vertical = 12.dp)
                            ) { data ->
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = if (pureBlack) Color(0xFF1C1C1E) else MaterialTheme.colorScheme.surfaceContainerHigh,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    tonalElevation = 6.dp,
                                    shadowElevation = 6.dp,
                                ) {
                                    Text(
                                        text = data.visuals.message,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                                    )
                                }
                            }
                        },
                        topBar = {
                            AnimatedVisibility(
                                visible = shouldShowTopBar,
                                enter = fadeIn(animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec),
                                exit = fadeOut(animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec)
                            ) {
                                AppTopBar(
                                    title = currentTitle,
                                    currentRoute = currentRoute,
                                    isOffline = isOffline,
                                    showHistoryButton = showHistoryButton,
                                    accountImageUrl = accountImageUrl,
                                    scrollBehavior = topAppBarScrollBehavior,
                                    pureBlack = pureBlack,
                                    showRail = showRail,
                                    cutoutInsets = cutoutInsets,
                                    hazeState = topBarHazeState,
                                    onHistoryClick = { navController.navigate("history") },
                                    onStatsClick = { navController.navigate("stats") },
                                    onSettingsClick = { showSettingDialoge = true },
                                    onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                    onCreateBlendClick = { navController.navigate("create_blend") },
                                    onJammingClick = { navController.navigate("listen_together") },
                                )
                                val jamCtx = LocalContext.current
                                val jamLifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                                val jamPrimaryColor = MaterialTheme.colorScheme.primary
                                val jamSecondaryColor = MaterialTheme.colorScheme.secondary
                                val jamSurfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                val jamIsNothing = MaterialTheme.isNothingTheme
                                val jamNothingRed = pushkar.chorus.music.ui.theme.NothingRed
                                SideEffect {
                                    pushkar.chorus.music.ui.components.JammingUnreadState.bubblePrimaryColor =
                                        (if (jamIsNothing) jamNothingRed else jamPrimaryColor).toArgb()
                                    pushkar.chorus.music.ui.components.JammingUnreadState.bubbleSecondaryColor =
                                        (if (jamIsNothing) jamNothingRed else jamSecondaryColor).toArgb()
                                    pushkar.chorus.music.ui.components.JammingUnreadState.bubbleSurfaceColor =
                                        jamSurfaceColor.toArgb()
                                }
                            }
                        },
                        bottomBar = {
                            AnimatedVisibility(
                                visible = !inLockscreenSettings,
                                enter = slideInVertically(
                                    animationSpec = tween(durationMillis = pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
                                    initialOffsetY = { it },
                                ) + fadeIn(
                                    animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec
                                ),
                                exit = slideOutVertically(
                                    animationSpec = tween(durationMillis = pushkar.chorus.music.ui.theme.ChorusMotion.PAGE_DURATION_MS, easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide),
                                    targetOffsetY = { it },
                                ) + fadeOut(
                                    animationSpec = pushkar.chorus.music.ui.theme.ChorusMotion.TabFadeSpec
                                ),
                            ) {
                                AppBottomBar(
                                    navController = navController,
                                    currentRoute = currentRoute,
                                    navigationItems = navigationItems,
                                    playerBottomSheetState = playerBottomSheetState,
                                    shouldShowNavigationBar = shouldShowNavigationBar,
                                    shouldShowMiniPlayer = shouldShowMiniPlayer,
                                    showRail = showRail,
                                    isOffline = isOffline,
                                    useNewMiniPlayerDesign = useNewMiniPlayerDesign,
                                    pureBlack = pureBlack,
                                    bottomInset = bottomInset,
                                    bottomInsetDp = bottomInsetDp,
                                    topAppBarScrollBehavior = topAppBarScrollBehavior,
                                    onShuffleClick = onShuffleClick,
                                    isNavBarHidden = collapseNavBarOnScroll && floatingNavBarScrollConnection.isNavBarHidden,
                                    onExpandNavBar = { floatingNavBarScrollConnection.expand() },
                                    railOffsetWidth = if (showRail) pushkar.chorus.music.ui.component.FloatingRailSlotWidth else 0.dp,
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .nestedScroll(topAppBarScrollBehavior.nestedScrollConnection)
                            .let { base ->
                                if (collapseNavBarOnScroll) base.nestedScroll(floatingNavBarScrollConnection) else base
                            }
                    ) {
                        Row(
                            Modifier
                                .fillMaxSize()
                                .background(
                                    if (activeGradientWash != null) {
                                        Color.Transparent
                                    } else if (pureBlack) {
                                        Color.Black
                                    } else {
                                        MaterialTheme.colorScheme.background
                                    }
                                )
                                .hazeSource(state = topBarHazeState)
                        ) {
                            val onRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                                { screen: Screens, isSelected: Boolean ->
                                    if (playerBottomSheetState.isExpanded) {
                                        playerBottomSheetState.collapseSoft()
                                    }

                                    if (isSelected && navController.currentDestination?.route == screen.route) {
                                        navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                        coroutineScope.launch {
                                            topAppBarScrollBehavior.state.resetHeightOffset()
                                        }
                                    } else {
                                        val popped = navController.popBackStack(screen.route, inclusive = false)
                                        if (!popped) {
                                            navController.navigate(screen.route) {
                                                popUpTo(navController.graph.startDestinationId) {
                                                    saveState = true
                                                }
                                                launchSingleTop = true
                                                restoreState = true
                                            }
                                        }
                                    }
                                }
                            }

                            if (showRail && !inLockscreenSettings && !inUpdateScreen) {
                                Spacer(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .windowInsetsPadding(
                                            WindowInsets.systemBars
                                                .only(WindowInsetsSides.Start)
                                                .union(cutoutInsets.only(WindowInsetsSides.Start))
                                        )
                                        .width(pushkar.chorus.music.ui.component.FloatingRailSlotWidth)
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                AppNavHost(
                                    navController = navController,
                                    navigationItems = navigationItems,
                                    startDestination = when (tabOpenedFromShortcut ?: defaultOpenTab) {
                                        NavigationTab.HOME -> Screens.Home
                                        NavigationTab.EXPLORE -> Screens.Explore
                                        NavigationTab.SEARCH -> Screens.Search
                                        NavigationTab.LIBRARY -> Screens.Library
                                    }.route,
                                    topAppBarScrollBehavior = topAppBarScrollBehavior,
                                    activity = this@MainActivity,
                                    snackbarHostState = snackbarHostState,
                                )
                            }
                        }
                    }

                    // Render floating landscape sidebar above Scaffold/BottomSheetPlayer so the bottom
                    // account avatar receives taps unobstructed when the player is collapsed.
                    val isSheetNearCollapsed by remember(playerBottomSheetState) {
                        derivedStateOf { playerBottomSheetState.progress < 0.35f }
                    }
                    val showLandscapeRail = showRail && !inLockscreenSettings && !inUpdateScreen && isSheetNearCollapsed
                    if (showLandscapeRail) {
                        val onOverlayRailItemClick: (Screens, Boolean) -> Unit = remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
                            { screen: Screens, isSelected: Boolean ->
                                if (playerBottomSheetState.isExpanded) {
                                    playerBottomSheetState.collapseSoft()
                                }
                                if (isSelected && navController.currentDestination?.route == screen.route) {
                                    navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                                    coroutineScope.launch {
                                        topAppBarScrollBehavior.state.resetHeightOffset()
                                    }
                                } else {
                                    val popped = navController.popBackStack(screen.route, inclusive = false)
                                    if (!popped) {
                                        navController.navigate(screen.route) {
                                            popUpTo(navController.graph.startDestinationId) {
                                                saveState = true
                                            }
                                            launchSingleTop = true
                                            restoreState = true
                                        }
                                    }
                                }
                            }
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .fillMaxHeight()
                                .graphicsLayer {
                                    val fade = (1f - playerBottomSheetState.progress * 3f).coerceIn(0f, 1f)
                                    alpha = fade
                                }
                        ) {
                            AppNavigationRail(
                                navigationItems = navigationItems,
                                currentRoute = currentRoute,
                                onItemClick = onOverlayRailItemClick,
                                pureBlack = pureBlack,
                                cutoutInsets = cutoutInsets,
                                accountImageUrl = sharedEffectiveAvatar,
                                onAccountClick = {
                                    if (currentRoute == "settings") {
                                        navController.navigate("settings/account")
                                    } else {
                                        showSettingDialoge = true
                                    }
                                },
                            )
                        }
                    }

                    val isMainTabRoute = currentRoute in listOf(
                        Screens.Home.route,
                        Screens.Explore.route,
                        Screens.Search.route,
                        Screens.Library.route,
                    )

                    val showSharedAccountRoute = !showRail && (isMainTabRoute || currentRoute == "settings")
                    Box(
                        contentAlignment = Alignment.CenterEnd,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                            .windowInsetsPadding(cutoutInsets.only(WindowInsetsSides.End))
                            .padding(end = 12.dp)
                            .height(AppBarHeight)
                            .graphicsLayer {
                                val collapseFactor = if (showSharedAccountRoute) {
                                    (1f - playerBottomSheetState.progress * 3f).coerceIn(0f, 1f)
                                } else {
                                    0f
                                }
                                alpha = collapseFactor
                                val s = 0.72f + 0.28f * collapseFactor
                                scaleX = s
                                scaleY = s
                            }
                    ) {
                        val showAccountBtn by remember(showSharedAccountRoute, playerBottomSheetState) {
                            derivedStateOf { showSharedAccountRoute && playerBottomSheetState.progress < 0.35f }
                        }
                        if (showAccountBtn) {
                            pushkar.chorus.music.ui.component.TopBarAccountButton(
                                accountImageUrl = sharedEffectiveAvatar,
                                onClick = {
                                    if (currentRoute == "settings") {
                                        navController.navigate("settings/account")
                                    } else {
                                        showSettingDialoge = true
                                    }
                                },
                                modifier = Modifier.clip(CircleShape),
                            )
                        }
                    }

                    com.music.chorus.auth.SecurityChallengeMonitor()
                    pushkar.chorus.music.ui.utils.GpuStartupWarmup()
                    // Pre-warm Explore page cache off the main thread after Home settles so the
                    // very first tap on Explore feels instant on fresh installs.
                    LaunchedEffect(Unit) {
                        kotlinx.coroutines.delay(900L)
                        pushkar.chorus.music.ui.utils.MediaMetadataResolver.prewarmExplore()
                    }

                    val isPlayerCollapsedForRefresh by remember(playerBottomSheetState) {
                        derivedStateOf {
                            !playerBottomSheetState.isExpanded && playerBottomSheetState.progress < 0.05f
                        }
                    }
                    topRefreshOverlayState.pullRefreshState?.let { refreshState ->
                        val isPullingOrRefreshing = refreshState.distanceFraction > 0.001f || topRefreshOverlayState.isRefreshing
                        val isNothingRefresh = MaterialTheme.isNothingTheme
                        AnimatedVisibility(
                            visible = isPullingOrRefreshing && isPlayerCollapsedForRefresh,
                            enter = androidx.compose.animation.slideInVertically(
                                initialOffsetY = { -it },
                                animationSpec = tween(
                                    durationMillis = if (pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe) 90 else 140,
                                    easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                                ),
                            ) + fadeIn(tween(80)),
                            exit = androidx.compose.animation.slideOutVertically(
                                targetOffsetY = { -it },
                                animationSpec = tween(
                                    durationMillis = if (pushkar.chorus.music.ui.theme.ChorusMotion.isThermalSafe) 100 else 160,
                                    easing = pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide,
                                ),
                            ) + fadeOut(tween(120)),
                            modifier = Modifier
                                .align(Alignment.TopCenter)
                                .zIndex(25f)
                                .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top))
                                .padding(top = 6.dp),
                        ) {
                            TopMaterial3ExpressiveRefreshIndicator(
                                state = refreshState,
                                isRefreshing = topRefreshOverlayState.isRefreshing,
                                containerColor = if (isNothingRefresh) {
                                    pushkar.chorus.music.ui.theme.NothingRed.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                color = if (isNothingRefresh) {
                                    pushkar.chorus.music.ui.theme.NothingRed
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                    }

                    BottomSheetMenu(
                        state = LocalMenuState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    BottomSheetPage(
                        state = LocalBottomSheetPageState.current,
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )

                    sharedSong?.let { song ->
                        playerConnection?.let {
                            Dialog(
                                onDismissRequest = { sharedSong = null },
                                properties = DialogProperties(usePlatformDefaultWidth = false),
                            ) {
                                Surface(
                                    modifier = Modifier.padding(24.dp),
                                    shape = RoundedCornerShape(16.dp),
                                    color = AlertDialogDefaults.containerColor,
                                    tonalElevation = AlertDialogDefaults.TonalElevation,
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        YouTubeSongMenu(
                                            song = song,
                                            navController = navController,
                                            onDismiss = { sharedSong = null },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    RingtoneTrimmerDialog(
                        isVisible = ringtoneUiState.showTrimmer,
                        songId = ringtoneUiState.targetSongId,
                        songTitle = ringtoneUiState.targetSongTitle,
                        duration = ringtoneUiState.targetSongDuration,
                        onDismiss = { ringtoneViewModel.hideTrimmer() },
                        onResolveStreamUrl = { ringtoneViewModel.getStreamUrl(this@MainActivity, it) },
                        onConfirm = { start, end -> ringtoneViewModel.setAsRingtone(this@MainActivity, start, end) }
                    )

                    if (ringtoneUiState.showProgress) {
                        RingtoneProgressDialog(
                            isVisible = ringtoneUiState.showProgress,
                            progress = ringtoneUiState.progress,
                            statusMessage = ringtoneUiState.statusMessage,
                            isComplete = ringtoneUiState.isComplete,
                            isSuccess = ringtoneUiState.isSuccess,
                            onDismiss = { ringtoneViewModel.dismissProgress() },
                            onOpenSettings = { ringtoneViewModel.openRingtoneSettings(this@MainActivity) }
                        )
                    }

                    if (showSettingDialoge) {
                        SettingDialoge(
                            onDismissRequest = { showSettingDialoge = false },
                            onNavigate = { route ->
                                showSettingDialoge = false
                                navController.navigate(route) {
                                    launchSingleTop = true
                                }
                            },
                            homeViewModel = homeViewModel
                        )
                    }

                    if (showCreatePlaylistDialog) {
                        CreatePlaylistDialog(
                            onDismiss = { showCreatePlaylistDialog = false },
                            initialTextFieldValue = null,
                            allowSyncing = true,
                            onPlaylistCreated = { playlistId ->
                                showCreatePlaylistDialog = false
                                navController.navigate("my_playlist/$playlistId")
                            }
                        )
                    }

                    if (showWelcomeDialog) {
                        WelcomeDialog(
                            onDismissRequest = {
                                showWelcomeDialog = false
                                setLastOpenedVersionCode(BuildConfig.VERSION_CODE)
                            }
                        )
                    }

                    if (showUpdateDialog) {
                        StartupUpdateDialog(
                            version = latestUpdateVersion,
                            changelog = latestUpdateChangelog,
                            description = latestUpdateDescription,
                            size = latestUpdateSize,
                            releaseDate = latestUpdateDate,
                            apkUrl = latestUpdateApkUrl,
                            onOpenUpdateTab = {
                                showUpdateDialog = false
                                navController.navigate("update")
                            },
                            onLater = {
                                showUpdateDialog = false
                            },
                        )
                    } else {
                        whatsNewInfo?.let { info ->
                            pushkar.chorus.music.chorusmusic.component.WhatsNewDialog(
                                version = BuildConfig.VERSION_NAME,
                                info = info,
                                onDismiss = {
                                    pushkar.chorus.music.chorusmusic.updater.saveLastSeenChangelogVersion(
                                        context,
                                        BuildConfig.VERSION_NAME,
                                    )
                                    whatsNewInfo = null
                                },
                            )
                        }
                    }

                    val activePlayerConnection = playerConnection
                    if (activePlayerConnection != null) {
                        FullscreenVideoHost(
                            activePlayerConnection = activePlayerConnection,
                            isLandscape = isLandscape,
                            isPlayerExpanded = playerBottomSheetState.isExpanded,
                            onShareVideo = { videoId ->
                                val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(
                                        android.content.Intent.EXTRA_TEXT,
                                        "https://music.youtube.com/watch?v=$videoId",
                                    )
                                }
                                startActivity(android.content.Intent.createChooser(intent, null))
                            },
                        )
                    }

                }
            }
        }
    }

    private fun handleDeepLinkIntent(intent: Intent, navController: NavHostController) {
        if (intent.getBooleanExtra("open_jamming", false)) {
            intent.removeExtra("open_jamming")
            navController.navigate("listen_together") { launchSingleTop = true }
            return
        }
        var uri = intent.data
        if (uri == null) {
            val extraText = intent.extras?.getString(Intent.EXTRA_TEXT)
            if (extraText != null) {
                val urlRegex = "(https?://[^\\s]+)".toRegex()
                val match = urlRegex.find(extraText)
                if (match != null) {
                    uri = match.value.toUri()
                }
            }
        }
        if (uri == null) return

        intent.data = null
        intent.removeExtra(Intent.EXTRA_TEXT)

        // Incoming Chorus Blend invite link (https://.../b/<code> or chorus://blend/<code>)
        val blendCode = pushkar.chorus.music.blend.BlendApi.extractInviteCode(uri.toString())
        if (blendCode != null) {
            pushkar.chorus.music.blend.BlendEventBus.pendingInviteToken.value = blendCode
            return
        }

        val coroutineScope = lifecycle.coroutineScope

        when (val path = uri.pathSegments.firstOrNull()) {
            "playlist" -> uri.getQueryParameter("list")?.let { playlistId ->
                if (playlistId.startsWith("OLAK5uy_")) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.albumSongs(playlistId).onSuccess { songs ->
                            songs.firstOrNull()?.album?.id?.let { browseId ->
                                withContext(Dispatchers.Main) {
                                    navController.navigateToAlbum(browseId)
                                }
                            }
                        }.onFailure { reportException(it) }
                    }
                } else {
                    navController.navigate("online_playlist/$playlistId")
                }
            }

            "browse" -> uri.lastPathSegment?.let { browseId ->
                navController.navigateToAlbum(browseId)
            }

            "channel", "c" -> uri.lastPathSegment?.let { artistId ->
                navController.navigateToArtist(artistId)
            }

            "search" -> {
                uri.getQueryParameter("q")?.let {
                    navController.navigate("search/${URLEncoder.encode(it, "UTF-8")}")
                }
            }

            else -> {
                val videoId = when {
                    uri.getQueryParameter("v") != null -> uri.getQueryParameter("v")
                    uri.host == "youtu.be" || uri.host == "music.youtube.com" -> uri.pathSegments.firstOrNull()
                    else -> null
                }

                val playlistId = uri.getQueryParameter("list")

                if (videoId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(listOf(videoId), playlistId).onSuccess { queue ->
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = queue.firstOrNull()?.id, playlistId = playlistId),
                                        queue.firstOrNull()?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                } else if (playlistId != null) {
                    coroutineScope.launch(Dispatchers.IO) {
                        YouTube.queue(null, playlistId).onSuccess { queue ->
                            val firstItem = queue.firstOrNull()
                            withContext(Dispatchers.Main) {
                                var attempts = 0
                                while (playerConnection == null && attempts < 20) {
                                    delay(100)
                                    attempts++
                                }
                                playerConnection?.playQueue(
                                    YouTubeQueue(
                                        WatchEndpoint(videoId = firstItem?.id, playlistId = playlistId),
                                        firstItem?.toMediaMetadata()
                                    )
                                )
                            }
                        }.onFailure {
                            reportException(it)
                        }
                    }
                }
            }
        }
    }

    private fun setSystemBarAppearance(isDark: Boolean) {
        WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }

    private fun handleAssistantSearchIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action != android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) return
        val query = intent.getStringExtra(android.app.SearchManager.QUERY)?.trim().orEmpty()
        intent.action = null
        if (query.isNotEmpty()) {
            navController.navigate("search/${URLEncoder.encode(query, "UTF-8")}") {
                launchSingleTop = true
            }
        }

        lifecycleScope.launch(Dispatchers.IO) {
            var attempts = 0
            while (playerConnection == null && attempts < 30) {
                delay(100)
                attempts++
            }
            val connection = playerConnection ?: return@launch

            if (query.isEmpty()) {
                val hasCurrent = withContext(Dispatchers.Main) {
                    val player = connection.player
                    if (player.currentMediaItem != null) {
                        player.play()
                        true
                    } else {
                        false
                    }
                }
                if (!hasCurrent) {
                    val liked = database.likedSongsByCreateDateAsc().firstOrNull().orEmpty()
                    if (liked.isNotEmpty()) {
                        val items = liked.shuffled().map { it.toMediaItem() }
                        withContext(Dispatchers.Main) {
                            connection.playQueue(
                                pushkar.chorus.music.playback.queues.ListQueue(
                                    title = getString(R.string.liked_songs),
                                    items = items,
                                    startIndex = 0,
                                ),
                            )
                        }
                    }
                }
                return@launch
            }

            val onlineSong = runCatching {
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
                    .getOrNull()
                    ?.items
                    ?.filterIsInstance<SongItem>()
                    ?.firstOrNull()
            }.getOrNull()

            if (onlineSong != null) {
                withContext(Dispatchers.Main) {
                    connection.playQueue(YouTubeQueue.radio(onlineSong.toMediaMetadata()))
                }
                return@launch
            }

            val localSongs = database.searchSongs(query).firstOrNull().orEmpty()
            if (localSongs.isNotEmpty()) {
                withContext(Dispatchers.Main) {
                    connection.playQueue(
                        pushkar.chorus.music.playback.queues.ListQueue(
                            title = query,
                            items = localSongs.map { it.toMediaItem() },
                            startIndex = 0,
                        ),
                    )
                }
            }
        }
    }

    private fun handleUpdateIntent(
        intent: Intent,
        navController: NavHostController,
    ) {
        if (intent.action == "pushkar.chorus.music.action.OPEN_UPDATE") {
            navController.navigate("update") {
                launchSingleTop = true
            }
        }
    }
}

@Composable
private fun FullscreenVideoHost(
    activePlayerConnection: PlayerConnection,
    isLandscape: Boolean,
    isPlayerExpanded: Boolean,
    onShareVideo: (String) -> Unit,
) {
    val fsShowFullscreen by MusicVideoEngine.isFullscreen.collectAsState()
    val fsHasVideo by MusicVideoEngine.hasVideo.collectAsState()
    val fsDataSaver by rememberPreference(DataSaverEnabledKey, false)
    if (!fsShowFullscreen && !(isLandscape && isPlayerExpanded && fsHasVideo && !fsDataSaver)) return

    val fsMeta by activePlayerConnection.mediaMetadata.collectAsState()
    val fsIsPlaying by activePlayerConnection.isPlaying.collectAsState()
    val fsPlaybackState by activePlayerConnection.playbackState.collectAsState()
    val fsCanPrev by activePlayerConnection.canSkipPrevious.collectAsState()
    val fsCanNext by activePlayerConnection.canSkipNext.collectAsState()
    val fsShuffle by activePlayerConnection.shuffleModeEnabled.collectAsState()
    val fsRepeat by activePlayerConnection.repeatMode.collectAsState()
    val fsCurrentSong by activePlayerConnection.currentSong.collectAsState(initial = null)
    val fsCurrentLyrics by activePlayerConnection.currentLyrics.collectAsState(initial = null)
    val fsSubtitleLines = remember(fsCurrentLyrics?.lyrics) {
        val raw = fsCurrentLyrics?.lyrics
        if (raw.isNullOrBlank() || raw == LyricsEntity.LYRICS_NOT_FOUND) {
            emptyList()
        } else {
            val entries = LyricsUtils.parseLyrics(raw)
            entries.mapIndexedNotNull { index, entry ->
                val text = entry.text.trim()
                if (text.isEmpty()) null
                else VideoSubtitleLine(
                    startMs = entry.time,
                    endMs = entries.getOrNull(index + 1)?.time,
                    text = text,
                )
            }
        }
    }
    val fsManualVideoIds by MusicVideoEngine.manualVideoIds.collectAsState()
    val fsManualAudioIds by MusicVideoEngine.manualAudioIds.collectAsState()
    val fsEnableMusicVideo by rememberPreference(EnableMusicVideoKey, true)
    val fsMediaId = fsMeta?.id
    val fsVideoEnabled = !fsDataSaver &&
        fsMediaId != null &&
        fsMediaId !in fsManualAudioIds &&
        (fsEnableMusicVideo || fsMediaId in fsManualVideoIds)
    var suppressLandscapeFullscreen by remember { mutableStateOf(false) }
    LaunchedEffect(isLandscape, fsMediaId, fsShowFullscreen) {
        if (!isLandscape || fsShowFullscreen) {
            suppressLandscapeFullscreen = false
        }
    }
    LaunchedEffect(fsMediaId) {
        suppressLandscapeFullscreen = false
    }
    val fsLandscapeVideo =
        isLandscape &&
            !suppressLandscapeFullscreen &&
            fsVideoEnabled &&
            fsHasVideo &&
            isPlayerExpanded
    val isFullscreenActive = (fsShowFullscreen || fsLandscapeVideo) && fsMeta != null && fsVideoEnabled

    var fsQualityOpen by remember { mutableStateOf(false) }
    var fsPositionMs by remember { mutableStateOf(0L) }
    var fsDurationMs by remember { mutableStateOf(0L) }

    LaunchedEffect(isFullscreenActive, fsIsPlaying, fsMediaId) {
        if (!isFullscreenActive) return@LaunchedEffect
        while (true) {
            fsPositionMs = activePlayerConnection.player.currentPosition.coerceAtLeast(0L)
            fsDurationMs = activePlayerConnection.player.duration.coerceAtLeast(0L)
            kotlinx.coroutines.delay(250L)
        }
    }

    if (isFullscreenActive) {
        val meta = fsMeta!!
        val onDismissFullscreen = {
            suppressLandscapeFullscreen = true
            if (fsShowFullscreen) {
                MusicVideoEngine.setFullscreen(false)
            }
        }
        FullscreenVideoPlayer(
            videoId = meta.id,
            title = meta.title,
            artist = meta.artists.joinToString { it.name },
            isPlaying = fsIsPlaying,
            isBuffering = fsPlaybackState == Player.STATE_BUFFERING,
            canSkipPrevious = fsCanPrev,
            canSkipNext = fsCanNext,
            positionMs = fsPositionMs,
            durationMs = fsDurationMs,
            onTogglePlayPause = { activePlayerConnection.player.togglePlayPause() },
            onPrevious = { activePlayerConnection.seekToPrevious() },
            onNext = { activePlayerConnection.seekToNext() },
            onSeek = {
                fsPositionMs = it
                activePlayerConnection.player.seekTo(it)
            },
            onExitFullscreen = onDismissFullscreen,
            onOpenQuality = { fsQualityOpen = true },
            manageOrientation = fsShowFullscreen,
            subtitleLines = fsSubtitleLines,
            isLiked = fsCurrentSong?.song?.liked == true,
            onToggleLike = { activePlayerConnection.toggleLike() },
            onShare = { onShareVideo(meta.id) },
            isShuffled = fsShuffle,
            onToggleShuffle = {
                activePlayerConnection.player.shuffleModeEnabled = !fsShuffle
            },
            repeatMode = when (fsRepeat) {
                Player.REPEAT_MODE_ONE -> 1
                Player.REPEAT_MODE_ALL -> 2
                else -> 0
            },
            onCycleRepeat = {
                val nextMode = when (fsRepeat) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                activePlayerConnection.player.repeatMode = nextMode
            },
            onSwitchToAudio = {
                MusicVideoEngine.disallowVideo(meta.id)
                MusicVideoEngine.setFullscreen(false)
            },
            modifier = Modifier.fillMaxSize(),
        )
    }

    if (fsQualityOpen) {
        VideoQualitySheet(
            onDismiss = { fsQualityOpen = false }
        )
    }
}

val LocalDatabase = staticCompositionLocalOf<MusicDatabase> { error("No database provided") }
val LocalRingtoneViewModel = compositionLocalOf<RingtoneViewModel> { error("No RingtoneViewModel provided") }

val LocalPlayerConnection = compositionLocalOf<PlayerConnection?> { error("No PlayerConnection provided") }

val LocalDownloadUtil = staticCompositionLocalOf<DownloadUtil> { error("No DownloadUtil provided") }
val LocalSyncUtils = staticCompositionLocalOf<SyncUtils> { error("No SyncUtils provided") }

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TopMaterial3ExpressiveRefreshIndicator(
    state: androidx.compose.material3.pulltorefresh.PullToRefreshState,
    isRefreshing: Boolean,
    containerColor: androidx.compose.ui.graphics.Color,
    color: androidx.compose.ui.graphics.Color,
) {
    androidx.compose.material3.pulltorefresh.PullToRefreshDefaults.LoadingIndicator(
        state = state,
        isRefreshing = isRefreshing,
        containerColor = containerColor,
        color = color,
    )
}

@androidx.compose.runtime.Stable
class TopRefreshOverlayState {
    var pullRefreshState by mutableStateOf<androidx.compose.material3.pulltorefresh.PullToRefreshState?>(null)
    var isRefreshing by mutableStateOf(false)
}

val LocalTopRefreshOverlay = staticCompositionLocalOf<TopRefreshOverlayState?> { null }

@Composable
fun BindTopRefreshOverlay(
    pullRefreshState: androidx.compose.material3.pulltorefresh.PullToRefreshState,
    isRefreshing: Boolean,
) {
    val overlay = LocalTopRefreshOverlay.current ?: return
    DisposableEffect(overlay, pullRefreshState) {
        overlay.pullRefreshState = pullRefreshState
        onDispose {
            if (overlay.pullRefreshState == pullRefreshState) {
                overlay.pullRefreshState = null
                overlay.isRefreshing = false
            }
        }
    }
    SideEffect {
        if (overlay.pullRefreshState == pullRefreshState) {
            overlay.isRefreshing = isRefreshing
        }
    }
}
