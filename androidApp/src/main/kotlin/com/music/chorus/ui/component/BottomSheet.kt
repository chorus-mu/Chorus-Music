package pushkar.chorus.music.ui.component

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.DraggableState
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.constants.NavigationBarAnimationSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.pow

val PlayerSheetMotionSpec: AnimationSpec<Dp> = spring(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = 195f,
    visibilityThreshold = 0.5.dp,
)

@Composable
fun BottomSheet(
    state: BottomSheetState,
    modifier: Modifier = Modifier,
    background: @Composable (BoxScope.() -> Unit) = { },
    onDismiss: (() -> Unit)? = null,
    collapsedContent: @Composable BoxScope.() -> Unit,
    isExpandable: Boolean = true,
    overlayContent: (@Composable BoxScope.() -> Unit)? = null,
    pinnedCollapsedContent: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val bottomSystemGesturePx = with(density) {
        maxOf(36.dp.toPx(), WindowInsets.systemGestures.getBottom(density).toFloat())
    }

    if (!state.isDismissed) {
        Box(
            modifier = modifier
                .graphicsLayer {
                    val p = state.progress.coerceIn(0f, 1f)
                    alpha = when {
                        p <= 0.001f -> 0f
                        p >= 0.08f -> 1f
                        else -> (p / 0.08f).coerceIn(0f, 1f)
                    }
                }
                .fillMaxSize(),
            content = background
        )
    }
    val sheetShape = remember { RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val y = (state.expandedBound - state.value)
                    .toPx()
                    .coerceAtLeast(0f)
                translationY = y
                // Keep shape/clip stable during transitions to avoid GPU clipping-surface thrashing.
                shape = sheetShape
                clip = state.progress < 0.999f
            }
            .sheetVerticalDrag(
                state = state,
                isExpandable = isExpandable,
                bottomSystemGesturePx = bottomSystemGesturePx,
                onDismiss = onDismiss,
            )
    ) {
        if (!state.isCollapsed && !state.isDismissed) {
            BackHandler(onBack = state::collapseSoft)
        }

        if (!state.isDismissed) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = when {
                            state.progress <= 0.01f -> 0f
                            state.progress >= 0.15f -> 1f
                            else -> ((state.progress - 0.01f) / 0.14f).coerceIn(0f, 1f)
                        }
                    },
                content = content
            )
        }

        if (!state.isExpanded && state.progress < 1f && (onDismiss == null || !state.isDismissed)) {
            Box(
                modifier =
                    Modifier
                        .graphicsLayer {
                            alpha = if (state.progress >= 1f) {
                                0f
                            } else {
                                val t = (1f - (state.progress / 0.45f)).coerceIn(0f, 1f)
                                t * t * (3f - 2f * t)
                            }
                        }
                        .fillMaxWidth()
                        .height(state.collapsedBound),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (isExpandable) state.expandSoft() },
                        ),
                    content = collapsedContent,
                )
            }
        }
    }

    if (pinnedCollapsedContent != null &&
        !state.isExpanded &&
        state.progress < 0.45f &&
        (onDismiss == null || !state.isDismissed)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(state.collapsedBound)
                    .graphicsLayer {
                        val dismissDrop = (state.collapsedBound - state.value).toPx().coerceAtLeast(0f)
                        translationY = dismissDrop
                        alpha = if (state.progress >= 1f) {
                            0f
                        } else {
                            val t = (1f - (state.progress / 0.45f)).coerceIn(0f, 1f)
                            t * t * (3f - 2f * t)
                        }
                    }
                    .sheetVerticalDrag(
                        state = state,
                        isExpandable = isExpandable,
                        bottomSystemGesturePx = bottomSystemGesturePx,
                        onDismiss = onDismiss,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { if (isExpandable) state.expandSoft() },
                        ),
                    content = pinnedCollapsedContent,
                )
            }
        }
    }

    if (overlayContent != null) {
        Box(modifier = Modifier.fillMaxSize(), content = overlayContent)
    }
}

