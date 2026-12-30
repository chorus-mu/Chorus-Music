package pushkar.chorus.music.playback

import android.app.ActivityManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.pm.ServiceInfo
import androidx.core.app.ServiceCompat
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.SQLException
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.DefaultAudioTrackBufferSizeProvider
import androidx.media3.exoplayer.audio.SilenceSkippingAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import pushkar.chorus.music.chorusmusic.updater.downloadmanager.ChorusNotificationProvider
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import com.music.innertube.YouTube
import com.music.innertube.models.SongItem
import com.music.innertube.models.WatchEndpoint
import pushkar.chorus.music.MainActivity
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.screens.lockscreen.LockscreenActivity
import pushkar.chorus.music.constants.AudioNormalizationKey
import pushkar.chorus.music.constants.AudioOffload
import pushkar.chorus.music.constants.AudioQualityKey
import pushkar.chorus.music.constants.AutoLoadMoreKey
import pushkar.chorus.music.constants.AutoSkipNextOnErrorKey
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import pushkar.chorus.music.constants.DiscordActivityNameKey
import pushkar.chorus.music.constants.DiscordActivityTypeKey
import pushkar.chorus.music.constants.DiscordTokenKey
import pushkar.chorus.music.constants.EnableDiscordRPCKey
import pushkar.chorus.music.constants.EnableLastFMScrobblingKey
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.LastFMSessionKey
import pushkar.chorus.music.constants.LastFMUseNowPlaying
import pushkar.chorus.music.constants.LastFMUseSendLikes
import pushkar.chorus.music.constants.MediaSessionConstants.CommandToggleLike
import pushkar.chorus.music.constants.MediaSessionConstants.CommandToggleRepeatMode
import pushkar.chorus.music.constants.MediaSessionConstants.CommandToggleShuffle
import pushkar.chorus.music.constants.MediaSessionConstants.CommandToggleStartRadio
import pushkar.chorus.music.constants.PauseListenHistoryKey
import pushkar.chorus.music.constants.PauseOnMute
import pushkar.chorus.music.constants.PersistentQueueKey
import pushkar.chorus.music.constants.PersistentShuffleAcrossQueuesKey
import pushkar.chorus.music.constants.PlayerVolumeKey

import pushkar.chorus.music.constants.RememberShuffleAndRepeatKey
import pushkar.chorus.music.constants.RepeatModeKey
import pushkar.chorus.music.constants.ResumeOnBluetoothConnectKey
import pushkar.chorus.music.constants.ScrobbleDelayPercentKey
import pushkar.chorus.music.constants.ScrobbleDelaySecondsKey
import pushkar.chorus.music.constants.ScrobbleMinSongDurationKey
import pushkar.chorus.music.constants.ShowLyricsKey
import pushkar.chorus.music.constants.ShuffleModeKey
import pushkar.chorus.music.constants.ShufflePlaylistFirstKey
import pushkar.chorus.music.constants.StopMusicOnTaskClearKey
import pushkar.chorus.music.constants.PreloadLyricsEnabledKey
import pushkar.chorus.music.constants.PreloadQueueDepthKey
import pushkar.chorus.music.constants.SimilarContent
import pushkar.chorus.music.constants.SkipSilenceInstantKey
import pushkar.chorus.music.constants.SkipSilenceKey
import pushkar.chorus.music.constants.IpVersionKey
import com.music.innertube.SharedHttpClient
import com.music.innertube.models.IpVersion
import okhttp3.Dns
import java.net.InetAddress
import java.net.Inet4Address
import java.net.Inet6Address
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Event
import pushkar.chorus.music.db.entities.FormatEntity
import pushkar.chorus.music.db.entities.LyricsEntity
import pushkar.chorus.music.db.entities.RelatedSongMap
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.di.DownloadCache
import pushkar.chorus.music.di.PlayerCache
import pushkar.chorus.music.eq.AudioLabController
import pushkar.chorus.music.eq.EqualizerService
import pushkar.chorus.music.eq.audio.CustomEqualizerAudioProcessor
import pushkar.chorus.music.eq.audio.Spatial360AudioProcessor
import pushkar.chorus.music.eq.audio.SpatialReverbAudioProcessor
import pushkar.chorus.music.eq.audio.StereoWidenerAudioProcessor
import pushkar.chorus.music.eq.data.EQProfileRepository
import pushkar.chorus.music.extensions.SilentHandler
import pushkar.chorus.music.extensions.collect
import pushkar.chorus.music.extensions.collectLatest
import pushkar.chorus.music.extensions.currentMetadata
import pushkar.chorus.music.extensions.findNextMediaItemById
import pushkar.chorus.music.extensions.mediaItems
import pushkar.chorus.music.extensions.metadata
import pushkar.chorus.music.extensions.setOffloadEnabled
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.extensions.toPersistQueue
import pushkar.chorus.music.extensions.toQueue
import pushkar.chorus.music.lyrics.LyricsHelper
import pushkar.chorus.music.models.PersistPlayerState
import pushkar.chorus.music.models.PersistQueue
import pushkar.chorus.music.models.toMediaMetadata
import pushkar.chorus.music.playback.audio.SilenceDetectorAudioProcessor
import pushkar.chorus.music.playback.queues.EmptyQueue
import pushkar.chorus.music.playback.queues.Queue
import pushkar.chorus.music.playback.queues.YouTubeQueue
import pushkar.chorus.music.playback.queues.filterExplicit
import pushkar.chorus.music.playback.queues.filterVideoSongs
import pushkar.chorus.music.utils.CoilBitmapLoader
import pushkar.chorus.music.ui.screens.settings.DiscordPresenceManager
import pushkar.chorus.music.utils.NetworkConnectivityObserver
import pushkar.chorus.music.utils.ScrobbleManager
import pushkar.chorus.music.utils.SyncUtils
import pushkar.chorus.music.utils.YTPlayerUtils
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import pushkar.chorus.music.widget.ChorusMusicWidgetManager
import pushkar.chorus.music.widget.MusicWidgetReceiver
import pushkar.chorus.music.widget.PlaylistWidgetReceiver
import pushkar.chorus.music.widget.TurntableWidgetReceiver
import dagger.hilt.android.AndroidEntryPoint
import pushkar.chorus.music.utils.isLocalMediaId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.time.LocalDateTime
import javax.inject.Inject
import kotlin.coroutines.coroutineContext
import kotlin.time.Duration.Companion.seconds

private const val INSTANT_SILENCE_SKIP_STEP_MS = 15_000L
private const val INSTANT_SILENCE_SKIP_SETTLE_MS = 350L

