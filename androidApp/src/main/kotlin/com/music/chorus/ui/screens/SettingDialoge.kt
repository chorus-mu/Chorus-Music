package pushkar.chorus.music.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.LocalMultiColorIntensity
import pushkar.chorus.music.ui.theme.chromeWashBrush
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil3.compose.AsyncImage
import com.music.chorus.auth.ChorusAccountManager
import com.music.chorus.sync.AvatarSync
import com.music.innertube.utils.parseCookieString
import pushkar.chorus.music.BuildConfig
import pushkar.chorus.music.R
import pushkar.chorus.music.constants.AccountEmailKey
import pushkar.chorus.music.constants.InnerTubeCookieKey
import pushkar.chorus.music.ui.component.Material3SettingsGroup
import pushkar.chorus.music.ui.component.Material3SettingsItem
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import pushkar.chorus.music.utils.rememberPreference
import pushkar.chorus.music.viewmodels.HomeViewModel

@Composable
fun SettingDialoge(
    onDismissRequest: () -> Unit,
    onNavigate: (String) -> Unit,
    homeViewModel: HomeViewModel,
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val (innerTubeCookie, _) = rememberPreference(InnerTubeCookieKey, "")
    val isYtmLoggedIn = remember(innerTubeCookie) {
        innerTubeCookie.isNotEmpty() && "SAPISID" in parseCookieString(innerTubeCookie)
    }

    val (accountEmail, _) = rememberPreference(AccountEmailKey, "")
    val accountName by homeViewModel.accountName.collectAsState()
    val ytmAvatarUrl by homeViewModel.accountImageUrl.collectAsState()

    val chorusAccount by remember(context) {
        ChorusAccountManager.observeActiveAccount(context)
    }.collectAsState(initial = null)
    val chorusAvatarUrl = remember(chorusAccount?.avatarUrl) {
        AvatarSync.resolveAvatarUrl(chorusAccount?.avatarUrl)
    }
    val isChorusLoggedIn = chorusAccount != null
    val isAnyLoggedIn = isChorusLoggedIn || isYtmLoggedIn
    val effectiveAvatarUrl = when {
        isChorusLoggedIn && !chorusAvatarUrl.isNullOrBlank() -> chorusAvatarUrl
        isYtmLoggedIn && !ytmAvatarUrl.isNullOrBlank() -> ytmAvatarUrl
        else -> null
    }
    val displayName = when {
        isChorusLoggedIn -> chorusAccount?.displayName?.ifBlank { chorusAccount?.username.orEmpty() }.orEmpty().ifBlank { "Account" }
        isYtmLoggedIn -> accountName.ifBlank { "YouTube Music" }
        else -> "Account"
    }
    val displaySubtitle = when {
        isChorusLoggedIn && !chorusAccount?.username.isNullOrBlank() -> "@${chorusAccount!!.username}"
        isChorusLoggedIn -> "Chorus Account"
        isYtmLoggedIn -> accountEmail.ifBlank { "Signed in with YouTube Music" }
        else -> "Sign in to sync your library"
    }

    val isNothing = MaterialTheme.isNothingTheme
    val nothingTokens = MaterialTheme.nothing
    val activeWash = if (isNothing) null else LocalGradientWashPreset.current
    val washIntensity = LocalMultiColorIntensity.current
    val isDarkDialog = androidx.core.graphics.ColorUtils.calculateLuminance(
        MaterialTheme.colorScheme.surface.let {
            android.graphics.Color.rgb((it.red * 255).toInt(), (it.green * 255).toInt(), (it.blue * 255).toInt())
        },
    ) < 0.5
    val dialogTint = (washIntensity * if (isDarkDialog) 0.55f else 0.38f).coerceIn(0.05f, 0.20f)
    val primaryColor = if (isNothing) nothingTokens.textPrimary else MaterialTheme.colorScheme.onSurface
    val secondaryColor = if (isNothing) nothingTokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant
    val containerColor = if (isNothing) nothingTokens.surface1 else if (isDarkDialog) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh
    val dialogShape = RoundedCornerShape(if (isNothing) nothingTokens.cardRadius else 28.dp)
    var hasNavigated by remember { mutableStateOf(false) }
    val navigateOnce: (String) -> Unit = { route ->
        if (!hasNavigated) {
            hasNavigated = true
            onDismissRequest()
            onNavigate(route)
        }
    }

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .clip(dialogShape)
                .then(
                    if (activeWash != null) {
                        Modifier.background(
                            brush = activeWash.chromeWashBrush(
                                baseColor = containerColor,
                                isDark = isDarkDialog,
                                intensity = washIntensity,
                            ),
                        )
                    } else {
                        Modifier
                    }
                ),
            shape = dialogShape,
            colors = CardDefaults.cardColors(
                containerColor = if (activeWash != null) Color.Transparent else containerColor,
            ),
            border = when {
                isNothing -> BorderStroke(nothingTokens.borderWidth, nothingTokens.border)
                activeWash != null -> BorderStroke(1.dp, activeWash.primary.copy(alpha = (dialogTint * 1.9f).coerceIn(0.18f, 0.38f)))
                isDarkDialog -> BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
                else -> null
            },
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp, horizontal = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    Spacer(modifier = Modifier.size(32.dp))

                    Text(
                        text = "Chorus Music",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = if (isNothing) 1.5.sp else 0.5.sp,
                        ),
                        color = primaryColor,
                        textAlign = TextAlign.Center,
                    )

                    IconButton(
                        onClick = onDismissRequest,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            painter = painterResource(id = R.drawable.close),
                            contentDescription = "Close",
                            tint = primaryColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }

                // Single clean container without section headers; adapts to Material 3 & Nothing OS.
                Material3SettingsGroup(
                    title = null,
                    compact = true,
                    items = listOf(
                        Material3SettingsItem(
                            title = { Text(displayName) },
                            description = { Text(displaySubtitle) },
                            icon = painterResource(R.drawable.account),
                            trailingContent = if (!effectiveAvatarUrl.isNullOrBlank()) {
                                {
                                    AsyncImage(
                                        model = effectiveAvatarUrl,
                                        contentDescription = "Profile Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape),
                                    )
                                }
                            } else null,
                            onClick = {
                                navigateOnce(
                                    when {
                                        isChorusLoggedIn -> "chorus_profile"
                                        isYtmLoggedIn -> "account"
                                        else -> "settings/account"
                                    }
                                )
                            },
                        ),
                        Material3SettingsItem(
                            title = { Text("Settings") },
                            icon = painterResource(R.drawable.settings),
                            onClick = { navigateOnce("settings") },
                        ),
                        Material3SettingsItem(
                            title = { Text("About") },
                            icon = painterResource(R.drawable.info),
                            trailingContent = {
                                Text(
                                    BuildConfig.VERSION_NAME,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = secondaryColor,
                                )
                            },
                            onClick = { navigateOnce("settings/about") },
                        ),
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Privacy Policy",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        modifier = Modifier
                            .clickable { uriHandler.openUri("https://chorusmusic.fun/p/privacy-policy") }
                            .padding(4.dp),
                    )
                    Text(
                        text = " \u2022 ",
                        color = secondaryColor,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Terms of Service",
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryColor,
                        modifier = Modifier
                            .clickable { uriHandler.openUri("https://chorusmusic.fun/p/toc") }
                            .padding(4.dp),
                    )
                }
            }
        }
    }
}
