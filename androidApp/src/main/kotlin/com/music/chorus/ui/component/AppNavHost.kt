package pushkar.chorus.music.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.screens.navigationBuilder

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
    val emphasizedEasing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val tabFadeSpec = tween<Float>(durationMillis = 200, easing = emphasizedEasing)
    val tabSlideSpec = tween<IntOffset>(durationMillis = 240, easing = emphasizedEasing)
    val detailFadeSpec = tween<Float>(durationMillis = 240, easing = emphasizedEasing)
    val detailSlideSpec = tween<IntOffset>(durationMillis = 260, easing = emphasizedEasing)

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            val targetRouteIndex = navigationItems.indexOfFirst { it.route == targetState.destination.route }
            val initialRouteIndex = navigationItems.indexOfFirst { it.route == initialState.destination.route }

            if (targetRouteIndex != -1 && initialRouteIndex != -1) {
                val direction = if (targetRouteIndex >= initialRouteIndex) 1 else -1
                slideInHorizontally(animationSpec = tabSlideSpec) { direction * (it / 12) } +
                    fadeIn(animationSpec = tabFadeSpec)
            } else {
                val direction = if (targetRouteIndex == -1 || targetRouteIndex > initialRouteIndex) 1 else -1
                slideInHorizontally(animationSpec = detailSlideSpec) { direction * (it / 8) } +
                    fadeIn(animationSpec = detailFadeSpec)
            }
        },
        exitTransition = {
            val targetRouteIndex = navigationItems.indexOfFirst { it.route == targetState.destination.route }
            val initialRouteIndex = navigationItems.indexOfFirst { it.route == initialState.destination.route }

            if (targetRouteIndex != -1 && initialRouteIndex != -1) {
                val direction = if (targetRouteIndex >= initialRouteIndex) -1 else 1
                slideOutHorizontally(animationSpec = tabSlideSpec) { direction * (it / 12) } +
                    fadeOut(animationSpec = tabFadeSpec)
            } else {
                val direction = if (targetRouteIndex == -1 || targetRouteIndex > initialRouteIndex) -1 else 1
                slideOutHorizontally(animationSpec = detailSlideSpec) { direction * (it / 8) } +
                    fadeOut(animationSpec = detailFadeSpec)
            }
        },
        popEnterTransition = {
            val targetRouteIndex = navigationItems.indexOfFirst { it.route == targetState.destination.route }
            val initialRouteIndex = navigationItems.indexOfFirst { it.route == initialState.destination.route }

            if (targetRouteIndex != -1 && initialRouteIndex != -1) {
                val direction = if (targetRouteIndex >= initialRouteIndex) 1 else -1
                slideInHorizontally(animationSpec = tabSlideSpec) { direction * (it / 12) } +
                    fadeIn(animationSpec = tabFadeSpec)
            } else {
                slideInHorizontally(animationSpec = detailSlideSpec) { -it / 8 } +
                    fadeIn(animationSpec = detailFadeSpec)
            }
        },
        popExitTransition = {
            val targetRouteIndex = navigationItems.indexOfFirst { it.route == targetState.destination.route }
            val initialRouteIndex = navigationItems.indexOfFirst { it.route == initialState.destination.route }

            if (targetRouteIndex != -1 && initialRouteIndex != -1) {
                val direction = if (targetRouteIndex >= initialRouteIndex) -1 else 1
                slideOutHorizontally(animationSpec = tabSlideSpec) { direction * (it / 12) } +
                    fadeOut(animationSpec = tabFadeSpec)
            } else {
                slideOutHorizontally(animationSpec = detailSlideSpec) { it / 8 } +
                    fadeOut(animationSpec = detailFadeSpec)
            }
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
