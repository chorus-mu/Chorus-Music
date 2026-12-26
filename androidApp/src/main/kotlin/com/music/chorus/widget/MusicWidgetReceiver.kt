package pushkar.chorus.music.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import pushkar.chorus.music.playback.MusicService
import timber.log.Timber

class MusicWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        if (MusicService.isRunning) {
            val intent = Intent(context, MusicService::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            startMusicServiceSafely(context, intent, allowForeground = false)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)

        if (MusicService.isRunning) {
            val intent = Intent(context, MusicService::class.java).apply {
                action = ACTION_UPDATE_WIDGET
            }
            startMusicServiceSafely(context, intent, allowForeground = false)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            ACTION_PLAY_PAUSE, ACTION_LIKE, ACTION_NEXT, ACTION_PREVIOUS -> {
                val serviceIntent = Intent(context, MusicService::class.java).apply {
                    action = intent.action
                    putExtras(intent)
                }
                startMusicServiceSafely(context, serviceIntent, allowForeground = true)
            }
        }
    }

    companion object {
        const val ACTION_PLAY_PAUSE = "pushkar.chorus.music.widget.PLAY_PAUSE"
        const val ACTION_LIKE = "pushkar.chorus.music.widget.LIKE"
        const val ACTION_NEXT = "pushkar.chorus.music.widget.NEXT"
        const val ACTION_PREVIOUS = "pushkar.chorus.music.widget.PREVIOUS"
        const val ACTION_UPDATE_WIDGET = "pushkar.chorus.music.widget.UPDATE_WIDGET"

        fun startMusicServiceSafely(
            context: Context,
            intent: Intent,
            allowForeground: Boolean,
        ): Boolean {
            return try {
                if (allowForeground && !MusicService.isRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    ContextCompat.startForegroundService(context, intent)
                } else {
                    context.startService(intent)
                }
                true
            } catch (e: Exception) {
                val isFgsDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    e is android.app.ForegroundServiceStartNotAllowedException
                if (isFgsDenied || e is IllegalStateException || e is SecurityException) {
                    Timber.tag("WidgetReceiver").w(e, "Suppressed MusicService start error for action=${intent.action}")
                } else {
                    Timber.tag("WidgetReceiver").e(e, "Failed to start MusicService for action=${intent.action}")
                }
                false
            }
        }
    }
}
