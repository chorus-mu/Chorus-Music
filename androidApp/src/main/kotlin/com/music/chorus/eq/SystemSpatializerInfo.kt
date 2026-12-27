package pushkar.chorus.music.eq

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.Spatializer
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat

/**
 * Snapshot of Android's official OS-level [Spatializer] state (API 32+).
 * Safely degrades to unsupported on older Android versions.
 */
data class SystemSpatializerState(
    val apiSupported: Boolean = false,
    val immersiveLevelLabel: String = "Unsupported",
    val isHardwareSupported: Boolean = false,
    val isAvailable: Boolean = false,
    val isEnabled: Boolean = false,
    val isHeadTrackerAvailable: Boolean = false,
    val canSpatializeMultichannel: Boolean = false,
)

fun readSystemSpatializerState(context: Context): SystemSpatializerState {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
        return SystemSpatializerState(apiSupported = false, immersiveLevelLabel = "Android 12L+ required")
    }
    return runCatching {
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return SystemSpatializerState(apiSupported = false)
        val spatializer = audioManager.spatializer
        val level = spatializer.immersiveAudioLevel
        val levelLabel = when (level) {
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_MULTICHANNEL -> "Multichannel"
            Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE -> "None"
            else -> "Transaural"
        }
        val hardwareSupported = level != Spatializer.SPATIALIZER_IMMERSIVE_LEVEL_NONE

        val canMulti = if (hardwareSupported) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
            val fmt = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1)
                .build()
            spatializer.canBeSpatialized(attrs, fmt)
        } else {
            false
        }

        val headTrackerAvailable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            spatializer.isHeadTrackerAvailable
        } else {
            false
        }

        SystemSpatializerState(
            apiSupported = true,
            immersiveLevelLabel = levelLabel,
            isHardwareSupported = hardwareSupported,
            isAvailable = spatializer.isAvailable,
            isEnabled = spatializer.isEnabled,
            isHeadTrackerAvailable = headTrackerAvailable,
            canSpatializeMultichannel = canMulti,
        )
    }.getOrElse {
        SystemSpatializerState(apiSupported = false, immersiveLevelLabel = "Unavailable")
    }
}

/**
 * Live-updating Compose state observer for Android's [Spatializer] API.
 * Updates automatically when earbuds connect/disconnect or OS Spatial Audio toggles.
 */
@Composable
fun rememberSystemSpatializerState(context: Context): SystemSpatializerState {
    var state by remember(context) { mutableStateOf(readSystemSpatializerState(context)) }

    DisposableEffect(context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S_V2) {
            return@DisposableEffect onDispose {}
        }

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return@DisposableEffect onDispose {}
        val spatializer = runCatching { audioManager.spatializer }.getOrNull()
            ?: return@DisposableEffect onDispose {}
        val executor = ContextCompat.getMainExecutor(context)

        val stateListener = object : Spatializer.OnSpatializerStateChangedListener {
            override fun onSpatializerEnabledChanged(spat: Spatializer, enabled: Boolean) {
                state = readSystemSpatializerState(context)
            }

            override fun onSpatializerAvailableChanged(spat: Spatializer, available: Boolean) {
                state = readSystemSpatializerState(context)
            }
        }

        val headTrackerListener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Spatializer.OnHeadTrackerAvailableListener { _, _ ->
                state = readSystemSpatializerState(context)
            }
        } else {
            null
        }

        try {
            spatializer.addOnSpatializerStateChangedListener(executor, stateListener)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && headTrackerListener != null) {
                spatializer.addOnHeadTrackerAvailableListener(executor, headTrackerListener)
            }
        } catch (_: Throwable) {
        }

        onDispose {
            try {
                spatializer.removeOnSpatializerStateChangedListener(stateListener)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && headTrackerListener != null) {
                    spatializer.removeOnHeadTrackerAvailableListener(headTrackerListener)
                }
            } catch (_: Throwable) {
            }
        }
    }

    return state
}
