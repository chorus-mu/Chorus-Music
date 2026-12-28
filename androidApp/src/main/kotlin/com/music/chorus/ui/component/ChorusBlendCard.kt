package pushkar.chorus.music.ui.component

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import pushkar.chorus.music.blend.BlendApi
import androidx.compose.runtime.collectAsState
import com.music.chorus.auth.ChorusAccountManager
import pushkar.chorus.music.blend.BlendEventBus
import pushkar.chorus.music.blend.BlendResult
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.ui.screens.auth.ChorusAuthSheet
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Chorus Blend card mounted inside Android's In-App Library tab (replaces the old Import slot).
 * Zero hard-coded colors — dynamically adapts to Default, Dynamic, Monochrome, and Nothing OS.
 */
@Composable
fun ChorusBlendCard(
    blend: BlendResult?,
    onPlayBlend: () -> Unit,
    onOpenStory: () -> Unit,
    onCreateAndShare: (suspend (displayName: String) -> String?)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val isChorusSignedIn = !chorusAccount?.username.isNullOrBlank()
    var showAuthSheet by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinInput by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf<String?>(null) }
    var sharing by remember { mutableStateOf(false) }
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 14.dp)
    val hasFriends = (blend?.members?.size ?: 0) >= 2

    Surface(
        shape = shape,
        color = colors.surface,
        border = BorderStroke(
            if (isNothing) tokens.borderWidth else 1.dp,
            if (isNothing) tokens.border else colors.outlineVariant.copy(alpha = 0.45f),
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onOpenStory),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    if (isNothing) {
                        Brush.linearGradient(listOf(tokens.surface1, tokens.surface1))
                    } else {
                        Brush.linearGradient(
                            listOf(
                                colors.primaryContainer.copy(alpha = 0.8f),
                                colors.secondaryContainer.copy(alpha = 0.55f),
                            )
                        )
                    }
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                BlendCoverArtwork(
                    token = blend?.token ?: "default_blend",
                    memberCount = blend?.members?.size ?: 2,
                    showLabels = false,
                    cornerRadius = 12.dp,
                    modifier = Modifier.size(52.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    val heading = if (hasFriends) blend!!.playlistTitle else "Chorus Blend"
                    Text(
                        text = if (isNothing) heading.uppercase() else heading,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isNothing) tokens.textPrimary else colors.onPrimaryContainer,
                        maxLines = 1,
                    )
                    Text(
                        text = if (hasFriends) {
                            val b = blend!!
                            val delta = when {
                                b.story.scoreDelta > 0 -> " (↑ +${b.story.scoreDelta}%)"
                                b.story.scoreDelta < 0 -> " (↓ ${b.story.scoreDelta}%)"
                                else -> ""
                            }
                            "${b.story.matchScore}%$delta · ${b.story.tierLabel} · ${b.members.size}/10"
                        } else if (isChorusSignedIn) {
                            "Invite a friend to create a shared playlist"
                        } else {
                            "Chorus account required to create or join a Blend"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNothing) tokens.textSecondary else colors.onPrimaryContainer.copy(alpha = 0.8f),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (hasFriends) {
                    Button(
                        onClick = onPlayBlend,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNothing) tokens.accentRed else colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(4.dp))
                        Text("Play Blend")
                    }
                    OutlinedButton(
                        onClick = { showNameDialog = true },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (isNothing) tokens.border else colors.outline),
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "Invite friend",
                            tint = if (isNothing) tokens.textPrimary else colors.onSurface,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            text = if (sharing) "Creating..." else "Invite",
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                        )
                    }
                } else {
                    Button(
                        onClick = {
                            if (isChorusSignedIn) showNameDialog = true else showAuthSheet = true
                        },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isNothing) tokens.accentRed else colors.primary,
                            contentColor = colors.onPrimary,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.size(6.dp))
                        Text(
                            when {
                                sharing -> "Creating link..."
                                isChorusSignedIn -> "Invite Friend"
                                else -> "Sign in to Blend"
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            if (isChorusSignedIn) {
                                joinInput = ""
                                joinError = null
                                showJoinDialog = true
                            } else {
                                showAuthSheet = true
                            }
                        },
                        shape = RoundedCornerShape(999.dp),
                        border = BorderStroke(1.dp, if (isNothing) tokens.border else colors.outline),
                    ) {
                        Text(
                            text = "Join",
                            color = if (isNothing) tokens.textPrimary else colors.onSurface,
                        )
                    }
                }
            }
        }
    }

    if (showJoinDialog) {
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join a Chorus Blend") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Paste an invite link or Blend code shared by a friend.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = joinInput,
                        onValueChange = {
                            joinInput = it
                            joinError = null
                        },
                        singleLine = true,
                        placeholder = { Text("Paste link or code") },
                        isError = joinError != null,
                        supportingText = joinError?.let { msg -> { Text(msg) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val code = BlendApi.extractInviteCode(joinInput)
                        if (code == null) {
                            joinError = "Enter a valid Blend invite link or code."
                        } else {
                            showJoinDialog = false
                            BlendEventBus.pendingInviteToken.value = code
                        }
                    },
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showNameDialog) {
        val savedName = remember { BlendStore.getDisplayName(context) }
        BlendNameDialog(
            initialName = savedName,
            onDismiss = { showNameDialog = false },
            onConfirm = { enteredName ->
                showNameDialog = false
                BlendStore.setDisplayName(context, enteredName)
                BlendStore.getOrCreateUserId(context)
                scope.launch {
                    sharing = true
                    val code = try {
                        onCreateAndShare?.invoke(enteredName) ?: blend?.inviteCode
                    } finally {
                        sharing = false
                    }
                    if (!code.isNullOrBlank()) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "$enteredName invited you to join their Chorus Blend! Use code: $code")
                        }
                        context.startActivity(Intent.createChooser(send, "Invite to Chorus Blend"))
                    }
                }
            },
        )
    }

    if (showAuthSheet) {
        ChorusAuthSheet(
            onDismiss = { showAuthSheet = false },
            onAuthenticated = { showAuthSheet = false },
        )
    }
}
