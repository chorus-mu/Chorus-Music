package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import org.jetbrains.compose.resources.DrawableResource

object AndroidAppDrawables : AppDrawables {
    @Composable
    override fun painter(resource: DrawableResource): Painter =
        painterResource(SharedResourceIds.drawable(SharedDrawableKeys.key(resource)))
}
