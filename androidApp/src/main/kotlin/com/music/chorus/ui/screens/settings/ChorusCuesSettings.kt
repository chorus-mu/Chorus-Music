package pushkar.chorus.music.ui.screens.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.Preferences
import androidx.navigation.NavController
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AppBarHeight
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import pushkar.chorus.music.constants.BurstLikeStyle
import pushkar.chorus.music.constants.BurstLikeStyleKey
import pushkar.chorus.music.constants.ChorusCuesAnimatedBackgroundKey
import pushkar.chorus.music.constants.ChorusCuesAutoNextKey
import pushkar.chorus.music.constants.ChorusCuesAutoplayKey
import pushkar.chorus.music.constants.ChorusCuesCellularPrefetchKey
import pushkar.chorus.music.constants.ChorusCuesEnabledKey
import pushkar.chorus.music.constants.ChorusCuesFreshnessBias
import pushkar.chorus.music.constants.ChorusCuesFreshnessBiasKey
import pushkar.chorus.music.constants.ChorusCuesHapticPopKey
import pushkar.chorus.music.constants.ChorusCuesHideRecentKey
import pushkar.chorus.music.constants.ChorusCuesLyricTeaserKey
import pushkar.chorus.music.constants.ChorusCuesLyricsKey
import pushkar.chorus.music.utils.rememberEnumPreference
import pushkar.chorus.music.ChorusCues.ChorusCuesSession
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.IconButton
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.utils.backToMain
import pushkar.chorus.music.utils.rememberPreference

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChorusCuesSettings(navController: NavController) {
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }

    @Composable
    fun toggle(
        key: Preferences.Key<Boolean>,
        default: Boolean,
        icon: Int,
        title: String,
        description: String,
    ): Material3SettingsItem {
        val (checked, onCheckedChange) = rememberPreference(key, defaultValue = default)
        return Material3SettingsItem(
            icon = painterResource(icon),
            title = { Text(title) },
            description = { Text(description) },
            trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
            onClick = { onCheckedChange(!checked) },
        )
    }

    val (freshnessBias, onFreshnessBiasChange) = rememberEnumPreference(
        ChorusCuesFreshnessBiasKey,
        defaultValue = ChorusCuesFreshnessBias.BALANCED,
    )
    val (burstLikeStyle, onBurstLikeStyleChange) = rememberEnumPreference(
        BurstLikeStyleKey,
        defaultValue = BurstLikeStyle.X_BURST,
    )

    val generalItems = listOf(
        Material3SettingsItem(
            icon = painterResource(R.drawable.trending_up),
            title = { Text("Freshness bias") },
            description = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Tune Your ChorusCues between new releases and your taste")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ChorusCuesFreshnessBias.entries.forEach { bias ->
                            val selected = bias == freshnessBias
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onFreshnessBiasChange(bias) },
                            ) {
                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Text(
                                        text = bias.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ),
        Material3SettingsItem(
            icon = painterResource(R.drawable.favorite),
            title = { Text("Burst Like animation") },
            description = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pop animation for Hearts and Fluid Stars across the app")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BurstLikeStyle.entries.forEach { style ->
                            val selected = style == burstLikeStyle
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
                                border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onBurstLikeStyleChange(style) },
                            ) {
                                Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                                    Text(
                                        text = style.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            },
        ),
        toggle(
            ChorusCuesHapticPopKey,
            true,
            R.drawable.favorite_border,
            "Haptic pop on Like",
            "Crisp tactile feedback synced with the burst peak",
        ),
        toggle(
            ChorusCuesLyricTeaserKey,
            true,
            R.drawable.lyrics,
            "Show lyric teaser",
            "Display synced lyric preview lines on Flow cards",
        ),
        toggle(
            ChorusCuesEnabledKey,
            true,
            R.drawable.swipe,
            "Enable Chorus Cues",
            "Show the Chorus Cues tab beside Song and Video in the full player",
        ),
        toggle(
            ChorusCuesAutoplayKey,
            true,
            R.drawable.play,
            "Autoplay on swipe",
            "Start playing each song automatically as soon as you swipe to it",
        ),
        toggle(
            ChorusCuesAutoNextKey,
            true,
            R.drawable.skip_next,
            "Auto-advance",
            "Move to the next discovery track automatically when a song ends",
        ),
        toggle(
            ChorusCuesHideRecentKey,
            true,
            R.drawable.history,
            "Hide recently played",
            "Avoid repeating tracks you have played recently",
        ),
    )

    val appearanceItems = listOf(
        toggle(
            ChorusCuesAnimatedBackgroundKey,
            false,
            R.drawable.graphic_eq,
            "Animated background",
            "Use animated canvas artwork behind the active track when available",
        ),
        toggle(
            ChorusCuesLyricsKey,
            true,
            R.drawable.lyrics,
            "Show lyrics button",
            "Display quick access to synced lyrics in the action rail",
        ),
        toggle(
            ChorusCuesCellularPrefetchKey,
            true,
            R.drawable.music_note,
            "Prefetch on mobile data",
            "Keep upcoming discovery tracks ready while on cellular networks",
        ),
        Material3SettingsItem(
            icon = painterResource(R.drawable.refresh),
            title = { Text("Reset feed session") },
            description = { Text("Clear seen tracks and generate a fresh discovery queue") },
            onClick = { ChorusCuesSession.reset() },
        ),
    )

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Horizontal))
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
        ) {
            Spacer(modifier = Modifier.height(AppBarHeight + 16.dp))

            Material3SettingsGroup(
                title = "Chorus Cues",
                items = generalItems,
            )

            Spacer(modifier = Modifier.height(16.dp))

            Material3SettingsGroup(
                title = "Appearance",
                items = appearanceItems,
            )

            Spacer(modifier = Modifier.height(24.dp))
            Spacer(Modifier.windowInsetsPadding(LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom)))
        }

        TopBarHazeOverlay(hazeState = hazeState)
        TopAppBar(
            title = { AppTopBarTitle("Chorus Cues") },
            navigationIcon = {
                IconButton(
                    onClick = navController::navigateUp,
                    onLongClick = navController::backToMain,
                ) {
                    Icon(painterResource(R.drawable.arrow_back), contentDescription = null)
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
        )
    }
}
