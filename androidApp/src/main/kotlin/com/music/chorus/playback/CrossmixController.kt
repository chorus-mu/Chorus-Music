package pushkar.chorus.music.playback

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixLengthKey
import pushkar.chorus.music.constants.DjMixStuntsKey
import pushkar.chorus.music.constants.DjMixStyleKey

/**
 * Hooks [CrossmixPlanner] directly into ExoPlayer's live volume-ramp & transition timing.
 * Always multiplies against the user's base [playerVolume] so user volume is never overwritten.
 */
class CrossmixController(
    private val player: Player,
    private val dataStore: DataStore<Preferences>,
    private val playerVolume: StateFlow<Float>,
    private val isMuted: StateFlow<Boolean>,
    private val scope: CoroutineScope,
) {
    private var settings = CrossmixSettings()
    private var monitorJob: Job? = null
    private var incomingRampJob: Job? = null
    private var isRampingOut = false

    fun start() {
        if (monitorJob != null) return
        scope.launch {
            dataStore.data.map { prefs ->
                CrossmixSettings(
                    enabled = prefs[DjMixEnabledKey] ?: false,
                    length = runCatching {
                        CrossmixLength.valueOf(prefs[DjMixLengthKey] ?: CrossmixLength.MEDIUM.name)
                    }.getOrDefault(CrossmixLength.MEDIUM),
                    style = runCatching {
                        CrossmixStyle.valueOf(prefs[DjMixStyleKey] ?: CrossmixStyle.AUTO.name)
                    }.getOrDefault(CrossmixStyle.AUTO),
                    stunts = prefs[DjMixStuntsKey] ?: true,
                )
            }.distinctUntilChanged().collect { next ->
                val wasEnabled = settings.enabled
                settings = next
                if (wasEnabled && !next.enabled) {
                    resetVolume()
                }
            }
        }

        monitorJob = scope.launch {
            while (isActive) {
                if (!settings.enabled || !player.isPlaying || isMuted.value) {
                    if (isRampingOut) resetVolume()
                    delay(450L)
                    continue
                }

                val duration = player.duration
                val position = player.currentPosition
                val hasNext = player.hasNextMediaItem()
                if (duration <= 10_000L || !hasNext) {
                    if (isRampingOut) resetVolume()
                    delay(450L)
                    continue
                }

                val baseMs = CrossmixPlanner.effectiveDurationMs(settings.length.defaultSeconds, settings.length)
                val windowMs = CrossmixPlanner.computeTransitionWindowMs(duration, baseMs)
                val remainingMs = duration - position
                val halfWindow = (windowMs / 2L).coerceAtLeast(800L)

                if (remainingMs in 1L..halfWindow) {
                    isRampingOut = true
                    val style = CrossmixPlanner.resolveStyle(settings)
                    val progress = (1f - (remainingMs.toFloat() / halfWindow.toFloat())).coerceIn(0f, 1f) * 0.5f
                    val env = CrossmixPlanner.normalizeOverlapGains(CrossmixPlanner.sampleEnvelope(style, progress))
                    val target = (playerVolume.value * env.outgoingGain).coerceIn(0f, 1f)
                    player.volume = target
                    delay(80L)
                } else {
                    if (isRampingOut) resetVolume()
                    val sleepMs = ((remainingMs - halfWindow).coerceIn(100L, 600L))
                    delay(sleepMs)
                }
            }
        }
    }

    /** Trigger smooth incoming volume ramp when moving to the next track automatically. */
    fun onTrackTransition(isAuto: Boolean) {
        incomingRampJob?.cancel()
        isRampingOut = false
        if (!settings.enabled || !isAuto || isMuted.value) {
            restoreBaseVolume()
            return
        }
        val baseMs = CrossmixPlanner.effectiveDurationMs(settings.length.defaultSeconds, settings.length)
        val halfWindow = (baseMs / 2L).coerceIn(800L, 4_500L)
        val style = CrossmixPlanner.resolveStyle(settings)
        val steps = 16
        val stepDelay = (halfWindow / steps).coerceAtLeast(40L)

        incomingRampJob = scope.launch {
            for (i in 1..steps) {
                if (!settings.enabled || isMuted.value || !player.isPlaying) break
                val progress = 0.5f + (i.toFloat() / steps.toFloat()) * 0.5f
                val env = CrossmixPlanner.normalizeOverlapGains(CrossmixPlanner.sampleEnvelope(style, progress))
                player.volume = (playerVolume.value * env.incomingGain).coerceIn(0f, 1f)
                delay(stepDelay)
            }
            restoreBaseVolume()
        }
    }

    fun release() {
        monitorJob?.cancel()
        monitorJob = null
        incomingRampJob?.cancel()
        incomingRampJob = null
        isRampingOut = false
    }

    private fun resetVolume() {
        isRampingOut = false
        incomingRampJob?.cancel()
        restoreBaseVolume()
    }

    private fun restoreBaseVolume() {
        player.volume = if (isMuted.value) 0f else playerVolume.value
    }
}
