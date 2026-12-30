package pushkar.chorus.music.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AlternateEmail
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Email
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.auth.ChorusUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.ui.component.rememberExpandedSheetState
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

private enum class AuthSheetMode {
    SIGN_IN,
    SIGN_UP,
    FORGOT_REQUEST,
    FORGOT_CONFIRM,
    FORGOT_USERNAME,
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChorusAuthSheet(
    onDismiss: () -> Unit,
    onAuthenticated: (ChorusUser) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val sheetState = rememberExpandedSheetState()

    var mode by remember { mutableStateOf(AuthSheetMode.SIGN_IN) }
    var username by remember { mutableStateOf("") }
    var turnstileEnabled by remember { mutableStateOf(false) }
    var turnstileToken by remember { mutableStateOf("") }
    var turnstileResetKey by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        turnstileEnabled = ChorusAccountManager.isTurnstileEnabled()
    }
    LaunchedEffect(mode) {
        turnstileToken = ""
    }
    var displayName by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var resetOtp by remember { mutableStateOf("") }
    var resetChannel by remember { mutableStateOf("both") }
    var resendCooldownSec by remember { mutableStateOf(0) }
    LaunchedEffect(resendCooldownSec) {
        if (resendCooldownSec > 0) {
            delay(1_000L)
            resendCooldownSec -= 1
        }
    }
    val passwordState = remember { TextFieldState() }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }
    var usernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var checkingUsername by remember { mutableStateOf(false) }

    val normalizedUsername = remember(username) {
        username.trim().lowercase().removePrefix("@")
    }
    val usernameValid = remember(normalizedUsername) {
        Regex("^[a-z0-9._]{3,24}$").matches(normalizedUsername)
    }

    LaunchedEffect(mode, normalizedUsername) {
        usernameAvailable = null
        if (mode != AuthSheetMode.SIGN_UP || !usernameValid) {
            checkingUsername = false
            return@LaunchedEffect
        }
        checkingUsername = true
        delay(350)
        ChorusAccountManager.checkUsername(normalizedUsername)
            .onSuccess { usernameAvailable = it }
            .onFailure { usernameAvailable = null }
        checkingUsername = false
    }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val fieldBg = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHigh
    val fieldShape = RoundedCornerShape(18.dp)
    val fieldColors = TextFieldDefaults.colors(
        focusedContainerColor = fieldBg,
        unfocusedContainerColor = fieldBg,
        disabledContainerColor = fieldBg.copy(alpha = 0.6f),
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
    )

    val submit: () -> Unit = {
        val password = passwordState.text.toString()
        if (!isSubmitting) {
            errorMessage = null
            infoMessage = null
            when (mode) {
                AuthSheetMode.SIGN_IN, AuthSheetMode.SIGN_UP -> {
                    val isSignUp = mode == AuthSheetMode.SIGN_UP
                    when {
                        !usernameValid -> errorMessage = "Username must be 3–24 characters (a–z, 0–9, . or _)."
                        password.length < (if (isSignUp) 8 else 1) -> errorMessage = "Password must be at least 8 characters."
                        password.length > 128 -> errorMessage = "Password must be 128 characters or fewer."
                        isSignUp && !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() ->
                            errorMessage = "Please enter a valid email address."
                        else -> {
                            isSubmitting = true
                            focusManager.clearFocus()
                            scope.launch {
                                val result = if (isSignUp) {
                                    ChorusAccountManager.register(
                                        context = context,
                                        username = normalizedUsername,
                                        displayName = displayName.ifBlank { normalizedUsername },
                                        password = password,
                                        email = email.trim(),
                                    )
                                } else {
                                    ChorusAccountManager.login(
                                        context = context,
                                        username = normalizedUsername,
                                        password = password,
                                        turnstileToken = turnstileToken.takeIf { it.isNotBlank() },
                                    )
                                }
                                isSubmitting = false
                                result
                                    .onSuccess { user ->
                                        passwordState.clearText()
                                        onAuthenticated(user)
                                    }
                                    .onFailure { err ->
                                        turnstileToken = ""
                                        turnstileResetKey += 1
                                        errorMessage = err.message ?: "Authentication failed. Please try again."
                                    }
                            }
                        }
                    }
                }
                AuthSheetMode.FORGOT_USERNAME -> {
                    val trimmedEmail = email.trim().lowercase()
                    if (trimmedEmail.length < 5 || !trimmedEmail.contains("@")) {
                        errorMessage = "Enter the recovery email linked to your account."
                    } else {
                        isSubmitting = true
                        focusManager.clearFocus()
                        scope.launch {
                            val result = ChorusAccountManager.recoverUsernameByEmail(
                                email = trimmedEmail,
                                turnstileToken = turnstileToken.takeIf { it.isNotBlank() },
                            )
                            isSubmitting = false
                            result
                                .onSuccess { msg ->
                                    infoMessage = msg
                                    turnstileToken = ""
                                    turnstileResetKey += 1
                                }
                                .onFailure { err ->
                                    errorMessage = err.message ?: "Could not recover account right now."
                                    turnstileToken = ""
                                    turnstileResetKey += 1
                                }
                        }
                    }
                }
                AuthSheetMode.FORGOT_REQUEST -> {
                    if (!usernameValid) {
                        errorMessage = "Enter your valid username first."
                    } else {
                        isSubmitting = true
                        focusManager.clearFocus()
                        scope.launch {
                            val result = ChorusAccountManager.requestPasswordReset(
                                username = normalizedUsername,
                                channel = resetChannel,
                            )
                            isSubmitting = false
                            result
                                .onSuccess { msg ->
                                    infoMessage = msg
                                    passwordState.clearText()
                                    resetOtp = ""
                                    resendCooldownSec = 60
                                    mode = AuthSheetMode.FORGOT_CONFIRM
                                }
                                .onFailure { err ->
                                    errorMessage = err.message ?: "Could not request reset code."
                                }
                        }
                    }
                }
                AuthSheetMode.FORGOT_CONFIRM -> {
                    val cleanCode = resetOtp.trim()
                    val isSixDigit = Regex("^\\d{6}$").matches(cleanCode)
                    val isBackup = Regex("^[A-Za-z0-9]{8}$").matches(cleanCode.replace("-", ""))
                    when {
                        !isSixDigit && !isBackup ->
                            errorMessage = "Enter the 6-digit code or 8-character backup recovery code."
                        password.length < 8 ->
                            errorMessage = "New password must be at least 8 characters."
                        else -> {
                            isSubmitting = true
                            focusManager.clearFocus()
                            scope.launch {
                                val result = ChorusAccountManager.resetPassword(
                                    context = context,
                                    username = normalizedUsername,
                                    otp = cleanCode,
                                    newPassword = password,
                                )
                                isSubmitting = false
                                result
                                    .onSuccess { user ->
                                        passwordState.clearText()
                                        onAuthenticated(user)
                                    }
                                    .onFailure { err ->
                                        errorMessage = err.message ?: "Could not reset password."
                                    }
                            }
                        }
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        sheetState = sheetState,
        containerColor = if (isNothing) tokens.surface1 else MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = when (mode) {
                    AuthSheetMode.SIGN_IN -> "Sign in to Chorus"
                    AuthSheetMode.SIGN_UP -> "Create Chorus Account"
                    AuthSheetMode.FORGOT_REQUEST -> "Reset Password"
                    AuthSheetMode.FORGOT_CONFIRM -> "Enter Reset Code"
                    AuthSheetMode.FORGOT_USERNAME -> "Find Your Account"
                },
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = when (mode) {
                    AuthSheetMode.SIGN_IN, AuthSheetMode.SIGN_UP ->
                        "Sign in to save your library, sync across devices, and personalize your experience."
                    AuthSheetMode.FORGOT_REQUEST ->
                        "Enter your username and choose where to receive your 6-digit recovery code."
                    AuthSheetMode.FORGOT_USERNAME ->
                        "Enter your linked recovery email and we'll send your username to it. From there you can sign in or reset your password."
                    AuthSheetMode.FORGOT_CONFIRM ->
                        when (resetChannel) {
                            "device" -> "Open Chorus on your signed-in device to view the 6-digit code."
                            "email" -> "Check your email for the 6-digit code and choose a new password."
                            else -> "Check your email or signed-in Chorus device for the 6-digit code."
                        }
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Smooth pill switcher for Sign in / Create account
            if (mode == AuthSheetMode.SIGN_IN || mode == AuthSheetMode.SIGN_UP) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = fieldBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            AuthSheetMode.SIGN_IN to "Sign in",
                            AuthSheetMode.SIGN_UP to "Create account",
                        ).forEach { (tabMode, label) ->
                            val selected = mode == tabMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent else Color.Transparent)
                                    .clickable {
                                        mode = tabMode
                                        errorMessage = null
                                        infoMessage = null
                                    }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (mode != AuthSheetMode.FORGOT_CONFIRM && mode != AuthSheetMode.FORGOT_USERNAME) {
                TextField(
                    value = username,
                    onValueChange = {
                        username = it
                        errorMessage = null
                    },
                    label = { Text("Username") },
                    leadingIcon = { Icon(Icons.Rounded.AlternateEmail, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = fieldShape,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = if (mode == AuthSheetMode.FORGOT_REQUEST) ImeAction.Done else ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                        onDone = { submit() },
                    ),
                    supportingText = if (mode == AuthSheetMode.SIGN_UP) {
                        {
                            val msg = when {
                                normalizedUsername.isEmpty() -> "3–24 chars: lowercase letters, numbers, . or _"
                                !usernameValid -> "Use 3–24 characters (a–z, 0–9, . or _)"
                                checkingUsername -> "Checking availability…"
                                usernameAvailable == true -> "Username is available"
                                usernameAvailable == false -> "That username is already taken"
                                else -> ""
                            }
                            if (msg.isNotEmpty()) {
                                Text(
                                    text = msg,
                                    color = when {
                                        usernameAvailable == true -> accent
                                        usernameAvailable == false || (normalizedUsername.isNotEmpty() && !usernameValid) ->
                                            MaterialTheme.colorScheme.error
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == AuthSheetMode.SIGN_UP) {
                TextField(
                    value = displayName,
                    onValueChange = { if (it.length <= 48) displayName = it },
                    label = { Text("Display name (optional)") },
                    leadingIcon = { Icon(Icons.Rounded.Badge, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = fieldShape,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )

                TextField(
                    value = email,
                    onValueChange = { if (it.length <= 254) email = it },
                    label = { Text("Email (for account recovery)") },
                    leadingIcon = { Icon(Icons.Rounded.Email, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = fieldShape,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == AuthSheetMode.FORGOT_USERNAME) {
                OutlinedTextField(
                    value = email,
                    onValueChange = { if (it.length <= 254) email = it },
                    label = { Text("Recovery email") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Email,
                        imeAction = ImeAction.Done,
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == AuthSheetMode.FORGOT_REQUEST) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = fieldBg,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf(
                            "both" to "Both",
                            "device" to "Device",
                            "email" to "Email",
                        ).forEach { (value, label) ->
                            val selected = resetChannel == value
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (selected) accent else Color.Transparent)
                                    .clickable(enabled = !isSubmitting) {
                                        resetChannel = value
                                    }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (mode == AuthSheetMode.FORGOT_CONFIRM) {
                TextField(
                    value = resetOtp,
                    onValueChange = { next ->
                        val filtered = next.uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(9)
                        resetOtp = filtered
                    },
                    label = { Text("6-digit code or backup code") },
                    leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null) },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = fieldShape,
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Next,
                    ),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode != AuthSheetMode.FORGOT_REQUEST && mode != AuthSheetMode.FORGOT_USERNAME) {
                SecureTextField(
                    state = passwordState,
                    label = {
                        Text(if (mode == AuthSheetMode.FORGOT_CONFIRM) "New password" else "Password")
                    },
                    leadingIcon = { Icon(Icons.Rounded.Lock, contentDescription = null) },
                    enabled = !isSubmitting,
                    shape = fieldShape,
                    colors = fieldColors,
                    textObfuscationMode = if (passwordVisible) {
                        TextObfuscationMode.Visible
                    } else {
                        TextObfuscationMode.RevealLastTyped
                    },
                    trailingIcon = {
                        TextButton(onClick = { passwordVisible = !passwordVisible }) {
                            Text(if (passwordVisible) "Hide" else "Show")
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false,
                        imeAction = ImeAction.Done,
                    ),
                    onKeyboardAction = { submit() },
                    supportingText = if (mode == AuthSheetMode.SIGN_UP || mode == AuthSheetMode.FORGOT_CONFIRM) {
                        { Text("At least 8 characters") }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == AuthSheetMode.FORGOT_CONFIRM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        enabled = !isSubmitting && resendCooldownSec == 0,
                        onClick = {
                            if (resendCooldownSec > 0 || isSubmitting) return@TextButton
                            isSubmitting = true
                            errorMessage = null
                            infoMessage = null
                            scope.launch {
                                ChorusAccountManager.requestPasswordReset(
                                    username = normalizedUsername,
                                    channel = resetChannel,
                                )
                                    .onSuccess { msg ->
                                        isSubmitting = false
                                        infoMessage = msg
                                        resendCooldownSec = 60
                                    }
                                    .onFailure { err ->
                                        isSubmitting = false
                                        errorMessage = err.message ?: "Could not resend code."
                                    }
                            }
                        },
                    ) {
                        Text(
                            text = if (resendCooldownSec > 0) "Resend code (${resendCooldownSec}s)" else "Resend code",
                            color = if (resendCooldownSec > 0) MaterialTheme.colorScheme.onSurfaceVariant else accent,
                        )
                    }
                }
            }

            if (mode == AuthSheetMode.SIGN_IN) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(
                        onClick = {
                            mode = AuthSheetMode.FORGOT_USERNAME
                            errorMessage = null
                            infoMessage = null
                        },
                    ) {
                        Text("Forgot username?", color = accent)
                    }
                    TextButton(
                        onClick = {
                            mode = AuthSheetMode.FORGOT_REQUEST
                            errorMessage = null
                            infoMessage = null
                        },
                    ) {
                        Text("Forgot password?", color = accent)
                    }
                }
            }

            infoMessage?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = accent.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = msg,
                        color = accent,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                }
            }

            val needsTurnstile = turnstileEnabled && (mode == AuthSheetMode.SIGN_IN || mode == AuthSheetMode.FORGOT_USERNAME)
            if (needsTurnstile) {
                val isDarkSheet = androidx.core.graphics.ColorUtils.calculateLuminance(
                    MaterialTheme.colorScheme.surface.let {
                        android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
                    },
                ) < 0.5
                androidx.compose.material3.Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (isDarkSheet) androidx.compose.ui.graphics.Color(0xFF1E1E21)
                    else MaterialTheme.colorScheme.surfaceContainerLow,
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isDarkSheet) androidx.compose.ui.graphics.Color.White.copy(alpha = 0.10f)
                        else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    TurnstileWebView(
                        url = ChorusAccountManager.turnstileWidgetUrl(isDarkSheet),
                        resetKey = turnstileResetKey,
                        onToken = { tok -> turnstileToken = tok },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(66.dp)
                            .clip(RoundedCornerShape(16.dp)),
                    )
                }
            }

            Button(
                onClick = submit,
                enabled = !isSubmitting &&
                    (mode != AuthSheetMode.SIGN_UP || usernameAvailable != false) &&
                    (!needsTurnstile || turnstileToken.isNotBlank()),
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (isSubmitting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            when (mode) {
                                AuthSheetMode.SIGN_IN -> "Signing in…"
                                AuthSheetMode.SIGN_UP -> "Creating account…"
                                AuthSheetMode.FORGOT_REQUEST -> "Sending code…"
                                AuthSheetMode.FORGOT_CONFIRM -> "Resetting…"
                                AuthSheetMode.FORGOT_USERNAME -> "Searching…"
                            },
                        )
                    }
                } else {
                    Text(
                        when (mode) {
                            AuthSheetMode.SIGN_IN -> "Sign in"
                            AuthSheetMode.SIGN_UP -> "Create account"
                            AuthSheetMode.FORGOT_REQUEST -> "Send reset code"
                            AuthSheetMode.FORGOT_CONFIRM -> "Reset password"
                            AuthSheetMode.FORGOT_USERNAME -> "Send my username"
                        },
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            if (mode == AuthSheetMode.FORGOT_REQUEST) {
                TextButton(
                    onClick = {
                        mode = AuthSheetMode.FORGOT_USERNAME
                        errorMessage = null
                        infoMessage = null
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Forgot username? Find by email", color = accent)
                }
            }

            if (mode == AuthSheetMode.FORGOT_REQUEST || mode == AuthSheetMode.FORGOT_CONFIRM || mode == AuthSheetMode.FORGOT_USERNAME) {
                TextButton(
                    onClick = {
                        mode = AuthSheetMode.SIGN_IN
                        errorMessage = null
                        infoMessage = null
                    },
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                ) {
                    Text("Back to sign in")
                }
            }
        }
    }
}

@android.annotation.SuppressLint("SetJavaScriptEnabled")
@Composable
private fun TurnstileWebView(
    url: String,
    resetKey: Int,
    onToken: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { ctx ->
            android.webkit.WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                addJavascriptInterface(
                    object {
                        @android.webkit.JavascriptInterface
                        fun onToken(token: String?) {
                            post { onToken(token.orEmpty()) }
                        }
                    },
                    "ChorusTurnstile",
                )
                loadUrl(url)
            }
        },
        update = { webView ->
            val currentTag = webView.tag as? Int
            if (currentTag != resetKey) {
                webView.tag = resetKey
                if (currentTag != null) {
                    webView.loadUrl(url)
                }
            }
        },
        modifier = modifier,
    )
}
