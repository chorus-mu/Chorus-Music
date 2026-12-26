package pushkar.chorus.music.ui.screens.settings

import pushkar.chorus.music.ui.component.ChorusSlider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import pushkar.chorus.music.ml.StemSeparatorEngine
import pushkar.chorus.music.ui.screens.equalizer.EQViewModel
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.component.TopBarIconButton
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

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

    var showSaveDialog by remember { mutableStateOf(false) }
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

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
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
                                    (!preset.reverb.enabled || settings.reverb.preset == preset.reverb.preset)
                                FilterChip(
                                    selected = isMatch,
                                    onClick = { applySettings(preset.copy(
                                        spatial8dEnabled = settings.spatial8dEnabled,
                                        spatial8dSpeed = settings.spatial8dSpeed,
                                        spatial8dDepth = settings.spatial8dDepth,
                                        stereoWidener = settings.stereoWidener,
                                    )) },
                                    label = { Text(EffectPresets.labelFor(id)) },
                                )
                            }
                            val flatPreset = DspPresets.FLAT
                            val isDspFlat = !settings.stereoWidener && !settings.reverb.enabled
                            FilterChip(
                                selected = isDspFlat,
                                onClick = {
                                    eqViewModel.applyDspConfig(flatPreset)
                                    applySettings(
                                        settings.copy(
                                            stereoWidener = flatPreset.stereoWidth > 1.0f,
                                            reverb = settings.reverb.copy(
                                                enabled = flatPreset.reverbWetMix > 0f,
                                                wet = (flatPreset.reverbWetMix * 100f).roundToInt(),
                                            ),
                                        ),
                                    )
                                },
                                label = { Text("DSP Flat") },
                            )
                            val bassBoostPreset = DspPresets.BASS_BOOST
                            FilterChip(
                                selected = false,
                                onClick = {
                                    eqViewModel.applyDspConfig(bassBoostPreset)
                                    applySettings(
                                        settings.copy(
                                            stereoWidener = bassBoostPreset.stereoWidth > 1.0f,
                                            reverb = settings.reverb.copy(
                                                enabled = bassBoostPreset.reverbWetMix > 0f,
                                                wet = (bassBoostPreset.reverbWetMix * 100f).roundToInt(),
                                            ),
                                        ),
                                    )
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
                                    applySettings(
                                        settings.copy(
                                            stereoWidener = spatialWidePreset.stereoWidth > 1.0f,
                                            reverb = EffectPresets.withRoom(settings.reverb, 3).copy(
                                                enabled = spatialWidePreset.reverbWetMix > 0f,
                                                wet = spatialWideWet,
                                            ),
                                        ),
                                    )
                                },
                                label = { Text("Spatial Wide") },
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
                    TextButton(onClick = { applySettings(AudioEffectSettings()) }) {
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
