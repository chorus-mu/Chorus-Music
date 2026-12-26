package pushkar.chorus.music.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import pushkar.chorus.music.playback.MusicService

class TurntableWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {

        if (MusicService.isRunning) {
            val intent = Intent(context, MusicService::class.java).apply {
                action = ACTION_UPDATE_TURNTABLE_WIDGET
            }
            MusicWidgetReceiver.startMusicServiceSafely(context, intent, allowForeground = false)
        }

    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            ACTION_TURNTABLE_PLAY_PAUSE, ACTION_TURNTABLE_LIKE, ACTION_TURNTABLE_NEXT, ACTION_TURNTABLE_PREVIOUS -> {

                val serviceIntent = Intent(context, MusicService::class.java).apply {
                    action = when (intent.action) {
                        ACTION_TURNTABLE_PLAY_PAUSE -> MusicWidgetReceiver.ACTION_PLAY_PAUSE
                        ACTION_TURNTABLE_LIKE -> MusicWidgetReceiver.ACTION_LIKE
                        ACTION_TURNTABLE_NEXT -> MusicWidgetReceiver.ACTION_NEXT
                        ACTION_TURNTABLE_PREVIOUS -> MusicWidgetReceiver.ACTION_PREVIOUS
                        else -> intent.action
                    }
                    putExtras(intent)
                }
                MusicWidgetReceiver.startMusicServiceSafely(context, serviceIntent, allowForeground = true)
            }
        }
    }

    companion object {
        const val ACTION_TURNTABLE_PLAY_PAUSE = "pushkar.chorus.music.widget.TURNTABLE_PLAY_PAUSE"
        const val ACTION_TURNTABLE_LIKE = "pushkar.chorus.music.widget.TURNTABLE_LIKE"
        const val ACTION_TURNTABLE_NEXT = "pushkar.chorus.music.widget.TURNTABLE_NEXT"
        const val ACTION_TURNTABLE_PREVIOUS = "pushkar.chorus.music.widget.TURNTABLE_PREVIOUS"
        const val ACTION_UPDATE_TURNTABLE_WIDGET = "pushkar.chorus.music.widget.UPDATE_TURNTABLE_WIDGET"
    }
}
