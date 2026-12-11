/**
 * ROLLBACK: to revert this module to com.android.library:
 *   1. Replace plugins block with: id("com.android.library") + alias(libs.plugins.kotlin.serialization)
 *   2. Restore android { } + kotlin { jvmToolchain(21) } blocks.
 *   3. Restore flat dependencies { } with coreLibraryDesugaring.
 *   4. Move src/commonMain/kotlin back to src/main/kotlin.
 *   5. Restore src/main/AndroidManifest.xml.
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
