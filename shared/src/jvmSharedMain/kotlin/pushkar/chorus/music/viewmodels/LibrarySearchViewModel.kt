package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import pushkar.chorus.music.utils.MediaCache
import com.music.innertube.YouTube
import com.music.innertube.models.AlbumItem
import com.music.innertube.models.ArtistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pushkar.chorus.music.constants.AlbumSortType
import pushkar.chorus.music.constants.ArtistSortType
import pushkar.chorus.music.constants.HideExplicitKey
import pushkar.chorus.music.constants.HideVideoSongsKey
import pushkar.chorus.music.constants.HideYoutubeShortsKey
import pushkar.chorus.music.constants.PlaylistSortType
import pushkar.chorus.music.constants.SongSortType
import pushkar.chorus.music.db.LibraryDatabase
import pushkar.chorus.music.db.entities.Album
import pushkar.chorus.music.db.entities.AlbumEntity
import pushkar.chorus.music.db.entities.Artist
import pushkar.chorus.music.db.entities.ArtistEntity
import pushkar.chorus.music.db.entities.LocalItem
import pushkar.chorus.music.db.entities.Playlist
import pushkar.chorus.music.db.entities.Song
import pushkar.chorus.music.extensions.filterExplicit
import pushkar.chorus.music.extensions.filterExplicitAlbums
import pushkar.chorus.music.extensions.filterVideoSongs
import pushkar.chorus.music.extensions.filterYoutubeShorts
import pushkar.chorus.music.utils.reportException
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap


