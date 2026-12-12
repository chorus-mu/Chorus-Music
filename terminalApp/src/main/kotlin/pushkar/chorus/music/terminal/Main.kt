package pushkar.chorus.music.terminal

import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import pushkar.chorus.music.di.desktopModule

fun main() {
    // Same shared graph as desktopApp. Database and settings are created on first use, not here.
    startKoin { modules(desktopModule()) }
    try {
        // ASCII only for now: the Windows console printed "—" as "?" (its code page is not
        // UTF-8). The real TUI must set up UTF-8 console output (see PROGRESS.md, step-32).
        println("Chorus Music - terminal (placeholder)")
    } finally {
        stopKoin()
    }
}
