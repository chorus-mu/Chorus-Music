package pushkar.chorus.music.ui.screens.settings

import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.util.UnstableApi
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.dsp.DspPresets
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.eq.AudioEffectSettings
import pushkar.chorus.music.eq.AudioLabController
import pushkar.chorus.music.eq.EffectPresets
import pushkar.chorus.music.eq.SystemSpatializerState
import pushkar.chorus.music.eq.audio.Spatial360Telemetry
import pushkar.chorus.music.eq.rememberSystemSpatializerState
import pushkar.chorus.music.ml.StemSeparatorEngine
import pushkar.chorus.music.ui.screens.equalizer.EQViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.component.TopBarIconButton
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AudioLabScreen(
    navController: NavController,
    eqViewModel: EQViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current
    val settings by AudioLabController.settings.collectAsState()
    val customPresets by AudioLabController.customPresets.collectAsState()
    val osSpatializer = rememberSystemSpatializerState(context)

    var showSaveDialog by remember { mutableStateOf(false) }
    var activeDspChip by remember { mutableStateOf<String?>(null) }
    val coroutineScope = rememberCoroutineScope()
    var stemModelDownloaded by remember { mutableStateOf(StemSeparatorEngine.isModelDownloaded(context.filesDir)) }
    var stemDownloading by remember { mutableStateOf(false) }
    var stemProgress by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        AudioLabController.load(context)
    }

    fun applySettings(next: AudioEffectSettings) {
        AudioLabController.update(context, next)
        playerConnection?.player?.let { player ->
            val pitchRatio = 2.0.pow(next.semitones / 12.0).toFloat()
            player.playbackParameters = PlaybackParameters(next.speed.coerceIn(0.5f, 2.0f), pitchRatio)
        }
    }

    val anyActive = settings.reverb.enabled ||
        settings.spatial360.enabled ||
        settings.spatial8dEnabled ||
        settings.stereoWidener ||
        settings.speed != 1.0f ||
        settings.semitones != 0

    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()

    val hazeState = remember { HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(modifier = Modifier.fillMaxSize().background(pushkar.chorus.music.ui.theme.pageContainerColor())) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().hazeSource(hazeState),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + AppBarHeight + 8.dp,
                bottom = bottomInset + 28.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(0.dp),
        ) {
            item(key = "presets") {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Sound Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            TextButton(onClick = { showSaveDialog = true }) {
                                Text("Save current")
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EffectPresets.BUILTIN.forEach { (id, preset) ->
                                val isMatch = settings.speed == preset.speed &&
                                    settings.semitones == preset.semitones &&
                                    settings.reverb.enabled == preset.reverb.enabled &&
                                    (!preset.reverb.enabled || (
                                        settings.reverb.preset == preset.reverb.preset &&
                                            settings.reverb.wet == preset.reverb.wet
                                    ))
                                FilterChip(
                                    selected = isMatch,
                                    onClick = {
                                        if (id == "original") {
                                            applySettings(AudioEffectSettings())
                                            eqViewModel.applyDspConfig(DspPresets.FLAT)
                                        } else {
                                            applySettings(
                                                preset.copy(
                                                    spatial8dEnabled = settings.spatial8dEnabled,
                                                    spatial8dSpeed = settings.spatial8dSpeed,
                                                    spatial8dDepth = settings.spatial8dDepth,
                                                    stereoWidener = settings.stereoWidener,
                                                    stereoWidth = settings.stereoWidth,
                                                    spatial360 = settings.spatial360,
                                                ),
                                            )
                                        }
                                    },
                                    label = { Text(EffectPresets.labelFor(id)) },
                                )
                            }
                            val flatPreset = DspPresets.FLAT
                            val isDspFlat = !settings.stereoWidener &&
                                !settings.reverb.enabled &&
                                !settings.spatial8dEnabled &&
                                !settings.spatial360.enabled &&
                                activeDspChip != "bass_boost"
                            FilterChip(
                                selected = isDspFlat,
                                onClick = {
                                    activeDspChip = "flat"
                                    eqViewModel.applyDspConfig(flatPreset)
                                    applySettings(
                                        settings.copy(
                                            stereoWidener = false,
                                            stereoWidth = 1.35f,
                                            spatial8dEnabled = false,
                                            spatial360 = settings.spatial360.copy(enabled = false),
                                            reverb = settings.reverb.copy(
                                                enabled = false,
                                                wet = (flatPreset.reverbWetMix * 100f).roundToInt(),
                                            ),
                                        ),
                                    )
                                },
                                label = { Text("DSP Flat") },
                            )
                            val bassBoostPreset = DspPresets.BASS_BOOST
                            val isBassBoost = activeDspChip == "bass_boost"
                            FilterChip(
                                selected = isBassBoost,
                                onClick = {
                                    activeDspChip = "bass_boost"
                                    eqViewModel.applyDspConfig(bassBoostPreset)
                                },
                                label = { Text("Bass Boost") },
                            )
                            val spatialWidePreset = DspPresets.SPATIAL_WIDE
                            val spatialWideWet = (spatialWidePreset.reverbWetMix * 100f).roundToInt()
                            val isSpatialWide = settings.stereoWidener &&
                                settings.reverb.enabled &&
                                settings.reverb.wet == spatialWideWet
                            FilterChip(
                                selected = isSpatialWide,
                                onClick = {
                                    activeDspChip = "spatial_wide"
                                    applySettings(
                                        settings.copy(
                                            stereoWidener = spatialWidePreset.stereoWidth > 1.0f,
                                            stereoWidth = spatialWidePreset.stereoWidth,
                                            reverb = EffectPresets.withRoom(settings.reverb, 3).copy(
                                                enabled = spatialWidePreset.reverbWetMix > 0f,
                                                wet = spatialWideWet,
                                            ),
                                        ),
                                    )
                                },
                                label = { Text("Wide + Reverb") },
                            )
                            FilterChip(
                                selected = settings.stereoWidener,
                                onClick = {
                                    if (activeDspChip == "flat") activeDspChip = null
                                    applySettings(settings.copy(stereoWidener = !settings.stereoWidener))
                                },
                                label = { Text("Stereo Widener") },
                            )
                            FilterChip(
                                selected = settings.spatial8dEnabled,
                                onClick = {
                                    if (activeDspChip == "flat") activeDspChip = null
                                    applySettings(settings.copy(spatial8dEnabled = !settings.spatial8dEnabled))
                                },
                                label = { Text("8D Orbit") },
                            )
                            FilterChip(
                                selected = settings.spatial360.enabled,
                                onClick = {
                                    if (activeDspChip == "flat") activeDspChip = null
                                    applySettings(
                                        settings.copy(
                                            spatial360 = settings.spatial360.copy(enabled = !settings.spatial360.enabled),
                                        ),
                                    )
                                },
                                label = { Text("Spatial 360") },
                            )
                            customPresets.forEach { saved ->
                                FilterChip(
                                    selected = false,
                                    onClick = { applySettings(saved.settings) },
                                    label = { Text(saved.name) },
                                )
                            }
                        }
                    }
                }
            }

            item(key = "intro") {
                Text(
                    text = "SIGNAL PATH",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                )
            }

            item(key = "stage_source") {
                SignalNodeCard(
                    icon = Icons.Rounded.MusicNote,
                    title = "Audio Source",
                    subtitle = "Media3 ExoPlayer · Single shared pipeline",
                    active = true,
                    badge = "PCM",
                )
                SignalConnector(active = true)
            }

            item(key = "stage_eq") {
                SignalNodeCard(
                    icon = Icons.Rounded.Tune,
                    title = "3 / 5-Band Equalizer",
                    subtitle = "App EQ with anti-clipping or System EQ",
                    active = true,
                    trailing = {
                        TextButton(onClick = { navController.navigate("settings/equalizer") }) {
                            Text("Open")
                        }
                    },
                )
                SignalConnector(active = settings.speed != 1.0f || settings.semitones != 0)
            }
            item(key = "stage_tempo") {
                val active = settings.speed != 1.0f || settings.semitones != 0
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            NodeIcon(Icons.Rounded.Speed, active = active)
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Tempo & Pitch", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "${String.format(Locale.US, "%.2f", settings.speed)}x · ${if (settings.semitones >= 0) "+" else ""}${settings.semitones} st",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        LabeledSlider(
                            label = "Speed",
                            valueText = "${String.format(Locale.US, "%.2f", settings.speed)}x",
                            value = settings.speed,
                            valueRange = 0.5f..2.0f,
                            onValueChange = { v ->
                                val snapped = (v * 20f).roundToInt() / 20f
                                applySettings(settings.copy(speed = snapped))
                            },
                        )
                        LabeledSlider(
                            label = "Pitch",
                            valueText = "${if (settings.semitones >= 0) "+" else ""}${settings.semitones} semitones",
                            value = settings.semitones.toFloat(),
                            valueRange = -12f..12f,
                            onValueChange = { v ->
                                applySettings(settings.copy(semitones = v.roundToInt()))
                            },
                        )
                    }
                }
                SignalConnector(active = settings.reverb.enabled)
            }
            item(key = "stage_reverb") {
                val r = settings.reverb
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (r.enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (r.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NodeIcon(Icons.Rounded.GraphicEq, active = r.enabled)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Studio Reverb", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = if (!r.enabled) "Bypassed" else EffectPresets.ROOMS.firstOrNull { it.id == r.preset }?.label ?: "Room",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = r.enabled,
                                onCheckedChange = { applySettings(settings.copy(reverb = r.copy(enabled = it))) },
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EffectPresets.ROOMS.forEach { room ->
                                FilterChip(
                                    selected = r.enabled && r.preset == room.id,
                                    onClick = { applySettings(settings.copy(reverb = EffectPresets.withRoom(r, room.id))) },
                                    label = { Text(room.label) },
                                )
                            }
                        }
                        AnimatedVisibility(visible = r.enabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                LabeledSlider("Dry", "${r.dry}%", r.dry / 100f) {
                                    applySettings(settings.copy(reverb = r.copy(dry = (it * 100).roundToInt())))
                                }
                                LabeledSlider("Wet mix", "${r.wet}%", r.wet / 100f) {
                                    applySettings(settings.copy(reverb = r.copy(wet = (it * 100).roundToInt())))
                                }
                                LabeledSlider("Decay", "${String.format(Locale.US, "%.1f", r.decay)} s", r.decay, 0.1f..10f) {
                                    applySettings(settings.copy(reverb = r.copy(decay = it)))
                                }
                                LabeledSlider("Pre-delay", "${r.preDelay} ms", r.preDelay.toFloat(), 0f..200f) {
                                    applySettings(settings.copy(reverb = r.copy(preDelay = it.roundToInt())))
                                }
                                LabeledSlider("Damping", "${r.damping} Hz", r.damping.toFloat(), 500f..20000f) {
                                    applySettings(settings.copy(reverb = r.copy(damping = it.roundToInt())))
                                }
                                LabeledSlider("Reflections", "${r.reflections}%", r.reflections / 100f) {
                                    applySettings(settings.copy(reverb = r.copy(reflections = (it * 100).roundToInt())))
                                }
                            }
                        }
                    }
                }
                SignalConnector(active = settings.spatial360.enabled)
            }

            item(key = "stage_360") {
                val s360 = settings.spatial360
                val isNothing = MaterialTheme.isNothingTheme
                val nothingTokens = MaterialTheme.nothing
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isNothing) {
                            if (s360.enabled) nothingTokens.surface2 else nothingTokens.surface1
                        } else if (s360.enabled) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                    ),
                    border = BorderStroke(
                        if (isNothing) nothingTokens.borderWidth else 1.dp,
                        if (isNothing) {
                            if (s360.enabled) NothingRed else nothingTokens.border
                        } else if (s360.enabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NodeIcon(painterResource(R.drawable.ic_chorus_360), active = s360.enabled)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Chorus 360 Spatial",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = if (s360.enabled) {
                                        val modeTag = if (AudioLabController.getSpatial360Telemetry().objectModeActive) {
                                            "HRTF + 4-Stem Objects"
                                        } else {
                                            "HRTF Real-Time"
                                        }
                                        "${EffectPresets.spatial360Label(s360.mode)} · $modeTag · ${EffectPresets.earProfileLabel(s360.earProfile)} ear fit"
                                    } else {
                                        "Spherical headphone soundstage (off)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = s360.enabled,
                                onCheckedChange = {
                                    applySettings(settings.copy(spatial360 = s360.copy(enabled = it)))
                                },
                            )
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            EffectPresets.SPATIAL_360_MODES.forEach { mode ->
                                FilterChip(
                                    selected = s360.enabled && s360.mode == mode.id,
                                    onClick = {
                                        applySettings(
                                            settings.copy(
                                                spatial360 = EffectPresets.withSpatial360Mode(s360, mode.id),
                                            ),
                                        )
                                    },
                                    label = { Text(mode.label) },
                                )
                            }
                        }

                        AnimatedVisibility(visible = s360.enabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Spatial360StagePreview(
                                    width = s360.width,
                                    elevation = s360.elevation,
                                    vocalFocus = s360.vocalFocus,
                                    earProfile = s360.earProfile,
                                    accentColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary,
                                    onSurfaceColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                )

                                Text(
                                    text = "EAR PROFILE (HRTF FIT)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    EffectPresets.EAR_PROFILES.forEach { (id, label) ->
                                        FilterChip(
                                            selected = s360.earProfile == id,
                                            onClick = {
                                                applySettings(
                                                    settings.copy(
                                                        spatial360 = s360.copy(earProfile = id),
                                                    ),
                                                )
                                            },
                                            label = { Text(label) },
                                        )
                                    }
                                }

                                LabeledSlider(
                                    label = "Spatial width",
                                    valueText = "${(s360.width * 100f).roundToInt()}%",
                                    value = s360.width,
                                    onValueChange = {
                                        applySettings(settings.copy(spatial360 = s360.copy(width = it)))
                                    },
                                )
                                LabeledSlider(
                                    label = "Elevation / Air",
                                    valueText = "${(s360.elevation * 100f).roundToInt()}%",
                                    value = s360.elevation,
                                    onValueChange = {
                                        applySettings(settings.copy(spatial360 = s360.copy(elevation = it)))
                                    },
                                )
                                LabeledSlider(
                                    label = "Vocal focus",
                                    valueText = "${(s360.vocalFocus * 100f).roundToInt()}%",
                                    value = s360.vocalFocus,
                                    onValueChange = {
                                        applySettings(settings.copy(spatial360 = s360.copy(vocalFocus = it)))
                                    },
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Gentle head drift",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "Subtle front-stage sway without 8D spin",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = s360.headDrift,
                                        onCheckedChange = {
                                            applySettings(settings.copy(spatial360 = s360.copy(headDrift = it)))
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                SignalConnector(active = settings.spatial8dEnabled)
            }
            item(key = "stage_8d") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (settings.spatial8dEnabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (settings.spatial8dEnabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    ),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            NodeIcon(Icons.Rounded.SurroundSound, active = settings.spatial8dEnabled)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Spatial 8D Orbit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Smooth binaural pan rotation for headphones",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = settings.spatial8dEnabled,
                                onCheckedChange = { applySettings(settings.copy(spatial8dEnabled = it)) },
                            )
                        }
                        AnimatedVisibility(visible = settings.spatial8dEnabled) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                LabeledSlider(
                                    label = "Orbit speed",
                                    valueText = String.format(Locale.US, "%.2f Hz", settings.spatial8dSpeed),
                                    value = settings.spatial8dSpeed,
                                    valueRange = 0.04f..0.40f,
                                    onValueChange = { applySettings(settings.copy(spatial8dSpeed = it)) },
                                )
                                LabeledSlider(
                                    label = "Orbit depth",
                                    valueText = "${(settings.spatial8dDepth * 100).roundToInt()}%",
                                    value = settings.spatial8dDepth,
                                    onValueChange = { applySettings(settings.copy(spatial8dDepth = it)) },
                                )
                            }
                        }
                    }
                }
                SignalConnector(active = settings.stereoWidener)
            }

            item(key = "stage_widener") {
                SignalNodeCard(
                    icon = Icons.Rounded.Headphones,
                    title = "Stereo Widener",
                    subtitle = if (settings.stereoWidener) "Expanded soundstage active" else "Bypassed",
                    active = settings.stereoWidener,
                    trailing = {
                        Switch(
                            checked = settings.stereoWidener,
                            onCheckedChange = { applySettings(settings.copy(stereoWidener = it)) },
                        )
                    },
                )
            }

            item(key = "os_spatializer") {
                Spacer(modifier = Modifier.height(14.dp))
                SystemSpatializerCard(
                    state = osSpatializer,
                    onOpenSoundSettings = {
                        try {
                            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                        } catch (_: Throwable) {
                        }
                    },
                )
            }

            item(key = "stem_model") {
                Spacer(modifier = Modifier.height(14.dp))
                SignalNodeCard(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Stem Separation Model (SCNet)",
                    subtitle = when {
                        stemDownloading -> "Downloading… ${(stemProgress * 100f).roundToInt()}%"
                        stemModelDownloaded -> "Downloaded · Ready for local stem separation"
                        else -> "On-demand ONNX model (~26 MB)"
                    },
                    active = stemModelDownloaded,
                    trailing = {
                        when {
                            stemDownloading -> {
                                TextButton(onClick = {}, enabled = false) {
                                    Text("${(stemProgress * 100f).roundToInt()}%")
                                }
                            }
                            stemModelDownloaded -> {
                                TextButton(
                                    onClick = {
                                        StemSeparatorEngine.deleteModel(context.filesDir)
                                        stemModelDownloaded = false
                                    },
                                ) {
                                    Text("Delete")
                                }
                            }
                            else -> {
                                TextButton(
                                    onClick = {
                                        stemDownloading = true
                                        stemProgress = 0f
                                        coroutineScope.launch {
                                            val ok = StemSeparatorEngine.downloadModel(context.filesDir) { p ->
                                                stemProgress = p
                                            }
                                            stemDownloading = false
                                            stemModelDownloaded = ok && StemSeparatorEngine.isModelDownloaded(context.filesDir)
                                        }
                                    },
                                ) {
                                    Text("Download")
                                }
                            }
                        }
                    },
                )
            }
            item(key = "reset_default_footer") {
                OutlinedButton(
                    onClick = {
                        applySettings(AudioEffectSettings())
                        eqViewModel.applyDspConfig(DspPresets.FLAT)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    Text("Reset to Default")
                }
            }
        }

        TopBarHazeOverlay(hazeState = hazeState, pageColor = MaterialTheme.colorScheme.background)
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle("Audio Lab") },
            navigationIcon = {
                TopBarIconButton(onClick = { navController.navigateUp() }) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = "Back",
                        modifier = Modifier.size(20.dp),
                    )
                }
            },
            actions = {
                if (anyActive) {
                    TextButton(onClick = {
                        applySettings(AudioEffectSettings())
                        eqViewModel.applyDspConfig(DspPresets.FLAT)
                    }) {
                        Text("Reset")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Sound Preset") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset name") },
                    singleLine = true,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (name.isNotBlank()) {
                            AudioLabController.saveCustomPreset(context, name)
                            showSaveDialog = false
                        }
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SystemSpatializerCard(
    state: SystemSpatializerState,
    onOpenSoundSettings: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val active = state.isEnabled && state.isAvailable

    val statusSubtitle = when {
        !state.apiSupported -> state.immersiveLevelLabel
        !state.isHardwareSupported -> "Not supported by this device's audio HAL"
        active && state.isHeadTrackerAvailable -> "Active · Head tracking ready"
        active -> "Active · OS spatial audio on"
        state.isAvailable && !state.isEnabled -> "Available · Off in system settings"
        else -> "Connect supported headphones to activate"
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) {
                if (active) nothingTokens.surface2 else nothingTokens.surface1
            } else if (active) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.24f)
            } else {
                MaterialTheme.colorScheme.surfaceContainerLow
            },
        ),
        border = BorderStroke(
            if (isNothing) nothingTokens.borderWidth else 1.dp,
            if (isNothing) {
                if (active) NothingRed else nothingTokens.border
            } else if (active) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f)
            },
        ),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NodeIcon(painterResource(R.drawable.ic_spatial_os), active = active)
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "System Spatial Audio (OS)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = statusSubtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onOpenSoundSettings) {
                    Text("Settings")
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SpatialStatusBadge(
                    label = "Level: ${state.immersiveLevelLabel}",
                    highlighted = state.isHardwareSupported,
                )
                SpatialStatusBadge(
                    label = if (state.isEnabled) "OS: On" else "OS: Off",
                    highlighted = state.isEnabled,
                )
                SpatialStatusBadge(
                    label = if (state.isHeadTrackerAvailable) "Head Track: Ready" else "Head Track: Off",
                    highlighted = state.isHeadTrackerAvailable,
                )
                SpatialStatusBadge(
                    label = if (state.canSpatializeMultichannel) "5.1: Supported" else "5.1: No",
                    highlighted = state.canSpatializeMultichannel,
                )
            }
        }
    }
}

