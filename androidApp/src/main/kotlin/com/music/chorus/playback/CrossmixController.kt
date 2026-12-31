package pushkar.chorus.music.playback

import android.app.ActivityManager
import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.BeatTrackerModelEnabledKey
import pushkar.chorus.music.constants.DjMixDualDeckKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixLengthKey
import pushkar.chorus.music.constants.DjMixPickBestKey
import pushkar.chorus.music.constants.DjMixStuntsKey
import pushkar.chorus.music.constants.DjMixStyleKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.constants.VocalSeparationModelEnabledKey
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.ml.BeatTrackerEngine
import pushkar.chorus.music.ml.MlSuiteManager
import pushkar.chorus.music.ml.VocalSeparationEngine
import pushkar.chorus.music.playback.mix.BassSwapAudioProcessor
import pushkar.chorus.music.playback.mix.IntroOutroAudioAnalyzer
import pushkar.chorus.music.playback.mix.MixFeatureStore
import pushkar.chorus.music.playback.mix.PcmAudioDecoder
import pushkar.chorus.music.playback.mix.SmartMixScorer
import pushkar.chorus.music.playback.mix.TransitionFilterProcessor
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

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
    private val playerProvider: () -> Player,
    private val dataStore: DataStore<Preferences>,
    private val playerVolume: StateFlow<Float>,
    private val isMuted: StateFlow<Boolean>,
    private val scope: CoroutineScope,
    private val featureStore: MixFeatureStore? = null,
    private val bassSwapProcessor: BassSwapAudioProcessor? = null,
    private val appContext: Context? = null,
    private val downloadCache: SimpleCache? = null,
    private val playerCache: SimpleCache? = null,
    private val activeFilterProvider: () -> TransitionFilterProcessor? = { null },
    private val standbyPlayerProvider: () -> ExoPlayer? = { null },
    private val standbyFilterProvider: () -> TransitionFilterProcessor? = { null },
    private val onDualDeckHandoff: ((outgoing: ExoPlayer, incoming: ExoPlayer) -> Unit)? = null,
) {
    private enum class Phase { IDLE, ARMING, FADING }

    private val player: Player get() = playerProvider()

    private var settings = CrossmixSettings()
    private var pickBestNext = true
    private var mlSuiteEnabled = true
    private var monitorJob: Job? = null
    private var incomingRampJob: Job? = null
    private var analysisJob: Job? = null
    private var phase = Phase.IDLE
    private var handedOff = false
    private var isRampingOut = false
    private var reorderedForTrackId: String? = null
    private var activeDecisionForTrackId: String? = null
    private var activeDecision: CrossmixDecision? = null

    private var blendOutgoingPlayer: ExoPlayer? = null
    private var blendIncomingPlayer: ExoPlayer? = null
    private var blendOutgoingFilter: TransitionFilterProcessor? = null
    private var blendIncomingFilter: TransitionFilterProcessor? = null
    private var blendIncomingItem: MediaItem? = null
    private var blendStartMs: Long = 0L
    private var blendDurationMs: Long = 0L
    private var blendBeatDelaySec: Float = 0.5f

    private val isLowRamDevice: Boolean by lazy {
        val am = appContext?.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        am?.isLowRamDevice == true
    }

    private val isDualDeckEffective: Boolean
        get() = settings.enabled && !isLowRamDevice && onDualDeckHandoff != null

    private val analyzedIds = ConcurrentHashMap.newKeySet<String>()
    private val _analysisProgress = MutableStateFlow(MixAnalysisProgress())
    val analysisProgress: StateFlow<MixAnalysisProgress> = _analysisProgress.asStateFlow()
    private val _isTransitioning = MutableStateFlow(false)
    val isTransitioning: StateFlow<Boolean> = _isTransitioning.asStateFlow()
    private val _activeBlendDurationMs = MutableStateFlow(0L)
    val activeBlendDurationMs: StateFlow<Long> = _activeBlendDurationMs.asStateFlow()
    private val mixEnabledFlow = MutableStateFlow(false)

    private data class MixPrefSnapshot(
        val settings: CrossmixSettings,
        val pickBest: Boolean,
        val mlEnabled: Boolean,
    )

    fun start() {
        if (monitorJob != null) return
        scope.launch {
            dataStore.data.map { prefs ->
                val enabled = prefs[DjMixEnabledKey] ?: false
                val mlOn = MlSuiteManager.isCoreSuiteEnabled(
                    neuralForcedAlignment = prefs[NeuralForcedAlignmentKey] ?: true,
                    vocalSeparationEnabled = prefs[VocalSeparationModelEnabledKey] ?: true,
                    beatTrackerEnabled = prefs[BeatTrackerModelEnabledKey] ?: true,
                )
                MixPrefSnapshot(
                    settings = CrossmixSettings(
                        enabled = enabled,
                        length = runCatching {
                            CrossmixLength.valueOf(prefs[DjMixLengthKey] ?: CrossmixLength.MEDIUM.name)
                        }.getOrDefault(CrossmixLength.MEDIUM),
                        style = runCatching {
                            CrossmixStyle.valueOf(prefs[DjMixStyleKey] ?: CrossmixStyle.AUTO.name)
                        }.getOrDefault(CrossmixStyle.AUTO),
                        stunts = prefs[DjMixStuntsKey] ?: true,
                    ),
                    pickBest = prefs[DjMixPickBestKey] ?: true,
                    mlEnabled = mlOn,
                )
            }.distinctUntilChanged().collect { snap ->
                val wasEnabled = settings.enabled
                val wasMlEnabled = mlSuiteEnabled
                settings = snap.settings
                mixEnabledFlow.value = snap.settings.enabled
                pickBestNext = snap.pickBest
                mlSuiteEnabled = snap.mlEnabled
                _analysisProgress.value = _analysisProgress.value.copy(dualDeckActive = isDualDeckEffective)

                if (wasEnabled && !snap.settings.enabled) {
                    abortDualDeckBlend()
                    resetVolume()
                    cancelAnalysis()
                } else if (!wasEnabled && snap.settings.enabled) {
                    reorderedForTrackId = null
                    // Ensure all 3 core ML models are enabled & downloading whenever Mix is ON.
                    if (!snap.mlEnabled) {
                        MlSuiteManager.setAllCoreEnabled(dataStore, true)
                    }
                    appContext?.filesDir?.let { MlSuiteManager.startDownloadIfMissing(it) }
                    scheduleQueueAnalysis()
                } else if (!wasMlEnabled && snap.mlEnabled && snap.settings.enabled) {
                    analyzedIds.clear()
                    scheduleQueueAnalysis()
                }
            }
        }

        monitorJob = scope.launch {
            mixEnabledFlow.collectLatest { enabled ->
                if (!enabled) {
                    if (phase != Phase.IDLE) abortDualDeckBlend()
                    if (isRampingOut) resetVolume()
                    return@collectLatest
                }
                while (isActive) {
                    if (!settings.enabled || isMuted.value) {
                        if (phase != Phase.IDLE) abortDualDeckBlend()
                        if (isRampingOut) resetVolume()
                        delay(400L)
                        continue
                    }

                    // Drive active dual-deck fade tick at ~40 ms.
                    if (phase == Phase.FADING) {
                        tickDualDeckFade()
                        delay(40L)
                        continue
                    }

                    val currentPlayer = player
                    if (!currentPlayer.isPlaying) {
                        if (isRampingOut) resetVolume()
                        delay(400L)
                        continue
                    }

                if (analysisJob?.isActive != true && hasUnanalyzedUpcomingTracks()) {
                    scheduleQueueAnalysis()
                }

                val duration = currentPlayer.duration
                val position = currentPlayer.currentPosition
                val hasNext = currentPlayer.hasNextMediaItem()
                if (duration <= 10_000L || !hasNext) {
                    if (isRampingOut) resetVolume()
                    delay(400L)
                    continue
                }

                val baseMs = CrossmixPlanner.effectiveDurationMs(settings.length.defaultSeconds, settings.length)
                val windowMs = CrossmixPlanner.computeTransitionWindowMs(duration, baseMs)
                val remainingMs = duration - position

                val outIdx = currentPlayer.currentMediaItemIndex
                val outId = if (outIdx in 0 until currentPlayer.mediaItemCount) currentPlayer.getMediaItemAt(outIdx).mediaId else ""
                val inIdx = outIdx + 1
                val inId = if (inIdx in 0 until currentPlayer.mediaItemCount) currentPlayer.getMediaItemAt(inIdx).mediaId else ""

                // Prefer true dual-deck overlap on standard devices.
                if (isDualDeckEffective && remainingMs in 500L..windowMs) {
                    val outExo = currentPlayer as? ExoPlayer
                    val standbyExo = standbyPlayerProvider()
                    if (outExo != null && standbyExo != null && standbyExo !== outExo) {
                        val decision = resolveDecision(outId, inId, remainingMs)
                        val effectiveWindow = (windowMs * decision.windowScale).toLong().coerceIn(1_200L, remainingMs.coerceAtLeast(1_200L))
                        startDualDeckBlend(
                            outgoing = outExo,
                            incoming = standbyExo,
                            incomingIndex = inIdx,
                            outId = outId,
                            inId = inId,
                            decision = decision,
                            durationMs = effectiveWindow,
                        )
                        delay(40L)
                        continue
                    }
                }

                // Graceful low-RAM single-deck fallback.
                val halfWindow = (windowMs / 2L).coerceAtLeast(800L)
                if (remainingMs in 1L..halfWindow) {
                    isRampingOut = true
                    _isTransitioning.value = true
                    val decision = resolveDecision(outId, inId, remainingMs)
                    val effectiveHalfWindow = (halfWindow * decision.windowScale).toLong().coerceAtLeast(400L)
                    val progress = (1f - (remainingMs.toFloat() / effectiveHalfWindow.toFloat())).coerceIn(0f, 1f) * 0.5f
                    val frame = CrossmixPlanner.sampleLanes(decision.style, progress)
                    val vol = (playerVolume.value * frame.outgoing.gain * frame.headroomTrim).coerceIn(0f, 1f)
                    currentPlayer.volume = vol
                    activeFilterProvider()?.apply {
                        setCutoffs(frame.outgoing.lowPassHz, frame.outgoing.highPassHz)
                        setEq(frame.outgoing.lowDb, frame.outgoing.midDb, frame.outgoing.highDb)
                        setHeadroomGain(frame.headroomTrim)
                    }
                    bassSwapProcessor?.setBassGain((1f - (progress * 2f) * 0.72f).coerceIn(0.10f, 1f))
                    delay(60L)
                } else {
                    if (isRampingOut) resetVolume()
                    delay((remainingMs - windowMs).coerceIn(80L, 450L))
                }
                }
            }
        }
    }

    private fun resolveDecision(outId: String, inId: String, remainingMs: Long): CrossmixDecision {
        return if (activeDecisionForTrackId == outId && activeDecision != null) {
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
    }

    private fun startDualDeckBlend(
        outgoing: ExoPlayer,
        incoming: ExoPlayer,
        incomingIndex: Int,
        outId: String,
        inId: String,
        decision: CrossmixDecision,
        durationMs: Long,
    ) {
        phase = Phase.ARMING
        handedOff = false
        _isTransitioning.value = true

        val outF = featureStore?.get(outId)
        val inF = featureStore?.get(inId)
        val outBpm = outF?.bpm?.takeIf { it > 0f } ?: 120f
        blendBeatDelaySec = (60f / outBpm).coerceIn(0.25f, 1.2f)

        // Copy queue slice starting from incomingIndex so after role swap the queue continues seamlessly.
        val queueItems = buildList {
            for (i in incomingIndex until outgoing.mediaItemCount) {
                add(outgoing.getMediaItemAt(i))
            }
        }
        if (queueItems.isEmpty()) {
            phase = Phase.IDLE
            _isTransitioning.value = false
            return
        }

        val cueMs = inF?.mixInMs?.coerceAtLeast(0L) ?: 0L
        val incomingRate = if (outF != null && inF != null && outF.bpm > 0f && inF.bpm > 0f) {
            SmartMixScorer.computeMicroBeatSyncSpeed(outF.bpm, inF.bpm).coerceIn(0.94f, 1.06f)
        } else {
            1f
        }

        blendOutgoingPlayer = outgoing
        blendIncomingPlayer = incoming
        blendOutgoingFilter = activeFilterProvider()
        blendIncomingFilter = standbyFilterProvider()
        blendIncomingItem = queueItems.first()
        blendStartMs = System.currentTimeMillis()
        blendDurationMs = durationMs.coerceAtLeast(1_200L)
        _activeBlendDurationMs.value = blendDurationMs

        blendOutgoingFilter?.open()
        blendIncomingFilter?.open()

        incoming.stop()
        incoming.clearMediaItems()
        incoming.setMediaItems(queueItems, 0, cueMs)
        incoming.volume = 0f
        incoming.playbackParameters = PlaybackParameters(incomingRate)
        incoming.repeatMode = outgoing.repeatMode
        incoming.shuffleModeEnabled = outgoing.shuffleModeEnabled
        incoming.prepare()
        incoming.play()

        phase = Phase.FADING
    }

    private fun tickDualDeckFade() {
        val outgoing = blendOutgoingPlayer ?: run {
            abortDualDeckBlend()
            return
        }
        val incoming = blendIncomingPlayer ?: run {
            abortDualDeckBlend()
            return
        }
        val decision = activeDecision ?: CrossmixDecision(CrossmixStyle.SMOOTH_BLEND, "fallback", "default")
        val elapsed = (System.currentTimeMillis() - blendStartMs).coerceAtLeast(0L)
        val progress = (elapsed.toFloat() / blendDurationMs.toFloat()).coerceIn(0f, 1f)
        val frame = CrossmixPlanner.sampleLanes(decision.style, progress)
        val baseVol = playerVolume.value

        outgoing.volume = (baseVol * frame.outgoing.gain * frame.headroomTrim).coerceIn(0f, 1f)
        incoming.volume = (baseVol * frame.incoming.gain * frame.headroomTrim).coerceIn(0f, 1f)

        blendOutgoingFilter?.apply {
            setCutoffs(frame.outgoing.lowPassHz, frame.outgoing.highPassHz)
            setEq(frame.outgoing.lowDb, frame.outgoing.midDb, frame.outgoing.highDb)
            setHeadroomGain(frame.headroomTrim)
            if (frame.outgoing.echoSend > 0.01f) {
                setEcho(blendBeatDelaySec, frame.outgoing.echoSend, dry = frame.outgoing.gain.coerceIn(0f, 1f))
            } else {
                parkEcho()
            }
        }
        blendIncomingFilter?.apply {
            setCutoffs(frame.incoming.lowPassHz, frame.incoming.highPassHz)
            setEq(frame.incoming.lowDb, frame.incoming.midDb, frame.incoming.highDb)
            setHeadroomGain(frame.headroomTrim)
        }

        // Abort immediately if the standby deck hit a playback error before handoff,
        // keeping the active deck alive and letting normal playback advance cleanly.
        if (!handedOff && incoming.playerError != null) {
            abortDualDeckBlend()
            if (outgoing.hasNextMediaItem()) {
                outgoing.seekToNext()
            }
            return
        }

        // Role swap at equal-power midpoint (50%) ONLY once the incoming deck is truly ready.
        val incomingReady = incoming.playbackState == Player.STATE_READY || incoming.isPlaying
        if (!handedOff && progress >= 0.5f && incomingReady) {
            handedOff = true
            blendIncomingItem?.let { item ->
                MixDisplay.show(item) { incoming.currentPosition }
            }
            onDualDeckHandoff?.invoke(outgoing, incoming)
        }

        if (progress >= 1f) {
            if (handedOff) {
                finishDualDeckBlend()
            } else {
                // Incoming deck never reached STATE_READY in time: abort safely without swapping
                // to a dead deck and fall back to normal seekToNext().
                abortDualDeckBlend()
                if (outgoing.hasNextMediaItem()) {
                    outgoing.seekToNext()
                }
            }
        }
    }

    private fun finishDualDeckBlend() {
        val outgoing = blendOutgoingPlayer
        val incoming = blendIncomingPlayer
        outgoing?.apply {
            pause()
            stop()
            clearMediaItems()
            volume = 0f
            playbackParameters = PlaybackParameters.DEFAULT
        }
        incoming?.apply {
            volume = if (isMuted.value) 0f else playerVolume.value
            playbackParameters = PlaybackParameters.DEFAULT
        }
        blendOutgoingFilter?.resetImmediate()
        blendIncomingFilter?.resetImmediate()
        blendIncomingItem?.let { MixDisplay.clearIfShowing(it) } ?: MixDisplay.clear()

        blendOutgoingPlayer = null
        blendIncomingPlayer = null
        blendOutgoingFilter = null
        blendIncomingFilter = null
        blendIncomingItem = null
        activeDecisionForTrackId = null
        activeDecision = null
        handedOff = false
        phase = Phase.IDLE
        _isTransitioning.value = false
        _activeBlendDurationMs.value = 0L
        reorderedForTrackId = null
        if (player.isPlaying) {
            scheduleQueueAnalysis()
        }
    }

    private fun abortDualDeckBlend() {
        val outgoing = blendOutgoingPlayer
        val incoming = blendIncomingPlayer
        if (handedOff) {
            outgoing?.apply {
                pause()
                stop()
                clearMediaItems()
                volume = 0f
            }
            incoming?.apply {
                volume = if (isMuted.value) 0f else playerVolume.value
                playbackParameters = PlaybackParameters.DEFAULT
            }
        } else {
            incoming?.apply {
                pause()
                stop()
                clearMediaItems()
                volume = 0f
                playbackParameters = PlaybackParameters.DEFAULT
            }
            outgoing?.apply {
                volume = if (isMuted.value) 0f else playerVolume.value
            }
        }
        blendOutgoingFilter?.resetImmediate()
        blendIncomingFilter?.resetImmediate()
        MixDisplay.clear()
        blendOutgoingPlayer = null
        blendIncomingPlayer = null
        blendOutgoingFilter = null
        blendIncomingFilter = null
        blendIncomingItem = null
        handedOff = false
        phase = Phase.IDLE
        _isTransitioning.value = false
        _activeBlendDurationMs.value = 0L
    }

    private fun reorderBestNextIfEnabled() {
        val currentPlayer = player
        if (!settings.enabled || !pickBestNext || currentPlayer.shuffleModeEnabled) return
        val currentIdx = currentPlayer.currentMediaItemIndex
        val count = currentPlayer.mediaItemCount
        if (currentIdx !in 0 until count - 2) return
        val currentItem = currentPlayer.getMediaItemAt(currentIdx)
        if (currentItem.mediaId == reorderedForTrackId) return
        val currentFeatures = featureStore?.get(currentItem.mediaId) ?: return
        val currentArtist = currentItem.mediaMetadata.artist?.toString()

        var bestIdx = currentIdx + 1
        var bestScore = -1f
        val lookaheadEnd = (currentIdx + 8).coerceAtMost(count - 1)
        for (i in (currentIdx + 1)..lookaheadEnd) {
            val cand = currentPlayer.getMediaItemAt(i)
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
            currentPlayer.moveMediaItem(bestIdx, currentIdx + 1)
        }
    }

    private fun hasUnanalyzedUpcomingTracks(): Boolean {
        val currentPlayer = player
        val count = currentPlayer.mediaItemCount
        if (count == 0) return false
        val start = currentPlayer.currentMediaItemIndex.coerceAtLeast(0)
        for (i in start until count) {
            val id = currentPlayer.getMediaItemAt(i).mediaId
            if (id.isNotBlank() && id !in analyzedIds) return true
        }
        return false
    }

    private fun scheduleQueueAnalysis() {
        analysisJob?.cancel()
        val currentPlayer = player
        if (!settings.enabled || !currentPlayer.isPlaying) return
        val count = currentPlayer.mediaItemCount
        if (count == 0) {
            _analysisProgress.value = MixAnalysisProgress(dualDeckActive = isDualDeckEffective)
            return
        }
        val startIdx = currentPlayer.currentMediaItemIndex.coerceAtLeast(0)
        val orderedIds = buildList {
            for (i in startIdx until count) {
                val item = currentPlayer.getMediaItemAt(i)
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
        // Respect unified ML suite toggle across both Lyrics and AutoMix.
        if (!mlSuiteEnabled && !settings.enabled) return base
        val ctx = appContext ?: return base
        val pcm = decoded?.samples ?: return base
        if (pcm.isEmpty()) return base
        val sr = decoded.sampleRate.coerceAtLeast(8_000)

        var updated = base

        // 1. Beat This! — beat grid, downbeats, BPM & phrase-locked mix-in/mix-out anchors.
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

        // 2. Silero VAD — voice activity probability curve.
        var vadDensity: Float? = null
        if (NeuralVocalAligner.isModelDownloaded(ctx.filesDir)) {
            val _ = runCatching {
                val mono16k = resampleLinear(pcm, sr, 16_000)
                val probs = NeuralVocalAligner.scoreFrames16k(ctx.filesDir, mono16k)
                if (probs.isNotEmpty()) {
                    var sum = 0f
                    for (p in probs) sum += p
                    vadDensity = (sum / probs.size).coerceIn(0f, 1f)
                }
            }
        }

        // 3. Open-Unmix UMX-HQ — isolates singing vocals from dense drums/instruments.
        var umxDensity: Float? = null
        if (VocalSeparationEngine.isModelDownloaded(ctx.filesDir)) {
            val _ = runCatching {
                val mono44k = resampleLinear(pcm, sr, 44_100)
                val curve = VocalSeparationEngine.computeVocalCurve32ms(
                    filesDir = ctx.filesDir,
                    left44k = mono44k,
                    right44k = mono44k,
                    outputFrameMs = 32f,
                    maxChunks = 2,
                )
                if (curve.isNotEmpty()) {
                    var activeFrames = 0
                    for (v in curve) {
                        if (v >= 0.35f) activeFrames++
                    }
                    umxDensity = (activeFrames.toFloat() / curve.size.toFloat()).coerceIn(0f, 1f)
                }
            }
        }

        val combinedDensity = when {
            umxDensity != null && vadDensity != null -> (umxDensity * 0.65f + vadDensity * 0.35f).coerceIn(0f, 1f)
            umxDensity != null -> umxDensity
            vadDensity != null -> vadDensity
            else -> null
        }
        if (combinedDensity != null) {
            updated = updated.copy(vocalDensity = combinedDensity)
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
                abs(outF.bpm - inF.bpm) / outF.bpm <= 0.06f ||
                abs(outF.bpm - inF.bpm * 2f) / outF.bpm <= 0.06f ||
                abs(outF.bpm * 2f - inF.bpm) / (outF.bpm * 2f) <= 0.06f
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
        if (phase == Phase.FADING) {
            if (!isAuto) {
                abortDualDeckBlend()
            }
            return
        }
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
        // Single-deck low-RAM ramp-in fallback.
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
                val frame = CrossmixPlanner.sampleLanes(style, progress)
                player.volume = (playerVolume.value * frame.incoming.gain * frame.headroomTrim).coerceIn(0f, 1f)
                activeFilterProvider()?.apply {
                    setCutoffs(frame.incoming.lowPassHz, frame.incoming.highPassHz)
                    setEq(frame.incoming.lowDb, frame.incoming.midDb, frame.incoming.highDb)
                    setHeadroomGain(frame.headroomTrim)
                }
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
        abortDualDeckBlend()
        cancelAnalysis()
        isRampingOut = false
        _isTransitioning.value = false
        bassSwapProcessor?.setBassGain(1f)
        activeFilterProvider()?.resetImmediate()
        standbyFilterProvider()?.resetImmediate()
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
        activeFilterProvider()?.open()
    }
}
