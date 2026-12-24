@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.ui.screens.equalizer.axion

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.LocalPlayerConnection
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.EqBandMode
import pushkar.chorus.music.constants.EqSource
import pushkar.chorus.music.eq.EqPresets
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.ChorusSlider
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.component.TopBarIconButton
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import java.util.Locale

private fun formatDb(db: Double): String = String.format(Locale.US, "%+.1f dB", db)

/**
 * Material 3 Equalizer screen featuring:
 * - 3-Band (Low/Bass, Mid, High/Treble) and 5-Band modes via a dropdown selector
 * - Mutually exclusive App EQ vs. System EQ source switching
 * - Peak-aware anti-clipping headroom + loudness-preserving gain compensation on App EQ
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AxionEqScreen(
    onBackClick: () -> Unit,
    viewModel: AxionEqViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val playerConnection = LocalPlayerConnection.current

    val enabled by viewModel.enabled.collectAsState()
    val eqSource by viewModel.eqSource.collectAsState()
    val bandMode by viewModel.bandMode.collectAsState()
    val autoPreamp by viewModel.autoPreamp.collectAsState()
    val preampDb by viewModel.preampDb.collectAsState()
    val effectivePreampDb by viewModel.effectivePreampDb.collectAsState()
    val bandGainsDb by viewModel.bandGainsDb.collectAsState()
    val selectedPresetId by viewModel.selectedPresetId.collectAsState()
    val customProfiles by viewModel.customProfiles.collectAsState()
    val isDirty by viewModel.isDirty.collectAsState()
    val systemEqStatus by viewModel.systemEqStatus.collectAsState()

    var showSaveDialog by remember { mutableStateOf(false) }
    var bandDropdownExpanded by remember { mutableStateOf(false) }
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    val systemEqLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { }

    fun launchSystemEqPanel(explicitSessionId: Int? = null) {
        val sessionId = explicitSessionId?.takeIf { it > 0 }
            ?: systemEqStatus.audioSessionId.takeIf { it > 0 }
            ?: runCatching { playerConnection?.player?.audioSessionId }.getOrNull()?.takeIf { it > 0 }

        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
            if (sessionId != null) {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
            }
            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
        }
        if (intent.resolveActivity(context.packageManager) != null) {
            systemEqLauncher.launch(intent)
        } else {
            Toast.makeText(
                context,
                "No system equalizer app is available on this device.",
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.systemEqPanelRequests.collect { sessionId ->
            launchSystemEqPanel(sessionId)
        }
    }

    val activeSpecs = remember(bandMode) { EqPresets.specsForBandCount(bandMode.bandCount) }
    val slidersInteractive = enabled && (eqSource == EqSource.APP || systemEqStatus.hookAttached)

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Spacer(Modifier.height(statusBarTop + AppBarHeight + 8.dp))

            // Enable toggle
            Material3SettingsGroup(
                items = listOf(
                    Material3SettingsItem(
                        icon = painterResource(R.drawable.equalizer),
                        title = { Text(stringResource(R.string.eq_enable_title)) },
                        description = {
                            Text(
                                if (!enabled) {
                                    "Disabled — pure unity playback"
                                } else {
                                    "${eqSource.displayName} · ${bandMode.displayName}"
                                },
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = enabled,
                                onCheckedChange = { viewModel.setEnabled(it) },
                                thumbContent = {
                                    Icon(
                                        painter = painterResource(if (enabled) R.drawable.check else R.drawable.close),
                                        contentDescription = null,
                                        modifier = Modifier.size(SwitchDefaults.IconSize),
                                    )
                                },
                            )
                        },
                        onClick = { viewModel.setEnabled(!enabled) },
                    ),
                ),
            )

            // Mutually exclusive App EQ vs System EQ selector
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "EQ Routing (Mutually Exclusive)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        EqSource.entries.forEachIndexed { index, source ->
                            SegmentedButton(
                                selected = eqSource == source,
                                onClick = { viewModel.setEqSource(source) },
                                shape = SegmentedButtonDefaults.itemShape(
                                    index = index,
                                    count = EqSource.entries.size,
                                ),
                                enabled = enabled,
                                label = { Text(source.displayName) },
                            )
                        }
                    }
                    Text(
                        text = if (eqSource == EqSource.APP) {
                            "App EQ active: system EQ effects are detached so only Chorus DSP processes audio."
                        } else {
                            systemEqStatus.statusMessage
                                ?: "System EQ active: Chorus App EQ is bypassed; Android/OEM system EQ controls its own limiter."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (eqSource == EqSource.SYSTEM) {
                        FilledTonalButton(
                            onClick = { launchSystemEqPanel() },
                            enabled = enabled,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Open System EQ Panel")
                        }
                    }
                }
            }

            // Live EQ response curve preview
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Response Curve (${bandMode.displayName})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = if (eqSource == EqSource.APP) {
                                "Gain Comp ${formatDb(effectivePreampDb)}"
                            } else {
                                "OEM Limiter"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    EqResponseCurve(
                        gainsDb = bandGainsDb,
                        enabled = slidersInteractive,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(92.dp),
                    )
                }
            }

            // Anti-Clipping & Gain Compensation card (App EQ path)
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Anti-Clipping & Auto Gain",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = if (eqSource == EqSource.APP) {
                                    "Peak-aware limiter + perceptual makeup prevents volume drops and digital clipping."
                                } else {
                                    "Handled by your device's OEM System EQ when System EQ is selected."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = autoPreamp,
                            onCheckedChange = { viewModel.setAutoPreamp(it) },
                            enabled = enabled && eqSource == EqSource.APP,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Manual Preamp", style = MaterialTheme.typography.bodySmall)
                        Text(
                            text = formatDb(preampDb.toDouble()),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    ChorusSlider(
                        value = preampDb,
                        onValueChange = { viewModel.setPreampDb(it) },
                        valueRange = -18f..12f,
                        enabled = enabled && eqSource == EqSource.APP,
                    )
                }
            }

            // Shared Presets
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Presets", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EqPresets.ALL.forEach { preset ->
                        FilterChip(
                            selected = selectedPresetId == preset.id,
                            onClick = { viewModel.applyPreset(preset) },
                            label = { Text(preset.name) },
                            enabled = slidersInteractive,
                        )
                    }
                    customProfiles.forEach { custom ->
                        FilterChip(
                            selected = selectedPresetId == custom.id,
                            onClick = { viewModel.applyCustomProfile(custom) },
                            label = { Text(custom.name) },
                            enabled = enabled && eqSource == EqSource.APP,
                        )
                    }
                }
            }

            // 3-Band / 5-Band EQ sliders with dropdown mode selector
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            OutlinedButton(
                                onClick = { bandDropdownExpanded = true },
                                enabled = enabled,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "${bandMode.displayName} EQ",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    painter = painterResource(
                                        if (bandDropdownExpanded) R.drawable.expand_less else R.drawable.expand_more,
                                    ),
                                    contentDescription = "Select EQ bands",
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            DropdownMenu(
                                expanded = bandDropdownExpanded,
                                onDismissRequest = { bandDropdownExpanded = false },
                            ) {
                                EqBandMode.entries.forEach { mode ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = when (mode) {
                                                    EqBandMode.THREE_BAND -> "3-Band (Bass / Mid / Treble)"
                                                    EqBandMode.FIVE_BAND -> "5-Band (60 – 14k Hz)"
                                                },
                                                fontWeight = if (mode == bandMode) FontWeight.SemiBold else FontWeight.Normal,
                                            )
                                        },
                                        trailingIcon = if (mode == bandMode) {
                                            {
                                                Icon(
                                                    painter = painterResource(R.drawable.check),
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        } else {
                                            null
                                        },
                                        onClick = {
                                            bandDropdownExpanded = false
                                            viewModel.setBandMode(mode)
                                        },
                                    )
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (isDirty && eqSource == EqSource.APP) {
                                TextButton(
                                    onClick = { showSaveDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Text("Save")
                                }
                            }
                            TextButton(
                                onClick = { viewModel.reset() },
                                enabled = slidersInteractive,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                            ) {
                                Text("Reset")
                            }
                        }
                    }

                    activeSpecs.forEachIndexed { idx, spec ->
                        val db = bandGainsDb.getOrElse(idx) { 0f }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = spec.label,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.width(if (bandMode == EqBandMode.THREE_BAND) 92.dp else 56.dp),
                            )
                            ChorusSlider(
                                value = db,
                                onValueChange = { viewModel.setBandGainDb(idx, it) },
                                valueRange = -12f..12f,
                                enabled = slidersInteractive,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = String.format(Locale.US, "%+.1f", db),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(40.dp),
                            )
                        }
                    }
                }
            }

            Spacer(
                Modifier.height(
                    LocalPlayerAwareWindowInsets.current
                        .only(WindowInsetsSides.Bottom)
                        .asPaddingValues()
                        .calculateBottomPadding() + 24.dp,
                ),
            )
        }

        TopBarHazeOverlay(hazeState = hazeState, pageColor = MaterialTheme.colorScheme.background)
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle(text = stringResource(R.string.chorus_equalizer)) },
            navigationIcon = {
                TopBarIconButton(onClick = onBackClick) {
                    Icon(
                        painter = painterResource(R.drawable.arrow_back),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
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
            title = { Text("Save EQ Preset") },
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
                            viewModel.saveCustomProfile(name.trim())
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
private fun EqResponseCurve(
    gainsDb: List<Float>,
    enabled: Boolean,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val lineColor = if (enabled) {
        if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val midY = h / 2f

        // 0 dB center line + ±6 dB reference lines
        drawLine(gridColor, Offset(0f, midY), Offset(w, midY), strokeWidth = 1.5f)
        drawLine(gridColor, Offset(0f, h * 0.25f), Offset(w, h * 0.25f), strokeWidth = 1f)
        drawLine(gridColor, Offset(0f, h * 0.75f), Offset(w, h * 0.75f), strokeWidth = 1f)

        if (gainsDb.isEmpty()) return@Canvas
        val path = Path()
        val step = w / (gainsDb.size - 1).coerceAtLeast(1)
        gainsDb.forEachIndexed { idx, db ->
            val x = idx * step
            val y = midY - (db.coerceIn(-12f, 12f) / 12f) * (h * 0.42f)
            if (idx == 0) {
                path.moveTo(x, y)
            } else {
                val prevX = (idx - 1) * step
                val prevY = midY - (gainsDb[idx - 1].coerceIn(-12f, 12f) / 12f) * (h * 0.42f)
                val cx = (prevX + x) / 2f
                path.cubicTo(cx, prevY, cx, y, x, y)
            }
        }
        drawPath(path, color = lineColor, style = Stroke(width = 5f, cap = StrokeCap.Round))
    }
}
