package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.chromeWashBrush
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.theme.pillWashBrush

val FloatingRailPillWidth = 64.dp
val FloatingRailOuterPadding = 12.dp
val FloatingRailSlotWidth = FloatingRailPillWidth + FloatingRailOuterPadding * 2
private val FloatingRailItemHeight = 52.dp
private val FloatingRailItemSpacing = 6.dp

@Immutable
private data class NavItemState(
    val isSelected: Boolean,
    val iconRes: Int
)

@Stable
fun isRouteSelected(currentRoute: String?, screenRoute: String, navigationItems: List<Screens>): Boolean {
    if (currentRoute == null) return false
    if (currentRoute == screenRoute) return true
    return navigationItems.any { it.route == screenRoute } &&
            currentRoute.startsWith("$screenRoute/")
}

@Composable
fun AppNavigationRail(
    navigationItems: List<Screens>,
    currentRoute: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    cutoutInsets: WindowInsets = WindowInsets(0.dp),
    accountImageUrl: String? = null,
    onAccountClick: (() -> Unit)? = null,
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
    val railBaseColor = when {
        isNothing -> nothingTokens.surface1
        isDarkChrome -> Color.Black
        else -> floatingToolbarContainerColor(pureBlack = pureBlack)
    }
    val railShape = RoundedCornerShape(32.dp)
    val railBorderColor = when {
        isNothing -> nothingTokens.border
        activeWash != null -> activeWash.primary.copy(alpha = if (isDarkChrome) 0.32f else 0.24f)
        pureBlack || isDarkChrome -> Color.White.copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
    }
    val railBorderWidth = if (isNothing) nothingTokens.borderWidth else 0.75.dp
    val railBgModifier = if (activeWash != null) {
        Modifier.background(
            brush = activeWash.chromeWashBrush(
                baseColor = railBaseColor,
                isDark = isDarkChrome,
                intensity = washIntensity,
            ),
            shape = railShape,
        )
    } else {
        Modifier.background(railBaseColor, railShape)
    }

    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val rawActiveIndex = navigationItems.indexOfFirst { screen ->
        isRouteSelected(currentRoute, screen.route, navigationItems)
    }
    val hasSelection = rawActiveIndex >= 0
    val activeIndex = rawActiveIndex.coerceAtLeast(0)
    val pillVisibility by animateFloatAsState(
        targetValue = if (hasSelection) 1f else 0f,
        animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing),
        label = "railPillVisibility",
    )
    var containerWidthPx by remember { mutableIntStateOf(0) }
    var containerHeightPx by remember { mutableIntStateOf(0) }
    val itemHeightPx = with(density) { FloatingRailItemHeight.toPx() }
    val itemSpacingPx = with(density) { FloatingRailItemSpacing.toPx() }
    val stepPx = itemHeightPx + itemSpacingPx
    val pillMotion = remember(coroutineScope) { NavPillMotion(coroutineScope, activeIndex) }
    val growHeightPx = with(density) { PILL_GROW_HEIGHT.toPx() }
    val growWidthPx = with(density) { 10.dp.toPx() }

    LaunchedEffect(stepPx) {
        if (stepPx > 0f) {
            pillMotion.stepDp = with(density) { stepPx.toDp().value }
        }
    }

    var hasSnappedOnMount by remember { mutableStateOf(false) }
    LaunchedEffect(activeIndex, stepPx, hasSelection) {
        if (!hasSelection) return@LaunchedEffect
        if (!hasSnappedOnMount && stepPx > 0f) {
            pillMotion.snapTo(activeIndex)
            hasSnappedOnMount = true
        } else if (hasSnappedOnMount) {
            pillMotion.animateTo(activeIndex)
        }
    }

    val baseFillColor = floatingToolbarSelectedItemContainerColor(pureBlack)
    val activePillShape = RoundedCornerShape(percent = 50)
    val activePillBgModifier = when {
        isNothing -> Modifier.background(nothingTokens.accentRed.copy(alpha = 0.18f), activePillShape)
        activeWash != null -> Modifier.background(
            brush = activeWash.pillWashBrush(
                baseColor = baseFillColor,
                isDark = isDarkChrome,
                intensity = washIntensity,
            ),
            shape = activePillShape,
        )
        else -> Modifier.background(baseFillColor, activePillShape)
    }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .windowInsetsPadding(
                WindowInsets.systemBars
                    .only(WindowInsetsSides.Start + WindowInsetsSides.Vertical)
                    .union(cutoutInsets.only(WindowInsetsSides.Start))
            )
            .padding(
                start = FloatingRailOuterPadding,
                end = FloatingRailOuterPadding,
                top = FloatingRailOuterPadding,
                bottom = FloatingRailOuterPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // No parent .clip(railShape) so the lifted sliding pill matches FloatingNavigationToolbar.
        Column(
            modifier = Modifier
                .width(FloatingRailPillWidth)
                .fillMaxHeight()
                .then(railBgModifier)
                .border(width = railBorderWidth, color = railBorderColor, shape = railShape)
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp)
                    .onSizeChanged {
                        containerWidthPx = it.width
                        containerHeightPx = it.height
                    },
            ) {
                // Exact Portrait NavPillMotion lifted/growing glass pill along vertical axis
                if (navigationItems.isNotEmpty() && containerWidthPx > 0 && containerHeightPx > 0) {
                    Box(
                        modifier = Modifier
                            .pillPlacement(
                                center = {
                                    Offset(
                                        x = containerWidthPx / 2f,
                                        y = pillMotion.position * stepPx + itemHeightPx / 2f,
                                    )
                                },
                                size = {
                                    val rest = Size(containerWidthPx.toFloat(), itemHeightPx)
                                    val lifted = Size(
                                        containerWidthPx.toFloat() + growWidthPx,
                                        itemHeightPx + growHeightPx,
                                    )
                                    pillMotion.liveSize(rest, lifted)
                                },
                            )
                            .graphicsLayer {
                                alpha = pillVisibility
                                val liftAlpha = pillMotion.material * rimOf(pillMotion.liftPresence) * pillVisibility
                                shadowElevation = 6.dp.toPx() * liftAlpha
                                shape = activePillShape
                                clip = false
                                compositingStrategy = CompositingStrategy.Auto
                            }
                            .then(activePillBgModifier)
                            .border(
                                width = 1.dp,
                                color = if (isNothing) {
                                    nothingTokens.accentRed.copy(alpha = 0.45f)
                                } else {
                                    Color.White.copy(
                                        alpha = (0.38f * pillMotion.material * rimOf(pillMotion.liftPresence)).coerceIn(0f, 1f),
                                    )
                                },
                                shape = activePillShape,
                            ),
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(FloatingRailItemSpacing),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    navigationItems.forEach { screen ->
                        val isSelected = remember(currentRoute, screen.route) {
                            isRouteSelected(currentRoute, screen.route, navigationItems)
                        }
                        val iconRes = remember(isSelected, screen) {
                            if (isSelected) screen.iconIdActive else screen.iconIdInactive
                        }
                        val interactionSource = remember { MutableInteractionSource() }
                        val iconTint = when {
                            isSelected && isNothing -> nothingTokens.textPrimary
                            isSelected -> MaterialTheme.colorScheme.primary
                            isNothing -> nothingTokens.textSecondary
                            pureBlack || isDarkChrome -> Color.White.copy(alpha = 0.80f)
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val labelAlpha by animateFloatAsState(
                            targetValue = if (isSelected) 1f else 0f,
                            animationSpec = tween(durationMillis = 180),
                            label = "railLabelAlpha",
                        )

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(FloatingRailItemHeight)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    role = Role.Tab,
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onItemClick(screen, isSelected)
                                    },
                                ),
                        ) {
                            Icon(
                                painter = painterResource(id = iconRes),
                                contentDescription = stringResource(screen.titleId),
                                tint = iconTint,
                                modifier = Modifier
                                    .size(24.dp)
                                    .graphicsLayer {
                                        // Shift icon up slightly when label is visible without resizing layout slot.
                                        translationY = -5.dp.toPx() * labelAlpha
                                    },
                            )
                            val rawLabel = stringResource(screen.titleId)
                            Text(
                                text = if (isNothing) rawLabel.uppercase() else rawLabel,
                                color = iconTint,
                                fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                                fontSize = if (isNothing) 8.sp else 9.sp,
                                letterSpacing = if (isNothing) 0.6.sp else 0.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(bottom = 5.dp, start = 2.dp, end = 2.dp)
                                    .graphicsLayer { alpha = labelAlpha },
                            )
                        }
                    }
                }
            }

            if (onAccountClick != null) {
                TopBarAccountButton(
                    accountImageUrl = accountImageUrl,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onAccountClick()
                    },
                    modifier = Modifier.clip(CircleShape),
                )
            } else {
                Spacer(Modifier.height(0.dp))
            }
        }
    }
}

