package pushkar.chorus.music.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonColors
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.navigation.AppNavigator
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.arrow_back
import pushkar.chorus.music.ui.resources.appPainter
import pushkar.chorus.music.ui.theme.LocalNothingBorderSpec

@Composable
fun TopBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    colors: IconButtonColors? = null,
    content: @Composable () -> Unit,
) {
    val nothingBorder = LocalNothingBorderSpec.current
    val defaultColors = colors ?: IconButtonDefaults.filledTonalIconButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    )

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(color = defaultColors.containerColor)
            .border(
                width = nothingBorder?.width ?: 0.5.dp,
                color = nothingBorder?.color ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                shape = CircleShape,
            )
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
                enabled = enabled,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(
                    bounded = false,
                    radius = 22.dp
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides defaultColors.contentColor) {
            Box(
                modifier = Modifier.graphicsLayer {
                    scaleX = 1.10f
                    scaleY = 1.10f
                },
                contentAlignment = Alignment.Center,
            ) {
                content()
            }
        }
    }
}

@Composable
fun TopBarBackButton(
    navigator: AppNavigator,
    modifier: Modifier = Modifier,
) {
    TopBarIconButton(
        onClick = { navigator.back() },
        onLongClick = { navigator.backToMain() },
        modifier = modifier,
    ) {
        Icon(
            painter = appPainter(Res.drawable.arrow_back),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
    }
}

@Composable
fun TopBarBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    TopBarIconButton(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier,
    ) {
        Icon(
            painter = appPainter(Res.drawable.arrow_back),
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
    }
}
