/**
 * ROLLBACK: to revert this module to plain JVM:
 *   1. Replace the plugins block below with:
 *        plugins {
 *            alias(libs.plugins.kotlin.serialization)
 *            kotlin("jvm")
 *        }
 *   2. Replace the kotlin { } block with:
 *        kotlin { jvmToolchain(21) }
 *   3. Restore the flat dependencies { } block.
 *   4. Move src/commonMain/kotlin back to src/main/kotlin.
 */

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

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
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.client.okhttp)
            }
        }
    }
}
