package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.db.LibraryDatabase
import pushkar.chorus.music.utils.AppDirectories
import pushkar.chorus.music.utils.ArtistVideoLookup
import pushkar.chorus.music.utils.ConnectivityCheck
import pushkar.chorus.music.utils.LibrarySync
import pushkar.chorus.music.utils.SimpleCacheMediaCache
import pushkar.chorus.music.di.DownloadCache
import pushkar.chorus.music.di.PlayerCache
import androidx.media3.datasource.cache.SimpleCache
import pushkar.chorus.music.playback.DownloadUtil
import javax.inject.Inject

@HiltViewModel
class HiltBrowseViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
) : pushkar.chorus.music.viewmodels.BrowseViewModel(savedStateHandle)

@HiltViewModel
class HiltYouTubeBrowseViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
) : YouTubeBrowseViewModel(dataStore, savedStateHandle)

@HiltViewModel
class HiltArtistItemsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
) : ArtistItemsViewModel(dataStore, savedStateHandle)

@HiltViewModel
class HiltAccountViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
) : AccountViewModel(dataStore)

@HiltViewModel
class HiltOnlineSearchViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
) : OnlineSearchViewModel(dataStore, savedStateHandle)


@HiltViewModel
class HiltHistoryViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
) : HistoryViewModel(dataStore, database)

@HiltViewModel
class HiltOnlineSearchSuggestionViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
) : OnlineSearchSuggestionViewModel(dataStore, database)

@HiltViewModel
class HiltExploreViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
) : ExploreViewModel(dataStore, database)

@HiltViewModel
class HiltOnlinePlaylistViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    savedStateHandle: SavedStateHandle,
    database: CommonDao,
) : OnlinePlaylistViewModel(dataStore, savedStateHandle, database)

@HiltViewModel
class HiltNewReleaseViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
) : NewReleaseViewModel(dataStore, database)

@HiltViewModel
class HiltTopPlaylistViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
    savedStateHandle: SavedStateHandle,
) : TopPlaylistViewModel(dataStore, database, savedStateHandle)

@HiltViewModel
class HiltArtistAlbumsViewModel @Inject constructor(
    database: CommonDao,
    savedStateHandle: SavedStateHandle,
) : ArtistAlbumsViewModel(database, savedStateHandle)


@HiltViewModel
class HiltAlbumViewModel @Inject constructor(
    database: LibraryDatabase,
    savedStateHandle: SavedStateHandle,
) : AlbumViewModel(database, savedStateHandle)

@HiltViewModel
class HiltStatsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
) : StatsViewModel(dataStore, database)


@HiltViewModel
class HiltPlaylistsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
    syncUtils: LibrarySync,
) : PlaylistsViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltAutoPlaylistViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
    savedStateHandle: SavedStateHandle,
    syncUtils: LibrarySync,
) : AutoPlaylistViewModel(dataStore, database, savedStateHandle, syncUtils)


@HiltViewModel
class HiltLibrarySongsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    @Suppress("UNUSED_PARAMETER") downloadUtil: DownloadUtil,
    syncUtils: LibrarySync,
) : LibrarySongsViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltLibraryArtistsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    syncUtils: LibrarySync,
) : LibraryArtistsViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltLibraryAlbumsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    syncUtils: LibrarySync,
) : LibraryAlbumsViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltLibraryPlaylistsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    syncUtils: LibrarySync,
) : LibraryPlaylistsViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltArtistSongsViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    savedStateHandle: SavedStateHandle,
) : ArtistSongsViewModel(dataStore, database, savedStateHandle)

@HiltViewModel
class HiltLibraryMixViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    syncUtils: LibrarySync,
) : LibraryMixViewModel(dataStore, database, syncUtils)

@HiltViewModel
class HiltLibraryViewModel @Inject constructor(
    syncUtils: LibrarySync,
) : LibraryViewModel(syncUtils)

@HiltViewModel
class HiltArtistViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
    savedStateHandle: SavedStateHandle,
    artistVideoLookup: ArtistVideoLookup,
) : ArtistViewModel(dataStore, database, savedStateHandle, artistVideoLookup)

@HiltViewModel
class HiltMoodAndGenresViewModel @Inject constructor(
    appDirectories: AppDirectories,
    connectivity: ConnectivityCheck,
) : MoodAndGenresViewModel(appDirectories, connectivity)

@HiltViewModel
class HiltLibrarySearchViewModel @Inject constructor(
    dataStore: DataStore<Preferences>,
    database: LibraryDatabase,
    @PlayerCache playerCache: SimpleCache,
    @DownloadCache downloadCache: SimpleCache,
) : LibrarySearchViewModel(dataStore, database, SimpleCacheMediaCache(playerCache), SimpleCacheMediaCache(downloadCache))
