package pushkar.chorus.music.ui.component

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch
import pushkar.chorus.music.blend.BlendStore
import com.music.chorus.sync.AvatarSync
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

/**
 * Required display name dialog (+ optional server-synced avatar picker) for creating/joining a Chorus Blend.
 * Works identically for BOTH logged-in and non-login (guest) users with zero hard-coded colors.
 */
@Composable
fun BlendNameDialog(
    inviterName: String? = null,
    initialName: String = "",
    isSubmitting: Boolean = false,
    errorMessage: String? = null,
    onDismiss: () -> Unit,
    onConfirm: (displayName: String) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val colors = MaterialTheme.colorScheme
    var name by remember(initialName) { mutableStateOf(initialName) }
    var avatarRaw by remember { mutableStateOf(BlendStore.getAvatarUrl(context)) }
    var uploadingAvatar by remember { mutableStateOf(false) }
    val valid = name.trim().isNotEmpty()
    val isJoin = !inviterName.isNullOrBlank()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                uploadingAvatar = true
                AvatarSync.uploadFromUri(context, uri)
                    .onSuccess { uploaded -> avatarRaw = uploaded }
                uploadingAvatar = false
            }
        }
    }

    Dialog(onDismissRequest = { if (!isSubmitting) onDismiss() }) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = if (isNothing) tokens.surface1 else colors.surfaceContainerHigh,
            border = if (isNothing) BorderStroke(tokens.borderWidth, tokens.border) else null,
            tonalElevation = if (isNothing) 0.dp else 6.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = if (isJoin) "Join $inviterName's Blend" else "Create Chorus Blend",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isNothing) tokens.textPrimary else colors.onSurface,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val resolved = remember(avatarRaw) { AvatarSync.resolveAvatarUrl(avatarRaw) }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(if (isNothing) tokens.surface2 else colors.primaryContainer)
                            .clickable { picker.launch("image/*") },
                    ) {
                        if (!resolved.isNullOrBlank()) {
                            AsyncImage(
                                model = resolved,
                                contentDescription = "Your avatar",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            androidx.compose.material3.Icon(
                                imageVector = Icons.Rounded.AddAPhoto,
                                contentDescription = "Add photo",
                                tint = if (isNothing) tokens.accentRed else colors.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Text(
                        text = if (uploadingAvatar) "Uploading photo..." else "Tap to add a photo (JPG, PNG, WebP). Synced across Blend & Jamming.",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                Text(
                    text = if (isJoin) {
                        "Enter your username so everyone in the Blend sees it. No login required."
                    } else {
                        "Enter the username your friends will see on the Blend link and playlist. No login required."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isNothing) tokens.textSecondary else colors.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 48) name = it },
                    label = { Text("Username") },
                    placeholder = { Text("Enter username") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.error,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Button(
                    onClick = { onConfirm(name.trim()) },
                    enabled = valid && !isSubmitting,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isNothing) tokens.accentRed else colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        when {
                            isSubmitting && isJoin -> "Joining Blend..."
                            isSubmitting -> "Creating Link..."
                            isJoin -> "Join Blend"
                            else -> "Create & Share Link"
                        },
                    )
                }
                OutlinedButton(
                    onClick = onDismiss,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, if (isNothing) tokens.border else colors.outline),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Cancel", color = if (isNothing) tokens.textPrimary else colors.onSurface)
                }
            }
        }
    }
}
