package pushkar.chorus.music.eq

import android.annotation.SuppressLint
import android.content.Context
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.os.Build
import androidx.annotation.OptIn
import androidx.datastore.preferences.core.edit
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.EqAutoPreampKey
import pushkar.chorus.music.constants.EqBandMode
import pushkar.chorus.music.constants.EqBandModeKey
import pushkar.chorus.music.constants.EqEnabledKey
import pushkar.chorus.music.constants.EqFiveBandGainsKey
import pushkar.chorus.music.constants.EqPreampDbKey
import pushkar.chorus.music.constants.EqPresetIdKey
import pushkar.chorus.music.constants.EqSource
import pushkar.chorus.music.constants.EqSourceKey
import pushkar.chorus.music.constants.EqThreeBandGainsKey
import pushkar.chorus.music.eq.audio.CustomEqualizerAudioProcessor
import pushkar.chorus.music.eq.data.FilterType
import pushkar.chorus.music.eq.data.ParametricEQ
import pushkar.chorus.music.eq.data.ParametricEQBand
import pushkar.chorus.music.eq.data.SavedEQProfile
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.utils.dataStore
import timber.log.Timber
import java.util.concurrent.CopyOnWriteArrayList
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

data class SystemEqStatus(
    val audioSessionId: Int = C.AUDIO_SESSION_ID_UNSET,
    val hookAttached: Boolean = false,
    val hardwareBandCount: Int = 0,
    val needsPanelFallback: Boolean = false,
    val statusMessage: String? = null,
)