@Composable
fun AppNavigationBar(
    navigationItems: List<Screens>,
    currentRoute: String?,
    onItemClick: (Screens, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    pureBlack: Boolean = false,
    slimNav: Boolean = false,
    glassEnabled: Boolean = false
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val containerColor = when {
        isNothing -> nothingTokens.surface1
        pureBlack -> Color.Black
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val contentColor = when {
        isNothing -> nothingTokens.textPrimary
        pureBlack -> Color.White
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val haptics = LocalHapticFeedback.current
    val viewConfiguration = LocalViewConfiguration.current

    val navModifier = if (isNothing) {
        val borderColor = nothingTokens.border
        val borderWidth = nothingTokens.borderWidth
        modifier.drawBehind {
            val stroke = borderWidth.toPx()
            val y = stroke / 2f
            drawLine(
                color = borderColor,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = stroke,
            )
        }
    } else {
        modifier
    }

    NavigationBar(
        modifier = navModifier,
        containerColor = containerColor,
        contentColor = contentColor
    ) {
        navigationItems.forEach { screen ->
            val isSelected = remember(currentRoute, screen.route) {
                isRouteSelected(currentRoute, screen.route, navigationItems)
            }
            val iconRes = remember(isSelected, screen) {
                if (isSelected) screen.iconIdActive else screen.iconIdInactive
            }

            val interactionSource = remember { MutableInteractionSource() }

            NavigationBarItem(
                selected = isSelected,
                onClick = {
                    onItemClick(screen, isSelected)
                },
                interactionSource = interactionSource,
                icon = {
                    Icon(
                        painter = painterResource(id = iconRes),
                        contentDescription = stringResource(screen.titleId)
                    )
                },
                label = if (!slimNav) {
                    {
                        Text(
                            text = stringResource(screen.titleId),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                } else null
            )
        }
    }
}
