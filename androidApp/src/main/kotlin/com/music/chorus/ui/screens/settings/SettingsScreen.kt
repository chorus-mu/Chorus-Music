package pushkar.chorus.music.ui.screens.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.SolidColor
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.sync.AvatarSync
import pushkar.chorus.music.ui.component.TopBarAccountButton
import pushkar.chorus.music.viewmodels.HomeViewModel
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.updater.getAutoUpdateCheckSetting
import pushkar.chorus.music.chorusmusic.updater.getUpdateAvailableState
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.AccountNameKey
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopFadeBlur
import pushkar.chorus.music.ui.theme.NothingTextStyles
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.theme.pillWashBrush
import pushkar.chorus.music.utils.rememberPreference
import com.music.innertube.utils.parseCookieString

private enum class SettingsCategory(val label: String) {
    ALL("All"),
    AUDIO("Audio & DSP"),
    ACCOUNT("Account"),
    PERSONALIZE("Personalize"),
    LIBRARY("Library"),
    SYSTEM("System"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
    highlightKey: String? = null,
) {
    val context = LocalContext.current
    val isUpdateAvailable = getUpdateAvailableState(context) && getAutoUpdateCheckSetting(context)

    val searchState = rememberTextFieldState()
    val searchQuery = searchState.text.toString()
    var selectedCategory by rememberSaveable { mutableStateOf(SettingsCategory.ALL) }
    val searchLower = searchQuery.lowercase()

    fun matches(vararg terms: String): Boolean =
        searchLower.isBlank() || terms.any { it.lowercase().contains(searchLower) }

    val accountText = stringResource(R.string.account)
    val appearanceText = stringResource(R.string.appearance)
    val playerText = stringResource(R.string.player_and_audio)
    val contentText = stringResource(R.string.content)
    val privacyText = stringResource(R.string.privacy)
    val storageText = stringResource(R.string.storage)
    val backupText = stringResource(R.string.backup_restore)
    val systemUpdateText = stringResource(R.string.system_update)
    val aboutText = stringResource(R.string.about)

    val (innerTubeCookie) = rememberPreference(InnerTubeCookieKey, "")
    val (accountName) = rememberPreference(AccountNameKey, "")
    val (accountEmail) = rememberPreference(AccountEmailKey, "")
    val isLoggedIn = remember(innerTubeCookie) {
        innerTubeCookie.isNotEmpty() && "SAPISID" in parseCookieString(innerTubeCookie)
    }
    val homeViewModel: HomeViewModel = hiltViewModel()
    val ytmAccountImageUrl by homeViewModel.accountImageUrl.collectAsState()
    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val effectiveAvatarUrl = remember(chorusAccount?.avatarUrl, ytmAccountImageUrl) {
        AvatarSync.resolveAvatarUrl(chorusAccount?.avatarUrl)?.takeIf { it.isNotBlank() }
            ?: ytmAccountImageUrl
    }

    val accountItems = buildList {
        if (matches(accountText, "login", "google", "youtube", "profile")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == accountText),
                    icon = painterResource(R.drawable.account),
                    title = { Text(if (isLoggedIn) accountName.ifEmpty { accountText } else accountText) },
                    description = {
                        Text(if (isLoggedIn) accountEmail.ifEmpty { "Signed in" } else "Sign in & sync your YouTube Music library")
                    },
                    onClick = { navController.navigate("settings/account") },
                ),
            )
        }
        if (com.music.chorus.sync.ChorusSyncManager.SHOW_DEVICE_LINK_UI &&
            matches("chorus connect", "linked devices", "device link", "devices", "handoff", "desktop", "pair")
        ) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Chorus Connect"),
                    icon = painterResource(R.drawable.cast),
                    title = { Text("Chorus Connect") },
                    description = { Text("Control & hand off playback across your Chorus devices") },
                    onClick = { navController.navigate("settings/devices") },
                ),
            )
        }
        if (matches("jamming", "jam together", "listen together", "room", "friends", "chat")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Jamming"),
                    icon = painterResource(R.drawable.group),
                    title = { Text("Jamming") },
                    description = { Text("Jam with your friends.") },
                    onClick = { navController.navigate("listen_together") },
                ),
            )
        }
    }

    val audioItems = buildList {
        if (matches(playerText, "audio", "playback", "crossfade", "automix", "quality")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == playerText),
                    icon = painterResource(R.drawable.play),
                    title = { Text(playerText) },
                    description = { Text("Playback quality, crossfade, gapless & controls") },
                    onClick = { navController.navigate("settings/player") },
                ),
            )
        }
        if (matches("equalizer", "eq", "autoeq", "bass", "treble")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Equalizer"),
                    icon = painterResource(R.drawable.equalizer),
                    title = { Text(stringResource(R.string.chorus_equalizer)) },
                    description = { Text("3/5-band EQ, presets & anti-clipping auto-preamp") },
                    onClick = { navController.navigate("settings/equalizer") },
                ),
            )
        }
        if (matches("audio lab", "signal path", "reverb", "8d", "spatial", "dsp", "slowed", "nightcore")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Audio Lab"),
                    icon = painterResource(R.drawable.tune),
                    title = { Text("Audio Lab & Signal Path") },
                    description = { Text("6-room reverb, tempo/pitch, Spatial 8D orbit & stereo widener") },
                    onClick = { navController.navigate("settings/audio_lab") },
                ),
            )
        }
        if (matches("transitions", "dj mix", "crossmix", "crossfade", "automix", "blend")) {
            add(
                Material3SettingsItem(
                    icon = painterResource(R.drawable.equalizer),
                    title = { Text("Transitions & DJ Mix") },
                    description = { Text("Transition styles, length presets & expressive Auto mix") },
                    onClick = { navController.navigate("settings/transitions") },
                ),
            )
        }
    }

    val personalizeItems = buildList {
        if (matches(appearanceText, "theme", "oled", "monochrome", "nothing", "colors", "dark", "light")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == appearanceText),
                    icon = painterResource(R.drawable.palette),
                    title = { Text(appearanceText) },
                    description = { Text("Themes, Monochrome, Nothing OS & layout") },
                    onClick = { navController.navigate("settings/appearance") },
                ),
            )
        }
        if (matches("lock screen", "aod", "always on", "clock")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "Lock Screen & AOD"),
                    icon = painterResource(R.drawable.lock),
                    title = { Text("Lock Screen & AOD") },
                    description = { Text("Clock templates, AMOLED Always-On Display & burn-in shift") },
                    onClick = { navController.navigate("settings/lockscreen") },
                ),
            )
        }
    }

    val libraryItems = buildList {
        if (matches(contentText, "language", "country", "lyrics", "region")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == contentText),
                    icon = painterResource(R.drawable.language),
                    title = { Text(contentText) },
                    description = { Text("Content language, region & lyrics preferences") },
                    onClick = { navController.navigate("settings/content") },
                ),
            )
        }
        if (matches(storageText, "cache", "downloads", "space")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == storageText),
                    icon = painterResource(R.drawable.storage),
                    title = { Text(storageText) },
                    description = { Text("Manage cache, downloaded songs & storage limits") },
                    onClick = { navController.navigate("settings/storage") },
                ),
            )
        }
        if (matches(backupText, "backup", "restore", "export", "import")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == backupText),
                    icon = painterResource(R.drawable.restore),
                    title = { Text(backupText) },
                    description = { Text("Back up and restore your playlists, history & settings") },
                    onClick = { navController.navigate("settings/backup_restore") },
                ),
            )
        }
        if (matches(privacyText, "history", "pause", "incognito")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == privacyText),
                    icon = painterResource(R.drawable.security),
                    title = { Text(privacyText) },
                    description = { Text("Listening history, search privacy & diagnostics") },
                    onClick = { navController.navigate("settings/privacy") },
                ),
            )
        }
    }

    val systemItems = buildList {
        if (matches(systemUpdateText, "update", "version", "release")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == systemUpdateText),
                    icon = painterResource(R.drawable.update),
                    title = { Text(systemUpdateText) },
                    description = if (isUpdateAvailable) {
                        { Text(stringResource(R.string.update_available), color = MaterialTheme.colorScheme.error) }
                    } else {
                        { Text("Check for updates & release notes") }
                    },
                    onClick = { navController.navigate("settings/update") },
                ),
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && matches("supported links", "app linking", "open by default")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == "supported links"),
                    icon = painterResource(R.drawable.link),
                    title = { Text("Supported Links") },
                    description = { Text("Open YouTube & music links in Chorus by default") },
                    onClick = {
                        try {
                            val intent = Intent(
                                Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS,
                                Uri.parse("package:${context.packageName}"),
                            )
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(intent)
                        } catch (e: Exception) {
                            when (e) {
                                is ActivityNotFoundException, is SecurityException -> {
                                    Toast.makeText(context, "Cannot open settings", Toast.LENGTH_SHORT).show()
                                }
                                else -> {
                                    Toast.makeText(context, "An error occurred", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    },
                ),
            )
        }
        if (matches(aboutText, "github", "contributors", "developer", "version")) {
            add(
                Material3SettingsItem(
                    isHighlighted = (highlightKey == aboutText),
                    icon = painterResource(R.drawable.info),
                    title = { Text(aboutText) },
                    description = { Text("App version, contributors & GitHub repository") },
                    onClick = { navController.navigate("settings/about") },
                ),
            )
        }
    }

    val allTopLevelItems = accountItems + audioItems + personalizeItems + libraryItems + systemItems
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }
    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(statusBarTop + AppBarHeight + 4.dp))

            val searchBgColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh
            val searchShape = if (isNothing) CircleShape else RoundedCornerShape(21.dp)
            Surface(
                shape = searchShape,
                color = searchBgColor,
                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp)
                    .padding(horizontal = 4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Search,
                        contentDescription = stringResource(R.string.search),
                        tint = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.size(10.dp))
                    Box(
                        contentAlignment = Alignment.CenterStart,
                        modifier = Modifier.weight(1f),
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = if (isNothing) stringResource(R.string.search).uppercase() else stringResource(R.string.search),
                                style = if (isNothing) NothingTextStyles.monoTimer else MaterialTheme.typography.bodyMedium,
                                color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                        BasicTextField(
                            state = searchState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = (if (isNothing) NothingTextStyles.monoTimer else MaterialTheme.typography.bodyMedium)
                                .copy(color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSurface),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchState.clearText() },
                            modifier = Modifier.size(28.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Clear,
                                contentDescription = "Clear",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            // Horizontal category filter chips
            if (searchQuery.isEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 4.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val chipWash = pushkar.chorus.music.ui.theme.LocalGradientWashPreset.current
                    val chipIntensity = pushkar.chorus.music.ui.theme.LocalMultiColorIntensity.current
                    val isDarkChip = androidx.core.graphics.ColorUtils.calculateLuminance(
                        MaterialTheme.colorScheme.surface.let {
                            android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
                        },
                    ) < 0.5
                    SettingsCategory.entries.forEach { category ->
                        val isSelected = selectedCategory == category
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategory = category },
                            shape = if (isNothing) CircleShape else FilterChipDefaults.shape,
                            border = if (isNothing) {
                                BorderStroke(1.dp, if (isSelected) tokens.textPrimary else tokens.border)
                            } else {
                                FilterChipDefaults.filterChipBorder(enabled = true, selected = isSelected)
                            },
                            colors = if (isNothing) {
                                FilterChipDefaults.filterChipColors(
                                    containerColor = tokens.surface1,
                                    labelColor = tokens.textSecondary,
                                    selectedContainerColor = tokens.textPrimary,
                                    selectedLabelColor = tokens.canvas,
                                )
                            } else {
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = if (chipWash != null) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
                                )
                            },
                            modifier = Modifier.then(
                                if (!isNothing && isSelected && chipWash != null) {
                                    Modifier.background(
                                        brush = chipWash.pillWashBrush(
                                            baseColor = MaterialTheme.colorScheme.secondaryContainer,
                                            isDark = isDarkChip,
                                            intensity = chipIntensity,
                                        ),
                                        shape = FilterChipDefaults.shape,
                                    )
                                } else {
                                    Modifier
                                },
                            ),
                            label = {
                                Text(
                                    text = if (isNothing) category.label.uppercase() else category.label,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
            }

            if (searchQuery.isNotEmpty()) {
                val matchedSubSettings = getAllSearchableSettings()
                    .filter { it.first.lowercase().contains(searchLower) }
                    .map { (title, parentTitle, route) ->
                        Material3SettingsItem(
                            icon = painterResource(R.drawable.search),
                            title = { Text(title) },
                            description = { Text(parentTitle) },
                            onClick = {
                                val encodedTitle = Uri.encode(title)
                                val finalRoute = if (route.contains("?")) "$route&highlightKey=$encodedTitle"
                                else "$route?highlightKey=$encodedTitle"
                                navController.navigate(finalRoute)
                            },
                        )
                    }
                val results = allTopLevelItems + matchedSubSettings
                if (results.isEmpty()) {
                    Spacer(modifier = Modifier.height(32.dp))
                    Text(
                        text = "No settings found for \"$searchQuery\"",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    )
                } else {
                    Material3SettingsGroup(
                        title = "Search Results (${results.size})",
                        scrollState = scrollState,
                        items = results,
                    )
                }
            } else {
                if ((selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.ACCOUNT) && accountItems.isNotEmpty()) {
                    Material3SettingsGroup(title = "Account & Sync", scrollState = scrollState, items = accountItems)
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if ((selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.AUDIO) && audioItems.isNotEmpty()) {
                    Material3SettingsGroup(title = "Audio & DSP", scrollState = scrollState, items = audioItems)
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if ((selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.PERSONALIZE) && personalizeItems.isNotEmpty()) {
                    Material3SettingsGroup(title = "Personalize", scrollState = scrollState, items = personalizeItems)
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if ((selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.LIBRARY) && libraryItems.isNotEmpty()) {
                    Material3SettingsGroup(title = "Library & Privacy", scrollState = scrollState, items = libraryItems)
                    Spacer(modifier = Modifier.height(14.dp))
                }
                if ((selectedCategory == SettingsCategory.ALL || selectedCategory == SettingsCategory.SYSTEM) && systemItems.isNotEmpty()) {
                    Material3SettingsGroup(title = "System", scrollState = scrollState, items = systemItems)
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
                ),
            )
        }

        // Scroll-activated haze blur overlay & centered title bar
        pushkar.chorus.music.ui.component.TopBarHazeOverlay(
            hazeState = hazeState,
            pageColor = MaterialTheme.colorScheme.background,
            visible = scrollState.value > 0,
        )

        CenterAlignedTopAppBar(
            title = {
                AppTopBarTitle(text = stringResource(R.string.settings))
            },
            navigationIcon = {
                TopBarBackButton(navController = navController)
            },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }
}
