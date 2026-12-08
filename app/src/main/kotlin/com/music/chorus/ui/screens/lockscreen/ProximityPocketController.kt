package pushkar.chorus.music.ui.screens.lockscreen

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay

private const val POCKET_ENTER_DEBOUNCE_MS = 500L
private const val POCKET_EXIT_DEBOUNCE_MS = 250L

/**
 * Evaluates whether a proximity reading indicates the sensor is covered / in pocket.
 * Handles both binary sensors (e.g. 0f near / maximumRange far) and continuous sensors.
 */
internal fun isProximityCovered(distance: Float, maximumRange: Float): Boolean {
    if (maximumRange <= 0f || distance < 0f) return false
    val nearThreshold = if (maximumRange > 5f) 5f else maximumRange
    return distance < nearThreshold
}

/**
 * Observes [Sensor.TYPE_PROXIMITY] strictly while [enabled] is true AND the host
 * [Lifecycle] is resumed, automatically unregistering on pause/stop/dispose.
 * Applies a 500ms enter debounce to ignore brief hand waves and a 250ms exit debounce.
 * Safely no-ops (returns false) on devices without a proximity sensor.
 */
@Composable
fun rememberProximityPocketState(
    enabled: Boolean,
    enterDebounceMs: Long = POCKET_ENTER_DEBOUNCE_MS,
    exitDebounceMs: Long = POCKET_EXIT_DEBOUNCE_MS,
): State<Boolean> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE,
                Lifecycle.Event.ON_STOP,
                Lifecycle.Event.ON_DESTROY -> isResumed = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var rawNear by remember { mutableStateOf(false) }
    val pocketActiveState = remember { mutableStateOf(false) }
    val shouldListen = enabled && isResumed

    DisposableEffect(context, shouldListen) {
        if (!shouldListen) {
            rawNear = false
            pocketActiveState.value = false
            return@DisposableEffect onDispose {}
        }

        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val proximitySensor = sensorManager?.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (sensorManager == null || proximitySensor == null) {
            rawNear = false
            pocketActiveState.value = false
            return@DisposableEffect onDispose {}
        }

        val maxRange = proximitySensor.maximumRange
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val distance = event?.values?.firstOrNull() ?: return
                rawNear = isProximityCovered(distance, maxRange)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        val registered = try {
            sensorManager.registerListener(listener, proximitySensor, SensorManager.SENSOR_DELAY_NORMAL)
        } catch (_: Exception) {
            false
        }

        onDispose {
            if (registered) {
                try {
                    sensorManager.unregisterListener(listener)
                } catch (_: Exception) {
                }
            }
            rawNear = false
            pocketActiveState.value = false
        }
    }

    LaunchedEffect(shouldListen, rawNear, enterDebounceMs, exitDebounceMs) {
        if (!shouldListen) {
            pocketActiveState.value = false
            return@LaunchedEffect
        }
        if (rawNear && !pocketActiveState.value) {
            delay(enterDebounceMs)
            pocketActiveState.value = true
        } else if (!rawNear && pocketActiveState.value) {
            delay(exitDebounceMs)
            pocketActiveState.value = false
        }
    }

    return pocketActiveState
}
