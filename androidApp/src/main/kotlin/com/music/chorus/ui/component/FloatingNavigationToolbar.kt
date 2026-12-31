@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColor
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.FloatingToolbarScrollBehavior
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.theme.chromeWashBrush
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.pillWashBrush
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun FloatingNavigationToolbar(
    items: List<Screens>,
    pureBlack: Boolean,
    modifier: Modifier = Modifier,
    onFabClick: (() -> Unit)? = null,
    fabIconRes: Int? = null,
    fabContentDescription: String = "",
    onShuffleClick: (() -> Unit)? = null,
    shuffleIconRes: Int? = null,
    shuffleContentDescription: String = "",
    onSettingsClick: (() -> Unit)? = null,
    settingsIconRes: Int? = null,
    settingsContentDescription: String = "",
    scrollBehavior: FloatingToolbarScrollBehavior? = null,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    collapseProgress: Float = 0f,
    activeTab: Screens? = null,
    collapsedSize: androidx.compose.ui.unit.Dp = 64.dp,
    alignCollapsedToStart: Boolean = true,
    onExpandClick: () -> Unit = {},
    trailingCollapsedTab: Screens? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val haptics = LocalHapticFeedback.current
    val activeWash = if (isNothing) null else pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
    val washIntensity = pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current
    val isDarkChrome = androidx.core.graphics.ColorUtils.calculateLuminance(
        MaterialTheme.colorScheme.surface.let {
            android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        },
    ) < 0.5
    val chromeBaseColor = if (isNothing) {
        nothingTokens.surface1
    } else if (isDarkChrome) {
        Color.Black
    } else {
        floatingToolbarContainerColor(pureBlack = pureBlack)
    }
    val chromeTint = (washIntensity * if (isDarkChrome) 1.05f else 0.45f).coerceIn(0.05f, 0.38f)
    val toolbarContainerColor = chromeBaseColor
    val toolbarColors = FloatingToolbarDefaults.standardFloatingToolbarColors(
        toolbarContainerColor = toolbarContainerColor,
    )
    val hasFabAction = onFabClick != null && fabIconRes != null
    val toolbarShape = RoundedCornerShape(32.dp)
    val toolbarBorderColor = if (isNothing) {
        nothingTokens.border
    } else if (activeWash != null) {
        activeWash.primary.copy(alpha = if (isDarkChrome) 0.32f else 0.24f)
    } else if (pureBlack || isDarkChrome) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }
    val toolbarBgModifier = if (activeWash != null) {
        Modifier.background(
            brush = activeWash.chromeWashBrush(
                baseColor = chromeBaseColor,
                isDark = isDarkChrome,
                intensity = washIntensity,
            ),
            shape = toolbarShape,
        )
    } else {
        Modifier.background(toolbarContainerColor, toolbarShape)
    }
    val toolbarBorderWidth = if (isNothing) nothingTokens.borderWidth else 0.75.dp
    val clampedCollapse = collapseProgress.coerceIn(0f, 1f)
    val toolbarModifier = Modifier
        .widthIn(max = 420.dp)
        .fillMaxWidth()
        .border(width = toolbarBorderWidth, color = toolbarBorderColor, shape = toolbarShape)

    Box(
        modifier = modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        val showSelectedLabels = true
        val targetTab = activeTab ?: items.firstOrNull(isSelected) ?: items.firstOrNull()

        if (!hasFabAction && targetTab != null) {
            BoxWithConstraints(
                modifier = Modifier
                    .widthIn(max = 420.dp)
                    .fillMaxWidth(),
                contentAlignment = if (alignCollapsedToStart && clampedCollapse > 0.001f) {
                    Alignment.CenterStart
                } else {
                    Alignment.Center
                },
            ) {
                val expandedWidth = maxWidth
                val currentWidth = androidx.compose.ui.unit.lerp(expandedWidth, collapsedSize, clampedCollapse)
                val expandedRaw = ((1f - clampedCollapse) / 0.72f).coerceIn(0f, 1f)
                val expandedAlpha = expandedRaw * expandedRaw * (3f - 2f * expandedRaw)
                val collapsedRaw = ((clampedCollapse - 0.18f) / 0.62f).coerceIn(0f, 1f)
                val collapsedAlpha = collapsedRaw * collapsedRaw * (3f - 2f * collapsedRaw)
                val isCollapsedInteractive = clampedCollapse > 0.5f
                val activeIconTint = when {
                    isNothing -> nothingTokens.textPrimary
                    pureBlack -> Color.White
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val dynamicActiveIconTint = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.primary
                val leftCollapsedTab = if (trailingCollapsedTab != null && targetTab == trailingCollapsedTab) {
                    items.firstOrNull { it != trailingCollapsedTab } ?: targetTab
                } else {
                    targetTab
                }
                val isLeftTabActive = isSelected(leftCollapsedTab)

                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .width(currentWidth)
                        .height(collapsedSize)
                        .graphicsLayer { compositingStrategy = CompositingStrategy.Auto }
                        // No parent .clip(toolbarShape) so the lifted selection pill can
                        // smoothly expand slightly past the bar edges during motion.
                        .then(toolbarBgModifier)
                        .border(width = toolbarBorderWidth, color = toolbarBorderColor, shape = toolbarShape)
                        .then(
                            if (isCollapsedInteractive) {
                                Modifier.clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExpandClick()
                                }
                            } else {
                                Modifier
                            }
                        ),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = expandedAlpha
                                val s = 0.94f + 0.06f * expandedAlpha
                                scaleX = s
                                scaleY = s
                                compositingStrategy = CompositingStrategy.Auto
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        ToolbarItemsContainer(
                            items = items,
                            pureBlack = pureBlack,
                            showSelectedLabels = showSelectedLabels,
                            isSelected = isSelected,
                            onItemClick = onItemClick,
                            isInteractive = !isCollapsedInteractive,
                            isCollapsed = isCollapsedInteractive,
                        )
                    }
                    if (collapsedAlpha > 0.01f) {
                        Icon(
                            painter = painterResource(
                                if (isLeftTabActive) leftCollapsedTab.iconIdActive else leftCollapsedTab.iconIdInactive
                            ),
                            contentDescription = stringResource(leftCollapsedTab.titleId),
                            tint = dynamicActiveIconTint,
                            modifier = Modifier
                                .size(24.dp)
                                .graphicsLayer {
                                    alpha = collapsedAlpha
                                    val scale = 0.80f + 0.20f * collapsedAlpha
                                    scaleX = scale
                                    scaleY = scale
                                    compositingStrategy = CompositingStrategy.Auto
                                },
                        )
                    }
                    if (isCollapsedInteractive) {
                        // Top hit-target overlay ensures taps anywhere on the collapsed circle
                        // always expand the bar and are never swallowed by hidden tab children.
                        Box(
                            modifier = Modifier
                                .matchParentSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Button,
                                ) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExpandClick()
                                },
                        )
                    }
                }

                if (trailingCollapsedTab != null && collapsedAlpha > 0.01f) {
                    val isTrailingSelected = isSelected(trailingCollapsedTab)
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(collapsedSize)
                            .graphicsLayer {
                                alpha = collapsedAlpha
                                val scale = 0.80f + 0.20f * collapsedAlpha
                                scaleX = scale
                                scaleY = scale
                                compositingStrategy = CompositingStrategy.Auto
                            }
                            .clip(toolbarShape)
                            .then(toolbarBgModifier)
                            .border(width = toolbarBorderWidth, color = toolbarBorderColor, shape = toolbarShape)
                            .clickable(enabled = collapsedAlpha > 0.3f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onItemClick(trailingCollapsedTab, isTrailingSelected)
                            },
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isTrailingSelected) trailingCollapsedTab.iconIdActive
                                else trailingCollapsedTab.iconIdInactive
                            ),
                            contentDescription = stringResource(trailingCollapsedTab.titleId),
                            tint = if (isTrailingSelected) dynamicActiveIconTint else activeIconTint,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            return@Box
        }

        if (hasFabAction) {
            HorizontalFloatingToolbar(
                expanded = true,
                floatingActionButton = {
                    FloatingToolbarFabAction(
                        pureBlack = pureBlack,
                        onClick = onFabClick,
                        iconRes = fabIconRes,
                        contentDescription = fabContentDescription,
                    )
                },
                modifier = toolbarModifier,
                colors = toolbarColors,
                scrollBehavior = scrollBehavior,
                animationSpec = FloatingToolbarDefaults.animationSpec(),
            ) {
                ToolbarItemsContainer(
                    items = items,
                    pureBlack = pureBlack,
                    showSelectedLabels = showSelectedLabels,
                    isSelected = isSelected,
                    onItemClick = onItemClick
                )
            }
        } else {
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = toolbarModifier,
                colors = toolbarColors,
                scrollBehavior = scrollBehavior,
            ) {
                ToolbarItemsContainer(
                    items = items,
                    pureBlack = pureBlack,
                    showSelectedLabels = showSelectedLabels,
                    isSelected = isSelected,
                    onItemClick = onItemClick
                )
            }
        }
    }
}

