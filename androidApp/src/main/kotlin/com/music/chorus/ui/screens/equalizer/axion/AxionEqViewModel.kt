package pushkar.chorus.music.ui.screens.equalizer.axion

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pushkar.chorus.music.eq.EqPresets
import pushkar.chorus.music.eq.EqualizerService
import pushkar.chorus.music.eq.data.EQProfileRepository
import pushkar.chorus.music.eq.data.FilterType
import pushkar.chorus.music.eq.data.ParametricEQBand
import pushkar.chorus.music.eq.data.SavedEQProfile
import javax.inject.Inject
import kotlin.math.abs

/**
 * Unified 10-band Equalizer ViewModel using real decibels (-12..+12 dB),
 * Auto-Preamp headroom protection, and shared presets from `:shared/commonMain`.
 */
@HiltViewModel
class AxionEqViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val equalizerService: EqualizerService,
    private val eqProfileRepository: EQProfileRepository,
) : ViewModel() {

    private val prefs = context.getSharedPreferences("chorus_eq_prefs", Context.MODE_PRIVATE)

    private val _enabled = MutableStateFlow(prefs.getBoolean("enabled", false))
    val enabled = _enabled.asStateFlow()

    private val _autoPreamp = MutableStateFlow(prefs.getBoolean("auto_preamp", true))
    val autoPreamp = _autoPreamp.asStateFlow()

    private val _preampDb = MutableStateFlow(prefs.getFloat("preamp_db", 0f).coerceIn(-18f, 12f))
    val preampDb = _preampDb.asStateFlow()

    private val bandFrequencies = EqPresets.FREQUENCIES_HZ.map { it.toDouble() }.toDoubleArray()

    // Migrate legacy ±600f scaled prefs seamlessly to real dB (-12..+12)
    private fun readSavedBandDb(index: Int): Float {
        val v = prefs.getFloat("band_db_$index", Float.NaN)
        if (!v.isNaN()) return v.coerceIn(-12f, 12f)
        val legacy = prefs.getFloat("band_$index", 0f)
        val converted = if (abs(legacy) > 12f) legacy / 50f else legacy
        return converted.coerceIn(-12f, 12f)
    }

    private val _bandGainsDb = MutableStateFlow(FloatArray(10) { readSavedBandDb(it) })
    val bandGainsDb = _bandGainsDb.asStateFlow()

    private val _effectivePreampDb = MutableStateFlow(computeEffectivePreamp())
    val effectivePreampDb = _effectivePreampDb.asStateFlow()

    private val _selectedPresetId = MutableStateFlow(prefs.getString("preset_id", "flat") ?: "flat")
    val selectedPresetId = _selectedPresetId.asStateFlow()

    private val _isDirty = MutableStateFlow(false)
    val isDirty = _isDirty.asStateFlow()

    val customProfiles = eqProfileRepository.profiles.map { profiles ->
        profiles.filter { it.isCustom && it.id != "chorus_tuning" }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    init {
        if (_enabled.value) {
            applyToService()
        }
    }

    private fun computeEffectivePreamp(): Double = EqPresets.effectivePreampDb(
        bandsDb = _bandGainsDb.value.map { it.toDouble() },
        userPreampDb = _preampDb.value.toDouble(),
        autoPreamp = _autoPreamp.value,
    )

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        prefs.edit().putBoolean("enabled", enabled).apply()
        if (enabled) {
            applyToService()
        } else {
            viewModelScope.launch { eqProfileRepository.setActiveProfile(null) }
            equalizerService.disable()
        }
    }

    fun setAutoPreamp(enabled: Boolean) {
        _autoPreamp.value = enabled
        prefs.edit().putBoolean("auto_preamp", enabled).apply()
        _effectivePreampDb.value = computeEffectivePreamp()
        if (_enabled.value) applyToService()
    }

    fun setPreampDb(db: Float) {
        val clamped = db.coerceIn(-18f, 12f)
        _preampDb.value = clamped
        prefs.edit().putFloat("preamp_db", clamped).apply()
        _effectivePreampDb.value = computeEffectivePreamp()
        if (_enabled.value) applyToService()
    }

    fun setBandGainDb(index: Int, gainDb: Float) {
        val clamped = gainDb.coerceIn(-12f, 12f)
        val next = _bandGainsDb.value.copyOf()
        next[index] = clamped
        _bandGainsDb.value = next
        _selectedPresetId.value = "custom"
        _isDirty.value = true
        prefs.edit().putFloat("band_db_$index", clamped).putString("preset_id", "custom").apply()
        _effectivePreampDb.value = computeEffectivePreamp()
        if (_enabled.value) applyToService()
    }

    fun applyPreset(presetId: String, gainsDb: List<Double>) {
        val next = FloatArray(10) { i -> gainsDb.getOrElse(i) { 0.0 }.toFloat().coerceIn(-12f, 12f) }
        _bandGainsDb.value = next
        _selectedPresetId.value = presetId
        _isDirty.value = false
        val editor = prefs.edit().putString("preset_id", presetId)
        next.forEachIndexed { idx, v -> editor.putFloat("band_db_$idx", v) }
        editor.apply()
        _effectivePreampDb.value = computeEffectivePreamp()
        if (_enabled.value) applyToService()
    }

    fun reset() {
        applyPreset("flat", List(10) { 0.0 })
        setPreampDb(0f)
    }

    fun saveCustomProfile(name: String) {
        viewModelScope.launch {
            val bands = _bandGainsDb.value.mapIndexed { index, db ->
                ParametricEQBand(
                    frequency = bandFrequencies[index],
                    gain = db.toDouble(),
                    q = 1.41,
                    filterType = FilterType.PK,
                    enabled = true,
                )
            }
            val id = "custom_${System.currentTimeMillis()}"
            val profile = SavedEQProfile(
                id = id,
                name = name,
                deviceModel = "Equalizer",
                bands = bands,
                preamp = computeEffectivePreamp(),
                isCustom = true,
                isActive = true,
            )
            eqProfileRepository.saveProfile(profile)
            eqProfileRepository.setActiveProfile(profile.id)
            _isDirty.value = false
        }
    }

    fun deleteProfiles(ids: List<String>) {
        viewModelScope.launch {
            ids.forEach { eqProfileRepository.deleteProfile(it) }
        }
    }

    private fun applyToService() {
        val effPreamp = computeEffectivePreamp()
        _effectivePreampDb.value = effPreamp
        val bands = _bandGainsDb.value.mapIndexed { index, db ->
            ParametricEQBand(
                frequency = bandFrequencies[index],
                gain = db.toDouble(),
                q = 1.41,
                filterType = FilterType.PK,
                enabled = true,
            )
        }
        val profile = SavedEQProfile(
            id = "chorus_tuning",
            name = "Chorus Tuning",
            deviceModel = "Equalizer",
            bands = bands,
            preamp = effPreamp,
            isCustom = false,
            isActive = true,
        )
        // Apply directly to live audio processor first (zero DB latency, zero stutter!)
        equalizerService.applyProfile(profile)
        viewModelScope.launch {
            eqProfileRepository.saveProfile(profile)
        }
    }
}
