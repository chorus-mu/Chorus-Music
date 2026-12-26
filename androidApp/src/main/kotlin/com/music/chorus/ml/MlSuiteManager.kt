package pushkar.chorus.music.ml

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.BeatTrackerModelEnabledKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.LyricsConvertedSyllableKey
import pushkar.chorus.music.constants.LyricsConvertedSyncedKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.constants.VocalSeparationModelEnabledKey
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import java.io.File

/**
 * Shared state and download coordinator for the unified on-device ML suite
 * used by AutoMix transitions, stem separation, and converted lyrics alignment.
 *
 * Unified models (~59.3 MB total):
 *  - Silero VAD (~1.8 MB): vocal activity & frame confidence
 *  - Open-Unmix UMX-HQ (8.63 MB): singing vocal isolation & clash detection
 *  - Beat This! (22.07 MB): beat grid, downbeats, BPM & phrase anchors
 *  - SCNet 4-Stem (~26.8 MB): drums, bass, other & vocals separation
 */
object MlSuiteManager {

    val CORE_MODELS: List<OnDemandModelSpec> = listOf(
        OnDemandModelManager.SILERO_VAD,
        OnDemandModelManager.VOCALS_UMXHQ,
        OnDemandModelManager.BEAT_THIS,
        OnDemandModelManager.STEMS_SCNET,
    )

    const val APPROX_TOTAL_MB = "59.3 MB"

    data class DownloadState(
        val isDownloading: Boolean = false,
        val combinedProgress: Float = 0f,
        val activeModelLabel: String? = null,
        val failed: Boolean = false,
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()
    private var downloadJob: Job? = null

    private val _downloadState = MutableStateFlow(DownloadState())
    val downloadState: StateFlow<DownloadState> = _downloadState.asStateFlow()

    fun isVadReady(filesDir: File): Boolean =
        NeuralVocalAligner.isModelDownloaded(filesDir)

    fun isUmxReady(filesDir: File): Boolean =
        VocalSeparationEngine.isModelDownloaded(filesDir)

    fun isBeatReady(filesDir: File): Boolean =
        BeatTrackerEngine.isModelDownloaded(filesDir)

    fun isStemsReady(filesDir: File): Boolean =
        StemSeparatorEngine.isModelDownloaded(filesDir)

    fun allCoreReady(filesDir: File): Boolean =
        isVadReady(filesDir) && isUmxReady(filesDir) && isBeatReady(filesDir) && isStemsReady(filesDir)

    fun readyCount(filesDir: File): Int =
        (if (isVadReady(filesDir)) 1 else 0) +
            (if (isUmxReady(filesDir)) 1 else 0) +
            (if (isBeatReady(filesDir)) 1 else 0) +
            (if (isStemsReady(filesDir)) 1 else 0)

    fun totalDownloadedBytes(filesDir: File): Long =
        OnDemandModelManager.totalDownloadedBytes(filesDir, CORE_MODELS)

    fun deleteAllCoreModels(filesDir: File): Boolean {
        synchronized(lock) {
            if (downloadJob?.isActive == true) return false
            NeuralVocalAligner.deleteModel(filesDir)
            VocalSeparationEngine.deleteModel(filesDir)
            BeatTrackerEngine.deleteModel(filesDir)
            StemSeparatorEngine.deleteModel(filesDir)
            _downloadState.value = DownloadState(isDownloading = false, combinedProgress = 0f)
            return true
        }
    }

    fun isCoreSuiteRequired(
        convertedSyllable: Boolean,
        convertedSynced: Boolean,
        djMixEnabled: Boolean,
    ): Boolean = convertedSyllable || convertedSynced || djMixEnabled

    fun isCoreSuiteRequired(prefs: Preferences): Boolean = isCoreSuiteRequired(
        convertedSyllable = prefs[LyricsConvertedSyllableKey] ?: false,
        convertedSynced = prefs[LyricsConvertedSyncedKey] ?: false,
        djMixEnabled = prefs[DjMixEnabledKey] ?: false,
    )

    fun isCoreSuiteEnabled(
        neuralForcedAlignment: Boolean,
        vocalSeparationEnabled: Boolean,
        beatTrackerEnabled: Boolean,
    ): Boolean = neuralForcedAlignment && vocalSeparationEnabled && beatTrackerEnabled

    fun isCoreSuiteEnabled(prefs: Preferences): Boolean = isCoreSuiteEnabled(
        neuralForcedAlignment = prefs[NeuralForcedAlignmentKey] ?: true,
        vocalSeparationEnabled = prefs[VocalSeparationModelEnabledKey] ?: true,
        beatTrackerEnabled = prefs[BeatTrackerModelEnabledKey] ?: true,
    )

    fun requiredReasonLabel(
        convertedSyllable: Boolean,
        convertedSynced: Boolean,
        djMixEnabled: Boolean,
    ): String? {
        val lyrics = convertedSyllable || convertedSynced
        return when {
            djMixEnabled && lyrics -> "Required for AutoMix & converted lyrics"
            djMixEnabled -> "Required for AutoMix"
            lyrics -> "Required for converted lyrics"
            else -> null
        }
    }

    suspend fun setAllCoreEnabled(dataStore: DataStore<Preferences>, enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[NeuralForcedAlignmentKey] = enabled
            prefs[VocalSeparationModelEnabledKey] = enabled
            prefs[BeatTrackerModelEnabledKey] = enabled
        }
    }

