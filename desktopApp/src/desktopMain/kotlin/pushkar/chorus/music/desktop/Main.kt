package pushkar.chorus.music.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowState
import androidx.compose.ui.window.application
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import pushkar.chorus.music.di.desktopModule

fun main() {
    // D5: one app-wide graph. Database and settings are created on first use, not here.
    startKoin { modules(desktopModule()) }
    application {
        Window(
            onCloseRequest = {
                stopKoin() // closes the database if it was opened
                exitApplication()
            },
            title = "Chorus Music",
            state = WindowState(width = 1280.dp, height = 800.dp),
        ) {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("Chorus Music — Desktop")
                    }
                }
            }
        }
    }
}
