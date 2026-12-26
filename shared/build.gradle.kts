import pushkar.chorus.gradle.AndroidResourcesToComposeResourcesTask

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
    alias(libs.plugins.kotlin.serialization)
    id("com.google.devtools.ksp")
    id("org.jetbrains.compose")
    alias(libs.plugins.compose.compiler)
}

kotlin {
    jvmToolchain(21)

    android {
        namespace = "pushkar.chorus.music.shared"
        compileSdk {
            version = release(37) {
                minorApiLevel = 1
            }
        }
        minSdk = 26
    }

    jvm()

    applyDefaultHierarchyTemplate()

    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview",
        )
    }

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.coroutines.core)
            api(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.websockets)
            api(libs.cmp.runtime)
            api(libs.cmp.foundation)
            api(libs.cmp.ui)
            api(libs.cmp.material3)
            implementation(libs.jb.navigation.compose)
            api(libs.cmp.resources)
            implementation(libs.coil)
            implementation(libs.haze)
            implementation(libs.haze.blur)
            implementation(libs.shimmer)
        }

        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.ktor.client.core)
                implementation(libs.ktor.client.okhttp)
                implementation(libs.ktor.client.content.negotiation)
                implementation(libs.ktor.serialization.json)
                compileOnly(libs.json)
                api(libs.room.runtime)
                api(libs.compose.runtime.annotation)
                api(project(":innertube"))
                api(libs.datastore.preferences.core)
                api(libs.lifecycle.viewmodel)
                api(libs.lifecycle.viewmodel.savedstate)
            }
        }
        androidMain.get().dependsOn(jvmSharedMain)
        getByName("jvmMain").dependsOn(jvmSharedMain)

        androidMain.dependencies {
            implementation(libs.timber)
        }
        getByName("jvmMain").dependencies {
            implementation(libs.json)
            implementation(libs.sqlite.bundled)
            api(libs.koin.core)
        }
        getByName("jvmTest").dependencies {
            implementation(kotlin("test"))
        }
    }
}

dependencies {
    add("kspJvm", libs.room.compiler)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

val androidResourcesToComposeResources = tasks.register<AndroidResourcesToComposeResourcesTask>("androidResourcesToComposeResources") {
    androidResDirectories.from(
        layout.projectDirectory.dir("../androidApp/src/main/res"),
        layout.projectDirectory.dir("../androidApp/src/main/res-seasonal"),
    )
    outputDirectory.set(layout.buildDirectory.dir("generated/chorusResources/composeResources"))
}

compose.resources {
    packageOfResClass = "pushkar.chorus.music.shared.resources"
    publicResClass = false
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = androidResourcesToComposeResources.flatMap { it.outputDirectory },
    )
}

tasks.matching { it.name.endsWith("ComposeResourcesToAndroidAssets") }.configureEach {
    enabled = false
}

val generateSharedDrawableKeys = tasks.register<pushkar.chorus.gradle.SharedDrawableKeysTask>("generateSharedDrawableKeys") {
    sharedSources.from(
        layout.projectDirectory.dir("src/commonMain/kotlin"),
        layout.projectDirectory.dir("src/jvmSharedMain/kotlin"),
        layout.projectDirectory.dir("src/androidMain/kotlin"),
    )
    resPackage.set("pushkar.chorus.music.shared.resources")
    outputDirectory.set(layout.buildDirectory.dir("generated/sharedDrawableKeys/kotlin"))
}

kotlin.sourceSets.commonMain {
    kotlin.srcDir(generateSharedDrawableKeys.flatMap { it.outputDirectory })
}
