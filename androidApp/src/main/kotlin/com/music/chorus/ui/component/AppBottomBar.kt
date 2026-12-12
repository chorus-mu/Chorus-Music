@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.component

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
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

    val scrollHideOffset = 0f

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
        remember(navController, currentRoute, coroutineScope, topAppBarScrollBehavior, playerBottomSheetState) {
            { screen: Screens, _ ->
                if (playerBottomSheetState.isExpanded) {
                    playerBottomSheetState.collapseSoft()
                }

                if (currentRoute == screen.route) {
                    navController.currentBackStackEntry?.savedStateHandle?.set("scrollToTop", true)
                    coroutineScope.launch {
                        topAppBarScrollBehavior.state.resetHeightOffset()
                    }
                } else {
                    navController.navigate(screen.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            inclusive = false
                            saveState = false
                        }
                        launchSingleTop = true
                        restoreState = false
                    }
                }
            }
        }

    if (!showRail && (showPlayerChrome || miniPlayerVisibility > 0.001f || navigationBarHeight > 0.dp)) {
        Box(modifier = modifier) {
            val isPlayerExpandingOrExpanded = playerBottomSheetState.progress > 0.05f
            val navBarZIndex = if (isPlayerExpandingOrExpanded) 1f else 3f
            val playerZIndex = 2f
            val chromeSlideDistance = bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight + 84.dp

            Box(
                modifier = Modifier
                    .zIndex(playerZIndex)
                    .graphicsLayer {
                        val hide = 1f - miniPlayerVisibility
                        translationY = chromeSlideDistance.toPx() * hide
                        alpha = miniPlayerVisibility
                    }
            ) {
                BottomSheetPlayer(
                    state = playerBottomSheetState,
                    navController = navController,
                    pureBlack = pureBlack
                )
            }

            val navSlideDistance = bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight + 48.dp
            val hideFraction = if (NavigationBarHeight > 0.dp) {
                (1f - (navigationBarHeight.coerceAtMost(NavigationBarHeight) / NavigationBarHeight)).coerceIn(0f, 1f)
            } else 1f

            if (playerBottomSheetState.progress < 1f && (shouldShowNavigationBar || navigationBarHeight > 0.dp)) {
                Box(
                    modifier = Modifier
                        .zIndex(navBarZIndex)
                        .align(Alignment.BottomCenter)
                        .height(bottomInset + FloatingToolbarBottomPadding + NavigationBarHeight)
                        .graphicsLayer {
                            val p = playerBottomSheetState.progress.coerceIn(0f, 1f)
                            translationY = navSlideDistance.toPx() * (p + hideFraction)
                            val playerAlpha = (1f - p * 3f).coerceIn(0f, 1f)
                            val navAlpha = (1f - hideFraction).coerceIn(0f, 1f)
                            alpha = playerAlpha * navAlpha
                        },
                ) {
                    FloatingNavigationToolbar(
                        items = navigationItems,
                        pureBlack = pureBlack,
                        isSelected = { screen ->
                            activeMainTabRoute == screen.route
                        },
                        onItemClick = onNavItemClick,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(
                                start = FloatingToolbarHorizontalPadding,
                                end = FloatingToolbarHorizontalPadding,
                                bottom = bottomInset + FloatingToolbarBottomPadding,
                            )
                            .height(NavigationBarHeight)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .height(bottomInsetDp)
                    .graphicsLayer {
                        val progress = playerBottomSheetState.progress.coerceIn(0f, 1f)
                        alpha = (navigationBarHeight / NavigationBarHeight).coerceIn(0f, 1f) *
                            (1f - progress * 3f).coerceIn(0f, 1f)
                    }
                    .background(baseBg)
            )
        }
    } else {
        if (shouldShowMiniPlayer || miniPlayerVisibility > 0.001f) {
            Box(
                modifier = Modifier.graphicsLayer {
                    if (playerBottomSheetState.isCollapsed) {
                        alpha = miniPlayerVisibility
                    }
                }
            ) {
                BottomSheetPlayer(
                    state = playerBottomSheetState,
                    navController = navController,
                    pureBlack = pureBlack
                )
            }
        }

        if (shouldShowNavigationBar || navigationBarHeight > 0.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(bottomInsetDp)
                    .graphicsLayer {
                        val progress = playerBottomSheetState.progress
                        alpha = if (progress > 0f) 0f else (navigationBarHeight / NavigationBarHeight).coerceIn(0f, 1f)
                    }
                    .background(baseBg)
            )
        }
    }
}
