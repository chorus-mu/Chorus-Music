package pushkar.chorus.music.playback

import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver

/**
 * Prevents Android 12+ ForegroundServiceStartNotAllowedException / ANRs when a headset or
 * Bluetooth device dispatches ACTION_MEDIA_BUTTON while MusicService is not actively running.
 */
@OptIn(UnstableApi::class)
class ChorusMediaButtonReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        return MusicService.canHandleMediaButton() && super.shouldStartForegroundService(context, intent)
    }
}
