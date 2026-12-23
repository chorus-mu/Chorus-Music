package pushkar.chorus.music.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.chorusmusic.AudioDeviceBottomSheet

/**
 * Cast / Audio Output trigger that opens the local AudioDeviceBottomSheet directly
 * (speakers, Bluetooth devices with battery, USB, Cast/output volume slider) without
 * redirecting to Linked Devices settings.
 */
@Composable
fun CastButton(
    modifier: Modifier = Modifier,
    tintColor: Color = MaterialTheme.colorScheme.onSurface,
    asMenuItem: Boolean = false,
) {
    var showAudioOutputSheet by remember { mutableStateOf(false) }

    if (asMenuItem) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            modifier = modifier
                .fillMaxWidth()
                .clickable { showAudioOutputSheet = true }
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.cast),
                contentDescription = "Audio output",
                tint = tintColor,
                modifier = Modifier.size(24.dp),
            )
            Text(
                text = "Cast / Audio output",
                style = MaterialTheme.typography.titleMedium,
                color = tintColor,
            )
        }
    } else {
        IconButton(
            onClick = { showAudioOutputSheet = true },
            modifier = modifier,
        ) {
            Icon(
                painter = painterResource(R.drawable.cast),
                contentDescription = "Audio output",
                tint = tintColor,
                modifier = Modifier.size(24.dp),
            )
        }
    }

    if (showAudioOutputSheet) {
        AudioDeviceBottomSheet(onDismiss = { showAudioOutputSheet = false })
    }
}
