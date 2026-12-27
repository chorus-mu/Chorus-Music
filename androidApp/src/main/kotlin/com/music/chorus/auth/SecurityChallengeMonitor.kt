package com.music.chorus.auth

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.ui.utils.rememberIsForeground

private const val CHALLENGE_POLL_INTERVAL_MS = 10_000L

@Composable
fun SecurityChallengeMonitor() {
    val context = LocalContext.current
    val isForeground = rememberIsForeground()
    val account by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val isSignedIn = account != null

    var activeChallenge by remember { mutableStateOf<SecurityChallenge?>(null) }
    var dismissedId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(isSignedIn, isForeground) {
        if (!isSignedIn || !isForeground) return@LaunchedEffect
        while (true) {
            ChorusAccountManager.fetchPendingSecurityChallenge(context)
                .onSuccess { challenge ->
                    if (challenge == null || challenge.id != dismissedId) {
                        activeChallenge = challenge
                    }
                }
            delay(CHALLENGE_POLL_INTERVAL_MS)
        }
    }

    val challenge = activeChallenge ?: return
    SecurityChallengeDialog(
        challenge = challenge,
        onDismiss = {
            dismissedId = challenge.id
            activeChallenge = null
        },
        onDenied = {
            dismissedId = challenge.id
            activeChallenge = null
        },
    )
}

@Composable
fun SecurityChallengeDialog(
    challenge: SecurityChallenge,
    onDismiss: () -> Unit,
    onDenied: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    var isDenying by remember { mutableStateOf(false) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(challenge.expiresAt) {
        while (nowMs < challenge.expiresAt) {
            delay(1_000L)
            nowMs = System.currentTimeMillis()
        }
        onDismiss()
    }

    val remainingSec = ((challenge.expiresAt - nowMs) / 1000L).coerceAtLeast(0L)
    val formattedRemaining = remember(remainingSec) {
        val m = remainingSec / 60L
        val s = remainingSec % 60L
        "%d:%02d".format(m, s)
    }
    val spacedCode = remember(challenge.code) {
        if (challenge.code.length == 6) {
            "${challenge.code.substring(0, 3)}  ${challenge.code.substring(3, 6)}"
        } else {
            challenge.code
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerHigh,
        title = {
            Text(
                text = "Chorus Security Code",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "A password reset code was requested from ${challenge.requesterDevice}.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = spacedCode,
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 4.sp,
                        color = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onPrimaryContainer,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(vertical = 16.dp),
                    )
                }
                Text(
                    text = "Expires in $formattedRemaining",
                    style = MaterialTheme.typography.labelLarge,
                    color = accent,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Never share this code with anyone. If this wasn't you, tap Deny immediately.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        enabled = !isDenying,
                        onClick = {
                            isDenying = true
                            scope.launch {
                                ChorusAccountManager.denySecurityChallenge(context, challenge.id)
                                isDenying = false
                                Toast.makeText(context, "Security code cancelled", Toast.LENGTH_SHORT).show()
                                onDenied()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Deny", color = MaterialTheme.colorScheme.error)
                    }
                    Button(
                        onClick = {
                            val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cb?.setPrimaryClip(ClipData.newPlainText("Chorus Security Code", challenge.code))
                            Toast.makeText(context, "Code copied", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accent,
                            contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("Copy")
                    }
                }
                TextButton(
                    enabled = !isDenying,
                    onClick = {
                        isDenying = true
                        scope.launch {
                            ChorusAccountManager.denySecurityChallenge(context, challenge.id)
                            ChorusAccountManager.logout(context, revokeAllDevices = true)
                            isDenying = false
                            Toast.makeText(context, "Code cancelled & signed out of all devices", Toast.LENGTH_SHORT).show()
                            onDenied()
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = "Deny & sign out all devices",
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Dismiss")
            }
        },
    )
}
