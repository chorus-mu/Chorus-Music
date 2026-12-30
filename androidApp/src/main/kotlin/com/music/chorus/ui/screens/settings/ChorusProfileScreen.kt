package pushkar.chorus.music.ui.screens.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import coil3.compose.AsyncImage
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.sync.AvatarSync
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.launch
import pushkar.chorus.music.LocalDatabase
import pushkar.chorus.music.LocalPlayerAwareWindowInsets
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.AppTopBarTitle
import pushkar.chorus.music.ui.component.TopBarBackButton
import pushkar.chorus.music.ui.component.TopBarHazeOverlay
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.subtleButtonWash
import pushkar.chorus.music.ui.theme.nothing
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChorusProfileScreen(
    navController: NavController,
    scrollBehavior: TopAppBarScrollBehavior,
) {
    val context = LocalContext.current
    val database = LocalDatabase.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val hazeState = remember { HazeState() }

    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val events by database.events().collectAsState(initial = emptyList())
    val likedCount by database.likedSongsCount().collectAsState(initial = 0)

    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var savedEmailMasked by remember { mutableStateOf<String?>(null) }
    var hasSavedEmail by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var isUploadingAvatar by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }
    var showSignOutConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isDeleting by remember { mutableStateOf(false) }
    var showPasswordSection by remember { mutableStateOf(false) }
    var otpSent by remember { mutableStateOf(false) }
    var resetOtp by remember { mutableStateOf("") }
    val newPasswordState = remember { TextFieldState() }
    var newPasswordVisible by remember { mutableStateOf(false) }
    var isResettingPassword by remember { mutableStateOf(false) }
    var passwordFeedback by remember { mutableStateOf<String?>(null) }
    var passwordFeedbackIsError by remember { mutableStateOf(false) }

    LaunchedEffect(chorusAccount?.userId, chorusAccount?.displayName) {
        val acct = chorusAccount
        if (acct != null && displayName.isEmpty()) {
            displayName = acct.displayName.ifBlank { acct.username }
        }
        if (acct != null) {
            ChorusAccountManager.refreshMe(context).onSuccess { user ->
                savedEmailMasked = user.emailMasked
                hasSavedEmail = user.hasEmail
            }
        }
    }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            isUploadingAvatar = true
            feedbackMessage = null
            scope.launch {
                val res = AvatarSync.uploadFromUri(context, uri)
                isUploadingAvatar = false
                if (res.isSuccess) {
                    feedbackIsError = false
                    feedbackMessage = "Avatar updated"
                } else {
                    feedbackIsError = true
                    feedbackMessage = res.exceptionOrNull()?.message ?: "Could not upload avatar. Please try again."
                }
            }
        }
    }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val hasWash = !isNothing && LocalGradientWashPreset.current != null
    val cardColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    val fieldColor = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f)
    val cardBorder = if (isNothing) BorderStroke(1.dp, tokens.border) else null
    val cardShape = RoundedCornerShape(if (isNothing) tokens.cardRadius else 24.dp)

    val avatarUrl = AvatarSync.resolveAvatarUrl(chorusAccount?.avatarUrl)
    val recentSongs = remember(events) { events.distinctBy { it.song.id }.take(5) }
    val uniqueSongsPlayed = remember(events) { events.map { it.song.id }.distinct().size }
    val totalPlayMs = remember(events) { events.sumOf { it.event.playTime } }
    val formattedListenTime = remember(totalPlayMs) {
        val minutes = totalPlayMs / 60_000L
        if (minutes >= 60) {
            String.format(Locale.getDefault(), "%.1fh", minutes / 60.0)
        } else {
            "${minutes}m"
        }
    }

    Scaffold(
        topBar = {
            Box(modifier = Modifier.fillMaxWidth()) {
                TopBarHazeOverlay(hazeState = hazeState, visible = scrollState.value > 0)
                CenterAlignedTopAppBar(
                    title = { AppTopBarTitle(text = "Profile") },
                    navigationIcon = { TopBarBackButton(navController) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                    ),
                )
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .hazeSource(state = hazeState)
                .windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(
                        WindowInsetsSides.Horizontal,
                    ),
                )
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Spacer(Modifier.height(padding.calculateTopPadding() + 4.dp))

            // Hero avatar & identity card
            Surface(
                shape = cardShape,
                color = if (hasWash) Color.Transparent else cardColor,
                border = cardBorder,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (hasWash) {
                            Modifier.subtleButtonWash(
                                baseColor = cardColor,
                                shape = cardShape,
                                isPrimary = false,
                            )
                        } else {
                            Modifier
                        }
                    ),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clickable(enabled = !isUploadingAvatar && chorusAccount != null) {
                                avatarPicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                isUploadingAvatar -> CircularProgressIndicator(
                                    modifier = Modifier.size(28.dp),
                                    strokeWidth = 2.5.dp,
                                    color = accent,
                                )
                                !avatarUrl.isNullOrBlank() -> AsyncImage(
                                    model = avatarUrl,
                                    contentDescription = "Profile avatar",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Person,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(44.dp),
                                )
                            }
                        }
                        Surface(
                            shape = CircleShape,
                            color = accent,
                            modifier = Modifier
                                .size(30.dp)
                                .align(Alignment.BottomEnd),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.CameraAlt,
                                    contentDescription = "Change avatar",
                                    tint = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }

                    Text(
                        text = chorusAccount?.displayName?.ifBlank { chorusAccount?.username.orEmpty() }
                            ?: "Chorus Account",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    chorusAccount?.username?.takeIf { it.isNotBlank() }?.let { uname ->
                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = "@$uname",
                                style = MaterialTheme.typography.labelMedium,
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                        }
                    }
                    Text(
                        text = "Tap your photo to upload a new avatar",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Edit profile card (tonal borderless fields)
            if (chorusAccount != null) {
                Surface(
                    shape = cardShape,
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = if (isNothing) "EDIT PROFILE" else "Edit Profile",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        TextField(
                            value = displayName,
                            onValueChange = { if (it.length <= 48) displayName = it },
                            label = { Text("Display name") },
                            leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                            singleLine = true,
                            shape = RoundedCornerShape(18.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = fieldColor,
                                unfocusedContainerColor = fieldColor,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        var emailVerifySent by remember { mutableStateOf(false) }
                        var emailVerifyOtp by remember { mutableStateOf("") }
                        var isVerifyingEmail by remember { mutableStateOf(false) }
                        var emailResendCooldownSec by remember { mutableStateOf(0) }
                        val isProfileForeground = pushkar.chorus.music.ui.utils.rememberIsForeground()
                        LaunchedEffect(isProfileForeground) {
                            if (isProfileForeground) {
                                ChorusAccountManager.refreshMe(context)
                                    .onSuccess { refreshed ->
                                        savedEmailMasked = refreshed.emailMasked ?: savedEmailMasked
                                        hasSavedEmail = refreshed.hasEmail
                                    }
                            }
                        }
                        LaunchedEffect(emailResendCooldownSec) {
                            if (emailResendCooldownSec > 0) {
                                kotlinx.coroutines.delay(1_000L)
                                emailResendCooldownSec -= 1
                            }
                        }

                        if (hasSavedEmail && !savedEmailMasked.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = fieldColor,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                ) {
                                    Icon(Icons.Rounded.Email, contentDescription = null, tint = accent)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = savedEmailMasked.orEmpty(),
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "Recovery email linked",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = accent,
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            email = ""
                                            emailVerifySent = false
                                            emailVerifyOtp = ""
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.edit),
                                            contentDescription = "Edit recovery email",
                                            tint = accent,
                                        )
                                    }
                                }
                            }
                        }

                        TextField(
                            value = email,
                            onValueChange = {
                                if (it.length <= 254) {
                                    email = it
                                    emailVerifySent = false
                                    emailVerifyOtp = ""
                                }
                            },
                            label = { Text("Recovery email") },
                            placeholder = {
                                Text(
                                    if (!savedEmailMasked.isNullOrBlank()) "Saved: $savedEmailMasked"
                                    else "Used for account recovery & reset codes",
                                )
                            },
                            supportingText = if (hasSavedEmail && !savedEmailMasked.isNullOrBlank()) {
                                { Text("Linked: $savedEmailMasked · leave blank to keep current") }
                            } else {
                                { Text("Add an email and verify it with a 6-digit code") }
                            },
                            leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            shape = RoundedCornerShape(18.dp),
                            colors = TextFieldDefaults.colors(
                                focusedContainerColor = fieldColor,
                                unfocusedContainerColor = fieldColor,
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        if (emailVerifySent) {
                            TextField(
                                value = emailVerifyOtp,
                                onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) emailVerifyOtp = it },
                                label = { Text("6-digit verification code") },
                                leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                shape = RoundedCornerShape(18.dp),
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = fieldColor,
                                    unfocusedContainerColor = fieldColor,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                    disabledIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Button(
                                onClick = {
                                    if (isVerifyingEmail) return@Button
                                    if (emailVerifyOtp.length != 6) {
                                        feedbackIsError = true
                                        feedbackMessage = "Enter the 6-digit code sent to your email."
                                        return@Button
                                    }
                                    isVerifyingEmail = true
                                    feedbackMessage = null
                                    scope.launch {
                                        ChorusAccountManager.confirmEmailVerification(context, emailVerifyOtp)
                                            .onSuccess { updated ->
                                                val verifiedDisplay = updated.emailMasked ?: email.trim()
                                                isVerifyingEmail = false
                                                emailVerifySent = false
                                                emailVerifyOtp = ""
                                                savedEmailMasked = verifiedDisplay
                                                hasSavedEmail = true
                                                email = ""
                                                feedbackIsError = false
                                                feedbackMessage = "Email verified: $verifiedDisplay"
                                            }
                                            .onFailure { err ->
                                                isVerifyingEmail = false
                                                feedbackIsError = true
                                                feedbackMessage = err.message ?: "Invalid verification code."
                                            }
                                    }
                                },
                                enabled = !isVerifyingEmail,
                                shape = RoundedCornerShape(18.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = accent),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                            ) {
                                Text(if (isVerifyingEmail) "Verifying…" else "Verify & save email", fontWeight = FontWeight.SemiBold)
                            }
                        }

                        feedbackMessage?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (feedbackIsError) MaterialTheme.colorScheme.error else accent,
                            )
                        }

                        Button(
                            onClick = {
                                if (isSaving) return@Button
                                isSaving = true
                                feedbackMessage = null
                                scope.launch {
                                    val newEmail = email.trim()
                                    if (newEmail.isNotEmpty()) {
                                        // Update display name if changed, then require real 6-digit OTP to verify email
                                        if (displayName.trim().isNotBlank()) {
                                            val _ = ChorusAccountManager.updateProfile(
                                                context = context,
                                                displayName = displayName.trim(),
                                            )
                                        }
                                        ChorusAccountManager.requestEmailVerification(context, newEmail)
                                            .onSuccess { msg ->
                                                isSaving = false
                                                emailVerifySent = true
                                                emailVerifyOtp = ""
                                                emailResendCooldownSec = 60
                                                feedbackIsError = false
                                                feedbackMessage = msg
                                            }
                                            .onFailure { err ->
                                                isSaving = false
                                                feedbackIsError = true
                                                feedbackMessage = err.message ?: "Could not send verification code."
                                            }
                                    } else {
                                        val result = ChorusAccountManager.updateProfile(
                                            context = context,
                                            displayName = displayName.trim().ifBlank { null },
                                        )
                                        isSaving = false
                                        result
                                            .onSuccess {
                                                feedbackIsError = false
                                                feedbackMessage = "Profile saved"
                                            }
                                            .onFailure { err ->
                                                feedbackIsError = true
                                                feedbackMessage = err.message ?: "Could not save profile"
                                            }
                                    }
                                }
                            },
                            enabled = !isSaving && (email.isBlank() || emailResendCooldownSec == 0),
                            shape = RoundedCornerShape(18.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = accent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Text(
                                    text = when {
                                        email.isNotBlank() && emailResendCooldownSec > 0 ->
                                            "Resend code (${emailResendCooldownSec}s)"
                                        email.isNotBlank() -> "Send verification code"
                                        else -> "Save changes"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                }
            }

            // Listening stats preview
            Surface(
                shape = cardShape,
                color = cardColor,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isNothing) "LISTENING STATS" else "Listening Stats",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { navController.navigate("stats") }) {
                            Text("View all", color = accent)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ProfileStatTile(
                            label = "Listened",
                            value = formattedListenTime,
                            background = fieldColor,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatTile(
                            label = "Songs",
                            value = uniqueSongsPlayed.toString(),
                            background = fieldColor,
                            modifier = Modifier.weight(1f),
                        )
                        ProfileStatTile(
                            label = "Liked",
                            value = likedCount.toString(),
                            background = fieldColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }

            // Recent history preview
            Surface(
                shape = cardShape,
                color = cardColor,
                border = cardBorder,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (isNothing) "RECENT HISTORY" else "Recent History",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                        )
                        TextButton(onClick = { navController.navigate("history") }) {
                            Text("See all", color = accent)
                        }
                    }

                    if (recentSongs.isEmpty()) {
                        Text(
                            text = "Play a few songs and your recent history will appear here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        recentSongs.forEach { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(fieldColor)
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                AsyncImage(
                                    model = entry.song.thumbnailUrl,
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(10.dp)),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.song.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = entry.song.artists.joinToString { it.name },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Security & Password (OTP verified via recovery email)
            if (chorusAccount != null) {
                Surface(
                    shape = cardShape,
                    color = cardColor,
                    border = cardBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = if (isNothing) "SECURITY" else "Security",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                            )
                            TextButton(
                                onClick = {
                                    showPasswordSection = !showPasswordSection
                                    passwordFeedback = null
                                },
                            ) {
                                Text(
                                    text = if (showPasswordSection) "Close" else "Change password",
                                    color = accent,
                                )
                            }
                        }

                        if (!showPasswordSection) {
                            Text(
                                text = "Change or recover your password using a 6-digit code sent to your email or signed-in Chorus devices.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            var checkingCode by remember { mutableStateOf(false) }
                            var checkStatus by remember { mutableStateOf<String?>(null) }
                            var foundChallenge by remember { mutableStateOf<com.music.chorus.auth.SecurityChallenge?>(null) }
                            var generatingBackup by remember { mutableStateOf(false) }
                            var backupCodes by remember { mutableStateOf<List<String>?>(null) }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                TextButton(
                                    onClick = {
                                        if (checkingCode) return@TextButton
                                        checkingCode = true
                                        checkStatus = null
                                        scope.launch {
                                            ChorusAccountManager.fetchPendingSecurityChallenge(context)
                                                .onSuccess { challenge ->
                                                    checkingCode = false
                                                    if (challenge != null) {
                                                        foundChallenge = challenge
                                                    } else {
                                                        checkStatus = "No pending security codes right now."
                                                    }
                                                }
                                                .onFailure { err ->
                                                    checkingCode = false
                                                    checkStatus = err.message ?: "Could not check right now."
                                                }
                                        }
                                    },
                                ) {
                                    Text(
                                        text = if (checkingCode) "Checking…" else "Check for codes",
                                        color = accent,
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        if (generatingBackup) return@TextButton
                                        generatingBackup = true
                                        checkStatus = null
                                        scope.launch {
                                            ChorusAccountManager.generateRecoveryCodes(context)
                                                .onSuccess { codes ->
                                                    generatingBackup = false
                                                    backupCodes = codes
                                                }
                                                .onFailure { err ->
                                                    generatingBackup = false
                                                    checkStatus = err.message ?: "Could not generate backup codes."
                                                }
                                        }
                                    },
                                ) {
                                    Text(
                                        text = if (generatingBackup) "Generating…" else "Backup codes",
                                        color = accent,
                                    )
                                }
                            }
                            backupCodes?.let { codes ->
                                AlertDialog(
                                    onDismissRequest = { backupCodes = null },
                                    title = { Text("Save your backup codes") },
                                    text = {
                                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text(
                                                text = "Each code works once if you lose both your email and signed-in devices. Save them somewhere safe — they won't be shown again.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHigh,
                                                modifier = Modifier.fillMaxWidth(),
                                            ) {
                                                Text(
                                                    text = codes.chunked(2).joinToString("\n") { it.joinToString("    ") },
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(14.dp),
                                                )
                                            }
                                        }
                                    },
                                    confirmButton = {
                                        TextButton(
                                            onClick = {
                                                val cb = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                                cb?.setPrimaryClip(android.content.ClipData.newPlainText("Chorus Backup Codes", codes.joinToString("\n")))
                                                backupCodes = null
                                            },
                                        ) {
                                            Text("Copy all", color = accent)
                                        }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { backupCodes = null }) {
                                            Text("Done")
                                        }
                                    },
                                )
                            }
                            checkStatus?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            foundChallenge?.let { challenge ->
                                com.music.chorus.auth.SecurityChallengeDialog(
                                    challenge = challenge,
                                    onDismiss = { foundChallenge = null },
                                    onDenied = { foundChallenge = null },
                                )
                            }
                        } else {
                            if (!otpSent) {
                                Text(
                                    text = "We'll send a 6-digit verification code to your linked recovery email for account recovery or password reset.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        val uname = chorusAccount?.username.orEmpty()
                                        if (isResettingPassword || uname.isBlank()) return@Button
                                        isResettingPassword = true
                                        passwordFeedback = null
                                        scope.launch {
                                            ChorusAccountManager.requestPasswordReset(uname)
                                                .onSuccess { msg ->
                                                    isResettingPassword = false
                                                    otpSent = true
                                                    passwordFeedbackIsError = false
                                                    passwordFeedback = msg
                                                }
                                                .onFailure { err ->
                                                    isResettingPassword = false
                                                    passwordFeedbackIsError = true
                                                    passwordFeedback = err.message ?: "Could not send code."
                                                }
                                        }
                                    },
                                    enabled = !isResettingPassword,
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                ) {
                                    if (isResettingPassword) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        Text("Send verification code", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            } else {
                                TextField(
                                    value = resetOtp,
                                    onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) resetOtp = it },
                                    label = { Text("6-digit code") },
                                    leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = fieldColor,
                                        unfocusedContainerColor = fieldColor,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                    ),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                SecureTextField(
                                    state = newPasswordState,
                                    label = { Text("New password") },
                                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                                    shape = RoundedCornerShape(18.dp),
                                    colors = TextFieldDefaults.colors(
                                        focusedContainerColor = fieldColor,
                                        unfocusedContainerColor = fieldColor,
                                        focusedIndicatorColor = Color.Transparent,
                                        unfocusedIndicatorColor = Color.Transparent,
                                        disabledIndicatorColor = Color.Transparent,
                                    ),
                                    textObfuscationMode = if (newPasswordVisible) {
                                        TextObfuscationMode.Visible
                                    } else {
                                        TextObfuscationMode.RevealLastTyped
                                    },
                                    trailingIcon = {
                                        TextButton(onClick = { newPasswordVisible = !newPasswordVisible }) {
                                            Text(if (newPasswordVisible) "Hide" else "Show")
                                        }
                                    },
                                    supportingText = { Text("At least 8 characters") },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = {
                                        val uname = chorusAccount?.username.orEmpty()
                                        val newPw = newPasswordState.text.toString()
                                        if (isResettingPassword || uname.isBlank()) return@Button
                                        when {
                                            !Regex("^\\d{6}$").matches(resetOtp.trim()) -> {
                                                passwordFeedbackIsError = true
                                                passwordFeedback = "Enter the 6-digit code from your email."
                                            }
                                            newPw.length < 8 -> {
                                                passwordFeedbackIsError = true
                                                passwordFeedback = "New password must be at least 8 characters."
                                            }
                                            else -> {
                                                isResettingPassword = true
                                                passwordFeedback = null
                                                scope.launch {
                                                    ChorusAccountManager.resetPassword(
                                                        context = context,
                                                        username = uname,
                                                        otp = resetOtp.trim(),
                                                        newPassword = newPw,
                                                    )
                                                        .onSuccess {
                                                            isResettingPassword = false
                                                            newPasswordState.clearText()
                                                            resetOtp = ""
                                                            otpSent = false
                                                            showPasswordSection = false
                                                            feedbackIsError = false
                                                            feedbackMessage = "Password updated"
                                                        }
                                                        .onFailure { err ->
                                                            isResettingPassword = false
                                                            passwordFeedbackIsError = true
                                                            passwordFeedback = err.message ?: "Could not update password."
                                                        }
                                                }
                                            }
                                        }
                                    },
                                    enabled = !isResettingPassword,
                                    shape = RoundedCornerShape(18.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = accent),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                ) {
                                    if (isResettingPassword) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp,
                                            color = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                                        )
                                    } else {
                                        Text("Update password", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        otpSent = false
                                        resetOtp = ""
                                        passwordFeedback = null
                                    },
                                    modifier = Modifier.align(Alignment.CenterHorizontally),
                                ) {
                                    Text("Resend code", color = accent)
                                }
                            }

                            passwordFeedback?.let { msg ->
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (passwordFeedbackIsError) MaterialTheme.colorScheme.error else accent,
                                )
                            }
                        }
                    }
                }
            }

            if (chorusAccount != null) {
                val (ytmLinked, onYtmLinkedChange) = pushkar.chorus.music.utils.rememberPreference(
                    pushkar.chorus.music.constants.YtmLinkedToChorusKey,
                    defaultValue = false,
                )
                val (innerTubeCookie, _) = pushkar.chorus.music.utils.rememberPreference(
                    pushkar.chorus.music.constants.InnerTubeCookieKey,
                    defaultValue = "",
                )
                val cookieMap = remember(innerTubeCookie) {
                    com.music.innertube.utils.parseCookieString(innerTubeCookie)
                }
                val hasYtmSession =
                    "SAPISID" in cookieMap ||
                        "__Secure-3PAPISID" in cookieMap ||
                        "__Secure-1PAPISID" in cookieMap
                val isYtmReady = ytmLinked && hasYtmSession
                var showYtmLinkDialog by remember { mutableStateOf(false) }

                Surface(
                    shape = cardShape,
                    color = cardColor,
                    border = cardBorder,
                    onClick = { showYtmLinkDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "YouTube Music",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = when {
                                    isYtmReady -> "Linked for playback & library sync"
                                    hasYtmSession -> "Signed in — tap to link with @${chorusAccount?.username.orEmpty()}"
                                    else -> "Optional — tap to link your YouTube Music library"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (isYtmReady) {
                            Surface(
                                shape = CircleShape,
                                color = accent.copy(alpha = 0.16f),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(accent),
                                    )
                                    Text(
                                        text = "Linked",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = accent,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = "Link",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (showYtmLinkDialog) {
                    AlertDialog(
                        onDismissRequest = { showYtmLinkDialog = false },
                        title = {
                            Text(
                                when {
                                    isYtmReady -> "YouTube Music linked"
                                    else -> "Link YouTube Music"
                                },
                            )
                        },
                        text = {
                            Text(
                                when {
                                    isYtmReady ->
                                        "Your YouTube Music playlists, likes, albums, and artists are linked to @${chorusAccount?.username.orEmpty()} for playback. Cookies stay strictly on this device, and your Chorus name & avatar stay separate."
                                    hasYtmSession ->
                                        "Link your existing YouTube Music login to @${chorusAccount?.username.orEmpty()} so Chorus can stream your full catalog, playlists, and likes. Cookies stay on this device, and your Chorus name & avatar stay separate."
                                    else ->
                                        "Sign in to YouTube Music to link your playlists, likes, albums, and artists with @${chorusAccount?.username.orEmpty()}. Your Google cookies stay strictly on-device, and your Chorus name & avatar are never copied."
                                },
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showYtmLinkDialog = false
                                    when {
                                        isYtmReady -> {
                                            com.music.innertube.YouTube.useLoginForBrowse = false
                                            onYtmLinkedChange(false)
                                        }
                                        hasYtmSession -> {
                                            com.music.innertube.YouTube.useLoginForBrowse = true
                                            pushkar.chorus.music.utils.YTPlayerUtils.onSessionChanged()
                                            onYtmLinkedChange(true)
                                        }
                                        else -> {
                                            navController.navigate("login")
                                        }
                                    }
                                },
                            ) {
                                Text(
                                    text = when {
                                        isYtmReady -> "Unlink"
                                        hasYtmSession -> "Link now"
                                        else -> "Continue to sign in"
                                    },
                                    color = if (isYtmReady) MaterialTheme.colorScheme.error else accent,
                                )
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showYtmLinkDialog = false }) {
                                Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
                            }
                        },
                    )
                }

                Surface(
                    shape = cardShape,
                    color = cardColor,
                    border = cardBorder,
                    onClick = { navController.navigate("account_stats") },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Account stats & history",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "Your listening summary and recent plays",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = "View",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                    }
                }

                var showClearDataConfirm by remember { mutableStateOf(false) }
                OutlinedButton(
                    onClick = { showClearDataConfirm = true },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Clear account data", color = MaterialTheme.colorScheme.error)
                }
                if (showClearDataConfirm) {
                    val activeAcct = chorusAccount
                    AlertDialog(
                        onDismissRequest = { showClearDataConfirm = false },
                        title = { Text("Clear data for @${activeAcct?.username.orEmpty()}?") },
                        text = {
                            Text(
                                "This removes all local playlists, Spotify/CSV imports, liked songs, and Account stats & history for @${activeAcct?.username.orEmpty()}, clears pending server codes, and invalidates all previously exported signed backups. Your @${activeAcct?.username.orEmpty()} login stays active and Guest data is untouched.",
                            )
                        },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showClearDataConfirm = false
                                    if (activeAcct != null) {
                                        scope.launch {
                                            val _ = runCatching {
                                                ChorusAccountManager.clearAccountDataOnServer(context)
                                            }
                                            com.music.chorus.auth.ChorusWorkspace.clearWorkspaceData(context, activeAcct.userId)
                                            // Keep user signed in inside a fresh empty workspace
                                            val token = ChorusAccountManager.getSessionToken(context)
                                            if (!token.isNullOrBlank()) {
                                                ChorusAccountManager.refreshMe(context)
                                            }
                                            com.music.chorus.auth.ChorusWorkspace.restartApp(context)
                                        }
                                    }
                                },
                            ) {
                                Text("Clear data", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showClearDataConfirm = false }) {
                                Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
                            }
                        },
                    )
                }

                OutlinedButton(
                    onClick = { showSignOutConfirm = true },
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) {
                    Text("Sign out", color = MaterialTheme.colorScheme.onSurface)
                }

                TextButton(
                    onClick = { showDeleteConfirm = true },
                    enabled = !isDeleting,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = if (isDeleting) "Deleting account…" else "Delete account",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Spacer(
                Modifier.windowInsetsPadding(
                    LocalPlayerAwareWindowInsets.current.only(WindowInsetsSides.Bottom),
                ),
            )
        }
    }

    if (showDeleteConfirm) {
        pushkar.chorus.music.ui.component.DefaultDialog(
            onDismiss = { showDeleteConfirm = false },
            title = { Text("Delete Chorus account?") },
            buttons = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        isDeleting = true
                        scope.launch {
                            ChorusAccountManager.deleteAccount(context)
                                .onSuccess {
                                    isDeleting = false
                                    navController.navigateUp()
                                }
                                .onFailure { err ->
                                    isDeleting = false
                                    feedbackIsError = true
                                    feedbackMessage = err.message ?: "Could not delete account."
                                }
                        }
                    },
                ) {
                    Text("Delete forever", color = MaterialTheme.colorScheme.error)
                }
            },
        ) {
            Text(
                text = "This permanently deletes your Chorus username, profile, and avatar. Your local downloads and listening history stay on this device.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }

    if (showSignOutConfirm) {
        pushkar.chorus.music.ui.component.DefaultDialog(
            onDismiss = { showSignOutConfirm = false },
            title = { Text("Sign out of Chorus?") },
            buttons = {
                TextButton(onClick = { showSignOutConfirm = false }) {
                    Text(androidx.compose.ui.res.stringResource(android.R.string.cancel))
                }
                TextButton(
                    onClick = {
                        showSignOutConfirm = false
                        scope.launch {
                            ChorusAccountManager.logout(context)
                            navController.navigateUp()
                        }
                    },
                ) {
                    Text("Sign out", color = MaterialTheme.colorScheme.error)
                }
            },
        ) {
            Text(
                text = "Your local listening history and downloads will stay on this device.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ProfileStatTile(
    label: String,
    value: String,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = background,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}
