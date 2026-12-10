package pushkar.chorus.music.ui.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.R
import pushkar.chorus.music.ui.component.Material3MenuGroup
import pushkar.chorus.music.ui.component.Material3MenuItemData

@Composable
fun CustomThumbnailMenu(
    onEdit: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Material3MenuGroup(
            items = listOf(
                Material3MenuItemData(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.insert_photo),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = { Text(text = stringResource(R.string.choose_from_library)) },
                    onClick = {
                        onEdit()
                        onDismiss()
                    },
                ),
                Material3MenuItemData(
                    icon = {
                        Icon(
                            painter = painterResource(R.drawable.delete),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                    title = { Text(text = stringResource(R.string.remove_custom_image)) },
                    onClick = {
                        onRemove()
                        onDismiss()
                    },
                ),
            ),
        )
    }
}
