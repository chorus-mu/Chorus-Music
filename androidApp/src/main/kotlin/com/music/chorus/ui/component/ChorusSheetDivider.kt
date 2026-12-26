package pushkar.chorus.music.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.ui.theme.isNothingTheme

@Composable
fun ChorusSheetDivider(modifier: Modifier = Modifier) {
    if (MaterialTheme.isNothingTheme) {
        NothingDottedDivider(
            modifier = modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
    }
}
