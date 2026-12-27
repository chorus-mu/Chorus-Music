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

/**
 * Shared process-scoped bridge connecting Android's `AudioLabScreen` to the live
 * ExoPlayer `SpatialReverbAudioProcessor` & `StereoWidenerAudioProcessor` inside `MusicService`.
 * Also persists Desktop-compatible custom effect presets (`Original`, `Slowed`, `Nightcore`, etc.).
 */
@UnstableApi
object AudioLabController {
    private const val PREFS_NAME = "chorus_audio_lab_prefs"
    private const val KEY_SETTINGS = "current_settings_json"
    private const val KEY_CUSTOM_PRESETS = "custom_presets_json"

    private val json = Json { ignoreUnknownKeys = true }

    private var reverbProcessor: SpatialReverbAudioProcessor? = null
    private var widenerProcessor: StereoWidenerAudioProcessor? = null
    private var spatial360Processor: Spatial360AudioProcessor? = null

    private val _settings = MutableStateFlow(AudioEffectSettings())
    val settings: StateFlow<AudioEffectSettings> = _settings.asStateFlow()

    private val _customPresets = MutableStateFlow<List<SavedEffectPreset>>(emptyList())
    val customPresets: StateFlow<List<SavedEffectPreset>> = _customPresets.asStateFlow()

    fun attachProcessors(
        reverb: SpatialReverbAudioProcessor,
        widener: StereoWidenerAudioProcessor,
        spatial360: Spatial360AudioProcessor? = null,
    ) {
        reverbProcessor = reverb
        widenerProcessor = widener
        spatial360Processor = spatial360
        pushToProcessors(_settings.value)
    }

    fun load(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.getString(KEY_SETTINGS, null)?.let { raw ->
            runCatching { json.decodeFromString<AudioEffectSettings>(raw) }
                .getOrNull()
                ?.let { _settings.value = it }
        }
        prefs.getString(KEY_CUSTOM_PRESETS, null)?.let { raw ->
            runCatching { json.decodeFromString<List<SavedEffectPreset>>(raw) }
                .getOrNull()
                ?.let { _customPresets.value = it }
        }
        pushToProcessors(_settings.value)
    }

    fun update(context: Context, next: AudioEffectSettings) {
        _settings.value = next
        pushToProcessors(next)
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(next)).apply()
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

    fun getSpatial360Telemetry(): Spatial360Telemetry =
        spatial360Processor?.getTelemetry() ?: Spatial360Telemetry()

    private fun pushToProcessors(s: AudioEffectSettings) {
        reverbProcessor?.updateSettings(s.reverb)
        widenerProcessor?.let { w ->
            w.widenerEnabled = s.stereoWidener
            w.spatial8dEnabled = s.spatial8dEnabled
            w.spatial8dSpeedHz = s.spatial8dSpeed
            w.spatial8dDepth = s.spatial8dDepth
        }
        spatial360Processor?.updateSettings(s.spatial360)
    }
}