@Singleton
class EqualizerService @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @SuppressLint("UnsafeOptInUsageError")
    private val audioProcessors = CopyOnWriteArrayList<CustomEqualizerAudioProcessor>()

    private val routingLock = Any()
    private var activeAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var systemEqualizer: Equalizer? = null
    private var systemEqualizerSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var dynamicsProcessing: DynamicsProcessing? = null
    private var customImportedProfile: SavedEQProfile? = null
    private var onSystemEffectSessionWantedChanged: ((Boolean) -> Unit)? = null

    private val _enabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = _enabled.asStateFlow()

    private val _eqSource = MutableStateFlow(EqSource.APP)
    val eqSource: StateFlow<EqSource> = _eqSource.asStateFlow()

    private val _bandMode = MutableStateFlow(EqBandMode.FIVE_BAND)
    val bandMode: StateFlow<EqBandMode> = _bandMode.asStateFlow()

    private val _autoPreamp = MutableStateFlow(true)
    val autoPreamp: StateFlow<Boolean> = _autoPreamp.asStateFlow()

    private val _preampDb = MutableStateFlow(0f)
    val preampDb: StateFlow<Float> = _preampDb.asStateFlow()

    private val _selectedPresetId = MutableStateFlow("flat")
    val selectedPresetId: StateFlow<String> = _selectedPresetId.asStateFlow()

    private val _threeBandGainsDb = MutableStateFlow(List(3) { 0f })
    val threeBandGainsDb: StateFlow<List<Float>> = _threeBandGainsDb.asStateFlow()

    private val _fiveBandGainsDb = MutableStateFlow(List(5) { 0f })
    val fiveBandGainsDb: StateFlow<List<Float>> = _fiveBandGainsDb.asStateFlow()

    private val _activeBandGainsDb = MutableStateFlow(List(5) { 0f })
    val activeBandGainsDb: StateFlow<List<Float>> = _activeBandGainsDb.asStateFlow()

    private val _effectivePreampDb = MutableStateFlow(0.0)
    val effectivePreampDb: StateFlow<Double> = _effectivePreampDb.asStateFlow()

    private val _systemEqStatus = MutableStateFlow(SystemEqStatus())
    val systemEqStatus: StateFlow<SystemEqStatus> = _systemEqStatus.asStateFlow()

    private val _systemEqPanelRequests = MutableSharedFlow<Int>(extraBufferCapacity = 1)
    val systemEqPanelRequests: SharedFlow<Int> = _systemEqPanelRequests.asSharedFlow()

    @Volatile
    private var loadedFromStore = false

    companion object {
        private const val TAG = "EqualizerService"
        private const val LEGACY_PREFS = "chorus_eq_prefs"
    }

    init {
        serviceScope.launch {
            loadPersistedState()
        }
    }

    private suspend fun loadPersistedState() {
        val prefs = context.dataStore.data.first()
        val hasDataStoreEq = prefs.contains(EqEnabledKey) ||
            prefs.contains(EqBandModeKey) ||
            prefs.contains(EqSourceKey)

        if (!hasDataStoreEq) {
            migrateLegacyPrefsIfPresent()
        } else {
            _enabled.value = prefs[EqEnabledKey] ?: false
            _eqSource.value = prefs[EqSourceKey].toEnum(EqSource.APP)
            _bandMode.value = prefs[EqBandModeKey].toEnum(EqBandMode.FIVE_BAND)
            _autoPreamp.value = prefs[EqAutoPreampKey] ?: true
            _preampDb.value = (prefs[EqPreampDbKey] ?: 0f).coerceIn(-18f, 12f)
            _selectedPresetId.value = prefs[EqPresetIdKey] ?: "flat"
            _threeBandGainsDb.value = decodeGains(prefs[EqThreeBandGainsKey], 3)
            _fiveBandGainsDb.value = decodeGains(prefs[EqFiveBandGainsKey], 5)
        }

        loadedFromStore = true
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
    }

    private suspend fun migrateLegacyPrefsIfPresent() {
        val legacy = context.getSharedPreferences(LEGACY_PREFS, Context.MODE_PRIVATE)
        if (legacy.all.isEmpty()) return

        val legacyEnabled = legacy.getBoolean("enabled", false)
        val legacyAutoPreamp = legacy.getBoolean("auto_preamp", true)
        val legacyPreamp = legacy.getFloat("preamp_db", 0f).coerceIn(-18f, 12f)
        val legacyPreset = legacy.getString("preset_id", "flat") ?: "flat"

        val legacyTenBands = (0 until 10).map { idx ->
            val v = legacy.getFloat("band_db_$idx", Float.NaN)
            val raw = if (!v.isNaN()) v else {
                val old = legacy.getFloat("band_$idx", 0f)
                if (abs(old) > 12f) old / 50f else old
            }
            raw.coerceIn(-12f, 12f).toDouble()
        }

        val presetMatch = EqPresets.ALL.firstOrNull { it.id == legacyPreset }
        val migratedThree = (presetMatch?.threeBandDb ?: EqPresets.mapGainsToBandCount(legacyTenBands, 3))
            .map { it.toFloat().coerceIn(-12f, 12f) }
        val migratedFive = (presetMatch?.fiveBandDb ?: EqPresets.mapGainsToBandCount(legacyTenBands, 5))
            .map { it.toFloat().coerceIn(-12f, 12f) }

        _enabled.value = legacyEnabled
        _autoPreamp.value = legacyAutoPreamp
        _preampDb.value = legacyPreamp
        _selectedPresetId.value = legacyPreset
        _bandMode.value = EqBandMode.FIVE_BAND
        _eqSource.value = EqSource.APP
        _threeBandGainsDb.value = migratedThree
        _fiveBandGainsDb.value = migratedFive

        persistAllToDataStore()
        legacy.edit().clear().apply()
        Timber.tag(TAG).i("Migrated legacy 10-band EQ prefs to DataStore 3/5-band format")
    }

    private suspend fun persistAllToDataStore() {
        context.dataStore.edit { prefs ->
            prefs[EqEnabledKey] = _enabled.value
            prefs[EqSourceKey] = _eqSource.value.name
            prefs[EqBandModeKey] = _bandMode.value.name
            prefs[EqAutoPreampKey] = _autoPreamp.value
            prefs[EqPreampDbKey] = _preampDb.value
            prefs[EqPresetIdKey] = _selectedPresetId.value
            prefs[EqThreeBandGainsKey] = encodeGains(_threeBandGainsDb.value)
            prefs[EqFiveBandGainsKey] = encodeGains(_fiveBandGainsDb.value)
        }
    }

    private fun decodeGains(raw: String?, expectedSize: Int): List<Float> {
        if (raw.isNullOrBlank()) return List(expectedSize) { 0f }
        val parsed = raw.split(",").mapNotNull { token ->
            token.trim().toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(-12f, 12f)
        }
        return List(expectedSize) { idx -> parsed.getOrElse(idx) { 0f } }
    }

    private fun encodeGains(gains: List<Float>): String =
        gains.joinToString(",") { String.format(java.util.Locale.US, "%.2f", it.coerceIn(-12f, 12f)) }

    private fun currentGainsFor(mode: EqBandMode = _bandMode.value): List<Float> = when (mode) {
        EqBandMode.THREE_BAND -> _threeBandGainsDb.value
        EqBandMode.FIVE_BAND -> _fiveBandGainsDb.value
    }

    private fun refreshDerivedState() {
        val gains = currentGainsFor()
        _activeBandGainsDb.value = gains
        _effectivePreampDb.value = EqPresets.effectivePreampDb(
            bandsDb = gains.map { it.toDouble() },
            userPreampDb = _preampDb.value.toDouble(),
            autoPreamp = _autoPreamp.value,
        )
    }

    fun setOnSystemEffectSessionWantedChanged(listener: ((Boolean) -> Unit)?) {
        synchronized(routingLock) {
            onSystemEffectSessionWantedChanged = listener
            listener?.invoke(shouldOpenSystemEffectSession())
        }
    }

    fun shouldOpenSystemEffectSession(): Boolean =
        _enabled.value && _eqSource.value == EqSource.SYSTEM

    @OptIn(UnstableApi::class)
    fun addAudioProcessor(processor: CustomEqualizerAudioProcessor) {
        audioProcessors.add(processor)
        Timber.tag(TAG).d("Audio processor added. Total: ${audioProcessors.size}")
        if (loadedFromStore) {
            applyRouting(triggerFallbackIfUnavailable = false)
        } else {
            serviceScope.launch {
                loadPersistedState()
            }
        }
    }

    fun removeAudioProcessor(processor: CustomEqualizerAudioProcessor) {
        audioProcessors.remove(processor)
    }

    fun updateAudioSessionId(sessionId: Int) {
        synchronized(routingLock) {
            if (activeAudioSessionId == sessionId &&
                (sessionId <= 0 || systemEqualizerSessionId == sessionId || _eqSource.value != EqSource.SYSTEM)
            ) {
                return
            }
            if (systemEqualizerSessionId != sessionId) {
                releaseSystemEffectsLocked()
            }
            activeAudioSessionId = sessionId
        }
        applyRouting(triggerFallbackIfUnavailable = false)
    }

    fun setEnabled(enabled: Boolean) {
        _enabled.value = enabled
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = enabled && _eqSource.value == EqSource.SYSTEM)
        serviceScope.launch {
            context.dataStore.edit { it[EqEnabledKey] = enabled }
        }
    }

    fun setEqSource(source: EqSource) {
        val changed = _eqSource.value != source
        _eqSource.value = source
        if (source == EqSource.SYSTEM) {
            customImportedProfile = null
        }
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = changed && _enabled.value && source == EqSource.SYSTEM)
        serviceScope.launch {
            context.dataStore.edit { it[EqSourceKey] = source.name }
        }
    }

    fun setBandMode(mode: EqBandMode) {
        if (_bandMode.value == mode) return
        _bandMode.value = mode
        customImportedProfile = null
        // If a built-in preset is active, load that preset's tuning for the newly chosen band mode.
        val preset = EqPresets.ALL.firstOrNull { it.id == _selectedPresetId.value }
        if (preset != null) {
            val mapped = when (mode) {
                EqBandMode.THREE_BAND -> preset.threeBandDb.map { it.toFloat() }
                EqBandMode.FIVE_BAND -> preset.fiveBandDb.map { it.toFloat() }
            }
            when (mode) {
                EqBandMode.THREE_BAND -> _threeBandGainsDb.value = mapped
                EqBandMode.FIVE_BAND -> _fiveBandGainsDb.value = mapped
            }
        }
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            persistAllToDataStore()
        }
    }

    fun setAutoPreamp(autoPreamp: Boolean) {
        _autoPreamp.value = autoPreamp
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            context.dataStore.edit { it[EqAutoPreampKey] = autoPreamp }
        }
    }

    fun setPreampDb(preampDb: Float) {
        val clamped = preampDb.coerceIn(-18f, 12f)
        _preampDb.value = clamped
        customImportedProfile = null
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            context.dataStore.edit { it[EqPreampDbKey] = clamped }
        }
    }

    fun setBandGainDb(index: Int, gainDb: Float) {
        val mode = _bandMode.value
        val current = currentGainsFor(mode)
        if (index !in current.indices) return
        val clamped = gainDb.coerceIn(-12f, 12f)
        val updated = current.toMutableList().apply { this[index] = clamped }
        when (mode) {
            EqBandMode.THREE_BAND -> _threeBandGainsDb.value = updated
            EqBandMode.FIVE_BAND -> _fiveBandGainsDb.value = updated
        }
        _selectedPresetId.value = "custom"
        customImportedProfile = null
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            context.dataStore.edit { prefs ->
                prefs[EqPresetIdKey] = "custom"
                when (mode) {
                    EqBandMode.THREE_BAND -> prefs[EqThreeBandGainsKey] = encodeGains(updated)
                    EqBandMode.FIVE_BAND -> prefs[EqFiveBandGainsKey] = encodeGains(updated)
                }
            }
        }
    }

    fun applyPreset(preset: EqPreset) {
        val three = preset.threeBandDb.map { it.toFloat().coerceIn(-12f, 12f) }
        val five = preset.fiveBandDb.map { it.toFloat().coerceIn(-12f, 12f) }
        _threeBandGainsDb.value = three
        _fiveBandGainsDb.value = five
        _selectedPresetId.value = preset.id
        customImportedProfile = null
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            persistAllToDataStore()
        }
    }

    fun applySavedCustomProfile(profile: SavedEQProfile) {
        val three = EqPresets.mapGainsToBandCount(profile.bands.map { it.gain }, 3).map { it.toFloat() }
        val five = EqPresets.mapGainsToBandCount(profile.bands.map { it.gain }, 5).map { it.toFloat() }
        _threeBandGainsDb.value = three
        _fiveBandGainsDb.value = five
        _selectedPresetId.value = profile.id
        // If it has >5 bands (e.g., an imported AutoEQ .txt file), keep its exact parametric curve for App EQ,
        // while also populating 3/5 band sliders cleanly.
        customImportedProfile = if (profile.bands.size > 5) profile else null
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            persistAllToDataStore()
        }
    }

    fun reset() {
        _preampDb.value = 0f
        applyPreset(EqPresets.ALL.first())
    }

    fun buildCurrentSavedProfile(id: String = "chorus_tuning", name: String = "Chorus Tuning", isCustom: Boolean = false): SavedEQProfile {
        val mode = _bandMode.value
        val specs = EqPresets.specsForBandCount(mode.bandCount)
        val gains = currentGainsFor(mode)
        val bands = specs.mapIndexed { idx, spec ->
            ParametricEQBand(
                frequency = spec.frequencyHz.toDouble(),
                gain = gains.getOrElse(idx) { 0f }.toDouble(),
                q = spec.q,
                filterType = when (spec.filterKind) {
                    EqFilterKind.LOW_SHELF -> FilterType.LSC
                    EqFilterKind.PEAKING -> FilterType.PK
                    EqFilterKind.HIGH_SHELF -> FilterType.HSC
                },
                enabled = true,
            )
        }
        return SavedEQProfile(
            id = id,
            name = name,
            deviceModel = mode.displayName,
            bands = bands,
            preamp = _effectivePreampDb.value,
            isCustom = isCustom,
            isActive = true,
        )
    }

    @OptIn(UnstableApi::class)
    fun applyProfile(profile: SavedEQProfile): Result<Unit> {
        _enabled.value = true
        _eqSource.value = EqSource.APP
        applySavedCustomProfile(profile)
        serviceScope.launch {
            persistAllToDataStore()
        }
        return Result.success(Unit)
    }

    @OptIn(UnstableApi::class)
    fun disable() {
        setEnabled(false)
    }

    fun notifyExternalSystemEqActivated() {
        _enabled.value = true
        _eqSource.value = EqSource.SYSTEM
        customImportedProfile = null
        refreshDerivedState()
        applyRouting(triggerFallbackIfUnavailable = false)
        serviceScope.launch {
            persistAllToDataStore()
        }
    }

    @OptIn(UnstableApi::class)
    private fun applyRouting(triggerFallbackIfUnavailable: Boolean) {
        val fallbackSessionId: Int? = synchronized(routingLock) {
            if (!_enabled.value) {
                disableAppProcessorsLocked()
                releaseSystemEffectsLocked()
                onSystemEffectSessionWantedChanged?.invoke(false)
                _systemEqStatus.value = SystemEqStatus(
                    audioSessionId = activeAudioSessionId,
                    hookAttached = false,
                    hardwareBandCount = 0,
                    needsPanelFallback = false,
                    statusMessage = null,
                )
                return@synchronized null
            }

            when (_eqSource.value) {
                EqSource.APP -> {
                    // Mutually exclusive: tear down any app-owned system Equalizer / DynamicsProcessing first.
                    releaseSystemEffectsLocked()
                    onSystemEffectSessionWantedChanged?.invoke(false)
                    applyAppEqualizerLocked()
                    _systemEqStatus.value = SystemEqStatus(
                        audioSessionId = activeAudioSessionId,
                        hookAttached = false,
                        hardwareBandCount = 0,
                        needsPanelFallback = false,
                        statusMessage = null,
                    )
                    null
                }

                EqSource.SYSTEM -> {
                    // Mutually exclusive: bypass/zero the App EQ processor so they never stack.
                    disableAppProcessorsLocked()
                    onSystemEffectSessionWantedChanged?.invoke(true)
                    attachAndApplySystemEqualizerLocked(triggerFallbackIfUnavailable)
                }
            }
        }

        if (fallbackSessionId != null) {
            _systemEqPanelRequests.tryEmit(fallbackSessionId)
        }
    }

    @OptIn(UnstableApi::class)
    private fun disableAppProcessorsLocked() {
        audioProcessors.forEach { processor ->
            runCatching { processor.disable() }
                .onFailure { Timber.tag(TAG).e(it, "Failed to bypass App EQ processor") }
        }
    }

    @OptIn(UnstableApi::class)
    private fun applyAppEqualizerLocked() {
        val custom = customImportedProfile
        val parametricEQ = if (custom != null) {
            ParametricEQ(preamp = custom.preamp, bands = custom.bands)
        } else {
            val profile = buildCurrentSavedProfile()
            ParametricEQ(preamp = profile.preamp, bands = profile.bands)
        }
        audioProcessors.forEach { processor ->
            runCatching { processor.applyProfile(parametricEQ) }
                .onFailure { Timber.tag(TAG).e(it, "Failed to apply App EQ profile") }
        }
    }

    private fun releaseSystemEffectsLocked() {
        systemEqualizer?.let { eq ->
            val _ = runCatching { eq.enabled = false }
            val _ = runCatching { eq.release() }
        }
        systemEqualizer = null
        systemEqualizerSessionId = C.AUDIO_SESSION_ID_UNSET

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            dynamicsProcessing?.let { dp ->
                val _ = runCatching { dp.enabled = false }
                val _ = runCatching { dp.release() }
            }
        }
        dynamicsProcessing = null
    }

    private fun attachAndApplySystemEqualizerLocked(triggerFallbackIfUnavailable: Boolean): Int? {
        val sessionId = activeAudioSessionId
        if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) {
            _systemEqStatus.value = SystemEqStatus(
                audioSessionId = sessionId,
                hookAttached = false,
                hardwareBandCount = 0,
                needsPanelFallback = false,
                statusMessage = "Start playback to attach System EQ to the active audio session.",
            )
            return if (triggerFallbackIfUnavailable) sessionId else null
        }

        return try {
            val eq = if (systemEqualizer != null && systemEqualizerSessionId == sessionId) {
                systemEqualizer!!
            } else {
                releaseSystemEffectsLocked()
                Equalizer(0, sessionId).also {
                    systemEqualizer = it
                    systemEqualizerSessionId = sessionId
                }
            }

            val bandCount = eq.numberOfBands.toInt()
            if (bandCount <= 0) {
                releaseSystemEffectsLocked()
                _systemEqStatus.value = SystemEqStatus(
                    audioSessionId = sessionId,
                    hookAttached = false,
                    hardwareBandCount = 0,
                    needsPanelFallback = true,
                    statusMessage = "System EQ returned 0 bands. Open the OEM System EQ panel instead.",
                )
                return if (triggerFallbackIfUnavailable) sessionId else null
            }

            eq.enabled = true
            val levelRange = eq.bandLevelRange
            val minMb = levelRange[0].toInt()
            val maxMb = levelRange[1].toInt()

            val mode = _bandMode.value
            val specs = EqPresets.specsForBandCount(mode.bandCount)
            val gains = currentGainsFor(mode)

            for (hwBand in 0 until bandCount) {
                val centerHz = (eq.getCenterFreq(hwBand.toShort()) / 1000.0).coerceAtLeast(20.0)
                val targetDb = interpolateGainDb(centerHz, specs, gains)
                val targetMb = (targetDb * 100.0).roundToInt().coerceIn(minMb, maxMb).toShort()
                eq.setBandLevel(hwBand.toShort(), targetMb)
            }

            _systemEqStatus.value = SystemEqStatus(
                audioSessionId = sessionId,
                hookAttached = true,
                hardwareBandCount = bandCount,
                needsPanelFallback = false,
                statusMessage = "Attached to Android System EQ ($bandCount hardware bands, session $sessionId).",
            )
            null
        } catch (t: Throwable) {
            Timber.tag(TAG).w(t, "In-app System Equalizer attach failed on session=$sessionId")
            releaseSystemEffectsLocked()
            _systemEqStatus.value = SystemEqStatus(
                audioSessionId = sessionId,
                hookAttached = false,
                hardwareBandCount = 0,
                needsPanelFallback = true,
                statusMessage = "No in-app System EQ session hook on this device; use the OEM System EQ panel.",
            )
            if (triggerFallbackIfUnavailable) sessionId else null
        }
    }

    private fun interpolateGainDb(
        targetHz: Double,
        specs: List<EqBandSpec>,
        gains: List<Float>,
    ): Double {
        if (specs.isEmpty() || gains.isEmpty()) return 0.0
        if (targetHz <= specs.first().frequencyHz) return gains.first().toDouble()
        if (targetHz >= specs.last().frequencyHz) return gains.last().toDouble()

        val logTarget = ln(targetHz)
        for (i in 0 until specs.lastIndex) {
            val f0 = specs[i].frequencyHz.toDouble()
            val f1 = specs[i + 1].frequencyHz.toDouble()
            if (targetHz in f0..f1) {
                val t = (logTarget - ln(f0)) / (ln(f1) - ln(f0)).coerceAtLeast(1e-6)
                val g0 = gains.getOrElse(i) { 0f }.toDouble()
                val g1 = gains.getOrElse(i + 1) { 0f }.toDouble()
                return g0 * (1.0 - t) + g1 * t
            }
        }
        return 0.0
    }

    fun isInitialized(): Boolean = audioProcessors.isNotEmpty()

    @OptIn(UnstableApi::class)
    fun isEnabled(): Boolean = _enabled.value

    fun getEqualizerInfo(): EqualizerInfo {
        val status = _systemEqStatus.value
        return EqualizerInfo(
            supportsUnlimitedBands = _eqSource.value == EqSource.APP,
            maxBands = if (_eqSource.value == EqSource.APP) _bandMode.value.bandCount else status.hardwareBandCount,
            description = if (_eqSource.value == EqSource.APP) {
                "App EQ (${_bandMode.value.displayName}) with peak-aware limiter"
            } else {
                "System EQ (audioSession=${status.audioSessionId})"
            },
        )
    }

    fun release() {
        synchronized(routingLock) {
            onSystemEffectSessionWantedChanged = null
            releaseSystemEffectsLocked()
            audioProcessors.clear()
        }
        Timber.tag(TAG).d("EqualizerService released")
    }
}

data class EqualizerInfo(
    val supportsUnlimitedBands: Boolean,
    val maxBands: Int,
    val description: String,
)
