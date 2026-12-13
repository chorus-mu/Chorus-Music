package pushkar.chorus.music.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pushkar.chorus.music.shared.resources.Res
import pushkar.chorus.music.shared.resources.explicit
import pushkar.chorus.music.shared.resources.favorite
import pushkar.chorus.music.shared.resources.library_add_check
import pushkar.chorus.music.shared.resources.offline
import pushkar.chorus.music.ui.resources.appPainter

object Icon {
    private const val DOWNLOAD_STATE_QUEUED = 0
    private const val DOWNLOAD_STATE_DOWNLOADING = 2
    private const val DOWNLOAD_STATE_COMPLETED = 3

    @Composable
    fun Favorite() {
        Icon(
            painter = appPainter(Res.drawable.favorite),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier
                .size(18.dp)
                .padding(end = 2.dp)
        )
    }

    @Composable
    fun Library() {
        Icon(
            painter = appPainter(Res.drawable.library_add_check),
            contentDescription = null,
            modifier = Modifier
                .size(18.dp)
                .padding(end = 2.dp)
        )
    }

    @Composable
    fun Download(state: Int?) {
        when (state) {
            DOWNLOAD_STATE_COMPLETED -> Icon(
                painter = appPainter(Res.drawable.offline),
                contentDescription = null,
                modifier = Modifier
                    .size(18.dp)
                    .padding(end = 2.dp)
            )

            DOWNLOAD_STATE_QUEUED, DOWNLOAD_STATE_DOWNLOADING -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                modifier = Modifier
                    .size(16.dp)
                    .padding(end = 2.dp)
            )

            else -> {}
        }
    }

    @Composable
    fun Explicit() {
        Icon(
            painter = appPainter(Res.drawable.explicit),
            contentDescription = null,
            modifier = Modifier
                .size(18.dp)
                .padding(end = 2.dp)
        )
    }
}