@OptIn(FlowPreview::class)
@androidx.annotation.OptIn(UnstableApi::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var lyricsHelper: LyricsHelper

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    @Inject
    lateinit var equalizerService: EqualizerService

    @Inject
    lateinit var eqProfileRepository: EQProfileRepository

    @Inject
    lateinit var widgetManager: ChorusMusicWidgetManager

    @Inject
    lateinit var offlineBundleManager: OfflineBundleManager

    @Inject
    lateinit var cacheChangeBus: CacheChangeBus

    @Inject
    lateinit var cacheQualityStore: CacheQualityStore

    @Inject
    lateinit var smartCacheEvictor: SmartCacheEvictor

    @Inject
    lateinit var audioCacheVersionManager: AudioCacheVersionManager

    @Inject
    lateinit var mixFeatureStore: pushkar.chorus.music.playback.mix.MixFeatureStore

    private var lockscreenPlayerManager: LockscreenPlayerManager? = null
    private var internalControllerFuture: ListenableFuture<MediaController>? = null
    private var isMediaSessionReleased = false

    private lateinit var audioManager: AudioManager
    private var wifiLock: android.net.wifi.WifiManager.WifiLock? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var lastAudioFocusState = AudioManager.AUDIOFOCUS_NONE
    private var wasPlayingBeforeAudioFocusLoss = false
    private var hasAudioFocus = false
    private var reentrantFocusGain = false
    private var wasPlayingBeforeVolumeMute = false
    private var isPausedByVolumeMute = false
    var preferredDeviceId: Int? = null
        private set

    private var scope = CoroutineScope(Dispatchers.Main) + Job()

    private val binder = MusicBinder()

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection = MutableStateFlow(false)
    private val isNetworkConnected = MutableStateFlow(false)

    private lateinit var audioQuality: pushkar.chorus.music.constants.AudioQuality
    private lateinit var ipVersion: IpVersion

    private var currentQueue: Queue = EmptyQueue
    private var playQueueJob: Job? = null
    var queueTitle: String? = null

    val currentMediaMetadata = MutableStateFlow<pushkar.chorus.music.models.MediaMetadata?>(null)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }

    lateinit var playerVolume: MutableStateFlow<Float>
    private var crossmixController: CrossmixController? = null
    private var resumeRampJob: Job? = null
    private val bassSwapProcessor = pushkar.chorus.music.playback.mix.BassSwapAudioProcessor()
    private val deckATransitionFilter = pushkar.chorus.music.playback.mix.TransitionFilterProcessor()
    private val deckBTransitionFilter = pushkar.chorus.music.playback.mix.TransitionFilterProcessor()
    private var activeTransitionFilter: pushkar.chorus.music.playback.mix.TransitionFilterProcessor = deckATransitionFilter
    private var standbyTransitionFilter: pushkar.chorus.music.playback.mix.TransitionFilterProcessor = deckBTransitionFilter
    private var standbyPlayer: ExoPlayer? = null
    private val isLowRamDevice: Boolean by lazy {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        am?.isLowRamDevice == true
    }
    val mixAnalysisProgress: kotlinx.coroutines.flow.StateFlow<MixAnalysisProgress>
        get() = crossmixController?.analysisProgress
            ?: kotlinx.coroutines.flow.MutableStateFlow(MixAnalysisProgress())
    val isCrossmixTransitioning: kotlinx.coroutines.flow.StateFlow<Boolean>
        get() = crossmixController?.isTransitioning
            ?: kotlinx.coroutines.flow.MutableStateFlow(false)
    val activeBlendDurationMs: kotlinx.coroutines.flow.StateFlow<Long>
        get() = crossmixController?.activeBlendDurationMs
            ?: kotlinx.coroutines.flow.MutableStateFlow(0L)
    val isMuted = MutableStateFlow(false)

    private fun restorePlayerVolume(volume: Float): Float =
        if (volume.isNaN() || volume <= 0f) 1f else volume.coerceAtMost(1f)

    fun toggleMute() {
        val newMutedState = !isMuted.value
        isMuted.value = newMutedState

        player.volume = if (newMutedState) 0f else playerVolume.value
    }

    fun setMuted(muted: Boolean) {
        isMuted.value = muted

        player.volume = if (muted) 0f else playerVolume.value
    }

    private var voiceDuckJob: kotlinx.coroutines.Job? = null
    private var isVoiceDucking: Boolean = false

    fun setVoiceDucking(active: Boolean) {
        if (isVoiceDucking == active) return
        isVoiceDucking = active
        voiceDuckJob?.cancel()
        if (isMuted.value) return
        val baseVol = restorePlayerVolume(playerVolume.value)
        val targetVol = if (active) baseVol * 0.40f else baseVol
        val startVol = player.volume.coerceIn(0f, 1f)
        voiceDuckJob = scope.launch(Dispatchers.Main) {
            // Fast duck down (60ms) when someone speaks; smooth release back up (220ms) when silent
            val steps = if (active) 5 else 10
            val stepMs = if (active) 12L else 22L
            for (i in 1..steps) {
                val frac = i.toFloat() / steps.toFloat()
                if (!isMuted.value) {
                    player.volume = (startVol + (targetVol - startVol) * frac).coerceIn(0f, 1f)
                }
                kotlinx.coroutines.delay(stepMs)
            }
        }
    }

    fun setPreferredAudioDevice(deviceId: Int?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val devices = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val deviceInfo = devices.find { it.id == deviceId }
            player.setPreferredAudioDevice(deviceInfo)
            preferredDeviceId = deviceId
        }
    }

    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: SimpleCache

    @Inject
    @DownloadCache
    lateinit var downloadCache: SimpleCache

    lateinit var player: ExoPlayer
        private set

    private lateinit var mediaSession: MediaLibrarySession

    private val playerInitialized = MutableStateFlow(false)
    val isPlayerReady: kotlinx.coroutines.flow.StateFlow<Boolean> = playerInitialized.asStateFlow()

    private val _playerFlow = MutableStateFlow<ExoPlayer?>(null)
    val playerFlow = _playerFlow.asStateFlow()

    private val playerSilenceProcessors = java.util.concurrent.ConcurrentHashMap<Player, SilenceDetectorAudioProcessor>()

    private val instantSilenceSkipEnabled = MutableStateFlow(false)

    private var isAudioEffectSessionOpened = false
    private var openedSystemEffectSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var lastPresenceToken: String? = null

    private var lastPlaybackSpeed = 1.0f
    private var discordUpdateJob: kotlinx.coroutines.Job? = null

    private var scrobbleManager: ScrobbleManager? = null

    private var listenBrainzEnabled = false
    private var listenBrainzToken = ""
    private var listenBrainzCurrentStartTs: Long = 0L
    private var listenBrainzCurrentMediaId: String? = null
    private var cachedRepeatMode: Int = REPEAT_MODE_OFF
    private var cachedShuffleEnabled: Boolean = false
    private var cachedPreloadEnabled: Boolean = true
    private var cachedPreloadLimit: Int = 3
    private var cachedPreloadLyrics: Boolean = true

    val automixItems = MutableStateFlow<List<MediaItem>>(emptyList())

    private var originalQueueSize: Int = 0

    private var consecutivePlaybackErr = 0
    private var retryJob: Job? = null
    private var retryCount = 0
    private var silenceSkipJob: Job? = null

    private data class CachedStreamUrl(
        val url: String,
        val expiresAtMs: Long,
        val userAgent: String,
        val clientName: String = "",
        val includeCookie: Boolean = false,
    )

    private val songUrlCache = java.util.concurrent.ConcurrentHashMap<String, CachedStreamUrl>()

    private fun removeAllSongUrlCacheEntries(mediaId: String) {
        val prefix = "${mediaId}_"
        songUrlCache.keys.filter { it.startsWith(prefix) }.forEach { songUrlCache.remove(it) }
    }

    private val bypassCacheForQualityChange: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    private val currentMediaIdRetryCount = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val MAX_RETRY_PER_SONG = 3
    private val RETRY_DELAY_MS = 1000L

    private val recentlyFailedSongs: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var failedSongsClearJob: Job? = null

    var castConnectionHandler: CastConnectionHandler? = null
        private set

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    stopWidgetUpdates()
                    if (!player.isPlaying) {
                        scope.launch(Dispatchers.IO) {
                            DiscordPresenceManager.stop()
                        }
                    }
                }

                Intent.ACTION_SCREEN_ON -> {
                    if (player.isPlaying) {
                        updateWidgetUI(true)
                        startWidgetUpdates()
                        scope.launch {
                            currentSong.value?.let { song ->
                                ensurePresenceManager()
                            }
                        }
                    }
                }
            }
        }
    }

    private val audioDeviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            super.onAudioDevicesAdded(addedDevices)
            val hasBluetooth = addedDevices?.any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
            } == true

            if (hasBluetooth) {
                if (dataStore.get(ResumeOnBluetoothConnectKey, false)) {
                    if (player.playbackState == Player.STATE_READY && !player.isPlaying) {
                        player.play()
                    }
                }
            }
        }
    }

    private var isCurrentlyForeground = false
    @Volatile
    private var lastRealMediaNotification: Notification? = null

    private fun tryPromoteToForeground(notification: Notification): Boolean {
        return try {
            val fgType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgType)
            isCurrentlyForeground = true
            true
        } catch (e: Exception) {
            isCurrentlyForeground = false
            val isFgsDenied = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is android.app.ForegroundServiceStartNotAllowedException
            val isMissingType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                e is android.app.MissingForegroundServiceTypeException
            if (isFgsDenied || isMissingType || e is SecurityException || e is IllegalStateException) {
                Timber.tag(TAG).w(e, "Suppressed startForeground error in MusicService")
            } else {
                Timber.tag(TAG).e(e, "Failed to create foreground notification")
                reportException(e)
            }
            false
        }
    }

    private fun buildPlaceholderNotification(ongoing: Boolean = true): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm?.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.music_player),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val pending = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )
        val meta = if (::player.isInitialized) player.mediaMetadata else null
        val title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: getString(R.string.music_player)
        val artist = meta?.artist?.toString().orEmpty()
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(artist)
            .setSmallIcon(R.drawable.ic_launcher_nobg)
            .setContentIntent(pending)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
        if (::mediaSession.isInitialized && !isMediaSessionReleased) {
            builder.setStyle(androidx.media3.session.MediaStyleNotificationHelper.MediaStyle(mediaSession))
        }
        return builder.build()
    }

    override fun startForegroundService(service: Intent): android.content.ComponentName? {
        return try {
            super.startForegroundService(service)
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is android.app.ForegroundServiceStartNotAllowedException
            ) {
                Timber.tag("ChorusLifecycle").w(e, "Suppressed ForegroundServiceStartNotAllowedException in MusicService")
                null
            } else {
                throw e
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        Timber.tag("ChorusLifecycle").d("MusicService.onCreate()")
        SmartTrackBuffer.init(this)
        setListener(object : Listener {
            override fun onForegroundServiceStartNotAllowedException() {
                Timber.tag(TAG).e("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener")
                reportException(Exception("ForegroundServiceStartNotAllowedException caught by MediaSessionService listener"))
            }
        })

        playerInitialized.value = false

        scrobbleManager = ScrobbleManager(scope)

        scope.launch {
            dataStore.data.map { it[EnableLastFMScrobblingKey] ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.enableScrobbling = it
            }
        }
        scope.launch {
            dataStore.data.map { it[LastFMUseNowPlaying] ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.useNowPlaying = it
            }
        }
        scope.launch {
            dataStore.data.map { it[LastFMUseSendLikes] ?: false }.distinctUntilChanged().collect {
                scrobbleManager?.useSendLikes = it
            }
        }
        scope.launch {
            dataStore.data.map { it[LastFMSessionKey] }.distinctUntilChanged().collect { sessionKey ->
                com.music.chorus.utils.lastfm.LastFM.sessionKey = sessionKey
            }
        }
        // Global Jamming observer: keeps chat, join, and host-approval alerts alive
        // even when Chorus is minimized, swiped away, or the phone is in sleep mode.
        scope.launch {
            com.music.chorus.sync.ChorusSyncManager.ensureInitialized(this@MusicService)
            var lastSeenJamMsgKey: String? = null
            var lastPendingJoinIds: Set<String> = emptySet()
            var lastConnectedUserIds: Set<String>? = null
            com.music.chorus.sync.ChorusSyncManager.lt.state.collect { jamState ->
                if (jamState.role == pushkar.chorus.music.sync.LtRole.NONE || jamState.roomCode.isNullOrBlank()) {
                    pushkar.chorus.music.ui.components.JammingUnreadState.clear()
                    pushkar.chorus.music.ui.components.JammingFloatingBubbleService.dismiss(this@MusicService)
                    lastSeenJamMsgKey = null
                    lastPendingJoinIds = emptySet()
                    lastConnectedUserIds = null
                    return@collect
                }
                val isFg = pushkar.chorus.music.ui.components.JammingUnreadState.isAppForeground
                val notifMode = dataStore.get(pushkar.chorus.music.constants.JammingNotificationModeKey)
                    .toEnum(pushkar.chorus.music.constants.JammingNotificationMode.ALL)
                val roomLabel = jamState.roomCode?.let { "Room $it" } ?: "Jam Room"

                // 1. Host approval requests (red dot + background/sleep notification)
                val currentPendingIds = jamState.pendingJoins.map { it.userId }.toSet()
                val newPending = jamState.pendingJoins.filter { it.userId !in lastPendingJoinIds }
                if (newPending.isNotEmpty() && jamState.role == pushkar.chorus.music.sync.LtRole.HOST) {
                    pushkar.chorus.music.ui.components.JammingUnreadState.recordIncomingMessage()
                    if (!isFg && notifMode != pushkar.chorus.music.constants.JammingNotificationMode.OFF) {
                        val req = newPending.last()
                        pushkar.chorus.music.ui.components.JammingNotificationHelper.maybeNotifyBackground(
                            context = this@MusicService,
                            roomName = roomLabel,
                            senderName = req.username,
                            messageText = "Approval requested to join $roomLabel",
                            myUsername = null,
                            mode = pushkar.chorus.music.constants.JammingNotificationMode.ALL,
                            isAppForeground = false,
                        )
                    }
                }
                lastPendingJoinIds = currentPendingIds

                // 2. Member joined notifications (skip initial room snapshot)
                val currentConnIds = jamState.users.filter { it.isConnected }.map { it.userId }.toSet()
                val prevConn = lastConnectedUserIds
                if (prevConn != null) {
                    val joinedUsers = jamState.users.filter {
                        it.isConnected && it.userId !in prevConn && it.userId != jamState.myId
                    }
                    if (joinedUsers.isNotEmpty()) {
                        pushkar.chorus.music.ui.components.JammingUnreadState.recordIncomingMessage()
                        if (!isFg && notifMode != pushkar.chorus.music.constants.JammingNotificationMode.OFF) {
                            val who = joinedUsers.last().username
                            pushkar.chorus.music.ui.components.JammingNotificationHelper.maybeNotifyBackground(
                                context = this@MusicService,
                                roomName = roomLabel,
                                senderName = who,
                                messageText = "joined $roomLabel",
                                myUsername = null,
                                mode = pushkar.chorus.music.constants.JammingNotificationMode.ALL,
                                isAppForeground = false,
                            )
                        }
                    }
                }
                lastConnectedUserIds = currentConnIds

                // 3. Chat messages (real messages only — ignore ephemeral __EVENT__ / __TYPING__ / __RTC__)
                val latest = jamState.chatMessages.lastOrNull {
                    !it.text.startsWith("__EVENT__:") &&
                        !it.text.startsWith("__TYPING__:") &&
                        !it.text.startsWith("__RTC__:")
                } ?: return@collect
                val msgKey = latest.id.ifBlank { "${latest.userId}_${latest.sentAtMs}_${latest.text.hashCode()}" }
                if (lastSeenJamMsgKey == null) {
                    lastSeenJamMsgKey = msgKey
                    return@collect
                }
                if (msgKey == lastSeenJamMsgKey) return@collect
                lastSeenJamMsgKey = msgKey
                if (latest.userId == jamState.myId) return@collect

                pushkar.chorus.music.ui.components.JammingUnreadState.recordIncomingMessage()
                if (!isFg) {
                    val myUsername = jamState.users.firstOrNull { it.userId == jamState.myId }?.username
                    val shouldAlert = pushkar.chorus.music.ui.components.JammingNotificationHelper.shouldAlert(
                        messageText = latest.text,
                        myUsername = myUsername,
                        mode = notifMode,
                    )
                    if (!shouldAlert) return@collect

                    pushkar.chorus.music.ui.components.JammingNotificationHelper.maybeNotifyBackground(
                        context = this@MusicService,
                        roomName = roomLabel,
                        senderName = latest.username,
                        messageText = latest.text,
                        myUsername = myUsername,
                        mode = notifMode,
                        isAppForeground = false,
                    )
                    val bubbleEnabled = dataStore.get(pushkar.chorus.music.constants.JammingFloatingBubbleEnabledKey, false)
                    if (bubbleEnabled) {
                        pushkar.chorus.music.ui.components.JammingFloatingBubbleService.showOrUpdate(
                            context = this@MusicService,
                            roomName = roomLabel,
                            lastSender = latest.username,
                            lastMessage = latest.text,
                            unreadCount = pushkar.chorus.music.ui.components.JammingUnreadState.unreadCount.value.coerceAtLeast(1),
                            primaryColor = pushkar.chorus.music.ui.components.JammingUnreadState.bubblePrimaryColor,
                            secondaryColor = pushkar.chorus.music.ui.components.JammingUnreadState.bubbleSecondaryColor,
                            surfaceColor = pushkar.chorus.music.ui.components.JammingUnreadState.bubbleSurfaceColor,
                        )
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm != null && nm.getNotificationChannel(CHANNEL_ID) == null) {
                nm.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.music_player),
                        NotificationManager.IMPORTANCE_LOW,
                    ).apply {
                        setShowBadge(false)
                        enableVibration(false)
                        setSound(null, null)
                    },
                )
            }
        }
        setMediaNotificationProvider(
            ChorusNotificationProvider(
                this,
                { NOTIFICATION_ID },
                CHANNEL_ID,
                R.string.music_player,
                isLockscreenPlayerEnabled = { lockscreenPlayerManager?.isEnabled == true },
                onNotificationBuilt = { lastRealMediaNotification = it },
            ).apply {
                setSmallIcon(R.drawable.ic_launcher_nobg)
            },
        )
        // Refresh notification player layout immediately whenever Jamming role changes (Host vs Guest vs None).
        scope.launch(Dispatchers.Main) {
            var lastRole = com.music.chorus.sync.ChorusSyncManager.lt.state.value.role
            com.music.chorus.sync.ChorusSyncManager.lt.state.collect { st ->
                if (st.role != lastRole) {
                    lastRole = st.role
                    updateNotification()
                    if (::mediaSession.isInitialized && !isMediaSessionReleased) {
                        try {
                            onUpdateNotification(mediaSession, player.playWhenReady)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }
        }
        player = createExoPlayer()
        player.addListener(this@MusicService)
        player.addListener(
            object : Player.Listener {
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    if (isPlaying && ::mediaSession.isInitialized && !isMediaSessionReleased) {
                        ensureMediaPlaybackNotification()
                    }
                }

                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                    if (mediaItem != null && player.playWhenReady && ::mediaSession.isInitialized && !isMediaSessionReleased) {
                        ensureMediaPlaybackNotification()
                    }
                }
            },
        )
        equalizerService.updateAudioSessionId(player.audioSessionId)
        equalizerService.setOnSystemEffectSessionWantedChanged { wanted ->
            scope.launch(Dispatchers.Main) {
                syncSystemAudioEffectSessionBroadcast(wanted)
            }
        }
        sleepTimer = SleepTimer(scope, player)
        player.addListener(sleepTimer)
        playerInitialized.value = true
        Timber.tag(TAG).d("Player successfully initialized")

        lockscreenPlayerManager = LockscreenPlayerManager(this, scope).apply {
            start()
        }

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        abandonAudioFocus()
        setupAudioFocusRequest()

        mediaLibrarySessionCallback.apply {
            toggleLike = ::toggleLike
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
        }
        // Pass ExoPlayer directly (exact v2.1.1 / Echo-Music / BitChord pattern) so Media3's
        // internal MediaNotificationManager always triggers ChorusNotificationProvider and OxygenOS media card.
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(CoilBitmapLoader(this, scope))
                .build()
        runCatching { addSession(mediaSession) }
            .onFailure { Timber.tag("ChorusLifecycle").w(it, "Failed to explicitly add mediaSession") }
        updateNotification()
        player.repeatMode = dataStore.get(RepeatModeKey, REPEAT_MODE_OFF)

        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            player.shuffleModeEnabled = dataStore.get(ShuffleModeKey, false)
        }

        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        internalControllerFuture = controllerFuture
        controllerFuture.addListener(
            {
                runCatching { controllerFuture.get() }
                    .onFailure { Timber.tag(TAG).w(it, "Internal MediaController connection failed") }
            },
            MoreExecutors.directExecutor(),
        )

        connectivityManager = getSystemService()!!
        connectivityObserver = NetworkConnectivityObserver(this)

        val screenStateFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        androidx.core.content.ContextCompat.registerReceiver(
            this,
            screenStateReceiver,
            screenStateFilter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )

        audioManager.registerAudioDeviceCallback(audioDeviceCallback, null)

        audioQuality = dataStore.get(AudioQualityKey).toEnum(pushkar.chorus.music.constants.AudioQuality.AUTO)
        ipVersion = dataStore.get(IpVersionKey).toEnum(IpVersion.AUTO)
        playerVolume = MutableStateFlow(restorePlayerVolume(dataStore.get(PlayerVolumeKey, 1f)))

        initializeCast()

        // Invalidate stale/cut streamed audio spans once when CURRENT_AUDIO_CACHE_VERSION bumps.
        audioCacheVersionManager.migrateIfNeeded(playerCache, cacheQualityStore) {
            songUrlCache.clear()
            cacheChangeBus.notifyChanged()
        }

        var wasConnected = connectivityObserver.isCurrentlyConnected()
        scope.launch {
            connectivityObserver.networkStatus.collect { isConnected ->
                val justReconnected = isConnected && !wasConnected
                wasConnected = isConnected
                isNetworkConnected.value = isConnected
                if (isConnected && !connectivityManager.isActiveNetworkMetered) {
                    offlineBundleManager.healMissingBundlesAsync()
                }
                if (justReconnected) {
                    // Refresh notification artwork so a black failed artwork load recovers immediately.
                    val _ = runCatching {
                        val idx = player.currentMediaItemIndex
                        val item = player.currentMediaItem
                        if (idx >= 0 && item != null) {
                            val refreshed = item.buildUpon()
                                .setMediaMetadata(
                                    item.mediaMetadata.buildUpon()
                                        .setArtworkUri(item.mediaMetadata.artworkUri)
                                        .build()
                                )
                                .build()
                            player.replaceMediaItem(idx, refreshed)
                        }
                    }
                }
                if (isConnected && waitingForNetworkConnection.value) {
                    if (playQueueJob?.isActive != true && (player.playbackState == Player.STATE_IDLE || player.playerError != null)) {
                        triggerRetry()
                    } else {
                        waitingForNetworkConnection.value = false
                        retryJob?.cancel()
                    }
                }

                if (isConnected && player.isPlaying) {
                    val mediaId = player.currentMetadata?.id
                    if (mediaId != null) {
                        database.song(mediaId).first()?.let { song ->
                            ensurePresenceManager()
                        }
                    }
                }
            }
        }

        scope.launch {
            dataStore.data
                .map {
                    val listenBrainz = it[pushkar.chorus.music.constants.ListenBrainzEnabledKey] ?: false
                    val dataSaver = it[pushkar.chorus.music.constants.DataSaverEnabledKey] ?: false
                    if (dataSaver) false else listenBrainz
                }
                .distinctUntilChanged()
                .collect { listenBrainzEnabled = it }
        }

        scope.launch {
            dataStore.data
                .map { it[pushkar.chorus.music.constants.ListenBrainzTokenKey] ?: "" }
                .distinctUntilChanged()
                .collect { listenBrainzToken = it }
        }

        var isFirstQualityEmit = true
        scope.launch {
            dataStore.data
                .map {
                    val qualityStr = it[AudioQualityKey]
                    val quality = qualityStr?.let { value ->
                        pushkar.chorus.music.constants.AudioQuality.entries.find { enumVal -> enumVal.name == value }
                    } ?: pushkar.chorus.music.constants.AudioQuality.AUTO
                    val dataSaver = it[pushkar.chorus.music.constants.DataSaverEnabledKey] ?: false
                    if (dataSaver) pushkar.chorus.music.constants.AudioQuality.LOW else quality
                }
                .distinctUntilChanged()
                .collect { newQuality ->
                    val oldQuality = audioQuality
                    audioQuality = newQuality

                    if (isFirstQualityEmit) {
                        isFirstQualityEmit = false
                        Timber.tag("MusicService").i("QUALITY INIT: $newQuality")
                        return@collect
                    }

                    Timber.tag("MusicService").i("QUALITY CHANGED: $oldQuality -> $newQuality")

                    Timber.tag("MusicService")
                        .i("QUALITY CHANGED: $oldQuality -> $newQuality. Will take effect starting from the next song.")
                    val currentMediaId = player.currentMediaItem?.mediaId
                    val currentCachedEntry = currentMediaId?.let { mediaId ->
                        songUrlCache.filter { it.key.startsWith("${mediaId}_") }
                    }
                    songUrlCache.clear()
                    if (currentCachedEntry != null) {
                        songUrlCache.putAll(currentCachedEntry)
                    }
                    preloadUpcomingItems()
                }
        }

        scope.launch {
            dataStore.data
                .map { it[IpVersionKey]?.toEnum(IpVersion.AUTO) ?: IpVersion.AUTO }
                .distinctUntilChanged()
                .collect { newIpVersion ->
                    val oldIpVersion = ipVersion
                    ipVersion = newIpVersion

                    if (isFirstQualityEmit) return@collect

                    Timber.tag("MusicService").i("IP VERSION CHANGED: $oldIpVersion -> $newIpVersion")

                    val mediaId = player.currentMediaItem?.mediaId ?: return@collect
                    val currentPosition = player.currentPosition
                    val currentIndex = player.currentMediaItemIndex
                    val wasPlaying = player.isPlaying

                    removeAllSongUrlCacheEntries(mediaId)
                    SmartTrackBuffer.forget(mediaId)

                    player.stop()
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()
                    if (wasPlaying) {
                        player.play()
                    }
                }
        }

        combine(playerVolume, isMuted) { volume, muted ->
            if (muted) 0f else volume
        }.collectLatest(scope) {
            player.volume = it
        }

        crossmixController = CrossmixController(
            playerProvider = { player },
            dataStore = dataStore,
            playerVolume = playerVolume,
            isMuted = isMuted,
            scope = scope,
            featureStore = mixFeatureStore,
            bassSwapProcessor = bassSwapProcessor,
            appContext = applicationContext,
            downloadCache = downloadCache,
            playerCache = playerCache,
            activeFilterProvider = { activeTransitionFilter },
            standbyPlayerProvider = { getOrCreateStandbyPlayer() },
            standbyFilterProvider = { standbyTransitionFilter },
            onDualDeckHandoff = { outgoing, incoming -> performDualDeckHandoff(outgoing, incoming) },
        ).also { it.start() }

        currentSong.debounce(1000).collect(scope) { song ->
            updateNotification()
            updateWidgetUI(player.isPlaying)
        }

        var previousPolicy: String? = null
        combine(
            currentMediaMetadata.distinctUntilChangedBy { it?.id },
            dataStore.data.map { prefs ->
                val policy = prefs[pushkar.chorus.music.constants.LyricsProviderOrderKey].orEmpty() + "|" +
                    pushkar.chorus.music.lyrics.LyricsProviderRegistry.providerNames.joinToString(",") { name ->
                        "$name:${pushkar.chorus.music.lyrics.LyricsProviderRegistry.getProviderByName(name)?.isEnabled(this@MusicService) ?: true}"
                    }
                val dataSaver = prefs[pushkar.chorus.music.constants.DataSaverEnabledKey] ?: false
                (!dataSaver) to policy
            }.distinctUntilChanged(),
        ) { metadata, policy -> metadata to policy }.collectLatest(scope) { (metadata, settings) ->
            val (canFetch, policy) = settings
            val changed = previousPolicy != null && previousPolicy != policy
            previousPolicy = policy
            if (!canFetch || metadata == null) return@collectLatest
            val existing = database.lyrics(metadata.id).first()
            if (existing != null) {
                val provider = pushkar.chorus.music.lyrics.LyricsProviderRegistry.getProviderByName(existing.provider)
                if (provider == null && existing.provider != "Unknown") return@collectLatest
                if (!changed && provider != null && provider.isEnabled(this@MusicService) &&
                    pushkar.chorus.music.lyrics.LyricsSyncLevel.detect(existing.lyrics) == pushkar.chorus.music.lyrics.LyricsSyncLevel.WORD) return@collectLatest
            }
            var lastWritten = existing
            var manuallyChanged = false
            suspend fun persistUpgrade(found: pushkar.chorus.music.lyrics.LyricsWithProvider) {
                if (manuallyChanged) return
                database.withTransaction {
                    if (lyrics(metadata.id).first() != lastWritten) {
                        manuallyChanged = true
                    } else {
                        val next = LyricsEntity(metadata.id, found.lyrics, found.provider)
                        if (lastWritten != next) upsert(next)
                        lastWritten = next
                    }
                }
            }
            val initial = existing?.let { pushkar.chorus.music.lyrics.LyricsWithProvider(it.lyrics, it.provider) }
            val found = lyricsHelper.getLyrics(metadata, initial, ::persistUpgrade)
            if (found.lyrics != LyricsEntity.LYRICS_NOT_FOUND || lastWritten == null || changed) {
                persistUpgrade(found)
            }
        }

        dataStore.data
            .map { (it[SkipSilenceKey] ?: false) to (it[SkipSilenceInstantKey] ?: false) }
            .distinctUntilChanged()
            .collectLatest(scope) { (skipSilence, instantSkip) ->
                player.skipSilenceEnabled = skipSilence

                val enableInstant = skipSilence && instantSkip
                instantSilenceSkipEnabled.value = enableInstant

                playerSilenceProcessors.values.forEach { processor ->
                    processor.instantModeEnabled = enableInstant
                    if (!enableInstant) {
                        processor.resetTracking()
                    }
                }

                if (!enableInstant) {
                    silenceSkipJob?.cancel()
                }
            }

        combine(
            currentFormat,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: false }
                .distinctUntilChanged(),
        ) { format, normalizeAudio ->
            format to normalizeAudio
        }.collectLatest(scope) { (format, normalizeAudio) -> setupLoudnessEnhancer() }

        dataStore.data
            .map { it[AudioOffload] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) { useOffload ->
                player.setOffloadEnabled(useOffload)
            }
        dataStore.data
            .map { it[RepeatModeKey] ?: REPEAT_MODE_OFF }
            .distinctUntilChanged()
            .collect(scope) { cachedRepeatMode = it }

        dataStore.data
            .map { it[ShuffleModeKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { cachedShuffleEnabled = it }

        dataStore.data
            .map { !(it[pushkar.chorus.music.constants.DataSaverEnabledKey] ?: false) }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadEnabled = it }

        dataStore.data
            .map { it[PreloadLyricsEnabledKey] ?: true }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadLyrics = it }

        dataStore.data
            .map { (it[PreloadQueueDepthKey] ?: 1).coerceIn(0, 1) }
            .distinctUntilChanged()
            .collect(scope) { cachedPreloadLimit = it }

        if (dataStore.get(PersistentQueueKey, true)) {
            val queueFile = filesDir.resolve(PERSISTENT_QUEUE_FILE)
            if (queueFile.exists()) {
                runCatching {
                    queueFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {

                        val restoredQueue = queue.toQueue()

                        scope.launch {
                            playerInitialized.first { it }
                            if (isActive) {
                                playQueue(
                                    queue = restoredQueue,
                                    playWhenReady = false,
                                )
                            }
                        }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore persisted queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read persisted queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            val automixFile = filesDir.resolve(PERSISTENT_AUTOMIX_FILE)
            if (automixFile.exists()) {
                runCatching {
                    automixFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistQueue
                        }
                    }
                }.onSuccess { queue ->
                    runCatching {
                        automixItems.value = queue.items.map { it.toMediaItem() }
                    }.onFailure { error ->
                        Timber.tag(TAG).w(error, "Failed to restore automix queue, clearing data")
                        clearPersistedQueueFiles()
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read automix queue, clearing data")
                    clearPersistedQueueFiles()
                }
            }

            val playerStateFile = filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE)
            if (playerStateFile.exists()) {
                runCatching {
                    playerStateFile.inputStream().use { fis ->
                        ObjectInputStream(fis).use { oos ->
                            oos.readObject() as PersistPlayerState
                        }
                    }
                }.onSuccess { playerState ->

                    scope.launch {
                        delay(1000)

                        playerVolume.value = restorePlayerVolume(playerState.volume)

                        if (playerState.currentMediaItemIndex in 0 until player.mediaItemCount) {
                            player.seekTo(playerState.currentMediaItemIndex, playerState.currentPosition)
                        }
                    }
                }.onFailure { error ->
                    Timber.tag(TAG).w(error, "Failed to read player state, clearing data")
                    clearPersistedQueueFiles()
                }
            }
        }

        scope.launch {
            while (isActive) {
                delay(30.seconds)
                if (dataStore.get(PersistentQueueKey, true)) {
                    saveQueueToDisk()
                }
            }
        }

        scope.launch {
            while (isActive) {
                delay(10.seconds)
                if (dataStore.get(PersistentQueueKey, true) && player.isPlaying) {
                    saveQueueToDisk()
                }
            }
        }
    }

    private fun createExoPlayer(): ExoPlayer {
        val eqProcessor = CustomEqualizerAudioProcessor()
        equalizerService.addAudioProcessor(eqProcessor)

        val reverbProcessor = SpatialReverbAudioProcessor()
        val widenerProcessor = StereoWidenerAudioProcessor()
        val spatial360Processor = Spatial360AudioProcessor()
        AudioLabController.load(this)
        AudioLabController.attachProcessors(reverbProcessor, widenerProcessor, spatial360Processor)

        val silenceProcessor = SilenceDetectorAudioProcessor { handleLongSilenceDetected() }

        silenceProcessor.instantModeEnabled = false

        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setRenderersFactory(
                createRenderersFactory(
                    eqProcessor = eqProcessor,
                    reverbProcessor = reverbProcessor,
                    widenerProcessor = widenerProcessor,
                    spatial360Processor = spatial360Processor,
                    silenceProcessor = silenceProcessor,
                    transitionFilter = activeTransitionFilter,
                ),
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                        15 * 60 * 1000,
                        START_PLAYBACK_MS,
                        RESUME_PLAYBACK_MS,
                    )
                    .setTargetBufferBytes(8 * 1024 * 1024)
                    .setBackBuffer(30_000, true)
                    .build()
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .setDeviceVolumeControlEnabled(true)
            .build()

        playerSilenceProcessors[player] = silenceProcessor

        player.apply {
            skipSilenceEnabled = false
            addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))
        }
        scope.launch(Dispatchers.IO) {
            val skipSilence = dataStore.get(SkipSilenceKey, false)
            val instantSkip = dataStore.get(SkipSilenceInstantKey, false)
            val offload = dataStore.get(AudioOffload, false)
            withContext(Dispatchers.Main) {
                silenceProcessor.instantModeEnabled = skipSilence && instantSkip
                player.setOffloadEnabled(offload)
                player.skipSilenceEnabled = skipSilence
            }
        }
        _playerFlow.value = player
        return player
    }

    private fun getOrCreateStandbyPlayer(): ExoPlayer? {
        if (isLowRamDevice) return null
        standbyPlayer?.let { return it }
        val eqProc = CustomEqualizerAudioProcessor()
        equalizerService.addAudioProcessor(eqProc)
        val revProc = SpatialReverbAudioProcessor()
        val wideProc = StereoWidenerAudioProcessor()
        val s360Proc = Spatial360AudioProcessor()
        AudioLabController.attachProcessors(revProc, wideProc, s360Proc)
        val silProc = SilenceDetectorAudioProcessor {}
        val filter = standbyTransitionFilter
        return ExoPlayer.Builder(this)
            .setMediaSourceFactory(createMediaSourceFactory())
            .setRenderersFactory(
                createRenderersFactory(
                    eqProcessor = eqProc,
                    reverbProcessor = revProc,
                    widenerProcessor = wideProc,
                    spatial360Processor = s360Proc,
                    silenceProcessor = silProc,
                    transitionFilter = filter,
                ),
            )
            .setLoadControl(
                DefaultLoadControl.Builder()
                    .setBufferDurationsMs(
                        DefaultLoadControl.DEFAULT_MIN_BUFFER_MS,
                        60_000,
                        START_PLAYBACK_MS,
                        RESUME_PLAYBACK_MS,
                    )
                    .setTargetBufferBytes(4 * 1024 * 1024)
                    .setBackBuffer(10_000, false)
                    .build(),
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                false,
            )
            .setSeekBackIncrementMs(5000)
            .setSeekForwardIncrementMs(5000)
            .build()
            .also { created ->
                created.volume = 0f
                playerSilenceProcessors[created] = silProc
                standbyPlayer = created
            }
    }

    private fun performDualDeckHandoff(outgoing: ExoPlayer, incoming: ExoPlayer) {
        if (player === incoming) return
        val prevActiveFilter = activeTransitionFilter
        val prevStandbyFilter = standbyTransitionFilter
        activeTransitionFilter = prevStandbyFilter
        standbyTransitionFilter = prevActiveFilter

        player = incoming
        standbyPlayer = outgoing

        outgoing.removeListener(this@MusicService)
        incoming.addListener(this@MusicService)
        incoming.addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))

        if (::mediaSession.isInitialized && !isMediaSessionReleased) {
            val _ = runCatching { mediaSession.setPlayer(incoming) }
        }
        _playerFlow.value = incoming
        updateNotification()
        updateWidgetUI(incoming.isPlaying)
    }

    private fun setupAudioFocusRequest() {
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setOnAudioFocusChangeListener { focusChange ->
                handleAudioFocusChange(focusChange)
            }
            .setAcceptsDelayedFocusGain(true)
            .build()
    }

    private fun handleAudioFocusChange(focusChange: Int) {
        when (focusChange) {

            AudioManager.AUDIOFOCUS_GAIN,
            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT -> {
                hasAudioFocus = true

                if (wasPlayingBeforeAudioFocusLoss && !player.isPlaying && !reentrantFocusGain) {
                    reentrantFocusGain = true
                    scope.launch {
                        delay(300)
                        if (hasAudioFocus && wasPlayingBeforeAudioFocusLoss && !player.isPlaying) {

                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                            wasPlayingBeforeAudioFocusLoss = false
                        }
                        reentrantFocusGain = false
                    }
                }

                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = player.isPlaying ||
                    (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
                if (player.isPlaying) {
                    player.pause()
                }
                abandonAudioFocus()
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                hasAudioFocus = false
                wasPlayingBeforeAudioFocusLoss = player.isPlaying ||
                    (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
                if (player.isPlaying) {
                    player.pause()
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                resumeRampJob?.cancel()
                resumeRampJob = null
                if (player.isPlaying) {
                    player.volume = if (isMuted.value) 0f else (playerVolume.value * 0.2f)
                }
                lastAudioFocusState = focusChange
            }

            AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK -> {
                hasAudioFocus = true
                player.volume = if (isMuted.value) 0f else playerVolume.value
                lastAudioFocusState = focusChange
            }
        }
    }

    private fun requestAudioFocus(): Boolean {
        if (hasAudioFocus) return true

        audioFocusRequest?.let { request ->
            val result = audioManager.requestAudioFocus(request)
            hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
            return hasAudioFocus
        }
        return false
    }

    private fun abandonAudioFocus() {
        if (hasAudioFocus) {
            audioFocusRequest?.let { request ->
                audioManager.abandonAudioFocusRequest(request)
                hasAudioFocus = false
            }
        }
    }

    private fun acquireWifiLock() {
        if (wifiLock == null) {
            val wifiManager = applicationContext.getSystemService(android.net.wifi.WifiManager::class.java)
            val wifiLockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                android.net.wifi.WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                android.net.wifi.WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            wifiLock = wifiManager?.createWifiLock(wifiLockMode, "chorus_music:wifi_lock")
        }
        if (wifiLock?.isHeld == false) {
            wifiLock?.acquire()
            Timber.tag(TAG).d("Wi-Fi lock acquired")
        }
    }

    private fun releaseWifiLock() {
        if (wifiLock?.isHeld == true) {
            wifiLock?.release()
            Timber.tag(TAG).d("Wi-Fi lock released")
        }
    }

    private fun clearPersistedQueueFiles() {
        val _ = runCatching { filesDir.resolve(PERSISTENT_QUEUE_FILE).delete() }
        val _ = runCatching { filesDir.resolve(PERSISTENT_AUTOMIX_FILE).delete() }
        val _ = runCatching { filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).delete() }
    }

    fun hasAudioFocusForPlayback(): Boolean {
        return hasAudioFocus
    }

    private fun waitOnNetworkError() {
        if (waitingForNetworkConnection.value) return

        if (retryCount >= MAX_RETRY_COUNT) {
            Timber.tag(TAG).w("Max retry count ($MAX_RETRY_COUNT) reached, stopping playback")
            stopOnError()
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(this@MusicService, pushkar.chorus.music.R.string.error_no_internet, android.widget.Toast.LENGTH_LONG).show()
            }
            retryCount = 0
            return
        }

        waitingForNetworkConnection.value = true

        retryJob?.cancel()
        retryJob = scope.launch {

            val delayMs = minOf(3000L * (1 shl retryCount), 30000L)
            Timber.tag(TAG).d("Waiting ${delayMs}ms before retry attempt ${retryCount + 1}/$MAX_RETRY_COUNT")
            delay(delayMs)

            if (isNetworkConnected.value && waitingForNetworkConnection.value) {
                retryCount++
                triggerRetry()
            }
        }
    }

    private fun triggerRetry() {
        waitingForNetworkConnection.value = false
        retryJob?.cancel()

        if (player.currentMediaItem != null) {

            if (retryCount > 3) {
                Timber.tag(TAG).d("Retry count > 3, attempting to refresh stream URL")
                val currentPosition = player.currentPosition
                player.seekTo(player.currentMediaItemIndex, currentPosition)
            }
            player.prepare()

        }
    }

    private fun skipOnError() {

        consecutivePlaybackErr += 2
        val nextWindowIndex = player.nextMediaItemIndex

        if (consecutivePlaybackErr <= MAX_CONSECUTIVE_ERR && nextWindowIndex != C.INDEX_UNSET) {
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()

            if (castConnectionHandler?.isCasting?.value != true) {
                player.play()
            }
            return
        }

        player.pause()
        consecutivePlaybackErr = 0
    }

    private fun stopOnError() {
        player.pause()
    }

    fun updateLockscreenMediaPresentation() {
        if (::mediaSession.isInitialized) {
            updateNotification()
        }
    }

    private fun updateNotification() {
        if (!::mediaSession.isInitialized || isMediaSessionReleased) return
        val likeButton = CommandButton
            .Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(
                getString(
                    if (currentSong.value?.song?.liked == true) {
                        R.string.action_remove_like
                    } else {
                        R.string.action_like
                    },
                ),
            )
            .setCustomIconResId(if (currentSong.value?.song?.liked == true) R.drawable.ic_heart else R.drawable.ic_heart_outline)
            .setSessionCommand(CommandToggleLike)
            .setEnabled(currentSong.value != null)
            .build()
        val isJamGuest = com.music.chorus.sync.ChorusSyncManager.lt.state.value.role ==
            pushkar.chorus.music.sync.LtRole.GUEST
        if (isJamGuest) {
            // Members in a Jamming room get ONLY the Like/Heart button in the notification player.
            mediaSession.setCustomLayout(listOf(likeButton))
            return
        }
        mediaSession.setCustomLayout(
            listOf(
                likeButton,
                CommandButton
                    .Builder(CommandButton.ICON_UNDEFINED)
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> R.string.repeat_mode_off
                            },
                        ),
                    ).setCustomIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> R.drawable.repeat
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder(CommandButton.ICON_UNDEFINED)
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setCustomIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
                CommandButton.Builder(CommandButton.ICON_UNDEFINED)
                    .setDisplayName(getString(R.string.start_radio))
                    .setCustomIconResId(R.drawable.radio)
                    .setSessionCommand(CommandToggleStartRadio)
                    .setEnabled(currentSong.value != null)
                    .build(),
            ),
        )
    }

    private fun ensureMediaPlaybackNotification() {
        if (!::mediaSession.isInitialized || isMediaSessionReleased) return
        try {
            val svcIntent = Intent(this, MusicService::class.java)
            if (isCurrentlyForeground) {
                startService(svcIntent)
            } else if (tryPromoteToForeground(lastRealMediaNotification ?: buildPlaceholderNotification())) {
                startService(svcIntent)
            } else {
                androidx.core.content.ContextCompat.startForegroundService(this, svcIntent)
            }
        } catch (t: Throwable) {
            Timber.tag("ChorusLifecycle").w(t, "Failed to start MusicService foreground")
        }
        try {
            onUpdateNotification(mediaSession, true)
        } catch (t: Throwable) {
            Timber.tag("ChorusLifecycle").w(t, "onUpdateNotification failed")
        }
    }

    private suspend fun recoverSong(
        mediaId: String,
        playbackData: YTPlayerUtils.PlaybackData? = null,
        isOfflinePlayback: Boolean = false
    ) {
        val song = database.song(mediaId).first()
        val mediaMetadata = withContext(Dispatchers.Main) {
            player.findNextMediaItemById(mediaId)?.metadata
        } ?: return
        val duration = song?.song?.duration?.takeIf { it != -1 }
            ?: mediaMetadata.duration.takeIf { it != -1 }
            ?: if (isOfflinePlayback) -1 else (playbackData?.videoDetails ?: YTPlayerUtils.playerResponseForMetadata(
                mediaId
            )
                .getOrNull()?.videoDetails)?.lengthSeconds?.toInt()
                ?: -1
        database.query {
            if (song == null) insert(mediaMetadata.copy(duration = duration))
            else {
                var updatedSong = song.song
                if (song.song.duration == -1) {
                    updatedSong = updatedSong.copy(duration = duration)
                }

                if (song.song.isVideo != mediaMetadata.isVideoSong) {
                    updatedSong = updatedSong.copy(isVideo = mediaMetadata.isVideoSong)
                }
                if (updatedSong != song.song) {
                    update(updatedSong)
                }
            }
        }
        val nextResult = if (!isOfflinePlayback) {
            YouTube.next(WatchEndpoint(videoId = mediaId)).getOrNull()
        } else {
            null
        }

        val effectiveMetadata = if (!isOfflinePlayback && pushkar.chorus.music.ui.utils.MediaMetadataResolver.needsEnrichment(mediaMetadata)) {
            val enriched = pushkar.chorus.music.ui.utils.MediaMetadataResolver.resolveCompleteMetadata(
                meta = mediaMetadata,
                preloadedNextItems = nextResult?.items,
            )
            if (enriched != mediaMetadata) {
                database.query { enrichSongMetadata(enriched) }
                if (currentMediaMetadata.value?.id == mediaId) {
                    currentMediaMetadata.value = enriched
                }
            }
            enriched
        } else {
            mediaMetadata
        }

        if (effectiveMetadata.album?.title != null || effectiveMetadata != mediaMetadata) {
            withContext(Dispatchers.Main) {
                val idx = player.currentMediaItemIndex
                if (idx in 0 until player.mediaItemCount) {
                    val existing = player.getMediaItemAt(idx)
                    val targetAlbum = effectiveMetadata.album?.title
                    if (existing.mediaId == mediaId &&
                        (existing.mediaMetadata.albumTitle?.toString() != targetAlbum || existing.metadata != effectiveMetadata)
                    ) {
                        val updatedMetadata = existing.mediaMetadata.buildUpon()
                            .setTitle(effectiveMetadata.title)
                            .setSubtitle(effectiveMetadata.artists.joinToString { it.name })
                            .setArtist(effectiveMetadata.artists.joinToString { it.name })
                            .setAlbumTitle(targetAlbum)
                            .setAlbumArtist(effectiveMetadata.artists.firstOrNull()?.name)
                            .build()
                        val updatedItem = existing.buildUpon()
                            .setTag(effectiveMetadata)
                            .setMediaMetadata(updatedMetadata)
                            .build()
                        player.replaceMediaItem(idx, updatedItem)
                        updateNotification()
                    }
                }
            }
        }

        if (!isOfflinePlayback) {
            val dataSaverEnabled = dataStore.get(pushkar.chorus.music.constants.DataSaverEnabledKey, false)
            val canvasEnabled = !dataSaverEnabled && dataStore.get(pushkar.chorus.music.constants.MotionArtEnabledKey, false)
            val canvasSource = dataStore.get(pushkar.chorus.music.constants.MotionArtSourceKey).toEnum(pushkar.chorus.music.constants.MotionArtSource.AUTO)
            pushkar.chorus.music.ui.utils.MediaMetadataResolver.prefetchForMetadata(
                meta = effectiveMetadata,
                context = this,
                canvasEnabled = canvasEnabled,
                canvasSource = canvasSource,
            )
            pushkar.chorus.music.ui.utils.MediaMetadataResolver.prewarmExplore()
        }

        if (!isOfflinePlayback && !database.hasRelatedSongs(mediaId)) {
            val relatedEndpoint = nextResult?.relatedEndpoint ?: return
            val relatedPage = YouTube.related(relatedEndpoint).getOrNull() ?: return
            database.query {
                relatedPage.songs
                    .map(SongItem::toMediaMetadata)
                    .onEach(::insert)
                    .map {
                        RelatedSongMap(
                            songId = mediaId,
                            relatedSongId = it.id
                        )
                    }
                    .forEach(::insert)
            }
        }
    }

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
    ) {
        if (!scope.isActive) scope = CoroutineScope(Dispatchers.Main) + Job()

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("playQueue called before player initialization, queuing request")
            scope.launch {
                playerInitialized.first { it }
                playQueue(queue, playWhenReady)
            }
            return
        }

        playQueueJob?.cancel()
        waitingForNetworkConnection.value = false
        retryJob?.cancel()
        retryCount = 0
        consecutivePlaybackErr = 0
        currentQueue = queue
        queueTitle = null
        val persistShuffleAcrossQueues = dataStore.get(PersistentShuffleAcrossQueuesKey, false)
        val previousShuffleEnabled = player.shuffleModeEnabled
        if (!persistShuffleAcrossQueues) {
            player.shuffleModeEnabled = false
        }
        player.repeatMode = Player.REPEAT_MODE_OFF

        originalQueueSize = 0
        if (queue.preloadItem != null) {
            player.setMediaItem(queue.preloadItem!!.toMediaItem())
            player.prepare()
            player.playWhenReady = playWhenReady
        }
        playQueueJob = scope.launch(SilentHandler) {
            val hideExplicit = dataStore.get(HideExplicitKey, false)
            val hideVideoSongs = dataStore.get(HideVideoSongsKey, false) ||
                dataStore.get(pushkar.chorus.music.constants.DataSaverEnabledKey, false)

            var initialStatus = withContext(Dispatchers.IO) {
                try {
                    queue.getInitialStatus()
                        .filterExplicit(hideExplicit)
                        .filterVideoSongs(hideVideoSongs)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null
                }
            }

            if (currentQueue !== queue) return@launch

            val preload = queue.preloadItem
            if (preload != null && (initialStatus == null || initialStatus.items.size <= 1)) {
                val radioQueue = YouTubeQueue.radio(preload)
                val radioStatus = withContext(Dispatchers.IO) {
                    try {
                        radioQueue.getInitialStatus()
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        null
                    }
                }
                if (currentQueue !== queue) return@launch
                if (radioStatus != null && radioStatus.items.size > (initialStatus?.items?.size ?: 0)) {
                    initialStatus = radioStatus
                    currentQueue = radioQueue
                }
            }

            val resolvedStatus = initialStatus ?: return@launch
            val filteredStatus = if (currentQueue is YouTubeQueue) {
                val preserveId = preload?.id
                    ?: resolvedStatus.items.getOrNull(resolvedStatus.mediaItemIndex)?.mediaId
                val filteredItems = filterRecentlyPlayedRecommendations(
                    items = resolvedStatus.items,
                    preserveMediaId = preserveId,
                )
                val mappedIdx = preserveId?.let { id ->
                    filteredItems.indexOfFirst { it.mediaId == id }.takeIf { it >= 0 }
                } ?: resolvedStatus.mediaItemIndex.coerceIn(0, (filteredItems.size - 1).coerceAtLeast(0))
                resolvedStatus.copy(items = filteredItems, mediaItemIndex = mappedIdx)
            } else {
                resolvedStatus
            }
            if (filteredStatus.title != null) {
                queueTitle = filteredStatus.title
            }
            if (filteredStatus.items.isEmpty()) return@launch

            originalQueueSize = filteredStatus.items.size
            if (preload != null) {
                val matchIndex = filteredStatus.items.indexOfFirst { it.mediaId == preload.id }
                    .takeIf { it >= 0 }
                if (matchIndex != null) {
                    if (matchIndex > 0) {
                        player.addMediaItems(0, filteredStatus.items.subList(0, matchIndex))
                    }
                    if (matchIndex + 1 < filteredStatus.items.size) {
                        player.addMediaItems(
                            filteredStatus.items.subList(matchIndex + 1, filteredStatus.items.size)
                        )
                    }
                } else {
                    player.addMediaItems(filteredStatus.items)
                }
                resyncCastQueueIfCasting()
            } else {
                val safeIndex =
                    filteredStatus.mediaItemIndex.coerceIn(0, (filteredStatus.items.size - 1).coerceAtLeast(0))
                player.setMediaItems(
                    filteredStatus.items,
                    safeIndex,
                    filteredStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
            }

            if (player.shuffleModeEnabled) {
                val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
            }
        }
    }

    private fun resyncCastQueueIfCasting() {
        if (castConnectionHandler?.isCasting?.value == true) {
            castConnectionHandler?.loadCurrentMedia()
        }
    }

    fun startRadioSeamlessly() {

        if (!playerInitialized.value) {
            Timber.tag(TAG).w("startRadioSeamlessly called before player initialization")
            return
        }

        val currentMediaMetadata = player.currentMetadata ?: return

        val currentIndex = player.currentMediaItemIndex
        val currentMediaId = currentMediaMetadata.id

        scope.launch(SilentHandler) {

            val radioQueue = YouTubeQueue(
                endpoint = WatchEndpoint(
                    videoId = currentMediaId
                )
            )

            try {
                val initialStatus = withContext(Dispatchers.IO) {
                    radioQueue.getInitialStatus()
                        .filterExplicit(dataStore.get(HideExplicitKey, false))
                        .filterVideoSongs(
                            dataStore.get(
                                HideVideoSongsKey,
                                false
                            ) || dataStore.get(pushkar.chorus.music.constants.DataSaverEnabledKey, false)
                        )
                }

                if (initialStatus.title != null) {
                    queueTitle = initialStatus.title
                }

                val radioItems = filterRecentlyPlayedRecommendations(
                    items = initialStatus.items.filter { item ->
                        item.mediaId != currentMediaId
                    },
                )

                if (radioItems.isNotEmpty()) {
                    val itemCount = player.mediaItemCount

                    if (itemCount > currentIndex + 1) {
                        player.removeMediaItems(currentIndex + 1, itemCount)
                    }

                    player.addMediaItems(currentIndex + 1, radioItems)
                    if (player.shuffleModeEnabled) {
                        val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                        applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                    }
                }

                currentQueue = radioQueue
            } catch (e: Exception) {

                try {
                    val nextResult = withContext(Dispatchers.IO) {
                        YouTube.next(WatchEndpoint(videoId = currentMediaId)).getOrNull()
                    }
                    nextResult?.relatedEndpoint?.let { relatedEndpoint ->
                        val relatedPage = withContext(Dispatchers.IO) {
                            YouTube.related(relatedEndpoint).getOrNull()
                        }
                        relatedPage?.songs?.let { songs ->
                            val radioItems = songs
                                .filter { it.id != currentMediaId }
                                .map { it.toMediaItem() }
                                .filterExplicit(dataStore.get(HideExplicitKey, false))
                                .filterVideoSongs(
                                    dataStore.get(
                                        HideVideoSongsKey,
                                        false
                                    ) || dataStore.get(pushkar.chorus.music.constants.DataSaverEnabledKey, false)
                                )

                            if (radioItems.isNotEmpty()) {
                                val itemCount = player.mediaItemCount
                                if (itemCount > currentIndex + 1) {
                                    player.removeMediaItems(currentIndex + 1, itemCount)
                                }
                                player.addMediaItems(currentIndex + 1, radioItems)
                                if (player.shuffleModeEnabled) {
                                    val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                                    applyShuffleOrder(
                                        player.currentMediaItemIndex,
                                        player.mediaItemCount,
                                        shufflePlaylistFirst
                                    )
                                }
                            }
                        }
                    }
                } catch (_: Exception) {

                }
            }
        }
    }

    fun getAutomixAlbum(albumId: String) {
        scope.launch(SilentHandler) {
            YouTube
                .album(albumId)
                .onSuccess {
                    getAutomix(it.album.playlistId)
                }
        }
    }

    fun getAutomix(playlistId: String) {
        if (dataStore.get(SimilarContent, true) &&
            player.repeatMode != REPEAT_MODE_ALL
        ) {
            scope.launch(SilentHandler) {
                try {

                    YouTube.next(WatchEndpoint(playlistId = playlistId))
                        .onSuccess { firstResult ->
                            YouTube.next(WatchEndpoint(playlistId = firstResult.endpoint.playlistId))
                                .onSuccess { secondResult ->
                                    automixItems.value = filterRecentlyPlayedRecommendations(
                                        secondResult.items.map { song -> song.toMediaItem() }
                                    )
                                }
                                .onFailure {

                                    if (firstResult.items.isNotEmpty()) {
                                        automixItems.value = filterRecentlyPlayedRecommendations(
                                            firstResult.items.map { song -> song.toMediaItem() }
                                        )
                                    }
                                }
                        }
                        .onFailure {

                            val currentSong = player.currentMetadata
                            if (currentSong != null) {

                                YouTube.next(
                                    WatchEndpoint(
                                        videoId = currentSong.id
                                    )
                                ).onSuccess { radioResult ->
                                    val filteredItems = filterRecentlyPlayedRecommendations(
                                        radioResult.items
                                            .filter { it.id != currentSong.id }
                                            .map { it.toMediaItem() }
                                    )
                                    if (filteredItems.isNotEmpty()) {
                                        automixItems.value = filteredItems
                                    }
                                }.onFailure {

                                    YouTube.next(WatchEndpoint(videoId = currentSong.id))
                                        .getOrNull()?.relatedEndpoint?.let { relatedEndpoint ->
                                            YouTube.related(relatedEndpoint).onSuccess { relatedPage ->
                                                val relatedItems = filterRecentlyPlayedRecommendations(
                                                    relatedPage.songs
                                                        .filter { it.id != currentSong.id }
                                                        .map { it.toMediaItem() }
                                                )
                                                if (relatedItems.isNotEmpty()) {
                                                    automixItems.value = relatedItems

                                                }
                                            }
                                        }
                                }
                            }
                        }
                } catch (_: Exception) {

                }
            }
        }
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixItems.value =
            automixItems.value.toMutableList().apply {
                removeAt(position)
            }
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixItems.value = emptyList()
        crossmixController?.onTrackTransition(isAuto = false)
    }

    fun playNext(items: List<MediaItem>) {
        val isCasting = castConnectionHandler?.isCasting?.value == true
        Timber.d("CastFlow.playNext: items=${items.size}, isCasting=$isCasting, playerItemCount=${player.mediaItemCount}")

        if ((player.mediaItemCount == 0 || player.playbackState == STATE_IDLE) && !isCasting) {
            Timber.d("CastFlow.playNext: empty queue, setting items directly")
            player.setMediaItems(items)
            player.prepare()
            player.play()
            return
        }

        removeDuplicateTracksFromQueue(items)

        val insertIndex = player.currentMediaItemIndex + 1
        val shuffleEnabled = player.shuffleModeEnabled

        player.addMediaItems(insertIndex, items)
        player.prepare()
        if (isCasting) {
            Timber.d("CastFlow.playNext: dispatching insertItemsAfterCurrent to Cast")
            scope.launch {
                castConnectionHandler?.insertItemsAfterCurrent(items)
            }
        }

        if (shuffleEnabled) {

            val timeline = player.currentTimeline
            if (!timeline.isEmpty) {
                val size = timeline.windowCount
                val currentIndex = player.currentMediaItemIndex

                val newIndices = (insertIndex until (insertIndex + items.size)).toSet()

                val orderAfter = mutableListOf<Int>()
                var idx = currentIndex
                while (true) {
                    idx = timeline.getNextWindowIndex(idx, Player.REPEAT_MODE_OFF, true)
                    if (idx == C.INDEX_UNSET) break
                    if (idx != currentIndex) orderAfter.add(idx)
                }

                val prevList = mutableListOf<Int>()
                var pIdx = currentIndex
                while (true) {
                    pIdx = timeline.getPreviousWindowIndex(pIdx, Player.REPEAT_MODE_OFF, true)
                    if (pIdx == C.INDEX_UNSET) break
                    if (pIdx != currentIndex) prevList.add(pIdx)
                }
                prevList.reverse()

                val existingOrder = (prevList + orderAfter).filter { it != currentIndex && it !in newIndices }

                val nextBlock = (insertIndex until (insertIndex + items.size)).toList()
                val finalOrder = IntArray(size)
                var pos = 0
                finalOrder[pos++] = currentIndex
                nextBlock.forEach { if (it in 0 until size) finalOrder[pos++] = it }
                existingOrder.forEach { if (pos < size) finalOrder[pos++] = it }

                if (pos < size) {
                    for (i in 0 until size) {
                        if (!finalOrder.contains(i)) {
                            finalOrder[pos++] = i
                            if (pos == size) break
                        }
                    }
                }

                player.setShuffleOrder(DefaultShuffleOrder(finalOrder, System.currentTimeMillis()))
            }
        }
    }

    private fun removeDuplicateTracksFromQueue(items: List<MediaItem>) {
        val itemIds = items.map { it.mediaId }.toSet()
        val currentIndex = player.currentMediaItemIndex
        val indicesToRemove = (0 until player.mediaItemCount).filter { i ->
            i != currentIndex && player.getMediaItemAt(i).mediaId in itemIds
        }
        indicesToRemove.sortedDescending().forEach { index ->
            player.removeMediaItem(index)
        }
    }

    fun addToQueue(items: List<MediaItem>) {
        val isCasting = castConnectionHandler?.isCasting?.value == true
        Timber.d("CastFlow.addToQueue: items=${items.size}, isCasting=$isCasting, playerItemCount=${player.mediaItemCount}")

        removeDuplicateTracksFromQueue(items)
        player.addMediaItems(items)
        if (isCasting) {
            Timber.d("CastFlow.addToQueue: dispatching appendItemsToCastQueue to Cast")
            scope.launch {
                castConnectionHandler?.appendItemsToCastQueue(items)
            }
        }

        if (player.shuffleModeEnabled) {
            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
        }
        player.prepare()
    }

    fun toggleLibrary() {
        scope.launch {
            val songToToggle = currentSong.first()
            songToToggle?.let {
                val isInLibrary = it.song.inLibrary != null
                val token = if (isInLibrary) it.song.libraryRemoveToken else it.song.libraryAddToken

                token?.let { feedbackToken ->
                    YouTube.feedback(listOf(feedbackToken))
                }

                database.query {
                    update(it.song.toggleLibrary())
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleLike() {
        scope.launch {
            val meta = currentMediaMetadata.value ?: player.currentMetadata ?: return@launch
            var existing = database.song(meta.id).first()
            if (existing == null) {
                database.query { insert(meta) }
                existing = kotlinx.coroutines.withTimeoutOrNull(1_000L) {
                    database.song(meta.id).first { it != null }
                }
            }
            existing?.let {
                val song = it.song.toggleLike()
                database.query {
                    update(song)
                    syncUtils.likeSong(song)
                }
                currentMediaMetadata.value = player.currentMetadata
            }
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private fun setupLoudnessEnhancer() {
        val audioSessionId = player.audioSessionId

        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) {
            Timber.tag(TAG)
                .w("setupLoudnessEnhancer: invalid audioSessionId ($audioSessionId), cannot create effect yet")
            return
        }

        if (loudnessEnhancer == null) {
            try {
                loudnessEnhancer = LoudnessEnhancer(audioSessionId)
                Timber.tag(TAG).d("LoudnessEnhancer created for sessionId=$audioSessionId")
            } catch (e: Exception) {
                reportException(e)
                loudnessEnhancer = null
                return
            }
        }

        scope.launch {
            if (!::player.isInitialized) return@launch
            try {
                val currentMediaId = withContext(Dispatchers.Main) {
                    player.currentMediaItem?.mediaId
                }

                val normalizeAudio = withContext(Dispatchers.IO) {
                    dataStore.data.map { it[AudioNormalizationKey] ?: false }.first()
                }

                if (normalizeAudio && currentMediaId != null) {
                    val format = withContext(Dispatchers.IO) {
                        database.format(currentMediaId).first()
                    }

                    Timber.tag(TAG).d("Audio normalization enabled: $normalizeAudio")
                    Timber.tag(TAG)
                        .d("Format loudnessDb: ${format?.loudnessDb}, perceptualLoudnessDb: ${format?.perceptualLoudnessDb}")

                    val loudness = format?.loudnessDb ?: format?.perceptualLoudnessDb

                    withContext(Dispatchers.Main) {
                        if (loudness != null) {
                            val loudnessDb = loudness.toFloat()
                            val targetGain = (-loudnessDb * 100).toInt()
                            val clampedGain = targetGain.coerceIn(MIN_GAIN_MB, MAX_GAIN_MB)

                            Timber.tag(TAG)
                                .d("Calculated raw normalization gain: $targetGain mB (from loudness: $loudnessDb)")

                            try {
                                loudnessEnhancer?.setTargetGain(clampedGain)
                                loudnessEnhancer?.enabled = true
                                Timber.tag(TAG).i("LoudnessEnhancer gain applied: $clampedGain mB")
                            } catch (e: Exception) {
                                Timber.tag(TAG).e(e, "Failed to apply loudness enhancement")
                                reportException(e)
                                releaseLoudnessEnhancer()
                            }
                        } else {
                            loudnessEnhancer?.enabled = false
                            Timber.tag(TAG)
                                .w("Normalization enabled but no loudness data available - no normalization applied")
                        }
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        loudnessEnhancer?.enabled = false
                        Timber.tag(TAG).d("setupLoudnessEnhancer: normalization disabled or mediaId unavailable")
                    }
                }
            } catch (e: Exception) {
                reportException(e)
                releaseLoudnessEnhancer()
            }
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
            Timber.tag(TAG).d("LoudnessEnhancer released")
        } catch (e: Exception) {
            reportException(e)
            Timber.tag(TAG).e(e, "Error releasing LoudnessEnhancer: ${e.message}")
        } finally {
            loudnessEnhancer = null
        }
    }

    private fun syncSystemAudioEffectSessionBroadcast(wanted: Boolean) {
        val currentSessionId = if (::player.isInitialized) {
            runCatching { player.audioSessionId }.getOrDefault(C.AUDIO_SESSION_ID_UNSET)
        } else {
            C.AUDIO_SESSION_ID_UNSET
        }

        if (wanted && isAudioEffectSessionOpened && currentSessionId != C.AUDIO_SESSION_ID_UNSET && currentSessionId > 0) {
            if (openedSystemEffectSessionId != currentSessionId) {
                if (openedSystemEffectSessionId > 0) {
                    sendBroadcast(
                        Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, openedSystemEffectSessionId)
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                        },
                    )
                }
                openedSystemEffectSessionId = currentSessionId
                sendBroadcast(
                    Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                        putExtra(AudioEffect.EXTRA_AUDIO_SESSION, currentSessionId)
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    },
                )
            }
        } else if (openedSystemEffectSessionId > 0) {
            val sessionToClose = openedSystemEffectSessionId
            openedSystemEffectSessionId = C.AUDIO_SESSION_ID_UNSET
            sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionToClose)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                },
            )
        }
    }

    override fun onAudioSessionIdChanged(audioSessionId: Int) {
        equalizerService.updateAudioSessionId(audioSessionId)
        setupLoudnessEnhancer()
        if (isAudioEffectSessionOpened) {
            syncSystemAudioEffectSessionBroadcast(equalizerService.shouldOpenSystemEffectSession())
        }
    }

    private fun openAudioEffectSession() {
        if (!isAudioEffectSessionOpened) {
            isAudioEffectSessionOpened = true
            setupLoudnessEnhancer()
        }
        syncSystemAudioEffectSessionBroadcast(equalizerService.shouldOpenSystemEffectSession())
    }

    private fun closeAudioEffectSession() {
        if (isAudioEffectSessionOpened) {
            isAudioEffectSessionOpened = false
            releaseLoudnessEnhancer()
        }
        syncSystemAudioEffectSessionBroadcast(false)
    }

    private var previousMediaItemIndex = C.INDEX_UNSET

    override fun onMediaItemTransition(
        mediaItem: MediaItem?,
        reason: Int,
    ) {
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
            if (cachedRepeatMode == REPEAT_MODE_ONE &&
                previousMediaItemIndex in 0 until player.mediaItemCount &&
                previousMediaItemIndex != player.currentMediaItemIndex
            ) {
                player.seekTo(previousMediaItemIndex, 0)
            }
        }
        previousMediaItemIndex = player.currentMediaItemIndex

        lastPlaybackSpeed = -1.0f
        crossmixController?.onTrackTransition(reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)

        preloadUpcomingItems()
        setupLoudnessEnhancer()

        discordUpdateJob?.cancel()

        scrobbleManager?.onSongStop()
        checkAndSubmitListenBrainzFinished()

        if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
            scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
            player.currentMediaItem?.mediaId?.let { mediaId ->
                if (listenBrainzCurrentMediaId != mediaId) {
                    listenBrainzCurrentMediaId = mediaId
                    listenBrainzCurrentStartTs = System.currentTimeMillis()
                }
                checkAndSubmitListenBrainzPlayingNow(mediaId)
            }
        }

        if (castConnectionHandler?.isCasting?.value == true &&
            castConnectionHandler?.isSyncingFromCast != true &&
            mediaItem != null
        ) {
            val metadata = mediaItem.metadata
            if (metadata != null) {
                Timber.d("CastFlow.onMediaItemTransition: mediaId=${metadata.id}, reason=$reason")
                val navigated = castConnectionHandler?.navigateToMediaIfInQueue(metadata.id) ?: false
                Timber.d("CastFlow.onMediaItemTransition: navigated=$navigated")
                if (!navigated) {
                    Timber.d("CastFlow.onMediaItemTransition: item not in Cast queue, calling loadMedia")
                    castConnectionHandler?.loadMedia(metadata)
                }
            }
        }

        if (dataStore.get(AutoLoadMoreKey, true) &&
            reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
            player.repeatMode != REPEAT_MODE_ALL
        ) {
            if (player.mediaItemCount - player.currentMediaItemIndex <= 5 && currentQueue.hasNextPage()) {
                scope.launch(SilentHandler) {
                    val mediaItems = withContext(Dispatchers.IO) {
                        val raw = currentQueue.nextPage()
                            .filterExplicit(dataStore.get(HideExplicitKey, false))
                            .filterVideoSongs(
                                dataStore.get(
                                    HideVideoSongsKey,
                                    false
                                ) || dataStore.get(pushkar.chorus.music.constants.DataSaverEnabledKey, false)
                            )
                        if (currentQueue is YouTubeQueue ||
                            currentQueue is pushkar.chorus.music.playback.queues.ArtistTopSongsQueue ||
                            currentQueue is pushkar.chorus.music.playback.queues.YouTubeAlbumRadio
                        ) {
                            filterRecentlyPlayedRecommendations(raw)
                        } else {
                            raw
                        }
                    }
                    if (player.playbackState != STATE_IDLE && mediaItems.isNotEmpty()) {
                        player.addMediaItems(mediaItems)
                        if (player.shuffleModeEnabled) {
                            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
                            applyShuffleOrder(player.currentMediaItemIndex, player.mediaItemCount, shufflePlaylistFirst)
                        }
                    }
                }
            } else if (
                currentQueue is YouTubeQueue &&
                !currentQueue.hasNextPage() &&
                player.mediaItemCount - player.currentMediaItemIndex <= 1
            ) {
                startRadioSeamlessly()
            }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    override fun onPlaybackStateChanged(
        @Player.State playbackState: Int,
    ) {

        if (playbackState == Player.STATE_ENDED) {
            if (cachedRepeatMode == REPEAT_MODE_ALL && player.mediaItemCount > 0) {
                player.seekTo(0, 0)
                player.prepare()
                player.play()
            }
        }

        if (dataStore.get(PersistentQueueKey, true) && !isSilenceSkipping) {
            saveQueueToDisk()
        }

        if (playbackState == Player.STATE_BUFFERING) {
            SmartTrackBuffer.setHolding(true)
        } else {
            SmartTrackBuffer.setHolding(false)
        }

        if (playbackState == Player.STATE_READY) {
            consecutivePlaybackErr = 0
            retryCount = 0
            waitingForNetworkConnection.value = false
            retryJob?.cancel()

            player.currentMediaItem?.mediaId?.let { mediaId ->
                resetRetryCount(mediaId)
                Timber.tag(TAG).d("Playback successful for $mediaId, reset retry count")
            }
        }

        if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
            scrobbleManager?.onSongStop()
            checkAndSubmitListenBrainzFinished()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {

        if (playWhenReady && castConnectionHandler?.isCasting?.value == true) {
            player.pause()
            return
        }

        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
            if (playWhenReady) {
                isPausedByVolumeMute = false
            }

            if (!playWhenReady && !isPausedByVolumeMute) {
                wasPlayingBeforeVolumeMute = false
            }
        }

        if (playWhenReady) {
            setupLoudnessEnhancer()
            resumeRampJob?.cancel()
            if (!isMuted.value) {
                val targetVol = playerVolume.value
                resumeRampJob = scope.launch(Dispatchers.Main) {
                    val steps = 4
                    for (i in 1..steps) {
                        if (!player.playWhenReady || isMuted.value) break
                        player.volume = targetVol * (i.toFloat() / steps.toFloat())
                        delay(9L)
                    }
                    player.volume = if (isMuted.value) 0f else playerVolume.value
                }
            }
        } else {
            resumeRampJob?.cancel()
            resumeRampJob = null
        }
    }

    override fun onEvents(
        player: Player,
        events: Player.Events,
    ) {
        if (events.containsAny(
                Player.EVENT_PLAYBACK_STATE_CHANGED,
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                EVENT_TIMELINE_CHANGED,
                EVENT_POSITION_DISCONTINUITY
            )
        ) {
            val isBufferingOrReady =
                player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
            if (isBufferingOrReady && player.playWhenReady) {
                val focusGranted = requestAudioFocus()
                if (focusGranted) {
                    openAudioEffectSession()
                }
            } else {
                closeAudioEffectSession()
            }
        }

        if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            updateWidgetUI(player.isPlaying)
            lockscreenPlayerManager?.onPlaybackStateChanged(player.isPlaying)
            if (player.isPlaying) {
                startWidgetUpdates()
                acquireWifiLock()
            } else {
                stopWidgetUpdates()
                releaseWifiLock()
            }
            if (!player.isPlaying && !events.containsAny(
                    Player.EVENT_POSITION_DISCONTINUITY,
                    Player.EVENT_MEDIA_ITEM_TRANSITION
                )
            ) {
                scope.launch {
                    DiscordPresenceManager.stop()
                }
            }
        }

        if (events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            currentMediaMetadata.value = player.currentMetadata
        }

        if (events.containsAny(
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_IS_PLAYING_CHANGED
            ) && player.isPlaying
        ) {
            val mediaId = player.currentMetadata?.id
            if (mediaId != null) {
                scope.launch {

                    database.song(mediaId).first()?.let { song ->
                        ensurePresenceManager()
                    }
                }
            }
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
            val isJamGuest = com.music.chorus.sync.ChorusSyncManager.lt.state.value.role ==
                pushkar.chorus.music.sync.LtRole.GUEST
            if (!isJamGuest) {
                scrobbleManager?.onPlayerStateChanged(player.isPlaying, player.currentMetadata, duration = player.duration)

                if (player.isPlaying) {
                    player.currentMediaItem?.mediaId?.let { mediaId ->
                        if (listenBrainzCurrentMediaId != mediaId) {
                            checkAndSubmitListenBrainzFinished()
                            listenBrainzCurrentMediaId = mediaId
                            listenBrainzCurrentStartTs = System.currentTimeMillis()
                            scrobbleManager?.onSongStart(player.currentMetadata, duration = player.duration)
                        }
                        checkAndSubmitListenBrainzPlayingNow(mediaId)
                    }
                }
            }
        }

    }

    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        if (shuffleModeEnabled) {

            if (player.mediaItemCount == 0) return

            val shufflePlaylistFirst = dataStore.get(ShufflePlaylistFirstKey, false)
            val currentIndex = player.currentMediaItemIndex
            val totalCount = player.mediaItemCount

            applyShuffleOrder(currentIndex, totalCount, shufflePlaylistFirst)
        }

        if (dataStore.get(RememberShuffleAndRepeatKey, true)) {
            scope.launch {
                dataStore.edit { settings ->
                    settings[ShuffleModeKey] = shuffleModeEnabled
                }
            }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
    }

    private fun applyShuffleOrder(
        currentIndex: Int,
        totalCount: Int,
        shufflePlaylistFirst: Boolean
    ) {
        if (totalCount == 0) return

        if (shufflePlaylistFirst && originalQueueSize > 0 && originalQueueSize < totalCount) {

            val originalIndices = (0 until originalQueueSize).filter { it != currentIndex }.toMutableList()
            val addedIndices = (originalQueueSize until totalCount).filter { it != currentIndex }.toMutableList()

            originalIndices.shuffle()
            addedIndices.shuffle()

            val shuffledIndices = IntArray(totalCount)
            var pos = 0
            shuffledIndices[pos++] = currentIndex

            if (currentIndex < originalQueueSize) {
                originalIndices.forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            } else {
                (0 until originalQueueSize).shuffled().forEach { shuffledIndices[pos++] = it }
                addedIndices.forEach { shuffledIndices[pos++] = it }
            }
            player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
        } else {
            val shuffledIndices = IntArray(totalCount) { it }
            shuffledIndices.shuffle()

            val currentItemIndexInShuffled = shuffledIndices.indexOf(currentIndex)
            if (currentItemIndexInShuffled != -1) {
                val temp = shuffledIndices[0]
                shuffledIndices[0] = shuffledIndices[currentItemIndexInShuffled]
                shuffledIndices[currentItemIndexInShuffled] = temp
            }
            player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
        }
    }

    override fun onPlaybackParametersChanged(playbackParameters: PlaybackParameters) {
        super.onPlaybackParametersChanged(playbackParameters)
        if (playbackParameters.speed != lastPlaybackSpeed) {
            lastPlaybackSpeed = playbackParameters.speed
            discordUpdateJob?.cancel()

            discordUpdateJob = scope.launch {
                delay(1000)
                if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
                    currentSong.value?.let { song ->
                        ensurePresenceManager()
                    }
                }
            }
        }
    }

    private fun getHttpResponseCode(error: PlaybackException): Int? {
        var cause: Throwable? = error.cause
        while (cause != null) {
            if (cause is HttpDataSource.InvalidResponseCodeException) {
                return cause.responseCode
            }
            cause = cause.cause
        }
        return null
    }

    private fun isExpiredUrlError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 401 || responseCode == 403 || responseCode == 404 || responseCode == 410
    }

    private fun isRangeNotSatisfiableError(error: PlaybackException): Boolean {
        val responseCode = getHttpResponseCode(error)
        return responseCode == 416
    }

    private fun isPageReloadError(error: PlaybackException): Boolean {
        val errorMessage = error.message?.lowercase() ?: ""
        val causeMessage = error.cause?.message?.lowercase() ?: ""
        val innerCauseMessage = error.cause?.cause?.message?.lowercase() ?: ""

        val reloadKeywords = listOf(
            "page needs to be reloaded",
            "pagina deve essere ricaricata",
            "la pagina deve essere ricaricata",
            "page must be reloaded",
            "reload",
            "ricaricata"
        )

        return reloadKeywords.any { keyword ->
            errorMessage.contains(keyword) ||
                    causeMessage.contains(keyword) ||
                    innerCauseMessage.contains(keyword)
        }
    }

    private fun isNetworkRelatedError(error: PlaybackException): Boolean {

        if (isExpiredUrlError(error) || isRangeNotSatisfiableError(error) || isPageReloadError(error)) {
            return false
        }
        return error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_INVALID_HTTP_CONTENT_TYPE ||
                error.cause is java.net.ConnectException ||
                error.cause is java.net.UnknownHostException ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
    }

    private fun isAudioRendererError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                (error.cause as? PlaybackException)?.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                error.errorCode == PlaybackException.ERROR_CODE_FAILED_RUNTIME_CHECK
    }

    private fun isCacheOrStreamCorruptionError(error: PlaybackException): Boolean {
        return error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)

        if (!playerInitialized.value) {
            Timber.tag(TAG).e(error, "Player error occurred but player not initialized")
            return
        }

        val mediaId = player.currentMediaItem?.mediaId
        Timber.tag(TAG)
            .w(error, "Player error occurred for $mediaId: errorCode=${error.errorCode}, message=${error.message}")
        val isFallbackError = error.message?.contains("fallback", ignoreCase = true) == true
        if (!isFallbackError) {
            reportException(error)
        }

        if (mediaId != null && hasExceededRetryLimit(mediaId)) {
            Timber.tag(TAG).w("Song $mediaId has exceeded retry limit, skipping")
            markSongAsFailed(mediaId)
            handleFinalFailure()
            return
        }

        if (mediaId != null) {
            val failedEntry = songUrlCache.entries.firstOrNull { it.key.startsWith("${mediaId}_") }?.value
            val httpCode = getHttpResponseCode(error)
            if (failedEntry != null && httpCode != null) {
                YTPlayerUtils.onPlaybackRefused(
                    videoId = mediaId,
                    url = failedEntry.url,
                    clientKey = failedEntry.clientName,
                    responseCode = httpCode,
                )
            }
            performAggressiveCacheClear(mediaId)
        }

        when {
            isAudioRendererError(error) -> {
                Timber.tag(TAG).d("AudioTrack error detected (${error.errorCode}), performing safe recovery")
                handleAudioRendererError(mediaId)
                return
            }

            isRangeNotSatisfiableError(error) -> {
                Timber.tag(TAG).d("Range Not Satisfiable (416) detected, performing strict recovery")
                handleRangeNotSatisfiableError(mediaId)
                return
            }

            isCacheOrStreamCorruptionError(error) -> {
                Timber.tag(TAG).d("Cache or stream corruption detected, clearing cache and refreshing URL")
                handleExpiredUrlError(mediaId)
                return
            }

            isPageReloadError(error) -> {
                Timber.tag(TAG).d("Page reload error detected, performing strict recovery")
                handlePageReloadError(mediaId)
                return
            }

            isExpiredUrlError(error) -> {
                Timber.tag(TAG).d("Expired URL (403) detected, refreshing stream URL")
                handleExpiredUrlError(mediaId)
                return
            }

            !isNetworkConnected.value -> {
                Timber.tag(TAG).d("Network disconnected, waiting for connection")
                waitOnNetworkError()
                return
            }

            isNetworkRelatedError(error) -> {
                Timber.tag(TAG).d("Network-related error detected, handling as generic IO error")
                handleGenericIOError(mediaId)
                return
            }
        }

        if (error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
            error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
        ) {
            Timber.tag(TAG).d("IO error detected (${error.errorCode}), attempting recovery")
            handleGenericIOError(mediaId)
            return
        }

        if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
            Timber.tag(TAG).d("Auto-skipping to next track due to unrecoverable error")
            skipOnError()
        } else {
            Timber.tag(TAG).d("Stopping playback due to unrecoverable error")
            stopOnError()
        }
    }

    private fun performAggressiveCacheClear(mediaId: String) {
        Timber.tag(TAG).d("Performing aggressive cache clear for $mediaId")

        removeAllSongUrlCacheEntries(mediaId)
        SmartTrackBuffer.forget(mediaId)

        try {
            playerCache.removeResource(mediaId)
            Timber.tag(TAG).d("Cleared player cache for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear player cache for $mediaId")
        }

        try {
            YTPlayerUtils.forceRefreshForVideo(mediaId)
            Timber.tag(TAG).d("Cleared decryption caches for $mediaId")
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to clear decryption caches for $mediaId")
        }
    }

    private fun hasExceededRetryLimit(mediaId: String): Boolean {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        return currentRetries >= MAX_RETRY_PER_SONG
    }

    private fun incrementRetryCount(mediaId: String) {
        val currentRetries = currentMediaIdRetryCount[mediaId] ?: 0
        currentMediaIdRetryCount[mediaId] = currentRetries + 1
        Timber.tag(TAG).d("Retry count for $mediaId: ${currentRetries + 1}/$MAX_RETRY_PER_SONG")
    }

    private fun resetRetryCount(mediaId: String) {
        currentMediaIdRetryCount.remove(mediaId)
        recentlyFailedSongs.remove(mediaId)
    }

    private fun markSongAsFailed(mediaId: String) {
        recentlyFailedSongs.add(mediaId)
        currentMediaIdRetryCount.remove(mediaId)

        failedSongsClearJob?.cancel()
        failedSongsClearJob = scope.launch {
            delay(5 * 60 * 1000L)
            recentlyFailedSongs.clear()
            Timber.tag(TAG).d("Cleared recently failed songs list")
        }
    }

    private fun handleAudioRendererError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            try {

                val wasPlaying = player.playWhenReady
                player.pause()
                Timber.tag(TAG).d("Paused playback due to AudioTrack error")

                delay(RETRY_DELAY_MS * 3)

                if (!playerInitialized.value) {
                    Timber.tag(TAG).w("Player no longer initialized, aborting AudioTrack recovery")
                    return@launch
                }

                val currentIndex = player.currentMediaItemIndex
                if (currentIndex != C.INDEX_UNSET) {

                    val currentPosition = player.currentPosition
                    player.seekTo(currentIndex, currentPosition)
                    player.prepare()

                    Timber.tag(TAG).d("Retrying playback for $mediaId after AudioTrack error")

                    if (wasPlaying) {
                        delay(500)
                        if (hasAudioFocus && playerInitialized.value) {
                            if (castConnectionHandler?.isCasting?.value != true) {
                                player.play()
                            }
                        }
                    }
                } else {
                    Timber.tag(TAG).w("Invalid media item index during AudioTrack recovery")
                    handleFinalFailure()
                }
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error during AudioTrack error recovery")
                handleFinalFailure()
            }
        }
    }

    private fun handleRangeNotSatisfiableError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        val wasPlaying = player.playWhenReady
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(350L)
            performAggressiveCacheClear(mediaId)

            val currentIndex = player.currentMediaItemIndex
            if (currentIndex in 0 until player.mediaItemCount) {
                player.seekTo(currentIndex, 0)
                player.prepare()
                if (wasPlaying) player.play()
            }

            Timber.tag(TAG).d("Retrying playback for $mediaId after 416 error (from position 0)")
        }
    }

    private fun handlePageReloadError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        retryJob?.cancel()
        retryJob = scope.launch {
            Timber.tag(TAG).d("Handling page reload error for $mediaId")

            performAggressiveCacheClear(mediaId)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex in 0 until player.mediaItemCount) {
                player.seekTo(currentIndex, currentPosition)
                player.prepare()
            }

            Timber.tag(TAG).d("Retrying playback for $mediaId after page reload error")
        }
    }

    private fun handleExpiredUrlError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        val existingEntry = songUrlCache.entries.firstOrNull { it.key.startsWith("${mediaId}_") }?.value
        if (existingEntry != null) {
            YTPlayerUtils.onPlaybackRefused(
                videoId = mediaId,
                url = existingEntry.url,
                clientKey = existingEntry.clientName,
                responseCode = 403,
            )
        }
        removeAllSongUrlCacheEntries(mediaId)
        SmartTrackBuffer.forget(mediaId)
        Timber.tag(TAG).d("Cleared cached URL and SmartTrackBuffer for $mediaId")

        val wasPlaying = player.playWhenReady
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(350L)
            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex in 0 until player.mediaItemCount) {
                player.seekTo(currentIndex, currentPosition)
                player.prepare()
                if (wasPlaying) player.play()
            }

            Timber.tag(TAG).d("Retrying playback for $mediaId after expired/refused URL error")
        }
    }

    private fun handleGenericIOError(mediaId: String?) {
        if (mediaId == null) {
            handleFinalFailure()
            return
        }

        incrementRetryCount(mediaId)

        val wasPlaying = player.playWhenReady
        retryJob?.cancel()
        retryJob = scope.launch {
            delay(450L)
            performAggressiveCacheClear(mediaId)

            val currentPosition = player.currentPosition
            val currentIndex = player.currentMediaItemIndex
            if (currentIndex in 0 until player.mediaItemCount) {
                player.seekTo(currentIndex, currentPosition)
                player.prepare()
                if (wasPlaying) player.play()
            }

            Timber.tag(TAG).d("Retrying playback for $mediaId after generic IO error")
        }
    }

    private fun handleFinalFailure() {
        if (dataStore.get(AutoSkipNextOnErrorKey, false)) {
            Timber.tag(TAG).d("All recovery attempts exhausted, auto-skipping to next track")
            skipOnError()
        } else {
            Timber.tag(TAG).d("All recovery attempts exhausted, stopping playback")
            stopOnError()
        }
    }

    override fun onDeviceVolumeChanged(volume: Int, muted: Boolean) {
        super.onDeviceVolumeChanged(volume, muted)
        val pauseOnMute = dataStore.get(PauseOnMute, false)

        if ((volume == 0 || muted) && pauseOnMute) {
            if (player.isPlaying) {
                wasPlayingBeforeVolumeMute = true
                isPausedByVolumeMute = true
                player.pause()
            }
        } else if (volume > 0 && !muted && pauseOnMute) {
            if (wasPlayingBeforeVolumeMute && !player.isPlaying && castConnectionHandler?.isCasting?.value != true) {
                wasPlayingBeforeVolumeMute = false
                isPausedByVolumeMute = false
                player.play()
            }
        }
    }

    private fun createPlayerCacheDataSourceFactory(
        upstreamFactory: androidx.media3.datasource.DataSource.Factory =
            ChunkingDataSourceFactory(
                OkHttpDataSource.Factory(SharedHttpClient.client),
                STREAM_CHUNK_BYTES,
                onRefused = YTPlayerUtils::onPlaybackRefused,
            ),
    ): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(playerCache)
            .setUpstreamDataSourceFactory(upstreamFactory)
            .setCacheWriteDataSinkFactory(
                androidx.media3.datasource.cache.CacheDataSink.Factory()
                    .setCache(playerCache)
                    .setFragmentSize(CACHE_FRAGMENT_BYTES)
            )
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private fun createReadAheadCacheDataSourceFactory(): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(playerCache)
            .setUpstreamDataSourceFactory(
                ChunkingDataSourceFactory(
                    OkHttpDataSource.Factory(SharedHttpClient.client),
                    PREFETCH_CHUNK_BYTES,
                    onRefused = YTPlayerUtils::onPlaybackRefused,
                )
            )
            .setCacheWriteDataSinkFactory(
                androidx.media3.datasource.cache.CacheDataSink.Factory()
                    .setCache(playerCache)
                    .setFragmentSize(CACHE_FRAGMENT_BYTES)
            )

    private fun createCacheDataSource(
        upstreamFactory: androidx.media3.datasource.DataSource.Factory =
            ChunkingDataSourceFactory(
                OkHttpDataSource.Factory(SharedHttpClient.client),
                STREAM_CHUNK_BYTES,
                onRefused = YTPlayerUtils::onPlaybackRefused,
            ),
    ): CacheDataSource.Factory =
        CacheDataSource
            .Factory()
            .setCache(downloadCache)
            .setUpstreamDataSourceFactory(createPlayerCacheDataSourceFactory(upstreamFactory))
            .setCacheWriteDataSinkFactory(null)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)

    private var isSilenceSkipping = false

    private fun handleLongSilenceDetected() {
        if (!instantSilenceSkipEnabled.value) return
        scope.launch {
            if (silenceSkipJob?.isActive == true) return@launch
            silenceSkipJob = scope.launch {
                delay(200)
                performInstantSilenceSkip()
            }
        }
    }

    private suspend fun performInstantSilenceSkip() {
        val duration = player.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: return
        if (duration <= INSTANT_SILENCE_SKIP_STEP_MS) return

        isSilenceSkipping = true
        try {
            var hops = 0
            val silenceProcessor = playerSilenceProcessors[player] ?: return
            while (coroutineContext.isActive && instantSilenceSkipEnabled.value && silenceProcessor.isCurrentlySilent()) {
                val current = player.currentPosition
                val target = (current + INSTANT_SILENCE_SKIP_STEP_MS).coerceAtMost(duration - 500)

                if (target <= current) break

                silenceProcessor.resetTracking()
                player.seekTo(target)
                hops++

                if (hops >= 80 || target >= duration - 500) break

                delay(INSTANT_SILENCE_SKIP_SETTLE_MS)
            }
            if (hops > 0) {
                Timber.tag(TAG).d("Silence skip: jumped $hops times")
            }
        } finally {
            isSilenceSkipping = false
        }
    }

    private fun updateListenBrainz(
        title: String,
        artistNames: String,
        releaseName: String,
        durationMs: Long,
        isFinished: Boolean,
        startMs: Long = 0,
        endMs: Long = 0,
        positionMs: Long = 0
    ) {
        val cleanToken = listenBrainzToken.trim()
        if (!listenBrainzEnabled || cleanToken.isBlank()) return
        scope.launch {
            if (isFinished) {
                com.music.chorus.ui.screens.settings.ListenBrainzManager.submitFinished(
                    context = this@MusicService,
                    token = cleanToken,
                    title = title,
                    artistNames = artistNames,
                    releaseName = releaseName,
                    durationMs = durationMs,
                    startMs = startMs,
                    endMs = endMs
                )
            } else {
                com.music.chorus.ui.screens.settings.ListenBrainzManager.submitPlayingNow(
                    context = this@MusicService,
                    token = cleanToken,
                    title = title,
                    artistNames = artistNames,
                    releaseName = releaseName,
                    durationMs = durationMs,
                    positionMs = positionMs
                )
            }
        }
    }

    private fun currentPresenceSong(): Song? {
        val mediaId = player.currentMediaItem?.mediaId ?: return null
        return runBlocking(Dispatchers.IO) { database.song(mediaId).firstOrNull() }
    }

    private fun ensurePresenceManager() {
        if (DiscordPresenceManager.lastRpcStartTime != null && lastPresenceToken != null) {
            if (dataStore.get(EnableDiscordRPCKey, true) && dataStore.get(DiscordTokenKey, "").isNotBlank()) {
                DiscordPresenceManager.restart()
            }
            return
        }

        scope.launch {
            if (!dataStore.get(EnableDiscordRPCKey, true)) {
                if (DiscordPresenceManager.lastRpcStartTime != null) {
                    try {
                        DiscordPresenceManager.stop()
                    } catch (_: Exception) {
                    }
                    lastPresenceToken = null
                }
                return@launch
            }

            val key = dataStore.get(DiscordTokenKey, "")
            if (key.isBlank()) {
                if (DiscordPresenceManager.lastRpcStartTime != null) {
                    try {
                        DiscordPresenceManager.stop()
                    } catch (_: Exception) {
                    }
                    lastPresenceToken = null
                }
                return@launch
            }

            if (DiscordPresenceManager.lastRpcStartTime != null && lastPresenceToken == key) {
                return@launch
            }

            try {
                DiscordPresenceManager.stop()
                DiscordPresenceManager.start(
                    context = this@MusicService,
                    token = key,
                    songProvider = { currentPresenceSong() },
                    positionProvider = { player.currentPosition },
                    isPausedProvider = { !player.isPlaying }
                )
                lastPresenceToken = key
            } catch (ex: Exception) {
                Timber.tag(TAG).e(ex, "Failed to start presence manager")
            }
        }
    }

    private fun localMediaUri(dataSpec: DataSpec): android.net.Uri? {
        val requestUri = dataSpec.uri
        if (requestUri.toString().isLocalMediaId()) return requestUri

        return dataSpec.key
            ?.takeIf { it.isLocalMediaId() }
            ?.let { android.net.Uri.parse(it) }
    }

    private fun createResolvingUpstreamFactory(): androidx.media3.datasource.DataSource.Factory {
        val chunkedHttpFactory = ChunkingDataSourceFactory(
            OkHttpDataSource.Factory(SharedHttpClient.client),
            STREAM_CHUNK_BYTES,
            onRefused = YTPlayerUtils::onPlaybackRefused,
        )
        return ResolvingDataSource.Factory(chunkedHttpFactory) { dataSpec ->
            if (localMediaUri(dataSpec) != null) {
                return@Factory dataSpec
            }

            val mediaId = dataSpec.key ?: error("No media id")

            val shouldBypassCache = bypassCacheForQualityChange.contains(mediaId)
            val activeQualityInCache =
                songUrlCache.keys.find { it.startsWith("${mediaId}_") }?.substringAfter("_")?.let {
                    runCatching { pushkar.chorus.music.constants.AudioQuality.valueOf(it) }.getOrNull()
                }
            val lockedQuality = activeQualityInCache ?: audioQuality

            if (!shouldBypassCache) {
                songUrlCache["${mediaId}_${lockedQuality.name}"]?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
                    ?.let { entry ->
                        val headers = mutableMapOf("User-Agent" to entry.userAgent)
                        if (entry.clientName.substringBefore(":") in setOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")) {
                            headers["Origin"] = "https://music.youtube.com"
                            headers["Referer"] = "https://music.youtube.com/"
                        }
                        if (entry.includeCookie) {
                            YouTube.cookie?.let { cookie -> headers["Cookie"] = cookie }
                        }
                        scope.launch(Dispatchers.IO) { recoverSong(mediaId, isOfflinePlayback = true) }
                        return@Factory dataSpec.buildUpon()
                            .setUri(entry.url.toUri())
                            .setHttpRequestHeaders(headers)
                            .build()
                    }
            } else {
                Timber.tag("MusicService").i("BYPASSING CACHE for $mediaId due to quality change")
            }

            // Instant offline fast path: avoid network timeouts when offline and uncached.
            val hasNetwork = isNetworkConnected.value || connectivityObserver.isCurrentlyConnected()
            if (!hasNetwork) {
                throw PlaybackException(
                    getString(R.string.error_no_internet),
                    null,
                    PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                )
            }

            Timber.tag("MusicService").i("FETCHING STREAM: $mediaId | quality=$lockedQuality")
            val playbackData = runBlocking(Dispatchers.IO) {
                YTPlayerUtils.playerResponseForPlayback(
                    mediaId,
                    audioQuality = lockedQuality,
                    connectivityManager = connectivityManager
                )
            }.getOrElse { throwable ->
                when (throwable) {
                    is PlaybackException -> throw throwable

                    is java.net.ConnectException, is java.net.UnknownHostException -> {
                        throw PlaybackException(
                            getString(R.string.error_no_internet),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                        )
                    }

                    is java.net.SocketTimeoutException -> {
                        throw PlaybackException(
                            getString(R.string.error_timeout),
                            throwable,
                            PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT
                        )
                    }

                    else -> throw PlaybackException(
                        getString(R.string.error_unknown),
                        throwable,
                        PlaybackException.ERROR_CODE_REMOTE_ERROR
                    )
                }
            }

            val nonNullPlayback = requireNotNull(playbackData) {
                getString(R.string.error_unknown)
            }
            val format = nonNullPlayback.format
            val dbFormat = runBlocking(Dispatchers.IO) { database.format(mediaId).firstOrNull() }
            var targetCacheKey = mediaId
            if (dbFormat != null && shouldBypassCache) {
                Timber.tag(TAG).i("Bypassed cache. Using custom cache key to prevent intercept.")
                targetCacheKey = "${mediaId}_diff"
            }

            val cachedLength = androidx.media3.datasource.cache.ContentMetadata.getContentLength(
                downloadCache.getContentMetadata(mediaId)
            ).takeIf { it != androidx.media3.common.C.LENGTH_UNSET.toLong() } ?: dbFormat?.contentLength ?: -1L
            val isFullyDownloaded = cachedLength > 0 && downloadCache.isCached(mediaId, 0, cachedLength)

            val loudnessDb = nonNullPlayback.audioConfig?.loudnessDb
            val perceptualLoudnessDb = nonNullPlayback.audioConfig?.perceptualLoudnessDb

            if (!isFullyDownloaded || targetCacheKey == mediaId) {
                database.query {
                    upsert(
                        FormatEntity(
                            id = mediaId,
                            itag = format.itag,
                            mimeType = format.mimeType.split(";")[0],
                            codecs = format.mimeType.substringAfter("codecs=", "\"\"").substringBefore(";")
                                .removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: "unknown",
                            bitrate = format.bitrate,
                            sampleRate = format.audioSampleRate,
                            contentLength = format.contentLength ?: 0L,
                            loudnessDb = loudnessDb,
                            perceptualLoudnessDb = perceptualLoudnessDb,
                            playbackUrl = nonNullPlayback.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                        )
                    )
                }
            }
            scope.launch(Dispatchers.IO) { recoverSong(mediaId, nonNullPlayback) }

            if (bypassCacheForQualityChange.remove(mediaId)) {
                Timber.tag("MusicService").d("Cleared bypass cache flag for $mediaId after fresh fetch")
            }

            if (!isFullyDownloaded) {
                cacheQualityStore.setQuality(mediaId, lockedQuality, format.itag, format.bitrate)
                cacheChangeBus.notifyChanged()
            }

            val streamUrl = nonNullPlayback.streamUrl
            val matchedUserAgent = nonNullPlayback.userAgent.ifBlank { com.music.innertube.models.YouTubeClient.USER_AGENT_WEB }
            songUrlCache["${mediaId}_${lockedQuality.name}"] = CachedStreamUrl(
                url = streamUrl,
                expiresAtMs = System.currentTimeMillis() + (nonNullPlayback.streamExpiresInSeconds * 1000L),
                userAgent = matchedUserAgent,
                clientName = nonNullPlayback.clientName,
                includeCookie = nonNullPlayback.includeCookie,
            )

            val headers = mutableMapOf("User-Agent" to matchedUserAgent)
            if (nonNullPlayback.clientName.substringBefore(":") in setOf("WEB", "WEB_REMIX", "WEB_CREATOR", "TVHTML5")) {
                headers["Origin"] = "https://music.youtube.com"
                headers["Referer"] = "https://music.youtube.com/"
            }
            if (nonNullPlayback.includeCookie) {
                YouTube.cookie?.let { cookie -> headers["Cookie"] = cookie }
            }

            SmartTrackBuffer.startIfEligible(
                mediaId = targetCacheKey,
                streamUrl = streamUrl,
                headers = headers,
                bitrateBps = format.bitrate.toLong(),
                durationSec = nonNullPlayback.videoDetails?.lengthSeconds?.toIntOrNull(),
                onRefusal = { code ->
                    YTPlayerUtils.onPlaybackRefused(mediaId, streamUrl, nonNullPlayback.clientName, code)
                },
            )

            dataSpec.buildUpon()
                .setKey(targetCacheKey)
                .setUri(streamUrl.toUri())
                .setHttpRequestHeaders(headers)
                .build()
        }
    }

    private fun createDataSourceFactory(): androidx.media3.datasource.DataSource.Factory {
        val resolvingUpstream = createResolvingUpstreamFactory()
        val cachedFactory = SmartTrackBuffer.DataSourceFactory(createCacheDataSource(resolvingUpstream))
        val localFactory = DefaultDataSource.Factory(this, resolvingUpstream)
        return androidx.media3.datasource.DataSource.Factory {
            val cacheDs = cachedFactory.createDataSource()
            val localDs = localFactory.createDataSource()
            object : androidx.media3.datasource.DataSource {
                private var activeDs: androidx.media3.datasource.DataSource = cacheDs

                override fun addTransferListener(transferListener: androidx.media3.datasource.TransferListener) {
                    cacheDs.addTransferListener(transferListener)
                    localDs.addTransferListener(transferListener)
                }

                override fun open(dataSpec: DataSpec): Long {
                    val localUri = localMediaUri(dataSpec)
                    if (localUri != null) {
                        activeDs = localDs
                        val localDataSpec = if (dataSpec.uri == localUri) {
                            dataSpec
                        } else {
                            dataSpec.buildUpon().setUri(localUri).build()
                        }
                        return activeDs.open(localDataSpec)
                    }
                    val mediaId = dataSpec.key
                    if (mediaId != null) {
                        val isOnline = isNetworkConnected.value || connectivityObserver.isCurrentlyConnected()
                        val hasDownload = downloadCache.getCachedSpans(mediaId).isNotEmpty()
                        if (isOnline && !hasDownload) {
                            // Keep partial/prewarmed cache spans intact so prewarming and mid-song resumes stay instant.
                            // Corrupt spans are evicted only on actual playback/container/IO errors.
                            val cachedQuality = cacheQualityStore.getQuality(mediaId)?.quality
                            val wantsUpgrade = cachedQuality == pushkar.chorus.music.constants.AudioQuality.LOW && (
                                audioQuality == pushkar.chorus.music.constants.AudioQuality.HIGH ||
                                    (audioQuality == pushkar.chorus.music.constants.AudioQuality.AUTO &&
                                        !connectivityManager.isActiveNetworkMetered)
                                )
                            if (wantsUpgrade) {
                                bypassCacheForQualityChange.add(mediaId)
                                removeAllSongUrlCacheEntries(mediaId)
                                cacheQualityStore.remove(mediaId)
                            }
                        }
                        if (bypassCacheForQualityChange.contains(mediaId)) {
                            val _ = runCatching { playerCache.removeResource(mediaId) }
                        }
                    }
                    activeDs = cacheDs
                    return activeDs.open(dataSpec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                    activeDs.read(buffer, offset, length)

                override fun getUri(): android.net.Uri? = activeDs.uri

                override fun getResponseHeaders(): Map<String, List<String>> = activeDs.responseHeaders

                override fun close() {
                    activeDs.close()
                }
            }
        }
    }

    private var candidatePrewarmJob: kotlinx.coroutines.Job? = null

    /**
     * Pre-warms stream URLs and a small audio head chunk for visible Home/Search candidates
     * so tapping a song starts playback immediately without waiting for `player` + initial bytes.
     */
    fun prewarmCandidateTracks(mediaIds: List<String>, prebufferBytes: Long = 512L * 1024L) {
        val candidates = mediaIds.asSequence()
            .filter { it.isNotBlank() && !it.isLocalMediaId() }
            .distinct()
            .take(6)
            .toList()
        if (candidates.isEmpty() || !playerInitialized.value) return

        candidatePrewarmJob?.cancel()
        candidatePrewarmJob = scope.launch(Dispatchers.IO) {
            val warmedIds = kotlinx.coroutines.coroutineScope {
                candidates.map { mediaId ->
                    async {
                        if (!isActive || downloadCache.getCachedSpans(mediaId).isNotEmpty()) {
                            null
                        } else {
                            val warmed = kotlin.runCatching { prewarmAudioStream(mediaId) }.getOrDefault(false)
                            if (warmed) mediaId else null
                        }
                    }
                }.awaitAll()
            }

            if (!isActive || connectivityManager.isActiveNetworkMetered) return@launch
            val cacheFactory = createReadAheadCacheDataSourceFactory()
            warmedIds.filterNotNull().take(3).forEach { mediaId ->
                if (!isActive) return@launch
                if (playerCache.isCached(mediaId, 0, prebufferBytes)) return@forEach
                val cachedEntry = songUrlCache["${mediaId}_${audioQuality.name}"]
                    ?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
                    ?: return@forEach
                val headers = mutableMapOf("User-Agent" to cachedEntry.userAgent)
                if (cachedEntry.includeCookie) {
                    YouTube.cookie?.let { cookie -> headers["Cookie"] = cookie }
                }
                val _ = kotlin.runCatching {
                    val dataSpec = DataSpec.Builder()
                        .setUri(cachedEntry.url.toUri())
                        .setKey(mediaId)
                        .setPosition(0)
                        .setLength(prebufferBytes)
                        .setHttpRequestHeaders(headers)
                        .build()
                    CacheWriter(
                        cacheFactory.createDataSource(),
                        dataSpec,
                        null,
                        null,
                    ).cache()
                }
            }
        }
    }

    suspend fun prewarmAudioStream(mediaId: String): Boolean = withContext(Dispatchers.IO) {
        val lockedQuality = audioQuality
        val cacheKey = "${mediaId}_${lockedQuality.name}"
        val existing = songUrlCache[cacheKey]
        if (existing != null && existing.expiresAtMs > System.currentTimeMillis()) {
            return@withContext true
        }
        val playbackData = YTPlayerUtils.playerResponseForPlayback(
            mediaId,
            audioQuality = lockedQuality,
            connectivityManager = connectivityManager
        ).getOrNull() ?: return@withContext false

        val format = playbackData.format
        database.query {
            upsert(
                FormatEntity(
                    id = mediaId,
                    itag = format.itag,
                    mimeType = format.mimeType.split(";")[0],
                    codecs = format.mimeType.substringAfter("codecs=", "\"\"").substringBefore(";")
                        .removeSurrounding("\"").takeIf { it.isNotEmpty() } ?: "unknown",
                    bitrate = format.bitrate,
                    sampleRate = format.audioSampleRate,
                    contentLength = format.contentLength ?: 0L,
                    loudnessDb = playbackData.audioConfig?.loudnessDb,
                    perceptualLoudnessDb = playbackData.audioConfig?.perceptualLoudnessDb,
                    playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                )
            )
        }
        songUrlCache[cacheKey] = CachedStreamUrl(
            url = playbackData.streamUrl,
            expiresAtMs = System.currentTimeMillis() + (playbackData.streamExpiresInSeconds * 1000L),
            userAgent = playbackData.userAgent.ifBlank { com.music.innertube.models.YouTubeClient.USER_AGENT_WEB },
            clientName = playbackData.clientName,
            includeCookie = playbackData.includeCookie,
        )
        cacheQualityStore.setQuality(mediaId, lockedQuality, format.itag, format.bitrate)
        true
    }

    private fun createMediaSourceFactory() =
        DefaultMediaSourceFactory(
            createDataSourceFactory(),
            androidx.media3.extractor.DefaultExtractorsFactory()
        )

    private suspend fun filterRecentlyPlayedRecommendations(
        items: List<MediaItem>,
        preserveMediaId: String? = null,
    ): List<MediaItem> {
        if (items.isEmpty()) return items
        val recentIds = withContext(Dispatchers.IO) {
            runCatching { database.recentEventSongIds(10).toSet() }.getOrDefault(emptySet())
        }
        if (recentIds.isEmpty()) return items
        val filtered = items.filter { item ->
            item.mediaId == preserveMediaId || item.mediaId !in recentIds
        }
        return filtered.ifEmpty { items }
    }

    private fun createRenderersFactory(
        eqProcessor: CustomEqualizerAudioProcessor,
        reverbProcessor: SpatialReverbAudioProcessor,
        widenerProcessor: StereoWidenerAudioProcessor,
        spatial360Processor: Spatial360AudioProcessor = Spatial360AudioProcessor(),
        silenceProcessor: SilenceDetectorAudioProcessor,
        transitionFilter: pushkar.chorus.music.playback.mix.TransitionFilterProcessor = deckATransitionFilter,
    ) =
        object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean,
            ) = DefaultAudioSink
                .Builder(this@MusicService)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioTrackPlaybackParams)
                .setAudioOutputProvider(
                    androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
                        .Builder(this@MusicService)
                        .setAudioTrackBufferSizeProvider(
                            @Suppress("DEPRECATION")
                            DefaultAudioTrackBufferSizeProvider.Builder()
                                .setMinPcmBufferDurationUs(750_000)
                                .setMaxPcmBufferDurationUs(1_500_000)
                                .setPcmBufferMultiplicationFactor(4)
                                .build(),
                        )
                        .build(),
                )
                .setAudioProcessorChain(
                    DefaultAudioSink.DefaultAudioProcessorChain(

                        arrayOf(
                            eqProcessor,
                            widenerProcessor,
                            spatial360Processor,
                            reverbProcessor,
                            bassSwapProcessor,
                            transitionFilter,
                            silenceProcessor,
                        ),
                        SilenceSkippingAudioProcessor(
                            2_000_000L,
                            20_000f / 2_000_000f,
                            2_000_000L,
                            0,
                            256.toShort(),
                        ),
                        SonicAudioProcessor(),
                    ),
                ).build()
        }

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        // Songs played as a Jamming guest stay private — never pollute history, stats, or YouTube algorithm.
        // Only songs explicitly liked by the member enter their Liked library / algorithm.
        if (com.music.chorus.sync.ChorusSyncManager.lt.state.value.role == pushkar.chorus.music.sync.LtRole.GUEST) {
            return
        }
        if (eventTime.timeline.isEmpty || eventTime.windowIndex !in 0 until eventTime.timeline.windowCount) return
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem
        val historyDurationMs = 30000f

        if (playbackStats.totalPlayTimeMs >= historyDurationMs &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            database.query {
                incrementTotalPlayTime(mediaItem.mediaId, playbackStats.totalPlayTimeMs)
                try {
                    insert(
                        Event(
                            songId = mediaItem.mediaId,
                            timestamp = LocalDateTime.now(),
                            playTime = playbackStats.totalPlayTimeMs,
                            tzOffsetMinutes = java.time.OffsetDateTime.now().offset.totalSeconds / 60,
                            playbackSource = if (currentQueue is pushkar.chorus.music.playback.queues.YouTubeQueue) "YOUTUBE_QUEUE" else "LOCAL_OR_LIST_QUEUE",
                        ),
                    )
                } catch (_: SQLException) {
                }
            }
            scope.launch(Dispatchers.IO) {
                val activeAccount = com.music.chorus.auth.ChorusAccountManager
                    .observeActiveAccount(this@MusicService)
                    .firstOrNull()
                if (activeAccount != null) {
                    val meta = mediaItem.mediaMetadata
                    com.music.chorus.auth.AccountStatsStore.recordPlay(
                        context = this@MusicService,
                        userId = activeAccount.userId,
                        songId = mediaItem.mediaId,
                        title = meta.title?.toString().orEmpty(),
                        artist = meta.artist?.toString().orEmpty(),
                        thumbnailUrl = meta.artworkUri?.toString(),
                        durationPlayedMs = playbackStats.totalPlayTimeMs,
                    )
                }
            }
        }

        if (playbackStats.totalPlayTimeMs >= historyDurationMs) {
            scope.launch(Dispatchers.IO) {
                val playbackUrl = YTPlayerUtils.playerResponseForMetadata(mediaItem.mediaId, null)
                    .getOrNull()?.playbackTracking?.videostatsPlaybackUrl?.baseUrl
                playbackUrl?.let {
                    YouTube.registerPlayback(null, playbackUrl)
                        .onFailure {
                            reportException(it)
                        }
                }
            }
        }
    }

    private fun saveQueueToDisk() {
        if (player.mediaItemCount == 0) {
            Timber.tag(TAG).d("Skipping queue save - no media items")
            return
        }

        try {

            val persistQueue = currentQueue.toPersistQueue(
                title = queueTitle,
                items = player.mediaItems.mapNotNull { it.metadata },
                mediaItemIndex = player.currentMediaItemIndex,
                position = player.currentPosition
            )

            val persistAutomix =
                PersistQueue(
                    title = "automix",
                    items = automixItems.value.mapNotNull { it.metadata },
                    mediaItemIndex = 0,
                    position = 0,
                )

            val persistPlayerState = PersistPlayerState(
                playWhenReady = player.playWhenReady,
                repeatMode = player.repeatMode,
                shuffleModeEnabled = player.shuffleModeEnabled,
                volume = restorePlayerVolume(playerVolume.value),
                currentPosition = player.currentPosition,
                currentMediaItemIndex = player.currentMediaItemIndex,
                playbackState = player.playbackState
            )

            runCatching {
                filesDir.resolve(PERSISTENT_QUEUE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistQueue)
                    }
                }
                Timber.tag(TAG).d("Queue saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save queue")
                reportException(it)
            }

            runCatching {
                filesDir.resolve(PERSISTENT_AUTOMIX_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistAutomix)
                    }
                }
                Timber.tag(TAG).d("Automix saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save automix")
                reportException(it)
            }

            runCatching {
                filesDir.resolve(PERSISTENT_PLAYER_STATE_FILE).outputStream().use { fos ->
                    ObjectOutputStream(fos).use { oos ->
                        oos.writeObject(persistPlayerState)
                    }
                }
                Timber.tag(TAG).d("Player state saved successfully")
            }.onFailure {
                Timber.tag(TAG).e(it, "Failed to save player state")
                reportException(it)
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error during queue save operation")
            reportException(e)
        }
    }

    override fun onDestroy() {
        Timber.tag("ChorusLifecycle").d("MusicService.onDestroy()")
        isRunning = false
        crossmixController?.release()
        crossmixController = null
        standbyPlayer?.let { sp ->
            playerSilenceProcessors.remove(sp)
            val _ = runCatching { sp.release() }
        }
        standbyPlayer = null
        deckATransitionFilter.resetImmediate()
        deckBTransitionFilter.resetImmediate()
        lockscreenPlayerManager?.stop()
        lockscreenPlayerManager = null

        internalControllerFuture?.let {
            try {
                MediaController.releaseFuture(it)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error releasing internal controller on destroy")
            }
            internalControllerFuture = null
        }

        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
            lastRealMediaNotification = null
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(NOTIFICATION_ID)
            nm?.cancelAll()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error cancelling notifications on destroy")
        }

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {

        }
        val _ = runCatching { audioManager.unregisterAudioDeviceCallback(audioDeviceCallback) }
        castConnectionHandler?.release()
        if (dataStore.get(PersistentQueueKey, true)) {
            saveQueueToDisk()
        }
        DiscordPresenceManager.stop()
        if (::connectivityObserver.isInitialized) {
            val _ = runCatching { connectivityObserver.unregister() }
        }
        releaseWifiLock()
        abandonAudioFocus()
        releaseLoudnessEnhancer()
        syncSystemAudioEffectSessionBroadcast(false)
        equalizerService.release()
        if (::mediaSession.isInitialized && !isMediaSessionReleased) {
            isMediaSessionReleased = true
            try {
                removeSession(mediaSession)
            } catch (_: Exception) {}
            try {
                mediaSession.release()
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Failed releasing mediaSession on destroy")
            }
        }
        if (::player.isInitialized) {
            val _ = runCatching { player.removeListener(this) }
            if (::sleepTimer.isInitialized) {
                val _ = runCatching { player.removeListener(sleepTimer) }
            }
            playerSilenceProcessors.remove(player)
            val _ = runCatching { player.release() }
        }
        discordUpdateJob?.cancel()
        preloadJob?.cancel()
        retryJob?.cancel()
        silenceSkipJob?.cancel()
        failedSongsClearJob?.cancel()
        widgetUpdateJob?.cancel()
        scope.coroutineContext[kotlinx.coroutines.Job]?.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = super.onBind(intent) ?: binder

    fun teardownAndPurgeEverything() {
        Timber.tag(TAG).d("teardownAndPurgeEverything: terminating service, purging all notifications & media session")
        internalControllerFuture?.let {
            try {
                MediaController.releaseFuture(it)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error releasing internal controller")
            }
            internalControllerFuture = null
        }

        if (::player.isInitialized) {
            try {
                player.pause()
                player.stop()
                player.clearMediaItems()
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error stopping player")
            }
        }

        try {
            lockscreenPlayerManager?.stop()
            lockscreenPlayerManager = null
            sendBroadcast(Intent(LockscreenActivity.ACTION_DISMISS).setPackage(packageName))
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error dismissing lockscreen player")
        }

        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
            lastRealMediaNotification = null
            val nm = getSystemService(NotificationManager::class.java)
            nm?.cancel(NOTIFICATION_ID)
            nm?.cancelAll()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error cancelling notifications")
        }

        if (::mediaSession.isInitialized && !isMediaSessionReleased) {
            isMediaSessionReleased = true
            try {
                removeSession(mediaSession)
            } catch (_: Exception) {}
            try {
                mediaSession.release()
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error releasing mediaSession")
            }
        }

        try {
            DiscordPresenceManager.stop()
            discordUpdateJob?.cancel()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Error stopping discord presence")
        }

        stopSelf()
    }

    private fun releaseIdleStandbyPlayer() {
        if (isCrossmixTransitioning.value) return
        standbyPlayer?.let { sp ->
            playerSilenceProcessors.remove(sp)
            try {
                sp.release()
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Failed releasing idle standbyPlayer on trim")
            }
        }
        standbyPlayer = null
    }

    private fun trimSongUrlCache(clearAll: Boolean) {
        if (clearAll) {
            songUrlCache.clear()
            return
        }
        val now = System.currentTimeMillis()
        songUrlCache.entries.removeIf { it.value.expiresAtMs <= now }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Timber.tag("ChorusLifecycle").d("MusicService.onTrimMemory(level=$level)")
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            trimSongUrlCache(clearAll = false)
        }
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            releaseIdleStandbyPlayer()
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        trimSongUrlCache(clearAll = true)
        releaseIdleStandbyPlayer()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val removedClass = rootIntent?.component?.className
        if (removedClass == LockscreenActivity::class.java.name) {
            Timber.tag(TAG).d("onTaskRemoved ignored for LockscreenActivity task")
            return
        }
        val jamState = com.music.chorus.sync.ChorusSyncManager.lt.state.value
        val inActiveJamRoom = jamState.role != pushkar.chorus.music.sync.LtRole.NONE &&
            !jamState.roomCode.isNullOrBlank()
        if (inActiveJamRoom) {
            Timber.tag("ChorusLifecycle").d("MusicService.onTaskRemoved skipped — active Jamming room ${jamState.roomCode}")
            return
        }
        val stopOnTaskClear = dataStore.get(StopMusicOnTaskClearKey, true)
        Timber.tag("ChorusLifecycle").d("MusicService.onTaskRemoved(stopOnTaskClear=$stopOnTaskClear)")
        if (stopOnTaskClear) {
            try {
                sendBroadcast(Intent(LockscreenActivity.ACTION_DISMISS).setPackage(packageName))
                val nm = getSystemService(NotificationManager::class.java)
                nm?.cancel(LockscreenPlayerManager.LOCKSCREEN_NOTIFICATION_ID)
            } catch (_: Exception) {}
            teardownAndPurgeEverything()
        } else {
            if (::player.isInitialized && player.mediaItemCount > 0 &&
                player.playbackState != Player.STATE_IDLE && player.playbackState != Player.STATE_ENDED
            ) {
                return
            }
            super.onTaskRemoved(rootIntent)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? =
        if (::mediaSession.isInitialized && !isMediaSessionReleased) mediaSession else null

    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        val keepMediaCardVisible = ::player.isInitialized &&
            player.mediaItemCount > 0 &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        val effectiveForeground = startInForegroundRequired ||
            (keepMediaCardVisible && (isCurrentlyForeground || player.playWhenReady))
        try {
            super.onUpdateNotification(session, effectiveForeground)
            isCurrentlyForeground = effectiveForeground
            if (keepMediaCardVisible) {
                val nm = getSystemService(NotificationManager::class.java)
                if (nm?.activeNotifications?.any { it.id == NOTIFICATION_ID } != true) {
                    tryPromoteToForeground(lastRealMediaNotification ?: buildPlaceholderNotification(ongoing = true))
                }
                // Guard against Media3 async notification callback dropping id=888 after pause/next/prev/like/repeat.
                Handler(Looper.getMainLooper()).postDelayed(
                    {
                        if (!isMediaSessionReleased && ::player.isInitialized &&
                            player.mediaItemCount > 0 &&
                            player.playbackState != Player.STATE_IDLE &&
                            player.playbackState != Player.STATE_ENDED
                        ) {
                            val liveNm = getSystemService(NotificationManager::class.java)
                            if (liveNm?.activeNotifications?.any { it.id == NOTIFICATION_ID } != true) {
                                tryPromoteToForeground(lastRealMediaNotification ?: buildPlaceholderNotification(ongoing = true))
                            }
                        }
                    },
                    450L,
                )
            }
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is android.app.ForegroundServiceStartNotAllowedException
            ) {
                isCurrentlyForeground = false
                Timber.tag("ChorusLifecycle").w(e, "Suppressed ForegroundServiceStartNotAllowedException in onUpdateNotification")
                if (effectiveForeground) {
                    val _ = runCatching { super.onUpdateNotification(session, false) }
                }
            } else {
                throw e
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Always satisfy Context.startForegroundService() synchronously to prevent ANR on Android 12–16,
        // without flashing a placeholder over an already-promoted notification.
        if (!isCurrentlyForeground) {
            tryPromoteToForeground(buildPlaceholderNotification())
        }
        if (::mediaSession.isInitialized && !isMediaSessionReleased) {
            try {
                onUpdateNotification(mediaSession, player.playWhenReady || isCurrentlyForeground)
            } catch (e: Exception) {
                android.util.Log.e("ChorusNotif", "Failed to update media notification in onStartCommand", e)
            }
        }
        when (intent?.action) {
            MusicWidgetReceiver.ACTION_PLAY_PAUSE -> {
                if (::player.isInitialized) {
                    if (player.isPlaying) player.pause() else player.play()
                    updateWidgetUI(player.isPlaying)
                }
            }

            MusicWidgetReceiver.ACTION_LIKE -> {
                if (::player.isInitialized) {
                    toggleLike()
                }
            }

            MusicWidgetReceiver.ACTION_NEXT -> {
                if (::player.isInitialized) {
                    player.seekToNext()
                    updateWidgetUI(player.isPlaying)
                }
            }

            MusicWidgetReceiver.ACTION_PREVIOUS -> {
                if (::player.isInitialized) {
                    player.seekToPrevious()
                    updateWidgetUI(player.isPlaying)
                }
            }

            MusicWidgetReceiver.ACTION_UPDATE_WIDGET,
            TurntableWidgetReceiver.ACTION_UPDATE_TURNTABLE_WIDGET -> {
                if (::player.isInitialized) {
                    updateWidgetUI(player.isPlaying)
                }
            }

            PlaylistWidgetReceiver.ACTION_PLAY_TARGET -> {
                val targetType = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_TYPE)
                val targetId = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_ID).orEmpty()
                val targetTitle = intent.getStringExtra(PlaylistWidgetReceiver.EXTRA_TARGET_TITLE).orEmpty()
                if (!targetType.isNullOrBlank()) {
                    scope.launch(Dispatchers.IO) {
                        val items = when (targetType) {
                            PlaylistWidgetReceiver.TARGET_TYPE_LIKED ->
                                database.likedSongsByCreateDateAsc().firstOrNull()?.map { it.toMediaItem() }
                            PlaylistWidgetReceiver.TARGET_TYPE_DOWNLOADED ->
                                database.downloadedSongsByCreateDateAsc().firstOrNull()?.map { it.toMediaItem() }
                            PlaylistWidgetReceiver.TARGET_TYPE_TOP ->
                                database.mostPlayedSongs(0L, limit = 50).firstOrNull()?.map { it.toMediaItem() }
                            PlaylistWidgetReceiver.TARGET_TYPE_LOCAL ->
                                database.playlistSongs(targetId).firstOrNull()?.map { it.song.toMediaItem() }
                            else -> null
                        }
                        if (!items.isNullOrEmpty()) {
                            withContext(Dispatchers.Main) {
                                playQueue(
                                    pushkar.chorus.music.playback.queues.ListQueue(
                                        title = targetTitle,
                                        items = items,
                                        startIndex = 0,
                                    ),
                                )
                            }
                        } else if (
                            targetType == PlaylistWidgetReceiver.TARGET_TYPE_ONLINE ||
                            targetType == PlaylistWidgetReceiver.TARGET_TYPE_OFFLINE
                        ) {
                            withContext(Dispatchers.Main) {
                                val activityIntent = Intent(this@MusicService, MainActivity::class.java).apply {
                                    action = "pushkar.chorus.music.action.OPEN_WIDGET_TARGET"
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                    putExtra("extra_widget_target_type", targetType)
                                    putExtra("extra_widget_target_id", targetId)
                                }
                                val _ = runCatching { startActivity(activityIntent) }
                            }
                        }
                    }
                }
            }

            "pushkar.chorus.music.ACTION_CLEAR_SONG_CACHE" -> {
                val songId = intent.getStringExtra("songId")
                if (songId != null) {
                    songUrlCache.keys.filter { it.startsWith("${songId}_") }.forEach {
                        songUrlCache.remove(it)
                    }
                }
            }
        }

        return super.onStartCommand(intent, flags, startId)
    }

    private fun updateWidgetUI(isPlaying: Boolean) {
        scope.launch {
            if (!::player.isInitialized) return@launch
            try {
                val songData = currentSong.value
                val song = songData?.song
                val songTitle = song?.title ?: getString(R.string.no_song_playing)
                val artistName = songData?.artists?.joinToString(", ") { it.name } ?: getString(R.string.tap_to_open)
                val isLiked = songData?.song?.liked == true

                widgetManager.updateWidgets(
                    title = songTitle,
                    artist = artistName,
                    artworkUri = song?.thumbnailUrl,
                    isPlaying = isPlaying,
                    isLiked = isLiked,
                    duration = if (player.duration != C.TIME_UNSET) player.duration else 0,
                    currentPosition = player.currentPosition
                )
            } catch (e: Exception) {

            }
        }
    }

    private var widgetUpdateJob: Job? = null

    private fun startWidgetUpdates() {
        widgetUpdateJob?.cancel()
        val powerManager = getSystemService(Context.POWER_SERVICE) as? android.os.PowerManager
        if (powerManager != null && !powerManager.isInteractive) {
            return
        }
        widgetUpdateJob = scope.launch {
            while (isActive) {
                if (powerManager != null && !powerManager.isInteractive) {
                    break
                }
                if (player.isPlaying) {
                    updateWidgetUI(true)
                }
                delay(1_000)
            }
        }
    }

    private fun stopWidgetUpdates() {
        widgetUpdateJob?.cancel()
        widgetUpdateJob = null
    }

    private fun shareSong() {
        val songData = currentSong.value
        val songId = songData?.song?.id ?: return

        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=$songId")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(Intent.createChooser(shareIntent, null).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }

    suspend fun getStreamUrl(mediaId: String): String? {
        return withContext(Dispatchers.IO) {
            try {
                val playbackData = YTPlayerUtils.playerResponseForPlayback(
                    videoId = mediaId,
                    audioQuality = audioQuality,
                    connectivityManager = connectivityManager,
                ).getOrNull()
                playbackData?.streamUrl
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to get stream URL for Cast")
                null
            }
        }
    }

    private fun initializeCast() {
        if (dataStore.get(pushkar.chorus.music.constants.EnableGoogleCastKey, true)) {
            try {
                castConnectionHandler = CastConnectionHandler(this, scope, this)
                if (castConnectionHandler?.initialize() != true) {
                    castConnectionHandler?.release()
                    castConnectionHandler = null
                    timber.log.Timber.w("Google Cast not available on this device")
                } else {
                    timber.log.Timber.d("Google Cast initialized")
                }
            } catch (e: RuntimeException) {
                timber.log.Timber.e(e, "Google Play Services not available for Cast")
                castConnectionHandler?.release()
                castConnectionHandler = null
            } catch (e: Exception) {
                timber.log.Timber.e(e, "Failed to initialize Google Cast")
                castConnectionHandler?.release()
                castConnectionHandler = null
            }
        }
    }


    companion object {
        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"
        const val YOUTUBE_PLAYLIST = "youtube_playlist"
        const val SEARCH = "search"
        const val SHUFFLE_ACTION = "__shuffle__"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val ERROR_CODE_NO_STREAM = 1000001
        const val CHUNK_LENGTH = 512 * 1024L
        const val STREAM_CHUNK_BYTES = 1024 * 1024L
        const val PREFETCH_CHUNK_BYTES = 2 * 1024 * 1024L
        const val CACHE_FRAGMENT_BYTES = 1024 * 1024L
        const val START_PLAYBACK_MS = 500
        const val RESUME_PLAYBACK_MS = 2_000
        const val PRELOAD_BYTES = 1024 * 1024L
        const val PREFETCH_DELAY_MS = 8_000L
        const val QUEUE_RESOLVE_STAGGER_MS = 500L
        const val PERSISTENT_QUEUE_FILE = "persistent_queue.data"
        const val PERSISTENT_AUTOMIX_FILE = "persistent_automix.data"
        const val PERSISTENT_PLAYER_STATE_FILE = "persistent_player_state.data"
        const val MAX_CONSECUTIVE_ERR = 5
        const val MAX_RETRY_COUNT = 10

        private const val MAX_GAIN_MB = 200
        private const val MIN_GAIN_MB = -1200

        private const val TAG = "MusicService"

        @Volatile
        var isRunning = false
            private set
    }

    private var preloadJob: kotlinx.coroutines.Job? = null

    private fun preloadUpcomingItems() {
        val preloadEnabled = cachedPreloadEnabled
        if (!preloadEnabled) return
        if (!isNetworkConnected.value && !connectivityObserver.isCurrentlyConnected()) return

        val preloadLimit = cachedPreloadLimit
        val preloadLyrics = cachedPreloadLyrics

        val currentIndex = player.currentMediaItemIndex
        if (currentIndex == androidx.media3.common.C.INDEX_UNSET) return

        val limit = kotlin.math.min(preloadLimit, player.mediaItemCount - currentIndex - 1)
        if (limit <= 0) return

        val upcomingMediaIds = mutableListOf<String>()
        if (currentIndex >= 0) {
            for (i in 1..limit) {
                val targetIndex = currentIndex + i
                if (targetIndex in 0 until player.mediaItemCount) {
                    upcomingMediaIds.add(player.getMediaItemAt(targetIndex).mediaId)
                }
            }
        }

        preloadJob?.cancel()
        preloadJob = scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            kotlinx.coroutines.delay(PREFETCH_DELAY_MS)
            val preloadCacheDataSourceFactory = createReadAheadCacheDataSourceFactory()
            upcomingMediaIds.forEachIndexed { idx, mediaId ->
                if (!isActive) return@launch

                val isFullyDownloaded = downloadCache.getCachedSpans(mediaId).isNotEmpty()
                if (!mediaId.isLocalMediaId() && !isFullyDownloaded) {
                    val cacheKey = "${mediaId}_${audioQuality.name}"
                    var resolvedStreamUrl = songUrlCache[cacheKey]
                        ?.takeIf { it.expiresAtMs > System.currentTimeMillis() }
                        ?.url
                    var resolvedContentLength: Long? = null

                    if (resolvedStreamUrl == null) {
                        Timber.tag(TAG).d("Preloading stream for $mediaId")
                        val result = kotlin.runCatching {
                            pushkar.chorus.music.utils.YTPlayerUtils.playerResponseForPlayback(
                                videoId = mediaId,
                                audioQuality = audioQuality,
                                connectivityManager = connectivityManager
                            )
                        }.onFailure { e ->
                            if (e is kotlinx.coroutines.CancellationException) throw e
                        }.getOrNull()

                        result?.getOrNull()?.let { pd ->
                            resolvedStreamUrl = pd.streamUrl
                            resolvedContentLength = pd.format.contentLength
                            songUrlCache[cacheKey] = CachedStreamUrl(
                                url = pd.streamUrl,
                                expiresAtMs = System.currentTimeMillis() + (pd.streamExpiresInSeconds * 1000L),
                                userAgent = pd.userAgent.ifBlank { com.music.innertube.models.YouTubeClient.USER_AGENT_WEB },
                                clientName = pd.clientName,
                                includeCookie = pd.includeCookie,
                            )
                            Timber.tag(TAG).d("Preloaded stream for $mediaId")
                        }
                    }

                    // Only the immediate next track (n+1) spends bytes: 1 MB head first, then whole track on unmetered networks.
                    if (idx == 0 && isActive && resolvedStreamUrl != null) {
                        // Also prewarm the next track's album artwork into Coil disk cache for instant full-player & notification display.
                        val _ = runCatching {
                            val nextThumb = database.song(mediaId).first()?.thumbnailUrl
                            if (!nextThumb.isNullOrBlank()) {
                                val req = coil3.request.ImageRequest.Builder(this@MusicService)
                                    .data(nextThumb)
                                    .memoryCachePolicy(coil3.request.CachePolicy.ENABLED)
                                    .diskCachePolicy(coil3.request.CachePolicy.ENABLED)
                                    .build()
                                coil3.SingletonImageLoader.get(this@MusicService).enqueue(req)
                            }
                        }
                        val streamUrl = resolvedStreamUrl
                        val headers = mutableMapOf("User-Agent" to com.music.innertube.models.YouTubeClient.USER_AGENT_WEB)
                        YouTube.cookie?.let { cookie -> headers["Cookie"] = cookie }
                        if (!playerCache.isCached(mediaId, 0, PRELOAD_BYTES)) {
                            kotlin.runCatching {
                                val dataSpec = DataSpec.Builder()
                                    .setUri(streamUrl.toUri())
                                    .setKey(mediaId)
                                    .setPosition(0)
                                    .setLength(PRELOAD_BYTES)
                                    .setHttpRequestHeaders(headers)
                                    .build()
                                CacheWriter(
                                    preloadCacheDataSourceFactory.createDataSource(),
                                    dataSpec,
                                    null,
                                    null,
                                ).cache()
                                Timber.tag(TAG).d("Pre-buffered ${PRELOAD_BYTES / 1024} KB for $mediaId")
                                cacheChangeBus.notifyChanged()
                            }.onFailure { e ->
                                if (e is kotlinx.coroutines.CancellationException) throw e
                                Timber.tag(TAG).d(e, "Failed pre-buffering chunk for $mediaId")
                            }
                        }
                        val total = resolvedContentLength
                            ?: streamUrl.toUri().getQueryParameter("clen")?.toLongOrNull()
                        if (total != null && !connectivityManager.isActiveNetworkMetered) {
                            var pos = PRELOAD_BYTES
                            while (pos < total && isActive) {
                                val len = minOf(PREFETCH_CHUNK_BYTES, total - pos)
                                if (playerCache.getCachedBytes(mediaId, pos, len) < len) {
                                    val cachedOk = kotlin.runCatching {
                                        val chunkSpec = DataSpec.Builder()
                                            .setUri(streamUrl.toUri())
                                            .setKey(mediaId)
                                            .setPosition(pos)
                                            .setLength(len)
                                            .setHttpRequestHeaders(headers)
                                            .build()
                                        CacheWriter(
                                            preloadCacheDataSourceFactory.createDataSource(),
                                            chunkSpec,
                                            null,
                                            null,
                                        ).cache()
                                        playerCache.getCachedBytes(mediaId, pos, len) >= len
                                    }.getOrElse { e ->
                                        if (e is kotlinx.coroutines.CancellationException) throw e
                                        false
                                    }
                                    if (!cachedOk) break
                                }
                                pos += len
                            }
                        }
                    } else if (idx > 0) {
                        kotlinx.coroutines.delay(QUEUE_RESOLVE_STAGGER_MS)
                    }
                }

                if (preloadLyrics) {
                    val dbLyrics = database.lyrics(mediaId).firstOrNull()
                    if (dbLyrics == null) {
                        Timber.tag(TAG).d("Preloading lyrics for $mediaId")
                        val dbSong = database.song(mediaId).firstOrNull()
                        if (dbSong != null) {
                            val _ = kotlin.runCatching {
                                val metadata = pushkar.chorus.music.models.MediaMetadata(
                                    id = dbSong.song.id,
                                    title = dbSong.song.title,
                                    artists = dbSong.artists.map { artist ->
                                        pushkar.chorus.music.models.MediaMetadata.Artist(
                                            artist.id,
                                            artist.name
                                        )
                                    },
                                    duration = dbSong.song.duration,
                                    thumbnailUrl = dbSong.thumbnailUrl
                                )
                                val lyricsResult = lyricsHelper.getLyrics(metadata)
                                database.query {
                                    upsert(
                                        pushkar.chorus.music.db.entities.LyricsEntity(
                                            id = mediaId,
                                            lyrics = lyricsResult.lyrics,
                                            provider = lyricsResult.provider
                                        )
                                    )
                                }
                                Timber.tag(TAG).d("Preloaded lyrics for $mediaId")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun checkAndSubmitListenBrainzFinished() {
        listenBrainzCurrentMediaId?.let { mediaId ->
            val startTs = listenBrainzCurrentStartTs
            if (startTs > 0) {
                scope.launch {
                    val mediaMetadata = player.mediaItems.find { it.mediaId == mediaId }?.metadata
                    val dbSong = if (mediaMetadata == null) database.song(mediaId).firstOrNull() else null

                    val title = mediaMetadata?.title ?: dbSong?.song?.title ?: return@launch
                    val artistNames = mediaMetadata?.artists?.joinToString(" & ") { it.name }
                        ?: dbSong?.artists?.joinToString(" & ") { it.name } ?: ""
                    val releaseName = mediaMetadata?.album?.title ?: dbSong?.album?.title ?: ""
                    val durationMs = mediaMetadata?.duration?.takeIf { it != -1 }?.times(1000L)
                        ?: dbSong?.song?.duration?.takeIf { it != -1 }?.times(1000L) ?: 0L

                    updateListenBrainz(
                        title,
                        artistNames,
                        releaseName,
                        durationMs,
                        isFinished = true,
                        startMs = startTs,
                        endMs = System.currentTimeMillis()
                    )
                }
            }
        }
        listenBrainzCurrentStartTs = 0L
        listenBrainzCurrentMediaId = null
    }

    private fun checkAndSubmitListenBrainzPlayingNow(mediaId: String) {
        scope.launch {
            val mediaMetadata = player.mediaItems.find { it.mediaId == mediaId }?.metadata
            val dbSong = if (mediaMetadata == null) database.song(mediaId).firstOrNull() else null

            val title = mediaMetadata?.title ?: dbSong?.song?.title ?: return@launch
            val artistNames = mediaMetadata?.artists?.joinToString(" & ") { it.name }
                ?: dbSong?.artists?.joinToString(" & ") { it.name } ?: ""
            val releaseName = mediaMetadata?.album?.title ?: dbSong?.album?.title ?: ""
            val durationMs = mediaMetadata?.duration?.takeIf { it != -1 }?.times(1000L)
                ?: dbSong?.song?.duration?.takeIf { it != -1 }?.times(1000L) ?: 0L

            updateListenBrainz(title, artistNames, releaseName, durationMs, isFinished = false)
        }
    }
}
