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
                // org.json is part of Android itself: compile against it here,
                // ship it only on desktop (see desktopMain below)
                compileOnly(libs.json)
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
        }
    }
}
