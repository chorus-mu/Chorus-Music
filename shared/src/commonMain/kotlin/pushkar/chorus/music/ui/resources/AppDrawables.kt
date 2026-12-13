package pushkar.chorus.music.ui.resources

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.painter.Painter
import org.jetbrains.compose.resources.DrawableResource

interface AppDrawables {
    @Composable
    fun painter(resource: DrawableResource): Painter
}

val LocalAppDrawables = staticCompositionLocalOf<AppDrawables> { error("LocalAppDrawables is not provided") }

@Composable
fun appPainter(resource: DrawableResource): Painter = LocalAppDrawables.current.painter(resource)
