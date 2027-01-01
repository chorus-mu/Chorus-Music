@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.ChorusMotion
import pushkar.chorus.music.ui.theme.LocalGradientWashPreset
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpdateModalShell(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val washPreset = LocalGradientWashPreset.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val maxHeight = (screenHeightDp * 0.80f).coerceAtLeast(360.dp)

    val cardShape = remember(isNothing) {
        if (isNothing) RoundedCornerShape(24.dp) else RoundedCornerShape(28.dp)
    }
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val baseColor = if (isNothing || isDark) Color.Black else MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor = if (isNothing || isDark) {
        Color.White.copy(alpha = 0.14f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (washPreset != null) 0.30f else 0.20f)
    }

    val enterAnim = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        enterAnim.animateTo(
            targetValue = 1f,
            animationSpec = tween(
                durationMillis = if (ChorusMotion.isThermalSafe) 160 else 280,
                easing = ChorusMotion.EaseGlide,
            ),
        )
    }

    BasicAlertDialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            shape = cardShape,
            color = baseColor,
            tonalElevation = if (isNothing || isDark) 0.dp else 4.dp,
            border = BorderStroke(1.dp, borderColor),
            modifier = modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .heightIn(max = maxHeight)
                .graphicsLayer {
                    val p = enterAnim.value
                    alpha = p
                    val s = 0.94f + 0.06f * p
                    scaleX = s
                    scaleY = s
                },
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (!isNothing && washPreset != null) {
                            Modifier.background(
                                Brush.verticalGradient(
                                    0f to washPreset.primary.copy(alpha = 0.12f),
                                    0.45f to washPreset.secondary.copy(alpha = 0.06f),
                                    1f to Color.Transparent,
                                )
                            )
                        } else {
                            Modifier
                        }
                    )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun UpdateHeroHeader(
    badgeText: String,
    titleText: String,
    subtitleText: String?,
    onClose: () -> Unit,
    dateChip: String? = null,
    accentIcon: @Composable (() -> Unit)? = null,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val washPreset = LocalGradientWashPreset.current
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val blockShape = if (isNothing) RoundedCornerShape(18.dp) else AbsoluteSmoothCornerShape(22.dp, 60)
    val badgeShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(12.dp, 60)

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val innerGrey = Color(0xFF161619)
    val chipGrey = Color(0xFF222226)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(blockShape)
            .background(
                brush = when {
                    isNothing -> Brush.linearGradient(listOf(innerGrey, innerGrey))
                    washPreset != null -> Brush.linearGradient(
                        listOf(
                            washPreset.primary.copy(alpha = 0.16f),
                            washPreset.secondary.copy(alpha = 0.10f),
                            if (isDark) innerGrey else MaterialTheme.colorScheme.surfaceContainer,
                        )
                    )
                    isDark -> Brush.linearGradient(listOf(innerGrey, innerGrey))
                    else -> Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.surfaceContainer,
                            MaterialTheme.colorScheme.surfaceContainer,
                        )
                    )
                }
            )
            .then(
                if (isNothing) Modifier.border(1.dp, tokens.border, blockShape) else Modifier
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Surface(
                    shape = badgeShape,
                    color = accent.copy(alpha = 0.14f),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    ) {
                        if (accentIcon != null) {
                            accentIcon()
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(accent),
                            )
                        }
                        Text(
                            text = if (isNothing) badgeText.uppercase() else badgeText,
                            style = MaterialTheme.typography.labelMedium,
                            fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                            fontWeight = FontWeight.SemiBold,
                            color = accent,
                        )
                    }
                }
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            if (isNothing || isDark) chipGrey
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                        )
                        .clickable(onClick = onClose),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.close),
                        contentDescription = stringResource(android.R.string.cancel),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }

            Text(
                text = if (isNothing) titleText.uppercase() else titleText,
                style = if (isNothing) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )

            if (!dateChip.isNullOrBlank()) {
                Surface(
                    shape = CircleShape,
                    color = if (isNothing || isDark) chipGrey else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = if (isNothing) dateChip.uppercase() else dateChip,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            if (!subtitleText.isNullOrBlank()) {
                Text(
                    text = subtitleText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun UpdateSectionHeading(
    title: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val isNothing = MaterialTheme.isNothingTheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.padding(horizontal = 4.dp, vertical = 2.dp),
    ) {
        Box(
            modifier = Modifier
                .size(if (isNothing) 6.dp else 4.dp)
                .clip(CircleShape)
                .background(accent),
        )
        Text(
            text = if (isNothing) title.uppercase() else title,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
            fontWeight = FontWeight.Bold,
            color = accent,
        )
    }
}
