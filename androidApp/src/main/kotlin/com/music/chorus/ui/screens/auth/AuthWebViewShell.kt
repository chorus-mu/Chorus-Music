package pushkar.chorus.music.ui.screens.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing

@Composable
fun AuthWebViewShell(
    title: String,
    subtitle: String? = null,
    serviceIcon: Painter? = null,
    uiState: AuthUiState,
    onClose: () -> Unit,
    onReload: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val bgColor = if (isNothing) tokens.canvas else MaterialTheme.colorScheme.surface
    val badgeBg = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.secondaryContainer
    val badgeTint = if (isNothing) tokens.textPrimary else MaterialTheme.colorScheme.onSecondaryContainer

    Surface(
        modifier = modifier
            .fillMaxSize()
            .imePadding(),
        color = bgColor,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header chrome sits cleanly above the WebView — never overlaps sign-in forms.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = "Close",
                    )
                }

                if (serviceIcon != null) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(badgeBg)
                            .then(
                                if (isNothing) Modifier.border(tokens.borderWidth, tokens.border, CircleShape)
                                else Modifier,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            painter = serviceIcon,
                            contentDescription = null,
                            tint = badgeTint,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isNothing) title.uppercase() else title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isNothing) tokens.textSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                if (onReload != null) {
                    IconButton(onClick = onReload) {
                        Icon(
                            painter = painterResource(R.drawable.cached),
                            contentDescription = "Reload",
                        )
                    }
                }
            }

            if (uiState is AuthUiState.Loading) {
                val progressColor = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
                val trackColor = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerHighest
                if (uiState.progress in 1..99) {
                    LinearProgressIndicator(
                        progress = { uiState.progress / 100f },
                        color = progressColor,
                        trackColor = trackColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(
                        color = progressColor,
                        trackColor = trackColor,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else if (isNothing) {
                Spacer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(tokens.borderWidth)
                        .background(tokens.border),
                )
            } else {
                Spacer(modifier = Modifier.height(2.dp))
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                content()

                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState is AuthUiState.Validating,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(32.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                text = "Verifying your account…",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = uiState is AuthUiState.Success,
                    enter = fadeIn(),
                    exit = fadeOut(),
                ) {
                    val label = (uiState as? AuthUiState.Success)?.accountLabel
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(32.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.check),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                            Text(
                                text = if (!label.isNullOrBlank()) "Signed in as $label" else "Connected!",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }

                if (uiState is AuthUiState.Error) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.padding(24.dp),
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(24.dp),
                            ) {
                                Text(
                                    text = "Couldn't finish signing in",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                )
                                Text(
                                    text = uiState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    textAlign = TextAlign.Center,
                                )
                                if (uiState.canRetry && onRetry != null) {
                                    Button(onClick = onRetry) {
                                        Text("Try again")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
