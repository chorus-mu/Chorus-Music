package pushkar.chorus.music.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import pushkar.chorus.music.ui.component.rememberExpandedSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.EqBandMode
import pushkar.chorus.music.constants.EqSource
import pushkar.chorus.music.eq.AudioLabController
import pushkar.chorus.music.eq.EffectPresets
import pushkar.chorus.music.eq.EqualizerService
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@OptIn(ExperimentalMaterial3Api::class)
@UnstableApi
@Composable
fun EqualizerAudioLabSheet(
    equalizerService: EqualizerService,
    onDismiss: () -> Unit,
    onOpenEqualizerSettings: () -> Unit,
    onOpenAudioLabSettings: () -> Unit,
) {
    val context = LocalContext.current
    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val accentColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val sheetBgColor = if (isNothing) nothingTokens.canvas else MaterialTheme.colorScheme.surfaceContainerLow
    val cardBgColor = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    val barBgColor = if (isNothing) nothingTokens.surface2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
    val titleColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.onSurface
    val mutedTextColor = if (isNothing) nothingTokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    val inactiveBorderColor = if (isNothing) nothingTokens.border else Color.Transparent
    val activeIconBg = if (isNothing) accentColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
    val inactiveIconBg = if (isNothing) nothingTokens.surface2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val cardRadius = if (isNothing) nothingTokens.cardRadius else 24.dp
    val sheetShape = RoundedCornerShape(topStart = if (isNothing) 20.dp else 28.dp, topEnd = if (isNothing) 20.dp else 28.dp)

    val sheetState = rememberExpandedSheetState()

    val eqEnabled by equalizerService.enabled.collectAsState()
    val eqSource by equalizerService.eqSource.collectAsState()
    val eqBandMode by equalizerService.bandMode.collectAsState()
    val eqPresetId by equalizerService.selectedPresetId.collectAsState()
    val eqGains by equalizerService.activeBandGainsDb.collectAsState()

    val labSettings by AudioLabController.settings.collectAsState()
    val activeLabCount = listOf(
        labSettings.reverb.enabled,
        labSettings.spatial360.enabled,
        labSettings.stereoWidener,
        labSettings.spatial8dEnabled,
    ).count { it }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        sheetMaxWidth = 600.dp,
        shape = sheetShape,
        containerColor = sheetBgColor,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isNothing) "AUDIO & EQUALIZER" else "Audio & Equalizer",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = titleColor,
            )

            // Equalizer live card
            val eqBorderColor by animateColorAsState(
                targetValue = if (eqEnabled) {
                    accentColor.copy(alpha = if (isNothing) 0.7f else 0.45f)
                } else {
                    inactiveBorderColor
                },
                animationSpec = tween(220),
                label = "eqCardBorder",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(cardBgColor)
                    .border(1.dp, eqBorderColor, RoundedCornerShape(cardRadius))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (eqEnabled) activeIconBg else inactiveIconBg),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Equalizer,
                            contentDescription = null,
                            tint = if (eqEnabled) accentColor else mutedTextColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isNothing) "EQUALIZER" else "Equalizer",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor,
                        )
                        val sourceLabel = if (eqSource == EqSource.APP) "App EQ" else "System EQ"
                        val bandLabel = if (eqBandMode == EqBandMode.THREE_BAND) "3-Band" else "5-Band"
                        val statusText = if (eqEnabled) {
                            "$sourceLabel · $bandLabel · ${eqPresetId.replace('_', ' ').replaceFirstChar { it.uppercase() }}"
                        } else {
                            "Off · Tap switch to enable"
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedTextColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onOpenEqualizerSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Equalizer settings",
                            tint = mutedTextColor,
                        )
                    }
                    Switch(
                        checked = eqEnabled,
                        onCheckedChange = { equalizerService.setEnabled(it) },
                    )
                }

                // Compact live EQ band preview
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(barBgColor)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val bands = eqGains.ifEmpty { List(5) { 0f } }
                    bands.forEach { db ->
                        val norm = ((db + 12f) / 24f).coerceIn(0.15f, 1f)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(24.dp * norm)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (eqEnabled) accentColor
                                    else mutedTextColor.copy(alpha = 0.3f)
                                ),
                        )
                    }
                }
            }

            // Audio Lab live card
            val labActive = activeLabCount > 0
            val labBorderColor by animateColorAsState(
                targetValue = if (labActive) {
                    accentColor.copy(alpha = if (isNothing) 0.7f else 0.45f)
                } else {
                    inactiveBorderColor
                },
                animationSpec = tween(220),
                label = "labCardBorder",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(cardRadius))
                    .background(cardBgColor)
                    .border(1.dp, labBorderColor, RoundedCornerShape(cardRadius))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(if (labActive) activeIconBg else inactiveIconBg),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = if (labActive) accentColor else mutedTextColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isNothing) "AUDIO LAB" else "Audio Lab",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = titleColor,
                        )
                        Text(
                            text = if (labActive) "$activeLabCount effect${if (activeLabCount == 1) "" else "s"} active" else "All effects off",
                            style = MaterialTheme.typography.bodySmall,
                            color = mutedTextColor,
                        )
                    }
                    IconButton(onClick = onOpenAudioLabSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Audio Lab settings",
                            tint = mutedTextColor,
                        )
                    }
                }

                HorizontalDivider(
                    color = if (isNothing) nothingTokens.border else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                )

                AudioLabToggleRow(
                    title = "Reverb",
                    subtitle = if (labSettings.reverb.enabled) "Active · ${labSettings.reverb.wet}% wet" else "Off",
                    checked = labSettings.reverb.enabled,
                    accentColor = accentColor,
                    titleColor = titleColor,
                    mutedTextColor = mutedTextColor,
                    onCheckedChange = { enabled ->
                        AudioLabController.update(
                            context,
                            labSettings.copy(reverb = labSettings.reverb.copy(enabled = enabled)),
                        )
                    },
                )
                AudioLabToggleRow(
                    title = "Chorus 360 Spatial",
                    subtitle = if (labSettings.spatial360.enabled) {
                        "Active · ${EffectPresets.spatial360Label(labSettings.spatial360.mode)}"
                    } else {
                        "360° spherical headphone stage"
                    },
                    checked = labSettings.spatial360.enabled,
                    accentColor = accentColor,
                    titleColor = titleColor,
                    mutedTextColor = mutedTextColor,
                    iconResId = R.drawable.ic_chorus_360,
                    onCheckedChange = { enabled ->
                        AudioLabController.update(
                            context,
                            labSettings.copy(
                                spatial360 = labSettings.spatial360.copy(enabled = enabled),
                            ),
                        )
                    },
                )
                AudioLabToggleRow(
                    title = "Stereo Widener",
                    subtitle = if (labSettings.stereoWidener) "Expanded soundstage" else "Off",
                    checked = labSettings.stereoWidener,
                    accentColor = accentColor,
                    titleColor = titleColor,
                    mutedTextColor = mutedTextColor,
                    onCheckedChange = { enabled ->
                        AudioLabController.update(
                            context,
                            labSettings.copy(stereoWidener = enabled),
                        )
                    },
                )
                AudioLabToggleRow(
                    title = "8D Spatial",
                    subtitle = if (labSettings.spatial8dEnabled) "Rotating field active" else "Off",
                    checked = labSettings.spatial8dEnabled,
                    accentColor = accentColor,
                    titleColor = titleColor,
                    mutedTextColor = mutedTextColor,
                    onCheckedChange = { enabled ->
                        AudioLabController.update(
                            context,
                            labSettings.copy(spatial8dEnabled = enabled),
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun AudioLabToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accentColor: Color,
    titleColor: Color,
    mutedTextColor: Color,
    iconResId: Int? = null,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (iconResId != null) {
            Icon(
                painter = painterResource(iconResId),
                contentDescription = null,
                tint = if (checked) accentColor else mutedTextColor,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = titleColor,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (checked) accentColor else mutedTextColor,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
