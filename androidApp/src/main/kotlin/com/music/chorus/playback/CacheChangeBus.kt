package pushkar.chorus.music.playback

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lightweight event bus notifying UI ViewModels and StorageSettings when
 * `@PlayerCache`, `@DownloadCache`, or offline bundles change — eliminating polling loops.
 */
@Singleton
class CacheChangeBus @Inject constructor() {
    private val _events = MutableSharedFlow<Unit>(extraBufferCapacity = 32)
    val events: SharedFlow<Unit> = _events.asSharedFlow()

    fun notifyChanged() {
        _events.tryEmit(Unit)
    }
}
