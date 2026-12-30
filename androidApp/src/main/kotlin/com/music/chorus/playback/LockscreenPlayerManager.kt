package pushkar.chorus.music.playback

import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.LockscreenPlayerEnabledKey
import pushkar.chorus.music.constants.LockscreenPlayerStyle
import pushkar.chorus.music.constants.LockscreenPlayerStyleKey
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenActivity
import pushkar.chorus.music.utils.dataStore
import timber.log.Timber

class LockscreenPlayerManager(
    private val service: MusicService,
    private val scope: CoroutineScope,
) {
    private var isReceiverRegistered = false
    private var preferenceJob: Job? = null
    private var lastLaunchAtMs = 0L
    var isEnabled: Boolean = false
        private set
    var preferredStyle: LockscreenPlayerStyle = LockscreenPlayerStyle.ONE_UI
        private set

    private val keyguardManager by lazy {
        service.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
    }

    private val powerManager by lazy {
        service.getSystemService(Context.POWER_SERVICE) as? PowerManager
    }

    private val notificationManager by lazy {
        service.getSystemService(NotificationManager::class.java)
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Timber.tag(TAG).d("ACTION_SCREEN_OFF received - pre-launching lockscreen player")
                    tryLaunchLockscreenPlayer(fromScreenOff = true)
                }
                Intent.ACTION_SCREEN_ON -> {
                    Timber.tag(TAG).d("ACTION_SCREEN_ON received")
                    if (keyguardManager?.isKeyguardLocked == true) {
                        tryLaunchLockscreenPlayer()
                    } else {
                        dismissLockscreenPlayer()
                    }
                }
                Intent.ACTION_USER_PRESENT -> {
                    Timber.tag(TAG).d("ACTION_USER_PRESENT received - dismissing lockscreen activity")
                    dismissLockscreenPlayer()
                }
            }
        }
    }

    fun start() {
        purgeLegacyNotificationChannel()
        preferenceJob?.cancel()
        preferenceJob = scope.launch(Dispatchers.Main) {
            service.dataStore.data
                .distinctUntilChanged()
                .collect { prefs ->
                    val newEnabled = prefs[LockscreenPlayerEnabledKey] ?: false
                    val newStyleStr = prefs[LockscreenPlayerStyleKey] ?: LockscreenPlayerStyle.ONE_UI.name
                    val newStyle = try {
                        LockscreenPlayerStyle.valueOf(newStyleStr).normalizedTemplate()
                    } catch (e: Exception) {
                        LockscreenPlayerStyle.ONE_UI
                    }

                    val changed = (newEnabled != isEnabled || newStyle != preferredStyle)
                    isEnabled = newEnabled
                    preferredStyle = newStyle

                    if (isEnabled) {
                        registerReceiver()
                    } else {
                        unregisterReceiver()
                        dismissLockscreenPlayer()
                    }

                    if (changed) {
                        Timber.tag(TAG).d("Lockscreen player pref updated: enabled=$isEnabled, style=$preferredStyle")
                        service.updateLockscreenMediaPresentation()
                    }
                }
        }
    }

    fun onPlaybackStateChanged(isPlaying: Boolean) {
        if (!isEnabled) return

        val player = try {
            service.player
        } catch (_: Exception) {
            return
        }

        val hasTrack = player.currentMediaItem != null || player.mediaItemCount > 0

        if (isPlaying && hasTrack) {
            if (keyguardManager?.isKeyguardLocked == true) {
                tryLaunchLockscreenPlayer()
            }
        } else if (!hasTrack || player.playbackState == androidx.media3.common.Player.STATE_IDLE) {
            // Dismiss immediately when songs are removed from the player or playback is idle
            dismissLockscreenPlayer()
        }

        service.updateLockscreenMediaPresentation()
    }

    private fun purgeLegacyNotificationChannel() {
        // Strip the old "Lock Screen Music Player" notification & channel so it never
        // pops up as a duplicate "what I'm playing" notification on play/resume.
        try {
            notificationManager?.cancel(LOCKSCREEN_NOTIFICATION_ID)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                notificationManager?.deleteNotificationChannel(LOCKSCREEN_CHANNEL_ID)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).d("Failed to purge legacy lockscreen notification channel: ${e.message}")
        }
    }

    private fun registerReceiver() {
        if (isReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                service.registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                service.registerReceiver(screenReceiver, filter)
            }
            isReceiverRegistered = true
            Timber.tag(TAG).d("Screen receiver registered for Lockscreen player")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to register screen receiver")
        }
    }

    private fun unregisterReceiver() {
        if (!isReceiverRegistered) return
        try {
            service.unregisterReceiver(screenReceiver)
            isReceiverRegistered = false
            Timber.tag(TAG).d("Screen receiver unregistered for Lockscreen player")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to unregister screen receiver")
        }
    }

    fun tryLaunchLockscreenPlayer(fromScreenOff: Boolean = false) {
        if (!isEnabled) return
        if (!MusicService.isRunning) return
        // For Jamming guests (background room listeners), use the normal OS lockscreen player instead of the custom one.
        // Hosts play from their own mini/full player, so they keep the custom lockscreen player & AOD if enabled.
        if (com.music.chorus.sync.ChorusSyncManager.lt.state.value.role == pushkar.chorus.music.sync.LtRole.GUEST) {
            dismissLockscreenPlayer()
            return
        }
        if (!fromScreenOff && keyguardManager?.isKeyguardLocked != true) return

        val now = android.os.SystemClock.elapsedRealtime()
        if (!fromScreenOff && now - lastLaunchAtMs < 400L) return

        val player = try {
            service.player
        } catch (_: Exception) {
            return
        }

        val hasTrack = player.currentMediaItem != null || player.mediaItemCount > 0
        if (!hasTrack) return
        val activeState = player.playbackState == androidx.media3.common.Player.STATE_READY ||
            player.playbackState == androidx.media3.common.Player.STATE_BUFFERING
        if (!player.isPlaying && !activeState) return

        lastLaunchAtMs = now

        try {
            val intent = Intent(service, LockscreenActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
                )
            }

            val pendingIntent = PendingIntent.getActivity(
                service,
                LOCKSCREEN_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val hasOverlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                Settings.canDrawOverlays(service)
            } else true

            // 1. Direct startActivity (unrestricted on API <= 28 or when Overlay permission is granted)
            var directStarted = false
            if (hasOverlay || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                try {
                    service.startActivity(intent)
                    directStarted = true
                    Timber.tag(TAG).d("Started LockscreenActivity directly (hasOverlay=$hasOverlay)")
                } catch (e: Exception) {
                    Timber.tag(TAG).d("Direct startActivity failed: ${e.message}")
                }
            }

            if (!directStarted) {
                // Never post a notification showing what's playing on play/resume.
                // Only attempt a silent best-effort PendingIntent launch when the screen is interactive.
                if (fromScreenOff || powerManager?.isInteractive != true) {
                    Timber.tag(TAG).d("Skipping fallback launch while screen is off")
                    return
                }
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        val options = android.app.ActivityOptions.makeBasic().apply {
                            @Suppress("DEPRECATION")
                            setPendingIntentBackgroundActivityStartMode(
                                android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                            )
                        }
                        pendingIntent.send(service, 0, null, null, null, null, options.toBundle())
                    } else {
                        pendingIntent.send()
                    }
                } catch (e: Exception) {
                    Timber.tag(TAG).d("Fallback PendingIntent.send failed: ${e.message}")
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to start LockscreenActivity")
        }
    }

    fun dismissLockscreenPlayer() {
        try {
            service.sendBroadcast(
                Intent(LockscreenActivity.ACTION_DISMISS).setPackage(service.packageName)
            )
            notificationManager?.cancel(LOCKSCREEN_NOTIFICATION_ID)
            val intent = Intent(service, LockscreenActivity::class.java).apply {
                action = Intent.ACTION_MAIN
            }
            PendingIntent.getActivity(
                service,
                LOCKSCREEN_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )?.cancel()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error dismissing lockscreen player")
        }
    }

    fun stop() {
        preferenceJob?.cancel()
        preferenceJob = null
        unregisterReceiver()
        dismissLockscreenPlayer()
    }

    companion object {
        private const val TAG = "LockscreenPlayerMgr"
        const val LOCKSCREEN_NOTIFICATION_ID = 8881
        private const val LOCKSCREEN_CHANNEL_ID = "chorus_lockscreen_player_channel"
    }
}

/**
 * Safely launches the system overlay permission settings screen across all Android OEM skins
 * (One UI, MIUI/HyperOS, ColorOS, OriginOS, Pixel, Nothing OS), falling back cleanly to generic
 * overlay settings or app details settings if package URI is unsupported.
 */
fun launchOverlayPermissionSetting(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    )
    try {
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val genericIntent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            context.startActivity(genericIntent)
        } catch (_: Exception) {
            try {
                val appDetailsIntent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
                context.startActivity(appDetailsIntent)
            } catch (_: Exception) {}
        }
    }
}
