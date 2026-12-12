package pushkar.chorus.music.viewmodels

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import pushkar.chorus.music.constants.AddToPlaylistSortDescendingKey
import pushkar.chorus.music.constants.AddToPlaylistSortTypeKey
import pushkar.chorus.music.constants.PlaylistSortType
import pushkar.chorus.music.db.CommonDao
import pushkar.chorus.music.extensions.toEnum
import pushkar.chorus.music.utils.LibrarySync
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

open class PlaylistsViewModel(
    dataStore: DataStore<Preferences>,
    database: CommonDao,
    private val syncUtils: LibrarySync,
) : ViewModel() {
    val allPlaylists =
        dataStore.data
            .map {
                it[AddToPlaylistSortTypeKey].toEnum(PlaylistSortType.CREATE_DATE) to (it[AddToPlaylistSortDescendingKey]
                    ?: true)
            }.distinctUntilChanged()
            .flatMapLatest { (sortType, descending) ->
                database.playlists(sortType, descending)
            }.stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    suspend fun sync() {
        syncUtils.syncSavedPlaylists()
    }
}