open class LibrarySearchViewModel(
    dataStore: DataStore<Preferences>,
    private val database: LibraryDatabase,
    private val playerCache: MediaCache,
    private val downloadCache: MediaCache,
) : ViewModel() {
    val query = MutableStateFlow("")
    val filter = MutableStateFlow(LibrarySearchFilter.ALL)
    val selectedPlaylistId = MutableStateFlow<String?>(null)

    private val hydratedArtistIds = ConcurrentHashMap.newKeySet<String>()
    private val hydratedAlbumKeys = ConcurrentHashMap.newKeySet<String>()

    private val preferencesFlow = dataStore.data
        .map { prefs ->
            LibrarySearchPrefs(
                hideVideoSongs = prefs[HideVideoSongsKey] ?: false,
                hideExplicit = prefs[HideExplicitKey] ?: false,
                hideYoutubeShorts = prefs[HideYoutubeShortsKey] ?: false,
            )
        }
        .distinctUntilChanged()

    private val cachedSongsFlow = flow {
        val pureCacheIds = runCatching {
            val cachedIds = playerCache.keys.toSet()
            val downloadedIds = downloadCache.keys.toSet()
            cachedIds.subtract(downloadedIds).toList()
        }.getOrDefault(emptyList())

        if (pureCacheIds.isEmpty()) {
            emit(emptyList())
        } else {
            val songs = runCatching { database.getSongsByIds(pureCacheIds) }
                .getOrDefault(emptyList())
                .filter { song ->
                    val contentLength = song.format?.contentLength
                    if (contentLength != null && contentLength > 0) {
                        playerCache.isCached(song.song.id, 0, contentLength) ||
                            playerCache.getCachedBytes(song.song.id, 0, contentLength) > 0
                    } else {
                        playerCache.getCachedBytes(song.song.id, 0, Long.MAX_VALUE) > 0
                    }
                }
            emit(songs)
        }
    }

    private val baseDataFlow = combine(
        database.songs(SongSortType.CREATE_DATE, true),
        database.likedSongs(SongSortType.CREATE_DATE, true),
        database.playlists(PlaylistSortType.CREATE_DATE, true),
        database.allPlaylistSongs(),
        database.downloadedSongs(SongSortType.CREATE_DATE, true),
    ) { librarySongs, likedSongs, playlists, playlistSongs, downloadedSongs ->
        BaseLibraryChunk1(
            librarySongs = librarySongs,
            likedSongs = likedSongs,
            playlists = playlists,
            playlistSongs = playlistSongs,
            downloadedSongs = downloadedSongs,
        )
    }.combine(
        combine(
            database.localSongs(),
            cachedSongsFlow,
            database.albums(AlbumSortType.CREATE_DATE, true),
            database.artists(ArtistSortType.CREATE_DATE, true),
            preferencesFlow,
        ) { localSongs, cachedSongs, libraryAlbums, libraryArtists, prefs ->
            BaseLibraryChunk2(
                localSongs = localSongs,
                cachedSongs = cachedSongs,
                libraryAlbums = libraryAlbums,
                libraryArtists = libraryArtists,
                prefs = prefs,
            )
        }
    ) { c1, c2 ->
        val playlists = c1.playlists.filterYoutubeShorts(c2.prefs.hideYoutubeShorts)
        val playlistSongsByPlaylistId = c1.playlistSongs
            .groupBy { it.map.playlistId }
            .mapValues { (_, entries) ->
                entries.map { it.song }
                    .filterExplicit(c2.prefs.hideExplicit)
                    .filterVideoSongs(c2.prefs.hideVideoSongs)
                    .distinctBy { it.id }
            }

        val allPlaylistSongList = playlistSongsByPlaylistId.values.flatten()
        // All-tab songs strictly exclude downloaded-only, cached-only, and local-only songs.
        val allLibrarySongs = (c1.librarySongs + c1.likedSongs + allPlaylistSongList)
            .filter { !it.song.isLocal }
            .filterExplicit(c2.prefs.hideExplicit)
            .filterVideoSongs(c2.prefs.hideVideoSongs)
            .distinctBy { it.id }

        val downloaded = c1.downloadedSongs
            .filter { !it.song.isLocal }
            .filterExplicit(c2.prefs.hideExplicit)
            .filterVideoSongs(c2.prefs.hideVideoSongs)
            .distinctBy { it.id }

        val cached = c2.cachedSongs
            .filter { !it.song.isLocal }
            .filterExplicit(c2.prefs.hideExplicit)
            .filterVideoSongs(c2.prefs.hideVideoSongs)
            .distinctBy { it.id }

        val local = c2.localSongs
            .distinctBy { it.id }

        // Derive artists from library/playlist songs + bookmarked artists, strictly deduplicated.
        val derivedArtists = buildDerivedArtists(
            librarySongs = allLibrarySongs,
            libraryArtists = c2.libraryArtists,
        )

        // Derive albums from library/playlist songs + library albums, strictly deduplicated.
        val derivedAlbums = buildDerivedAlbums(
            librarySongs = allLibrarySongs,
            libraryAlbums = c2.libraryAlbums.filterExplicitAlbums(c2.prefs.hideExplicit),
        )

        LibrarySnapshot(
            allSongs = allLibrarySongs,
            playlists = playlists,
            playlistSongsByPlaylistId = playlistSongsByPlaylistId,
            downloadedSongs = downloaded,
            cachedSongs = cached,
            localSongs = local,
            albums = derivedAlbums,
            artists = derivedArtists,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        LibrarySnapshot(),
    )

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val snapshot = baseDataFlow.first { it.allSongs.isNotEmpty() || it.artists.isNotEmpty() || it.albums.isNotEmpty() }
            hydrateArtistsOnline(snapshot.artists.take(10))
            hydrateAlbumsOnline(snapshot.allSongs.take(10), snapshot.albums.take(10))
        }
    }

    val result = combine(
        query,
        filter,
        selectedPlaylistId,
        baseDataFlow,
    ) { rawQuery, currentFilter, playlistId, snapshot ->
        val q = rawQuery.trim()
        val previewLimit = if (q.isEmpty()) BROWSE_PREVIEW_SIZE else PREVIEW_SIZE

        val matchingPlaylists = snapshot.playlists
            .filter { q.isEmpty() || it.playlist.name.contains(q, ignoreCase = true) }
            .distinctBy { it.id }

        if (playlistId != null) {
            val selectedPlaylist = snapshot.playlists.firstOrNull { it.id == playlistId }
            val playlistSongs = snapshot.playlistSongsByPlaylistId[playlistId].orEmpty()
                .filter { songMatchesQuery(it, q) }
                .distinctBy { it.id }

            return@combine LibrarySearchResult(
                query = q,
                filter = currentFilter,
                selectedPlaylistId = playlistId,
                selectedPlaylistName = selectedPlaylist?.playlist?.name,
                allPlaylists = snapshot.playlists,
                filteredPlaylistChips = matchingPlaylists,
                map = if (playlistSongs.isEmpty()) emptyMap() else mapOf(LibrarySearchFilter.SONG to playlistSongs),
                songSections = if (playlistSongs.isEmpty()) {
                    emptyList()
                } else {
                    listOf(
                        LibrarySongSection(
                            key = "playlist_$playlistId",
                            title = selectedPlaylist?.playlist?.name.orEmpty(),
                            songs = playlistSongs,
                        )
                    )
                },
            )
        }

        val filteredAllSongs = snapshot.allSongs
            .filter { songMatchesQuery(it, q) }
            .distinctBy { it.id }
            .sortedByDescending { songRelevanceScore(it, q) }

        val filteredAlbums = snapshot.albums
            .filter { album ->
                textMatchesQuery(
                    text = "${album.album.title} ${album.artists.joinToString(" ") { it.name }}",
                    query = q,
                )
            }
            .distinctBy { it.id }
            .sortedByDescending { textRelevanceScore(it.album.title, q) }

        val filteredArtists = snapshot.artists
            .filter { artist ->
                textMatchesQuery(artist.artist.name, q)
            }
            .distinctBy { it.id }
            .sortedByDescending { textRelevanceScore(it.artist.name, q) }

        val songSections = buildSongSections(snapshot, q)

        val map: Map<LibrarySearchFilter, List<LocalItem>> = when (currentFilter) {
            LibrarySearchFilter.ALL -> linkedMapOf<LibrarySearchFilter, List<LocalItem>>().apply {
                val songsPreview = filteredAllSongs.take(previewLimit)
                val albumsPreview = filteredAlbums.take(previewLimit)
                val artistsPreview = filteredArtists.take(previewLimit)
                val playlistsPreview = matchingPlaylists.take(previewLimit)
                if (songsPreview.isNotEmpty()) put(LibrarySearchFilter.SONG, songsPreview)
                if (albumsPreview.isNotEmpty()) put(LibrarySearchFilter.ALBUM, albumsPreview)
                if (artistsPreview.isNotEmpty()) put(LibrarySearchFilter.ARTIST, artistsPreview)
                if (playlistsPreview.isNotEmpty()) put(LibrarySearchFilter.MY_PLAYLIST, playlistsPreview)
            }

            LibrarySearchFilter.SONG -> if (songSections.isEmpty()) {
                emptyMap()
            } else {
                mapOf(LibrarySearchFilter.SONG to songSections.flatMap { it.songs }.distinctBy { it.id })
            }

            LibrarySearchFilter.ALBUM -> if (filteredAlbums.isEmpty()) {
                emptyMap()
            } else {
                mapOf(LibrarySearchFilter.ALBUM to filteredAlbums)
            }

            LibrarySearchFilter.ARTIST -> if (filteredArtists.isEmpty()) {
                emptyMap()
            } else {
                mapOf(LibrarySearchFilter.ARTIST to filteredArtists)
            }

            LibrarySearchFilter.MY_PLAYLIST -> if (matchingPlaylists.isEmpty()) {
                emptyMap()
            } else {
                mapOf(LibrarySearchFilter.MY_PLAYLIST to matchingPlaylists)
            }
        }

        LibrarySearchResult(
            query = q,
            filter = currentFilter,
            selectedPlaylistId = null,
            selectedPlaylistName = null,
            allPlaylists = snapshot.playlists,
            filteredPlaylistChips = matchingPlaylists,
            map = map,
            songSections = if (currentFilter == LibrarySearchFilter.SONG) songSections else emptyList(),
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.Lazily,
        LibrarySearchResult(),
    )

    private fun songMatchesQuery(song: Song, query: String): Boolean {
        if (query.isEmpty()) return true
        val combined = buildString {
            append(song.song.title)
            append(' ')
            append(song.artists.joinToString(" ") { it.name })
            song.song.albumName?.let {
                append(' ')
                append(it)
            }
        }
        return textMatchesQuery(combined, query)
    }

    private fun textMatchesQuery(text: String, query: String): Boolean {
        if (query.isEmpty()) return true
        if (text.contains(query, ignoreCase = true)) return true
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.size <= 1) return false
        val lowerText = text.lowercase()
        return tokens.all { lowerText.contains(it) }
    }

    private fun songRelevanceScore(song: Song, query: String): Int {
        if (query.isEmpty()) return 0
        return textRelevanceScore(song.song.title, query) +
            if (song.artists.any { it.name.equals(query, ignoreCase = true) }) 300 else 0
    }

    private fun textRelevanceScore(title: String, query: String): Int {
        if (query.isEmpty()) return 0
        return when {
            title.equals(query, ignoreCase = true) -> 1000
            title.startsWith(query, ignoreCase = true) -> 500
            title.contains(query, ignoreCase = true) -> 250
            else -> 100
        }
    }

    private fun buildSongSections(
        snapshot: LibrarySnapshot,
        query: String,
    ): List<LibrarySongSection> {
        val sections = mutableListOf<LibrarySongSection>()

        snapshot.playlists.forEach { playlist ->
            val songs = snapshot.playlistSongsByPlaylistId[playlist.id].orEmpty()
                .filter { songMatchesQuery(it, query) }
                .distinctBy { it.id }
            if (songs.isNotEmpty()) {
                sections += LibrarySongSection(
                    key = "playlist_${playlist.id}",
                    title = playlist.playlist.name,
                    songs = songs,
                )
            }
        }

        val downloaded = snapshot.downloadedSongs
            .filter { songMatchesQuery(it, query) }
            .distinctBy { it.id }
        if (downloaded.isNotEmpty()) {
            sections += LibrarySongSection(
                key = "downloaded",
                title = "Downloaded",
                songs = downloaded,
            )
        }

        val cached = snapshot.cachedSongs
            .filter { songMatchesQuery(it, query) }
            .distinctBy { it.id }
        if (cached.isNotEmpty()) {
            sections += LibrarySongSection(
                key = "cached",
                title = "Cached",
                songs = cached,
            )
        }

        val local = snapshot.localSongs
            .filter { songMatchesQuery(it, query) }
            .distinctBy { it.id }
        if (local.isNotEmpty()) {
            sections += LibrarySongSection(
                key = "local",
                title = "Local",
                songs = local,
            )
        }

        return sections
    }

    private fun buildDerivedArtists(
        librarySongs: List<Song>,
        libraryArtists: List<Artist>,
    ): List<Artist> {
        val songIdsByArtistKey = linkedMapOf<String, MutableSet<String>>()
        val entityByArtistKey = linkedMapOf<String, ArtistEntity>()

        librarySongs.forEach { song ->
            song.artists
                .filter { !it.isLocal && !it.id.startsWith("LOCAL_ARTIST_") }
                .forEach { artistEntity ->
                    val key = artistEntity.name.trim().lowercase()
                    if (key.isNotEmpty()) {
                        songIdsByArtistKey.getOrPut(key) { linkedSetOf() }.add(song.id)
                        val existing = entityByArtistKey[key]
                        if (existing == null || (existing.thumbnailUrl.isNullOrBlank() && !artistEntity.thumbnailUrl.isNullOrBlank())) {
                            entityByArtistKey[key] = artistEntity
                        }
                    }
                }
        }

        libraryArtists
            .filter { !it.artist.isLocal && !it.artist.id.startsWith("LOCAL_ARTIST_") }
            .forEach { artist ->
                val key = artist.artist.name.trim().lowercase()
                if (key.isNotEmpty()) {
                    val existing = entityByArtistKey[key]
                    if (existing == null || (existing.thumbnailUrl.isNullOrBlank() && !artist.artist.thumbnailUrl.isNullOrBlank())) {
                        entityByArtistKey[key] = artist.artist
                    }
                }
            }

        return entityByArtistKey.entries.map { (key, entity) ->
            val count = songIdsByArtistKey[key]?.size ?: 0
            Artist(
                artist = entity,
                songCount = count,
            )
        }.sortedBy { it.artist.name.lowercase() }
    }

    private fun buildDerivedAlbums(
        librarySongs: List<Song>,
        libraryAlbums: List<Album>,
    ): List<Album> {
        val albumsById = linkedMapOf<String, Album>()

        libraryAlbums
            .filter { !it.album.isLocal && !it.album.id.startsWith("LOCAL_ALBUM_") }
            .forEach { album ->
                albumsById[album.id] = album
            }

        librarySongs
            .filter { !it.song.isLocal }
            .forEach { song ->
                val albumId = song.song.albumId ?: song.album?.id ?: return@forEach
                if (albumId.startsWith("LOCAL_ALBUM_")) return@forEach
                if (!albumsById.containsKey(albumId)) {
                    val albumEntity = AlbumEntity(
                        id = albumId,
                        title = song.album?.title ?: song.song.albumName.orEmpty(),
                        thumbnailUrl = song.album?.thumbnailUrl ?: song.song.thumbnailUrl,
                        year = song.song.year,
                        songCount = 0,
                        duration = 0,
                        isLocal = false,
                    )
                    if (albumEntity.title.isNotBlank()) {
                        albumsById[albumId] = Album(
                            album = albumEntity,
                            artists = song.artists,
                        )
                    }
                }
            }

        return albumsById.values
            .distinctBy { it.album.id }
            .sortedBy { it.album.title.lowercase() }
    }

    private suspend fun hydrateArtistsOnline(artists: List<Artist>) {
        val now = LocalDateTime.now()
        artists
            .map { it.artist }
            .filter { artist ->
                !artist.isLocal &&
                    !artist.id.startsWith("LOCAL_ARTIST_") &&
                    hydratedArtistIds.add(artist.id) &&
                    (artist.thumbnailUrl.isNullOrBlank() || Duration.between(artist.lastUpdateTime, now) > Duration.ofDays(10))
            }
            .forEach { artist ->
                val updated = YouTube.artist(artist.id).onSuccess { artistPage ->
                    database.query {
                        update(artist, artistPage)
                    }
                }.isSuccess

                if (!updated && artist.thumbnailUrl.isNullOrBlank()) {
                    YouTube.search(artist.name, YouTube.SearchFilter.FILTER_ARTIST).onSuccess { page ->
                        val match = page.items.filterIsInstance<ArtistItem>().firstOrNull()
                        if (match != null && !match.thumbnail.isNullOrBlank()) {
                            database.query {
                                update(
                                    artist.copy(
                                        thumbnailUrl = match.thumbnail,
                                        lastUpdateTime = LocalDateTime.now(),
                                    )
                                )
                            }
                        }
                    }.onFailure { reportException(it) }
                }
            }
    }

    private suspend fun hydrateAlbumsOnline(
        songs: List<Song>,
        albums: List<Album>,
    ) {
        albums
            .filter { album ->
                !album.album.isLocal &&
                    !album.album.id.startsWith("LOCAL_ALBUM_") &&
                    hydratedAlbumKeys.add("album_${album.id}") &&
                    (album.album.thumbnailUrl.isNullOrBlank() || album.album.songCount == 0)
            }
            .forEach { album ->
                YouTube.album(album.id).onSuccess { albumPage ->
                    database.query {
                        update(album.album, albumPage, album.artists)
                    }
                }.onFailure { reportException(it) }
            }

        // Also enrich songs that have an albumName but no albumId yet from the internet.
        songs
            .filter { !it.song.isLocal && it.song.albumId.isNullOrBlank() && !it.song.albumName.isNullOrBlank() }
            .forEach { song ->
                val albumTitle = song.song.albumName.orEmpty()
                val artistName = song.artists.firstOrNull()?.name.orEmpty()
                val key = "song_album_${albumTitle.lowercase()}_${artistName.lowercase()}"
                if (hydratedAlbumKeys.add(key)) {
                    YouTube.search("$albumTitle $artistName", YouTube.SearchFilter.FILTER_ALBUM)
                        .onSuccess { page ->
                            val match = page.items.filterIsInstance<AlbumItem>().firstOrNull()
                            if (match != null) {
                                database.query {
                                    insert(
                                        AlbumEntity(
                                            id = match.browseId,
                                            playlistId = match.playlistId,
                                            title = match.title,
                                            year = match.year,
                                            thumbnailUrl = match.thumbnail,
                                            songCount = 0,
                                            duration = 0,
                                            explicit = match.explicit,
                                            isLocal = false,
                                        )
                                    )
                                    update(song.song.copy(albumId = match.browseId))
                                }
                            }
                        }
                        .onFailure { reportException(it) }
                }
            }
    }

    companion object {
        const val PREVIEW_SIZE = 5
        const val BROWSE_PREVIEW_SIZE = 5
    }
}

