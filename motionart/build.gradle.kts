/**
 * ROLLBACK: to revert this module to plain JVM:
 *   1. Replace the plugins block below with:
 *        plugins {
 *            alias(libs.plugins.kotlin.serialization)
 *            id("kotlin")
 *        }
 *   2. Remove the kotlin { } block below and replace with:
 *        kotlin { jvmToolchain(21) }
 *   3. Restore the flat dependencies { } block.
 *   4. Move src/commonMain/kotlin back to src/main/kotlin.
 *   5. Move src/commonTest/kotlin back to src/test/kotlin.
 */

plugins {
    // version omitted — KMP is already on the classpath via the root buildscript
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    // Phase 3 Part A: full platform targets
    jvm("desktop")
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.json)
            implementation(libs.ktor.client.encoding)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        // OkHttp engine — JVM/desktop only. iOS uses ktor-client-darwin (Phase 3 Part B).
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }
    }
}
