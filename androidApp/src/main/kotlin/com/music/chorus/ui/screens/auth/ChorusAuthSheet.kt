package pushkar.chorus.music.ui.screens.auth

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import pushkar.chorus.music.ui.component.rememberExpandedSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.auth.ChorusUser
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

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

    var isSignUp by remember { mutableStateOf(false) }
    var username by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    // Keep password strictly in non-saveable memory (never SavedStateHandle/rememberSaveable).
    val passwordState = remember { TextFieldState() }
    var passwordVisible by remember { mutableStateOf(false) }
    var isSubmitting by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var usernameAvailable by remember { mutableStateOf<Boolean?>(null) }
    var checkingUsername by remember { mutableStateOf(false) }

    val normalizedUsername = remember(username) {
        username.trim().lowercase().removePrefix("@")
    }
    val usernameValid = remember(normalizedUsername) {
        Regex("^[a-z0-9._]{3,24}$").matches(normalizedUsername)
    }

    LaunchedEffect(isSignUp, normalizedUsername) {
        usernameAvailable = null
        if (!isSignUp || !usernameValid) {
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

    val submit: () -> Unit = {
        val password = passwordState.text.toString()
        if (!isSubmitting) {
            errorMessage = null
            when {
                !usernameValid -> errorMessage = "Username must be 3–24 characters (a–z, 0–9, . or _)."
                password.length < (if (isSignUp) 8 else 1) -> errorMessage = "Password must be at least 8 characters."
                password.length > 128 -> errorMessage = "Password must be 128 characters or fewer."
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
                            )
                        } else {
                            ChorusAccountManager.login(
                                context = context,
                                username = normalizedUsername,
                                password = password,
                            )
                        }
                        isSubmitting = false
                        result
                            .onSuccess { user ->
                                passwordState.clearText()
                                onAuthenticated(user)
                            }
                            .onFailure { err ->
                                errorMessage = err.message ?: "Authentication failed. Please try again."
                            }
                    }
                }
            }
        }
    }

    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                text = if (isSignUp) "Create Chorus Account" else "Sign in to Chorus",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "One profile, avatar, and username shared across Jamming and Blend.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = !isSignUp,
                    onClick = {
                        isSignUp = false
                        errorMessage = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                ) {
                    Text("Sign in")
                }
                SegmentedButton(
                    selected = isSignUp,
                    onClick = {
                        isSignUp = true
                        errorMessage = null
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                ) {
                    Text("Create account")
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    errorMessage = null
                },
                label = { Text("Username") },
                prefix = { Text("@") },
                singleLine = true,
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Ascii,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(
                    onNext = { focusManager.moveFocus(FocusDirection.Down) },
                ),
                supportingText = if (isSignUp) {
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
                                    usernameAvailable == true -> MaterialTheme.colorScheme.primary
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

            if (isSignUp) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        if (it.length <= 48) displayName = it
                    },
                    label = { Text("Display name (optional)") },
                    singleLine = true,
                    enabled = !isSubmitting,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(
                        onNext = { focusManager.moveFocus(FocusDirection.Down) },
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            OutlinedSecureTextField(
                state = passwordState,
                label = { Text("Password") },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(16.dp),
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
                supportingText = if (isSignUp) {
                    { Text("At least 8 characters") }
                } else null,
                modifier = Modifier.fillMaxWidth(),
            )

            errorMessage?.let { err ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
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

            Button(
                onClick = submit,
                enabled = !isSubmitting && (!isSignUp || usernameAvailable != false),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                if (isSubmitting) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(if (isSignUp) "Creating account…" else "Signing in…")
                    }
                } else {
                    Text(if (isSignUp) "Create account" else "Sign in")
                }
            }
        }
    }
}
