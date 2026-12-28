package pushkar.chorus.music.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.sync.AvatarSync
import kotlinx.coroutines.launch
import androidx.compose.ui.res.painterResource
import pushkar.chorus.music.R
import pushkar.chorus.music.blend.BlendApi
import pushkar.chorus.music.blend.BlendEventBus
import pushkar.chorus.music.blend.BlendStore
import pushkar.chorus.music.ui.component.BlendNameDialog
import pushkar.chorus.music.ui.screens.auth.ChorusAuthSheet
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Clean, focused `Create a Blend` invite screen.
 * Never creates a solo playlist — the Blend playlist appears automatically in Library
 * once a 2nd+ member joins via the shared invite link.
 */
@Composable
fun CreateBlendScreen(
    onBack: () -> Unit,
    onCreateInviteLink: suspend (displayName: String) -> String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme

    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val identity by remember(context) {
        ChorusAccountManager.observeIdentity(context)
    }.collectAsState(initial = null)
    val isChorusSignedIn = !chorusAccount?.username.isNullOrBlank()

    val savedName = identity?.displayName?.takeIf { it.isNotBlank() }
        ?: chorusAccount?.displayName?.takeIf { it.isNotBlank() }
        ?: remember { BlendStore.getDisplayName(context) }
    val avatarUrl = identity?.avatarUrl?.takeIf { it.isNotBlank() }
        ?: remember { AvatarSync.resolveAvatarUrl(BlendStore.getAvatarUrl(context)) }

    var showAuthSheet by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var joinInput by remember { mutableStateOf("") }
    var joinError by remember { mutableStateOf<String?>(null) }
    var creating by remember { mutableStateOf(false) }

    val bgColor = if (isNothing) tokens.canvas else colors.background
    val fgColor = if (isNothing) tokens.textPrimary else colors.onBackground
    val mutedColor = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp),
    ) {
        // Minimal top bar
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp),
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = fgColor,
                )
            }
            Text(
                text = "Create a Blend",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = fgColor,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            // Overlapping avatar + `+` hero
            Box(
                modifier = Modifier
                    .width(208.dp)
                    .height(120.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(116.dp)
                        .offset(x = 42.dp)
                        .clip(CircleShape)
                        .background(if (isNothing) tokens.surface2 else colors.secondaryContainer),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Invite friend",
                        tint = if (isNothing) fgColor.copy(alpha = 0.85f) else colors.onSecondaryContainer,
                        modifier = Modifier.size(44.dp),
                    )
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(116.dp)
                        .offset(x = (-42).dp)
                        .clip(CircleShape)
                        .background(if (isNothing) tokens.surface1 else colors.primaryContainer)
                        .border(BorderStroke(3.dp, if (isNothing) fgColor.copy(alpha = 0.9f) else colors.primary), CircleShape),
                ) {
                    if (!avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = avatarUrl,
                            contentDescription = "Your profile",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        val initial = if (isChorusSignedIn) {
                            savedName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "B"
                        } else {
                            "B"
                        }
                        Text(
                            text = initial,
                            style = MaterialTheme.typography.displaySmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isNothing) tokens.accentRed else colors.onPrimaryContainer,
                        )
                    }
                }
            }

            Spacer(Modifier.height(32.dp))

            Text(
                text = "Invite friends to Blend",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.ExtraBold,
                color = fgColor,
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = "Invite up to 10 friends to a Blend, a shared playlist that updates automatically based on all of your music tastes.",
                style = MaterialTheme.typography.bodyLarge,
                color = fgColor.copy(alpha = 0.86f),
                textAlign = TextAlign.Center,
            )

            Spacer(Modifier.height(14.dp))

            Text(
                text = if (isChorusSignedIn) {
                    "Note: Once a friend joins, the Blend playlist appears automatically in everyone's Library. Share the same code with more friends to update it dynamically. Blends are auto-generated — you can save songs out to your own playlists anytime."
                } else {
                    "A Chorus account is required to create or join a Blend. Sign in or create an account to continue."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (isChorusSignedIn) mutedColor else if (isNothing) tokens.accentRed else colors.primary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 8.dp),
            )

            Spacer(Modifier.height(34.dp))

            Button(
                onClick = {
                    if (!isChorusSignedIn) {
                        showAuthSheet = true
                    } else {
                        val accountDisplayName = savedName.ifBlank { "Chorus User" }
                        scope.launch {
                            creating = true
                            val link = try {
                                onCreateInviteLink(accountDisplayName)
                            } finally {
                                creating = false
                            }
                            if (!link.isNullOrBlank()) {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "$accountDisplayName invited you to join their Chorus Blend! Use code: $link")
                                }
                                context.startActivity(Intent.createChooser(send, "Invite to Chorus Blend"))
                            }
                        }
                    }
                },
                enabled = !creating,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isNothing) tokens.accentRed else colors.primary,
                    contentColor = if (isNothing) tokens.canvas else colors.onPrimary,
                ),
                modifier = Modifier
                    .height(50.dp)
                    .width(if (isChorusSignedIn) 168.dp else 210.dp),
            ) {
                if (creating) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = if (isNothing) tokens.canvas else colors.onPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                } else {
                    Text(
                        text = if (isChorusSignedIn) "Invite" else "Sign in to Blend",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = "Have an invite code? Join a Blend",
                style = MaterialTheme.typography.labelLarge,
                color = if (isNothing) mutedColor else colors.primary,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .clickable {
                        if (isChorusSignedIn) {
                            joinInput = ""
                            joinError = null
                            showJoinDialog = true
                        } else {
                            showAuthSheet = true
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }

    if (showNameDialog) {
        BlendNameDialog(
            initialName = savedName,
            onDismiss = { showNameDialog = false },
            onConfirm = { enteredName ->
                showNameDialog = false
                BlendStore.setDisplayName(context, enteredName)
                BlendStore.getOrCreateUserId(context)
                scope.launch {
                    creating = true
                    val link = try {
                        onCreateInviteLink(enteredName)
                    } finally {
                        creating = false
                    }
                    if (!link.isNullOrBlank()) {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "$enteredName invited you to join their Chorus Blend! Use code: $link")
                        }
                        context.startActivity(Intent.createChooser(send, "Invite to Chorus Blend"))
                    }
                }
            },
        )
    }

    if (showJoinDialog) {
        val clipboardManager = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
        val isNothingJoin = MaterialTheme.isNothingTheme
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join a Chorus Blend") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter or paste the invite code shared by a friend.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = joinInput,
                        onValueChange = {
                            joinInput = it
                            joinError = null
                        },
                        singleLine = true,
                        label = { Text("Invite code") },
                        placeholder = { Text("Enter invite code") },
                        leadingIcon = {
                            Icon(
                                painter = painterResource(R.drawable.link),
                                contentDescription = null,
                            )
                        },
                        trailingIcon = {
                            if (joinInput.isNotBlank()) {
                                androidx.compose.material3.IconButton(onClick = {
                                    joinInput = ""
                                    joinError = null
                                }) {
                                    Icon(
                                        painter = painterResource(R.drawable.close),
                                        contentDescription = "Clear",
                                    )
                                }
                            } else {
                                TextButton(
                                    onClick = {
                                        val pasted = clipboardManager?.primaryClip
                                            ?.getItemAt(0)
                                            ?.text
                                            ?.toString()
                                            ?.trim()
                                            .orEmpty()
                                        if (pasted.isNotBlank()) {
                                            joinInput = pasted
                                            joinError = null
                                        }
                                    },
                                ) {
                                    Text("Paste")
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = if (isNothingJoin) pushkar.chorus.music.ui.theme.NothingRed else MaterialTheme.colorScheme.onSurface,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        ),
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
                    Text("Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJoinDialog = false }) {
                    Text("Cancel")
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