private fun Modifier.sheetVerticalDrag(
    state: BottomSheetState,
    isExpandable: Boolean,
    bottomSystemGesturePx: Float,
    onDismiss: (() -> Unit)?,
): Modifier = pointerInput(state, isExpandable, bottomSystemGesturePx, onDismiss) {
    if (!isExpandable) return@pointerInput
    val velocityTracker = VelocityTracker()

    while (true) {
        awaitPointerEventScope {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (!state.isCollapsed && down.position.y >= size.height - bottomSystemGesturePx) {
                return@awaitPointerEventScope
            }

            velocityTracker.resetTracking()
            var dragged = false
            val slopResult = if (state.isCollapsed) {
                var lockedPointer: androidx.compose.ui.input.pointer.PointerInputChange? = null
                val touchSlop = viewConfiguration.touchSlop
                while (lockedPointer == null) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed || change.isConsumed) break
                    val moved = change.position - down.position
                    if (moved.getDistance() < touchSlop) continue
                    val isVerticalPull = moved.y < 0f &&
                        kotlin.math.abs(moved.x) < -moved.y * 1.5f
                    if (!isVerticalPull) break
                    velocityTracker.addPointerInputChange(down)
                    velocityTracker.addPointerInputChange(change)
                    change.consume()
                    state.dispatchRawDelta(moved.y)
                    dragged = true
                    lockedPointer = change
                }
                lockedPointer
            } else {
                awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                    velocityTracker.addPointerInputChange(change)
                    change.consume()
                    state.dispatchRawDelta(over)
                    dragged = true
                }
            }
            if (slopResult != null) {
                val completed = verticalDrag(slopResult.id) { change ->
                    val delta = change.positionChange().y
                    velocityTracker.addPointerInputChange(change)
                    change.consume()
                    state.dispatchRawDelta(delta)
                    dragged = true
                }
                if (completed) {
                    val velocity = -velocityTracker.calculateVelocity().y
                    velocityTracker.resetTracking()
                    state.performFling(velocity, onDismiss)
                } else if (dragged) {
                    velocityTracker.resetTracking()
                    state.performFling(0f, onDismiss)
                }
            } else if (dragged) {
                velocityTracker.resetTracking()
                state.performFling(0f, onDismiss)
            }
        }
    }
}

