package pushkar.chorus.music.eq

import android.content.Context
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import pushkar.chorus.music.eq.audio.Spatial360AudioProcessor
import pushkar.chorus.music.eq.audio.Spatial360Telemetry
import pushkar.chorus.music.eq.audio.SpatialReverbAudioProcessor
import pushkar.chorus.music.eq.audio.StereoWidenerAudioProcessor

import java.util.concurrent.CopyOnWriteArrayList

@UnstableApi
object AudioLabController {
    private const val PREFS_NAME = "chorus_audio_lab_prefs"
    private const val KEY_SETTINGS = "current_settings_json"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    private val json = Json { ignoreUnknownKeys = true }

    private data class ProcessorSet(
        val reverb: SpatialReverbAudioProcessor,
        val widener: StereoWidenerAudioProcessor,
        val spatial360: Spatial360AudioProcessor?,
    )

    private val processorSets = CopyOnWriteArrayList<ProcessorSet>()

    private val _settings = MutableStateFlow(AudioEffectSettings())
    val settings: StateFlow<AudioEffectSettings> = _settings.asStateFlow()

    @Volatile
    private var roomOverride: AudioEffectSettings? = null

    fun setRoomOverride(overrideSettings: AudioEffectSettings?) {
        roomOverride = overrideSettings?.let { isolateSpatialModes(previous = AudioEffectSettings(), next = it) }
        pushToProcessors(roomOverride ?: _settings.value)
    }

    fun clearRoomOverride() {
        if (roomOverride != null) {
            roomOverride = null
            pushToProcessors(_settings.value)
        }
    }

    fun encodeSettingsJson(s: AudioEffectSettings = _settings.value): String =
        json.encodeToString(s)

    fun decodeSettingsJson(raw: String): AudioEffectSettings? =
        runCatching { json.decodeFromString<AudioEffectSettings>(raw) }.getOrNull()

    private val _customPresets = MutableStateFlow<List<SavedEffectPreset>>(emptyList())
    val customPresets: StateFlow<List<SavedEffectPreset>> = _customPresets.asStateFlow()

    fun attachProcessors(
        reverb: SpatialReverbAudioProcessor,
        widener: StereoWidenerAudioProcessor,
        spatial360: Spatial360AudioProcessor? = null,
    ) {
        val exists = processorSets.any {
            it.reverb === reverb && it.widener === widener && it.spatial360 === spatial360
        }
        if (!exists) {
            processorSets.add(ProcessorSet(reverb, widener, spatial360))
        }
        pushToProcessors(_settings.value)
    }

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_SETTINGS, null)?.let { raw ->
            runCatching { json.decodeFromString<AudioEffectSettings>(raw) }
                .getOrNull()
                ?.let { _settings.value = isolateSpatialModes(previous = AudioEffectSettings(), next = it) }
        }
        prefs.getString(KEY_CUSTOM_PRESETS, null)?.let { raw ->
            runCatching { json.decodeFromString<List<SavedEffectPreset>>(raw) }
                .getOrNull()
                ?.let { _customPresets.value = it }
        }
        pushToProcessors(_settings.value)
    }

    fun update(context: Context, next: AudioEffectSettings) {
        val isolated = isolateSpatialModes(previous = _settings.value, next = next)
        _settings.value = isolated
        pushToProcessors(roomOverride ?: isolated)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(isolated)).apply()
    }

    fun saveCustomPreset(context: Context, name: String) {
        val trimmed = name.trim().take(80)
        if (trimmed.isEmpty()) return
        val next = _customPresets.value
            .filterNot { it.name.equals(trimmed, ignoreCase = true) } +
            SavedEffectPreset(trimmed, _settings.value)
        _customPresets.value = next
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_PRESETS, json.encodeToString(next)).apply()
    }

    fun deleteCustomPreset(context: Context, name: String) {
        val next = _customPresets.value.filterNot { it.name.equals(name, ignoreCase = true) }
        _customPresets.value = next
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_CUSTOM_PRESETS, json.encodeToString(next)).apply()
    }

    fun reset(context: Context) = update(context, AudioEffectSettings())

    fun getSpatial360Telemetry(): Spatial360Telemetry {
        val active = processorSets.asReversed().firstOrNull { it.spatial360?.getTelemetry()?.active == true }
            ?: processorSets.lastOrNull()
        return active?.spatial360?.getTelemetry() ?: Spatial360Telemetry()
    }

    /**
     * Enforces strict mutual exclusion between Stereo Widener, 8D Orbit, and Spatial 360
     * so only one spatial mode ever processes the audio stream at a time.
     */
    private fun isolateSpatialModes(
        previous: AudioEffectSettings,
        next: AudioEffectSettings,
    ): AudioEffectSettings = when {
        next.spatial360.enabled && !previous.spatial360.enabled ->
            next.copy(stereoWidener = false, spatial8dEnabled = false)
        next.spatial8dEnabled && !previous.spatial8dEnabled ->
            next.copy(stereoWidener = false, spatial360 = next.spatial360.copy(enabled = false))
        next.stereoWidener && !previous.stereoWidener ->
            next.copy(spatial8dEnabled = false, spatial360 = next.spatial360.copy(enabled = false))
        // Fallback for loaded/imported presets with multiple flags enabled (priority: 360 > 8D > Widener).
        next.spatial360.enabled ->
            next.copy(stereoWidener = false, spatial8dEnabled = false)
        next.spatial8dEnabled ->
            next.copy(stereoWidener = false)
        else -> next
    }

    private fun pushToProcessors(s: AudioEffectSettings) {
        val use360 = s.spatial360.enabled
        val use8d = !use360 && s.spatial8dEnabled
        val useWidener = !use360 && !use8d && s.stereoWidener
        for (set in processorSets) {
            set.reverb.updateSettings(s.reverb)
            set.widener.widenerEnabled = useWidener
            set.widener.widenAmount = s.stereoWidth.coerceIn(1f, 1.8f)
            set.widener.spatial8dEnabled = use8d
            set.widener.spatial8dSpeedHz = s.spatial8dSpeed
            set.widener.spatial8dDepth = s.spatial8dDepth
            set.spatial360?.updateSettings(if (use360) s.spatial360 else s.spatial360.copy(enabled = false))
        }
    }
}
