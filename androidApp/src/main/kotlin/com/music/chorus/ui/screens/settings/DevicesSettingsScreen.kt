package com.music.chorus.ui.screens.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.music.chorus.sync.ChorusSyncManager
import com.music.chorus.sync.SyncPreferences
import com.music.chorus.sync.SyncSettings
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.constants.AppBarHeight
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

private const val PAIRING_CODE_TTL_SECS = 120L

/**
 * Linked Devices screen.
 * No backend server URL is exposed in the frontend UI.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicesSettingsScreen(
    navController: NavController,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val linkState by ChorusSyncManager.linkState.collectAsState()
    val settings by remember { SyncPreferences.observe(context) }.collectAsState(
        initial = SyncSettings("", SyncPreferences.defaultDeviceName(), "", "", ""),
    )

    var deviceName by remember(settings.displayName) { mutableStateOf(settings.displayName) }
    var pairCode by remember { mutableStateOf("") }
    var showUnlinkConfirm by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val hazeState = remember { HazeState() }
    val bottomInset = LocalPlayerAwareWindowInsets.current
        .only(WindowInsetsSides.Bottom)
        .asPaddingValues()
        .calculateBottomPadding()

    LaunchedEffect(Unit) {
        ChorusSyncManager.ensureInitialized(context)
    }

    LaunchedEffect(linkState.pairing) {
        while (linkState.pairing != null) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val statusBarTop = WindowInsets.systemBars.only(WindowInsetsSides.Top).asPaddingValues().calculateTopPadding()

    Box(modifier = Modifier.fillMaxSize().background(pushkar.chorus.music.ui.theme.pageContainerColor())) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(hazeState)
                .imePadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = statusBarTop + AppBarHeight + 8.dp,
                bottom = bottomInset + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Minimalist Phone ↔ Desktop hero
            item(key = "hero") {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Smartphone,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .padding(horizontal = 8.dp)
                                .width(28.dp)
                                .height(2.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                        )
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Rounded.Computer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = "Pair with Chorus Desktop",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Control playback and hand off seamlessly between your phone and computer.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 24.dp),
                    )
                }
            }

            linkState.error?.let { err ->
                item(key = "error") {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Active 6-tile pairing code + countdown ring
            linkState.pairing?.let { pairing ->
                item(key = "pairing_code") {
                    val remainingSecs = ((pairing.expiresAtMs - nowMs) / 1000L).coerceIn(0L, PAIRING_CODE_TTL_SECS)
                    val fraction = remainingSecs.toFloat() / PAIRING_CODE_TTL_SECS.toFloat()
                    val padded = pairing.code.padEnd(6, ' ').take(6)

                    val isNothing = MaterialTheme.isNothingTheme
                    val nothingTokens = MaterialTheme.nothing
                    Surface(
                        shape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 24.dp),
                        color = if (isNothing) nothingTokens.surface1 else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (isNothing) BorderStroke(nothingTokens.borderWidth, nothingTokens.border) else null,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Text(
                                text = "ENTER THIS CODE ON DESKTOP",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                letterSpacing = 1.2.sp,
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                padded.forEach { ch ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                        modifier = Modifier.size(width = 40.dp, height = 48.dp),
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = ch.toString(),
                                                style = MaterialTheme.typography.titleLarge,
                                                fontWeight = FontWeight.Bold,
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                                    val trackColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                    val progressColor = if (remainingSecs > 20) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                    Canvas(modifier = Modifier.size(28.dp)) {
                                        drawArc(trackColor, 0f, 360f, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                                        drawArc(progressColor, -90f, 360f * fraction, false, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                                    }
                                }
                                Text(
                                    text = "Expires in ${remainingSecs}s",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { ChorusSyncManager.startPairing(context) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(
                            text = if (linkState.pairing == null) "Show Pairing Code" else "Generate New Code",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextField(
                            value = pairCode,
                            onValueChange = { pairCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6) },
                            placeholder = { Text("Enter 6-char code") },
                            singleLine = true,
                            shape = RoundedCornerShape(16.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        FilledTonalButton(
                            onClick = {
                                ChorusSyncManager.claimPairing(context, pairCode.trim())
                                pairCode = ""
                            },
                            enabled = pairCode.length >= 6,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.height(54.dp),
                        ) {
                            Text("Pair")
                        }
                    }
                }
            }

            if (linkState.remote) {
                item(key = "pull_here") {
                    Button(
                        onClick = { ChorusSyncManager.pullPlaybackToThisPhone() },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                    ) {
                        Text(
                            text = "Pull playback to this phone",
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (linkState.devices.isNotEmpty()) {
                item(key = "devices") {
                    Material3SettingsGroup(
                        title = "Chorus Connect",
                        items = linkState.devices.map { d ->
                            val isPlayingThere = linkState.playerId == d.id
                            Material3SettingsItem(
                                customIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (d.online) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                                else MaterialTheme.colorScheme.surfaceContainerHigh,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            Icons.Rounded.Computer,
                                            contentDescription = null,
                                            tint = if (d.online) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                },
                                title = { Text(d.name) },
                                description = {
                                    Text(
                                        when {
                                            !d.online -> "Offline"
                                            isPlayingThere -> if (linkState.isPlaying) "Playing now" else "Paused"
                                            else -> "Online"
                                        },
                                    )
                                },
                                trailingContent = if (d.online && !isPlayingThere) {
                                    {
                                        FilledTonalButton(onClick = { ChorusSyncManager.playOn(d.id) }) {
                                            Text("Hand off")
                                        }
                                    }
                                } else {
                                    null
                                },
                            )
                        },
                    )
                }
            }

            // Clean device name row (no server URL shown!)
            item(key = "device_name") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        placeholder = { Text("Device name") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            scope.launch {
                                SyncPreferences.setDisplayName(context, deviceName.trim())
                            }
                        },
                    ) {
                        Text("Save")
                    }
                }
            }

            if (linkState.devices.isNotEmpty() || settings.linkSecret.isNotBlank()) {
                item(key = "unlink") {
                    TextButton(
                        onClick = { showUnlinkConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("Unlink all devices", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // Subtle cross-link to Listen Together (separate page)
            item(key = "listen_together_ref") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Want to jam in a live room with friends?",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { navController.navigate("listen_together") }) {
                        Text("Jamming →")
                    }
                }
            }
        }

        TopBarHazeOverlay(hazeState = hazeState, pageColor = MaterialTheme.colorScheme.background)
        CenterAlignedTopAppBar(
            title = { AppTopBarTitle("Chorus Connect") },
            navigationIcon = { TopBarBackButton(navController) },
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = Color.Transparent,
                scrolledContainerColor = Color.Transparent,
            ),
        )
    }

    if (showUnlinkConfirm) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirm = false },
            title = { Text("Unlink all devices?") },
            text = { Text("This clears the current pairing on this phone. You can pair again anytime.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        ChorusSyncManager.unlinkAll(context)
                        showUnlinkConfirm = false
                    },
                ) { Text("Unlink", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
