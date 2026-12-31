package pushkar.chorus.music.ui.screens.settings

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import pushkar.chorus.music.constants.CustomSecondaryColorKey
import pushkar.chorus.music.constants.CustomTertiaryColorKey
import pushkar.chorus.music.constants.DynamicColorModeKey
import pushkar.chorus.music.constants.DynamicSingleColorKey
import pushkar.chorus.music.constants.GradientWashEnabledKey
import pushkar.chorus.music.constants.MultiColorBlendIntensityKey
import pushkar.chorus.music.constants.MultiColorPresetIdKey
import pushkar.chorus.music.constants.MultiColorThemeEnabledKey
import pushkar.chorus.music.ui.theme.DEFAULT_MULTI_COLOR_INTENSITY
import pushkar.chorus.music.ui.theme.DEFAULT_MULTI_COLOR_PRESET_ID
import pushkar.chorus.music.ui.theme.LocalMultiColorTheme
import pushkar.chorus.music.ui.theme.MultiColorPresets
import pushkar.chorus.music.ui.theme.MultiColorThemePreset
import pushkar.chorus.music.ui.theme.backdropBrush
import pushkar.chorus.music.ui.theme.buildCustomColorPreset
import pushkar.chorus.music.ui.theme.findMultiColorPreset
import pushkar.chorus.music.ui.theme.pageContainerColor
import pushkar.chorus.music.ui.theme.seedToGradientPreset
import pushkar.chorus.music.ui.theme.swatchBrush
import kotlin.math.roundToInt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import pushkar.chorus.music.ui.component.TopBarBackButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.materialkolor.PaletteStyle
import com.materialkolor.rememberDynamicColorScheme
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.DarkModeKey
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.constants.DynamicThemeKey
import pushkar.chorus.music.constants.MonochromeModeKey
import pushkar.chorus.music.constants.NothingThemeKey
import pushkar.chorus.music.constants.PureBlackKey
import pushkar.chorus.music.constants.PureBlackMiniPlayerKey
import pushkar.chorus.music.constants.SelectedThemeColorKey
import pushkar.chorus.music.ui.theme.DefaultThemeColor
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.utils.rememberPreference

data class ThemePalette(
    val nameRes: Int,
    val seedColor: Color
)

val PaletteColors = listOf(
    ThemePalette(R.string.palette_dynamic, Color.Transparent),
    ThemePalette(R.string.palette_crimson, Color(0xFFEC5464)),
    ThemePalette(R.string.palette_rose, Color(0xFFD81B60)),
    ThemePalette(R.string.palette_purple, Color(0xFF8E24AA)),
    ThemePalette(R.string.palette_deep_purple, Color(0xFF5E35B1)),
    ThemePalette(R.string.palette_indigo, Color(0xFF3949AB)),
    ThemePalette(R.string.palette_blue, Color(0xFF1E88E5)),
    ThemePalette(R.string.palette_sky_blue, Color(0xFF039BE5)),
    ThemePalette(R.string.palette_cyan, Color(0xFF00ACC1)),
    ThemePalette(R.string.palette_teal, Color(0xFF00897B)),
    ThemePalette(R.string.palette_green, Color(0xFF43A047)),
    ThemePalette(R.string.palette_light_green, Color(0xFF7CB342)),
    ThemePalette(R.string.palette_lime, Color(0xFFC0CA33)),
    ThemePalette(R.string.palette_yellow, Color(0xFFFDD835)),
    ThemePalette(R.string.palette_amber, Color(0xFFFFB300)),
    ThemePalette(R.string.palette_orange, Color(0xFFFB8C00)),
    ThemePalette(R.string.palette_deep_orange, Color(0xFFF4511E)),
    ThemePalette(R.string.palette_brown, Color(0xFF6D4C41)),
    ThemePalette(R.string.palette_grey, Color(0xFF757575)),
    ThemePalette(R.string.palette_blue_grey, Color(0xFF546E7A)),
)

