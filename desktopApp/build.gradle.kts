import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(21)
    jvm("desktop")

    sourceSets {
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.cmp.runtime)
                implementation(libs.cmp.foundation)
                implementation(libs.cmp.ui)
                implementation(libs.cmp.material3)

                // Shared KMP modules
                implementation(project(":innertube"))
                implementation(project(":canvas"))
                // D5: shared code + desktop Koin graph (koin-core comes in through :shared's api)
                implementation(project(":shared"))
            }
        }
    }
}

compose.desktop {
    application {
        mainClass = "pushkar.chorus.music.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "ChorusMusic"
            packageVersion = "2.0.0"

            windows {
                menuGroup = "Chorus Music"
                upgradeUuid = "a3f2c1b4-7e6d-4f8a-9b0c-1d2e3f4a5b6c"
            }
            macOS {
                bundleID = "pushkar.chorus.music.desktop"
            }
            linux {
                packageName = "chorus-music"
            }
        }
    }
}