@Stable
class BottomSheetState(
    draggableState: DraggableState,
    private val coroutineScope: CoroutineScope,
    private val animatable: Animatable<Dp, AnimationVector1D>,
    private val onAnchorChanged: (Int) -> Unit,
    val collapsedBound: Dp,
    private val playerMotionSpec: AnimationSpec<Dp>? = null,
    private val density: Density,
) : DraggableState by draggableState {
    val dismissedBound: Dp
        get() = animatable.lowerBound!!

    val expandedBound: Dp
        get() = animatable.upperBound!!

    val value by animatable.asState()

    val isDismissed by derivedStateOf {
        value == animatable.lowerBound!!
    }

    val isCollapsed by derivedStateOf {
        value == collapsedBound
    }

    val isExpanded by derivedStateOf {
        value == animatable.upperBound
    }

    val progress by derivedStateOf {
        1f - (animatable.upperBound!! - animatable.value) / (animatable.upperBound!! - collapsedBound)
    }

    private var activeAnimationJob: kotlinx.coroutines.Job? = null
    private var activeTarget: Dp? = null

    fun collapse(animationSpec: AnimationSpec<Dp>) {
        // Ignore duplicate collapse requests while already settling toward collapsedBound (prevents stutter on rapid taps).
        if (activeTarget == collapsedBound && activeAnimationJob?.isActive == true) return
        if (value == collapsedBound && activeAnimationJob?.isActive != true) return
        // Cancel any competing in-flight transition and carry current velocity into the new spring.
        // Only notify anchor listeners when the animation completes cleanly (never on cancellation).
        activeAnimationJob?.cancel()
        activeTarget = collapsedBound
        activeAnimationJob = coroutineScope.launch {
            try {
                animatable.animateTo(
                    targetValue = collapsedBound,
                    animationSpec = animationSpec,
                    initialVelocity = animatable.velocity,
                )
                onAnchorChanged(collapsedAnchor)
            } finally {
                if (activeTarget == collapsedBound) activeTarget = null
            }
        }
    }

    fun expand(animationSpec: AnimationSpec<Dp>) {
        val target = animatable.upperBound!!
        if (activeTarget == target && activeAnimationJob?.isActive == true) return
        if (value == target && activeAnimationJob?.isActive != true) return
        activeAnimationJob?.cancel()
        activeTarget = target
        activeAnimationJob = coroutineScope.launch {
            try {
                animatable.animateTo(
                    targetValue = target,
                    animationSpec = animationSpec,
                    initialVelocity = animatable.velocity,
                )
                onAnchorChanged(expandedAnchor)
            } finally {
                if (activeTarget == target) activeTarget = null
            }
        }
    }

    private fun collapse() {
        collapse(playerMotionSpec ?: SpringSpec())
    }

    private fun expand() {
        expand(playerMotionSpec ?: SpringSpec())
    }

    fun collapseSoft() {
        collapse(
            playerMotionSpec ?: tween(
                durationMillis = 300,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun collapseForNavigation() {
        collapse(
            tween(
                durationMillis = 340,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun expandSoft() {
        expand(
            playerMotionSpec ?: tween(
                durationMillis = 300,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun dismiss() {
        activeAnimationJob?.cancel()
        activeAnimationJob = coroutineScope.launch {
            animatable.animateTo(
                targetValue = animatable.lowerBound!!,
                initialVelocity = animatable.velocity,
            )
            onAnchorChanged(dismissedAnchor)
        }
    }

    suspend fun dismissAndWait() {
        activeAnimationJob?.cancel()
        try {
            animatable.animateTo(animatable.lowerBound!!)
        } finally {
            onAnchorChanged(dismissedAnchor)
        }
    }

    fun snapTo(value: Dp) {
        activeAnimationJob?.cancel()
        activeAnimationJob = coroutineScope.launch {
            animatable.snapTo(value)
        }
    }

    fun performFling(velocity: Float, onDismiss: (() -> Unit)?) {
        if (velocity > 250) {
            settleFromFling(expandedBound, velocity)
        } else if (velocity < -250) {
            if (value < collapsedBound && onDismiss != null) {
                dismiss()
                onDismiss.invoke()
            } else {
                settleFromFling(collapsedBound, velocity)
            }
        } else {
            val l0 = dismissedBound
            val l1 = dismissedBound + (collapsedBound - dismissedBound) / 2
            val l2 = collapsedBound + (expandedBound - collapsedBound) / 2
            val l3 = expandedBound

            when (value) {
                in l0..l1 -> {
                    if (onDismiss != null) {
                        dismiss()
                        onDismiss.invoke()
                    } else {
                        settleFromFling(collapsedBound, velocity)
                    }
                }

                in l1..l2 -> settleFromFling(collapsedBound, velocity)
                in l2..l3 -> settleFromFling(expandedBound, velocity)
                else -> Unit
            }
        }
    }

    private fun settleFromFling(target: Dp, velocityPx: Float) {
        val motionSpec = playerMotionSpec
        if (motionSpec == null) {
            if (target == expandedBound) expand() else collapse()
            return
        }

        val towardTarget = if (target == expandedBound) {
            velocityPx.coerceAtLeast(0f)
        } else {
            velocityPx.coerceAtMost(0f)
        }
        val initialVelocity = with(density) { towardTarget.toDp() }
        val targetAnchor = if (target == expandedBound) expandedAnchor else collapsedAnchor
        activeAnimationJob?.cancel()
        activeAnimationJob = coroutineScope.launch {
            try {
                animatable.animateTo(target, motionSpec, initialVelocity)
            } finally {
                onAnchorChanged(targetAnchor)
            }
        }
    }

    val preUpPostDownNestedScrollConnection
        get() = object : NestedScrollConnection {
            var isTopReached = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (isExpanded && available.y < 0) {
                    isTopReached = false
                }

                return if (isTopReached && available.y < 0 && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (!isTopReached) {
                    isTopReached = consumed.y == 0f && available.y > 0
                }

                return if (isTopReached && source == NestedScrollSource.UserInput) {
                    dispatchRawDelta(available.y)
                    available
                } else {
                    Offset.Zero
                }
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                return if (isTopReached) {
                    val velocity = -available.y
                    performFling(velocity, null)

                    available
                } else {
                    Velocity.Zero
                }
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                isTopReached = false
                return Velocity.Zero
            }
        }
}

const val expandedAnchor = 2
const val collapsedAnchor = 1
const val dismissedAnchor = 0

@Composable
fun rememberBottomSheetState(
    dismissedBound: Dp,
    expandedBound: Dp,
    collapsedBound: Dp = dismissedBound,
    initialAnchor: Int = dismissedAnchor,
    playerMotionSpec: AnimationSpec<Dp>? = null,
): BottomSheetState {
    val density = LocalDensity.current
    val bottomSystemGesturePx = with(density) {
        maxOf(36.dp.toPx(), WindowInsets.systemGestures.getBottom(density).toFloat())
    }
    val coroutineScope = rememberCoroutineScope()

    var previousAnchor by rememberSaveable {
        mutableIntStateOf(initialAnchor)
    }
    val animatable = remember {
        Animatable(0.dp, Dp.VectorConverter)
    }

    return remember(dismissedBound, expandedBound, collapsedBound, coroutineScope, playerMotionSpec) {
        val initialValue = when (previousAnchor) {
            expandedAnchor -> expandedBound
            collapsedAnchor -> collapsedBound
            dismissedAnchor -> dismissedBound
            else -> error("Unknown BottomSheet anchor")
        }

        animatable.updateBounds(dismissedBound.coerceAtMost(expandedBound), expandedBound)
        coroutineScope.launch {
            if (previousAnchor == expandedAnchor) {
                animatable.snapTo(initialValue)
            } else {
                animatable.animateTo(initialValue, NavigationBarAnimationSpec)
            }
        }

        BottomSheetState(
            draggableState = DraggableState { delta ->
                coroutineScope.launch {
                    animatable.snapTo(animatable.value - with(density) { delta.toDp() })
                }
            },
            onAnchorChanged = { previousAnchor = it },
            coroutineScope = coroutineScope,
            animatable = animatable,
            collapsedBound = collapsedBound,
            playerMotionSpec = playerMotionSpec,
            density = density,
        )
    }
}
