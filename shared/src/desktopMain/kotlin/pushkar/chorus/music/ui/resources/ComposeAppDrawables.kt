package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

object ComposeAppDrawables : AppDrawables {
    @Composable
    override fun painter(resource: DrawableResource): Painter = painterResource(resource)
}
