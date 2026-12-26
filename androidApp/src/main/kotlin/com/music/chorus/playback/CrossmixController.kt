package pushkar.chorus.music.playback

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.Player
import androidx.media3.datasource.cache.SimpleCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.DjMixDualDeckKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixLengthKey
import pushkar.chorus.music.constants.DjMixPickBestKey
import pushkar.chorus.music.constants.DjMixStuntsKey
import pushkar.chorus.music.constants.DjMixStyleKey
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.ml.BeatTrackerEngine
import pushkar.chorus.music.playback.mix.BassSwapAudioProcessor
import pushkar.chorus.music.playback.mix.IntroOutroAudioAnalyzer
import pushkar.chorus.music.playback.mix.MixFeatureStore
import pushkar.chorus.music.playback.mix.PcmAudioDecoder
import pushkar.chorus.music.playback.mix.SmartMixScorer
import java.util.concurrent.ConcurrentHashMap

data class MixAnalysisProgress(
    val ready: Int = 0,
    val total: Int = 0,
    val currentTitle: String? = null,
    val currentBpm: Float? = null,
    val currentKey: String? = null,
    val nextBpm: Float? = null,
    val nextKey: String? = null,
    val isEstimated: Boolean = true,
    val dualDeckActive: Boolean = false,
    val activeMixStrategy: String? = null,
    val activeMixStyle: String? = null,
) {
    val isComplete: Boolean get() = total > 0 && ready >= total
}