enum class LibrarySearchFilter {
    ALL,
    SONG,
    ALBUM,
    ARTIST,
    MY_PLAYLIST,
}

data class LibrarySongSection(
    val key: String,
    val title: String,
    val songs: List<Song>,
)

data class LibrarySearchResult(
    val query: String = "",
    val filter: LibrarySearchFilter = LibrarySearchFilter.ALL,
    val selectedPlaylistId: String? = null,
    val selectedPlaylistName: String? = null,
    val allPlaylists: List<Playlist> = emptyList(),
    val filteredPlaylistChips: List<Playlist> = emptyList(),
    val map: Map<LibrarySearchFilter, List<LocalItem>> = emptyMap(),
    val songSections: List<LibrarySongSection> = emptyList(),
)

private data class LibrarySearchPrefs(
    val hideVideoSongs: Boolean,
    val hideExplicit: Boolean,
    val hideYoutubeShorts: Boolean,
)

private data class BaseLibraryChunk1(
    val librarySongs: List<Song>,
    val likedSongs: List<Song>,
    val playlists: List<Playlist>,
    val playlistSongs: List<pushkar.chorus.music.db.entities.PlaylistSong>,
    val downloadedSongs: List<Song>,
)

private data class BaseLibraryChunk2(
    val localSongs: List<Song>,
    val cachedSongs: List<Song>,
    val libraryAlbums: List<Album>,
    val libraryArtists: List<Artist>,
    val prefs: LibrarySearchPrefs,
)

private data class LibrarySnapshot(
    val allSongs: List<Song> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val playlistSongsByPlaylistId: Map<String, List<Song>> = emptyMap(),
    val downloadedSongs: List<Song> = emptyList(),
    val cachedSongs: List<Song> = emptyList(),
    val localSongs: List<Song> = emptyList(),
    val albums: List<Album> = emptyList(),
    val artists: List<Artist> = emptyList(),
)
