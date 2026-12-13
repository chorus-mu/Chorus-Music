package pushkar.chorus.music

import androidx.compose.runtime.compositionLocalOf
import pushkar.chorus.music.playback.PlayerController

val LocalPlayerController = compositionLocalOf<PlayerController?> { null }
