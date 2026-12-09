package pushkar.chorus.music.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.animation.core.FastOutSlowInEasing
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

private fun isLockscreenSettingsRoute(route: String?) =
    route?.startsWith("settings/lockscreen") == true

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
    val tabFadeSpec = tween<Float>(durationMillis = 160, easing = FastOutSlowInEasing)
    val tabSlideSpec = tween<IntOffset>(durationMillis = 180, easing = FastOutSlowInEasing)
    val detailFadeSpec = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
    val detailSlideSpec = tween<IntOffset>(durationMillis = 220, easing = FastOutSlowInEasing)

    NavHost(
        navController = navController,
        startDestination = startDestination,
        enterTransition = {
            val isLockscreenSettingsTransition =
                isLockscreenSettingsRoute(targetState.destination.route) ||
                    isLockscreenSettingsRoute(initialState.destination.route)
            if (isLockscreenSettingsTransition) {
                fadeIn(animationSpec = detailFadeSpec)
            } else {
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
            }
        },
        exitTransition = {
            val isLockscreenSettingsTransition =
                isLockscreenSettingsRoute(targetState.destination.route) ||
                    isLockscreenSettingsRoute(initialState.destination.route)
            if (isLockscreenSettingsTransition) {
                fadeOut(animationSpec = detailFadeSpec)
            } else {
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
            }
        },
        popEnterTransition = {
            val isLockscreenSettingsTransition =
                isLockscreenSettingsRoute(targetState.destination.route) ||
                    isLockscreenSettingsRoute(initialState.destination.route)
            if (isLockscreenSettingsTransition) {
                fadeIn(animationSpec = detailFadeSpec)
            } else {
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
            }
        },
        popExitTransition = {
            val isLockscreenSettingsTransition =
                isLockscreenSettingsRoute(targetState.destination.route) ||
                    isLockscreenSettingsRoute(initialState.destination.route)
            if (isLockscreenSettingsTransition) {
                fadeOut(animationSpec = detailFadeSpec)
            } else {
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
