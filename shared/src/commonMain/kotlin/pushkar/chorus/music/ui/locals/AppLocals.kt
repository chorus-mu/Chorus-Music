package pushkar.chorus.music

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf

val LocalPlayerAwareWindowInsets = compositionLocalOf<WindowInsets> { error("No WindowInsets provided") }
val LocalIsPlayerExpanded = compositionLocalOf { false }
val LocalSnackbarHostState = staticCompositionLocalOf<SnackbarHostState?> { null }
val LocalIsOffline = compositionLocalOf { false }