    fun startDownloadIfMissing(filesDir: File, onComplete: ((Boolean) -> Unit)? = null) {
        synchronized(lock) {
            if (allCoreReady(filesDir)) {
                _downloadState.value = DownloadState(isDownloading = false, combinedProgress = 1f)
                onComplete?.invoke(true)
                return
            }
            if (downloadJob?.isActive == true) return
            downloadJob = scope.launch {
                val needVad = !isVadReady(filesDir)
                val needUmx = !isUmxReady(filesDir)
                val needBeat = !isBeatReady(filesDir)
                val needStems = !isStemsReady(filesDir)
                var vadP = if (needVad) 0f else 1f
                var umxP = if (needUmx) 0f else 1f
                var beatP = if (needBeat) 0f else 1f
                var stemsP = if (needStems) 0f else 1f
                var allOk = true

                fun emit(label: String?) {
                    _downloadState.value = DownloadState(
                        isDownloading = true,
                        combinedProgress = ((vadP + umxP + beatP + stemsP) / 4f).coerceIn(0f, 1f),
                        activeModelLabel = label,
                        failed = false,
                    )
                }

                if (needVad) {
                    emit("Silero VAD")
                    val ok = NeuralVocalAligner.downloadModel(filesDir) { p ->
                        vadP = p
                        emit("Silero VAD")
                    }
                    allOk = allOk && ok && isVadReady(filesDir)
                    if (isVadReady(filesDir)) vadP = 1f
                }

                if (needUmx) {
                    emit("Open-Unmix UMX-HQ")
                    val ok = VocalSeparationEngine.downloadModel(filesDir) { p ->
                        umxP = p
                        emit("Open-Unmix UMX-HQ")
                    }
                    allOk = allOk && ok && isUmxReady(filesDir)
                    if (isUmxReady(filesDir)) umxP = 1f
                }

                if (needBeat) {
                    emit("Beat This!")
                    val ok = BeatTrackerEngine.downloadModel(filesDir) { p ->
                        beatP = p
                        emit("Beat This!")
                    }
                    allOk = allOk && ok && isBeatReady(filesDir)
                    if (isBeatReady(filesDir)) beatP = 1f
                }

                if (needStems) {
                    emit("SCNet 4-Stem")
                    val ok = StemSeparatorEngine.downloadModel(filesDir) { p ->
                        stemsP = p
                        emit("SCNet 4-Stem")
                    }
                    allOk = allOk && ok && isStemsReady(filesDir)
                    if (isStemsReady(filesDir)) stemsP = 1f
                }

                val ready = allCoreReady(filesDir)
                _downloadState.value = DownloadState(
                    isDownloading = false,
                    combinedProgress = if (ready) 1f else ((vadP + umxP + beatP + stemsP) / 4f).coerceIn(0f, 1f),
                    activeModelLabel = null,
                    failed = !allOk && !ready,
                )
                onComplete?.invoke(ready)
            }
        }
    }
}
