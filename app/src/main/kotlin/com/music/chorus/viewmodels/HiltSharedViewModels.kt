package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import pushkar.chorus.music.db.CommonDao
import javax.inject.Inject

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
