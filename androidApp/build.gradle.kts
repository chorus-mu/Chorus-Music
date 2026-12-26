@file:Suppress("DEPRECATION")

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties
import java.net.URL
import java.time.MonthDay

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}
plugins {
    id("com.android.application")
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.protobufPlugin)
}

android {
    namespace = "pushkar.chorus.music"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    ndkVersion = "27.0.12077973"

    sourceSets {
        getByName("main") {
            res.srcDirs("src/main/res", "src/main/res-seasonal")
        }
    }

    defaultConfig {
        applicationId = "pushkar.chorus.music"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "2.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        val lastFmKey = localProperties.getProperty("LASTFM_API_KEY") ?: System.getenv("LASTFM_API_KEY") ?: ""
        val lastFmSecret = localProperties.getProperty("LASTFM_SECRET") ?: System.getenv("LASTFM_SECRET") ?: ""

        buildConfigField("String", "LASTFM_API_KEY", "\"$lastFmKey\"")
        buildConfigField("String", "LASTFM_SECRET", "\"$lastFmSecret\"")

        val githubClientId = localProperties.getProperty("GH_CLIENT_ID") ?: System.getenv("GH_CLIENT_ID") ?: ""
        val githubClientSecret = localProperties.getProperty("GH_CLIENT_SECRET") ?: System.getenv("GH_CLIENT_SECRET") ?: ""
        buildConfigField("String", "GH_CLIENT_ID", "\"$githubClientId\"")
        buildConfigField("String", "GH_CLIENT_SECRET", "\"$githubClientSecret\"")

        val isNightly = project.hasProperty("nightly") && project.property("nightly") == "true"
        buildConfigField("Boolean", "IS_NIGHTLY", isNightly.toString())

        val discordApplicationId = "1538302367584362536"
        val discordApplicationIdLong = 1538302367584362536L
        val discordRedirectScheme = "discord-$discordApplicationId"

        buildConfigField("String", "DISCORD_APPLICATION_ID", "\"$discordApplicationId\"")
        buildConfigField("long", "DISCORD_APPLICATION_ID_LONG", "${discordApplicationIdLong}L")
        buildConfigField("String", "DISCORD_REDIRECT_SCHEME", "\"$discordRedirectScheme\"")
        buildConfigField("Boolean", "CAST_AVAILABLE", "false")
        manifestPlaceholders["discordRedirectScheme"] = discordRedirectScheme

        // Dynamic build-time seasonal launcher icon from seasonal/config.json (or -PseasonalIcon=...)
        val seasonalOverride = (project.findProperty("seasonalIcon") as? String)
            ?.trim()?.lowercase()?.replace("-", "_")
        val activeSeasonalIcon = run {
            if (seasonalOverride in setOf("christmas", "new_year", "default")) {
                return@run seasonalOverride!!
            }
            val cfgFile = rootProject.file("seasonal/config.json")
            fun parseMonthDay(raw: String, fallback: MonthDay): MonthDay =
                runCatching {
                    val parts = raw.trim().split("-")
                    MonthDay.of(parts[0].toInt(), parts[1].toInt())
                }.getOrDefault(fallback)
            fun inWindow(today: MonthDay, start: MonthDay, end: MonthDay): Boolean =
                if (!start.isAfter(end)) !today.isBefore(start) && !today.isAfter(end)
                else !today.isBefore(start) || !today.isAfter(end)

            var mode = "auto"
            var xmasStart = MonthDay.of(12, 20)
            var xmasEnd = MonthDay.of(12, 30)
            var nyStart = MonthDay.of(12, 31)
            var nyEnd = MonthDay.of(1, 5)
            if (cfgFile.exists()) {
                runCatching {
                    val text = cfgFile.readText()
                    fun jsonVal(key: String): String? =
                        Regex("\"$key\"\\s*:\\s*\"([^\"]+)\"").find(text)?.groupValues?.getOrNull(1)
                    jsonVal("active_icon")?.let { mode = it.trim().lowercase().replace("-", "_") }
                    jsonVal("christmas_start")?.let { xmasStart = parseMonthDay(it, xmasStart) }
                    jsonVal("christmas_end")?.let { xmasEnd = parseMonthDay(it, xmasEnd) }
                    jsonVal("new_year_start")?.let { nyStart = parseMonthDay(it, nyStart) }
                    jsonVal("new_year_end")?.let { nyEnd = parseMonthDay(it, nyEnd) }
                }
            }
            when (mode) {
                "christmas", "xmas" -> "christmas"
                "new_year", "newyear" -> "new_year"
                "default", "none", "off" -> "default"
                else -> {
                    val today = MonthDay.now()
                    when {
                        inWindow(today, nyStart, nyEnd) -> "new_year"
                        inWindow(today, xmasStart, xmasEnd) -> "christmas"
                        else -> "default"
                    }
                }
            }
        }
        val (resolvedAppIcon, resolvedAppRoundIcon) = when (activeSeasonalIcon) {
            "christmas" -> "@mipmap/ic_launcher_christmas" to "@mipmap/ic_launcher_christmas_round"
            "new_year" -> "@mipmap/ic_launcher_new_year" to "@mipmap/ic_launcher_new_year_round"
            else -> "@mipmap/ic_launcher" to "@mipmap/ic_launcher_round"
        }
        manifestPlaceholders["appIcon"] = resolvedAppIcon
        manifestPlaceholders["appRoundIcon"] = resolvedAppRoundIcon
        manifestPlaceholders["defaultAliasEnabled"] = (activeSeasonalIcon == "default").toString()
        manifestPlaceholders["christmasAliasEnabled"] = (activeSeasonalIcon == "christmas").toString()
        manifestPlaceholders["newYearAliasEnabled"] = (activeSeasonalIcon == "new_year").toString()
        logger.lifecycle("Chorus seasonal APK icon: {} ({})", activeSeasonalIcon, resolvedAppIcon)
    }

    flavorDimensions += "abi"
    productFlavors {
        create("universal") {
            dimension = "abi"
            isDefault = true
            buildConfigField("String", "ARCHITECTURE", "\"universal\"")
        }
        create("arm64") {
            dimension = "abi"
            buildConfigField("String", "ARCHITECTURE", "\"arm64\"")
            ndk { abiFilters.add("arm64-v8a") }
        }
    }

    signingConfigs {
        create("persistentDebug") {
            storeFile = file("persistent-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        create("release") {
            storeFile = file("keystore/release.keystore")
            storePassword = System.getenv("STORE_PASSWORD") ?: "android"
            keyAlias = System.getenv("KEY_ALIAS") ?: "release"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "android"
        }
        getByName("debug") {
            keyAlias = "androiddebugkey"
            keyPassword = "android"
            storePassword = "android"
            storeFile = file("${System.getProperty("user.home")}/.android/debug.keystore")
        }
    }

    val sdkDirPath = localProperties.getProperty("sdk.dir")
        ?: System.getenv("ANDROID_HOME")
        ?: System.getenv("ANDROID_SDK_ROOT")
    val hasLocalNdk = sdkDirPath?.let { file("$it/ndk/$ndkVersion").exists() } == true
    val hasLocalCmake = sdkDirPath?.let { file("$it/cmake").listFiles()?.isNotEmpty() == true } == true
    val enableNativeGuard = hasLocalNdk && hasLocalCmake

    if (enableNativeGuard) {
        externalNativeBuild {
            cmake {
                path = file("src/main/cpp/CMakeLists.txt")
            }
        }
    } else {
        logger.lifecycle("Chorus NativeGuard: NDK/CMake not found locally; skipping libchorus_guard.so build (Kotlin RASP fallback active).")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            isCrunchPngs = false
            isDebuggable = false
            isJniDebuggable = false

            signingConfig = if (file("keystore/release.keystore").exists()) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            buildConfigField("String", "ARCHITECTURE", "\"release\"")
        }
        debug {
            applicationIdSuffix = ".debug"
            isDebuggable = true
            signingConfig = signingConfigs.getByName("debug")
            buildConfigField("String", "ARCHITECTURE", "\"debug\"")
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        jvmToolchain(21)
        compilerOptions {
            freeCompilerArgs.add("-Xmetadata-version=2.0.0")
            freeCompilerArgs.add("-opt-in=kotlin.RequiresOptIn")
            freeCompilerArgs.add("-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi")
            freeCompilerArgs.add("-opt-in=kotlinx.coroutines.FlowPreview")
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = false
        abortOnError = false
        checkDependencies = false
    }

    androidResources {
        generateLocaleConfig = true
    }

    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += listOf(
                "**/libandroidx.graphics.path.so",
                "**/libdatastore_shared_counter.so",
                // Prebuilt upstream libraries (already stripped or non-strippable without custom NDK)
                "**/libavcodec*.so",
                "**/libavdevice*.so",
                "**/libavfilter*.so",
                "**/libavformat*.so",
                "**/libavutil*.so",
                "**/libc++_shared.so",
                "**/libffmpegkit*.so",
                "**/libonnxruntime*.so",
                "**/libswresample*.so",
                "**/libswscale*.so",
            )
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "META-INF/NOTICE.md"
            excludes += "META-INF/CONTRIBUTORS.md"
            excludes += "META-INF/LICENSE.md"
            excludes += "META-INF/INDEX.LIST"
            excludes += "META-INF/io.netty.versions.properties"
            excludes += "META-INF/DEPENDENCIES"
        }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:${libs.versions.protobuf.get()}"
    }
    generateProtoTasks {
        all().forEach { task ->
            task.builtins {
                create("java") {
                    option("lite")
                }
                create("kotlin") {
                    option("lite")
                }
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Opt-in Compose compiler stability/metrics reports: pass -PcomposeReports=true
val enableComposeReports = (project.findProperty("composeReports") as? String)?.toBoolean() == true
if (enableComposeReports) {
    composeCompiler {
        reportsDestination.set(layout.buildDirectory.dir("compose_reports"))
        metricsDestination.set(layout.buildDirectory.dir("compose_metrics"))
    }
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-opt-in=kotlin.RequiresOptIn",
            "-opt-in=kotlinx.coroutines.ExperimentalCoroutinesApi",
            "-opt-in=kotlinx.coroutines.FlowPreview"
        )
        suppressWarnings.set(false)
    }
}

dependencies {

    implementation(libs.guava)
    implementation(libs.coroutines.guava)
    implementation(libs.concurrent.futures)

    implementation(libs.activity)
    implementation(libs.hilt.navigation)
    implementation(libs.navigation.compose)
    implementation(libs.datastore)

    implementation(libs.compose.runtime)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.util)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.animation)
    implementation(libs.compose.reorderable)

    implementation(libs.viewmodel)
    implementation(libs.viewmodel.compose)
    implementation(libs.lifecycle.process)

    implementation(libs.material3)
    implementation(libs.androidx.adaptive)
    implementation(libs.androidx.adaptive.layout)
    implementation(libs.androidx.adaptive.navigation)
    implementation(libs.palette)
    implementation(libs.materialKolor)
    implementation(libs.androidx.browser)

    implementation(libs.appcompat)
    implementation("androidx.documentfile:documentfile:1.1.0")

    implementation(libs.coil)
    implementation(libs.coil.network.okhttp)

    implementation(libs.ucrop)

    implementation(libs.shimmer)
    implementation(libs.haze)
    implementation(libs.haze.blur)

    implementation(libs.media3)
    implementation(libs.media3.session)
    implementation(libs.media3.hls)
    implementation(libs.media3.ui)
    implementation(libs.media3.okhttp)
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")

    implementation(libs.room.runtime)
    ksp(libs.room.compiler)
    implementation(libs.room.ktx)

    implementation(libs.hilt)
    implementation(libs.jsoup)
    ksp(libs.hilt.compiler)
    annotationProcessor("org.jetbrains.kotlin:kotlin-metadata-jvm:${libs.versions.kotlin.get()}")

    implementation(project(":innertube"))
    implementation(project(":kugou"))
    implementation(project(":lrclib"))
    implementation(project(":betterlyrics"))
    implementation(project(":simpmusic"))
    implementation(project(":youlyplus"))
    implementation(project(":canvas"))
    implementation(project(":artistvideo"))
    implementation(project(":applecanvas"))
    implementation(project(":chorusmusiccanvas"))
    implementation(project(":paxsenixlyrics"))
    implementation(project(":unison"))
    implementation(project(":metadata"))
    implementation(project(":dsp-core"))
    implementation(project(":shared"))

    implementation(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.json)

    implementation(libs.protobuf.javalite)
    implementation(libs.protobuf.kotlin.lite)

    coreLibraryDesugaring(libs.desugaring)
    implementation(libs.timber)
    implementation(libs.smoothCorner)
    implementation(libs.lottie.compose)
    implementation(libs.compose.material.icons.extended)
    implementation(libs.work.runtime.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.ffmpeg.kit.audio)

    testImplementation(libs.junit)
}

configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-metadata-jvm") {
            useVersion(libs.versions.kotlin.get())
            because("Required for Hilt Kotlin metadata compatibility")
        }
    }
}

tasks.register<Copy>("copyChangelogToAssets") {
    from(rootProject.file("changelog.json"))
    into(file("src/main/assets"))
}

tasks.named("preBuild") {
    dependsOn("copyChangelogToAssets")
}

val generateSharedResourceIds = tasks.register<pushkar.chorus.gradle.SharedResourceIdsTask>("generateSharedResourceIds") {
    sharedSources.from(
        rootProject.file("shared/src/commonMain/kotlin"),
        rootProject.file("shared/src/jvmSharedMain/kotlin"),
        rootProject.file("shared/src/androidMain/kotlin"),
    )
    androidResDirectories.from(file("src/main/res"), file("src/main/res-seasonal"))
    rPackage.set("pushkar.chorus.music")
}

androidComponents {
    onVariants { variant ->
        variant.sources.kotlin?.addGeneratedSourceDirectory(
            generateSharedResourceIds,
            pushkar.chorus.gradle.SharedResourceIdsTask::outputDirectory,
        )
    }
}

