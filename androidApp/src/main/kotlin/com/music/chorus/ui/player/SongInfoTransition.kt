package pushkar.chorus.music.ui.player

import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import pushkar.chorus.music.ui.theme.ChorusMotion
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.models.MediaMetadata

private const val SONG_INFO_SLIDE_MS = 280
private const val SONG_INFO_CONFIRM_MS = 1_000L

internal class SongInfoLayer(val metadata: MediaMetadata, x: Float) {
    /** Position in viewport widths so resizing never strands the destination off-center. */
    var x by mutableFloatStateOf(x)
}

internal class SongInfoTransition(private val scope: CoroutineScope) {
    private var job: Job? = null
    private var source by mutableStateOf<MediaMetadata?>(null)
    private var target by mutableStateOf<MediaMetadata?>(null)
    private var settled = false
    private var actionDispatched = false
    private var pendingSwipe = false
    private var next: MediaMetadata? = null
    private var previous: MediaMetadata? = null
    private var dragStarts = emptyList<Pair<SongInfoLayer, Float>>()
    private var drag = 0f

    var width = 0f
    var layers by mutableStateOf<List<SongInfoLayer>>(emptyList())
        private set

    fun visibleLayers(current: MediaMetadata): List<SongInfoLayer> {
        return if (source?.id == current.id || (actionDispatched && target?.id == current.id)) {
            layers
        } else {
            listOf(SongInfoLayer(current, 0f))
        }
    }

    fun observe(current: MediaMetadata) {
        val origin = source ?: return
        if (current.id != origin.id && (!actionDispatched || current.id != target?.id)) {
            clear()
        } else if (settled && current.id == target?.id) {
            clear()
        }
    }

    fun beginDrag(current: MediaMetadata, next: MediaMetadata?, previous: MediaMetadata?): Boolean {
        if (pendingSwipe) return false
        clear()
        source = current
        this.next = next?.takeUnless { it.id == current.id }
        this.previous = previous?.takeUnless { it.id == current.id }
        layers = listOf(SongInfoLayer(current, 0f))
        dragStarts = layers.map { it to it.x }
        drag = 0f
        return true
    }

    fun dragBy(total: Float) {
        if (width <= 0f) return
        val neighbour = if (total < 0f) next else previous
        if (neighbour == null) {
            drag = 0f
            for ((layer, start) in dragStarts) layer.x = start
            layers = dragStarts.map { it.first }
            return
        }
        val existing = layers.firstOrNull { it.metadata.id == neighbour.id }
        val incoming = existing ?: SongInfoLayer(neighbour, if (total < 0f) 1f else -1f)
        val start = if (total < 0f) 1f else -1f
        layers = dragStarts.map { it.first } + incoming
        drag = (total / width).coerceIn(-1f, 1f)
        for ((layer, initial) in dragStarts) layer.x = initial + drag
        incoming.x = start + drag
    }

    fun cancelDrag() {
        job?.cancel()
        val origin = source ?: return
        settle(origin, direction = if (drag < 0f) 1f else -1f) { clear() }
    }

    fun finishDrag(
        next: Boolean,
        currentMetadata: () -> MediaMetadata?,
        canSlide: () -> Boolean,
        action: () -> Unit,
    ) {
        val origin = source ?: return
        if (currentMetadata()?.id != origin.id) {
            clear()
            return
        }
        val destination = if (next) this.next else previous
        if (destination == null || !canSlide()) {
            cancelDrag()
            action()
            return
        }
        target = destination
        pendingSwipe = true
        settle(destination, direction = if (next) -1f else 1f) {
            if (currentMetadata()?.id != origin.id) {
                clear()
                return@settle
            }
            pendingSwipe = false
            if (!canSlide()) {
                cancelDrag()
                action()
            } else {
                settled = true
                actionDispatched = true
                action()
                delay(SONG_INFO_CONFIRM_MS)
                cancelDrag()
            }
        }
    }

    private fun settle(destination: MediaMetadata, direction: Float, finished: suspend () -> Unit) {
        job?.cancel()
        val starts = layers.map { it to it.x }
        job = scope.launch {
            animate(
                0f,
                1f,
                animationSpec = tween(
                    durationMillis = if (ChorusMotion.isThermalSafe) 180 else SONG_INFO_SLIDE_MS,
                    easing = ChorusMotion.EaseGlide,
                ),
            ) { value, _ ->
                for ((layer, start) in starts) {
                    val end = if (layer.metadata.id == destination.id) 0f else direction
                    layer.x = start + (end - start) * value
                }
            }
            finished()
        }
    }

    fun clear() {
        job?.cancel()
        job = null
        source = null
        target = null
        settled = false
        actionDispatched = false
        pendingSwipe = false
        next = null
        previous = null
        layers = emptyList()
        dragStarts = emptyList()
    }
}

@Composable
internal fun SlidingSongInfo(
    metadata: MediaMetadata,
    transition: SongInfoTransition,
    modifier: Modifier = Modifier,
    content: @Composable (MediaMetadata) -> Unit,
) {
    Box(
        modifier = modifier
            .onSizeChanged { transition.width = it.width.toFloat() }
            .clipToBounds(),
    ) {
        for (layer in transition.visibleLayers(metadata)) {
            key(layer.metadata.id) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .graphicsLayer { translationX = layer.x * size.width },
                ) {
                    content(if (layer.metadata.id == metadata.id) metadata else layer.metadata)
                }
            }
        }
    }
}
