package pushkar.chorus.music.ui.component

import androidx.activity.ComponentActivity
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import pushkar.chorus.music.ui.screens.Screens
import pushkar.chorus.music.ui.screens.navigationBuilder
import pushkar.chorus.music.ui.theme.ChorusMotion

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
            val isTabSwitch = currentRouteIndex != -1 && previousRouteIndex != -1

            when {
                isTabSwitch -> fadeIn(animationSpec = ChorusMotion.TabFadeSpec)
                currentRouteIndex == -1 || currentRouteIndex > previousRouteIndex ->
                    slideInHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { it / 4 } +
                        fadeIn(animationSpec = ChorusMotion.PageFadeSpec)
                else ->
                    slideInHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { -it / 4 } +
                        fadeIn(animationSpec = ChorusMotion.PageFadeSpec)
            }
        },
        exitTransition = {
            val currentRouteIndex = routeIndexMap[initialState.destination.route] ?: -1
            val targetRouteIndex = routeIndexMap[targetState.destination.route] ?: -1
            val isTabSwitch = currentRouteIndex != -1 && targetRouteIndex != -1

            when {
                isTabSwitch -> fadeOut(animationSpec = ChorusMotion.TabFadeSpec)
                targetRouteIndex == -1 || targetRouteIndex > currentRouteIndex ->
                    slideOutHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { -it / 4 } +
                        fadeOut(animationSpec = ChorusMotion.PageFadeSpec)
                else ->
                    slideOutHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { it / 4 } +
                        fadeOut(animationSpec = ChorusMotion.PageFadeSpec)
            }
        },
        popEnterTransition = {
            val currentRouteIndex = routeIndexMap[targetState.destination.route] ?: -1
            val previousRouteIndex = routeIndexMap[initialState.destination.route] ?: -1
            val isTabSwitch = currentRouteIndex != -1 && previousRouteIndex != -1

            when {
                isTabSwitch -> fadeIn(animationSpec = ChorusMotion.TabFadeSpec)
                previousRouteIndex != -1 && previousRouteIndex < currentRouteIndex ->
                    slideInHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { it / 4 } +
                        fadeIn(animationSpec = ChorusMotion.PageFadeSpec)
                else ->
                    slideInHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { -it / 4 } +
                        fadeIn(animationSpec = ChorusMotion.PageFadeSpec)
            }
        },
        popExitTransition = {
            val currentRouteIndex = routeIndexMap[initialState.destination.route] ?: -1
            val targetRouteIndex = routeIndexMap[targetState.destination.route] ?: -1
            val isTabSwitch = currentRouteIndex != -1 && targetRouteIndex != -1

            when {
                isTabSwitch -> fadeOut(animationSpec = ChorusMotion.TabFadeSpec)
                currentRouteIndex != -1 && currentRouteIndex < targetRouteIndex ->
                    slideOutHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { -it / 4 } +
                        fadeOut(animationSpec = ChorusMotion.PageFadeSpec)
                else ->
                    slideOutHorizontally(animationSpec = ChorusMotion.PageSlideSpec) { it / 4 } +
                        fadeOut(animationSpec = ChorusMotion.PageFadeSpec)
            }
        },
        predictivePopEnterTransition = { swipeEdge ->
            val offsetSign = if (swipeEdge == 1) 1 else -1
            slideInHorizontally(animationSpec = ChorusMotion.PredictiveSlideSpec) { offsetSign * (it / 4) } +
                fadeIn(animationSpec = ChorusMotion.PredictiveFadeSpec)
        },
        predictivePopExitTransition = { swipeEdge ->
            val offsetSign = if (swipeEdge == 1) -1 else 1
            slideOutHorizontally(animationSpec = ChorusMotion.PredictiveSlideSpec) { offsetSign * (it / 4) } +
                fadeOut(animationSpec = ChorusMotion.PredictiveFadeSpec)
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