class CrossmixController(
    private val player: Player,
    private val dataStore: DataStore<Preferences>,
    private val playerVolume: StateFlow<Float>,
    private val isMuted: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val featureStore: MixFeatureStore? = null,
    private val bassSwapProcessor: BassSwapAudioProcessor? = null,
    private val appContext: Context? = null,
    private val downloadCache: SimpleCache? = null,
    private val playerCache: SimpleCache? = null,
) {
    private var settings = CrossmixSettings()
    private var pickBestNext = true
    private var dualDeckRequested = false
    private var monitorJob: Job? = null
    private var incomingRampJob: Job? = null
    private var analysisJob: Job? = null
    private var isRampingOut = false
    private var reorderedForTrackId: String? = null
    private var activeDecisionForTrackId: String? = null
    private var activeDecision: CrossmixDecision? = null

    private val isLowRamDevice: Boolean by lazy {
        val am = appContext?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice == true
    }

    private val isDualDeckEffective: Boolean
        get() = settings.enabled && dualDeckRequested && !isLowRamDevice

    private val analyzedIds = ConcurrentHashMap.newKeySet<String>()
    private val _analysisProgress = MutableStateFlow(MixAnalysisProgress())
    val analysisProgress: StateFlow<MixAnalysisProgress> = _analysisProgress.asStateFlow()
    private val _isTransitioning = MutableStateFlow(false)
    val isTransitioning: StateFlow<Boolean> = _isTransitioning.asStateFlow()

    fun start() {
        if (monitorJob != null) return
        scope.launch {
            dataStore.data.map { prefs ->
                Triple(
                    CrossmixSettings(
                        enabled = prefs[DjMixEnabledKey] ?: false,
                        length = runCatching {
                            CrossmixLength.valueOf(prefs[DjMixLengthKey] ?: CrossmixLength.MEDIUM.name)
                        }.getOrDefault(CrossmixLength.MEDIUM),
                        style = runCatching {
                            CrossmixStyle.valueOf(prefs[DjMixStyleKey] ?: CrossmixStyle.AUTO.name)
                        }.getOrDefault(CrossmixStyle.AUTO),
                        stunts = prefs[DjMixStuntsKey] ?: true,
                    ),
                    prefs[DjMixPickBestKey] ?: true,
                    prefs[DjMixDualDeckKey] ?: false,
                )
            }.distinctUntilChanged().collect { (next, pickBest, dualDeck) ->
                val wasEnabled = settings.enabled
                settings = next
                pickBestNext = pickBest
                dualDeckRequested = dualDeck
                _analysisProgress.value = _analysisProgress.value.copy(dualDeckActive = isDualDeckEffective)
                if (wasEnabled && !next.enabled) {
                    resetVolume()
                    cancelAnalysis()
                } else if (!wasEnabled && next.enabled) {
                    reorderedForTrackId = null
                    scheduleQueueAnalysis()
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

                // Ensure priority analysis runs once playback starts with Mix ON
                if (analysisJob?.isActive != true && hasUnanalyzedUpcomingTracks()) {
                    scheduleQueueAnalysis()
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
                    _isTransitioning.value = true
                    val outIdx = player.currentMediaItemIndex
                    val outId = if (outIdx in 0 until player.mediaItemCount) player.getMediaItemAt(outIdx).mediaId else ""
                    val inId = if (outIdx + 1 in 0 until player.mediaItemCount) player.getMediaItemAt(outIdx + 1).mediaId else ""
                    val decision = if (activeDecisionForTrackId == outId && activeDecision != null) {
                        activeDecision!!
                    } else {
                        val facts = buildPairFacts(outId, inId, remainingMs)
                        CrossmixPlanner.selectStrategy(settings, facts).also {
                            activeDecisionForTrackId = outId
                            activeDecision = it
                            _analysisProgress.value = _analysisProgress.value.copy(
                                activeMixStrategy = it.strategy,
                                activeMixStyle = it.style.title,
                            )
                        }
                    }
                    val effectiveHalfWindow = (halfWindow * decision.windowScale).toLong().coerceAtLeast(400L)
                    val progress = (1f - (remainingMs.toFloat() / effectiveHalfWindow.toFloat())).coerceIn(0f, 1f) * 0.5f
                    val env = CrossmixPlanner.normalizeOverlapGains(CrossmixPlanner.sampleEnvelope(decision.style, progress))
                    val target = (playerVolume.value * env.outgoingGain).coerceIn(0f, 1f)
                    player.volume = target
                    // Smoothly duck sub-bass (< 120 Hz) during the outgoing transition so transitions feel like a real blend.
                    val bassDuck = (1f - (progress * 2f) * if (isDualDeckEffective) 0.90f else 0.72f).coerceIn(0.10f, 1f)
                    bassSwapProcessor?.setBassGain(bassDuck)
                    delay(80L)
                } else {
                    if (isRampingOut) resetVolume()
                    val sleepMs = ((remainingMs - halfWindow).coerceIn(100L, 600L))
                    delay(sleepMs)
                }
            }
        }
    }

    private fun reorderBestNextIfEnabled() {
        if (!settings.enabled || !pickBestNext || player.shuffleModeEnabled) return
        val currentIdx = player.currentMediaItemIndex
        val count = player.mediaItemCount
        if (currentIdx !in 0 until count - 2) return
        val currentItem = player.getMediaItemAt(currentIdx)
        if (currentItem.mediaId == reorderedForTrackId) return
        val currentFeatures = featureStore?.get(currentItem.mediaId) ?: return
        val currentArtist = currentItem.mediaMetadata.artist?.toString()

        var bestIdx = currentIdx + 1
        var bestScore = -1f
        val lookaheadEnd = (currentIdx + 8).coerceAtMost(count - 1)
        for (i in (currentIdx + 1)..lookaheadEnd) {
            val cand = player.getMediaItemAt(i)
            val candFeatures = featureStore.get(cand.mediaId) ?: continue
            val score = SmartMixScorer.scoreTransition(
                current = currentFeatures,
                candidate = candFeatures,
                currentArtist = currentArtist,
                candidateArtist = cand.mediaMetadata.artist?.toString(),
            )
            if (score > bestScore) {
                bestScore = score
                bestIdx = i
            }
        }
        reorderedForTrackId = currentItem.mediaId
        if (bestIdx != currentIdx + 1 && bestScore > 0f) {
            player.moveMediaItem(bestIdx, currentIdx + 1)
        }
    }

    private fun hasUnanalyzedUpcomingTracks(): Boolean {
        val count = player.mediaItemCount
        if (count == 0) return false
        val start = player.currentMediaItemIndex.coerceAtLeast(0)
        for (i in start until count) {
            val id = player.getMediaItemAt(i).mediaId
            if (id.isNotBlank() && id !in analyzedIds) return true
        }
        return false
    }

    private fun scheduleQueueAnalysis() {
        analysisJob?.cancel()
        if (!settings.enabled || !player.isPlaying) return
        val count = player.mediaItemCount
        if (count == 0) {
            _analysisProgress.value = MixAnalysisProgress(dualDeckActive = isDualDeckEffective)
            return
        }
        val startIdx = player.currentMediaItemIndex.coerceAtLeast(0)
        val orderedIds = buildList {
            for (i in startIdx until count) {
                val item = player.getMediaItemAt(i)
                if (item.mediaId.isNotBlank()) add(item.mediaId to item.mediaMetadata.title?.toString())
            }
        }
        if (orderedIds.isEmpty()) return

        analysisJob = scope.launch {
            val total = orderedIds.size
            var ready = orderedIds.count { it.first in analyzedIds || featureStore?.get(it.first) != null }
            val currentId = orderedIds.getOrNull(0)?.first
            val nextId = orderedIds.getOrNull(1)?.first
            fun currentTelemetry(title: String? = null): MixAnalysisProgress {
                val cf = currentId?.let { featureStore?.get(it) }
                val nf = nextId?.let { featureStore?.get(it) }
                return MixAnalysisProgress(
                    ready = ready,
                    total = total,
                    currentTitle = title,
                    currentBpm = cf?.bpm,
                    currentKey = cf?.keyCamelot,
                    nextBpm = nf?.bpm,
                    nextKey = nf?.keyCamelot,
                    isEstimated = cf?.isEstimated ?: false,
                    dualDeckActive = isDualDeckEffective,
                )
            }
            _analysisProgress.value = currentTelemetry()

            for ((idx, pair) in orderedIds.withIndex()) {
                if (!isActive || !settings.enabled || !player.isPlaying) break
                val (mediaId, title) = pair
                if (mediaId in analyzedIds) continue
                val cached = featureStore?.get(mediaId)
                if (cached != null && !cached.isEstimated) {
                    analyzedIds.add(mediaId)
                    continue
                }

                _analysisProgress.value = currentTelemetry(title)
                val decoded = appContext?.let { ctx ->
                    PcmAudioDecoder.decodeWindow(
                        context = ctx,
                        mediaId = mediaId,
                        downloadCache = downloadCache,
                        playerCache = playerCache,
                    )
                }
                val baseFeatures = IntroOutroAudioAnalyzer.analyze(
                    mediaId = mediaId,
                    durationMs = player.duration.takeIf { idx == 0 && it > 0L } ?: 180_000L,
                    pcmSamples = decoded?.samples,
                    sampleRate = decoded?.sampleRate ?: 22_050,
                )
                val features = enhanceFeaturesWithModels(baseFeatures, decoded)
                if (!isActive || !settings.enabled) break
                featureStore?.put(features)
                analyzedIds.add(mediaId)
                ready++
                _analysisProgress.value = currentTelemetry(if (ready >= total) null else title)
                delay(if (idx <= 1) 60L else 180L)
            }
            reorderBestNextIfEnabled()
        }
    }

    private suspend fun enhanceFeaturesWithModels(
        base: pushkar.chorus.music.playback.mix.TrackMixFeatures,
        decoded: PcmAudioDecoder.DecodedPcm?,
    ): pushkar.chorus.music.playback.mix.TrackMixFeatures {
        val ctx = appContext ?: return base
        val pcm = decoded?.samples ?: return base
        if (pcm.isEmpty()) return base
        val sr = decoded.sampleRate.coerceAtLeast(8_000)

        var updated = base
        if (BeatTrackerEngine.isAnyModelDownloaded(ctx.filesDir)) {
            val _ = runCatching {
                val mono22k = resampleLinear(pcm, sr, 22_050)
                val result = BeatTrackerEngine.analyzeBeats22k(ctx.filesDir, mono22k)
                if (result.isValid && result.bpm > 0f) {
                    val anchors = if (result.downbeatTimesMs.isNotEmpty()) {
                        result.downbeatTimesMs
                    } else {
                        result.beatTimesMs
                    }
                    updated = updated.copy(
                        bpm = result.bpm,
                        mixInMs = BeatTrackerEngine.snapToNearestAnchor(updated.mixInMs, anchors, maxShiftMs = 600L),
                        mixOutMs = BeatTrackerEngine.snapToNearestAnchor(updated.mixOutMs, anchors, maxShiftMs = 600L),
                        isEstimated = false,
                    )
                }
            }
        }

        if (NeuralVocalAligner.isModelDownloaded(ctx.filesDir)) {
            val _ = runCatching {
                val mono16k = resampleLinear(pcm, sr, 16_000)
                val probs = NeuralVocalAligner.scoreFrames16k(ctx.filesDir, mono16k)
                if (probs.isNotEmpty()) {
                    var sum = 0f
                    for (p in probs) sum += p
                    updated = updated.copy(vocalDensity = (sum / probs.size).coerceIn(0f, 1f))
                }
            }
        }
        return updated
    }

    private fun resampleLinear(samples: FloatArray, fromRate: Int, toRate: Int): FloatArray {
        if (samples.isEmpty() || fromRate == toRate) return samples
        val ratio = fromRate.toDouble() / toRate.toDouble()
        val outLen = (samples.size / ratio).toInt().coerceAtLeast(1)
        val last = samples.lastIndex
        return FloatArray(outLen) { i ->
            val srcPos = i * ratio
            val idx = srcPos.toInt().coerceIn(0, last)
            val next = (idx + 1).coerceAtMost(last)
            val frac = (srcPos - idx).toFloat()
            samples[idx] + (samples[next] - samples[idx]) * frac
        }
    }

    private fun buildPairFacts(
        outId: String,
        inId: String,
        remainingMs: Long,
    ): CrossmixPairFacts {
        val outF = if (outId.isNotBlank()) featureStore?.get(outId) else null
        val inF = if (inId.isNotBlank()) featureStore?.get(inId) else null
        val haveAnalysis = outF != null && inF != null
        val hasOutGrid = outF != null && outF.bpm > 0f && !outF.isEstimated
        val beatLocked = if (outF != null && inF != null && outF.bpm > 0f && inF.bpm > 0f) {
            SmartMixScorer.computeMicroBeatSyncSpeed(outF.bpm, inF.bpm) != 1f ||
                kotlin.math.abs(outF.bpm - inF.bpm) / outF.bpm <= 0.06f ||
                kotlin.math.abs(outF.bpm - inF.bpm * 2f) / outF.bpm <= 0.06f ||
                kotlin.math.abs(outF.bpm * 2f - inF.bpm) / (outF.bpm * 2f) <= 0.06f
        } else {
            false
        }
        val keysClash = if (outF != null && inF != null) {
            SmartMixScorer.camelotCompatibility(outF.keyCamelot, inF.keyCamelot) < 0.45f
        } else {
            false
        }
        val vocalClash = if (outF != null && inF != null) {
            outF.vocalDensity >= 0.55f && inF.vocalDensity >= 0.55f
        } else {
            false
        }
        val soft = if (outF != null && inF != null) {
            ((outF.energy + inF.energy) * 0.5f) < 0.28f
        } else {
            false
        }
        val energyDelta = if (outF != null && inF != null) (inF.energy - outF.energy).toDouble() else 0.0
        return CrossmixPairFacts(
            haveAnalysis = haveAnalysis,
            hasOutGrid = hasOutGrid,
            beatLocked = beatLocked,
            keysClash = keysClash,
            vocalClash = vocalClash,
            soft = soft,
            energyDelta = energyDelta,
            runwaySec = remainingMs / 1000.0,
            outId = outId,
            inId = inId,
        )
    }

    private fun cancelAnalysis() {
        analysisJob?.cancel()
        analysisJob = null
        _analysisProgress.value = MixAnalysisProgress(dualDeckActive = isDualDeckEffective)
    }

    fun onTrackTransition(isAuto: Boolean) {
        incomingRampJob?.cancel()
        isRampingOut = false
        reorderedForTrackId = null
        val transitionDecision = activeDecision
        activeDecisionForTrackId = null
        activeDecision = null
        if (!settings.enabled) {
            restoreBaseVolume()
            cancelAnalysis()
            return
        }
        if (player.isPlaying) {
            scheduleQueueAnalysis()
        }
        if (!isAuto || isMuted.value) {
            restoreBaseVolume()
            return
        }
        val baseMs = CrossmixPlanner.effectiveDurationMs(settings.length.defaultSeconds, settings.length)
        val style = transitionDecision?.style ?: CrossmixPlanner.resolveStyle(settings)
        val windowScale = transitionDecision?.windowScale ?: 1.0f
        val halfWindow = ((baseMs / 2L) * windowScale).toLong().coerceIn(400L, 4_500L)
        val steps = 16
        val stepDelay = (halfWindow / steps).coerceAtLeast(40L)

        incomingRampJob = scope.launch {
            _isTransitioning.value = true
            for (i in 1..steps) {
                if (!settings.enabled || isMuted.value || !player.isPlaying) break
                val t = i.toFloat() / steps.toFloat()
                val progress = 0.5f + t * 0.5f
                val env = CrossmixPlanner.normalizeOverlapGains(CrossmixPlanner.sampleEnvelope(style, progress))
                player.volume = (playerVolume.value * env.incomingGain).coerceIn(0f, 1f)
                bassSwapProcessor?.setBassGain((0.28f + t * 0.72f).coerceIn(0.10f, 1f))
                delay(stepDelay)
            }
            _isTransitioning.value = false
            restoreBaseVolume()
        }
    }

    fun release() {
        monitorJob?.cancel()
        monitorJob = null
        incomingRampJob?.cancel()
        incomingRampJob = null
        cancelAnalysis()
        isRampingOut = false
        _isTransitioning.value = false
        bassSwapProcessor?.setBassGain(1f)
    }

    private fun resetVolume() {
        isRampingOut = false
        incomingRampJob?.cancel()
        _isTransitioning.value = false
        restoreBaseVolume()
    }

    private fun restoreBaseVolume() {
        player.volume = if (isMuted.value) 0f else playerVolume.value
        bassSwapProcessor?.setBassGain(1f)
    }
}
