/**
 * Shared Chorus code for Android and desktop (iOS later).
 * Steps D2–D9 move code here from :app. See .planning/PROGRESS.md.
 * Moved files keep their original package names, so :app imports don't change.
 *
 * Source sets:
 *   commonMain    — pure Kotlin, every platform
 *   jvmSharedMain — Android + desktop (both JVM): code that uses java.* APIs
 *   androidMain   — Android only
 *   desktopMain   — desktop only
 *
 * ROLLBACK: apply the previous patch checkpoint in .planning/patches/.
 */

plugins {
    // versions omitted, these plugins are on the root buildscript classpath
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    alias(libs.plugins.kotlin.serialization)
    // Room code generation, desktop target only (see dependencies below)
    id("com.google.devtools.ksp")
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "pushkar.chorus.music.shared"
        compileSdk = 36
        minSdk = 26
    }

    jvm("desktop")

    // Applied explicitly because jvmSharedMain adds its own dependsOn edges below.
    applyDefaultHierarchyTemplate()

    compilerOptions {
        // same opt-ins as :app, so moved code compiles unchanged
        freeCompilerArgs.addAll(
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
        )
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
        }

        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                // same catalog entries (and versions) as :app
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.json)
                compileOnly(libs.json)
                api(libs.room.runtime)
                api(libs.compose.runtime.annotation)
                // 6 entities build from innertube types (YouTube, YTItem, SongItem, ...)
                api(project(":innertube"))
                // D4: settings keys (PreferenceKeys.kt); same 1.2.0 as app's datastore-preferences
                api(libs.datastore.preferences.core)
                // D6: view models (ViewModel, viewModelScope, SavedStateHandle), app's 2.10.0
                api(libs.lifecycle.viewmodel)
                api(libs.lifecycle.viewmodel.savedstate)
                // D6: Compose snapshot state in view models (mutableStateOf). Google's artifact at
                // app's version (1.10.2), so Android resolves exactly what app already uses;
                // desktop gets 1.10.5 through Compose Multiplatform 1.10.3.
                api(libs.compose.runtime)
            }
        }
        androidMain.get().dependsOn(jvmSharedMain)
        getByName("desktopMain").dependsOn(jvmSharedMain)

        androidMain.dependencies {
            // Android-only logger behind ChorusLog
            implementation(libs.timber)
        }
        getByName("desktopMain").dependencies {
            implementation(libs.json)
            // DesktopDatabase driver
            implementation(libs.sqlite.bundled)
            // Desktop only: Android keeps Hilt, so the APK gets no Koin.
            api(libs.koin.core)
        }
        getByName("desktopTest").dependencies {
            implementation(kotlin("test"))
        }
    }
}

// Room runs only for the desktop target. The Android target gets no KSP, so the Android
// database (InternalDatabase in :app) is generated exactly as before.
dependencies {
    add("kspDesktop", libs.room.compiler)
}

ksp {
    // DesktopDatabase schema history (separate from app/schemas)
    arg("room.schemaLocation", "$projectDir/schemas")
}
