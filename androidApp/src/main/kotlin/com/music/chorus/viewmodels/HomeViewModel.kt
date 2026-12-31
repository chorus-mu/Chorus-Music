package pushkar.chorus.music.viewmodels

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.Artist
import com.music.innertube.models.PlaylistItem
import com.music.innertube.models.SongItem
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import androidx.media3.common.MediaItem
import pushkar.chorus.music.extensions.toMediaItem
import pushkar.chorus.music.home.HomeAlgorithm
import com.music.innertube.models.WatchEndpoint
import com.music.innertube.models.BrowseEndpoint
import com.music.innertube.models.YTItem
import com.music.innertube.models.filterExplicit
import com.music.innertube.models.filterVideoSongs
import com.music.innertube.models.filterYoutubeShorts
import com.music.innertube.pages.ExplorePage
import com.music.innertube.pages.HomePage
import com.music.innertube.utils.completed
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.constants.QuickPicks
import pushkar.chorus.music.constants.QuickPicksKey
import pushkar.chorus.music.db.MusicDatabase
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.LocalItem
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.db.entities.SpeedDialItem
import pushkar.chorus.music.extensions.filterVideoSongs
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.models.SimilarRecommendation
import pushkar.chorus.music.utils.SyncUtils
import pushkar.chorus.music.utils.dataStore
import pushkar.chorus.music.utils.get
import pushkar.chorus.music.utils.reportException
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.random.Random

data class DailyDiscoverItem(
    val seed: Song,
    val recommendation: YTItem,
    val relatedEndpoint: BrowseEndpoint?
)

