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
    private val onNotificationBuilt: (Notification) -> Unit = {},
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
        val isGuest = com.music.chorus.sync.ChorusSyncManager.lt.state.value.role ==
            pushkar.chorus.music.sync.LtRole.GUEST
        val effectiveLayout = if (isGuest) {
            ImmutableList.copyOf(
                customLayout.filter {
                    it.sessionCommand == pushkar.chorus.music.constants.MediaSessionConstants.CommandToggleLike
                },
            )
        } else {
            customLayout
        }
        val mediaNotification = defaultProvider.createNotification(
            mediaSession,
            effectiveLayout,
            actionFactory,
            onNotificationChangedCallback
        )

        val player = mediaSession.player
        val shouldBeOngoing = player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED

        val notification = mediaNotification.notification
        if (isGuest) {
            notification.actions = notification.actions?.filter { action ->
                action.title?.toString()?.let { t ->
                    t.equals(context.getString(R.string.action_like), ignoreCase = true) ||
                        t.equals(context.getString(R.string.action_remove_like), ignoreCase = true)
                } == true
            }?.toTypedArray()
        }
        if (shouldBeOngoing) {
            notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT
        } else {
            notification.flags = notification.flags and Notification.FLAG_ONGOING_EVENT.inv()
        }

        // Keep the media notification visible in the shade/lockscreen even when
        // the custom Lockscreen Player is enabled so playback controls stay accessible.
        notification.visibility = Notification.VISIBILITY_PUBLIC
        onNotificationBuilt(notification)

        return MediaNotification(mediaNotification.notificationId, notification)
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        defaultProvider.handleCustomCommand(session, action, extras)

    override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo =
        defaultProvider.getNotificationChannelInfo()
}