@Composable
fun ThemeScreen(
    navController: NavController,
highlightKey: String? = null) {
    val (darkMode, onDarkModeChange) = rememberEnumPreference(DarkModeKey, DarkMode.AUTO)
    val (pureBlack, onPureBlackChangeRaw) = rememberPreference(PureBlackKey, defaultValue = true)
    val (monochromeMode, onMonochromeModeChange) = rememberPreference(MonochromeModeKey, defaultValue = false)
    val (nothingTheme, onNothingThemeChange) = rememberPreference(NothingThemeKey, defaultValue = false)
    val (_, onPureBlackMiniPlayerChange) = rememberPreference(
        PureBlackMiniPlayerKey,
        defaultValue = true
    )

    val onPureBlackChange: (Boolean) -> Unit = { enabled ->
        onPureBlackChangeRaw(enabled)
        onPureBlackMiniPlayerChange(enabled)
    }
    val (selectedThemeColorInt, onSelectedThemeColorChange) = rememberPreference(
        SelectedThemeColorKey,
        DefaultThemeColor.toArgb()
    )
    val (dynamicTheme, onDynamicThemeChange) = rememberPreference(DynamicThemeKey, defaultValue = true)
    val (multiColorEnabled, onMultiColorEnabledChange) = rememberPreference(MultiColorThemeEnabledKey, defaultValue = false)
    val (multiColorPresetId, onMultiColorPresetIdChange) = rememberPreference(MultiColorPresetIdKey, defaultValue = DEFAULT_MULTI_COLOR_PRESET_ID)
    val (multiColorIntensity, onMultiColorIntensityChange) = rememberPreference(MultiColorBlendIntensityKey, defaultValue = DEFAULT_MULTI_COLOR_INTENSITY)
    val (gradientWashEnabled, onGradientWashEnabledChange) = rememberPreference(GradientWashEnabledKey, defaultValue = false)
    val (customSecondaryColorInt, onCustomSecondaryColorChange) = rememberPreference(CustomSecondaryColorKey, defaultValue = 0)
    val (customTertiaryColorInt, onCustomTertiaryColorChange) = rememberPreference(CustomTertiaryColorKey, defaultValue = 0)
    val (dynamicColorMode, onDynamicColorModeChange) = rememberPreference(DynamicColorModeKey, defaultValue = "SINGLE")
    val customSecondaryColor = if (customSecondaryColorInt != 0) Color(customSecondaryColorInt) else null
    val customTertiaryColor = if (customTertiaryColorInt != 0) Color(customTertiaryColorInt) else null
    var activeSlot by remember { mutableIntStateOf(0) } // 0=Primary, 1=Secondary, 2=Tertiary
    val activeMultiColorPreset = remember(multiColorPresetId) { findMultiColorPreset(multiColorPresetId) }
    val activeThemeMultiColor = LocalMultiColorTheme.current
    val isDark = isSystemInDarkTheme().let { sys ->
        when (darkMode) {
            DarkMode.ON -> true
            DarkMode.OFF -> false
            DarkMode.AUTO -> sys
        }
    }

    val selectedThemeColor = Color(selectedThemeColorInt)

    val handleColorSelection: (Color) -> Unit = { color ->
        onMonochromeModeChange(false)
        onNothingThemeChange(false)
        onMultiColorEnabledChange(false)
        onDynamicThemeChange(false)
        when (activeSlot) {
            0 -> onSelectedThemeColorChange(color.toArgb())
            1 -> onCustomSecondaryColorChange(color.toArgb())
            2 -> onCustomTertiaryColorChange(color.toArgb())
        }
    }
    val hazeState = remember { dev.chrisbanes.haze.HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(modifier = Modifier.fillMaxSize().background(pageContainerColor())) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .then(
                    if (gradientWashEnabled) {
                        Modifier
                    } else {
                        Modifier.background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.08f),
                                    MaterialTheme.colorScheme.surface
                                )
                            )
                        )
                    }
                ),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = statusBarTop + AppBarHeight + 16.dp,
                end = 16.dp,
                bottom = LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Bottom)
                    .asPaddingValues()
                    .calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item {
                if (MaterialTheme.isNothingTheme) {
                    pushkar.chorus.music.ui.component.NothingSectionHeader(
                        title = stringResource(R.string.theme_mode),
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
                    )
                } else {
                    Text(
                        text = stringResource(R.string.theme_mode),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(bottom = 12.dp, start = 4.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    ThemeModeCard(
                        modifier = Modifier.fillMaxWidth(),
                        title = stringResource(R.string.dark_theme_follow_system),
                        icon = Icons.Rounded.BrightnessAuto,
                        isSelected = darkMode == DarkMode.AUTO,
                        onClick = { onDarkModeChange(DarkMode.AUTO); onPureBlackChange(true) }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = "Light",
                            icon = Icons.Rounded.LightMode,
                            isSelected = darkMode == DarkMode.OFF,
                            onClick = { onDarkModeChange(DarkMode.OFF); onPureBlackChange(false) }
                        )
                        ThemeModeCard(
                            modifier = Modifier.weight(1f),
                            title = "Dark",
                            icon = Icons.Rounded.DarkMode,
                            isSelected = darkMode == DarkMode.ON,
                            onClick = { onDarkModeChange(DarkMode.ON); onPureBlackChange(true) }
                        )
                    }
                    pushkar.chorus.music.ui.component.Material3SettingsGroup(
                        title = "Styles",
                        items = listOf(
                            pushkar.chorus.music.ui.component.Material3SettingsItem(
                                icon = painterResource(R.drawable.contrast),
                                title = { Text("Monochrome") },
                                description = { Text("Pure black in Dark mode and greyscale in Light mode") },
                                trailingContent = {
                                    androidx.compose.material3.Switch(
                                        checked = monochromeMode,
                                        onCheckedChange = { next ->
                                            onMonochromeModeChange(next)
                                            if (next) {
                                                onNothingThemeChange(false)
                                                onPureBlackChange(true)
                                            }
                                        },
                                    )
                                },
                                onClick = {
                                    val next = !monochromeMode
                                    onMonochromeModeChange(next)
                                    if (next) {
                                        onNothingThemeChange(false)
                                        onPureBlackChange(true)
                                    }
                                },
                            ),
                            pushkar.chorus.music.ui.component.Material3SettingsItem(
                                icon = painterResource(R.drawable.palette),
                                title = { Text("Nothing OS") },
                                description = { Text("Applies DotGothic16, bordered cards, and Nothing accents in both Light and Dark mode") },
                                trailingContent = {
                                    androidx.compose.material3.Switch(
                                        checked = nothingTheme,
                                        onCheckedChange = { next ->
                                            onNothingThemeChange(next)
                                            if (next) {
                                                onMonochromeModeChange(false)
                                            }
                                        },
                                    )
                                },
                                onClick = {
                                    val next = !nothingTheme
                                    onNothingThemeChange(next)
                                    if (next) {
                                        onMonochromeModeChange(false)
                                    }
                                },
                            ),
                        ),
                    )
                }
            }

            if (nothingTheme) {
                item {
                    pushkar.chorus.music.ui.component.NothingDottedDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                    )
                }
            }
            if (!monochromeMode && !nothingTheme) {
                item {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 12.dp, horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                    )
                }

                item {
                    if (MaterialTheme.isNothingTheme) {
                        pushkar.chorus.music.ui.component.NothingSectionHeader(
                            title = stringResource(R.string.color_palette),
                            modifier = Modifier.padding(bottom = 16.dp, start = 4.dp),
                        )
                    } else {
                        Text(
                            text = stringResource(R.string.color_palette),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 16.dp, start = 4.dp)
                        )
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f)
                        ),
                        elevation = CardDefaults.cardElevation(0.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(20.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        val next = !dynamicTheme
                                        onDynamicThemeChange(next)
                                        if (next) {
                                            onMultiColorEnabledChange(false)
                                            onSelectedThemeColorChange(DefaultThemeColor.toArgb())
                                        }
                                    }
                                    .padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    modifier = Modifier.weight(1f).padding(end = 12.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.palette),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(24.dp),
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = stringResource(R.string.palette_dynamic),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "Multi-color expressive palette from the current song's cover art",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                androidx.compose.material3.Switch(
                                    checked = dynamicTheme,
                                    onCheckedChange = { next ->
                                        onDynamicThemeChange(next)
                                        if (next) {
                                            onMultiColorEnabledChange(false)
                                            onSelectedThemeColorChange(DefaultThemeColor.toArgb())
                                        }
                                    },
                                )
                            }

                            if (dynamicTheme) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                )
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Dynamic Color Mode",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            "SINGLE" to "Single",
                                            "DUAL" to "Dual",
                                            "MULTI" to "Multi",
                                        ).forEach { (mode, label) ->
                                            val isSelected = dynamicColorMode == mode
                                            Surface(
                                                shape = RoundedCornerShape(50),
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(
                                                    1.dp,
                                                    if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(50))
                                                    .clickable { onDynamicColorModeChange(mode) },
                                            ) {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier.padding(vertical = 8.dp),
                                                ) {
                                                    Text(
                                                        text = label,
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!dynamicTheme) {
                                val slotCount = 1 + (if (customSecondaryColor != null) 1 else 0) + (if (customTertiaryColor != null) 1 else 0)
                                val activeSlotColor = when (activeSlot) {
                                    1 -> customSecondaryColor
                                    2 -> customTertiaryColor
                                    else -> selectedThemeColor
                                }
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Color Mixer",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        Text(
                                            text = if (slotCount == 1) "Single-Color (TonalSpot)" else "Custom $slotCount-Color Blend",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }

                                    // 3 Interactive Color Slots: Primary · Secondary (optional) · Tertiary (optional)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        listOf(
                                            Triple(0, "Primary", selectedThemeColor),
                                            Triple(1, "Secondary", customSecondaryColor),
                                            Triple(2, "Tertiary", customTertiaryColor),
                                        ).forEach { (slotIndex, label, slotColor) ->
                                            val isSlotSelected = activeSlot == slotIndex
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isSlotSelected) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(
                                                    width = if (isSlotSelected) 2.dp else 1.dp,
                                                    color = if (isSlotSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .clickable { activeSlot = slotIndex },
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(18.dp)
                                                            .clip(CircleShape)
                                                            .background(slotColor ?: Color.Transparent)
                                                            .border(
                                                                1.dp,
                                                                MaterialTheme.colorScheme.outlineVariant,
                                                                CircleShape,
                                                            ),
                                                    )
                                                    Text(
                                                        text = if (slotColor == null && slotIndex > 0) "$label\nOff" else label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = if (isSlotSelected) FontWeight.Bold else FontWeight.Medium,
                                                        maxLines = 2,
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Clear button when editing optional Secondary or Tertiary slot
                                    if (activeSlot > 0 && activeSlotColor != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End,
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .clickable {
                                                        if (activeSlot == 1) onCustomSecondaryColorChange(0)
                                                        if (activeSlot == 2) onCustomTertiaryColorChange(0)
                                                    },
                                            ) {
                                                Text(
                                                    text = "Clear ${if (activeSlot == 1) "Secondary" else "Tertiary"}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                )
                                            }
                                        }
                                    }

                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(20.dp)
                                    ) {
                                        PaletteColors
                                            .filter { it.seedColor != Color.Transparent }
                                            .forEach { palette ->
                                                PaletteItem(
                                                    palette = palette,
                                                    isSelected = activeSlotColor == palette.seedColor,
                                                    onClick = { handleColorSelection(palette.seedColor) },
                                                )
                                            }
                                    }

                                    HorizontalDivider(
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f),
                                        modifier = Modifier.padding(top = 4.dp),
                                    )
                                    Text(
                                        text = "Quick Templates (tap to load & tweak)",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        MultiColorPresets.chunked(2).forEach { rowPresets ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                rowPresets.forEach { preset ->
                                                    val matches = selectedThemeColor == preset.primary &&
                                                        customSecondaryColor == preset.secondary &&
                                                        customTertiaryColor == preset.tertiary
                                                    MultiColorPresetCard(
                                                        preset = preset,
                                                        isSelected = matches,
                                                        onClick = {
                                                            onMonochromeModeChange(false)
                                                            onNothingThemeChange(false)
                                                            onDynamicThemeChange(false)
                                                            onMultiColorEnabledChange(false)
                                                            onSelectedThemeColorChange(preset.primary.toArgb())
                                                            onCustomSecondaryColorChange(preset.secondary.toArgb())
                                                            onCustomTertiaryColorChange(preset.tertiary.toArgb())
                                                            onMultiColorPresetIdChange(preset.id)
                                                        },
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                }
                                                if (rowPresets.size == 1) {
                                                    Spacer(modifier = Modifier.weight(1f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (!nothingTheme) {
                item {
                    val customBlendPreview = remember(selectedThemeColor, customSecondaryColor, customTertiaryColor) {
                        buildCustomColorPreset(selectedThemeColor, customSecondaryColor, customTertiaryColor)
                    }
                    val washPreviewPreset = remember(
                        monochromeMode,
                        dynamicTheme,
                        customBlendPreview,
                        activeThemeMultiColor,
                        selectedThemeColor,
                        activeMultiColorPreset,
                        isDark,
                    ) {
                        when {
                            monochromeMode -> pushkar.chorus.music.ui.theme.IdleGrayGradientPreset
                            dynamicTheme && activeThemeMultiColor != null -> activeThemeMultiColor
                            customBlendPreview != null -> customBlendPreview
                            selectedThemeColor != DefaultThemeColor -> seedToGradientPreset(selectedThemeColor, isDark)
                            else -> pushkar.chorus.music.ui.theme.IdleGrayGradientPreset
                        }
                    }
                    AmbientGradientWashSection(
                        enabled = gradientWashEnabled,
                        previewPreset = washPreviewPreset,
                        intensity = multiColorIntensity,
                        isDark = isDark,
                        onToggle = onGradientWashEnabledChange,
                        onIntensityChange = onMultiColorIntensityChange,
                    )
                }
            }
        }

        pushkar.chorus.music.ui.component.TopBarHazeOverlay(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
        )
        CenterAlignedTopAppBar(
            title = { pushkar.chorus.music.ui.component.AppTopBarTitle(stringResource(R.string.theme_colors)) },
            navigationIcon = {
                TopBarBackButton(navController = navController)
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            )
        )
    }
}

@Composable
fun ThemeModeCard(
    modifier: Modifier = Modifier,
    title: String,
    icon: ImageVector,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.02f else 1f,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "scale"
    )
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.dp else 1.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "borderWidth"
    )

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val borderColor = if (isNothing) {
        if (isSelected) nothingTokens.accentRed else nothingTokens.border
    } else if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
    }

    val backgroundBrush = if (isNothing) {
        Brush.linearGradient(
            colors = listOf(
                if (isSelected) nothingTokens.surface2 else nothingTokens.surface1,
                if (isSelected) nothingTokens.surface2 else nothingTokens.surface1,
            ),
        )
    } else if (isSelected) {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.surfaceContainerLow,
                MaterialTheme.colorScheme.surfaceContainerLow
            )
        )
    }

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(24.dp))
            .background(backgroundBrush)
            .border(borderWidth, borderColor, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 24.dp, horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun PaletteItem(
    palette: ThemePalette,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val isSystemDark = isSystemInDarkTheme()

    val colorScheme = rememberDynamicColorScheme(
        seedColor = palette.seedColor,
        isDark = isSystemDark,
        style = PaletteStyle.TonalSpot
    )

    val cornerRadius by animateDpAsState(
        targetValue = if (isSelected) 56.dp * 0.3f else 28.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "cornerRadius"
    )

    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 3.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "borderWidth"
    )

    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.15f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "scale"
    )

    val cardShape = RoundedCornerShape(cornerRadius)
    val interactionSource = remember { MutableInteractionSource() }

    val paletteName = stringResource(palette.nameRes)
    val contentDesc = stringResource(R.string.cd_palette_item, paletteName)

    Box(
        modifier = Modifier
            .size(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                shadowElevation = if (isSelected) 8f else 2f
                shape = cardShape
                clip = true
            }
            .background(colorScheme.primary, cardShape)
            .then(
                if (borderWidth > 0.dp) {
                    Modifier.border(
                        width = borderWidth,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = cardShape
                    )
                } else {
                    Modifier
                }
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = onClick
            )
            .semantics {
                contentDescription = contentDesc
            }
    ) {
        if (palette.seedColor == Color.Transparent) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.palette),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp)
                )
            }
        }

        if (isSelected) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.check),
                    contentDescription = null,
                    tint = if (palette.seedColor == Color.Transparent) MaterialTheme.colorScheme.onSurfaceVariant else colorScheme.onPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun MultiColorThemeSection(
    enabled: Boolean,
    activePreset: MultiColorThemePreset,
    isDark: Boolean,
    onToggle: (Boolean) -> Unit,
    onSelectPreset: (MultiColorThemePreset) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Multi-Color Presets",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp),
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
            ),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggle(!enabled) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Fixed Multi-Color Accents",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Optional fixed 3-color accents (overrides song colors)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggle,
                    )
                }

                // 2-Column Preset Grid
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MultiColorPresets.chunked(2).forEach { rowPresets ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            rowPresets.forEach { preset ->
                                MultiColorPresetCard(
                                    preset = preset,
                                    isSelected = enabled && activePreset.id == preset.id,
                                    onClick = { onSelectPreset(preset) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (rowPresets.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AmbientGradientWashSection(
    enabled: Boolean,
    previewPreset: MultiColorThemePreset,
    intensity: Float,
    isDark: Boolean,
    onToggle: (Boolean) -> Unit,
    onIntensityChange: (Float) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = "Ambient Gradient Wash",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp),
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.72f),
            ),
            elevation = CardDefaults.cardElevation(0.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onToggle(!enabled) }
                        .padding(vertical = 4.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(
                            text = "Enable Gradient Wash",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Subtle ambient gradient behind the app (works with Dynamic, Presets, and Single-Color)",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = onToggle,
                    )
                }

                // Live Preview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isDark) Color(0xFF0E0E13) else Color(0xFFFBF9FF))
                        .then(
                            if (enabled) {
                                Modifier.background(previewPreset.backdropBrush(isDark, intensity))
                            } else {
                                Modifier
                            }
                        )
                        .border(
                            width = 1.dp,
                            brush = previewPreset.swatchBrush(),
                            shape = RoundedCornerShape(14.dp),
                        )
                        .padding(14.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = previewPreset.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isDark) Color.White else Color(0xFF121218),
                            )
                            Text(
                                text = if (enabled) "Active" else "Off",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isDark) Color.White.copy(alpha = 0.72f) else Color(0xFF121218).copy(alpha = 0.72f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "Primary" to previewPreset.primary,
                                "Secondary" to previewPreset.secondary,
                                "Tertiary" to previewPreset.tertiary,
                            ).forEach { (label, color) ->
                                Surface(
                                    shape = CircleShape,
                                    color = color,
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (androidx.core.graphics.ColorUtils.calculateContrast(
                                                Color.White.toArgb(),
                                                color.toArgb(),
                                            ) >= androidx.core.graphics.ColorUtils.calculateContrast(
                                                Color.Black.toArgb(),
                                                color.toArgb(),
                                            )
                                        ) Color.White else Color.Black,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                // Blend Intensity Slider
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Blend Intensity",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = "${(intensity.coerceIn(0.08f, 0.38f) * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val sliderState = remember(intensity) {
                        androidx.compose.material3.SliderState(
                            value = intensity.coerceIn(0.08f, 0.38f),
                            trackRange = 0.08f..0.38f,
                        )
                    }
                    Slider(
                        state = sliderState,
                        enabled = enabled,
                        onValueChange = { onIntensityChange(it) },
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiColorPresetCard(
    preset: MultiColorThemePreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDarkCard = isSystemInDarkTheme()
    val m3Primary = rememberDynamicColorScheme(
        seedColor = preset.primary,
        isDark = isDarkCard,
        style = PaletteStyle.TonalSpot,
    ).primary
    val m3Secondary = rememberDynamicColorScheme(
        seedColor = preset.secondary,
        isDark = isDarkCard,
        style = PaletteStyle.TonalSpot,
    ).primary
    val m3Tertiary = rememberDynamicColorScheme(
        seedColor = preset.tertiary,
        isDark = isDarkCard,
        style = PaletteStyle.TonalSpot,
    ).primary
    val m3SwatchBrush = remember(m3Primary, m3Secondary, m3Tertiary) {
        Brush.linearGradient(colors = listOf(m3Primary, m3Secondary, m3Tertiary))
    }
    val borderWidth by animateDpAsState(
        targetValue = if (isSelected) 2.5.dp else 1.dp,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "presetBorderWidth",
    )
    Box(
        modifier = modifier
            .height(62.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(m3SwatchBrush)
            .border(
                width = borderWidth,
                color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.22f),
                shape = RoundedCornerShape(14.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .clip(RoundedCornerShape(8.dp))
                .background(Color.Black.copy(alpha = 0.42f))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = preset.name,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
        }
        if (isSelected) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = "Selected",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
