package pushkar.chorus.music.ui.screens.equalizer.axion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.EqBandMode
import pushkar.chorus.music.constants.EqSource
import pushkar.chorus.music.eq.EqPreset
import pushkar.chorus.music.eq.EqPresets
import pushkar.chorus.music.eq.EqualizerService
import pushkar.chorus.music.eq.data.EQProfileRepository
import pushkar.chorus.music.eq.data.SavedEQProfile
import javax.inject.Inject

/**
 * Unified 3-Band / 5-Band Equalizer ViewModel backed by [EqualizerService] and DataStore.
 * Supports mutually exclusive App EQ (with peak-aware anti-clipping) and System EQ routing.
 */
@HiltViewModel
class AxionEqViewModel @Inject constructor(
    private val equalizerService: EqualizerService,
    private val eqProfileRepository: EQProfileRepository,
) : ViewModel() {

    val enabled = equalizerService.enabled
    val eqSource = equalizerService.eqSource
    val bandMode = equalizerService.bandMode
    val autoPreamp = equalizerService.autoPreamp
    val preampDb = equalizerService.preampDb
    val effectivePreampDb = equalizerService.effectivePreampDb
    val bandGainsDb = equalizerService.activeBandGainsDb
    val selectedPresetId = equalizerService.selectedPresetId
    val systemEqStatus = equalizerService.systemEqStatus
    val systemEqPanelRequests = equalizerService.systemEqPanelRequests

    private val _isDirty = MutableStateFlow(false)
    val isDirty = _isDirty.asStateFlow()

    val customProfiles = eqProfileRepository.profiles.map { profiles ->
        profiles.filter { it.isCustom && it.id != "chorus_tuning" }
    }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun setEnabled(enabled: Boolean) {
        equalizerService.setEnabled(enabled)
    }

    fun setEqSource(source: EqSource) {
        equalizerService.setEqSource(source)
    }

    fun setBandMode(mode: EqBandMode) {
        equalizerService.setBandMode(mode)
    }

    fun setAutoPreamp(enabled: Boolean) {
        equalizerService.setAutoPreamp(enabled)
    }

    fun setPreampDb(db: Float) {
        equalizerService.setPreampDb(db)
    }

    fun setBandGainDb(index: Int, gainDb: Float) {
        equalizerService.setBandGainDb(index, gainDb)
        _isDirty.value = true
    }

    fun applyPreset(preset: EqPreset) {
        equalizerService.applyPreset(preset)
        _isDirty.value = false
    }

    fun applyCustomProfile(profile: SavedEQProfile) {
        equalizerService.applySavedCustomProfile(profile)
        _isDirty.value = false
    }

    fun reset() {
        equalizerService.reset()
        _isDirty.value = false
    }

    fun saveCustomProfile(name: String) {
        viewModelScope.launch {
            val id = "custom_${System.currentTimeMillis()}"
            val profile = equalizerService.buildCurrentSavedProfile(
                id = id,
                name = name,
                isCustom = true,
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
}
