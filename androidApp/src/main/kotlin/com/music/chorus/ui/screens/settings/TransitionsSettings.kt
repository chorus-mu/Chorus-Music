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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixLengthKey
import pushkar.chorus.music.constants.DjMixStuntsKey
import pushkar.chorus.music.constants.DjMixStyleKey
import pushkar.chorus.music.ml.BeatTrackerEngine
import pushkar.chorus.music.ml.OnDemandModelManager
import pushkar.chorus.music.playback.CrossmixLength
import pushkar.chorus.music.playback.CrossmixStyle
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransitionsSettings(navController: NavController) {
    val (djMixEnabled, onDjMixEnabledChange) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    val (styleName, onStyleChange) = rememberPreference(DjMixStyleKey, defaultValue = CrossmixStyle.AUTO.name)
    val (lengthName, onLengthChange) = rememberPreference(DjMixLengthKey, defaultValue = CrossmixLength.MEDIUM.name)
    val (stunts, onStuntsChange) = rememberPreference(DjMixStuntsKey, defaultValue = true)
    val context = LocalContext.current
    val activeModelsSummary = remember(context.filesDir) {
        val active = buildList {
            if (BeatTrackerEngine.isAnyModelDownloaded(context.filesDir)) add("Beat This!")
            if (OnDemandModelManager.isModelDownloaded(context.filesDir, OnDemandModelManager.SILERO_VAD)) add("Silero VAD")
            if (OnDemandModelManager.isModelDownloaded(context.filesDir, OnDemandModelManager.VOCALS_UMXHQ)) add("UMX-HQ")
        }
        if (active.isEmpty()) {
            "Using built-in DSP (optional ONNX models available in Appearance settings)"
        } else {
            "Enhanced by on-device ${active.joinToString(" & ")}"
        }
    }
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(AppBarHeight + 16.dp))

            Material3SettingsGroup(
                title = "Mix",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.equalizer),
                        title = { Text("Enable Mix") },
                        description = { Text("Smooth styled crossmix transitions between tracks in your queue") },
                        trailingContent = {
                            Switch(checked = djMixEnabled, onCheckedChange = onDjMixEnabledChange)
                        },
                        onClick = { onDjMixEnabledChange(!djMixEnabled) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.sparks),
                        title = { Text("Expressive transitions") },
                        description = { Text("Allow dramatic styles like Tape Stop and Energy Lift in Auto mode") },
                        trailingContent = {
                            Switch(checked = stunts, onCheckedChange = onStuntsChange)
                        },
                        onClick = { onStuntsChange(!stunts) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tune),
                        title = { Text("Analysis engine") },
                        description = { Text(activeModelsSummary) },
                        onClick = {},
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                title = "Transition Length",
                items = CrossmixLength.entries.map { len ->
                    val selected = len.name == lengthName
                    Material3SettingsItem(
                        title = { Text(len.label) },
                        description = { Text("Default ${len.defaultSeconds.toInt()}s blend window") },
                        trailingContent = {
                            RadioButton(selected = selected, onClick = { onLengthChange(len.name) })
                        },
                        onClick = { onLengthChange(len.name) },
                    )
                },
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                title = "Transition Style",
                items = CrossmixStyle.entries.map { style ->
                    val selected = style.name == styleName
                    Material3SettingsItem(
                        title = { Text(style.title) },
                        description = { Text(style.subtitle) },
                        trailingContent = {
                            RadioButton(selected = selected, onClick = { onStyleChange(style.name) })
                        },
                        onClick = { onStyleChange(style.name) },
                    )
                },
            )

            Spacer(modifier = Modifier.height(24.dp))
        }

        TopBarHazeOverlay(hazeState = hazeState)
        TopAppBar(
            title = { AppTopBarTitle("Transitions & Mix") },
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
