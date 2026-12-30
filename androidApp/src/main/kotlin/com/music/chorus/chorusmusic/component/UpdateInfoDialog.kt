@file:Suppress("OPT_IN_USAGE_ERROR", "OPT_IN_USAGE")

package pushkar.chorus.music.chorusmusic.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.theme.NothingFonts
import pushkar.chorus.music.ui.theme.NothingRed
import pushkar.chorus.music.ui.theme.isNothingTheme
import pushkar.chorus.music.ui.theme.nothing
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

@Composable
fun UpdateInfoDialog(
    onDismiss: () -> Unit,
) {
    val isNothing = MaterialTheme.isNothingTheme
    val tokens = MaterialTheme.nothing
    val accent = if (isNothing) NothingRed else MaterialTheme.colorScheme.primary
    val blockShape = if (isNothing) RoundedCornerShape(18.dp) else AbsoluteSmoothCornerShape(22.dp, 60)
    val buttonShape = if (isNothing) CircleShape else AbsoluteSmoothCornerShape(18.dp, 60)

    UpdateModalShell(onDismissRequest = onDismiss) {
        UpdateHeroHeader(
            badgeText = stringResource(R.string.update_info_badge),
            titleText = stringResource(R.string.update_info_title),
            subtitleText = stringResource(R.string.clear_downloaded_updates_auto_info),
            onClose = onDismiss,
            accentIcon = {
                Icon(
                    painter = painterResource(R.drawable.info),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            },
        )

        Surface(
            shape = blockShape,
            color = if (isNothing) tokens.surface2 else MaterialTheme.colorScheme.surfaceContainerLow,
            border = if (isNothing) BorderStroke(1.dp, tokens.border) else null,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.manage_search),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(20.dp),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = stringResource(R.string.manual_delete_hint_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.manual_delete_hint_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Button(
            onClick = onDismiss,
            shape = buttonShape,
            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = accent,
                contentColor = if (isNothing) Color.White else MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        ) {
            Text(
                text = if (isNothing) stringResource(android.R.string.ok).uppercase() else stringResource(android.R.string.ok),
                fontFamily = if (isNothing) NothingFonts.DotMatrix else null,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