@Composable
private fun SpatialStatusBadge(
    label: String,
    highlighted: Boolean,
) {
    val accent = if (MaterialTheme.isNothingTheme) NothingRed else MaterialTheme.colorScheme.primary
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = if (highlighted) {
            accent.copy(alpha = 0.14f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f)
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (highlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun Spatial360StagePreview(
    width: Float,
    elevation: Float,
    vocalFocus: Float,
    earProfile: String,
    accentColor: Color,
    onSurfaceColor: Color,
) {
    // Poll real RMS telemetry from Spatial360AudioProcessor at ~30 fps while visible
    var telemetry by remember { mutableStateOf(AudioLabController.getSpatial360Telemetry()) }
    LaunchedEffect(Unit) {
        while (true) {
            telemetry = AudioLabController.getSpatial360Telemetry()
            delay(33L)
        }
    }

    val headRadiusCm = when (earProfile) {
        "small" -> 7.80f
        "wide" -> 9.80f
        else -> 8.75f
    }
    val itdMs = if (telemetry.active) telemetry.maxItdMs else ((headRadiusCm / 100f) / 343f) * ((95f * PI.toFloat() / 180f) + 0.996f) * 1000f
    val corrText = String.format(Locale.US, "%+.2f", telemetry.correlation)
    val widthLabel = when {
        telemetry.correlation < 0.35f -> "Ultra-Wide"
        telemetry.correlation < 0.70f -> "Spatial"
        else -> "Focused"
    }

    val profileRadius = when (earProfile) {
        "small" -> 0.88f
        "wide" -> 1.0f
        else -> 0.94f
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(accentColor.copy(alpha = 0.055f)),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize().padding(18.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val maxR = (size.minDimension / 2f) * profileRadius
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)

                // Concentric spherical reference rings (Outer 360°, Mid, Inner)
                drawCircle(
                    color = onSurfaceColor.copy(alpha = 0.22f),
                    radius = maxR,
                    center = center,
                    style = Stroke(width = 1.5f, pathEffect = dash),
                )
                drawCircle(
                    color = onSurfaceColor.copy(alpha = 0.14f),
                    radius = maxR * 0.68f,
                    center = center,
                    style = Stroke(width = 1.1f),
                )
                drawCircle(
                    color = onSurfaceColor.copy(alpha = 0.10f),
                    radius = maxR * 0.36f,
                    center = center,
                    style = Stroke(width = 1.0f),
                )

                // Azimuth crosshair guides
                drawLine(
                    color = onSurfaceColor.copy(alpha = 0.12f),
                    start = Offset(center.x, center.y - maxR),
                    end = Offset(center.x, center.y + maxR),
                    strokeWidth = 1f,
                )
                drawLine(
                    color = onSurfaceColor.copy(alpha = 0.12f),
                    start = Offset(center.x - maxR, center.y),
                    end = Offset(center.x + maxR, center.y),
                    strokeWidth = 1f,
                )

                // Real Height (> 5.8 kHz) atmospheric halo ring
                val hEnergy = if (telemetry.active) telemetry.height else (elevation * 0.25f)
                val haloR = maxR * (0.42f + elevation * 0.38f + hEnergy * 0.20f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = (0.06f + hEnergy * 0.22f).coerceIn(0f, 0.34f)),
                            accentColor.copy(alpha = 0.01f),
                        ),
                        center = center,
                        radius = haloR,
                    ),
                    radius = haloR,
                    center = center,
                )

                // Sub-bass center pulse (< 180 Hz)
                val bassEnergy = if (telemetry.active) telemetry.bass else 0.1f
                if (bassEnergy > 0.02f) {
                    drawCircle(
                        color = accentColor.copy(alpha = (bassEnergy * 0.28f).coerceIn(0f, 0.32f)),
                        radius = maxR * (0.14f + bassEnergy * 0.24f),
                        center = center,
                    )
                }

                // Real 7-channel virtual speaker azimuth positions (clockwise from front 0° = -90° canvas)
                val anglesDeg = floatArrayOf(0f, 35f, 95f, 140f, -140f, -95f, -35f)
                val liveLevels = floatArrayOf(
                    if (telemetry.active) telemetry.center else vocalFocus * 0.45f,
                    if (telemetry.active) telemetry.frontR else 0.35f,
                    if (telemetry.active) telemetry.sideR else width * 0.30f,
                    if (telemetry.active) telemetry.rearR else width * 0.22f,
                    if (telemetry.active) telemetry.rearL else width * 0.22f,
                    if (telemetry.active) telemetry.sideL else width * 0.30f,
                    if (telemetry.active) telemetry.frontL else 0.35f,
                )

                // Live acoustic energy polygon connecting all 7 speaker vectors
                val fieldPath = Path()
                for (i in anglesDeg.indices) {
                    val rad = Math.toRadians((anglesDeg[i] - 90f).toDouble())
                    val lvl = liveLevels[i].coerceIn(0.08f, 1f)
                    val r = maxR * (0.28f + lvl * 0.70f)
                    val px = center.x + (cos(rad) * r).toFloat()
                    val py = center.y + (sin(rad) * r).toFloat()
                    if (i == 0) fieldPath.moveTo(px, py) else fieldPath.lineTo(px, py)
                }
                fieldPath.close()

                drawPath(
                    path = fieldPath,
                    color = accentColor.copy(alpha = 0.16f),
                )
                drawPath(
                    path = fieldPath,
                    color = accentColor.copy(alpha = 0.72f),
                    style = Stroke(width = 2.0f),
                )

                // Draw speaker nodes at their real spherical-head perimeter azimuths
                for (i in anglesDeg.indices) {
                    val rad = Math.toRadians((anglesDeg[i] - 90f).toDouble())
                    val px = center.x + (cos(rad) * maxR).toFloat()
                    val py = center.y + (sin(rad) * maxR).toFloat()
                    val lvl = liveLevels[i].coerceIn(0f, 1f)

                    drawCircle(
                        color = accentColor.copy(alpha = (0.14f + lvl * 0.36f).coerceIn(0f, 0.55f)),
                        radius = 7f + lvl * 10f,
                        center = Offset(px, py),
                    )
                    drawCircle(
                        color = if (lvl > 0.12f) accentColor else onSurfaceColor.copy(alpha = 0.45f),
                        radius = 4f + lvl * 3f,
                        center = Offset(px, py),
                    )
                }

                // Listener head icon at center (circle + nose pointer facing 0° front)
                drawCircle(
                    color = onSurfaceColor.copy(alpha = 0.90f),
                    radius = 7f,
                    center = center,
                    style = Stroke(width = 2f),
                )
                drawLine(
                    color = onSurfaceColor.copy(alpha = 0.90f),
                    start = Offset(center.x, center.y - 7f),
                    end = Offset(center.x, center.y - 12f),
                    strokeWidth = 2f,
                )
            }

            // Corner HUD labels (real telemetry indicators)
            Text(
                text = if (telemetry.active) "7.1.2 LIVE" else "7.1.2 VIRTUAL",
                style = MaterialTheme.typography.labelSmall,
                color = accentColor.copy(alpha = 0.9f),
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
            Text(
                text = "0° FRONT",
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceColor.copy(alpha = 0.6f),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 6.dp),
            )
            Text(
                text = "L",
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceColor.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 10.dp),
            )
            Text(
                text = "R",
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceColor.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 10.dp),
            )
            Text(
                text = "180° REAR",
                style = MaterialTheme.typography.labelSmall,
                color = onSurfaceColor.copy(alpha = 0.5f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp),
            )
        }

        // Compact real acoustic telemetry strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SpatialTelemetryPill(
                label = "ITD",
                value = "${String.format(Locale.US, "%.2f", itdMs)} ms",
                modifier = Modifier.weight(1f),
            )
            SpatialTelemetryPill(
                label = "HEAD",
                value = "${String.format(Locale.US, "%.2f", headRadiusCm)} cm",
                modifier = Modifier.weight(1f),
            )
            SpatialTelemetryPill(
                label = "PHASE",
                value = "$widthLabel $corrText",
                modifier = Modifier.weight(1.3f),
            )
        }
    }
}

@Composable
private fun SpatialTelemetryPill(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.6f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun SignalNodeCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    active: Boolean,
    badge: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isNothing) {
                if (active) nothingTokens.surface2 else nothingTokens.surface1
            } else if (active) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(
            if (isNothing) nothingTokens.borderWidth else 1.dp,
            if (isNothing) {
                if (active) NothingRed else nothingTokens.border
            } else if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NodeIcon(icon, active = active)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (badge != null) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun NodeIcon(icon: ImageVector, active: Boolean) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun NodeIcon(painter: androidx.compose.ui.graphics.painter.Painter, active: Boolean) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(
                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                else MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painter,
            contentDescription = null,
            tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun SignalConnector(active: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(22.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .padding(start = 34.dp)
                .width(2.dp)
                .height(22.dp)
                .background(
                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                ),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    onValueChange: (Float) -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(valueText, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium)
        }
        ChorusSlider(
            value = value,
            valueRange = valueRange,
            onValueChange = onValueChange,
        )
    }
}
