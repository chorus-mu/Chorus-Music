package pushkar.chorus.music.ui.screens.settings

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.ArtworkMorphEnabledKey
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.DjMixEnabledKey
import pushkar.chorus.music.constants.FullScreenLyricsKey
import pushkar.chorus.music.constants.LyricsConvertedSyllableKey
import pushkar.chorus.music.constants.LyricsConvertedSyncedKey
import pushkar.chorus.music.constants.LyricsStandardBlurKey
import pushkar.chorus.music.constants.BeatTrackerModelEnabledKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.constants.MmsForcedAlignmentEnabledKey
import pushkar.chorus.music.constants.VocalSeparationModelEnabledKey
import pushkar.chorus.music.ml.BeatTrackerEngine
import pushkar.chorus.music.ml.MlSuiteManager
import pushkar.chorus.music.ml.StemSeparatorEngine
import pushkar.chorus.music.ml.VocalSeparationEngine
import pushkar.chorus.music.lyrics.synced.MmsForcedAligner
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.PlayerArtworkStyleKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.ShowCodecOnPlayerKey
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.constants.SwipeSensitivityKey
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.EnumDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.ChorusSlider
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerAppearanceSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    highlightKey: String? = null,
) {
    val scrollState = rememberScrollState()

    val (playerStyle, onPlayerStyleChange) = rememberEnumPreference(
        PlayerStyleKey,
        defaultValue = PlayerStyle.DEFAULT,
    )
    val (defaultPlayerTheme, onDefaultPlayerThemeChange) = rememberEnumPreference(
        DefaultPlayerThemeKey,
        defaultValue = DefaultPlayerTheme.MESH,
    )
    val (defaultMeshIntensity, onDefaultMeshIntensityChange) = rememberPreference(
        DefaultMeshIntensityKey,
        defaultValue = 1.0f,
    )
    val (defaultLyricsQueueBlur, onDefaultLyricsQueueBlurChange) = rememberPreference(
        DefaultLyricsQueueBlurKey,
        defaultValue = false,
    )
    val (defaultBackdropCrossfadeMs, onDefaultBackdropCrossfadeMsChange) = rememberPreference(
        DefaultBackdropCrossfadeMsKey,
        defaultValue = 900,
    )

    val (playerBackground, onPlayerBackgroundChange) = rememberEnumPreference(
        PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GRADIENT,
    )
    val (artworkStyle, onArtworkStyleChange) = rememberEnumPreference(
        PlayerArtworkStyleKey,
        defaultValue = PlayerArtworkStyle.CARD,
    )
    val (artworkMorphEnabled, onArtworkMorphEnabledChange) = rememberPreference(
        ArtworkMorphEnabledKey,
        defaultValue = false,
    )
    val (vinylTonearm, onVinylTonearmChange) = rememberPreference(
        VinylTonearmKey,
        defaultValue = true,
    )

    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(
        SliderStyleKey,
        defaultValue = SliderStyle.DEFAULT,
    )
    val (squigglySlider, onSquigglySliderChange) = rememberPreference(
        SquigglySliderKey,
        defaultValue = false,
    )
    val (swipeSensitivity, onSwipeSensitivityChange) = rememberPreference(
        SwipeSensitivityKey,
        defaultValue = 0.73f,
    )
    val (canvasThumbnailAnimation, onCanvasThumbnailAnimationChange) = rememberPreference(
        MotionArtEnabledKey,
        defaultValue = false,
    )
    val (canvasSource, onMotionArtSourceChange) = rememberEnumPreference(
        MotionArtSourceKey,
        defaultValue = MotionArtSource.AUTO,
    )
    val (showCodecOnPlayer, onShowCodecOnPlayerChange) = rememberPreference(
        ShowCodecOnPlayerKey,
        defaultValue = false,
    )
    val (lyricsStandardBlur, onLyricsStandardBlurChange) = rememberPreference(
        LyricsStandardBlurKey,
        defaultValue = true,
    )
    val (convertedSyllable, onConvertedSyllableChange) = rememberPreference(
        LyricsConvertedSyllableKey,
        defaultValue = false,
    )
    val (convertedSynced, onConvertedSyncedChange) = rememberPreference(
        LyricsConvertedSyncedKey,
        defaultValue = false,
    )
    val (neuralForcedAlignment, onNeuralForcedAlignmentChange) = rememberPreference(
        NeuralForcedAlignmentKey,
        defaultValue = true,
    )
    val (mmsForcedAlignment, onMmsForcedAlignmentChange) = rememberPreference(
        MmsForcedAlignmentEnabledKey,
        defaultValue = false,
    )
    val (vocalSeparationEnabled, onVocalSeparationEnabledChange) = rememberPreference(
        VocalSeparationModelEnabledKey,
        defaultValue = true,
    )
    val (beatTrackerEnabled, onBeatTrackerEnabledChange) = rememberPreference(
        BeatTrackerModelEnabledKey,
        defaultValue = true,
    )
    val context = LocalContext.current
    val mmsDownloadState by MmsForcedAligner.downloadState.collectAsState()
    var mmsDownloaded by remember { mutableStateOf(MmsForcedAligner.isModelDownloaded(context.filesDir)) }
    var scnetDownloaded by remember { mutableStateOf(StemSeparatorEngine.isModelDownloaded(context.filesDir)) }
    var scnetDownloading by remember { mutableStateOf(false) }
    var scnetProgress by remember { mutableFloatStateOf(0f) }
    val scnetScope = rememberCoroutineScope()
    LaunchedEffect(mmsDownloadState.isDownloading) {
        if (!mmsDownloadState.isDownloading) {
            mmsDownloaded = MmsForcedAligner.isModelDownloaded(context.filesDir)
        }
    }
    val isNothing = MaterialTheme.isNothingTheme
    val availableArtworkStyles = remember(isNothing) {
        if (isNothing) {
            listOf(PlayerArtworkStyle.CARD, PlayerArtworkStyle.FULL_BLEED)
        } else {
            PlayerArtworkStyle.entries
        }
    }
    val displayArtworkStyle = if (isNothing && artworkStyle !in availableArtworkStyles) {
        PlayerArtworkStyle.CARD
    } else {
        artworkStyle
    }
    val (djMixEnabled, _) = rememberPreference(DjMixEnabledKey, defaultValue = false)
    val mlDownloadState by MlSuiteManager.downloadState.collectAsState()
    var mlReadyCount by remember { mutableIntStateOf(MlSuiteManager.readyCount(context.filesDir)) }
    val allMlReady = mlReadyCount == MlSuiteManager.CORE_MODELS.size
    val anyMlDownloading = mlDownloadState.isDownloading
    val allMlEnabled = MlSuiteManager.isCoreSuiteEnabled(
        neuralForcedAlignment = neuralForcedAlignment,
        vocalSeparationEnabled = vocalSeparationEnabled,
        beatTrackerEnabled = beatTrackerEnabled,
    )
    val mlRequired = MlSuiteManager.isCoreSuiteRequired(
        convertedSyllable = convertedSyllable,
        convertedSynced = convertedSynced,
        djMixEnabled = djMixEnabled,
    )
    val mlRequiredReason = MlSuiteManager.requiredReasonLabel(
        convertedSyllable = convertedSyllable,
        convertedSynced = convertedSynced,
        djMixEnabled = djMixEnabled,
    )

    fun setAllMlEnabled(enabled: Boolean) {
        onNeuralForcedAlignmentChange(enabled)
        onVocalSeparationEnabledChange(enabled)
        onBeatTrackerEnabledChange(enabled)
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

    LaunchedEffect(
        convertedSyllable,
        convertedSynced,
        djMixEnabled,
        neuralForcedAlignment,
        vocalSeparationEnabled,
        beatTrackerEnabled,
    ) {
        if (mlRequired && !allMlEnabled) {
            setAllMlEnabled(true)
        }
    }
    val (fullScreenLyrics, onFullScreenLyricsChange) = rememberPreference(
        FullScreenLyricsKey,
        defaultValue = true,
    )

    val availableBackgroundStyles = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                PlayerBackgroundStyle.DEFAULT,
                PlayerBackgroundStyle.GRADIENT,
                PlayerBackgroundStyle.BLUR,
                PlayerBackgroundStyle.GLOW_ANIMATED,
                PlayerBackgroundStyle.LIVE_MESH,
                PlayerBackgroundStyle.STATIC,
                PlayerBackgroundStyle.CUSTOM_GRADIENT,
            )
        } else {
            listOf(
                PlayerBackgroundStyle.DEFAULT,
                PlayerBackgroundStyle.GRADIENT,
                PlayerBackgroundStyle.GLOW_ANIMATED,
                PlayerBackgroundStyle.STATIC,
                PlayerBackgroundStyle.CUSTOM_GRADIENT,
            )
        }
    }

    var showPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultPlayerThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showArtworkStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    var showMotionArtSourceDialog by rememberSaveable { mutableStateOf(false) }
    var showSensitivityDialog by rememberSaveable { mutableStateOf(false) }
    var showMeshIntensityDialog by rememberSaveable { mutableStateOf(false) }
    var showCrossfadeDialog by rememberSaveable { mutableStateOf(false) }

    if (showPlayerStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerStyleDialog = false },
            onSelect = {
                onPlayerStyleChange(it)
                showPlayerStyleDialog = false
            },
            title = stringResource(R.string.player_style),
            current = playerStyle,
            values = PlayerStyle.entries,
            valueText = {
                when (it) {
                    PlayerStyle.DEFAULT -> stringResource(R.string.player_style_default)
                    PlayerStyle.CLASSIC -> stringResource(R.string.player_style_classic)
                }
            },
        )
    }

    if (showDefaultPlayerThemeDialog) {
        EnumDialog(
            onDismiss = { showDefaultPlayerThemeDialog = false },
            onSelect = {
                onDefaultPlayerThemeChange(it)
                showDefaultPlayerThemeDialog = false
            },
            title = stringResource(R.string.default_player_theme),
            current = defaultPlayerTheme,
            values = DefaultPlayerTheme.entries,
            valueText = {
                when (it) {
                    DefaultPlayerTheme.MESH -> stringResource(R.string.default_player_theme_mesh)
                    DefaultPlayerTheme.LIVING_MESH -> stringResource(R.string.default_player_theme_living_mesh)
                    DefaultPlayerTheme.LEGACY -> stringResource(R.string.default_player_theme_legacy)
                    DefaultPlayerTheme.SIMPLE -> stringResource(R.string.default_player_theme_simple)
                }
            },
        )
    }

    if (showPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showPlayerBackgroundDialog = false },
            onSelect = {
                onPlayerBackgroundChange(it)
                showPlayerBackgroundDialog = false
            },
            title = stringResource(R.string.player_background_style),
            current = playerBackground,
            values = availableBackgroundStyles,
            valueText = {
                when (it) {
                    PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                    PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                    PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                    PlayerBackgroundStyle.GLOW_ANIMATED -> stringResource(R.string.glow_animated)
                    PlayerBackgroundStyle.LIVE_MESH -> stringResource(R.string.live_mesh)
                    PlayerBackgroundStyle.STATIC -> "Static Color"
                    PlayerBackgroundStyle.CUSTOM_GRADIENT -> "Custom Gradient"
                }
            },
        )
    }

    if (showArtworkStyleDialog) {
        EnumDialog(
            onDismiss = { showArtworkStyleDialog = false },
            onSelect = {
                onArtworkStyleChange(it)
                showArtworkStyleDialog = false
            },
            title = stringResource(R.string.player_artwork_style),
            current = displayArtworkStyle,
            values = availableArtworkStyles,
            valueText = {
                when (it) {
                    PlayerArtworkStyle.CARD -> stringResource(R.string.player_artwork_style_card)
                    PlayerArtworkStyle.FULL_BLEED -> "Immersive"
                    PlayerArtworkStyle.VINYL -> stringResource(R.string.player_artwork_style_vinyl)
                    PlayerArtworkStyle.CLOVER -> stringResource(R.string.player_artwork_style_clover)
                }
            },
        )
    }

    if (showMotionArtSourceDialog) {
        EnumDialog(
            onDismiss = { showMotionArtSourceDialog = false },
            onSelect = {
                onMotionArtSourceChange(it)
                showMotionArtSourceDialog = false
            },
            title = stringResource(R.string.canvas_source),
            current = canvasSource,
            values = listOf(MotionArtSource.AUTO, MotionArtSource.APPLE_MUSIC, MotionArtSource.SPOTIFY),
            valueText = {
                when (it) {
                    MotionArtSource.AUTO -> stringResource(R.string.canvas_source_auto)
                    MotionArtSource.APPLE_MUSIC -> stringResource(R.string.canvas_source_apple)
                    MotionArtSource.SPOTIFY -> stringResource(R.string.canvas_source_spotify)
                    else -> stringResource(R.string.canvas_source_auto)
                }
            },
        )
    }

    if (showSensitivityDialog) {
        var tempSensitivity by remember { mutableFloatStateOf(swipeSensitivity) }
        DefaultDialog(
            onDismiss = { showSensitivityDialog = false },
            buttons = {
                TextButton(onClick = {
                    tempSensitivity = 0.73f
                    onSwipeSensitivityChange(0.73f)
                    showSensitivityDialog = false
                }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = { showSensitivityDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(onClick = {
                    onSwipeSensitivityChange(tempSensitivity)
                    showSensitivityDialog = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = stringResource(R.string.sensitivity_percentage, (tempSensitivity * 100).roundToInt()),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                ChorusSlider(
                    value = tempSensitivity,
                    onValueChange = { tempSensitivity = it },
                    valueRange = 0f..1f,
                )
            }
        }
    }

    if (showMeshIntensityDialog) {
        var tempIntensity by remember { mutableFloatStateOf(defaultMeshIntensity) }
        DefaultDialog(
            onDismiss = { showMeshIntensityDialog = false },
            buttons = {
                TextButton(onClick = {
                    tempIntensity = 1.0f
                    onDefaultMeshIntensityChange(1.0f)
                    showMeshIntensityDialog = false
                }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = { showMeshIntensityDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(onClick = {
                    onDefaultMeshIntensityChange(tempIntensity)
                    showMeshIntensityDialog = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "${(tempIntensity * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                ChorusSlider(
                    value = tempIntensity,
                    onValueChange = { tempIntensity = it },
                    valueRange = 0.6f..1.6f,
                )
            }
        }
    }

    if (showCrossfadeDialog) {
        var tempMs by remember { mutableIntStateOf(defaultBackdropCrossfadeMs) }
        DefaultDialog(
            onDismiss = { showCrossfadeDialog = false },
            buttons = {
                TextButton(onClick = {
                    tempMs = 900
                    onDefaultBackdropCrossfadeMsChange(900)
                    showCrossfadeDialog = false
                }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = { showCrossfadeDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(onClick = {
                    onDefaultBackdropCrossfadeMsChange(tempMs)
                    showCrossfadeDialog = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "$tempMs ms",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                ChorusSlider(
                    value = tempMs.toFloat(),
                    onValueChange = { tempMs = (it / 50f).roundToInt() * 50 },
                    valueRange = 300f..1500f,
                )
            }
        }
    }

    val hazeState = remember { HazeState() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(pushkar.chorus.music.ui.theme.pageContainerColor()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal,
                    ),
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top),
                ),
            )
            Spacer(modifier = Modifier.height(8.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.player_style),
                items = listOf(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == "Player style" || highlightKey == stringResource(R.string.player_style)),
                        icon = painterResource(R.drawable.play),
                        title = { Text(stringResource(R.string.player_style)) },
                        description = {
                            Text(
                                when (playerStyle) {
                                    PlayerStyle.DEFAULT -> stringResource(R.string.player_style_default_desc)
                                    PlayerStyle.CLASSIC -> stringResource(R.string.player_style_classic_desc)
                                },
                            )
                        },
                        trailingContent = {
                            Text(
                                text = when (playerStyle) {
                                    PlayerStyle.DEFAULT -> stringResource(R.string.player_style_default)
                                    PlayerStyle.CLASSIC -> stringResource(R.string.player_style_classic)
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        },
                        onClick = { showPlayerStyleDialog = true },
                    ),
                ),
            )

            if (playerStyle == PlayerStyle.DEFAULT && !isNothing) {
                Spacer(modifier = Modifier.height(24.dp))

                Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.default_player_customization),
                items = listOfNotNull(
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.player_background_style)),
                            icon = painterResource(R.drawable.gradient),
                            title = { Text(stringResource(R.string.default_player_theme)) },
                            description = {
                                Text(
                                    when (defaultPlayerTheme) {
                                        DefaultPlayerTheme.MESH -> stringResource(R.string.default_player_theme_mesh)
                                        DefaultPlayerTheme.LIVING_MESH -> stringResource(R.string.default_player_theme_living_mesh)
                                        DefaultPlayerTheme.LEGACY -> stringResource(R.string.default_player_theme_legacy)
                                        DefaultPlayerTheme.SIMPLE -> stringResource(R.string.default_player_theme_simple)
                                    },
                                )
                            },
                            onClick = { showDefaultPlayerThemeDialog = true },
                        ),
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH || defaultPlayerTheme == DefaultPlayerTheme.LIVING_MESH) {
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text(stringResource(R.string.default_mesh_intensity)) },
                                description = { Text(stringResource(R.string.default_mesh_intensity_desc)) },
                                trailingContent = {
                                    Text(
                                        text = "${(defaultMeshIntensity * 100).roundToInt()}%",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                onClick = { showMeshIntensityDialog = true },
                            )
                        } else null,
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH || defaultPlayerTheme == DefaultPlayerTheme.LIVING_MESH) {
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.tune),
                                title = { Text(stringResource(R.string.default_backdrop_crossfade)) },
                                description = { Text(stringResource(R.string.default_backdrop_crossfade_desc)) },
                                trailingContent = {
                                    Text(
                                        text = "$defaultBackdropCrossfadeMs ms",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                },
                                onClick = { showCrossfadeDialog = true },
                            )
                        } else null,
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH || defaultPlayerTheme == DefaultPlayerTheme.LIVING_MESH) {
                            Material3SettingsItem(
                                icon = painterResource(R.drawable.gradient),
                                title = { Text(stringResource(R.string.default_lyrics_queue_blur)) },
                                description = { Text(stringResource(R.string.default_lyrics_queue_blur_desc)) },
                                trailingContent = {
                                    Switch(
                                        checked = defaultLyricsQueueBlur,
                                        onCheckedChange = onDefaultLyricsQueueBlurChange,
                                        thumbContent = {
                                            Icon(
                                                painter = painterResource(
                                                    id = if (defaultLyricsQueueBlur) R.drawable.check else R.drawable.close,
                                                ),
                                                contentDescription = null,
                                                modifier = Modifier.size(SwitchDefaults.IconSize),
                                            )
                                        },
                                    )
                                },
                                onClick = { onDefaultLyricsQueueBlurChange(!defaultLyricsQueueBlur) },
                            )
                        } else null,
                    ),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            val isImmersiveArt = displayArtworkStyle == PlayerArtworkStyle.FULL_BLEED
            Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.player),
                items = listOfNotNull(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.player_artwork_style)),
                        icon = painterResource(R.drawable.image),
                        title = { Text(stringResource(R.string.player_artwork_style)) },
                        description = {
                            Text(
                                when (displayArtworkStyle) {
                                    PlayerArtworkStyle.CARD -> stringResource(R.string.player_artwork_style_card)
                                    PlayerArtworkStyle.FULL_BLEED -> "Immersive"
                                    PlayerArtworkStyle.VINYL -> stringResource(R.string.player_artwork_style_vinyl)
                                    PlayerArtworkStyle.CLOVER -> stringResource(R.string.player_artwork_style_clover)
                                },
                            )
                        },
                        onClick = { showArtworkStyleDialog = true },
                    ),
                    if (!isNothing && displayArtworkStyle == PlayerArtworkStyle.VINYL) {
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.vinyl_tonearm)),
                            icon = painterResource(R.drawable.album),
                            title = { Text(stringResource(R.string.vinyl_tonearm)) },
                            description = { Text(stringResource(R.string.vinyl_tonearm_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = vinylTonearm,
                                    onCheckedChange = onVinylTonearmChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (vinylTonearm) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onVinylTonearmChange(!vinylTonearm) },
                        )
                    } else null,
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.swipe_sensitivity)),
                        icon = painterResource(R.drawable.tune),
                        title = { Text(stringResource(R.string.swipe_sensitivity)) },
                        description = {
                            Text(
                                stringResource(
                                    R.string.sensitivity_percentage,
                                    (swipeSensitivity * 100).roundToInt(),
                                ),
                            )
                        },
                        onClick = { showSensitivityDialog = true },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == "Artwork morph transition"),
                        icon = painterResource(R.drawable.gradient),
                        title = { Text("Artwork morph transition") },
                        description = { Text("Smooth melt/ripple artwork transition between songs on all devices") },
                        trailingContent = {
                            Switch(
                                checked = artworkMorphEnabled,
                                onCheckedChange = onArtworkMorphEnabledChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (artworkMorphEnabled) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onArtworkMorphEnabledChange(!artworkMorphEnabled) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == "Show codec on player"),
                        icon = painterResource(R.drawable.info),
                        title = { Text("Show codec on player") },
                        description = { Text("Display audio codec information below the timeline") },
                        trailingContent = {
                            Switch(
                                checked = showCodecOnPlayer,
                                onCheckedChange = onShowCodecOnPlayerChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (showCodecOnPlayer) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onShowCodecOnPlayerChange(!showCodecOnPlayer) },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(24.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.lyrics),
                items = listOfNotNull(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.standard_lyrics_blur)),
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text(stringResource(R.string.standard_lyrics_blur)) },
                        description = { Text(stringResource(R.string.apple_music_lyrics_blur_desc)) },
                        trailingContent = {
                            Switch(
                                checked = lyricsStandardBlur,
                                onCheckedChange = onLyricsStandardBlurChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (lyricsStandardBlur) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onLyricsStandardBlurChange(!lyricsStandardBlur) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text("Converted syllable") },
                        description = { Text("Convert line-synced and plain-text lyrics into word-by-word syllables (native TTML is always word-by-word). Requires ML alignment suite.") },
                        trailingContent = {
                            Switch(
                                checked = convertedSyllable,
                                onCheckedChange = { enable ->
                                    onConvertedSyllableChange(enable)
                                    if (enable) enableAllMlAndDownload()
                                },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (convertedSyllable) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = {
                            val next = !convertedSyllable
                            onConvertedSyllableChange(next)
                            if (next) enableAllMlAndDownload()
                        },
                    ),
                    if (!convertedSyllable) {
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.lyrics),
                            title = { Text("Converted synced") },
                            description = { Text("Convert plain-text lyrics into line-synced lyrics. Requires ML alignment suite.") },
                            trailingContent = {
                                Switch(
                                    checked = convertedSynced,
                                    onCheckedChange = { enable ->
                                        onConvertedSyncedChange(enable)
                                        if (enable) enableAllMlAndDownload()
                                    },
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (convertedSynced) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = {
                                val next = !convertedSynced
                                onConvertedSyncedChange(next)
                                if (next) enableAllMlAndDownload()
                            },
                        )
                    } else {
                        null
                    },
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text("Full-screen lyrics") },
                        description = { Text("Auto-hide player controls while reading lyrics") },
                        trailingContent = {
                            Switch(
                                checked = fullScreenLyrics,
                                onCheckedChange = onFullScreenLyricsChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (fullScreenLyrics) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onFullScreenLyricsChange(!fullScreenLyrics) },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(24.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = "Cantus · Singing-Vocal Lyrics",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tune),
                        title = { Text("Cantus core models (3 · ${MlSuiteManager.APPROX_TOTAL_MB})") },
                        description = {
                            Text(
                                when {
                                    anyMlDownloading -> {
                                        val label = mlDownloadState.activeModelLabel?.let { " ($it)" }.orEmpty()
                                        "Downloading core models$label… ${(mlDownloadState.combinedProgress * 100).roundToInt()}%"
                                    }
                                    mlRequired && allMlReady -> "$mlRequiredReason · 3/3 active (${MlSuiteManager.APPROX_TOTAL_MB}): Silero VAD, UMX-HQ & Beat This!"
                                    mlRequired -> "$mlRequiredReason · Tap to download 3 core models ($mlReadyCount/3 ready · ${MlSuiteManager.APPROX_TOTAL_MB})"
                                    allMlReady && allMlEnabled -> "3/3 active (${MlSuiteManager.APPROX_TOTAL_MB}): Silero VAD, UMX-HQ & Beat This! · Turn off to delete"
                                    allMlReady -> "3/3 ready (${MlSuiteManager.APPROX_TOTAL_MB}) · Off"
                                    else -> "Download Silero VAD, UMX-HQ & Beat This! (${MlSuiteManager.APPROX_TOTAL_MB}) · Shared with AutoMix"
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
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if ((allMlEnabled || mlRequired) && allMlReady) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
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
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text("Cantus Status") },
                        description = {
                            val convMode = when {
                                convertedSyllable -> "Converted syllable"
                                convertedSynced -> "Converted synced"
                                else -> "Native + Offset Verify"
                            }
                            val bossReady = mmsForcedAlignment && pushkar.chorus.music.lyrics.synced.MmsForcedAligner.isModelDownloaded(context.filesDir)
                            val tier = when {
                                !allMlEnabled && !convertedSyllable && !convertedSynced -> "Off"
                                bossReady -> "Boss Mode · All 4 models incl. MMS-FA"
                                allMlReady && allMlEnabled -> "Ensemble Mode · 3/3 core"
                                anyMlDownloading -> "Waiting for download…"
                                else -> "Tap core models above ($mlReadyCount/3 ready)"
                            }
                            Text("$convMode · $tier")
                        },
                        onClick = {
                            if (!allMlReady && !anyMlDownloading) enableAllMlAndDownload()
                        },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text("Boss Model · MMS-FA (~230 MB)") },
                        description = {
                            Text(
                                when {
                                    mmsDownloadState.isDownloading ->
                                        "Downloading MMS-FA (~230 MB)… ${(mmsDownloadState.progress * 100).toInt()}%"
                                    mmsDownloadState.error != null ->
                                        "Download failed · Turn on to retry (~230 MB)"
                                    mmsDownloaded && mmsForcedAlignment ->
                                        "Boss Mode active for 1,130+ languages · Turn off to delete (~230 MB)"
                                    else ->
                                        "Heavy alignment model for 1,130+ languages (~230 MB) · Turn off to delete"
                                },
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = mmsForcedAlignment && (mmsDownloaded || mmsDownloadState.isDownloading),
                                onCheckedChange = { enabled ->
                                    if (enabled) {
                                        onMmsForcedAlignmentChange(true)
                                        if (!mmsDownloaded && !mmsDownloadState.isDownloading) {
                                            MmsForcedAligner.startDownloadIfMissing(context.filesDir) {
                                                mmsDownloaded = MmsForcedAligner.isModelDownloaded(context.filesDir)
                                            }
                                        }
                                    } else {
                                        onMmsForcedAlignmentChange(false)
                                        if (!mmsDownloadState.isDownloading) {
                                            MmsForcedAligner.deleteModel(context.filesDir)
                                            mmsDownloaded = false
                                        }
                                    }
                                },
                            )
                        },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = "AutoMix & Transitions",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.equalizer),
                        title = { Text("AutoMix & Transitions") },
                        description = {
                            val status = when {
                                !djMixEnabled -> "Off"
                                allMlReady -> "3/3 core models active"
                                anyMlDownloading -> "Downloading core models…"
                                else -> "$mlReadyCount/3 core ready"
                            }
                            Text("$status · Manage AutoMix & its 3 models inside")
                        },
                        onClick = {
                            navController.navigate("settings/transitions")
                        },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = "Audio Lab · Stems (SCNet)",
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tune),
                        title = { Text("Stem Separation Model (SCNet · ~26.8 MB)") },
                        description = {
                            Text(
                                when {
                                    scnetDownloading -> "Downloading SCNet (~26.8 MB)… ${(scnetProgress * 100f).roundToInt()}%"
                                    scnetDownloaded -> "Active for local 4-stem separation · Turn off to delete"
                                    else -> "Optional Audio Lab stem model (~26.8 MB) · Separate from Cantus & AutoMix"
                                },
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = scnetDownloaded || scnetDownloading,
                                enabled = !scnetDownloading,
                                onCheckedChange = { enable ->
                                    if (enable) {
                                        scnetDownloading = true
                                        scnetProgress = 0f
                                        scnetScope.launch {
                                            val ok = StemSeparatorEngine.downloadModel(context.filesDir) { p ->
                                                scnetProgress = p
                                            }
                                            scnetDownloading = false
                                            scnetDownloaded = ok && StemSeparatorEngine.isModelDownloaded(context.filesDir)
                                        }
                                    } else {
                                        StemSeparatorEngine.deleteModel(context.filesDir)
                                        scnetDownloaded = false
                                    }
                                },
                            )
                        },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(32.dp))
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
        }

        pushkar.chorus.music.ui.component.TopBarHazeOverlay(
            hazeState = hazeState,
            visible = scrollState.value > 0,
        )

        CenterAlignedTopAppBar(
            title = { AppTopBarTitle(stringResource(R.string.player)) },
            navigationIcon = {
                TopBarBackButton(onClick = { navController.navigateUp() })
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
            scrollBehavior = scrollBehavior,
        )
    }
}
