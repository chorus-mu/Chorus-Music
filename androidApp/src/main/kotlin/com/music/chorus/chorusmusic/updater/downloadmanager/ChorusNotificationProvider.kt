package pushkar.chorus.music.chorusmusic.updater.downloadmanager

import android.app.Notification
import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import com.google.common.collect.ImmutableList
import pushkar.chorus.music.R

@OptIn(UnstableApi::class)
class ChorusNotificationProvider(
    private val context: Context,
    notificationIdProvider: DefaultMediaNotificationProvider.NotificationIdProvider,
    private val channelId: String,
    channelNameResourceId: Int,
    private val isLockscreenPlayerEnabled: () -> Boolean = { true },
) : MediaNotification.Provider {

    private val defaultProvider = DefaultMediaNotificationProvider(
        context,
        notificationIdProvider,
        channelId,
        channelNameResourceId
    )

    fun setSmallIcon(iconResId: Int): ChorusNotificationProvider {
        defaultProvider.setSmallIcon(iconResId)
        return this
    }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        val mediaNotification = defaultProvider.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            onNotificationChangedCallback
        )

        val player = mediaSession.player
        val shouldBeOngoing = player.playWhenReady &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED

        val notification = mediaNotification.notification
        if (shouldBeOngoing) {
            notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT
        } else {
            notification.flags = notification.flags and Notification.FLAG_ONGOING_EVENT.inv()
        }

        // Lockscreen player visibility:
        // When custom lockscreen player is enabled, set to VISIBILITY_SECRET so Android SystemUI
        // does NOT display a duplicate system media player notification on the lock screen ("double player").
        // When disabled, set to VISIBILITY_PUBLIC so the native system lock screen media card displays normally.
        val lockscreenEnabled = isLockscreenPlayerEnabled()
        val hasOverlay = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.M) {
            android.provider.Settings.canDrawOverlays(context)
        } else true
        val hasFullScreenIntent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            context.getSystemService(android.app.NotificationManager::class.java)?.canUseFullScreenIntent() == true
        } else true
        notification.visibility = if (lockscreenEnabled && (hasOverlay || hasFullScreenIntent)) {
            Notification.VISIBILITY_SECRET
        } else {
            Notification.VISIBILITY_PUBLIC
        }

        return MediaNotification(mediaNotification.notificationId, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        defaultProvider.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        defaultProvider.getNotificationChannelInfo()
}
