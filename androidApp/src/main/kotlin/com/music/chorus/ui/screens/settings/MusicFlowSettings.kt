package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.MusicFlowAnimatedBackgroundKey
import pushkar.chorus.music.constants.MusicFlowAutoNextKey
import pushkar.chorus.music.constants.MusicFlowAutoplayKey
import pushkar.chorus.music.constants.MusicFlowCellularPrefetchKey
import pushkar.chorus.music.constants.MusicFlowEnabledKey
import pushkar.chorus.music.constants.MusicFlowHideRecentKey
import pushkar.chorus.music.constants.MusicFlowLyricsKey
import pushkar.chorus.music.musicflow.MusicFlowSession
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MusicFlowSettings(navController: NavController) {
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }

    @Composable
    fun toggle(
        key: Preferences.Key<Boolean>,
        default: Boolean,
        icon: Int,
        title: String,
        description: String,
    ): Material3SettingsItem {
        val (checked, onCheckedChange) = rememberPreference(key, defaultValue = default)
        return Material3SettingsItem(
            icon = painterResource(icon),
            title = { Text(title) },
            description = { Text(description) },
            trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
            onClick = { onCheckedChange(!checked) },
        )
    }

    val generalItems = listOf(
        toggle(
            MusicFlowEnabledKey,
            true,
            R.drawable.swipe,
            "Enable Music Flow",
            "Show the Music Flow tab beside Song and Video in the full player",
        ),
        toggle(
            MusicFlowAutoplayKey,
            true,
            R.drawable.play,
            "Autoplay on swipe",
            "Start playing each song automatically as soon as you swipe to it",
        ),
        toggle(
            MusicFlowAutoNextKey,
            true,
            R.drawable.skip_next,
            "Auto-advance",
            "Move to the next discovery track automatically when a song ends",
        ),
        toggle(
            MusicFlowHideRecentKey,
            true,
            R.drawable.history,
            "Hide recently played",
            "Avoid repeating tracks you have played recently",
        ),
    )

    val appearanceItems = listOf(
        toggle(
            MusicFlowAnimatedBackgroundKey,
            false,
            R.drawable.graphic_eq,
            "Animated background",
            "Use animated canvas artwork behind the active track when available",
        ),
        toggle(
            MusicFlowLyricsKey,
            true,
            R.drawable.lyrics,
            "Show lyrics button",
            "Display quick access to synced lyrics in the action rail",
        ),
        toggle(
            MusicFlowCellularPrefetchKey,
            true,
            R.drawable.music_note,
            "Prefetch on mobile data",
            "Keep upcoming discovery tracks ready while on cellular networks",
        ),
        Material3SettingsItem(
            icon = painterResource(R.drawable.refresh),
            title = { Text("Reset feed session") },
            description = { Text("Clear seen tracks and generate a fresh discovery queue") },
            onClick = { MusicFlowSession.reset() },
        ),
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(AppBarHeight + 16.dp))

            Material3SettingsGroup(
                title = "Music Flow",
                items = generalItems,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                title = "Appearance",
                items = appearanceItems,
            )

            Spacer(modifier = Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
        }

        TopBarHazeOverlay(hazeState = hazeState)
        TopAppBar(
            title = { AppTopBarTitle("Music Flow") },
            navigationIcon = {
                IconButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                ) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
    }
}
