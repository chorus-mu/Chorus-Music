package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.fillMaxSize
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.core.content.edit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.MotionArtEnabledKey
import pushkar.chorus.music.constants.ChipSortTypeKey
import pushkar.chorus.music.constants.CropAlbumArtKey
import pushkar.chorus.music.constants.DefaultOpenTabKey
import pushkar.chorus.music.constants.DensityScale
import pushkar.chorus.music.constants.DensityScaleKey
import pushkar.chorus.music.constants.DynamicThemeKey
import pushkar.chorus.music.constants.EnableHighRefreshRateKey
import pushkar.chorus.music.constants.EnableHapticsKey
import pushkar.chorus.music.constants.EnableLyricsThumbnailPlayPauseKey
import pushkar.chorus.music.constants.GridItemSize
import pushkar.chorus.music.constants.GridItemsSizeKey
import pushkar.chorus.music.constants.HidePlayerThumbnailKey
import pushkar.chorus.music.constants.LibraryFilter
import pushkar.chorus.music.constants.FullScreenLyricsKey
import pushkar.chorus.music.constants.LyricsStandardBlurKey
import pushkar.chorus.music.constants.LyricsTextPositionKey
import pushkar.chorus.music.constants.LyricsTextSizeKey
import pushkar.chorus.music.constants.PlayerBackgroundStyle
import pushkar.chorus.music.constants.PlayerBackgroundStyleKey
import pushkar.chorus.music.constants.DefaultPlayerTheme
import pushkar.chorus.music.constants.DefaultPlayerThemeKey
import pushkar.chorus.music.constants.PlayerStyle
import pushkar.chorus.music.constants.PlayerStyleKey
import pushkar.chorus.music.constants.PlayerButtonsStyle
import pushkar.chorus.music.constants.PlayerButtonsStyleKey

import pushkar.chorus.music.constants.PlayerArtworkStyle
import pushkar.chorus.music.constants.PlayerArtworkStyleKey
import pushkar.chorus.music.constants.VinylTonearmKey
import pushkar.chorus.music.constants.AmbientLayoutStyle
import pushkar.chorus.music.constants.AmbientLayoutStyleKey
import pushkar.chorus.music.constants.SurfaceBackdropTheme
import pushkar.chorus.music.constants.MotionArtSource
import pushkar.chorus.music.constants.MotionArtSourceKey
import pushkar.chorus.music.constants.RotatingThumbnailKey
import pushkar.chorus.music.constants.SelectedThemeColorKey
import pushkar.chorus.music.constants.ShowCachedPlaylistKey
import pushkar.chorus.music.constants.ShowExportedPlaylistKey
import pushkar.chorus.music.constants.ShowDownloadedPlaylistKey
import pushkar.chorus.music.constants.ShowLikedPlaylistKey
import pushkar.chorus.music.constants.ShowTopPlaylistKey
import pushkar.chorus.music.constants.ShowUploadedPlaylistKey
import pushkar.chorus.music.constants.SliderStyle
import pushkar.chorus.music.constants.SliderStyleKey
import pushkar.chorus.music.constants.SquigglySliderKey
import pushkar.chorus.music.constants.SwipeSensitivityKey
import pushkar.chorus.music.constants.SwipeThumbnailKey
import pushkar.chorus.music.constants.SwipeLyricsKey
import pushkar.chorus.music.constants.SwipeToRemoveSongKey
import pushkar.chorus.music.constants.SwipeToSongKey
import pushkar.chorus.music.constants.ThumbnailCornerRadiusKey

import pushkar.chorus.music.ui.component.CapsuleSlider
import pushkar.chorus.music.ui.component.ChorusSlider
import pushkar.chorus.music.ui.component.DotMatrixSlider
import pushkar.chorus.music.ui.component.MinimalSlider
import pushkar.chorus.music.ui.component.ThumbnailCornerRadiusModal
import pushkar.chorus.music.ui.component.DefaultDialog
import pushkar.chorus.music.ui.component.EnumDialog
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.PlayerSliderTrack
import pushkar.chorus.music.ui.component.SquigglySlider
import pushkar.chorus.music.ui.component.WaveformSlider
import pushkar.chorus.music.ui.component.WavySlider
import pushkar.chorus.music.ui.theme.DefaultThemeColor
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.PlayerSliderColors
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.IconUtils
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference
import java.io.IOException
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import timber.log.Timber
import pushkar.chorus.music.constants.LyricsClickKey
import pushkar.chorus.music.constants.AppleMusicLyricsBlurKey
import pushkar.chorus.music.constants.LyricsLineSpacingKey
import pushkar.chorus.music.constants.LyricsScrollKey
import pushkar.chorus.music.constants.HideStatusBarOnFullscreenKey

