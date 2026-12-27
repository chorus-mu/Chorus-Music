package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Column

import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.component.TopBarBackButton
import android.content.Intent
import android.net.Uri
import androidx.navigation.NavController
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.chorusmusic.updater.getAutoUpdateCheckSetting
import pushkar.chorus.music.chorusmusic.updater.saveAutoUpdateCheckSetting
import pushkar.chorus.music.chorusmusic.updater.getUpdateAvailableState
import pushkar.chorus.music.chorusmusic.updater.saveUpdateAvailableState
import pushkar.chorus.music.chorusmusic.updater.getUpdateNotificationsSetting
import pushkar.chorus.music.chorusmusic.updater.saveUpdateNotificationsSetting
import pushkar.chorus.music.chorusmusic.updater.getBetaUpdatesSetting
import pushkar.chorus.music.chorusmusic.updater.saveBetaUpdatesSetting
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import org.json.JSONObject
import pushkar.chorus.music.BuildConfig
import pushkar.chorus.music.chorusmusic.updater.parseMarkdownToSections
import pushkar.chorus.music.chorusmusic.updater.parseSimpleMarkdown
import pushkar.chorus.music.chorusmusic.updater.splitChangelogItem
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun UpdateSettings(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior, highlightKey: String? = null) {
    val scrollState = androidx.compose.foundation.rememberScrollState()

    val context = LocalContext.current
    var autoUpdateEnabled by remember { mutableStateOf(getAutoUpdateCheckSetting(context)) }
    var updateNotificationsEnabled by remember { mutableStateOf(getUpdateNotificationsSetting(context)) }
    var betaUpdatesEnabled by remember { mutableStateOf(getBetaUpdatesSetting(context)) }
    val isUpdateAvailable = getUpdateAvailableState(context) && autoUpdateEnabled
    var releaseNotes by remember {
        mutableStateOf(
            context.getSharedPreferences("update_settings_cache", android.content.Context.MODE_PRIVATE)
                .getString("latest_release_notes", null),
        )
    }

    LaunchedEffect(Unit) {
        pushkar.chorus.music.chorusmusic.updater.autoClearOldApks(context)
        val fetched = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val conn = (java.net.URL("https://api.github.com/repos/chorus-mu/Chorus-Music/releases/latest")
                    .openConnection() as java.net.HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "ChorusMusic-App/${BuildConfig.VERSION_NAME}")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                try {
                    if (conn.responseCode in 200..299) {
                        val json = conn.inputStream.bufferedReader().use { it.readText() }
                        JSONObject(json).optString("body").takeIf { it.isNotBlank() }
                    } else null
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
        if (!fetched.isNullOrBlank()) {
            releaseNotes = fetched
            context.getSharedPreferences("update_settings_cache", android.content.Context.MODE_PRIVATE)
                .edit()
                .putString("latest_release_notes", fetched)
                .apply()
        }
    }

    val hazeState = remember { dev.chrisbanes.haze.HazeState() }

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .hazeSource(state = hazeState)
            .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Top)))
        Material3SettingsGroup(scrollState = scrollState,
            title = stringResource(R.string.app_updates_title),
            items = listOf(
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.system_update)),
                    icon = painterResource(R.drawable.update),
                    title = { Text(stringResource(R.string.system_update)) },
                    description = {
                        if (isUpdateAvailable) {
                            Text(
                                text = stringResource(R.string.update_available),
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(stringResource(R.string.app_update_uptodate))
                        }
                    },
                    onClick = {
                        navController.navigate("update")
                    }
                ),
                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.version, BuildConfig.VERSION_NAME)),
                    icon = painterResource(R.drawable.info),
                    title = {
                        Text(stringResource(R.string.version, BuildConfig.VERSION_NAME))
                    },
                    description = {
                        val arch = if (BuildConfig.ARCHITECTURE.equals("debug", ignoreCase = true)) {
                            "universal"
                        } else {
                            BuildConfig.ARCHITECTURE
                        }
                        val variant = if (BuildConfig.CAST_AVAILABLE) "GMS" else "FOSS"
                        Text("$arch - $variant")
                    }
                ),

                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.auto_update_check)),
                    icon = painterResource(R.drawable.update),
                    title = { Text(stringResource(R.string.auto_update_check)) },
                    description = { Text(stringResource(R.string.auto_update_check_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = autoUpdateEnabled,
                            onCheckedChange = { enabled ->
                                autoUpdateEnabled = enabled
                                saveAutoUpdateCheckSetting(context, enabled)
                                if (!enabled) {
                                    saveUpdateAvailableState(context, false)
                                }
                            },
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (autoUpdateEnabled) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = {
                        autoUpdateEnabled = !autoUpdateEnabled
                        saveAutoUpdateCheckSetting(context, autoUpdateEnabled)
                        if (!autoUpdateEnabled) {
                            saveUpdateAvailableState(context, false)
                        }
                    }
                ),

                Material3SettingsItem(
    isHighlighted = (highlightKey == stringResource(R.string.update_notifications)),
                    icon = painterResource(R.drawable.notification),
                    title = { Text(stringResource(R.string.update_notifications)) },
                    description = { Text(stringResource(R.string.update_notifications_subtitle)) },
                    trailingContent = {
                        Switch(
                            checked = updateNotificationsEnabled,
                            onCheckedChange = { enabled ->
                                updateNotificationsEnabled = enabled
                                saveUpdateNotificationsSetting(context, enabled)
                            },
                            thumbContent = {
                                Icon(
                                    painter = painterResource(
                                        id = if (updateNotificationsEnabled) R.drawable.check else R.drawable.close
                                    ),
                                    contentDescription = null,
                                    modifier = Modifier.size(SwitchDefaults.IconSize)
                                )
                            }
                        )
                    },
                    onClick = {
                        updateNotificationsEnabled = !updateNotificationsEnabled
                        saveUpdateNotificationsSetting(context, updateNotificationsEnabled)
                    }
                )

            )
        )

        Spacer(modifier = Modifier.height(16.dp))

        releaseNotes?.let { notes ->
            val isNothing = MaterialTheme.isNothingTheme
            val tokens = MaterialTheme.nothing
            val accentColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
            val (introDesc, sections) = remember(notes) { parseMarkdownToSections(notes) }

            Text(
                text = if (isNothing) "WHAT'S NEW" else "What's New",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )

            Card(
                shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
                ),
                border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
                elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(20.dp)) {
                    if (!introDesc.isNullOrBlank()) {
                        Text(
                            text = parseSimpleMarkdown(introDesc, accentColor),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    sections.forEachIndexed { idx, section ->
                        if (section.title.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(top = if (idx == 0 && introDesc.isNullOrBlank()) 0.dp else 10.dp, bottom = 4.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 3.dp, height = 14.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                )
                                Text(
                                    text = if (isNothing) section.title.uppercase() else section.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = accentColor,
                                )
                            }
                        }
                        section.items.forEach { item ->
                            val (itemTitle, itemDetail) = splitChangelogItem(item)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            ) {
                                Text("•", color = accentColor, fontWeight = FontWeight.Bold)
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(1.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    if (itemTitle != null) {
                                        Text(
                                            text = itemTitle,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = parseSimpleMarkdown(itemDetail, accentColor),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    } else {
                                        Text(
                                            text = parseSimpleMarkdown(itemDetail, accentColor),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
    }

    pushkar.chorus.music.ui.component.TopBarHazeOverlay(hazeState = hazeState)

    CenterAlignedTopAppBar(
        title = {
            pushkar.chorus.music.ui.component.AppTopBarTitle(
                text = stringResource(R.string.update_settings_title),
            )
        },
        navigationIcon = {
            TopBarBackButton(navController = navController)
        },
        colors =
            TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        scrollBehavior = scrollBehavior,
    )
    }
}
