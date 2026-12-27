package pushkar.chorus.music.ui.utils

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Adaptive GPU/CPU quality tier that keeps 100% full effects and frame rate
 * on cool/capable devices and steps down gracefully only when a device is
 * low-RAM or actively thermal-throttling.
 */
enum class RenderQualityTier {
    /** Full resolution meshes, full blur radius, full FPS. */
    FULL,

    /** Slightly reduced offscreen blur cost; all features remain active. */
    BALANCED,

    /** Temporarily softens heavy continuous effects until the device cools down. */
    THERMAL_SAFE,
}

object RenderQualityController {

    private val _tier = MutableStateFlow(RenderQualityTier.FULL)
    val tier: StateFlow<RenderQualityTier> = _tier.asStateFlow()

    @Volatile
    private var installed = false

    @Volatile
    private var isLowRam = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val appContext = context.applicationContext
        val am = appContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        isLowRam = am?.isLowRamDevice == true
        if (isLowRam) {
            _tier.value = RenderQualityTier.BALANCED
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = appContext.getSystemService(PowerManager::class.java) ?: return
            updateFromThermalStatus(pm.currentThermalStatus)
            try {
                pm.addThermalStatusListener(appContext.mainExecutor) { status ->
                    updateFromThermalStatus(status)
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun updateFromThermalStatus(status: Int) {
        _tier.value = when {
            status >= PowerManager.THERMAL_STATUS_SEVERE -> RenderQualityTier.THERMAL_SAFE
            status >= PowerManager.THERMAL_STATUS_MODERATE || isLowRam -> RenderQualityTier.BALANCED
            else -> RenderQualityTier.FULL
        }
    }
}
