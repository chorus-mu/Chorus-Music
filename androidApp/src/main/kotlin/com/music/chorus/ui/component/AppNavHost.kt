package pushkar.chorus.music.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.screens.navigationBuilder

private val EmphasizedEasing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
private const val NAV_TRANSITION_DURATION_MS = 220
private val NavSlideSpec = tween<IntOffset>(durationMillis = NAV_TRANSITION_DURATION_MS, easing = EmphasizedEasing)
private val NavFadeSpec = tween<Float>(durationMillis = NAV_TRANSITION_DURATION_MS, easing = EmphasizedEasing)
private val PredictiveSlideSpec = tween<IntOffset>(durationMillis = NAV_TRANSITION_DURATION_MS, easing = LinearEasing)
private val PredictiveFadeSpec = tween<Float>(durationMillis = NAV_TRANSITION_DURATION_MS, easing = LinearEasing)

@Composable
fun AppNavHost(
    navController: NavHostController,
    navigationItems: List<Screens>,
    startDestination: String,
    topAppBarScrollBehavior: TopAppBarScrollBehavior,
    activity: ComponentActivity,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val routeIndexMap = remember(navigationItems) {
        buildMap(navigationItems.size) {
            navigationItems.forEachIndexed { index, screen ->
                put(screen.route, index)
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            val currentRouteIndex = routeIndexMap[targetState.destination.route] ?: -1
            val previousRouteIndex = routeIndexMap[initialState.destination.route] ?: -1

            if (currentRouteIndex == -1 || currentRouteIndex > previousRouteIndex) {
                slideInHorizontally(animationSpec = NavSlideSpec) { it / 8 } +
                    fadeIn(animationSpec = NavFadeSpec)
            } else {
                slideInHorizontally(animationSpec = NavSlideSpec) { -it / 8 } +
                    fadeIn(animationSpec = NavFadeSpec)
            }
        },
        exitTransition = {
            val currentRouteIndex = routeIndexMap[initialState.destination.route] ?: -1
            val targetRouteIndex = routeIndexMap[targetState.destination.route] ?: -1

            if (targetRouteIndex == -1 || targetRouteIndex > currentRouteIndex) {
                slideOutHorizontally(animationSpec = NavSlideSpec) { -it / 8 } +
                    fadeOut(animationSpec = NavFadeSpec)
            } else {
                slideOutHorizontally(animationSpec = NavSlideSpec) { it / 8 } +
                    fadeOut(animationSpec = NavFadeSpec)
            }
        },
        popEnterTransition = {
            val currentRouteIndex = routeIndexMap[targetState.destination.route] ?: -1
            val previousRouteIndex = routeIndexMap[initialState.destination.route] ?: -1

            if (previousRouteIndex != -1 && previousRouteIndex < currentRouteIndex) {
                slideInHorizontally(animationSpec = NavSlideSpec) { it / 8 } +
                    fadeIn(animationSpec = NavFadeSpec)
            } else {
                slideInHorizontally(animationSpec = NavSlideSpec) { -it / 8 } +
                    fadeIn(animationSpec = NavFadeSpec)
            }
        },
        popExitTransition = {
            val currentRouteIndex = routeIndexMap[initialState.destination.route] ?: -1
            val targetRouteIndex = routeIndexMap[targetState.destination.route] ?: -1

            if (currentRouteIndex != -1 && currentRouteIndex < targetRouteIndex) {
                slideOutHorizontally(animationSpec = NavSlideSpec) { -it / 8 } +
                    fadeOut(animationSpec = NavFadeSpec)
            } else {
                slideOutHorizontally(animationSpec = NavSlideSpec) { it / 8 } +
                    fadeOut(animationSpec = NavFadeSpec)
            }
        },
        predictivePopEnterTransition = { swipeEdge ->
            val offsetSign = if (swipeEdge == 1) 1 else -1
            slideInHorizontally(animationSpec = PredictiveSlideSpec) { offsetSign * (it / 8) } +
                fadeIn(animationSpec = PredictiveFadeSpec)
        },
        predictivePopExitTransition = { swipeEdge ->
            val offsetSign = if (swipeEdge == 1) -1 else 1
            slideOutHorizontally(animationSpec = PredictiveSlideSpec) { offsetSign * (it / 8) } +
                fadeOut(animationSpec = PredictiveFadeSpec)
        },
        modifier = modifier,
    ) {
        navigationBuilder(
            navController = navController,
            scrollBehavior = topAppBarScrollBehavior,
            activity = activity,
            snackbarHostState = snackbarHostState,
        )
    }
}
