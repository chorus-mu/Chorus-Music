package com.music.chorus.ui.screens.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import pushkar.chorus.music.R
import com.music.chorus.sync.ChorusSyncManager
import com.music.chorus.sync.SyncPreferences
import com.music.chorus.sync.SyncSettings
import com.music.chorus.ui.components.ListenTogetherSheet
import kotlinx.coroutines.launch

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
    var serverUrl by remember(settings.serverUrl) { mutableStateOf(settings.serverUrl) }
    var pairCode by remember { mutableStateOf("") }
    var showListenTogether by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        ChorusSyncManager.ensureInitialized(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Devices & Listen Together") },
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(painterResource(R.drawable.arrow_back), contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Listen Together",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Create or join a synced room with friends — works with or without login.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = { showListenTogether = true }) {
                        Text("Open Listen Together")
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Device Link",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Link this phone with Chorus Desktop (Windows, macOS, Linux) to remote-control and hand off playback.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    linkState.error?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    linkState.pairing?.let { pairing ->
                        Text(
                            text = "Pairing code: ${pairing.code}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { ChorusSyncManager.startPairing(context) }) {
                            Text("Show Code")
                        }
                        if (linkState.devices.isNotEmpty() || settings.linkSecret.isNotBlank()) {
                            OutlinedButton(onClick = { ChorusSyncManager.unlinkAll(context) }) {
                                Text("Unlink")
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pairCode,
                        onValueChange = { pairCode = it.uppercase() },
                        label = { Text("Enter 6-char code (or CODE@host)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedButton(
                        onClick = {
                            ChorusSyncManager.claimPairing(context, pairCode)
                            pairCode = ""
                        },
                        enabled = pairCode.isNotBlank(),
                    ) {
                        Text("Pair Device")
                    }

                    if (linkState.devices.isNotEmpty()) {
                        Text(
                            text = "Linked devices",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        linkState.devices.forEach { d ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column {
                                    Text(d.name, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        text = if (d.online) "Online" else "Offline",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (d.online) {
                                    OutlinedButton(onClick = { ChorusSyncManager.playOn(d.id) }) {
                                        Text("Play here")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Sync Settings (No login required)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    OutlinedTextField(
                        value = deviceName,
                        onValueChange = { deviceName = it },
                        label = { Text("Device / Display name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Chorus Sync server URL") },
                        placeholder = { Text("wss://chorus-sync.chorus-music.workers.dev/ws") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                SyncPreferences.setDisplayName(context, deviceName)
                                SyncPreferences.setServerUrl(context, serverUrl)
                            }
                        },
                    ) {
                        Text("Save")
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
        }
    }

    if (showListenTogether) {
        ListenTogetherSheet(onDismiss = { showListenTogether = false })
    }
}
