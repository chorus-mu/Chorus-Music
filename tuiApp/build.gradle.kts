/**
 * Chorus TUI app (text user interface in the terminal). Plain Kotlin/JVM, no Android, no Compose.
 * Uses :shared (its desktop JVM variant) like desktopApp does. Placeholder for now.
 * Run: .\gradlew.bat :tuiApp:run
 */
plugins {
    // version comes from the kotlin-gradle-plugin on the root buildscript classpath
    id("org.jetbrains.kotlin.jvm")
    application
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    // shared code + Koin (koin-core comes in through :shared's api on desktop/JVM)
    implementation(project(":shared"))
}

application {
    mainClass.set("pushkar.chorus.music.tui.MainKt")
}

tasks.named<JavaExec>("run") {
    // the TUI reads the keyboard; give it the real console
    standardInput = System.`in`
}
