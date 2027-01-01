package pushkar.chorus.music.playback

import android.content.Context
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM
import androidx.media3.common.Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM
import androidx.media3.common.Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.STATE_ENDED
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.extensions.currentMetadata
import pushkar.chorus.music.extensions.getCurrentQueueIndex
import pushkar.chorus.music.extensions.getQueueWindows
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.extensions.resolvedMetadata
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.extensions.togglePlayPause
import pushkar.chorus.music.models.MediaMetadata
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.MusicService.MusicBinder
import pushkar.chorus.music.playback.queues.Queue
import pushkar.chorus.music.ui.player.MusicVideoEngine
import pushkar.chorus.music.utils.isLocalMediaId
import pushkar.chorus.music.utils.reportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import pushkar.chorus.music.constants.SponsorBlockEnabledKey
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.data.SponsorBlockRepository
import pushkar.chorus.music.models.SponsorBlockSegment
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.Job
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

class PlayerConnection(
    val context: Context,
    binder: MusicBinder,
    val database: MusicDatabase,
    val scope: CoroutineScope,
) : Player.Listener {
    private companion object {
        private const val TAG = "PlayerConnection"
        private const val PLAYER_INIT_TIMEOUT_MS = 5000L
        private const val VIDEO_STREAM_CHECK_TIMEOUT_MS = 5_000L
        private const val VIDEO_COUNTERPART_LOOKUP_TIMEOUT_MS = 6_500L
        private const val VIDEO_SEARCH_TIMEOUT_MS = 4_000L
        private const val VIDEO_SWITCH_LOOKUP_TIMEOUT_MS = 12_000L
        private const val MAX_VIDEO_COUNTERPART_CANDIDATES = 3
    }

    private data class VideoLookupResult(val videoMetadata: MediaMetadata?)

    val service = binder.service
    private val playerReadinessFlow = service.isPlayerReady

    private fun getPlayerSafe(): ExoPlayer {
        return try {
            if (!playerReadinessFlow.value) {
                Timber.tag(TAG).w("Player accessed before service initialization complete; returning best-effort reference")
            }
            service.player
        } catch (e: UninitializedPropertyAccessException) {
            Timber.tag(TAG).e(e, "Fatal: player property accessed but not initialized")
            throw IllegalStateException("MusicService.player not initialized; possible race condition in service startup", e)
        }
    }

    val player: ExoPlayer
        get() = getPlayerSafe()

    private val isPlayerInitialized = MutableStateFlow(service.isPlayerReady.value)

    val playbackState: MutableStateFlow<Int>
    private val playWhenReady: MutableStateFlow<Boolean>
    val isPlayWhenReady: kotlinx.coroutines.flow.StateFlow<Boolean> get() = playWhenReady
    val isPlaying: kotlinx.coroutines.flow.StateFlow<Boolean>

    init {
        Timber.tag(TAG).d("PlayerConnection init: playerReady=${playerReadinessFlow.value}")

        val initialState = try {
            val initialPlayer = getPlayerSafe()
            Triple(initialPlayer.playbackState, initialPlayer.playWhenReady,
                   initialPlayer.playWhenReady && initialPlayer.playbackState != STATE_ENDED)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during PlayerConnection initialization, using defaults")
            Triple(Player.STATE_IDLE, false, false)
        }

        playbackState = MutableStateFlow(initialState.first)
        playWhenReady = MutableStateFlow(initialState.second)
        isPlaying = combine(playbackState, playWhenReady) { state, ready ->
            ready && state != STATE_ENDED
        }.stateIn(
            scope,
            SharingStarted.Lazily,
            initialState.third
        )

        scope.launch {
            playerReadinessFlow.collect { ready ->
                isPlayerInitialized.value = ready
                if (ready) {
                    Timber.tag(TAG).d("Service player initialization detected by PlayerConnection")
                }
            }
        }

        Timber.tag(TAG).d("PlayerConnection state flows initialized successfully")
    }

    val isEffectivelyPlaying = combine(
        isPlaying,
        service.castConnectionHandler?.isCasting ?: MutableStateFlow(false),
        service.castConnectionHandler?.castIsPlaying ?: MutableStateFlow(false)
    ) { localPlaying, isCasting, castPlaying ->
        if (isCasting) castPlaying else localPlaying
    }.stateIn(
        scope,
        SharingStarted.Lazily,
        player.playbackState != STATE_ENDED && player.playWhenReady
    )

    val mediaMetadata = MutableStateFlow(player.currentMetadata)
    val currentSong =
        mediaMetadata.flatMapLatest {
            database.song(it?.id)
        }
    val currentLyrics = mediaMetadata.flatMapLatest { mediaMetadata ->
        database.lyrics(mediaMetadata?.id)
    }
    val lyricsAvailability = combine(mediaMetadata, currentLyrics) { metadata, lyricsEntity ->
        when {
            metadata == null -> LyricsAvailability.Idle
            lyricsEntity == null -> LyricsAvailability.Checking
            lyricsEntity.lyrics == pushkar.chorus.music.db.entities.LyricsEntity.LYRICS_NOT_FOUND -> LyricsAvailability.Unavailable
            lyricsEntity.lyrics.isBlank() -> LyricsAvailability.Unavailable
            else -> {
                val syncLevel = pushkar.chorus.music.lyrics.LyricsSyncLevel.detect(lyricsEntity.lyrics)
                LyricsAvailability.Available(
                    isSynced = syncLevel != pushkar.chorus.music.lyrics.LyricsSyncLevel.PLAIN,
                    syncLevel = syncLevel
                )
            }
        }
    }.stateIn(scope, SharingStarted.Lazily, LyricsAvailability.Idle)
    val currentFormat =
        mediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    val queueTitle = MutableStateFlow<String?>(null)
    val queueWindows = MutableStateFlow<List<Timeline.Window>>(emptyList())
    val currentMediaItemIndex = MutableStateFlow(-1)
    val currentWindowIndex = MutableStateFlow(-1)

    val shuffleModeEnabled = MutableStateFlow(false)
    val repeatMode = MutableStateFlow(REPEAT_MODE_OFF)

    val canSkipPrevious = MutableStateFlow(true)
    val canSkipNext = MutableStateFlow(true)

    val error = MutableStateFlow<PlaybackException?>(null)
    val isMuted = service.isMuted

    val waitingForNetworkConnection = service.waitingForNetworkConnection

    var shouldBlockPlaybackChanges: (() -> Boolean)? = null

    @Volatile
    var allowInternalSync: Boolean = false

    var onSkipPrevious: (() -> Unit)? = null
    var onSkipNext: (() -> Unit)? = null

    private var attachedPlayer: Player? = null

    private val sponsorBlockRepository = SponsorBlockRepository()
    private var sponsorBlockJob: Job? = null
    private val sponsorBlockSegments = MutableStateFlow<List<SponsorBlockSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorBlockSegment>> = sponsorBlockSegments.asStateFlow()
    val isCrossmixTransitioning: StateFlow<Boolean> = service.isCrossmixTransitioning
    val activeBlendDurationMs: StateFlow<Long> = service.activeBlendDurationMs
    private var sponsorBlockAutoSkip = false

    init {
        try {

            scope.launch {
                service.playerFlow.collect { newPlayer ->
                    if (newPlayer != null && newPlayer != attachedPlayer) {
                        updateAttachedPlayer(newPlayer)
                    }
                }
            }

            if (attachedPlayer == null && service.isPlayerReady.value) {
                 updateAttachedPlayer(player)
            }

            Timber.tag(TAG).d("PlayerConnection flow observer registered")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to initialize PlayerConnection listener or state")

            throw e
        }
    }

    private fun updateAttachedPlayer(newPlayer: Player) {
        attachedPlayer?.removeListener(this)
        attachedPlayer = newPlayer
        newPlayer.addListener(this)

        playbackState.value = newPlayer.playbackState
        playWhenReady.value = newPlayer.playWhenReady
        mediaMetadata.value = newPlayer.currentMetadata
        error.value = newPlayer.playerError
        queueTitle.value = service.queueTitle
        queueWindows.value = newPlayer.getQueueWindows()
        currentWindowIndex.value = newPlayer.getCurrentQueueIndex()
        currentMediaItemIndex.value = newPlayer.currentMediaItemIndex
        shuffleModeEnabled.value = newPlayer.shuffleModeEnabled
        repeatMode.value = newPlayer.repeatMode

        Timber.tag(TAG).d("Attached to new player instance: $newPlayer")

        startSponsorBlockPolling()
    }

    private fun blockIfJamGuest(): Boolean {
        if (allowInternalSync) return false
        val isGuest = com.music.chorus.sync.ChorusSyncManager.ltState.value.role == pushkar.chorus.music.sync.LtRole.GUEST
        val hasDjPerm = pushkar.chorus.music.ui.components.JammingRoomPermissions.allowMembersDj.value ||
            pushkar.chorus.music.ui.components.JammingRoomPermissions.iAmDj.value
        if (isGuest && !hasDjPerm) {
            scope.launch(Dispatchers.Main) {
                Toast.makeText(
                    context,
                    "🎧 You're in a Jam! Ask the host for DJ permissions to play songs.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
            return true
        }
        return false
    }

    fun playQueue(queue: Queue) {
        if (blockIfJamGuest()) return
        if (!playerReadinessFlow.value) {
            Timber.tag(TAG).w("playQueue called before player ready; delegating to service")
        }
        try {
            service.playQueue(queue)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in playQueue")
            throw e
        }
    }

    fun prewarmTracks(mediaIds: List<String>) {
        if (!playerReadinessFlow.value || mediaIds.isEmpty()) return
        val _ = runCatching { service.prewarmCandidateTracks(mediaIds) }
    }

    fun startRadioSeamlessly() {
        if (blockIfJamGuest()) return

        if (shouldBlockPlaybackChanges?.invoke() == true) {
            Timber.tag("PlayerConnection").d("startRadioSeamlessly blocked")
            return
        }
        if (!playerReadinessFlow.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player ready; delegating to service")
        }
        try {
            service.startRadioSeamlessly()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in startRadioSeamlessly")
            throw e
        }
    }

    fun playNext(item: MediaItem) = playNext(listOf(item))

    fun playNext(items: List<MediaItem>) {
        if (blockIfJamGuest()) return

        if (!allowInternalSync && shouldBlockPlaybackChanges?.invoke() == true) {
            Timber.tag("PlayerConnection").d("playNext blocked")
            return
        }
        try {
            service.playNext(items)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in playNext")
            throw e
        }
    }

    fun addToQueue(item: MediaItem) = addToQueue(listOf(item))

    fun addToQueue(items: List<MediaItem>) {
        if (blockIfJamGuest()) return

        if (!allowInternalSync && shouldBlockPlaybackChanges?.invoke() == true) {
            Timber.tag("PlayerConnection").d("addToQueue blocked")
            return
        }
        try {
            service.addToQueue(items)
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in addToQueue")
            throw e
        }
    }

    fun toggleLike() {
        try {
            service.toggleLike()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in toggleLike")
        }
    }

    fun toggleMute() {
        service.toggleMute()
    }

    fun setMuted(muted: Boolean) {
        service.setMuted(muted)
    }

    fun toggleLibrary() {
        try {
            service.toggleLibrary()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in toggleLibrary")
        }
    }

    fun togglePlayPause() {
        if (blockIfJamGuest()) return
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                if (castHandler.castIsPlaying.value) {
                    castHandler.pause()
                } else {
                    castHandler.play()
                }
            } else {
                player.togglePlayPause()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in togglePlayPause")
        }
    }

    fun play() {
        if (blockIfJamGuest()) return
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.play()
            } else {
                if (player.playbackState == Player.STATE_IDLE) {
                    player.prepare()
                }
                player.playWhenReady = true
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in play")
        }
    }

    fun pause() {
        if (blockIfJamGuest()) return
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.pause()
            } else {
                player.playWhenReady = false
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in pause")
        }
    }

    fun seekTo(position: Long) {
        if (blockIfJamGuest()) return
        try {
            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.seekTo(position)
            } else {
                player.seekTo(position)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekTo")
        }
    }

    fun seekToNext() {
        if (blockIfJamGuest()) return
        try {

            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.skipToNext()
                return
            }
            player.seekToNext()
            if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                player.prepare()
            }
            player.playWhenReady = true
            onSkipNext?.invoke()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekToNext")
        }
    }

    var onRestartSong: (() -> Unit)? = null

    fun seekToPrevious() {
        if (blockIfJamGuest()) return
        try {

            val castHandler = service.castConnectionHandler
            if (castHandler?.isCasting?.value == true) {
                castHandler.skipToPrevious()
                return
            }

            if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) {
                player.seekTo(0)
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.prepare()
                }
                player.playWhenReady = true
                onRestartSong?.invoke()
            } else {

                player.seekToPreviousMediaItem()
                if (player.playbackState == Player.STATE_IDLE || player.playbackState == Player.STATE_ENDED) {
                    player.prepare()
                }
                player.playWhenReady = true
                onSkipPrevious?.invoke()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error in seekToPrevious")
        }
    }

    override fun onPlaybackStateChanged(state: Int) {
        playbackState.value = state
        error.value = if (state == Player.STATE_READY && player.playerError == null) null else player.playerError
    }

    override fun onPlayWhenReadyChanged(
        newPlayWhenReady: Boolean,
        reason: Int,
    ) {
        playWhenReady.value = newPlayWhenReady
        if (newPlayWhenReady && player.playerError == null) {
            error.value = null
        }
    }

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        mediaMetadata.value = mediaItem?.resolvedMetadata()
        if (player.playerError == null) {
            error.value = null
        }
        currentMediaItemIndex.value = player.currentMediaItemIndex
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onTimelineChanged(
        timeline: Timeline,
        reason: Int,
    ) {
        queueWindows.value = player.getQueueWindows()
        queueTitle.value = service.queueTitle
        currentMediaItemIndex.value = player.currentMediaItemIndex
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onShuffleModeEnabledChanged(enabled: Boolean) {
        shuffleModeEnabled.value = enabled
        queueWindows.value = player.getQueueWindows()
        currentWindowIndex.value = player.getCurrentQueueIndex()
        updateCanSkipPreviousAndNext()
    }

    override fun onRepeatModeChanged(mode: Int) {
        repeatMode.value = mode
        updateCanSkipPreviousAndNext()
    }

    override fun onPlayerErrorChanged(playbackError: PlaybackException?) {
        if (playbackError != null) {
            reportException(playbackError)
        }
        error.value = playbackError
    }

    private fun updateCanSkipPreviousAndNext() {
        if (!player.currentTimeline.isEmpty && player.currentMediaItemIndex != androidx.media3.common.C.INDEX_UNSET && player.currentMediaItemIndex >= 0 && player.currentMediaItemIndex < player.currentTimeline.windowCount) {
            val window =
                player.currentTimeline.getWindow(player.currentMediaItemIndex, Timeline.Window())
            canSkipPrevious.value = player.isCommandAvailable(COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM) ||
                    !window.isLive ||
                    player.isCommandAvailable(COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            canSkipNext.value = window.isLive &&
                    window.isDynamic ||
                    player.isCommandAvailable(COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
        } else {
            canSkipPrevious.value = false
            canSkipNext.value = false
        }
    }

    private fun startSponsorBlockPolling() {
        sponsorBlockJob?.cancel()
        sponsorBlockJob = scope.launch {
            val sponsorBlockEnabledFlow = context.dataStore.data
                .map { it[SponsorBlockEnabledKey] ?: false }
                .distinctUntilChanged()

            val cantusCoreEnabledFlow = context.dataStore.data
                .map { prefs ->
                    (prefs[pushkar.chorus.music.constants.NeuralForcedAlignmentKey] ?: true) &&
                        (prefs[pushkar.chorus.music.constants.VocalSeparationModelEnabledKey] ?: true) &&
                        (prefs[pushkar.chorus.music.constants.BeatTrackerModelEnabledKey] ?: true)
                }
                .distinctUntilChanged()

            launch {
                combine(
                    mediaMetadata,
                    sponsorBlockEnabledFlow,
                    MusicVideoEngine.manualVideoIds,
                    cantusCoreEnabledFlow,
                ) { metadata, enabled, manualVideos, cantusEnabled ->
                    listOf(metadata, enabled, manualVideos, cantusEnabled)
                }.collect { values ->
                    val metadata = values[0] as? pushkar.chorus.music.models.MediaMetadata
                    val enabled = values[1] as Boolean
                    @Suppress("UNCHECKED_CAST")
                    val manualVideos = values[2] as Set<String>
                    val cantusEnabled = values[3] as Boolean
                    // Auto-skip strictly obeys the SponsorBlock toggle; Cantus still receives
                    // segment metadata when SponsorBlock / Silence Skip are OFF.
                    sponsorBlockAutoSkip = enabled
                    val isVideoTrack = metadata != null && (metadata.isVideoSong || metadata.id in manualVideos)
                    if (metadata != null && (enabled || isVideoTrack || cantusEnabled)) {
                        val videoId = if (metadata.id in manualVideos) {
                            MusicVideoEngine.resolvedVideoId(metadata.id)
                        } else {
                            metadata.id
                        }
                        sponsorBlockSegments.value = sponsorBlockRepository.getSkipSegments(videoId)
                    } else {
                        sponsorBlockSegments.value = emptyList()
                    }
                }
            }

            launch {
                combine(sponsorBlockEnabledFlow, isPlaying) { enabled, playing -> enabled && playing }
                    .distinctUntilChanged()
                    .collectLatest { active ->
                        if (!active) return@collectLatest
                        while (isActive) {
                            val currentSegments = sponsorBlockSegments.value
                            if (currentSegments.isNotEmpty() && sponsorBlockAutoSkip) {
                                val currentPosSec = player.currentPosition / 1000f
                                for (segment in currentSegments) {
                                    if (segment.segment.size < 2) continue
                                    if (currentPosSec >= segment.segment[0] && currentPosSec < segment.segment[1]) {
                                        Timber.d("SponsorBlock: skipping segment ${segment.category} from ${segment.segment[0]} to ${segment.segment[1]}")
                                        val rawTargetMs = (segment.segment[1] * 1000).toLong().coerceAtLeast(0L)
                                        val dur = player.duration
                                        val targetMs = if (dur > 0L && dur != androidx.media3.common.C.TIME_UNSET) rawTargetMs.coerceAtMost(dur) else rawTargetMs
                                        player.seekTo(targetMs)
                                        break
                                    }
                                }
                            }
                            delay(500)
                        }
                    }
            }
        }
    }

    private val audioCounterparts = ConcurrentHashMap<String, MediaMetadata>()
    private val videoCounterparts = ConcurrentHashMap<String, MediaMetadata>()
    private val videoStreamOffsets = ConcurrentHashMap<String, Long>()
    private var switchingVideoMode = false

    private val _isSwitchingVideo = MutableStateFlow(false)
    val isSwitchingVideo: StateFlow<Boolean> = _isSwitchingVideo.asStateFlow()

    fun audioCounterpartOf(videoId: String): MediaMetadata? = audioCounterparts[videoId]

    private suspend fun computeStreamOffsetMs(
        audioMeta: MediaMetadata,
        videoMeta: MediaMetadata,
        toVideo: Boolean,
    ): Long {
        val key = "${audioMeta.id}->${videoMeta.id}"
        videoStreamOffsets[key]?.let { cached ->
            return if (toVideo) cached else -cached
        }
        val sbIntroMs = runCatching {
            sponsorBlockRepository.getSkipSegments(videoMeta.id)
                .filter { (it.category == "music_offtopic" || it.category == "intro") && it.segment.size >= 2 && it.segment[0] < 15f }
                .maxOfOrNull { (it.segment[1] * 1000f).toLong() }
        }.getOrNull()?.takeIf { it > 0L }

        val audioSbIntroMs = if (sbIntroMs != null) {
            runCatching {
                sponsorBlockRepository.getSkipSegments(audioMeta.id)
                    .filter { (it.category == "music_offtopic" || it.category == "intro") && it.segment.size >= 2 && it.segment[0] < 15f }
                    .maxOfOrNull { (it.segment[1] * 1000f).toLong() }
            }.getOrNull() ?: 0L
        } else 0L

        val offsetMs = when {
            sbIntroMs != null -> (sbIntroMs - audioSbIntroMs).coerceIn(-45_000L, 60_000L)
            // Never guess an intro offset from total duration delta: a longer video
            // usually has an outro/credits, so adding deltaSec jumps audio forward!
            else -> 0L
        }
        videoStreamOffsets[key] = offsetMs
        return if (toVideo) offsetMs else -offsetMs
    }

    private suspend fun seamlessSwapMediaItem(
        expectedCurrentId: String,
        targetMeta: MediaMetadata,
        enableVideo: Boolean,
        offsetMs: Long = 0L,
    ) {
        val index = player.currentMediaItemIndex
        if (index !in 0 until player.mediaItemCount || player.currentMediaItem?.mediaId != expectedCurrentId) {
            return
        }
        val originalVolume = player.volume.coerceIn(0f, 1f)
        try {
            // Smooth ChorusMotion.EaseGlide-shaped fade-out right at swap (no dead silence gap).
            val fadeSteps = 4
            for (step in (fadeSteps - 1) downTo 1) {
                val t = step.toFloat() / fadeSteps.toFloat()
                player.volume = originalVolume * pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide.transform(t)
                delay(6L)
            }
            if (player.currentMediaItem?.mediaId != expectedCurrentId) return
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex !in 0 until player.mediaItemCount) return
            val rawPos = player.currentPosition.coerceAtLeast(0L)
            val shiftedPos = (rawPos + offsetMs).coerceAtLeast(0L)
            val targetPos = if (targetMeta.duration > 0) {
                shiftedPos.coerceAtMost((targetMeta.duration * 1000L - 500L).coerceAtLeast(0L))
            } else {
                shiftedPos
            }
            val wasPlaying = player.playWhenReady
            player.replaceMediaItem(currentIndex, targetMeta.toMediaItem())
            player.seekTo(currentIndex, targetPos)
            player.playWhenReady = wasPlaying
            if (enableVideo) {
                MusicVideoEngine.allowVideo(targetMeta.id)
            } else {
                // Disallow video only AFTER swapping so the video album art never flashes first
                MusicVideoEngine.disallowVideo(expectedCurrentId)
            }
            // Wait tightly for the pre-warmed audio stream to become ready before ramping back up
            var waited = 0L
            while (waited < 600L && player.playbackState == Player.STATE_BUFFERING) {
                delay(8L)
                waited += 8L
            }
            for (step in 1..fadeSteps) {
                val t = step.toFloat() / fadeSteps.toFloat()
                player.volume = originalVolume * pushkar.chorus.music.ui.theme.ChorusMotion.EaseGlide.transform(t)
                delay(8L)
            }
        } finally {
            player.volume = originalVolume
        }
    }

    private suspend fun hasPlayableVideoStream(videoId: String): Boolean {
        return try {
            withTimeoutOrNull(VIDEO_STREAM_CHECK_TIMEOUT_MS) {
                MusicVideoEngine.prewarmVideoStream(videoId)
            } ?: false
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Timber.tag(TAG).w(error, "Video stream probe failed")
            false
        }
    }

    private suspend fun resolvePlayableVideoCounterpart(
        source: MediaMetadata,
    ): MediaMetadata? {
        val counterpartResult = withTimeoutOrNull(VIDEO_COUNTERPART_LOOKUP_TIMEOUT_MS) {
            YouTube.resolveCounterpart(source.id, wantAudio = false)
        }
        val counterpart = counterpartResult?.getOrNull()
        if (counterpartResult == null) {
            Timber.tag(TAG).w("Video counterpart lookup timed out")
        } else {
            counterpartResult.exceptionOrNull()?.let {
                Timber.tag(TAG).w(it, "Video counterpart lookup failed")
            }
        }

        if (
            counterpart != null &&
            counterpart.id != source.id &&
            MusicVideoMatcher.isAcceptableCounterpart(counterpart, source)
        ) {
            return counterpart.toMediaMetadata()
        }

        val queries = MusicVideoMatcher.buildSearchQueries(source)
        for (query in queries) {
            val searchResult = withTimeoutOrNull(VIDEO_SEARCH_TIMEOUT_MS) {
                YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO)
            }
            if (searchResult == null) {
                Timber.tag(TAG).w("Music video search timed out for query: $query")
                continue
            }
            val items = searchResult.getOrNull()?.items.orEmpty()
            val bestCandidate = items
                .filterIsInstance<SongItem>()
                .filter { it.id != source.id && it.id != counterpart?.id }
                .map { it to MusicVideoMatcher.scoreCandidate(it, source) }
                .filter { (_, score) -> score >= MusicVideoMatcher.MIN_ACCEPT_SCORE }
                .maxByOrNull { (_, score) -> score }
                ?.first

            if (bestCandidate != null) {
                return bestCandidate.toMediaMetadata()
            }
        }

        // Fallback: check general searchSummary (Top Result / Videos shelf)
        val primaryQuery = queries.firstOrNull() ?: return null
        val summaryResult = withTimeoutOrNull(VIDEO_SEARCH_TIMEOUT_MS) {
            YouTube.searchSummary(primaryQuery)
        }
        val summaryCandidate = summaryResult?.getOrNull()?.summaries
            .orEmpty()
            .flatMap { it.items }
            .filterIsInstance<SongItem>()
            .filter {
                it.id != source.id &&
                    it.id != counterpart?.id &&
                    it.musicVideoType == com.music.innertube.models.WatchEndpoint.WatchEndpointMusicSupportedConfigs.WatchEndpointMusicConfig.MUSIC_VIDEO_TYPE_OMV
            }
            .map { it to MusicVideoMatcher.scoreCandidate(it, source) }
            .filter { (_, score) -> score >= MusicVideoMatcher.MIN_ACCEPT_SCORE }
            .maxByOrNull { (_, score) -> score }
            ?.first

        return summaryCandidate?.toMediaMetadata()
    }

    private suspend fun resolvePlayableAudioCounterpart(
        source: MediaMetadata,
    ): MediaMetadata? {
        val counterpartResult = withTimeoutOrNull(VIDEO_COUNTERPART_LOOKUP_TIMEOUT_MS) {
            YouTube.resolveCounterpart(source.id, wantAudio = true)
        }
        val counterpart = counterpartResult?.getOrNull()
        if (
            counterpart != null &&
            counterpart.id != source.id &&
            MusicVideoMatcher.isAcceptableAudioCounterpart(counterpart, source)
        ) {
            return counterpart.toMediaMetadata()
        }

        // Fallback: search official album audio songs (FILTER_SONG) so switching Video -> Audio
        // always lands on the real album track & album art instead of keeping the video item.
        val queries = MusicVideoMatcher.buildAudioSearchQueries(source)
        for (query in queries) {
            val searchResult = withTimeoutOrNull(VIDEO_SEARCH_TIMEOUT_MS) {
                YouTube.search(query, YouTube.SearchFilter.FILTER_SONG)
            } ?: continue
            val items = searchResult.getOrNull()?.items.orEmpty()
            val bestAudio = items
                .filterIsInstance<SongItem>()
                .filter { it.id != source.id }
                .map { it to MusicVideoMatcher.scoreAudioCandidate(it, source) }
                .filter { (_, score) -> score >= MusicVideoMatcher.MIN_ACCEPT_SCORE }
                .maxByOrNull { (_, score) -> score }
                ?.first
            if (bestAudio != null) {
                return bestAudio.toMediaMetadata()
            }
        }
        return null
    }

    fun switchToVideo() {
        val currentMeta = mediaMetadata.value ?: return
        val currentId = currentMeta.id
        if (currentId.isLocalMediaId()) {
            Toast.makeText(context, "Not available for local files", Toast.LENGTH_SHORT).show()
            return
        }
        if (currentMeta.isVideoSong) {
            MusicVideoEngine.allowVideo(currentId)
            return
        }
        if (switchingVideoMode) return
        switchingVideoMode = true
        _isSwitchingVideo.value = true
        scope.launch {
            try {
                val cachedVideo = videoCounterparts[currentId]
                val lookupResult = if (cachedVideo != null) {
                    VideoLookupResult(cachedVideo)
                } else {
                    withTimeoutOrNull(VIDEO_SWITCH_LOOKUP_TIMEOUT_MS) {
                        VideoLookupResult(
                            withContext(Dispatchers.IO) {
                                resolvePlayableVideoCounterpart(currentMeta)
                            }
                        )
                    }
                }
                if (lookupResult == null) {
                    Timber.tag(TAG).w("Music video lookup exceeded its time limit")
                    return@launch
                }
                val videoMeta = lookupResult.videoMetadata

                if (player.currentMediaItem?.mediaId != currentId) return@launch

                if (videoMeta != null && videoMeta.id != currentId) {
                    // Pre-warm BOTH audio and video streams concurrently BEFORE touching playback
                    // so there is zero audio cutout when swapping to the video version.
                    val offsetMs = withContext(Dispatchers.IO) {
                        val videoWarm = async { runCatching { MusicVideoEngine.prewarmVideoStream(videoMeta.id) } }
                        val audioWarm = async { service.prewarmAudioStream(videoMeta.id) }
                        val offsetAsync = async {
                            computeStreamOffsetMs(
                                audioMeta = currentMeta,
                                videoMeta = videoMeta,
                                toVideo = true,
                            )
                        }
                        audioWarm.await()
                        videoWarm.await()
                        offsetAsync.await()
                    }
                    if (player.currentMediaItem?.mediaId != currentId) return@launch
                    audioCounterparts[videoMeta.id] = currentMeta
                    videoCounterparts[currentId] = videoMeta
                    seamlessSwapMediaItem(
                        expectedCurrentId = currentId,
                        targetMeta = videoMeta,
                        enableVideo = true,
                        offsetMs = offsetMs,
                    )
                    return@launch
                }

                // Fallback: if no distinct counterpart was found, check if the current track itself has video
                val hasDirectVideo = withContext(Dispatchers.IO) {
                    hasPlayableVideoStream(currentId)
                }
                if (player.currentMediaItem?.mediaId != currentId) return@launch
                if (hasDirectVideo) {
                    MusicVideoEngine.allowVideo(currentId)
                    return@launch
                }

                Timber.tag(TAG).d("No video version available for $currentId")
            } finally {
                switchingVideoMode = false
                _isSwitchingVideo.value = false
            }
        }
    }

    fun switchToAudioOnly() {
        val currentMeta = mediaMetadata.value ?: return
        val currentId = currentMeta.id
        if (switchingVideoMode || currentId.isLocalMediaId()) {
            MusicVideoEngine.disallowVideo(currentId)
            return
        }
        switchingVideoMode = true
        _isSwitchingVideo.value = true
        scope.launch {
            try {
                val audioMeta = audioCounterparts[currentId] ?: withContext(Dispatchers.IO) {
                    resolvePlayableAudioCounterpart(currentMeta)
                }
                if (audioMeta != null && audioMeta.id != currentId) {
                    val streamOffsetMs = withContext(Dispatchers.IO) {
                        val audioWarm = async { service.prewarmAudioStream(audioMeta.id) }
                        val offsetAsync = async {
                            computeStreamOffsetMs(audioMeta = audioMeta, videoMeta = currentMeta, toVideo = false)
                        }
                        audioWarm.await()
                        offsetAsync.await()
                    }
                    if (player.currentMediaItem?.mediaId == currentId) {
                        videoCounterparts[audioMeta.id] = currentMeta
                        seamlessSwapMediaItem(
                            expectedCurrentId = currentId,
                            targetMeta = audioMeta,
                            enableVideo = false,
                            offsetMs = streamOffsetMs,
                        )
                    }
                } else {
                    // No distinct audio counterpart: fall back to hiding video on current item
                    MusicVideoEngine.disallowVideo(currentId)
                }
            } finally {
                switchingVideoMode = false
                _isSwitchingVideo.value = false
            }
        }
    }

    fun dispose() {
        try {
            sponsorBlockJob?.cancel()
            attachedPlayer?.removeListener(this)
            attachedPlayer = null
            Timber.tag(TAG).d("PlayerConnection disposed successfully")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during PlayerConnection disposal")
        }
    }
}

sealed interface LyricsAvailability {
    data object Idle : LyricsAvailability
    data object Checking : LyricsAvailability
    data class Available(val isSynced: Boolean, val syncLevel: pushkar.chorus.music.lyrics.LyricsSyncLevel) : LyricsAvailability
    data object Unavailable : LyricsAvailability
}

