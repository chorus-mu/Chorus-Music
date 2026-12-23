package pushkar.chorus.music.playback

import androidx.media3.common.MediaItem
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Clean-room observable state for DJ Mix handoffs: exposes the incoming track
 * shown to UI surfaces once a crossfade/blend passes its midpoint.
 */
object MixDisplay {
    @Volatile
    var item: MediaItem? = null
        private set

    @Volatile
    private var positionProvider: (() -> Long?)? = null
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    fun positionMs(): Long? = positionProvider?.invoke()

    fun show(item: MediaItem, positionProvider: () -> Long?) {
        this.item = item
        this.positionProvider = positionProvider
        listeners.forEach { it() }
    }

    fun clearIfShowing(item: MediaItem) {
        if (this.item?.mediaId != item.mediaId) return
        clear()
    }

    fun clear() {
        if (item == null && positionProvider == null) return
        item = null
        positionProvider = null
        listeners.forEach { it() }
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }
}
