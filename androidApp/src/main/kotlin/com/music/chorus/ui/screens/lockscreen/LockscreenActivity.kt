package pushkar.chorus.music.ui.screens.lockscreen

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.ServiceConnection
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.addCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import pushkar.chorus.music.ui.theme.AlbumThemeRepository
import pushkar.chorus.music.ui.theme.CoverPalette
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.constants.DynamicThemeKey
import pushkar.chorus.music.constants.LockscreenPlayerEnabledKey
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.constants.NothingThemeKey
import pushkar.chorus.music.constants.PureBlackKey
import pushkar.chorus.music.constants.SelectedThemeColorKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.playback.LockscreenPlayerManager
import pushkar.chorus.music.playback.MusicService
import pushkar.chorus.music.playback.PlayerConnection
import pushkar.chorus.music.ui.screens.settings.DarkMode
import pushkar.chorus.music.ui.theme.DefaultThemeColor
import pushkar.chorus.music.ui.theme.chorusmusicTheme
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import timber.log.Timber
import javax.inject.Inject

@AndroidEntryPoint
class LockscreenActivity : ComponentActivity() {

    @Inject
    lateinit var database: MusicDatabase

    private var playerConnection by mutableStateOf<PlayerConnection?>(null)
    private var isExiting by mutableStateOf(false)
    private var isDismissing = false
    private var isBound = false
    private val keyguardManager by lazy {
        getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }

