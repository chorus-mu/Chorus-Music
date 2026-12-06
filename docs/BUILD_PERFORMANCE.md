# Chorus-Music — Build & Installation Performance Report (Baseline)

---

## 1. Environment

| Property | Measured Value |
|---|---|
| **CPU** | 13th Gen Intel(R) Core(TM) i5-13420H (8 physical cores, 12 logical processors) |
| **RAM** | 7.73 GB |
| **OS** | Windows (`win32`) |
| **JDK** | OpenJDK Temurin `21.0.12+8-LTS` |
| **Gradle** | `9.3.1` (wrapper) |
| **Android Gradle Plugin** | `9.0.0` |
| **Kotlin** | `2.3.10` (KSP `2.3.6`) |
| **Android SDK** | `compileSdk = 36`, `minSdk = 26`, `targetSdk = 36`, `ndkVersion = 27.0.12077973` |
| **Test Device / ADB** | `adb devices -l`: **No device or emulator attached** during baseline audit |

---

## 2. Baseline Measurements

All Gradle commands were executed via `.agents/skills/gradle-run/scripts/gradle_run.py` (`--console=plain --no-scan`) with dependencies already cached locally:

| Measurement | Command | Result | Elapsed Time |
|---|---|---|---:|
| **Baseline Unit Tests (`:innertube`, `:canvas`)** | `.\gradlew.bat :innertube:testDebugUnitTest :canvas:test` | `:innertube:testDebugUnitTest` **FAILED** (`SearchVideoTest > initializationError`, live YouTube network call); `:canvas:test` **PASSED** | `36.734 s` |
| **Baseline `:canvas:test` (isolated)** | `.\gradlew.bat :canvas:test` | **PASSED** (4 tasks: 1 executed, 3 up-to-date) | `9.969 s` |
| **Baseline Incremental Packaging (`:app:assembleDebug`)** | `.\gradlew.bat :app:assembleDebug` | **PASSED** (217 tasks: 6 executed, 211 up-to-date) | `175.485 s` (`2m 55s`) |
| **Baseline Clean Build + Packaging (`clean :app:assembleDebug`)** | `.\gradlew.bat clean :app:assembleDebug` | **PASSED** (1 warning in `MusicService.kt:3393`) | `805.078 s` (`13m 25s`) |
| **Baseline Warm UP-TO-DATE Check** | `.\gradlew.bat :app:assembleDebug` | **PASSED** (217/217 up-to-date) | `18.812 s` |
| **Baseline APK Size (`app-debug.apk`)** | `app/build/outputs/apk/debug/app-debug.apk` | Generated | `118.06 MB` |
| **Installation / First Launch** | `adb devices -l` | **Not tested** (no device/emulator connected) | N/A |

---

## 3. Baseline APK Size Breakdown (`app-debug.apk` — 118.06 MB)

Top contributors inside the APK:
- **DEX files (`classes.dex` – `classes37.dex`)**: `classes.dex` (34.1 MB uncompressed / 9.06 MB compressed), `classes33.dex` (23.87 MB / 8.12 MB), `classes34–37.dex` (~10 MB each).
- **FFmpegKit native libraries (4 ABIs: `arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`)**: `libavcodec*.so` (~42.7 MB uncompressed across 4 ABIs) + `libavfilter`, `libavformat`, `libavutil`, `libswresample`, `libswscale`, `libffmpegkit`, `libc++_shared`.
- **Kuromoji IPADIC dictionaries**: `tokenInfoDictionary.bin` (8.98 MB), `tokenInfoFeaturesMap.bin` (8.57 MB), `doubleArrayTrie.bin` (5.39 MB), `tokenInfoTargetMap.bin` (5.26 MB), `connectionCosts.bin` (3.30 MB) — **~31.5 MB uncompressed (~13 MB compressed)**.
- **Fonts**: `font_merriweather.ttf` (4.41 MB), `google_sans_flex.ttf` (4.39 MB), `sans_flex.ttf` (3.81 MB).

---

## 4. Identified Build Bottlenecks & Optimizations Performed

1. **Memory Over-Subscription (`gradle.properties`)**: `org.gradle.jvmargs=-Xmx5g` + `kotlin.daemon.jvmargs=-Xmx5g` (10 GB total max heap) on a **7.73 GB RAM** machine caused heavy OS swap thrashing (`13m 25s` clean build). **Fixed**: Tuned to `org.gradle.jvmargs=-Xmx3g -XX:MaxMetaspaceSize=768m` and `kotlin.daemon.jvmargs=-Xmx2g`.
2. **Parallelism, Build Cache & Configuration Cache**: **Enabled** `org.gradle.parallel=true`, `org.gradle.caching=true`, `org.gradle.configuration-cache=true`, and `org.gradle.workers.max=8` after removing `gradle.taskGraph.whenReady` from root `build.gradle.kts`.
3. **Unused Dependency & DEX Surface Reduction**: Removed Firebase BOM/Analytics/Crashlytics, Play Services Auth, Google Drive API, Haze, Glance, Retrofit/Gson, Cast/MediaRouter, Apache Commons Lang3, and `ktor-client-cio`.

---

## 5. Post-Optimization Measurements

| Measurement | Baseline | Post-Cleanup | Notes |
|---|---:|---:|---|
| **`:app:assembleDebug` + `:canvas:test`** (after dependency/build changes) | `805.078 s` (clean) | `623.468 s` | Full recompile of `:app` + modified submodules + `:canvas:test` passed |
| **Warm UP-TO-DATE `:app:assembleDebug`** | `18.812 s` | `18.031 s` | `Configuration cache entry reused.` (217/217 up-to-date) |
| **Debug APK Size (`app-debug.apk`)** | `118.06 MB` | `110.74 MB` | **-7.32 MB** without removing any active features |
| **Installation / First Launch** | Not tested | Not tested | No ADB device/emulator attached |

## 6. Remaining Limitations
- The **2-minute clean build target** is not achievable on this **7.73 GB RAM / 12-thread** host without removing `kuromoji-ipadic` (~31.5 MB uncompressed), ABI-splitting `ffmpeg-kit-audio`, or consolidating the 13 Gradle modules (all Tier 3 changes held for explicit approval).
- Installation and first-launch verification require a connected Android device (e.g., CMF Phone 1) or emulator.