@Composable
fun AppearanceSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    activity: Activity,
    snackbarHostState: SnackbarHostState,
    highlightKey: String? = null
) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val (dynamicTheme, onDynamicThemeChange) = rememberPreference(
        DynamicThemeKey,
        defaultValue = true
    )
    val (sliderStyle, onSliderStyleChange) = rememberEnumPreference(
        SliderStyleKey,
        defaultValue = SliderStyle.DEFAULT,
    )
    val (squigglySlider, onSquigglySliderChange) = rememberPreference(
        SquigglySliderKey,
        defaultValue = false,
    )
    var showSliderOptionDialog by rememberSaveable { mutableStateOf(false) }
    val (enableHaptics, onEnableHapticsChange) = rememberPreference(
        pushkar.chorus.music.constants.EnableHapticsKey,
        defaultValue = false
    )
    val (selectedThemeColorInt) = rememberPreference(
        SelectedThemeColorKey,
        defaultValue = DefaultThemeColor.toArgb()
    )

    val isUsingCustomColor = selectedThemeColorInt != DefaultThemeColor.toArgb()
    val coroutineScope = rememberCoroutineScope()

    val (defaultOpenTab, onDefaultOpenTabChange) = rememberEnumPreference(
        DefaultOpenTabKey,
        defaultValue = NavigationTab.HOME
    )
    val (gridItemSize, onGridItemSizeChange) = rememberEnumPreference(
        GridItemsSizeKey,
        defaultValue = GridItemSize.SMALL
    )
    val (moodCardStyle, onMoodCardStyleChange) = rememberEnumPreference(
        pushkar.chorus.music.constants.MoodCardStyleKey,
        defaultValue = pushkar.chorus.music.constants.MoodCardStyle.DIAGONAL_SILK,
    )

    val context = activity as Context
    val sharedPreferences = remember { context.getSharedPreferences("chorusmusic_settings", Context.MODE_PRIVATE) }
    val prefDensityScale = remember(sharedPreferences) {
        sharedPreferences.getFloat("density_scale_factor", 1.0f)
    }
    val (densityScale, setDensityScale) = rememberPreference(DensityScaleKey, defaultValue = prefDensityScale)
    var showRestartDialog by rememberSaveable { mutableStateOf(false) }
    var showDensityScaleDialog by rememberSaveable { mutableStateOf(false) }

    val onDensityScaleChange: (Float) -> Unit = { newScale ->
        setDensityScale(newScale)

        sharedPreferences.edit {
            putFloat("density_scale_factor", newScale)
        }
        showRestartDialog = true
    }

    val (swipeToSong, onSwipeToSongChange) = rememberPreference(
        SwipeToSongKey,
        defaultValue = true
    )
    val (collapseNavBarOnScroll, onCollapseNavBarOnScrollChange) = rememberPreference(
        pushkar.chorus.music.constants.CollapseNavBarOnScrollKey,
        defaultValue = true,
    )

    val (swipeToRemoveSong, onSwipeToRemoveSongChange) = rememberPreference(
        SwipeToRemoveSongKey,
        defaultValue = false
    )

    val (showLikedPlaylist, onShowLikedPlaylistChange) = rememberPreference(
        ShowLikedPlaylistKey,
        defaultValue = true
    )
    val (showDownloadedPlaylist, onShowDownloadedPlaylistChange) = rememberPreference(
        ShowDownloadedPlaylistKey,
        defaultValue = true
    )
    val (showExportedPlaylist, onShowExportedPlaylistChange) = rememberPreference(
        ShowExportedPlaylistKey,
        defaultValue = true
    )
    val (showTopPlaylist, onShowTopPlaylistChange) = rememberPreference(
        ShowTopPlaylistKey,
        defaultValue = true
    )
    val (showCachedPlaylist, onShowCachedPlaylistChange) = rememberPreference(
        ShowCachedPlaylistKey,
        defaultValue = true
    )

    val (defaultChip, onDefaultChipChange) = rememberEnumPreference(
        key = ChipSortTypeKey,
        defaultValue = LibraryFilter.LIBRARY
    )

    if (showSliderOptionDialog && !MaterialTheme.isNothingTheme) {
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
            LaunchedEffect(Unit) {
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
                    .verticalScroll(androidx.compose.foundation.rememberScrollState()),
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
                                            val previewSliderState = remember {
                                                androidx.compose.material3.SliderState(
                                                    value = previewProgress,
                                                    trackRange = 0f..1f,
                                                )
                                            }
                                            previewSliderState.value = previewProgress
                                            androidx.compose.material3.Slider(
                                                state = previewSliderState,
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
                                            val previewSliderState = remember {
                                                androidx.compose.material3.SliderState(
                                                    value = previewProgress,
                                                    trackRange = 0f..1f,
                                                )
                                            }
                                            previewSliderState.value = previewProgress
                                            androidx.compose.material3.Slider(
                                                state = previewSliderState,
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

    var showDefaultOpenTabDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showDefaultOpenTabDialog) {
        EnumDialog(
            onDismiss = { showDefaultOpenTabDialog = false },
            onSelect = {
                onDefaultOpenTabChange(it)
                showDefaultOpenTabDialog = false
            },
            title = stringResource(R.string.default_open_tab),
            current = defaultOpenTab,
            values = NavigationTab.values().toList(),
            valueText = {
                when (it) {
                    NavigationTab.HOME -> stringResource(R.string.home)
                    NavigationTab.EXPLORE -> stringResource(R.string.tab_explore)
                    NavigationTab.SEARCH -> stringResource(R.string.search)
                    NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                }
            }
        )
    }

    var showDefaultChipDialog by rememberSaveable {
        mutableStateOf(false)
    }

    val (ambientLayoutStyle, onAmbientLayoutStyleChange) = rememberEnumPreference(
        AmbientLayoutStyleKey,
        defaultValue = AmbientLayoutStyle.CARD,
    )
    var showAmbientLayoutDialog by rememberSaveable {
        mutableStateOf(false)
    }
    if (showAmbientLayoutDialog && !MaterialTheme.isNothingTheme) {
        EnumDialog(
            onDismiss = { showAmbientLayoutDialog = false },
            onSelect = {
                onAmbientLayoutStyleChange(it)
                showAmbientLayoutDialog = false
            },
            title = "Ambient mode layout",
            current = ambientLayoutStyle,
            values = AmbientLayoutStyle.entries,
            valueText = {
                when (it) {
                    AmbientLayoutStyle.CARD -> "Card"
                    AmbientLayoutStyle.IMMERSIVE -> "Ambient (Immersive + Lyrics)"
                }
            },
        )
    }

    val (motionArtEnabled, onMotionArtEnabledChange) = rememberPreference(
        MotionArtEnabledKey,
        defaultValue = false,
    )
    val (canvasSource, onMotionArtSourceChange) = rememberEnumPreference(
        MotionArtSourceKey,
        defaultValue = MotionArtSource.AUTO,
    )
    var showMotionArtSourceDialog by rememberSaveable {
        mutableStateOf(false)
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

    if (showDefaultChipDialog) {
        EnumDialog(
            onDismiss = { showDefaultChipDialog = false },
            onSelect = {
                onDefaultChipChange(it)
                showDefaultChipDialog = false
            },
            title = stringResource(R.string.default_lib_chips),
            current = defaultChip,
            values = LibraryFilter.values().toList(),
            valueText = {
                when (it) {
                    LibraryFilter.SONGS -> stringResource(R.string.songs)
                    LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                    LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                    LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                    LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                    LibraryFilter.LOCAL -> stringResource(R.string.filter_local)
                }
            }
        )
    }

    var showGridSizeDialog by rememberSaveable {
        mutableStateOf(false)
    }

    if (showGridSizeDialog) {
        EnumDialog(
            onDismiss = { showGridSizeDialog = false },
            onSelect = {
                onGridItemSizeChange(it)
                showGridSizeDialog = false
            },
            title = stringResource(R.string.grid_cell_size),
            current = gridItemSize,
            values = GridItemSize.values().toList(),
            valueText = {
                when (it) {
                    GridItemSize.BIG -> stringResource(R.string.big)
                    GridItemSize.SMALL -> stringResource(R.string.small)
                }
            }
        )
    }

    if (showRestartDialog) {
        DefaultDialog(
            onDismiss = { showRestartDialog = false },
            buttons = {
                TextButton(
                    onClick = { showRestartDialog = false }
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showRestartDialog = false
                        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        }
                        context.startActivity(intent)
                        Runtime.getRuntime().exit(0)
                    }
                ) {
                    Text(text = stringResource(R.string.restart))
                }
            }
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Text(
                    text = stringResource(R.string.restart_required),
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = stringResource(R.string.density_restart_message),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }

    if (showDensityScaleDialog) {
        DefaultDialog(
            onDismiss = { showDensityScaleDialog = false },
            buttons = {
                TextButton(
                    onClick = { showDensityScaleDialog = false }
                ) {
                    Text(text = stringResource(android.R.string.cancel))
                }
            }
        ) {
            Column {
                DensityScale.entries.forEach { scale ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onDensityScaleChange(scale.value)
                                showDensityScaleDialog = false
                            }
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = scale.label,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (densityScale == scale.value) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                    }
                }
            }
        }
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Horizontal
                )
            )
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(
            Modifier.windowInsetsPadding(
                LocalPlayerAwareWindowInsets.current.only(
                    WindowInsetsSides.Top
                )
            )
        )
        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.theme),
            items = buildList {

                add(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.theme)),
                        icon = painterResource(R.drawable.palette),
                        title = { Text(stringResource(R.string.theme)) },
                        description = { Text(stringResource(R.string.theme_desc)) },
                        onClick = { navController.navigate("settings/appearance/theme") }
                    )
                )

                if (!MaterialTheme.isNothingTheme) {
                    add(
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
                        )
                    )
                }

            }
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.player),
            items = listOfNotNull(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.player)),
                    icon = painterResource(R.drawable.play),
                    title = { Text(stringResource(R.string.player)) },
                    description = {
                        Text(stringResource(R.string.player_appearance_desc))
                    },
                    onClick = { navController.navigate("settings/appearance/player") }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Motion Art"),
                    icon = painterResource(R.drawable.slow_motion_video),
                    title = { Text("Motion Art") },
                    description = { Text("Show animated Motion Art on player and album screens") },
                    trailingContent = {
                        Switch(
                            checked = motionArtEnabled,
                            onCheckedChange = onMotionArtEnabledChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (motionArtEnabled) R.drawable.check else R.drawable.close,
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize),
                                )
                            },
                        )
                    },
                    onClick = { onMotionArtEnabledChange(!motionArtEnabled) },
                ),
                if (motionArtEnabled) {
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == stringResource(R.string.canvas_source)),
                        icon = painterResource(R.drawable.palette),
                        title = { Text(stringResource(R.string.canvas_source)) },
                        description = {
                            Text(
                                when (canvasSource) {
                                    MotionArtSource.AUTO -> stringResource(R.string.canvas_source_auto)
                                    MotionArtSource.APPLE_MUSIC -> stringResource(R.string.canvas_source_apple)
                                    MotionArtSource.SPOTIFY -> stringResource(R.string.canvas_source_spotify)
                                    else -> stringResource(R.string.canvas_source_auto)
                                }
                            )
                        },
                        onClick = { showMotionArtSourceDialog = true },
                    )
                } else null,
            )
        )

        if (!MaterialTheme.isNothingTheme) {
            Spacer(modifier = Modifier.height(27.dp))

            Material3SettingsGroup(
                scrollState = scrollState,
                title = "Ambient Mode",
                items = listOf(
                    Material3SettingsItem(
                        isHighlighted = (highlightKey == "Ambient mode layout"),
                        icon = painterResource(R.drawable.fullscreen),
                        title = { Text("Layout") },
                        description = {
                            Text(
                                when (ambientLayoutStyle) {
                                    AmbientLayoutStyle.CARD -> "Card"
                                    AmbientLayoutStyle.IMMERSIVE -> "Ambient (Immersive + Lyrics)"
                                }
                            )
                        },
                        onClick = { showAmbientLayoutDialog = true },
                    ),
                )
            )
        }

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.misc),
            items = listOf(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.default_open_tab)),
                    icon = painterResource(R.drawable.nav_bar),
                    title = { Text(stringResource(R.string.default_open_tab)) },
                    description = {
                        Text(
                            when (defaultOpenTab) {
                                NavigationTab.HOME -> stringResource(R.string.home)
                                NavigationTab.EXPLORE -> stringResource(R.string.tab_explore)
                                NavigationTab.SEARCH -> stringResource(R.string.search)
                                NavigationTab.LIBRARY -> stringResource(R.string.filter_library)
                            }
                        )
                    },
                    onClick = { showDefaultOpenTabDialog = true }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.default_lib_chips)),
                    icon = painterResource(R.drawable.tab),
                    title = { Text(stringResource(R.string.default_lib_chips)) },
                    description = {
                        Text(
                            when (defaultChip) {
                                LibraryFilter.SONGS -> stringResource(R.string.songs)
                                LibraryFilter.ARTISTS -> stringResource(R.string.artists)
                                LibraryFilter.ALBUMS -> stringResource(R.string.albums)
                                LibraryFilter.PLAYLISTS -> stringResource(R.string.playlists)
                                LibraryFilter.LIBRARY -> stringResource(R.string.filter_library)
                                LibraryFilter.LOCAL -> stringResource(R.string.filter_local)
                            }
                        )
                    },
                    onClick = { showDefaultChipDialog = true }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.swipe_song_to_add)),
                    icon = painterResource(R.drawable.swipe),
                    title = { Text(stringResource(R.string.swipe_song_to_add)) },
                    trailingContent = {
                        Switch(
                            checked = swipeToSong,
                            onCheckedChange = onSwipeToSongChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (swipeToSong) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onSwipeToSongChange(!swipeToSong) }
                ),
                Material3SettingsItem(
                    icon = painterResource(R.drawable.tab),
                    title = { Text("Collapse nav bar on scroll") },
                    description = { Text("Smoothly hide the bottom navigation bar while scrolling down") },
                    trailingContent = {
                        Switch(
                            checked = collapseNavBarOnScroll,
                            onCheckedChange = onCollapseNavBarOnScrollChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (collapseNavBarOnScroll) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onCollapseNavBarOnScrollChange(!collapseNavBarOnScroll) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.enable_haptics)),
                    icon = painterResource(R.drawable.vibration),
                    title = { Text(stringResource(R.string.enable_haptics)) },
                    description = { Text(stringResource(R.string.enable_haptics_desc)) },
                    trailingContent = {
                        Switch(
                            checked = enableHaptics,
                            onCheckedChange = onEnableHapticsChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (enableHaptics) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onEnableHapticsChange(!enableHaptics) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.swipe_song_to_remove)),
                    icon = painterResource(R.drawable.swipe),
                    title = { Text(stringResource(R.string.swipe_song_to_remove)) },
                    trailingContent = {
                        Switch(
                            checked = swipeToRemoveSong,
                            onCheckedChange = onSwipeToRemoveSongChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (swipeToRemoveSong) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onSwipeToRemoveSongChange(!swipeToRemoveSong) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.grid_cell_size)),
                    icon = painterResource(R.drawable.grid_view),
                    title = { Text(stringResource(R.string.grid_cell_size)) },
                    description = {
                        Text(
                            when (gridItemSize) {
                                GridItemSize.BIG -> stringResource(R.string.big)
                                GridItemSize.SMALL -> stringResource(R.string.small)
                            }
                        )
                    },
                    onClick = { showGridSizeDialog = true }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.display_density)),
                    icon = painterResource(R.drawable.grid_view),
                    title = { Text(stringResource(R.string.display_density)) },
                    description = {
                        Text(DensityScale.fromValue(densityScale).label)
                    },
                    onClick = { showDensityScaleDialog = true }
                )
            )
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            scrollState = scrollState,
            title = "Mood card style",
            items = listOf(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.palette),
                    title = { Text("Explore mood cards") },
                    description = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = moodCardStyle.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                pushkar.chorus.music.constants.MoodCardStyle.entries.forEach { style ->
                                    val selected = style == moodCardStyle
                                    val chipColor = if (selected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                    val contentColor = if (selected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                    androidx.compose.material3.Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = chipColor,
                                        border = if (selected) {
                                            androidx.compose.foundation.BorderStroke(
                                                1.5.dp,
                                                MaterialTheme.colorScheme.primary,
                                            )
                                        } else {
                                            null
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onMoodCardStyleChange(style) },
                                    ) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier.padding(horizontal = 4.dp),
                                        ) {
                                            Text(
                                                text = style.displayName,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                                                color = contentColor,
                                                maxLines = 2,
                                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                )
            ),
        )

        Spacer(modifier = Modifier.height(27.dp))

        Material3SettingsGroup(
            scrollState = scrollState,
            title = stringResource(R.string.auto_playlists),
            items = listOf(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.show_liked_playlist)),
                    icon = painterResource(R.drawable.favorite),
                    title = { Text(stringResource(R.string.show_liked_playlist)) },
                    trailingContent = {
                        Switch(
                            checked = showLikedPlaylist,
                            onCheckedChange = onShowLikedPlaylistChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showLikedPlaylist) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowLikedPlaylistChange(!showLikedPlaylist) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.show_downloaded_playlist)),
                    icon = painterResource(R.drawable.download),
                    title = { Text(stringResource(R.string.show_downloaded_playlist)) },
                    trailingContent = {
                        Switch(
                            checked = showDownloadedPlaylist,
                            onCheckedChange = onShowDownloadedPlaylistChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showDownloadedPlaylist) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowDownloadedPlaylistChange(!showDownloadedPlaylist) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.action_exported)),
                    icon = painterResource(R.drawable.download),
                    title = { Text(stringResource(R.string.action_exported)) },
                    trailingContent = {
                        Switch(
                            checked = showExportedPlaylist,
                            onCheckedChange = onShowExportedPlaylistChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showExportedPlaylist) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowExportedPlaylistChange(!showExportedPlaylist) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.show_top_playlist)),
                    icon = painterResource(R.drawable.trending_up),
                    title = { Text(stringResource(R.string.show_top_playlist)) },
                    trailingContent = {
                        Switch(
                            checked = showTopPlaylist,
                            onCheckedChange = onShowTopPlaylistChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showTopPlaylist) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowTopPlaylistChange(!showTopPlaylist) }
                ),
                Material3SettingsItem(
                    isHighlighted = (highlightKey == stringResource(R.string.show_cached_playlist)),
                    icon = painterResource(R.drawable.offline),
                    title = { Text(stringResource(R.string.show_cached_playlist)) },
                    trailingContent = {
                        Switch(
                            checked = showCachedPlaylist,
                            onCheckedChange = onShowCachedPlaylistChange,
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (showCachedPlaylist) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = { onShowCachedPlaylistChange(!showCachedPlaylist) }
                )
            )
        )
        Spacer(modifier = Modifier.height(16.dp))

        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    androidx.compose.material3.CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = stringResource(R.string.appearance),
            )
        },
        navigationIcon = {
            pushkar.chorus.music.ui.component.TopBarBackButton(navController)
        },
        actions = {},
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            scrolledContainerColor = androidx.compose.ui.graphics.Color.Transparent,
        )
    )
    }
}

enum class DarkMode {
    ON,
    OFF,
    AUTO,
}

enum class NavigationTab {
    HOME,
    EXPLORE,
    SEARCH,
    LIBRARY,
}

enum class LyricsPosition {
    LEFT,
    CENTER,
    RIGHT,
}

enum class PlayerTextAlignment {
    SIDED,
    CENTER,
}