@Composable
private fun ToolbarItemsContainer(
    items: List<Screens>,
    pureBlack: Boolean,
    showSelectedLabels: Boolean,
    isSelected: (Screens) -> Boolean,
    onItemClick: (Screens, Boolean) -> Unit,
    isInteractive: Boolean = true,
    isCollapsed: Boolean = false,
) {
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val layoutDirection = LocalLayoutDirection.current
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
    var rowWidthPx by remember { mutableIntStateOf(0) }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    val rawActiveIndex = items.indexOfFirst { isSelected(it) }
    val hasSelection = rawActiveIndex >= 0
    val activeIndex = rawActiveIndex.coerceAtLeast(0)
    val pillVisibility by animateFloatAsState(
        targetValue = if (hasSelection) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "navPillVisibility",
    )
    val tabWidthPx = if (rowWidthPx > 0 && items.isNotEmpty()) {
        rowWidthPx.toFloat() / items.size
    } else 0f

    val pillMotion = remember(coroutineScope) { NavPillMotion(coroutineScope, activeIndex) }
    val growHeightPx = with(density) { PILL_GROW_HEIGHT.toPx() }
    val growWidthPx = with(density) { 10.dp.toPx() }

    LaunchedEffect(tabWidthPx) {
        if (tabWidthPx > 0f) {
            pillMotion.stepDp = with(density) { tabWidthPx.toDp().value }
        }
    }

    var lastHapticTab by remember { mutableIntStateOf(activeIndex) }
    var hasSnappedOnExpand by remember { mutableStateOf(false) }
    LaunchedEffect(activeIndex, tabWidthPx, isCollapsed, hasSelection) {
        if (!hasSelection) return@LaunchedEffect
        lastHapticTab = activeIndex
        if ((isCollapsed || !hasSnappedOnExpand) && tabWidthPx > 0f) {
            pillMotion.snapTo(activeIndex)
            hasSnappedOnExpand = true
        } else if (hasSnappedOnExpand) {
            pillMotion.animateTo(activeIndex)
        }
    }

    val currentActiveIndex by rememberUpdatedState(activeIndex)
    val currentTabWidthPx by rememberUpdatedState(tabWidthPx)
    val currentLastIndex by rememberUpdatedState(items.lastIndex.coerceAtLeast(0))
    val currentItems by rememberUpdatedState(items)
    val currentOnItemClick by rememberUpdatedState(onItemClick)
    val currentIsRtl by rememberUpdatedState(layoutDirection == LayoutDirection.Rtl)
    val baseFillColor = floatingToolbarSelectedItemContainerColor(pureBlack)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 4.dp)
            .onSizeChanged {
                rowWidthPx = it.width
                rowHeightPx = it.height
            }
    ) {
        if (tabWidthPx > 0f && rowHeightPx > 0) {
            Box(
                modifier = Modifier
                    .pillPlacement(
                        center = {
                            val effectiveIndex = if (currentIsRtl) {
                                currentLastIndex - pillMotion.position
                            } else {
                                pillMotion.position
                            }
                            androidx.compose.ui.geometry.Offset(
                                x = (effectiveIndex + 0.5f) * tabWidthPx,
                                y = rowHeightPx / 2f,
                            )
                        },
                        size = {
                            val rest = androidx.compose.ui.geometry.Size(tabWidthPx, rowHeightPx.toFloat())
                            val lifted = androidx.compose.ui.geometry.Size(
                                tabWidthPx + growWidthPx,
                                rowHeightPx.toFloat() + growHeightPx,
                            )
                            pillMotion.liveSize(rest, lifted)
                        },
                    )
                    .graphicsLayer {
                        alpha = pillVisibility
                        val liftAlpha = pillMotion.material * rimOf(pillMotion.liftPresence) * pillVisibility
                        shadowElevation = 6.dp.toPx() * liftAlpha
                        shape = RoundedCornerShape(percent = 50)
                        clip = false
                        compositingStrategy = CompositingStrategy.Auto
                    }
                    .then(
                        run {
                            val pillWash = if (MaterialTheme.isNothingTheme) null else pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
                            val pillIntensity = pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current
                            val isDarkPill = androidx.core.graphics.ColorUtils.calculateLuminance(
                                MaterialTheme.colorScheme.surface.let {
                                    android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
                                },
                            ) < 0.5
                            if (pillWash != null) {
                                Modifier.background(
                                    brush = pillWash.pillWashBrush(
                                        baseColor = baseFillColor,
                                        isDark = isDarkPill,
                                        intensity = pillIntensity,
                                    ),
                                    shape = RoundedCornerShape(percent = 50),
                                )
                            } else {
                                Modifier.background(
                                    color = baseFillColor,
                                    shape = RoundedCornerShape(percent = 50),
                                )
                            }
                        }
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(
                            alpha = (0.38f * pillMotion.material * rimOf(pillMotion.liftPresence)).coerceIn(0f, 1f)
                        ),
                        shape = RoundedCornerShape(percent = 50),
                    )
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight()
                .then(
                    if (isInteractive) {
                        Modifier.pointerInput(Unit) {
                            var totalDrag = 0f
                            var dragStartIndex = currentActiveIndex
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    totalDrag = 0f
                                    dragStartIndex = currentActiveIndex
                                    pillMotion.startDrag()
                                },
                                onDragCancel = {
                                    pillMotion.release(currentActiveIndex)
                                },
                                onDragEnd = {
                                    val step = currentTabWidthPx
                                    val lastIndex = currentLastIndex
                                    val targetIndex = if (step > 0f && lastIndex > 0) {
                                        (dragStartIndex + totalDrag / step)
                                            .coerceIn(0f, lastIndex.toFloat())
                                            .roundToInt()
                                    } else {
                                        currentActiveIndex
                                    }
                                    pillMotion.release(targetIndex)
                                    if (targetIndex != currentActiveIndex) {
                                        currentOnItemClick(currentItems[targetIndex], false)
                                    }
                                },
                                onHorizontalDrag = { _, delta ->
                                    val step = currentTabWidthPx
                                    val lastIndex = currentLastIndex
                                    if (step <= 0f || lastIndex <= 0) return@detectHorizontalDragGestures
                                    val adjustedDelta = if (currentIsRtl) -delta else delta
                                    totalDrag += adjustedDelta
                                    val absoluteIndexFloat = (dragStartIndex + totalDrag / step)
                                        .coerceIn(0f, lastIndex.toFloat())
                                    pillMotion.dragTo(absoluteIndexFloat)

                                    val approxTab = absoluteIndexFloat.roundToInt()
                                    if (approxTab != lastHapticTab) {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        lastHapticTab = approxTab
                                    }
                                },
                            )
                        }
                    } else {
                        Modifier
                    }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { screen ->
                val selected = isSelected(screen)
                FloatingNavigationToolbarItem(
                    screen = screen,
                    selected = selected,
                    showSelectedLabel = showSelectedLabels,
                    pureBlack = pureBlack,
                    enabled = isInteractive,
                    onClick = {
                        if (isInteractive) onItemClick(screen, selected)
                    },
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }
    }
}

@Composable
private fun FloatingToolbarFabAction(
    pureBlack: Boolean,
    onClick: (() -> Unit)?,
    iconRes: Int?,
    contentDescription: String,
) {
    if (onClick == null || iconRes == null) return

    FloatingToolbarDefaults.VibrantFloatingActionButton(
        onClick = onClick,
        containerColor = floatingToolbarFabContainerColor(pureBlack = pureBlack),
        contentColor = floatingToolbarFabContentColor(pureBlack = pureBlack),
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription =
                contentDescription.ifEmpty {
                    stringResource(pushkar.chorus.music.R.string.create_playlist)
                },
        )
    }
}

