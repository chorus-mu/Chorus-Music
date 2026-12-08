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
import pushkar.chorus.music.constants.CanvasSource
import pushkar.chorus.music.constants.CanvasSourceKey
import pushkar.chorus.music.constants.CanvasThumbnailAnimationKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DefaultBackdropCrossfadeMsKey
import pushkar.chorus.music.constants.DefaultFullBleedArtKey
import pushkar.chorus.music.constants.DefaultLyricsQueueBlurKey
import pushkar.chorus.music.constants.DefaultMeshIntensityKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.EnableLyricsThumbnailPlayPauseKey
import pushkar.chorus.music.constants.FullScreenLyricsKey
import pushkar.chorus.music.constants.HidePlayerThumbnailKey
import pushkar.chorus.music.constants.HideStatusBarOnFullscreenKey
import pushkar.chorus.music.constants.LyricsClickKey
import pushkar.chorus.music.constants.LyricsLineToWordSyncKey
import pushkar.chorus.music.constants.LyricsScrollKey
import pushkar.chorus.music.constants.LyricsStandardBlurKey
import pushkar.chorus.music.constants.MiniPlayerBackgroundStyleKey
import pushkar.chorus.music.constants.NeuralForcedAlignmentKey
import pushkar.chorus.music.lyrics.synced.NeuralVocalAligner
import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.PlayerArtworkStyleKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyle
import pushkar.chorus.music.constants.PlayerButtonsStyleKey
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.ReduceDynamicBlurKey
import pushkar.chorus.music.constants.ShowCodecOnPlayerKey
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.constants.SwipeLyricsKey
import pushkar.chorus.music.constants.SwipeSensitivityKey
import pushkar.chorus.music.constants.SwipeThumbnailKey
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.EnumDialog
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.theme.PlayerSliderColors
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
    val (defaultFullBleedArt, onDefaultFullBleedArtChange) = rememberPreference(
        DefaultFullBleedArtKey,
        defaultValue = false,
    )
    val (defaultMeshIntensity, onDefaultMeshIntensityChange) = rememberPreference(
        DefaultMeshIntensityKey,
        defaultValue = 1.0f,
    )
    val (defaultLyricsQueueBlur, onDefaultLyricsQueueBlurChange) = rememberPreference(
        DefaultLyricsQueueBlurKey,
        defaultValue = true,
    )
    val (defaultBackdropCrossfadeMs, onDefaultBackdropCrossfadeMsChange) = rememberPreference(
        DefaultBackdropCrossfadeMsKey,
        defaultValue = 900,
    )
    val (reduceDynamicBlur, onReduceDynamicBlurChange) = rememberPreference(
        ReduceDynamicBlurKey,
        defaultValue = false,
    )

    val (playerBackground, onPlayerBackgroundChange) = rememberEnumPreference(
        PlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.GRADIENT,
    )
    val (miniPlayerBackground, onMiniPlayerBackgroundChange) = rememberEnumPreference(
        MiniPlayerBackgroundStyleKey,
        defaultValue = PlayerBackgroundStyle.DEFAULT,
    )
    val (artworkStyle, onArtworkStyleChange) = rememberEnumPreference(
        PlayerArtworkStyleKey,
        defaultValue = PlayerArtworkStyle.CARD,
    )
    val (vinylTonearm, onVinylTonearmChange) = rememberPreference(
        VinylTonearmKey,
        defaultValue = true,
    )

    val (playerButtonsStyle, onPlayerButtonsStyleChange) = rememberEnumPreference(
        PlayerButtonsStyleKey,
        defaultValue = PlayerButtonsStyle.DEFAULT,
    )
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(
        SliderStyleKey,
        defaultValue = SliderStyle.DEFAULT,
    )
    val (squigglySlider, onSquigglySliderChange) = rememberPreference(
        SquigglySliderKey,
        defaultValue = false,
    )
    val (hidePlayerThumbnail, onHidePlayerThumbnailChange) = rememberPreference(
        HidePlayerThumbnailKey,
        defaultValue = false,
    )
    val (thumbnailCornerRadius, onThumbnailCornerRadiusChange) = rememberPreference(
        ThumbnailCornerRadiusKey,
        defaultValue = 3f,
    )
    val (cropAlbumArt, onCropAlbumArtChange) = rememberPreference(
        CropAlbumArtKey,
        defaultValue = false,
    )
    val (swipeThumbnail, onSwipeThumbnailChange) = rememberPreference(
        SwipeThumbnailKey,
        defaultValue = true,
    )
    val (swipeSensitivity, onSwipeSensitivityChange) = rememberPreference(
        SwipeSensitivityKey,
        defaultValue = 0.73f,
    )
    val (canvasThumbnailAnimation, onCanvasThumbnailAnimationChange) = rememberPreference(
        CanvasThumbnailAnimationKey,
        defaultValue = true,
    )
    val (canvasSource, onCanvasSourceChange) = rememberEnumPreference(
        CanvasSourceKey,
        defaultValue = CanvasSource.AUTO,
    )
    val (showCodecOnPlayer, onShowCodecOnPlayerChange) = rememberPreference(
        ShowCodecOnPlayerKey,
        defaultValue = false,
    )
    val (lyricsStandardBlur, onLyricsStandardBlurChange) = rememberPreference(
        LyricsStandardBlurKey,
        defaultValue = true,
    )
    val (lyricsLineToWordSync, onLyricsLineToWordSyncChange) = rememberPreference(
        LyricsLineToWordSyncKey,
        defaultValue = true,
    )
    val (neuralForcedAlignment, onNeuralForcedAlignmentChange) = rememberPreference(
        NeuralForcedAlignmentKey,
        defaultValue = true,
    )
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var neuralModelReady by remember { mutableStateOf(NeuralVocalAligner.isModelDownloaded(context.filesDir)) }
    var neuralDownloading by remember { mutableStateOf(false) }
    var neuralProgress by remember { mutableFloatStateOf(0f) }
    val (fullScreenLyrics, onFullScreenLyricsChange) = rememberPreference(
        FullScreenLyricsKey,
        defaultValue = false,
    )
    val (lyricsClick, onLyricsClickChange) = rememberPreference(LyricsClickKey, defaultValue = true)
    val (lyricsScroll, onLyricsScrollChange) = rememberPreference(LyricsScrollKey, defaultValue = true)
    val (swipeLyrics, onSwipeLyricsChange) = rememberPreference(SwipeLyricsKey, defaultValue = false)
    val (enableLyricsThumbnailPlayPause, onEnableLyricsThumbnailPlayPauseChange) = rememberPreference(
        EnableLyricsThumbnailPlayPauseKey,
        defaultValue = false,
    )
    val (hideStatusBarOnFullscreen, onHideStatusBarOnFullscreenChange) = rememberPreference(
        HideStatusBarOnFullscreenKey,
        defaultValue = false,
    )

    val availableBackgroundStyles = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                PlayerBackgroundStyle.DEFAULT,
                PlayerBackgroundStyle.GRADIENT,
                PlayerBackgroundStyle.BLUR,
                PlayerBackgroundStyle.GLOW_ANIMATED,
                PlayerBackgroundStyle.LIVE_MESH,
                PlayerBackgroundStyle.FLUID_MESH,
                PlayerBackgroundStyle.STATIC,
                PlayerBackgroundStyle.CUSTOM_GRADIENT,
            )
        } else {
            listOf(
                PlayerBackgroundStyle.DEFAULT,
                PlayerBackgroundStyle.GRADIENT,
                PlayerBackgroundStyle.GLOW_ANIMATED,
                PlayerBackgroundStyle.FLUID_MESH,
                PlayerBackgroundStyle.STATIC,
                PlayerBackgroundStyle.CUSTOM_GRADIENT,
            )
        }
    }

    val availableMiniPlayerBackgroundStyles = remember(availableBackgroundStyles) {
        availableBackgroundStyles.filter {
            it == PlayerBackgroundStyle.DEFAULT ||
                it == PlayerBackgroundStyle.GRADIENT ||
                it == PlayerBackgroundStyle.BLUR ||
                it == PlayerBackgroundStyle.GLOW_ANIMATED ||
                it == PlayerBackgroundStyle.LIVE_MESH
        }
    }

    var showPlayerStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showDefaultPlayerThemeDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showMiniPlayerBackgroundDialog by rememberSaveable { mutableStateOf(false) }
    var showArtworkStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showPlayerButtonsStyleDialog by rememberSaveable { mutableStateOf(false) }
    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    var showCanvasSourceDialog by rememberSaveable { mutableStateOf(false) }
    var showSensitivityDialog by rememberSaveable { mutableStateOf(false) }
    var showCornerRadiusDialog by rememberSaveable { mutableStateOf(false) }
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
                    PlayerBackgroundStyle.FLUID_MESH -> "Fluid Mesh"
                    PlayerBackgroundStyle.STATIC -> "Static Color"
                    PlayerBackgroundStyle.CUSTOM_GRADIENT -> "Custom Gradient"
                }
            },
        )
    }

    if (showMiniPlayerBackgroundDialog) {
        EnumDialog(
            onDismiss = { showMiniPlayerBackgroundDialog = false },
            onSelect = {
                onMiniPlayerBackgroundChange(it)
                showMiniPlayerBackgroundDialog = false
            },
            title = stringResource(R.string.miniplayer_background_style),
            current = miniPlayerBackground,
            values = availableMiniPlayerBackgroundStyles,
            valueText = {
                when (it) {
                    PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                    PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                    PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                    PlayerBackgroundStyle.GLOW_ANIMATED -> stringResource(R.string.glow_animated)
                    PlayerBackgroundStyle.LIVE_MESH -> stringResource(R.string.live_mesh)
                    else -> stringResource(R.string.unknown)
                }
            },
        )
    }

    if (showArtworkStyleDialog) {
        val artworkOptions = if (playerStyle == PlayerStyle.DEFAULT) {
            listOf(PlayerArtworkStyle.CARD, PlayerArtworkStyle.VINYL_SLEEVE)
        } else {
            PlayerArtworkStyle.entries
        }
        val currentArtworkForPicker = if (playerStyle == PlayerStyle.DEFAULT && artworkStyle !in artworkOptions) {
            PlayerArtworkStyle.CARD
        } else {
            artworkStyle
        }
        EnumDialog(
            onDismiss = { showArtworkStyleDialog = false },
            onSelect = {
                onArtworkStyleChange(it)
                showArtworkStyleDialog = false
            },
            title = stringResource(R.string.player_artwork_style),
            current = currentArtworkForPicker,
            values = artworkOptions,
            valueText = {
                when (it) {
                    PlayerArtworkStyle.CARD -> stringResource(R.string.player_artwork_style_card)
                    PlayerArtworkStyle.VINYL -> stringResource(R.string.player_artwork_style_vinyl)
                    PlayerArtworkStyle.VINYL_SLEEVE -> "Vinyl Sleeve"
                    PlayerArtworkStyle.CLOVER -> stringResource(R.string.player_artwork_style_clover)
                }
            },
        )
    }

    if (showPlayerButtonsStyleDialog) {
        EnumDialog(
            onDismiss = { showPlayerButtonsStyleDialog = false },
            onSelect = {
                onPlayerButtonsStyleChange(it)
                showPlayerButtonsStyleDialog = false
            },
            title = stringResource(R.string.player_buttons_style),
            current = playerButtonsStyle,
            values = PlayerButtonsStyle.entries,
            valueText = {
                when (it) {
                    PlayerButtonsStyle.DEFAULT -> stringResource(R.string.default_style)
                    PlayerButtonsStyle.PRIMARY -> stringResource(R.string.primary_color_style)
                    PlayerButtonsStyle.TERTIARY -> stringResource(R.string.tertiary_color_style)
                }
            },
        )
    }

    if (showSliderOptionDialog) {
        DefaultDialog(
            buttons = {
                TextButton(onClick = { showSliderOptionDialog = false }) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            },
            onDismiss = { showSliderOptionDialog = false },
        ) {
            val sliderPreviewColors = PlayerSliderColors.getSliderColors(
                MaterialTheme.colorScheme.primary,
                PlayerBackgroundStyle.DEFAULT,
                isSystemInDarkTheme(),
            )
            var previewProgress by remember { mutableFloatStateOf(0.45f) }
            androidx.compose.runtime.LaunchedEffect(Unit) {
                var dir = 1f
                var lastMs = androidx.compose.runtime.withFrameMillis { it }
                while (true) {
                    androidx.compose.runtime.withFrameMillis { frameMs ->
                        val dt = ((frameMs - lastMs).coerceIn(0L, 64L)) / 1000f
                        lastMs = frameMs
                        previewProgress += dir * dt * 0.22f
                        if (previewProgress >= 0.85f) {
                            previewProgress = 0.85f
                            dir = -1f
                        } else if (previewProgress <= 0.22f) {
                            previewProgress = 0.22f
                            dir = 1f
                        }
                    }
                }
            }
            val optionShape = RoundedCornerShape(16.dp)
            val previewOptions = listOf(
                Triple(SliderStyle.DEFAULT, false, stringResource(R.string.default_)),
                Triple(SliderStyle.WAVY, false, stringResource(R.string.wavy)),
                Triple(SliderStyle.WAVY, true, stringResource(R.string.squiggly)),
                Triple(SliderStyle.SLIM, false, stringResource(R.string.slim)),
                Triple(SliderStyle.CAPSULE, false, "Capsule"),
                Triple(SliderStyle.WAVEFORM, false, "Waveform"),
                Triple(SliderStyle.DOT_MATRIX, false, "Dot Matrix"),
                Triple(SliderStyle.MINIMAL, false, "Minimal"),
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                previewOptions.chunked(2).forEach { rowOptions ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        rowOptions.forEach { (style, useSquiggly, label) ->
                            val selected = sliderStyle == style && (style != SliderStyle.WAVY || squigglySlider == useSquiggly)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .aspectRatio(1.15f)
                                    .weight(1f)
                                    .clip(optionShape)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = optionShape,
                                    )
                                    .clickable {
                                        onSliderStyleChange(style)
                                        onSquigglySliderChange(useSquiggly)
                                        showSliderOptionDialog = false
                                    }
                                    .padding(12.dp),
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth(),
                                ) {
                                    when {
                                        style == SliderStyle.DEFAULT -> {
                                            Slider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                                thumb = {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(14.dp)
                                                            .background(MaterialTheme.colorScheme.primary, CircleShape)
                                                    )
                                                },
                                                track = { sliderState ->
                                                    PlayerSliderTrack(
                                                        sliderState = sliderState,
                                                        trackHeight = 8.dp,
                                                        colors = sliderPreviewColors,
                                                    )
                                                },
                                            )
                                        }
                                        style == SliderStyle.WAVY && useSquiggly -> {
                                            SquigglySlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                isPlaying = true,
                                                enabled = false,
                                            )
                                        }
                                        style == SliderStyle.WAVY -> {
                                            WavySlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                isPlaying = true,
                                                enabled = false,
                                            )
                                        }
                                        style == SliderStyle.SLIM -> {
                                            Slider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                                thumb = { Spacer(modifier = Modifier.size(0.dp)) },
                                                track = { sliderState ->
                                                    PlayerSliderTrack(
                                                        sliderState = sliderState,
                                                        trackHeight = 6.dp,
                                                        colors = sliderPreviewColors,
                                                    )
                                                },
                                            )
                                        }
                                        style == SliderStyle.CAPSULE -> {
                                            CapsuleSlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                            )
                                        }
                                        style == SliderStyle.WAVEFORM -> {
                                            WaveformSlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                            )
                                        }
                                        style == SliderStyle.DOT_MATRIX -> {
                                            DotMatrixSlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                            )
                                        }
                                        style == SliderStyle.MINIMAL -> {
                                            MinimalSlider(
                                                value = previewProgress,
                                                valueRange = 0f..1f,
                                                onValueChange = {},
                                                colors = sliderPreviewColors,
                                                enabled = false,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCanvasSourceDialog) {
        EnumDialog(
            onDismiss = { showCanvasSourceDialog = false },
            onSelect = {
                onCanvasSourceChange(it)
                showCanvasSourceDialog = false
            },
            title = stringResource(R.string.canvas_source),
            current = canvasSource,
            values = listOf(CanvasSource.AUTO, CanvasSource.APPLE_MUSIC, CanvasSource.SPOTIFY),
            valueText = {
                when (it) {
                    CanvasSource.AUTO -> stringResource(R.string.canvas_source_auto)
                    CanvasSource.APPLE_MUSIC -> stringResource(R.string.canvas_source_apple)
                    CanvasSource.SPOTIFY -> stringResource(R.string.canvas_source_spotify)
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
                Slider(
                    value = tempSensitivity,
                    onValueChange = { tempSensitivity = it },
                    valueRange = 0f..1f,
                )
            }
        }
    }

    if (showCornerRadiusDialog) {
        var tempRadius by remember { mutableFloatStateOf(thumbnailCornerRadius) }
        DefaultDialog(
            onDismiss = { showCornerRadiusDialog = false },
            buttons = {
                TextButton(onClick = {
                    tempRadius = 3f
                    onThumbnailCornerRadiusChange(3f)
                    showCornerRadiusDialog = false
                }) { Text(stringResource(R.string.reset)) }
                TextButton(onClick = { showCornerRadiusDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
                TextButton(onClick = {
                    onThumbnailCornerRadiusChange(tempRadius)
                    showCornerRadiusDialog = false
                }) { Text(stringResource(android.R.string.ok)) }
            },
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Text(
                    text = "${tempRadius.roundToInt()}dp",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
                Slider(
                    value = tempRadius,
                    onValueChange = { tempRadius = it },
                    valueRange = 0f..24f,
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
                Slider(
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
                Slider(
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
            .background(MaterialTheme.colorScheme.background),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom,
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

            Spacer(modifier = Modifier.height(24.dp))

            if (playerStyle == PlayerStyle.DEFAULT) {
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
                                        DefaultPlayerTheme.LEGACY -> stringResource(R.string.default_player_theme_legacy)
                                        DefaultPlayerTheme.SIMPLE -> stringResource(R.string.default_player_theme_simple)
                                    },
                                )
                            },
                            onClick = { showDefaultPlayerThemeDialog = true },
                        ),
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH) {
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
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH) {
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
                        if (defaultPlayerTheme == DefaultPlayerTheme.MESH) {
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
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.fullscreen),
                            title = { Text(stringResource(R.string.default_full_bleed_art)) },
                            description = { Text(stringResource(R.string.default_full_bleed_art_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = defaultFullBleedArt,
                                    onCheckedChange = onDefaultFullBleedArtChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (defaultFullBleedArt) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onDefaultFullBleedArtChange(!defaultFullBleedArt) },
                        ),
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.tune),
                            title = { Text("Reduce backdrop motion") },
                            description = { Text("Snap color transitions immediately instead of crossfading") },
                            trailingContent = {
                                Switch(
                                    checked = reduceDynamicBlur,
                                    onCheckedChange = onReduceDynamicBlurChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (reduceDynamicBlur) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onReduceDynamicBlurChange(!reduceDynamicBlur) },
                        ),
                    ),
                )
            } else {
                Material3SettingsGroup(
                    scrollState = scrollState,
                    title = stringResource(R.string.classic_player_customization),
                    items = listOfNotNull(
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.player_background_style)),
                            icon = painterResource(R.drawable.gradient),
                            title = { Text(stringResource(R.string.player_background_style)) },
                            description = {
                                Text(
                                    when (playerBackground) {
                                        PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                                        PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                                        PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                                        PlayerBackgroundStyle.GLOW_ANIMATED -> stringResource(R.string.glow_animated)
                                        PlayerBackgroundStyle.LIVE_MESH -> stringResource(R.string.live_mesh)
                                        PlayerBackgroundStyle.FLUID_MESH -> "Fluid Mesh"
                                        PlayerBackgroundStyle.STATIC -> "Static Color"
                                        PlayerBackgroundStyle.CUSTOM_GRADIENT -> "Custom Gradient"
                                    },
                                )
                            },
                            onClick = { showPlayerBackgroundDialog = true },
                        ),
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.player_buttons_style)),
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.player_buttons_style)) },
                            description = {
                                Text(
                                    when (playerButtonsStyle) {
                                        PlayerButtonsStyle.DEFAULT -> stringResource(R.string.default_style)
                                        PlayerButtonsStyle.PRIMARY -> stringResource(R.string.primary_color_style)
                                        PlayerButtonsStyle.TERTIARY -> stringResource(R.string.tertiary_color_style)
                                    },
                                )
                            },
                            onClick = { showPlayerButtonsStyleDialog = true },
                        ),
                    ),
                )

                Spacer(modifier = Modifier.height(24.dp))

                Material3SettingsGroup(
                    scrollState = scrollState,
                    title = stringResource(R.string.mini_player),
                    items = listOf(
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.miniplayer_background_style)),
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.miniplayer_background_style)) },
                            description = {
                                Text(
                                    when (miniPlayerBackground) {
                                        PlayerBackgroundStyle.DEFAULT -> stringResource(R.string.follow_theme)
                                        PlayerBackgroundStyle.GRADIENT -> stringResource(R.string.gradient)
                                        PlayerBackgroundStyle.BLUR -> stringResource(R.string.player_background_blur)
                                        PlayerBackgroundStyle.GLOW_ANIMATED -> stringResource(R.string.glow_animated)
                                        PlayerBackgroundStyle.LIVE_MESH -> stringResource(R.string.live_mesh)
                                        else -> stringResource(R.string.follow_theme)
                                    },
                                )
                            },
                            onClick = { showMiniPlayerBackgroundDialog = true },
                        ),
                    ),
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = stringResource(R.string.player),
                items = listOfNotNull(
                    if (!(playerStyle == PlayerStyle.DEFAULT && defaultFullBleedArt)) {
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.player_artwork_style)),
                            icon = painterResource(R.drawable.image),
                            title = { Text(stringResource(R.string.player_artwork_style)) },
                            description = {
                                Text(
                                    when (if (playerStyle == PlayerStyle.DEFAULT && artworkStyle != PlayerArtworkStyle.VINYL_SLEEVE) PlayerArtworkStyle.CARD else artworkStyle) {
                                        PlayerArtworkStyle.CARD -> stringResource(R.string.player_artwork_style_card)
                                        PlayerArtworkStyle.VINYL -> stringResource(R.string.player_artwork_style_vinyl)
                                        PlayerArtworkStyle.VINYL_SLEEVE -> "Vinyl Sleeve"
                                        PlayerArtworkStyle.CLOVER -> stringResource(R.string.player_artwork_style_clover)
                                    },
                                )
                            },
                            onClick = { showArtworkStyleDialog = true },
                        )
                    } else null,
                    if (playerStyle == PlayerStyle.CLASSIC && artworkStyle == PlayerArtworkStyle.VINYL) {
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
                    if (!(playerStyle == PlayerStyle.DEFAULT && defaultFullBleedArt)) {
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.hide_player_thumbnail)),
                            icon = painterResource(R.drawable.hide_image),
                            title = { Text(stringResource(R.string.hide_player_thumbnail)) },
                            description = { Text(stringResource(R.string.hide_player_thumbnail_desc)) },
                            trailingContent = {
                                Switch(
                                    checked = hidePlayerThumbnail,
                                    onCheckedChange = onHidePlayerThumbnailChange,
                                    thumbContent = {
                                        Icon(
                                            painter = painterResource(
                                                id = if (hidePlayerThumbnail) R.drawable.check else R.drawable.close,
                                            ),
                                            contentDescription = null,
                                            modifier = Modifier.size(SwitchDefaults.IconSize),
                                        )
                                    },
                                )
                            },
                            onClick = { onHidePlayerThumbnailChange(!hidePlayerThumbnail) },
                        )
                    } else null,
                    if (!(playerStyle == PlayerStyle.DEFAULT && defaultFullBleedArt)) {
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.thumbnail_corner_radius)),
                            icon = painterResource(R.drawable.image),
                            title = { Text(stringResource(R.string.thumbnail_corner_radius)) },
                            description = { Text(stringResource(R.string.thumbnail_corner_radius_desc)) },
                            trailingContent = {
                                Text(
                                    text = "${thumbnailCornerRadius.roundToInt()}dp",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                            onClick = { showCornerRadiusDialog = true },
                        )
                    } else null,
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.crop_album_art)),
                        icon = painterResource(R.drawable.crop),
                        title = { Text(stringResource(R.string.crop_album_art)) },
                        description = { Text(stringResource(R.string.crop_album_art_desc)) },
                        trailingContent = {
                            Switch(
                                checked = cropAlbumArt,
                                onCheckedChange = onCropAlbumArtChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (cropAlbumArt) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onCropAlbumArtChange(!cropAlbumArt) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.player_slider_style)),
                        icon = painterResource(R.drawable.sliders),
                        title = { Text(stringResource(R.string.player_slider_style)) },
                        description = {
                            Text(
                                when (sliderStyle) {
                                    SliderStyle.DEFAULT -> stringResource(R.string.default_)
                                    SliderStyle.WAVY -> if (squigglySlider) stringResource(R.string.squiggly) else stringResource(R.string.wavy)
                                    SliderStyle.SLIM -> stringResource(R.string.slim)
                                    SliderStyle.CAPSULE -> "Capsule"
                                    SliderStyle.WAVEFORM -> "Waveform"
                                    SliderStyle.DOT_MATRIX -> "Dot Matrix"
                                    SliderStyle.MINIMAL -> "Minimal"
                                },
                            )
                        },
                        onClick = { showSliderOptionDialog = true },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.enable_swipe_thumbnail)),
                        icon = painterResource(R.drawable.swipe),
                        title = { Text(stringResource(R.string.enable_swipe_thumbnail)) },
                        trailingContent = {
                            Switch(
                                checked = swipeThumbnail,
                                onCheckedChange = onSwipeThumbnailChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (swipeThumbnail) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onSwipeThumbnailChange(!swipeThumbnail) },
                    ),
                    if (swipeThumbnail) {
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
                        )
                    } else null,
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.chorusmusic_canvas)),
                        icon = painterResource(R.drawable.palette),
                        title = { Text(stringResource(R.string.chorusmusic_canvas)) },
                        description = { Text(stringResource(R.string.chorusmusic_canvas_desc)) },
                        trailingContent = {
                            Switch(
                                checked = canvasThumbnailAnimation,
                                onCheckedChange = onCanvasThumbnailAnimationChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (canvasThumbnailAnimation) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onCanvasThumbnailAnimationChange(!canvasThumbnailAnimation) },
                    ),
                    if (canvasThumbnailAnimation) {
                        Material3SettingsItem(
                            isHighlighted = (highlightKey == stringResource(R.string.canvas_source)),
                            icon = painterResource(R.drawable.palette),
                            title = { Text(stringResource(R.string.canvas_source)) },
                            description = {
                                Text(
                                    when (canvasSource) {
                                        CanvasSource.AUTO -> stringResource(R.string.canvas_source_auto)
                                        CanvasSource.APPLE_MUSIC -> stringResource(R.string.canvas_source_apple)
                                        CanvasSource.SPOTIFY -> stringResource(R.string.canvas_source_spotify)
                                        else -> stringResource(R.string.canvas_source_auto)
                                    },
                                )
                            },
                            onClick = { showCanvasSourceDialog = true },
                        )
                    } else null,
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
                items = listOf(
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
                        title = { Text("Word-by-word fallback") },
                        description = { Text("Convert line-synced lyrics into smooth TTML-style word sweeps") },
                        trailingContent = {
                            Switch(
                                checked = lyricsLineToWordSync,
                                onCheckedChange = onLyricsLineToWordSyncChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (lyricsLineToWordSync) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onLyricsLineToWordSyncChange(!lyricsLineToWordSync) },
                    ),
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.tune),
                        title = { Text("Neural vocal alignment (ONNX)") },
                        description = {
                            Text(
                                when {
                                    neuralDownloading -> "Downloading ONNX model… ${(neuralProgress * 100).roundToInt()}%"
                                    neuralModelReady -> "On-device Silero VAD model ready (~1.8 MB)"
                                    else -> "Download ~1.8 MB on-device ONNX model for neural vocal alignment"
                                },
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = neuralForcedAlignment && neuralModelReady,
                                enabled = !neuralDownloading,
                                onCheckedChange = { enable ->
                                    if (enable && !neuralModelReady) {
                                        neuralDownloading = true
                                        scope.launch {
                                            val ok = NeuralVocalAligner.downloadModel(context.filesDir) { p ->
                                                neuralProgress = p
                                            }
                                            neuralModelReady = NeuralVocalAligner.isModelDownloaded(context.filesDir)
                                            neuralDownloading = false
                                            if (ok && neuralModelReady) {
                                                onNeuralForcedAlignmentChange(true)
                                            }
                                        }
                                    } else {
                                        onNeuralForcedAlignmentChange(enable)
                                    }
                                },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (neuralForcedAlignment && neuralModelReady) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = {
                            if (neuralDownloading) return@Material3SettingsItem
                            if (!neuralModelReady) {
                                neuralDownloading = true
                                scope.launch {
                                    val ok = NeuralVocalAligner.downloadModel(context.filesDir) { p ->
                                        neuralProgress = p
                                    }
                                    neuralModelReady = NeuralVocalAligner.isModelDownloaded(context.filesDir)
                                    neuralDownloading = false
                                    if (ok && neuralModelReady) {
                                        onNeuralForcedAlignmentChange(true)
                                    }
                                }
                            } else {
                                onNeuralForcedAlignmentChange(!neuralForcedAlignment)
                            }
                        },
                    ),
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
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.lyrics_click_change)),
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text(stringResource(R.string.lyrics_click_change)) },
                        trailingContent = {
                            Switch(
                                checked = lyricsClick,
                                onCheckedChange = onLyricsClickChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (lyricsClick) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onLyricsClickChange(!lyricsClick) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.lyrics_auto_scroll)),
                        icon = painterResource(R.drawable.lyrics),
                        title = { Text(stringResource(R.string.lyrics_auto_scroll)) },
                        trailingContent = {
                            Switch(
                                checked = lyricsScroll,
                                onCheckedChange = onLyricsScrollChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (lyricsScroll) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onLyricsScrollChange(!lyricsScroll) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.lyrics_swipe_to_change_song)),
                        icon = painterResource(R.drawable.swipe),
                        title = { Text(stringResource(R.string.lyrics_swipe_to_change_song)) },
                        description = { Text(stringResource(R.string.lyrics_swipe_to_change_song_desc)) },
                        trailingContent = {
                            Switch(
                                checked = swipeLyrics,
                                onCheckedChange = onSwipeLyricsChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (swipeLyrics) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onSwipeLyricsChange(!swipeLyrics) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.lyrics_thumbnail_play_pause)),
                        icon = painterResource(R.drawable.play),
                        title = { Text(stringResource(R.string.lyrics_thumbnail_play_pause)) },
                        description = { Text(stringResource(R.string.lyrics_thumbnail_play_pause_desc)) },
                        trailingContent = {
                            Switch(
                                checked = enableLyricsThumbnailPlayPause,
                                onCheckedChange = onEnableLyricsThumbnailPlayPauseChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (enableLyricsThumbnailPlayPause) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onEnableLyricsThumbnailPlayPauseChange(!enableLyricsThumbnailPlayPause) },
                    ),
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.hide_status_bar_on_fullscreen)),
                        icon = painterResource(R.drawable.fullscreen),
                        title = { Text(stringResource(R.string.hide_status_bar_on_fullscreen)) },
                        description = { Text(stringResource(R.string.hide_status_bar_on_fullscreen_desc)) },
                        trailingContent = {
                            Switch(
                                checked = hideStatusBarOnFullscreen,
                                onCheckedChange = onHideStatusBarOnFullscreenChange,
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(
                                            id = if (hideStatusBarOnFullscreen) R.drawable.check else R.drawable.close,
                                        ),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { onHideStatusBarOnFullscreenChange(!hideStatusBarOnFullscreen) },
                    ),
                ),
            )

            Spacer(modifier = Modifier.height(32.dp))
        }

        pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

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
