package pushkar.chorus.music.ui.component

import androidx.annotation.DrawableRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource

@Composable
fun EmptyPlaceholder(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
) {
    EmptyPlaceholder(
        painter = painterResource(icon),
        text = text,
        modifier = modifier,
    )
}