@Composable
private fun FloatingNavigationToolbarItem(
    screen: Screens,
    selected: Boolean,
    showSelectedLabel: Boolean,
    pureBlack: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    val showLabel = selected && showSelectedLabel
    val transition = updateTransition(targetState = selected, label = "navItem_${screen.route}")

    val contentColor by transition.animateColor(
        transitionSpec = { tween(180) },
        label = "contentColor",
    ) { isSelected ->
        if (isSelected) floatingToolbarSelectedItemContentColor(pureBlack)
        else floatingToolbarItemContentColor(pureBlack)
    }

    val iconScale by transition.animateFloat(
        transitionSpec = {
            spring(
                dampingRatio = 0.8f,
                stiffness = 380f,
            )
        },
        label = "iconScale",
    ) { isSelected -> if (isSelected) 1.06f else 1.0f }

    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pressScale",
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Crossfade(
            targetState = selected,
            animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing),
            label = "iconCrossfade",
            modifier = Modifier.graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        ) { isSelected ->
            Icon(
                painter = painterResource(if (isSelected) screen.iconIdActive else screen.iconIdInactive),
                contentDescription = stringResource(screen.titleId),
                tint = contentColor,
                modifier = Modifier.size(22.dp),
            )
        }

        if (showSelectedLabel) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(screen.titleId),
                color = contentColor,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun floatingToolbarContainerColor(pureBlack: Boolean): Color {
    return if (pureBlack) {
        Color.Black
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
}

@Composable
private fun floatingToolbarFabContainerColor(pureBlack: Boolean): Color {
    return MaterialTheme.colorScheme.primaryContainer
}

@Composable
private fun floatingToolbarFabContentColor(pureBlack: Boolean): Color {
    return MaterialTheme.colorScheme.onPrimaryContainer
}

@Composable
internal fun floatingToolbarSelectedItemContainerColor(pureBlack: Boolean): Color {
    return if (MaterialTheme.isNothingTheme) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.secondaryContainer
    }
}

@Composable
private fun floatingToolbarSelectedItemContentColor(pureBlack: Boolean): Color {
    return if (MaterialTheme.isNothingTheme) {
        if (MaterialTheme.nothing.isDark) MaterialTheme.colorScheme.primary else Color.White
    } else {
        MaterialTheme.colorScheme.onSecondaryContainer
    }
}

@Composable
private fun floatingToolbarItemContentColor(pureBlack: Boolean): Color {
    return MaterialTheme.colorScheme.onSurfaceVariant
}

@Composable
private fun floatingToolbarMenuIconContainerColor(pureBlack: Boolean): Color {
    return MaterialTheme.colorScheme.secondaryContainer
}

@Composable
private fun floatingToolbarMenuIconContentColor(pureBlack: Boolean): Color {
    return MaterialTheme.colorScheme.onSecondaryContainer
}

@Composable
private fun FloatingNavigationToolbarActionItem(
    iconRes: Int,
    contentDescription: String,
    pureBlack: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.91f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "pressScale",
    )

    Row(
        modifier = modifier
            .scale(pressScale)
            .clip(RoundedCornerShape(24.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .widthIn(min = 48.dp)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = contentDescription,
            tint = floatingToolbarItemContentColor(pureBlack),
        )
    }
}