data class CommunityPlaylistItem(
    val playlist: PlaylistItem,
    val songs: List<SongItem>
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext val context: Context,
    val database: MusicDatabase,
    val syncUtils: SyncUtils,
    @pushkar.chorus.music.di.PlayerCache private val playerCache: androidx.media3.datasource.cache.SimpleCache,
    @pushkar.chorus.music.di.DownloadCache private val downloadCache: androidx.media3.datasource.cache.SimpleCache,
    private val cacheChangeBus: pushkar.chorus.music.playback.CacheChangeBus,
    private val networkConnectivity: pushkar.chorus.music.utils.NetworkConnectivityObserver,
) : ViewModel() {
    val isRefreshing = MutableStateFlow(false)
    val isLoading = MutableStateFlow(true)
    val isRandomizing = MutableStateFlow(false)

    private val quickPicksEnum = context.dataStore.data.map {
        it[QuickPicksKey].toEnum(QuickPicks.QUICK_PICKS)
    }.distinctUntilChanged()

    private val quickPicksSource = MutableStateFlow<List<Song>?>(null)
    private val homeFilterPrefs = context.dataStore.data.map { prefs ->
        Pair(prefs[HideExplicitKey] ?: false, prefs[HideVideoSongsKey] ?: false)
    }.distinctUntilChanged()
    val quickPicks: StateFlow<List<Song>?> =
        combine(quickPicksSource, homeFilterPrefs) { songs, (hideExplicit, _) ->
            songs?.filter { song ->
                val songAlbum = song.album
                val hasProperAlbum =
                    (!song.song.albumId.isNullOrBlank() && !song.song.albumName.isNullOrBlank()) ||
                        (songAlbum != null && songAlbum.title.isNotBlank())
                hasProperAlbum &&
                    (!hideExplicit || !song.song.explicit) &&
                    !song.song.isVideo &&
                    song.song.thumbnailUrl?.contains("ytimg.com", ignoreCase = true) != true
            }?.distinctBy { it.id }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val networkSemaphore = Semaphore(HomeAlgorithm.NETWORK_CONCURRENCY_LIMIT)
    private val accountPlaylistMutex = Mutex()

    private suspend fun <T> throttledNetworkCall(block: suspend () -> T): T? =
        networkSemaphore.withPermit {
            withTimeoutOrNull(HomeAlgorithm.NETWORK_CALL_TIMEOUT_MS) {
                block()
            }
        }
    val dailyDiscover = MutableStateFlow<List<DailyDiscoverItem>?>(null)
    val forgottenFavorites = MutableStateFlow<List<Song>?>(null)
    val keepListening = MutableStateFlow<List<LocalItem>?>(null)
    val similarRecommendations = MutableStateFlow<List<SimilarRecommendation>?>(null)
    val accountPlaylists = MutableStateFlow<List<PlaylistItem>?>(null)
    val homePage = MutableStateFlow<HomePage?>(
        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedHomePage()
    )
    val explorePage = MutableStateFlow<ExplorePage?>(
        pushkar.chorus.music.ui.utils.MediaMetadataResolver.getCachedExplorePage()
    )
    val communityPlaylists = MutableStateFlow<List<CommunityPlaylistItem>?>(null)
    val selectedChip = MutableStateFlow<HomePage.Chip?>(null)
    private val previousHomePage = MutableStateFlow<HomePage?>(null)

    val allLocalItems = MutableStateFlow<List<LocalItem>>(emptyList())
    val allYtItems = MutableStateFlow<List<YTItem>>(emptyList())

    val downloadedSongs = database.downloadedSongs(pushkar.chorus.music.constants.SongSortType.CREATE_DATE, true).stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    private val _cachedSongs = MutableStateFlow<List<Song>>(emptyList())
    val cachedSongs: StateFlow<List<Song>> = _cachedSongs

    private suspend fun refreshCachedSongs() {
        try {
            val cachedIds = playerCache.keys.toSet()
            val downloadedIds = downloadCache.keys.toSet()
            val pureCacheIds = cachedIds.subtract(downloadedIds)

            val songs = if (pureCacheIds.isNotEmpty()) {
                database.getSongsByIds(pureCacheIds.toList())
            } else {
                emptyList()
            }

            val completeSongs = songs.filter { song ->
                val contentLength = song.format?.contentLength
                if (contentLength != null && contentLength > 0L) {
                    playerCache.isCached(song.song.id, 0, contentLength) ||
                        playerCache.getCachedBytes(song.song.id, 0, contentLength) >= (contentLength * 0.85).toLong()
                } else {
                    playerCache.getCachedBytes(song.song.id, 0, Long.MAX_VALUE) >= 256 * 1024L
                }
            }

            _cachedSongs.value = completeSongs
                .sortedByDescending { it.song.dateDownload ?: it.song.inLibrary ?: java.time.LocalDateTime.MIN }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
        }
    }

    private suspend fun buildOfflineHomeMirror() {
        refreshCachedSongs()
        val offlineSongs = (downloadedSongs.value + _cachedSongs.value + localSongs.value)
            .distinctBy { it.id }
        if (offlineSongs.isEmpty()) {
            quickPicksSource.value = emptyList()
            keepListening.value = emptyList()
            forgottenFavorites.value = emptyList()
            allLocalItems.value = emptyList()
            return
        }
        val daySeed = LocalDate.now().toEpochDay().toInt()
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val filtered = offlineSongs.filterVideoSongs(hideVideoSongs)

        val qp = HomeAlgorithm
            .seededShuffle(filtered, daySeed + 1)
            .take(16)
        quickPicksSource.value = qp

        val qpIds = qp.mapTo(HashSet()) { it.id }
        val offlineRemaining = filtered.filter { it.id !in qpIds }
        val forgotten = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(offlineRemaining.filter { it.song.liked }, daySeed + 2)
            .take(pushkar.chorus.music.home.HomeAlgorithm.FORGOTTEN_FAVORITES_MAX)
        forgottenFavorites.value = forgotten

        val klSongs = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(offlineRemaining, daySeed + 3)
            .take(pushkar.chorus.music.home.HomeAlgorithm.KEEP_LISTENING_SONGS)
        val offlineArtistIds = filtered.flatMap { s -> s.artists.map { it.id } }.toSet()
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 30
        val klArtists = database.mostPlayedArtists(fromTimeStamp).first()
            .filter { it.id in offlineArtistIds && it.artist.thumbnailUrl != null }
            .take(pushkar.chorus.music.home.HomeAlgorithm.KEEP_LISTENING_ARTISTS)
        keepListening.value = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(klSongs + klArtists, daySeed + 3)

        allLocalItems.value = (qp + forgotten + klSongs).distinctBy { it.id }
    }

    init {
        @OptIn(FlowPreview::class)
        viewModelScope.launch(Dispatchers.IO) {
            refreshCachedSongs()
            cacheChangeBus.events
                .debounce(300L)
                .collect {
                    refreshCachedSongs()
                    if (!networkConnectivity.isCurrentlyConnected()) {
                        buildOfflineHomeMirror()
                    }
                }
        }

        viewModelScope.launch(Dispatchers.IO) {
            var wasOnline = networkConnectivity.isCurrentlyConnected()
            networkConnectivity.networkStatus.collect { isOnline ->
                if (!isOnline) {
                    buildOfflineHomeMirror()
                } else if (!wasOnline) {
                    refresh()
                }
                wasOnline = isOnline
            }
        }
    }

    val localSongs = database.localSongs().stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val speedDialItems: StateFlow<List<YTItem>> =
        combine(database.speedDialDao.getAll(), keepListening, quickPicks) { pinned, keep, quick ->
            val filled = mutableListOf<YTItem>()
            val seenIds = HashSet<String>()
            val seenContentKeys = HashSet<String>()
            val targetSize = HomeAlgorithm.SPEED_DIAL_TOTAL_MAX

            fun contentKeyOf(title: String, artist: String?): String =
                "${title.lowercase().trim()}|${artist.orEmpty().lowercase().trim()}"

            fun tryAdd(item: YTItem, primaryArtist: String?) {
                if (filled.size >= targetSize) return
                val key = contentKeyOf(item.title, primaryArtist)
                if (!seenIds.add(item.id)) return
                if (key.isNotBlank() && !seenContentKeys.add(key)) return
                filled.add(item)
            }

            pinned.forEach { entity ->
                val ytItem = entity.toYTItem()
                if (ytItem is SongItem) {
                    tryAdd(ytItem, ytItem.artists.firstOrNull()?.name)
                }
            }

            if (filled.size < targetSize) {
                keep.orEmpty().forEach { item ->
                    if (filled.size >= targetSize) return@forEach
                    if (item is Song) {
                        tryAdd(
                            SongItem(
                                id = item.id,
                                title = item.title,
                                artists = item.artists.map { Artist(name = it.name, id = it.id) },
                                thumbnail = item.thumbnailUrl ?: "",
                                explicit = item.song.explicit,
                            ),
                            item.artists.firstOrNull()?.name,
                        )
                    }
                }
            }

            if (filled.size < targetSize && (pinned.isNotEmpty() || keep.orEmpty().any { it is Song })) {
                quick.orEmpty().forEach { song ->
                    if (filled.size >= targetSize) return@forEach
                    tryAdd(
                        SongItem(
                            id = song.id,
                            title = song.title,
                            artists = song.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = song.thumbnailUrl ?: "",
                            explicit = song.song.explicit,
                        ),
                        song.artists.firstOrNull()?.name,
                    )
                }
            }

            filled.take(targetSize)
        }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    fun buildHomeShufflePool(selectedChip: HomePage.Chip?, isOffline: Boolean): List<MediaItem> {
        if (isOffline) {
            return (downloadedSongs.value + _cachedSongs.value + localSongs.value)
                .distinctBy { it.id }
                .shuffled()
                .map { it.toMediaItem() }
        }

        val homeSongs = homePage.value?.sections
            ?.flatMap { it.items }
            ?.filterIsInstance<SongItem>()
            .orEmpty()
            .distinctBy { it.id }

        if (selectedChip != null && homeSongs.isNotEmpty()) {
            return homeSongs.shuffled().map { it.toMediaItem() }
        }

        val personalSongs = buildList<MediaItem> {
            quickPicks.value.orEmpty().forEach { add(it.toMediaItem()) }
            keepListening.value.orEmpty().filterIsInstance<Song>().forEach { add(it.toMediaItem()) }
            forgottenFavorites.value.orEmpty().forEach { add(it.toMediaItem()) }
            dailyDiscover.value.orEmpty().mapNotNull { it.recommendation as? SongItem }.forEach { add(it.toMediaItem()) }
        }.distinctBy { it.mediaId }

        val discoverySongs = buildList<MediaItem> {
            homeSongs.forEach { add(it.toMediaItem()) }
            similarRecommendations.value.orEmpty()
                .flatMap { it.items }
                .filterIsInstance<SongItem>()
                .forEach { add(it.toMediaItem()) }
        }.distinctBy { it.mediaId }

        val combined = if (personalSongs.isNotEmpty() || discoverySongs.isNotEmpty()) {
            val usePersonalFirst = personalSongs.isNotEmpty() &&
                (discoverySongs.isEmpty() || Random.nextFloat() < 0.8f)
            if (usePersonalFirst) {
                (personalSongs.shuffled() + discoverySongs.shuffled())
            } else {
                (discoverySongs.shuffled() + personalSongs.shuffled())
            }.distinctBy { it.mediaId }
        } else {
            (downloadedSongs.value + _cachedSongs.value + localSongs.value)
                .distinctBy { it.id }
                .shuffled()
                .map { it.toMediaItem() }
        }

        return combined
    }

    fun isSongAvailableOffline(songId: String): Boolean {
        return downloadCache.keys.contains(songId) || playerCache.keys.contains(songId)
    }

    suspend fun getRandomItem(): YTItem? {
        try {
            isRandomizing.value = true

            kotlinx.coroutines.delay(1000)

            val userSongs = mutableListOf<YTItem>()
            val otherSources = mutableListOf<YTItem>()

            quickPicks.value?.let { songs ->
                userSongs.addAll(songs.map { song ->
                    SongItem(
                        id = song.id,
                        title = song.title,
                        artists = song.artists.map { Artist(name = it.name, id = it.id) },
                        thumbnail = song.thumbnailUrl ?: "",
                        explicit = false
                    )
                })
            }

            keepListening.value?.let { items ->
                items.forEach { item ->
                    when (item) {
                        is Song -> userSongs.add(SongItem(
                            id = item.id,
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            thumbnail = item.thumbnailUrl ?: "",
                            explicit = false
                        ))
                        is Album -> otherSources.add(AlbumItem(
                            browseId = item.id,
                            playlistId = item.album.playlistId ?: "",
                            title = item.title,
                            artists = item.artists.map { Artist(name = it.name, id = it.id) },
                            year = item.album.year,
                            thumbnail = item.thumbnailUrl ?: ""
                        ))
                        else -> {}
                    }
                }
            }

            otherSources.addAll(allYtItems.value)

            val item = if (userSongs.isNotEmpty() && (otherSources.isEmpty() || Random.nextFloat() < 0.8f)) {
                userSongs.distinctBy { it.id }.shuffled().firstOrNull()
            } else {
                otherSources.distinctBy { it.id }.shuffled().firstOrNull()
            } ?: userSongs.firstOrNull() ?: otherSources.firstOrNull()

            return item
        } finally {
            isRandomizing.value = false
        }
    }

    val accountName = MutableStateFlow("Guest")
    val accountImageUrl = MutableStateFlow<String?>(null)

    fun togglePin(item: YTItem) {
        if (item !is SongItem) return
        viewModelScope.launch(Dispatchers.IO) {
            val speedDialItem = SpeedDialItem.fromYTItem(item)
            val isPinned = database.speedDialDao.isPinned(speedDialItem.id).first()
            if (isPinned) {
                database.speedDialDao.delete(speedDialItem.id)
            } else {
                database.speedDialDao.insert(speedDialItem)
            }
        }
    }

    private var lastProcessedCookie: String? = null

    private var isProcessingAccountData = false

    private suspend fun getDailyDiscover() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val likedSongs = database.likedSongsByCreateDateAsc().first()
        val seedSource = likedSongs.ifEmpty {
            database.mostPlayedSongs(0L, limit = 30, offset = 0).first()
        }
        if (seedSource.isEmpty()) return

        val daySeed = LocalDate.now().toEpochDay().toInt()
        val seeds = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(seedSource.distinctBy { it.id }, daySeed)
            .take(pushkar.chorus.music.home.HomeAlgorithm.DAILY_DISCOVER_SEEDS)

        val items = java.util.Collections.synchronizedList(mutableListOf<DailyDiscoverItem>())

        kotlinx.coroutines.coroutineScope {
            seeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = throttledNetworkCall {
                        YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    }
                    if (endpoint != null) {
                        throttledNetworkCall {
                            YouTube.related(endpoint)
                        }?.onSuccess { page ->
                            val recommendations = page.songs
                                .filter { item ->
                                    if (hideVideoSongs && item.isVideoSong) return@filter false
                                    if (item.explicit) return@filter false
                                    true
                                }
                                .shuffled()

                            val recommendation = recommendations.firstOrNull { rec ->
                                rec.id != seed.id
                            }

                            if (recommendation != null) {
                                items.add(
                                    DailyDiscoverItem(
                                        seed = seed,
                                        recommendation = recommendation,
                                        relatedEndpoint = endpoint
                                    )
                                )
                            }
                        }
                    }
                }
            }.forEach { it.join() }
        }

        dailyDiscover.value = items.toList().distinctBy { it.recommendation.id }.shuffled(Random(LocalDate.now().toEpochDay()))
    }

    private suspend fun getQuickPicks(usedIds: MutableSet<String> = mutableSetOf()) {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val mode = quickPicksEnum.first()
        val daySeed = LocalDate.now().toEpochDay().toInt()

        fun List<Song>.upgradeThumbs() = map {
            it.copy(song = it.song.copy(thumbnailUrl = it.song.thumbnailUrl?.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")))
        }

        fun List<Song>.filterQuickEligible() = filter { song ->
            (!hideExplicit || !song.song.explicit) &&
                !song.song.isVideo &&
                song.song.thumbnailUrl?.contains("ytimg.com", ignoreCase = true) != true &&
                (song.song.duration <= 0 || song.song.duration >= HomeAlgorithm.MIN_QUICK_PICK_SECONDS) &&
                HomeAlgorithm.isOfficialQuickPickTitle(song.song.title) &&
                song.id !in usedIds
        }

        val recentSong = database.events().first().firstOrNull()?.song
        val relatedLocal = if (recentSong != null && database.hasRelatedSongs(recentSong.id)) {
            database.relatedSongs(recentSong.id).filterQuickEligible()
        } else {
            emptyList()
        }

        val selected = if (mode == QuickPicks.LAST_LISTEN && relatedLocal.isNotEmpty()) {
            HomeAlgorithm.diversifyByKey(
                items = HomeAlgorithm.seededShuffle(relatedLocal, daySeed + 1),
                idOf = { it.id },
                keyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
                limit = HomeAlgorithm.QUICK_PICKS_MAX,
            )
        } else {
            val fromTimeStampCurrent = System.currentTimeMillis() - 86400000L * 7 * 4
            val allTime = database.mostPlayedSongs(0, limit = 50, offset = 0).first()
            val current = database.mostPlayedSongs(fromTimeStampCurrent, limit = 50, offset = 0).first()
            val mostPlayed = HomeAlgorithm.seededShuffle(
                (allTime + current).distinctBy { it.id }.filterQuickEligible(),
                daySeed + 1,
            )
            val forgottenSlice = HomeAlgorithm.seededShuffle(
                database.forgottenFavorites().first().filterQuickEligible(),
                daySeed + 2,
            ).take(HomeAlgorithm.QUICK_PICKS_FORGOTTEN_SLICE)

            val interleaved = HomeAlgorithm.interleave(
                listOf(
                    HomeAlgorithm.seededShuffle(relatedLocal, daySeed + 5),
                    forgottenSlice,
                    mostPlayed,
                )
            )
            HomeAlgorithm.diversifyByKey(
                items = interleaved,
                idOf = { it.id },
                keyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
                limit = HomeAlgorithm.QUICK_PICKS_MAX,
            )
        }.upgradeThumbs()

        val finalSelected = selected.ifEmpty {
            val localFallback = database.songs(
                pushkar.chorus.music.constants.SongSortType.CREATE_DATE,
                true,
            ).first().filterQuickEligible()
            HomeAlgorithm.diversifyByKey(
                items = HomeAlgorithm.seededShuffle(localFallback, daySeed + 7),
                idOf = { it.id },
                keyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
                limit = HomeAlgorithm.QUICK_PICKS_MAX,
            ).upgradeThumbs()
        }

        quickPicksSource.value = finalSelected
        usedIds.addAll(finalSelected.map { it.id })
    }

    private fun SongItem.toInMemorySong(): Song = Song(
        song = pushkar.chorus.music.db.entities.SongEntity(
            id = id,
            title = title,
            duration = duration ?: -1,
            thumbnailUrl = thumbnail.replace(Regex("=w\\d+-h\\d+"), "=w544-h544"),
            albumId = album?.id,
            albumName = album?.name,
            explicit = explicit,
            isVideo = isVideoSong,
        ),
        artists = artists
            .filter { it.name.isNotBlank() }
            .map { artist ->
                pushkar.chorus.music.db.entities.ArtistEntity(
                    id = artist.id?.takeIf { it.isNotBlank() }
                        ?: pushkar.chorus.music.db.entities.ArtistEntity.generateArtistId(),
                    name = artist.name,
                )
            },
    )

    private fun sectionPriorityScore(title: String): Int {
        val lower = title.lowercase()
        return when {
            "quick pick" in lower -> 100
            "trending" in lower || "chart" in lower || "hotlist" in lower -> 90
            "top" in lower || "hit" in lower || "popular" in lower -> 80
            "new release" in lower || "recommended" in lower -> 70
            else -> 10
        }
    }

    private fun SongItem.isAudioOnlyQuickPick(): Boolean {
        val dur = duration
        val itemAlbum = album
        val hasProperAlbum = itemAlbum != null && itemAlbum.id.isNotBlank() && itemAlbum.name.isNotBlank()
        return hasProperAlbum &&
            !isVideoSong &&
            !thumbnail.contains("ytimg.com", ignoreCase = true) &&
            (dur == null || dur <= 0 || dur >= HomeAlgorithm.MIN_QUICK_PICK_SECONDS) &&
            HomeAlgorithm.isOfficialQuickPickTitle(title)
    }

    private suspend fun fetchSeasonalAndLatestQuickPicks(hideExplicit: Boolean) {
        val today = LocalDate.now()
        val queries = HomeAlgorithm.seasonalQuickPickQueries(today.monthValue, today.year)
        val fetched = java.util.Collections.synchronizedList(mutableListOf<SongItem>())
        coroutineScope {
            queries.map { query ->
                launch(Dispatchers.IO) {
                    throttledNetworkCall {
                        YouTube.search(query, YouTube.SearchFilter.FILTER_SONG).getOrNull()
                    }?.items
                        ?.filterIsInstance<SongItem>()
                        ?.filter { item ->
                            (!hideExplicit || !item.explicit) &&
                                item.isAudioOnlyQuickPick() &&
                                item.album != null
                        }
                        ?.take(10)
                        ?.let { fetched.addAll(it) }
                }
            }.forEach { it.join() }
        }
        val daySeed = today.toEpochDay().toInt() + refreshSeed.value
        val seasonalPool = HomeAlgorithm.seededShuffle(fetched.distinctBy { it.id }, daySeed + 17)
            .map { it.toInMemorySong() }
        if (seasonalPool.isEmpty()) return

        val trendingPool = homePage.value?.sections
            ?.flatMap { it.items }
            ?.filterIsInstance<SongItem>()
            ?.filter { (!hideExplicit || !it.explicit) && it.isAudioOnlyQuickPick() }
            ?.distinctBy { it.id }
            ?.map { it.toInMemorySong() }
            .orEmpty()

        val personalPool = quickPicksSource.value.orEmpty()
        val forgottenPool = forgottenFavorites.value.orEmpty()
            .filter { (!hideExplicit || !it.song.explicit) && HomeAlgorithm.isOfficialQuickPickTitle(it.song.title) }

        val blended = HomeAlgorithm.blendQuickPicks(
            seasonal = seasonalPool,
            trending = trendingPool,
            personal = personalPool,
            forgotten = forgottenPool,
            idOf = { it.id },
            artworkKeyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
            artistKeyOf = { it.artists.firstOrNull()?.name?.lowercase()?.trim() },
            limit = HomeAlgorithm.QUICK_PICKS_MAX,
        )
        if (blended.isNotEmpty()) {
            quickPicksSource.value = blended
        }
    }

    /**
     * Fresh-install & sparse-history fallback: whenever Quick Picks has fewer than
     * [HomeAlgorithm.QUICK_PICKS_MAX] songs (empty DB or only 1-2 played songs), top it up
     * purely in memory from the live Home feed (no Room writes), prioritizing Quick Picks,
     * Trending, Charts, and Top Hits shelves in their natural ranked order.
     */
    private fun topUpQuickPicksFromHomePage(page: HomePage) {
        val current = quickPicksSource.value.orEmpty()
        if (current.size >= HomeAlgorithm.QUICK_PICKS_MAX) return

        val shuffleSeed = LocalDate.now().toEpochDay().toInt() + refreshSeed.value
        val perSectionSongs = page.sections
            .mapIndexedNotNull { index, section ->
                section.items
                    .filterIsInstance<SongItem>()
                    .filter { it.isAudioOnlyQuickPick() }
                    .distinctBy { it.id }
                    .takeIf { it.isNotEmpty() }
                    ?.let { HomeAlgorithm.seededShuffle(it, shuffleSeed + index * 31) }
            }
        val homeSongs = HomeAlgorithm.interleave(perSectionSongs).distinctBy { it.id }
        if (homeSongs.isEmpty()) return

        val existingIds = current.mapTo(HashSet()) { it.id }
        val candidates = current + homeSongs
            .filter { it.id !in existingIds }
            .map { it.toInMemorySong() }

        val toppedUp = HomeAlgorithm.diversifyByKey(
            items = candidates,
            idOf = { it.id },
            keyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
            limit = HomeAlgorithm.QUICK_PICKS_MAX,
        )
        quickPicksSource.update { existing ->
            val base = existing.orEmpty()
            if (base.size >= HomeAlgorithm.QUICK_PICKS_MAX) base
            else if (base.isEmpty()) toppedUp
            else {
                val baseIds = base.mapTo(HashSet()) { it.id }
                val extras = toppedUp.filter { it.id !in baseIds }
                (base + extras).take(HomeAlgorithm.QUICK_PICKS_MAX)
            }
        }
    }

    private suspend fun topUpQuickPicksFromPlaylistsIfSparse(page: HomePage) {
        if (quickPicksSource.value.orEmpty().size >= 3) return
        val playlists = page.sections
            .sortedByDescending { sectionPriorityScore(it.title) }
            .flatMap { section ->
                section.items
                    .filterIsInstance<PlaylistItem>()
                    .map { it to (sectionPriorityScore(section.title) + sectionPriorityScore(it.title)) }
            }
            .sortedByDescending { it.second }
            .map { it.first }
            .distinctBy { it.id }
            .take(2)
        if (playlists.isEmpty()) return

        val shuffleSeed = LocalDate.now().toEpochDay().toInt() + refreshSeed.value
        val fetchedLists = mutableListOf<List<SongItem>>()
        for ((index, playlist) in playlists.withIndex()) {
            throttledNetworkCall { YouTube.playlist(playlist.id).getOrNull() }
                ?.songs
                ?.filter { it.isAudioOnlyQuickPick() }
                ?.distinctBy { it.id }
                ?.takeIf { it.isNotEmpty() }
                ?.let { fetchedLists.add(HomeAlgorithm.seededShuffle(it, shuffleSeed + index * 17)) }
        }
        val fetchedSongs = HomeAlgorithm.interleave(fetchedLists).distinctBy { it.id }
        if (fetchedSongs.isEmpty()) return

        val current = quickPicksSource.value.orEmpty()
        val existingIds = current.mapTo(HashSet()) { it.id }
        val candidates = current + fetchedSongs
            .filter { it.id !in existingIds }
            .map { it.toInMemorySong() }

        val toppedUp = HomeAlgorithm.diversifyByKey(
            items = candidates,
            idOf = { it.id },
            keyOf = { HomeAlgorithm.normalizeArtworkKey(it.song.thumbnailUrl) },
            limit = HomeAlgorithm.QUICK_PICKS_MAX,
        )
        quickPicksSource.update { existing ->
            val base = existing.orEmpty()
            if (base.size >= HomeAlgorithm.QUICK_PICKS_MAX) base
            else if (base.isEmpty()) toppedUp
            else {
                val baseIds = base.mapTo(HashSet()) { it.id }
                (base + toppedUp.filter { it.id !in baseIds }).take(HomeAlgorithm.QUICK_PICKS_MAX)
            }
        }
    }

    private suspend fun mergeLiveQuickPickExtras() {
        val current = quickPicksSource.value.orEmpty()
        if (current.size >= HomeAlgorithm.QUICK_PICKS_MAX) return
        val recentSong = database.events().first().firstOrNull()?.song ?: return
        val endpoint = throttledNetworkCall {
            YouTube.next(WatchEndpoint(videoId = recentSong.id)).getOrNull()?.relatedEndpoint
        } ?: return
        val relatedPage = throttledNetworkCall {
            YouTube.related(endpoint).getOrNull()
        } ?: return

        val existingIds = current.mapTo(HashSet()) { it.id }
        val existingThumbs = current.mapNotNullTo(HashSet()) { it.song.thumbnailUrl }
        val extras = mutableListOf<Song>()
        for (ytSong in relatedPage.songs.take(12)) {
            if (current.size + extras.size >= HomeAlgorithm.QUICK_PICKS_MAX) break
            if (!ytSong.isAudioOnlyQuickPick()) continue
            if (ytSong.id in existingIds) continue
            val localSong = database.song(ytSong.id).first() ?: continue
            if (localSong.song.isVideo || localSong.song.thumbnailUrl?.contains("ytimg.com", ignoreCase = true) == true) continue
            val upgraded = localSong.copy(
                song = localSong.song.copy(
                    thumbnailUrl = localSong.song.thumbnailUrl?.replace(Regex("=w\\d+-h\\d+"), "=w544-h544")
                )
            )
            val thumb = upgraded.song.thumbnailUrl
            if (thumb == null || existingThumbs.add(thumb)) {
                existingIds.add(upgraded.id)
                extras.add(upgraded)
            }
        }
        if (extras.isNotEmpty()) {
            quickPicksSource.update { existing ->
                val base = existing.orEmpty()
                val baseIds = base.mapTo(HashSet()) { it.id }
                (base + extras.filter { it.id !in baseIds }).take(HomeAlgorithm.QUICK_PICKS_MAX)
            }
        }
    }

    private suspend fun getCommunityPlaylists() {
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 4
        val artistSeeds = database.mostPlayedArtists(fromTimeStamp, limit = 10).first()
            .filter { it.artist.isYouTubeArtist }
            .shuffled().take(3)
        val songSeeds = database.mostPlayedSongs(fromTimeStamp, limit = 5).first()
            .shuffled().take(2)

        val candidatePlaylists = java.util.Collections.synchronizedList(mutableListOf<PlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            artistSeeds.forEach { seed ->
                launch(Dispatchers.IO) {
                    throttledNetworkCall { YouTube.artist(seed.id) }?.onSuccess { page ->
                        page.sections.forEach { section ->
                            section.items.filterIsInstance<PlaylistItem>().forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    playlist.author?.name != seed.artist.name &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }

            songSeeds.map { seed ->
                launch(Dispatchers.IO) {
                    val endpoint = throttledNetworkCall {
                        YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()?.relatedEndpoint
                    }
                    if (endpoint != null) {
                        throttledNetworkCall { YouTube.related(endpoint) }?.onSuccess { page ->
                            page.playlists.forEach { playlist ->
                                if (playlist.author?.name != "YouTube Music" &&
                                    playlist.author?.name != "YouTube" &&
                                    playlist.author?.name != "Playlist" &&
                                    !playlist.id.startsWith("RD") &&
                                    !playlist.id.startsWith("OLAK")
                                ) {
                                    candidatePlaylists.add(playlist)
                                }
                            }
                        }
                    }
                }
            }
        }

        val uniqueCandidates = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(candidatePlaylists.distinctBy { it.id }, LocalDate.now().toEpochDay().toInt() + 4)
            .take(pushkar.chorus.music.home.HomeAlgorithm.COMMUNITY_MAX_PLAYLISTS)

        val playlists = java.util.Collections.synchronizedList(mutableListOf<CommunityPlaylistItem>())

        kotlinx.coroutines.coroutineScope {
            uniqueCandidates.map { playlist ->
                launch(Dispatchers.IO) {
                    throttledNetworkCall { YouTube.playlist(playlist.id) }?.onSuccess { page ->
                        val songs = page.songs.take(10)
                        if (songs.isNotEmpty()) {

                            val songCountText = page.playlist.songCountText ?: playlist.songCountText
                            val updatedPlaylist = playlist.copy(songCountText = songCountText)
                            playlists.add(CommunityPlaylistItem(updatedPlaylist, songs))
                        }
                    }
                }
            }.forEach { it.join() }
        }

        communityPlaylists.value = playlists.shuffled()
    }

    private suspend fun loadLocalDataPhase() {
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val usedIds = mutableSetOf<String>()
        val existingPinIds = database.speedDialDao.getAll().first().map { it.id }
        usedIds.addAll(existingPinIds)

        getQuickPicks(usedIds)
        homePage.value?.let { topUpQuickPicksFromHomePage(it) }

        val daySeed = LocalDate.now().toEpochDay().toInt()
        val forgotten = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(
                database.forgottenFavorites().first()
                    .filterVideoSongs(hideVideoSongs)
                    .filter { it.id !in usedIds },
                daySeed + 2
            )
            .take(pushkar.chorus.music.home.HomeAlgorithm.FORGOTTEN_FAVORITES_MAX)
        forgottenFavorites.value = forgotten
        usedIds.addAll(forgotten.map { it.id })

        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2
        val keepListeningSongs = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(
                database.mostPlayedSongs(fromTimeStamp, limit = 50, offset = 0).first()
                    .filterVideoSongs(hideVideoSongs)
                    .filter { it.id !in usedIds },
                daySeed + 3
            )
            .take(pushkar.chorus.music.home.HomeAlgorithm.KEEP_LISTENING_SONGS)
        usedIds.addAll(keepListeningSongs.map { it.id })

        val keepListeningAlbums = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(
                database.mostPlayedAlbums(fromTimeStamp, limit = 20, offset = 0).first()
                    .filter { it.album.thumbnailUrl != null && it.id !in usedIds },
                daySeed + 3
            )
            .take(pushkar.chorus.music.home.HomeAlgorithm.KEEP_LISTENING_ALBUMS)
        usedIds.addAll(keepListeningAlbums.map { it.id })

        val keepListeningArtists = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(
                database.mostPlayedArtists(fromTimeStamp).first()
                    .filter { it.artist.isYouTubeArtist && it.artist.thumbnailUrl != null && it.id !in usedIds },
                daySeed + 3
            )
            .take(pushkar.chorus.music.home.HomeAlgorithm.KEEP_LISTENING_ARTISTS)
        usedIds.addAll(keepListeningArtists.map { it.id })

        keepListening.value = pushkar.chorus.music.home.HomeAlgorithm
            .seededShuffle(keepListeningSongs + keepListeningAlbums + keepListeningArtists, daySeed + 3)

        allLocalItems.value = (quickPicks.value.orEmpty() + forgottenFavorites.value.orEmpty() + keepListening.value.orEmpty())
            .filter { it is Song || it is Album }
    }

    private suspend fun loadSimilarRecommendations() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val fromTimeStamp = System.currentTimeMillis() - 86400000L * 7 * 2

        coroutineScope {
            val artistDeferreds = database.mostPlayedArtists(fromTimeStamp, limit = 15).first()
                .filter { it.artist.isYouTubeArtist }
                .shuffled().take(4)
                .map { artist ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<YTItem>()
                        throttledNetworkCall { YouTube.artist(artist.id) }?.onSuccess { page ->
                            page.sections.takeLast(3).forEach { section -> items += section.items }
                        }
                        SimilarRecommendation(
                            title = artist,
                            items = items
                                .distinctBy { item -> item.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .take(12)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val songDeferreds = database.mostPlayedSongs(fromTimeStamp, limit = 15).first()
                .filter { it.album != null }
                .shuffled().take(3)
                .map { song ->
                    async(Dispatchers.IO) {
                        val endpoint = throttledNetworkCall {
                            YouTube.next(WatchEndpoint(videoId = song.id)).getOrNull()?.relatedEndpoint
                        } ?: return@async null
                        val page = throttledNetworkCall {
                            YouTube.related(endpoint).getOrNull()
                        } ?: return@async null
                        SimilarRecommendation(
                            title = song,
                            items = (page.songs.shuffled().take(10) +
                                    page.albums.shuffled().take(5) +
                                    page.artists.shuffled().take(3) +
                                    page.playlists.shuffled().take(3))
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val albumDeferreds = database.mostPlayedAlbums(fromTimeStamp, limit = 10).first()
                .filter { it.album.thumbnailUrl != null }
                .shuffled().take(2)
                .map { album ->
                    async(Dispatchers.IO) {
                        val items = mutableListOf<YTItem>()
                        throttledNetworkCall { YouTube.album(album.id) }?.onSuccess { page ->
                            page.otherVersions.let { items += it }
                        }
                        album.artists.firstOrNull()?.id?.let { artistId ->
                            throttledNetworkCall { YouTube.artist(artistId) }?.onSuccess { page ->
                                page.sections.lastOrNull()?.items?.let { items += it }
                            }
                        }
                        SimilarRecommendation(
                            title = album,
                            items = items
                                .distinctBy { it.id }
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .shuffled()
                                .take(10)
                                .ifEmpty { return@async null }
                        )
                    }
                }

            val results = (artistDeferreds + songDeferreds + albumDeferreds).awaitAll()
            similarRecommendations.value = results.filterNotNull().shuffled(Random(LocalDate.now().toEpochDay()))
        }
    }

    private suspend fun loadNetworkDataPhase() {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        val ytmLinked = context.dataStore.get(pushkar.chorus.music.constants.YtmLinkedToChorusKey, false)
        val lastYtmSync = context.dataStore.get(pushkar.chorus.music.constants.YtmLinkLastSyncAtKey, 0L)
        if (ytmLinked && YouTube.cookie != null) {
            YouTube.useLoginForBrowse = true
        }

        coroutineScope {
            if (ytmLinked && YouTube.cookie != null && System.currentTimeMillis() - lastYtmSync > 6L * 60L * 60L * 1000L) {
                launch(Dispatchers.IO) {
                    runCatching { syncUtils.performFullSyncSuspend() }
                        .onSuccess {
                            context.dataStore.edit {
                                it[pushkar.chorus.music.constants.YtmLinkLastSyncAtKey] = System.currentTimeMillis()
                            }
                        }
                }
            }
            launch(Dispatchers.IO) {
                fetchSeasonalAndLatestQuickPicks(hideExplicit)
            }
            launch(Dispatchers.IO) {
                YouTube.home().onSuccess { page ->
                    val filteredHome = page.copy(
                        sections = page.sections.mapNotNull { section ->
                            val filteredItems = section.items
                                .filterExplicit(hideExplicit)
                                .filterVideoSongs(hideVideoSongs)
                                .filterYoutubeShorts(hideYoutubeShorts)
                            if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                        }
                    )
                    homePage.value = filteredHome
                    pushkar.chorus.music.ui.utils.MediaMetadataResolver.putCachedHomePage(filteredHome)
                    topUpQuickPicksFromHomePage(filteredHome)
                    topUpQuickPicksFromPlaylistsIfSparse(filteredHome)
                    allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                        filteredHome.sections.flatMap { it.items }
                }.onFailure { reportException(it) }
            }
            launch(Dispatchers.IO) {
                YouTube.explore().onSuccess { page ->
                    explorePage.value = page.copy(
                        newReleaseAlbums = page.newReleaseAlbums.filterExplicit(hideExplicit)
                    )
                }.onFailure { reportException(it) }
            }
            if (YouTube.cookie != null) {
                launch(Dispatchers.IO) { loadAccountPlaylists() }
            }
            launch(Dispatchers.IO) {
                kotlinx.coroutines.delay(150L)
                launch { mergeLiveQuickPickExtras() }
                launch { getDailyDiscover() }
                launch { getCommunityPlaylists() }
                launch { loadSimilarRecommendations() }
            }
        }

        allYtItems.value = similarRecommendations.value?.flatMap { it.items }.orEmpty() +
                homePage.value?.sections?.flatMap { it.items }.orEmpty()
    }

    private suspend fun load() {
        seenContinuations.clear()
        val isConnected = pushkar.chorus.music.utils.NetworkConnectivityObserver.isCurrentlyConnected(context)
        isLoading.value = true
        try {
            coroutineScope {
                launch(Dispatchers.IO) {
                    try {
                        loadLocalDataPhase()
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        reportException(e)
                    } finally {
                        if (!isConnected) {
                            isLoading.value = false
                        }
                    }
                }
                if (isConnected) {
                    launch(Dispatchers.IO) {
                        try {
                            loadNetworkDataPhase()
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            reportException(e)
                        } finally {
                            isLoading.value = false
                        }
                    }
                    launch(Dispatchers.IO) {
                        hydrateMissingSongArtists()
                    }
                }
            }
        } finally {
            isLoading.value = false
        }
    }

    private val isHydratingArtists = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Universally repairs any non-local (YouTube/backup-restored) songs in Room DB that have
     * missing or blank artists (e.g., after old backup imports or pruneLocalArtists bugs),
     * overriding stale rows with real YouTube artists & Speed Dial subtitles so every Home
     * carousel (Quick Picks, Speed Dial, Forgotten Favorites, Keep Listening) and MiniPlayer
     * immediately show artist names.
     */
    private suspend fun hydrateMissingSongArtists() {
        if (!isHydratingArtists.compareAndSet(false, true)) return
        try {
            // Prioritize visible Home songs FIRST so Speed Dial / Quick Picks / Forgotten Favorites
            // / Keep Listening ALWAYS hydrate in the very first batch (~0.5s), before older DB rows.
            val allSpeedDialSongs = runCatching { database.speedDialDao.getAll().first() }
                .getOrDefault(emptyList())
                .filter { it.type.equals("SONG", ignoreCase = true) }
            val speedDialIdsNeedingFix = allSpeedDialSongs
                .filter { it.subtitle.isNullOrBlank() }
                .map { it.id }
            val visibleMissingIds = buildList {
                addAll(speedDialIdsNeedingFix)
                addAll(allSpeedDialSongs.map { it.id })
                quickPicks.value.orEmpty()
                    .filter { s -> s.artists.none { it.name.isNotBlank() && !it.id.startsWith("BA_") } }
                    .forEach { add(it.id) }
                forgottenFavorites.value.orEmpty()
                    .filter { s -> s.artists.none { it.name.isNotBlank() && !it.id.startsWith("BA_") } }
                    .forEach { add(it.id) }
                keepListening.value.orEmpty()
                    .filterIsInstance<Song>()
                    .filter { s -> s.artists.none { it.name.isNotBlank() && !it.id.startsWith("BA_") } }
                    .forEach { add(it.id) }
            }
            val missingFromDb = runCatching { database.songIdsMissingArtists(limit = 120) }
                .getOrDefault(emptyList())
            val idsToFetch = (visibleMissingIds + missingFromDb)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (idsToFetch.isEmpty()) return

            var updatedAny = false
            val db = database.openHelper.writableDatabase
            val speedDialById = allSpeedDialSongs.associateBy { it.id }

            for ((chunkIdx, chunk) in idsToFetch.chunked(25).withIndex()) {
                val items = YouTube.queue(videoIds = chunk).getOrNull().orEmpty()
                if (items.isEmpty()) continue
                var chunkUpdated = false
                db.beginTransaction()
                try {
                    for (songItem in items) {
                        val validArtists = songItem.artists
                            .map { it.copy(name = it.name.trim()) }
                            .filter { it.name.isNotBlank() }
                        if (validArtists.isEmpty()) continue

                        // Override stale/empty artist links with real YouTube artist records (isLocal = 0).
                        db.execSQL("DELETE FROM song_artist_map WHERE songId = ?", arrayOf<Any?>(songItem.id))
                        validArtists.forEachIndexed { pos, artist ->
                            val artistId = artist.id?.takeIf { it.isNotBlank() }
                                ?: "YT_${kotlin.math.abs(artist.name.lowercase().hashCode()).toString(16)}"
                            db.execSQL(
                                "INSERT OR IGNORE INTO artist (id, name, isLocal) VALUES (?, ?, 0)",
                                arrayOf<Any?>(artistId, artist.name),
                            )
                            db.execSQL(
                                "UPDATE artist SET isLocal = 0, name = ? WHERE id = ?",
                                arrayOf<Any?>(artist.name, artistId),
                            )
                            db.execSQL(
                                "INSERT OR REPLACE INTO song_artist_map (songId, artistId, position) VALUES (?, ?, ?)",
                                arrayOf<Any?>(songItem.id, artistId, pos),
                            )
                        }
                        val dur = songItem.duration ?: 0
                        val thumb = songItem.thumbnail.takeIf { it.isNotBlank() }
                        db.execSQL(
                            "UPDATE song SET title = CASE WHEN ? != '' THEN ? ELSE title END, thumbnailUrl = COALESCE(NULLIF(?, ''), thumbnailUrl), duration = CASE WHEN ? > 0 THEN ? ELSE duration END WHERE id = ?",
                            arrayOf<Any?>(songItem.title, songItem.title, thumb, dur, dur, songItem.id),
                        )
                        speedDialById[songItem.id]?.let { sd ->
                            val subtitle = validArtists.joinToString(", ") { it.name }
                            db.execSQL(
                                "UPDATE speed_dial_item SET subtitle = ?, thumbnailUrl = COALESCE(NULLIF(?, ''), thumbnailUrl) WHERE id = ?",
                                arrayOf<Any?>(subtitle, thumb, sd.id),
                            )
                        }
                        chunkUpdated = true
                        updatedAny = true
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
                // Refresh visible Home carousels right after batch #1 finishes instead of waiting for all batches.
                if (chunkIdx == 0 && chunkUpdated) {
                    loadLocalDataPhase()
                }
            }
            if (updatedAny) {
                loadLocalDataPhase()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            reportException(e)
        } finally {
            isHydratingArtists.set(false)
        }
    }

    private val _isLoadingMore = MutableStateFlow(false)
    private val seenContinuations = java.util.Collections.synchronizedSet(mutableSetOf<String>())

    fun loadMoreYouTubeItems(continuation: String?) {
        if (continuation == null || _isLoadingMore.value) return
        if (continuation in seenContinuations) return
        val existingCount = homePage.value?.sections?.size ?: 0
        if (existingCount >= MAX_HOME_SECTIONS) return

        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)

        viewModelScope.launch(Dispatchers.IO) {
            _isLoadingMore.value = true
            try {
                var currentContinuation: String? = continuation
                var hasNewItems = false
                var emptyPages = 0

                while (currentContinuation != null && !hasNewItems && emptyPages < MAX_EMPTY_CONTINUATION_PAGES) {
                    if (!seenContinuations.add(currentContinuation)) break
                    val nextSections = YouTube.home(currentContinuation).getOrNull() ?: break
                    val nextToken = nextSections.continuation
                    if (nextToken != null && nextToken == currentContinuation) {
                        currentContinuation = null
                    } else {
                        currentContinuation = nextToken
                    }

                    val newSections = nextSections.sections.mapNotNull { section ->
                        val filteredItems = section.items
                            .filterExplicit(hideExplicit)
                            .filterVideoSongs(hideVideoSongs)
                            .filterYoutubeShorts(hideYoutubeShorts)
                        if (filteredItems.isEmpty()) null else section.copy(items = filteredItems)
                    }

                    if (newSections.isNotEmpty()) {
                        hasNewItems = true
                    } else {
                        emptyPages++
                    }

                    val merged = homePage.value?.sections.orEmpty() + newSections
                    val capped = merged.size >= MAX_HOME_SECTIONS
                    homePage.value = nextSections.copy(
                        chips = homePage.value?.chips,
                        continuation = if (capped) null else currentContinuation,
                        sections = merged.take(MAX_HOME_SECTIONS),
                    )
                    if (capped) break
                }
            } finally {
                _isLoadingMore.value = false
            }
        }
    }

    fun toggleChip(chip: HomePage.Chip?) {
        seenContinuations.clear()
        if (chip == null || chip == selectedChip.value && previousHomePage.value != null) {
            homePage.value = previousHomePage.value
            previousHomePage.value = null
            selectedChip.value = null
            return
        }

        if (selectedChip.value == null) {
            previousHomePage.value = homePage.value
        }

        viewModelScope.launch(Dispatchers.IO) { loadChip(chip) }
    }

    private suspend fun loadChip(chip: HomePage.Chip) {
        val hideExplicit = context.dataStore.get(HideExplicitKey, false)
        val hideVideoSongs = context.dataStore.get(HideVideoSongsKey, false)
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        val browseId = chip.endpoint?.browseId ?: "FEmusic_home"
        val nextSections = YouTube.home(
            browseId = browseId,
            params = chip.endpoint?.params,
        ).getOrNull() ?: return

        homePage.value = nextSections.copy(
            chips = homePage.value?.chips,
            sections = nextSections.sections.map { section ->
                section.copy(items = section.items.filterExplicit(hideExplicit).filterVideoSongs(hideVideoSongs).filterYoutubeShorts(hideYoutubeShorts))
            }
        )
        selectedChip.value = chip
    }

    private suspend fun loadAccountPlaylists() = accountPlaylistMutex.withLock {
        val cookie = YouTube.cookie ?: return@withLock
        val hideYoutubeShorts = context.dataStore.get(HideYoutubeShortsKey, false)
        YouTube.library("FEmusic_liked_playlists").completed().onSuccess {
            if (YouTube.cookie != cookie) return@onSuccess
            accountPlaylists.value = it.items.filterIsInstance<PlaylistItem>()
                .filterNot { it.id == "SE" }
                .filterYoutubeShorts(hideYoutubeShorts)
        }.onFailure {
            reportException(it)
        }
    }

    private val refreshSeed = MutableStateFlow(Random.nextInt())

    fun refresh() {
        if (isRefreshing.value) return
        refreshSeed.value = Random.nextInt()
        viewModelScope.launch(Dispatchers.IO) {
            try {
                isRefreshing.value = true
                val activeChip = selectedChip.value
                load()
                if (activeChip != null) {
                    previousHomePage.value = homePage.value
                    loadChip(activeChip)
                }
            } finally {
                isRefreshing.value = false
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(2_500L)
            syncUtils.tryAutoSync()
        }
    }

    init {

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .first()

            load()
        }

        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(2_500L)
            syncUtils.tryAutoSync()
        }

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[InnerTubeCookieKey] }
                .distinctUntilChanged()
                .collectLatest { cookie ->
                    lastProcessedCookie = cookie
                    accountPlaylists.value = null
                    if (!cookie.isNullOrEmpty()) {
                        YouTube.cookie = cookie
                        YouTube.accountInfo().onSuccess { info ->
                            if (YouTube.cookie == cookie) {
                                accountName.value = info.name
                                accountImageUrl.value = info.thumbnailUrl
                            }
                        }.onFailure {
                            reportException(it)
                        }
                        if (YouTube.cookie == cookie) {
                            loadAccountPlaylists()
                        }
                    } else {
                        YouTube.cookie = null
                        accountName.value = "Guest"
                        accountImageUrl.value = null
                    }
                }
        }

        viewModelScope.launch(Dispatchers.IO) {
            context.dataStore.data
                .map { it[HideYoutubeShortsKey] ?: false }
                .distinctUntilChanged()
                .collect {
                    if (YouTube.cookie != null && accountPlaylists.value != null) {
                        loadAccountPlaylists()
                    }
                }
        }
    }

    companion object {
        private const val MAX_EMPTY_CONTINUATION_PAGES = 3
        private const val MAX_HOME_SECTIONS = 24
    }
}
