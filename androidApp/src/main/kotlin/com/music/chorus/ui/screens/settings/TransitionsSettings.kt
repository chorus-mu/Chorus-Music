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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import pushkar.chorus.music.constants.BeatTrackerModelEnabledKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.DjMixLengthKey
import pushkar.chorus.music.constants.DjMixStuntsKey
import pushkar.chorus.music.constants.DjMixStyleKey
import pushkar.chorus.music.constants.LyricsConvertedSyllableKey
import pushkar.chorus.music.constants.LyricsConvertedSyncedKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.constants.VocalSeparationModelEnabledKey
import pushkar.chorus.music.ml.MlSuiteManager
import pushkar.chorus.music.playback.CrossmixLength
import pushkar.chorus.music.playback.CrossmixStyle
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransitionsSettings(navController: NavController) {
    val (djMixEnabled, onDjMixEnabledChange) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    val (styleName, onStyleChange) = rememberPreference(DjMixStyleKey, defaultValue = CrossmixStyle.AUTO.name)
    val (lengthName, onLengthChange) = rememberPreference(DjMixLengthKey, defaultValue = CrossmixLength.MEDIUM.name)
    val (stunts, onStuntsChange) = rememberPreference(DjMixStuntsKey, defaultValue = true)
    val (convertedSyllable, _) = rememberPreference(LyricsConvertedSyllableKey, defaultValue = false)
    val (convertedSynced, _) = rememberPreference(LyricsConvertedSyncedKey, defaultValue = false)
    val (neuralEnabled, onNeuralEnabledChange) = rememberPreference(NeuralForcedAlignmentKey, defaultValue = true)
    val (umxEnabled, onUmxEnabledChange) = rememberPreference(VocalSeparationModelEnabledKey, defaultValue = true)
    val (beatEnabled, onBeatEnabledChange) = rememberPreference(BeatTrackerModelEnabledKey, defaultValue = true)
    val context = LocalContext.current
    val mlDownloadState by MlSuiteManager.downloadState.collectAsState()
    var mlReadyCount by remember { mutableIntStateOf(MlSuiteManager.readyCount(context.filesDir)) }
    val allMlReady = mlReadyCount == MlSuiteManager.CORE_MODELS.size
    val anyMlDownloading = mlDownloadState.isDownloading
    val allMlEnabled = MlSuiteManager.isCoreSuiteEnabled(neuralEnabled, umxEnabled, beatEnabled)
    val mlRequired = MlSuiteManager.isCoreSuiteRequired(convertedSyllable, convertedSynced, djMixEnabled)
    val mlRequiredReason = MlSuiteManager.requiredReasonLabel(convertedSyllable, convertedSynced, djMixEnabled)

    fun setAllMlEnabled(enabled: Boolean) {
        onNeuralEnabledChange(enabled)
        onUmxEnabledChange(enabled)
        onBeatEnabledChange(enabled)
    }

    fun enableAllMlAndDownload() {
        setAllMlEnabled(true)
        MlSuiteManager.startDownloadIfMissing(context.filesDir) {
            mlReadyCount = MlSuiteManager.readyCount(context.filesDir)
        }
    }

    LaunchedEffect(mlDownloadState.isDownloading) {
        if (!mlDownloadState.isDownloading) {
            mlReadyCount = MlSuiteManager.readyCount(context.filesDir)
        }
    }

    LaunchedEffect(djMixEnabled, convertedSyllable, convertedSynced, neuralEnabled, umxEnabled, beatEnabled) {
        if (mlRequired && !allMlEnabled) {
            setAllMlEnabled(true)
        }
    }
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }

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
                title = "AutoMix",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.equalizer),
                        title = { Text("Enable AutoMix") },
                        description = { Text("Dual-deck styled crossmix transitions between tracks in your queue") },
                        trailingContent = {
                            Switch(
                                checked = djMixEnabled,
                                onCheckedChange = { enable ->
                                    onDjMixEnabledChange(enable)
                                    if (enable) enableAllMlAndDownload()
                                },
                            )
                        },
                        onClick = {
                            val next = !djMixEnabled
                            onDjMixEnabledChange(next)
                            if (next) enableAllMlAndDownload()
                        },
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
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                title = "AutoMix ML Models (3 Core · ${MlSuiteManager.APPROX_TOTAL_MB})",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tune),
                        title = { Text("AutoMix 3 core models") },
                        description = {
                            Text(
                                when {
                                    anyMlDownloading -> {
                                        val label = mlDownloadState.activeModelLabel?.let { " ($it)" }.orEmpty()
                                        "Downloading core models$label… ${(mlDownloadState.combinedProgress * 100).roundToInt()}%"
                                    }
                                    mlRequired && allMlReady -> "$mlRequiredReason · 3/3 active (${MlSuiteManager.APPROX_TOTAL_MB}): Beat This!, UMX-HQ & Silero VAD"
                                    mlRequired -> "$mlRequiredReason · Tap to download 3 core models ($mlReadyCount/3 ready · ${MlSuiteManager.APPROX_TOTAL_MB})"
                                    allMlReady && allMlEnabled -> "3/3 active (${MlSuiteManager.APPROX_TOTAL_MB}): Beat This!, UMX-HQ & Silero VAD (shared with Cantus)"
                                    allMlReady -> "3/3 downloaded (${MlSuiteManager.APPROX_TOTAL_MB}) · Off"
                                    else -> "Download Beat This!, UMX-HQ & Silero VAD (${MlSuiteManager.APPROX_TOTAL_MB}) · Turn off to delete"
                                },
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = (allMlEnabled || mlRequired) && allMlReady,
                                enabled = !anyMlDownloading && (!mlRequired || !allMlReady),
                                onCheckedChange = { enable ->
                                    if (mlRequired && !enable) return@Switch
                                    if (enable) {
                                        enableAllMlAndDownload()
                                    } else {
                                        setAllMlEnabled(false)
                                        MlSuiteManager.deleteAllCoreModels(context.filesDir)
                                        mlReadyCount = MlSuiteManager.readyCount(context.filesDir)
                                    }
                                },
                            )
                        },
                        onClick = {
                            if (anyMlDownloading) return@Material3SettingsItem
                            if (!allMlReady) {
                                enableAllMlAndDownload()
                            } else if (!mlRequired) {
                                if (allMlEnabled) {
                                    setAllMlEnabled(false)
                                    MlSuiteManager.deleteAllCoreModels(context.filesDir)
                                    mlReadyCount = MlSuiteManager.readyCount(context.filesDir)
                                } else {
                                    setAllMlEnabled(true)
                                }
                            }
                        },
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
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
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