    private val userPresentReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_USER_PRESENT) {
                Timber.tag(TAG).d("ACTION_USER_PRESENT received, dismissing LockscreenActivity")
                dismissImmediately()
            }
        }
    }

    private val dismissReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_DISMISS) {
                Timber.tag(TAG).d("ACTION_DISMISS received, dismissing LockscreenActivity")
                dismissImmediately()
            }
        }
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service is MusicService.MusicBinder) {
                try {
                    playerConnection = PlayerConnection(this@LockscreenActivity, service, database, lifecycleScope)
                    Timber.tag(TAG).d("PlayerConnection created in LockscreenActivity")
                } catch (e: Exception) {
                    Timber.tag(TAG).e(e, "Failed to create PlayerConnection in LockscreenActivity")
                }
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            playerConnection = null
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, android.R.anim.fade_in, android.R.anim.fade_out)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }

        if (finishImmediatelyIfUnlocked()) {
            return
        }

        // Guarantee FLAG_KEEP_SCREEN_ON is cleared initially so locking with AOD off turns screen off.
        applyAodWindowState(false)

        // Show over keyguard (do NOT force screen on automatically so sleep and lock work properly)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        hideLockscreenStatusBar()

        // Bind to MusicService
        val intent = Intent(this, MusicService::class.java)
        bindService(intent, serviceConnection, Context.BIND_AUTO_CREATE)
        isBound = true

        // Register user present & dismiss receivers
        val filter = IntentFilter(Intent.ACTION_USER_PRESENT)
        val dismissFilter = IntentFilter(ACTION_DISMISS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(userPresentReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            registerReceiver(dismissReceiver, dismissFilter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(userPresentReceiver, filter)
            registerReceiver(dismissReceiver, dismissFilter)
        }

        // Dismiss launch notification immediately so status bar remains clean
        val _ = runCatching {
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
        }

        // Monitor if lockscreen player is disabled while activity is open
        lifecycleScope.launch {
            dataStore.data
                .map { it[LockscreenPlayerEnabledKey] ?: false }
                .distinctUntilChanged()
                .collect { enabled ->
                    if (!enabled) {
                        Timber.tag(TAG).d("Lockscreen player disabled in settings, finishing")
                        finish()
                    }
                }
        }

        // Monitor player state & keyguard unlock state: dismiss immediately on unlock or idle
        lifecycleScope.launch {
            while (isActive) {
                if (finishImmediatelyIfUnlocked()) {
                    break
                }
                val pc = playerConnection
                if (pc != null) {
                    val metadata = pc.mediaMetadata.value
                    val isIdle = pc.player.playbackState == androidx.media3.common.Player.STATE_IDLE
                    val hasMedia = pc.player.currentMediaItem != null || pc.player.mediaItemCount > 0
                    if ((metadata == null && !hasMedia) || (isIdle && !hasMedia)) {
                        Timber.tag(TAG).d("No song playing/loaded in player, auto-finishing LockscreenActivity")
                        dismissImmediately()
                        break
                    }
                }
                delay(250)
            }
        }

        onBackPressedDispatcher.addCallback(this) {
            unlockAndDismiss()
        }

        setContent {
            val enableDynamicTheme by rememberPreference(DynamicThemeKey, defaultValue = true)
            val darkTheme by rememberEnumPreference(DarkModeKey, defaultValue = DarkMode.AUTO)
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = remember(darkTheme, systemDark) {
                if (darkTheme == DarkMode.AUTO) systemDark else darkTheme == DarkMode.ON
            }
            val pureBlackEnabled by rememberPreference(PureBlackKey, defaultValue = true)
            val monochromeMode by rememberPreference(MonochromeModeKey, defaultValue = false)
            val nothingTheme by rememberPreference(NothingThemeKey, defaultValue = false)
            val pureBlack = remember(useDarkTheme, pureBlackEnabled, monochromeMode, nothingTheme) {
                useDarkTheme && (pureBlackEnabled || monochromeMode || nothingTheme)
            }
            val (selectedThemeColorInt) = rememberPreference(
                SelectedThemeColorKey,
                defaultValue = DefaultThemeColor.toArgb()
            )
            val selectedThemeColor = Color(selectedThemeColorInt)

            var coverPalette by remember {
                mutableStateOf<CoverPalette?>(null)
            }

            val currentConnection = playerConnection
            LaunchedEffect(currentConnection, enableDynamicTheme) {
                if (!enableDynamicTheme || currentConnection == null) {
                    coverPalette = null
                    return@LaunchedEffect
                }
                currentConnection.mediaMetadata.collectLatest { song ->
                    val url = song?.thumbnailUrl
                    coverPalette = if (url != null) {
                        AlbumThemeRepository.getCached(url)
                            ?: AlbumThemeRepository.getPalette(this@LockscreenActivity, url)
                    } else {
                        null
                    }
                }
            }

            LaunchedEffect(useDarkTheme) {
                WindowCompat.getInsetsController(window, window.decorView.rootView).apply {
                    isAppearanceLightStatusBars = false
                    isAppearanceLightNavigationBars = false
                }
                hideLockscreenStatusBar()
            }

            chorusmusicTheme(
                darkTheme = useDarkTheme,
                pureBlack = pureBlack,
                isMonochrome = monochromeMode,
                isNothingTheme = nothingTheme,
                themeColor = selectedThemeColor,
                coverPalette = if (enableDynamicTheme && !monochromeMode && !nothingTheme) coverPalette else null,
            ) {
                if (currentConnection != null) {
                    CompositionLocalProvider(
                        LocalPlayerConnection provides currentConnection,
                        LocalDatabase provides database,
                    ) {
                        LockscreenPlayer(
                            onUnlock = ::unlockAndDismiss,
                            isExiting = isExiting,
                            onAodStateChanged = ::applyAodWindowState,
                        )
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black)
                    )
                }
            }
        }
    }

    private fun applyAodWindowState(isAodActive: Boolean) {
        val params = window.attributes
        if (isAodActive) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            params.screenBrightness = 0.08f
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        }
        window.attributes = params
    }

    private fun unlockAndDismiss() {
        applyAodWindowState(false)
        val km = keyguardManager
        val isLocked = km?.isKeyguardLocked == true
        val isSecure = km?.isKeyguardSecure == true
        Timber.tag(TAG).d("unlockAndDismiss invoked: isLocked=$isLocked, isSecure=$isSecure")

        if (!isLocked) {
            dismissWithFade()
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val requestedAt = android.os.SystemClock.elapsedRealtime()
            km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() {
                    Timber.tag(TAG).d("requestDismissKeyguard: onDismissSucceeded")
                    dismissWithFade()
                }

                override fun onDismissError() {
                    Timber.tag(TAG).d("requestDismissKeyguard: onDismissError - stepping down to system lock screen")
                    stepDownToSystemLockscreen()
                }

                override fun onDismissCancelled() {
                    val elapsed = android.os.SystemClock.elapsedRealtime() - requestedAt
                    Timber.tag(TAG).d("requestDismissKeyguard: onDismissCancelled after ${elapsed}ms")
                    // Some Android 14/15 OEM skins (e.g. Nothing OS) immediately reject/cancel
                    // requestDismissKeyguard on showWhenLocked singleInstance activities with no prompt.
                    // In that case, step down cleanly to the real system lock screen so the user isn't stuck.
                    if (elapsed < 350L) {
                        stepDownToSystemLockscreen()
                    }
                }
            })
        } else {
            stepDownToSystemLockscreen()
        }
    }

    private fun stepDownToSystemLockscreen() {
        if (isDismissing || isFinishing || isDestroyed) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(false)
        } else {
            @Suppress("DEPRECATION")
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        dismissWithFade()
    }

    private fun finishImmediatelyIfUnlocked(): Boolean {
        if (keyguardManager?.isKeyguardLocked == false) {
            Timber.tag(TAG).d("Keyguard is already unlocked, dismissing LockscreenActivity")
            dismissWithFade()
            return true
        }
        return false
    }

    private fun dismissWithFade() {
        if (isDismissing || isFinishing || isDestroyed) return
        isDismissing = true
        isExiting = true
        applyAodWindowState(false)
        getSystemService(NotificationManager::class.java)
            ?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
        lifecycleScope.launch {
            delay(200L)
            if (!isFinishing && !isDestroyed) {
                finish()
            }
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                @Suppress("DEPRECATION")
                overridePendingTransition(0, android.R.anim.fade_out)
            }
        }
    }

    private fun dismissImmediately() {
        if (isDismissing || isFinishing || isDestroyed) return
        isDismissing = true
        applyAodWindowState(false)
        getSystemService(NotificationManager::class.java)
            ?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
        if (!isFinishing && !isDestroyed) {
            finish()
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, android.R.anim.fade_out)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        finishImmediatelyIfUnlocked()
    }

    override fun onStart() {
        super.onStart()
        finishImmediatelyIfUnlocked()
    }

    private fun hideLockscreenStatusBar() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.statusBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            if (!finishImmediatelyIfUnlocked()) {
                hideLockscreenStatusBar()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (finishImmediatelyIfUnlocked()) {
            return
        }
        hideLockscreenStatusBar()
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
    }

    override fun finish() {
        super.finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, android.R.anim.fade_out)
        }
    }

    override fun onDestroy() {
        applyAodWindowState(false)
        try {
            WindowCompat.getInsetsController(window, window.decorView)
                .show(WindowInsetsCompat.Type.statusBars())
        } catch (_: Exception) {}
        val nm = getSystemService(NotificationManager::class.java)
        nm?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
        try {
            unregisterReceiver(userPresentReceiver)
        } catch (_: Exception) {}
        try {
            unregisterReceiver(dismissReceiver)
        } catch (_: Exception) {}

        if (isBound) {
            try {
                unbindService(serviceConnection)
            } catch (_: Exception) {}
            isBound = false
        }
        playerConnection = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LockscreenActivity"
        const val ACTION_DISMISS = "pushkar.chorus.music.ACTION_DISMISS_LOCKSCREEN"
    }
}
