package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.SavedStateHandle
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/*
 * D6b: Hilt entry points for view models that live in :shared.
 *
 * Shared view models carry no Hilt annotations (Hilt is Android-only). Each one gets an
 * empty subclass here that Hilt can build; it adds no code. Screens keep the shared type
 * and ask Hilt for the subclass, e.g. `viewModel: AccountViewModel = hiltViewModel<HiltAccountViewModel>()`.
 * Desktop creates the shared classes directly.
 */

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
