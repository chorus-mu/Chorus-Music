@file:Suppress("IGNORED_RETURN_VALUE", "RETURN_VALUE_NOT_USED", "UNUSED_RESULT")

package pushkar.chorus.music.ui.components

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import pushkar.chorus.music.MainActivity
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.JammingNotificationMode

/**
 * Shared in-app unread indicator & background-only notification dispatcher for Jamming chat.
 *
 * Rules:
 * - Inside JammingScreen: clear unread count, no dot, no notification.
 * - Inside Chorus (other screens): increment unread count ONLY (red dot on existing top-bar Jam icon).
 * - App minimized / background: fire system notification respecting [JammingNotificationMode]
 *   (ALL / MENTIONS / OFF).
 */
object JammingUnreadState {
    private val _unreadCount = MutableStateFlow(0)
    val unreadCount: StateFlow<Int> = _unreadCount.asStateFlow()

    private val _isInJammingScreen = MutableStateFlow(false)
    val isInJammingScreen: StateFlow<Boolean> = _isInJammingScreen.asStateFlow()

    @Volatile
    var isAppForeground: Boolean = true

    @Volatile
    var bubblePrimaryColor: Int = android.graphics.Color.parseColor("#7C4DFF")

    @Volatile
    var bubbleSecondaryColor: Int = android.graphics.Color.parseColor("#00BCD4")

    @Volatile
    var bubbleSurfaceColor: Int = android.graphics.Color.parseColor("#1C1F2E")

    fun setInJammingScreen(inRoom: Boolean) {
        _isInJammingScreen.value = inRoom
        if (inRoom) _unreadCount.value = 0
    }

    fun recordIncomingMessage() {
        if (!_isInJammingScreen.value) {
            _unreadCount.value = (_unreadCount.value + 1).coerceAtMost(99)
        }
    }

    fun clear() {
        _unreadCount.value = 0
    }
}

object JammingNotificationHelper {
    private const val CHANNEL_ID = "jamming_chat_channel"
    private const val CHANNEL_NAME = "Jamming Chat"
    private const val NOTIFICATION_ID = 4109

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = "Jamming room chat notifications when Chorus is in the background"
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    fun isMentionMatch(text: String, myUsername: String?): Boolean {
        if (Regex("(^|\\s)@(all|everyone)(\\b|$)", RegexOption.IGNORE_CASE).containsMatchIn(text)) {
            return true
        }
        val handle = myUsername?.trim()?.removePrefix("@")?.takeIf { it.isNotEmpty() } ?: return false
        val regex = Regex("(^|\\s)@${Regex.escape(handle)}(\\b|$)", RegexOption.IGNORE_CASE)
        return regex.containsMatchIn(text)
    }

    fun shouldAlert(
        messageText: String,
        myUsername: String?,
        mode: JammingNotificationMode,
    ): Boolean = when (mode) {
        JammingNotificationMode.OFF -> false
        JammingNotificationMode.ALL -> true
        JammingNotificationMode.MENTIONS -> isMentionMatch(messageText, myUsername)
    }

    fun maybeNotifyBackground(
        context: Context,
        roomName: String,
        senderName: String,
        messageText: String,
        myUsername: String?,
        mode: JammingNotificationMode,
        isAppForeground: Boolean,
    ) {
        if (isAppForeground) return
        if (!shouldAlert(messageText, myUsername, mode)) return

        ensureChannel(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_jamming", true)
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val title = if (mode == JammingNotificationMode.MENTIONS) {
            "$senderName mentioned you in $roomName"
        } else {
            "$senderName · $roomName"
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_nobg)
            .setContentTitle(title)
            .setContentText(messageText)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
    }
}
