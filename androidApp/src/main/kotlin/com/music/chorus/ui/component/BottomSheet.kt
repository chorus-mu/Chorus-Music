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
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.constants.NavigationBarAnimationSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.pow

private const val SHEET_FADE_LEAD = 0.15f

/**
 * Shared screen-space bounds of the visible floating Mini Player pill so
 * [BottomSheet] ignores taps/drags in empty transparent space around it.
 */
object MiniPlayerHitBounds {
    @Volatile
    var rect: Rect? = null
}

val PlayerSheetMotionSpec: AnimationSpec<Dp> = pushkar.chorus.music.ui.theme.ChorusMotion.SheetSpring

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
    pinnedCollapsedOffsetY: Density.() -> Float = { 0f },
    content: @Composable BoxScope.() -> Unit,
) {
    val density = LocalDensity.current
    val bottomSystemGesturePx = with(density) {
        maxOf(36.dp.toPx(), WindowInsets.systemGestures.getBottom(density).toFloat())
    }

    val isSheetVisible by remember(state) {
        derivedStateOf { !state.isDismissed && state.progress > 0.001f }
    }
    if (isSheetVisible) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = state.progress.coerceIn(0f, 1f)
                    alpha = (p * 0.42f).coerceIn(0f, 0.42f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                }
                .background(androidx.compose.ui.graphics.Color.Black)
        )
    }
    val sheetShape = remember { RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp) }
    val isPartiallyOrCollapsed by remember(state) {
        derivedStateOf { !state.isExpanded && state.progress < 0.999f }
    }
    val isPinnedMiniInteractive by remember(state) {
        derivedStateOf { !state.isExpanded && state.progress < 0.45f }
    }
    var isDraggingPinned by remember { androidx.compose.runtime.mutableStateOf(false) }
    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                val y = (state.expandedBound - state.value)
                    .toPx()
                    .coerceAtLeast(0f)
                translationY = y
                compositingStrategy = CompositingStrategy.Auto
            }
            .let { mod ->
                var originInRoot by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
                // Skip duplicate main-sheet drag while collapsed with pinnedCollapsedContent so two
                // handlers never compete against slow vertical drags on the Mini Player pill.
                val attachMainDrag = pinnedCollapsedContent == null || !state.isCollapsed
                mod
                    .onGloballyPositioned { coords -> originInRoot = coords.positionInRoot() }
                    .let { m ->
                        if (attachMainDrag) {
                            m.sheetVerticalDrag(
                                state = state,
                                isExpandable = isExpandable,
                                bottomSystemGesturePx = bottomSystemGesturePx,
                                onDismiss = onDismiss,
                                rootOriginProvider = { originInRoot },
                            )
                        } else {
                            m
                        }
                    }
            }
    ) {
        if (!state.isCollapsed && !state.isDismissed) {
            BackHandler(onBack = state::collapseSoft)
        }

        if (!state.isDismissed) {
            if (isSheetVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val p = state.progress.coerceIn(0f, 1f)
                            alpha = ((p - SHEET_FADE_LEAD) / (1f - SHEET_FADE_LEAD)).coerceIn(0f, 1f)
                            shape = sheetShape
                            clip = p < 0.999f
                            compositingStrategy = if (p in 0.001f..0.999f) {
                                CompositingStrategy.ModulateAlpha
                            } else {
                                CompositingStrategy.Auto
                            }
                        },
                    content = background,
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = state.progress.coerceIn(0f, 1f)
                        alpha = ((p - SHEET_FADE_LEAD) / (1f - SHEET_FADE_LEAD)).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.Auto
                    },
                content = content
            )
        }

        if (isPartiallyOrCollapsed && (onDismiss == null || !state.isDismissed)) {
            Box(
                modifier =
                    Modifier
                        .offset {
                            if (state.progress < 0.45f) IntOffset.Zero else IntOffset(0, 100_000)
                        }
                        .graphicsLayer {
                            val p = state.progress.coerceIn(0f, 1f)
                            alpha = if (p >= 1f) {
                                0f
                            } else {
                                val t = (1f - (p / 0.45f)).coerceIn(0f, 1f)
                                t * t * (3f - 2f * t)
                            }
                            compositingStrategy = CompositingStrategy.Auto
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

    if (pinnedCollapsedContent != null && (onDismiss == null || !state.isDismissed)) {
        Box(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(state.collapsedBound)
                    .offset {
                        if (isPinnedMiniInteractive || isDraggingPinned) IntOffset.Zero else IntOffset(0, 100_000)
                    }
                    .graphicsLayer {
                        val p = state.progress.coerceIn(0f, 1f)
                        val travelPx = (state.expandedBound - state.collapsedBound).toPx().coerceAtLeast(1f)
                        val pulledPx = p * travelPx
                        val liftEasePx = 72.dp.toPx()
                        val rubberBandLift = if (pulledPx > 0f) {
                            0.5f * 2f * liftEasePx * (kotlin.math.sqrt(1f + pulledPx / liftEasePx) - 1f)
                        } else {
                            0f
                        }
                        val dismissDrop = (state.collapsedBound - state.value).toPx().coerceAtLeast(0f)
                        val dismissSpan = (state.collapsedBound - state.dismissedBound).value.coerceAtLeast(1f)
                        val dismissFraction = ((state.collapsedBound - state.value).value / dismissSpan).coerceIn(0f, 1f)
                        val dismissAlpha = (1f - dismissFraction * dismissFraction).coerceIn(0f, 1f)
                        translationY = dismissDrop + pinnedCollapsedOffsetY() - rubberBandLift
                        val liftScale = 1f - 0.03f * (p / 0.25f).coerceIn(0f, 1f)
                        scaleX = liftScale
                        scaleY = liftScale
                        alpha = if (p >= 0.45f) {
                            0f
                        } else {
                            val t = (1f - (p / 0.45f)).coerceIn(0f, 1f)
                            (t * t * (3f - 2f * t)) * dismissAlpha
                        }
                        compositingStrategy = CompositingStrategy.Auto
                    },
            ) {
                var pinnedOrigin by remember { androidx.compose.runtime.mutableStateOf(Offset.Zero) }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(Alignment.Top)
                        .onGloballyPositioned { coords -> pinnedOrigin = coords.positionInRoot() }
                        .then(
                            if (isPinnedMiniInteractive || isDraggingPinned) {
                                Modifier
                                    .sheetVerticalDrag(
                                        state = state,
                                        isExpandable = isExpandable,
                                        bottomSystemGesturePx = bottomSystemGesturePx,
                                        onDismiss = onDismiss,
                                        rootOriginProvider = { pinnedOrigin },
                                        onDraggingChange = { isDraggingPinned = it },
                                    )
                                    .pointerInput(isExpandable, state) {
                                        if (!isExpandable) return@pointerInput
                                        while (true) {
                                            awaitPointerEventScope {
                                                val down = awaitFirstDown(requireUnconsumed = false)
                                                val hitRect = MiniPlayerHitBounds.rect
                                                val downInRoot = pinnedOrigin + down.position
                                                if (hitRect != null && !hitRect.contains(downInRoot)) {
                                                    return@awaitPointerEventScope
                                                }
                                                val slop = viewConfiguration.touchSlop
                                                var moved = false
                                                while (true) {
                                                    val event = awaitPointerEvent()
                                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                                    if ((ch.position - down.position).getDistance() > slop) {
                                                        moved = true
                                                    }
                                                    if (!ch.pressed) {
                                                        if (!moved && !ch.isConsumed) {
                                                            ch.consume()
                                                            state.expandSoft()
                                                        }
                                                        break
                                                    }
                                                }
                                            }
                                        }
                                    }
                            } else {
                                Modifier
                            }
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
    rootOriginProvider: () -> Offset = { Offset.Zero },
    onDraggingChange: (Boolean) -> Unit = {},
): Modifier = pointerInput(state, isExpandable, bottomSystemGesturePx, onDismiss) {
    if (!isExpandable) return@pointerInput
    val velocityTracker = VelocityTracker()

    while (true) {
        awaitPointerEventScope {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (state.isCollapsed) {
                val hitRect = MiniPlayerHitBounds.rect
                val downInRoot = rootOriginProvider() + down.position
                if (hitRect != null && !hitRect.contains(downInRoot)) {
                    return@awaitPointerEventScope
                }
            } else if (down.position.y >= size.height - bottomSystemGesturePx) {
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
                    val isUpwardPull = moved.y < 0f &&
                        kotlin.math.abs(moved.x) < -moved.y * 1.5f
                    val isDownwardDismiss = onDismiss != null && moved.y > 0f &&
                        kotlin.math.abs(moved.x) < moved.y * 1.2f
                    val isVerticalPull = isUpwardPull || isDownwardDismiss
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
                onDraggingChange(true)
                try {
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
                } finally {
                    onDraggingChange(false)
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
        if (activeTarget == collapsedBound && activeAnimationJob?.isActive == true) return
        if (value == collapsedBound && activeAnimationJob?.isActive != true) return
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
                durationMillis = 460,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun collapseForNavigation() {
        collapse(
            playerMotionSpec ?: tween(
                durationMillis = 460,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun expandSoft() {
        expand(
            playerMotionSpec ?: tween(
                durationMillis = 460,
                easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f),
            )
        )
    }

    fun dismiss(onFinished: (() -> Unit)? = null) {
        activeAnimationJob?.cancel()
        activeTarget = dismissedBound
        activeAnimationJob = coroutineScope.launch {
            var completed = false
            try {
                animatable.animateTo(
                    targetValue = animatable.lowerBound!!,
                    animationSpec = tween(
                        durationMillis = 240,
                        easing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f),
                    ),
                )
                completed = true
            } finally {
                if (activeTarget == dismissedBound) activeTarget = null
                if (completed) {
                    onAnchorChanged(dismissedAnchor)
                    onFinished?.invoke()
                }
            }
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
                dismiss(onFinished = onDismiss)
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
                        dismiss(onFinished = onDismiss)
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
