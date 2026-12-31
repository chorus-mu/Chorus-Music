@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import pushkar.chorus.music.ui.player.BottomSheetPlayer
import kotlinx.coroutines.launch
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.FloatingToolbarBottomPadding
import pushkar.chorus.music.constants.FloatingToolbarHorizontalPadding
import pushkar.chorus.music.constants.MiniPlayerBottomSpacing
import pushkar.chorus.music.constants.MiniPlayerHeight
import pushkar.chorus.music.constants.NavigationBarHeight
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.utils.resetHeightOffset

@Composable
fun AppBottomBar(
    navController: NavController,
    currentRoute: String?,
    navigationItems: List<Screens>,
    playerBottomSheetState: BottomSheetState,
    shouldShowNavigationBar: Boolean,
    shouldShowMiniPlayer: Boolean = true,
    showRail: Boolean,
    isOffline: Boolean,
    useNewMiniPlayerDesign: Boolean,
    pureBlack: Boolean,
    bottomInset: Dp,
    bottomInsetDp: Dp,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    onShuffleClick: (() -> Unit)?,
    isNavBarHidden: Boolean = false,
    onExpandNavBar: () -> Unit = {},
    railOffsetWidth: Dp = 0.dp,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    val baseBg = if (pureBlack) Color.Black else MaterialTheme.colorScheme.surfaceContainer

    val showPlayerChrome = shouldShowMiniPlayer || shouldShowNavigationBar
    val chromeTransition = updateTransition(
        targetState = showPlayerChrome,
        label = "playerChromeVisibility",
    )
    val miniPlayerVisibility by chromeTransition.animateFloat(
        transitionSpec = { tween(260, easing = FastOutSlowInEasing) },
        label = "miniPlayerVisibility",
    ) { visible ->
        if (visible && shouldShowMiniPlayer) 1f else 0f
    }
    val navigationBarHeight by chromeTransition.animateDp(
        transitionSpec = { tween(260, easing = FastOutSlowInEasing) },
        label = "navBarHeight",
    ) { visible ->
        if (visible && shouldShowNavigationBar && !showRail) NavigationBarHeight else 0.dp
    }

    val scrollHideFraction by animateFloatAsState(
        targetValue = if (isNavBarHidden) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.78f,
            stiffness = 300f,
        ),
        label = "navBarScrollCollapse",
    )

    var activeMainTabRoute by rememberSaveable { mutableStateOf(Screens.Home.route) }
    LaunchedEffect(currentRoute, navigationItems) {
        when {
            currentRoute != null && navigationItems.any { it.route == currentRoute } -> {
                activeMainTabRoute = currentRoute
            }
            currentRoute?.startsWith("search/") == true -> {
                activeMainTabRoute = Screens.Search.route
            }
        }
    }

    val onNavItemClick: (Screens, Boolean) -> Unit =
        remember(navController, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
            { screen: Screens, isSelected: Boolean ->
                if (playerBottomSheetState.isExpanded) {
                    playerBottomSheetState.collapseSoft()
                }

                if (isSelected && navController.currentDestination?.route == screen.route) {
                    navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                    coroutineScope.launch {
                        topAppBarScrollBehavior.state.resetHeightOffset()
                    }
                } else {
                    val popped = navController.popBackStack(screen.route, inclusive = false)
                    if (!popped) {
                        navController.navigate(screen.route) {
                            popUpTo(navController.graph.startDestinationId) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                }
            }
        }

    if (!showRail && (showPlayerChrome || miniPlayerVisibility > 0.001f || navigationBarHeight > 0.dp)) {
        Box(modifier = modifier) {
            val isPlayerExpandingOrExpanded by remember(playerBottomSheetState) {
                derivedStateOf { playerBottomSheetState.progress > 0.05f }
            }
            val isPlayerStarted by remember(playerBottomSheetState) {
                derivedStateOf { playerBottomSheetState.progress > 0.001f }
            }
            val navBarZIndex = if (isPlayerExpandingOrExpanded) 1f else 3f
            val playerZIndex = 2f
            val chromeSlideDistance = bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight + 84.dp
            val activeTabScreen = navigationItems.firstOrNull { it.route == activeMainTabRoute }
                ?: navigationItems.firstOrNull()
            val collapseFractionForPlayer = if (shouldShowNavigationBar) {
                scrollHideFraction.coerceIn(0f, 1f)
            } else {
                0f
            }
            val collapseDockDrop = MiniPlayerHeight +
                (if (useNewMiniPlayerDesign) MiniPlayerBottomSpacing else 0.dp)

            Box(
                modifier = Modifier
                    .zIndex(playerZIndex)
                    .graphicsLayer {
                        // Let BottomSheetState own the vertical slide from dismissed -> collapsed
                        // so two animations never fight each other behind the nav bar.
                        alpha = miniPlayerVisibility
                        compositingStrategy = CompositingStrategy.Auto
                    }
            ) {
                BottomSheetPlayer(
                    state = playerBottomSheetState,
                    navController = navController,
                    pureBlack = pureBlack,
                    navBarCollapseFraction = collapseFractionForPlayer,
                    pinnedCollapsedOffsetY = {
                        if (shouldShowNavigationBar) {
                            val p = playerBottomSheetState.progress.coerceIn(0f, 1f)
                            collapseDockDrop.toPx() * scrollHideFraction * (1f - p)
                        } else {
                            0f
                        }
                    },
                )
            }

            val navSlideDistance = bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight + 48.dp
            val hideFraction = if (NavigationBarHeight > 0.dp) {
                (1f - (navigationBarHeight.coerceAtMost(NavigationBarHeight) / NavigationBarHeight)).coerceIn(0f, 1f)
            } else 1f

            if (shouldShowNavigationBar || navigationBarHeight > 0.dp) {
                Box(
                    modifier = Modifier
                        .zIndex(if (isPlayerStarted) 1f else navBarZIndex)
                        .align(Alignment.BottomCenter)
                        .height(bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight)
                        .graphicsLayer {
                            val p = playerBottomSheetState.progress.coerceIn(0f, 1f)
                            translationY = navSlideDistance.toPx() * hideFraction
                            alpha = if (p >= 0.99f) 0f else (1f - hideFraction).coerceIn(0f, 1f)
                            compositingStrategy = CompositingStrategy.ModulateAlpha
                        },
                ) {
                    val isOnMainTab = currentRoute != null &&
                        (navigationItems.any { it.route == currentRoute } || currentRoute.startsWith("search/"))
                    FloatingNavigationToolbar(
                        items = navigationItems,
                        pureBlack = pureBlack,
                        isSelected = { screen ->
                            isOnMainTab && activeMainTabRoute == screen.route
                        },
                        onItemClick = onNavItemClick,
                        collapseProgress = scrollHideFraction,
                        activeTab = activeTabScreen,
                        collapsedSize = pushkar.chorus.music.constants.MiniPlayerHeight,
                        alignCollapsedToStart = shouldShowMiniPlayer,
                        onExpandClick = onExpandNavBar,
                        trailingCollapsedTab = Screens.Search.takeIf { shouldShowMiniPlayer },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = FloatingToolbarHorizontalPadding,
                                end = FloatingToolbarHorizontalPadding,
                                bottom = bottomInset + FloatingToolbarBottomPadding,
                            )
                            .height(pushkar.chorus.music.constants.MiniPlayerHeight)
                    )
                }
            }
        }
    } else {
        if (shouldShowMiniPlayer || miniPlayerVisibility > 0.001f) {
            Box(
                modifier = Modifier.graphicsLayer {
                    if (playerBottomSheetState.isCollapsed) {
                        alpha = miniPlayerVisibility
                    }
                    compositingStrategy = CompositingStrategy.Auto
                }
            ) {
                BottomSheetPlayer(
                    state = playerBottomSheetState,
                    navController = navController,
                    pureBlack = pureBlack,
                    collapsedStartPadding = railOffsetWidth,
                )
            }
        }
    }
}
