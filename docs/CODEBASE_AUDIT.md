# Chorus-Music — Codebase & Architecture Audit

> **Status**: Baseline audit (pre-modification). All findings below are verified directly from repository files, `build.gradle.kts` scripts, `gradle/libs.versions.toml`, `AndroidManifest.xml`, and Kotlin source inspection.

---

## 1. Repository Structure

| Path | Purpose | Notes |
|---|---|---|
| `app/` | Main Android application (`pushkar.chorus.music`) | 475 `.kt` files (`main/` only; no `test/` or `androidTest/`), 528 `res/` files, 6 `res-seasonal/` files, 5 `assets/`, 47 Room schema JSONs (`app/schemas/`) |
| `innertube/` | Android Library (`com.music.innertube`) | 104 `main` `.kt`, 3 `test` `.kt` (YouTube/InnerTube API + NewPipeExtractor) |
| `kugou/` | Android Library (`com.music.kugou`) | 5 `main` `.kt` (KuGou lyrics client) |
| `lrclib/` | Android Library (`com.music.lrclib`) | 2 `main` `.kt` (LrcLib client) |
| `betterlyrics/` | Android Library (`com.music.betterlyrics`) | 3 `main` `.kt` (BetterLyrics + `TTMLParser`) |
| `simpmusic/` | Android Library (`com.music.simpmusic`) | 2 `main` `.kt` (SimpMusic lyrics client) |
| `youlyplus/` | Android Library (`com.music.youlyplus`) | 2 `main` `.kt` (YouLyPlus multi-server client) |
| `paxsenixlyrics/` | Android Library (`com.music.paxsenix`) | 2 `main` `.kt` (Paxsenix Apple Music lyrics client) |
| `artistvideo/` | Android Library (`pushkar.chorus.music.artistvideo`) | 2 `main` `.kt` (Compose + Media3 artist video canvas) |
| `canvas/` | Kotlin/JVM Library | 5 `main` `.kt`, 1 `test` `.kt` (Canvas artwork providers: Boidu, Tidal, Apple Music) |
| `chorusmusiccanvas/` | Kotlin/JVM Library | 1 `main` `.kt` (`ChorusMusicCanvasProvider`) |
| `applecanvas/` | Kotlin/JVM Library | 2 `main` `.kt` (`AppleMusicCanvasProvider`, `AppleMusicTokenProvider`) |
| `unison/` | Kotlin/JVM Library | 2 `main` `.kt` (Unison lyrics client) |
| `seasonal/` | Seasonal icon generator assets & Python script | Generates `app/src/main/res-seasonal/` |
| `automation/` | Overnight ADB/Gradle verification scripts | `run-overnight-loop.ps1`, `task-manifest.json` |
| `assets/`, `fastlane/`, `.github/` | Repo branding, Play/F-Droid metadata, CI (`android-build.yml`, `codeql.yml`) | Build & release automation |

### Native / Rust / JNI Finding
- **Verified**: There is **no** Rust (`Cargo.toml`, `.rs`), C/C++ (`CMakeLists.txt`, `.cpp`, `.c`), or custom JNI (`external fun`, `System.loadLibrary`) code in this repository.
- Prebuilt `.so` libraries in the APK come exclusively from third-party AARs (`ffmpeg-kit-audio`, `androidx.graphics.path`, `datastore`).
- `app/proguard-rules.pro` contains a stale keep rule for `pushkar.chorus.music.recognition.VibraSignature { native <methods>; }`, which does not exist in `app/src/`.

---

## 2. Android Module Structure

The build comprises **13 Gradle modules**: 1 Android application (`:app`), 8 Android libraries (`:innertube`, `:kugou`, `:lrclib`, `:betterlyrics`, `:simpmusic`, `:youlyplus`, `:paxsenixlyrics`, `:artistvideo`), and 4 Kotlin/JVM libraries (`:canvas`, `:chorusmusiccanvas`, `:applecanvas`, `:unison`).
Nine of the 12 library modules contain only **1 to 3 `.kt` files**, yet each incurs full Gradle project configuration, Android manifest/resource merging (for the 8 Android library modules), and Kotlin compilation overhead.

---

## 3. Kotlin Architecture (`:app`)

- **Entry Points**:
  - `App.kt` (`@HiltAndroidApp`, `SingletonImageLoader.Factory`): Installs `CrashHandler`, initializes `CipherDeobfuscator`, plants `Timber.DebugTree`, schedules `SeasonalIconWorker`, configures `YouTube.locale`/proxy from DataStore, and builds Coil `ImageLoader`.
  - `MainActivity.kt` (`@AndroidEntryPoint`, 1,301 lines): Single-activity Compose host; binds `MusicService` via `ServiceConnection`, provides `LocalDatabase` and `LocalPlayerConnection` via `CompositionLocalProvider`, hosts `AppNavHost` + `BottomSheetPlayer`.
- **Playback (`playback/`)**:
  - `MusicService.kt` (3,495 lines): `MediaLibraryService`, `Player.Listener`, `PlaybackStatsListener.Callback`. Owns `ExoPlayer` (`DefaultRenderersFactory` with EQ & silence audio processors), manual `AudioFocusRequest` via `AudioManager`, `MediaLibrarySession`, `ChorusNotificationProvider`, `SleepTimer`, and lyrics preloading.
  - `PlayerConnection.kt`: Exposes reactive `StateFlow`s (`playbackState`, `isPlaying`, `mediaMetadata`, queue/repeat/shuffle) to Compose UI.
  - `ExoDownloadService.kt`, `AudioExportService.kt` (FFmpegKit), `playback/queues/*`, `LockscreenPlayerManager.kt`.
- **UI & Lockscreen/AOD**:
  - 100% Jetpack Compose + Material 3 (`Screens.kt`, `NavigationBuilder.kt`, 29 `@HiltViewModel`s).
  - Lockscreen/AOD (`ui/screens/lockscreen/`): `LockscreenActivity`, `LockscreenPlayer`, `LockscreenClock`, `LockscreenAodOverlay` (60s Lissajous burn-in shift), `LockscreenPaletteExtractor`, `LockscreenBiometricHelper`.
- **Persistence**:
  - Room `InternalDatabase` (`db/MusicDatabase.kt`, `DB_NAME = "song.db"`, **version 47**, 17 entities, 3 views, 2 DAOs, WAL mode, 4-thread executors).
  - Jetpack DataStore Preferences (`constants/PreferenceKeys.kt`, `utils/DataStore.kt`).
- **Recommendation & Listening History**:
  - **Verified**: No `ChorusRec` or `ContextualBandit` implementation exists in `:app`.
  - Recommendations & history are driven by `HomeViewModel`, `HistoryViewModel`, `StatsViewModel`, and `SimilarRecommendation` using local Room tables (`Event`, `PlayCountEntity`, `RelatedSongMap`, `SpeedDialItem`) + `:innertube` (`YouTube.home`, `YouTube.related`, `YouTube.next`, `YouTube.explore`).
  - `api/FlowNeuroengineApi.kt` (`@POST("/v1/brain/analyze")`) is defined using Retrofit, but has **0 references** anywhere else in `:app`.

---

## 4. Existing Technologies

- **Build**: Gradle `9.3.1`, AGP `9.0.0`, Kotlin `2.3.10`, KSP `2.3.6` (no KAPT), JDK `21`, Protobuf plugin `0.10.0`.
- **DI**: Hilt `2.59.1` (`@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel`, `@EntryPoint`).
- **UI**: Jetpack Compose `1.10.2`, Material 3 `1.5.0-alpha18`, Adaptive `1.3.0-alpha09`, MaterialKolor `4.1.1`, Coil 3 (`3.3.0`), Lottie `6.6.2`, Shimmer `1.3.3`, SmoothCorner `v1.0.0`, Reorderable `3.0.0`.
- **Media**: Media3 `1.7.1` (`exoplayer`, `session`, `hls`, `ui`, `okhttp`), FFmpegKit Audio `6.0-2`.
- **Networking**: OkHttp (29 files in `:app`), Ktor `3.4.0` (CIO + OkHttp engines across submodules and 8 `:app` files), Retrofit `2.11.0` (1 unused file), Jsoup `1.22.1`, NewPipeExtractor `v0.25.2`.
- **Data / Async**: Room `2.8.4`, DataStore `1.2.0`, WorkManager `2.10.0`, Coroutines / Flow / StateFlow, Kotlinx Serialization `1.8.0` (and `1.6.3` hardcoded in 2 modules), Protobuf `4.33.5`.

---

## 5. Dependency Overview

*(Full breakdown in `docs/DEPENDENCY_AUDIT.md`.)*
- `gradle/libs.versions.toml` declares **64** library entries and **5** plugin entries; `app/build.gradle.kts` also adds Firebase BOM/Analytics/Crashlytics, `material-icons-extended:1.7.8`, and `kotlin-metadata-jvm` directly.
- Multiple libraries are declared in `app/build.gradle.kts` with **0 Kotlin usages**: Firebase (`firebase-bom`, `firebase-analytics`, `firebase-crashlytics`), Google Drive / Play Services Auth (`play-services-auth`, `google-api-client-android`, `google-api-services-drive`), `haze`, `androidx-glance-appwidget`, `media3-cast`, `mediarouter`, `cast-framework`.

---

## 6. Build Configuration

- `gradle.properties`:
  - `org.gradle.jvmargs=-Xmx5g -XX:MaxMetaspaceSize=1g -Dfile.encoding=UTF-8`
  - `kotlin.daemon.jvmargs=-Xmx5g`
  - **Missing**: `org.gradle.parallel=true`, `org.gradle.caching=true`, `org.gradle.configuration-cache=true`, `org.gradle.workers.max`.
- `build.gradle.kts` (root):
  - Disables `check*AarMetadata` tasks and uses `gradle.taskGraph.whenReady` to touch empty output files.
  - `google-services` and `firebase-crashlytics-gradle` are on root `buildscript` classpath and conditionally applied in `app/build.gradle.kts` if `google-services.json` exists.
- `app/build.gradle.kts`:
  - `compileSdk = 36`, `minSdk = 26`, `targetSdk = 36`, `isCoreLibraryDesugaringEnabled = true`.
  - `packaging.jniLibs.useLegacyPackaging = true` + 20 `keepDebugSymbols` entries.
  - `preBuild` depends on `copyChangelogToAssets` (copies `changelog.json` into `app/src/main/assets/` on every build).

---

## 7. Compilation & Build Bottlenecks

1. **JVM Heap Over-Allocation on 7.73 GB RAM**: `org.gradle.jvmargs=-Xmx5g` + `kotlin.daemon.jvmargs=-Xmx5g` (10 GB combined max heap on a 7.73 GB physical RAM host) causes severe memory pressure and OS paging.
2. **Parallelism & Caching Disabled**: `org.gradle.parallel`, `org.gradle.caching`, and `org.gradle.configuration-cache` are all unset/disabled across a 13-module build.
3. **37+ DEX Files & Heavy Unused/Large Libraries**: `app-debug.apk` is **118.06 MB** (`classes.dex`–`classes37.dex`), inflated by unused dependencies (Firebase, Play Services Auth/Drive, Cast, Glance, Haze, Retrofit), 4-ABI `ffmpeg-kit-audio` native libraries, and `kuromoji-ipadic` (~31.5 MB uncompressed `.bin` dictionaries).
4. **Dual HTTP & JSON Stacks**: Both Ktor CIO and Ktor OkHttp are pulled in across modules, plus Retrofit + Gson (unused), `org.json`, and `kotlinx-serialization-json` (`1.6.3` vs `1.8.0`).
5. **Version-check / task-graph hacks**: `gradle.taskGraph.whenReady` iterates `allTasks` on every invocation (breaks configuration cache).

---

## 8. Unnecessary Complexity

- **Duplicate lyrics providers in `lyrics/bitchord/`**: 7 provider files (`BetterLyrics.kt`, `KuGou.kt`, `LyricsPlus.kt`, `Musixmatch.kt`, `PaxSenix.kt`, `SimpMusicLyrics.kt`, `Unison.kt`) duplicate the Gradle submodules and `MusixmatchClient.kt` with 0 callers.
- **Stubbed Cast infrastructure**: `CastOptionsProvider.kt` and `CastConnectionHandler.kt` are no-op stubs while `CAST_AVAILABLE = false`, yet `media3-cast`, `mediarouter`, and `cast-framework` are still compiled and packaged.
- **Dead `FlowNeuroengineApi.kt`**: Retrofit interface + DTOs + `BuildConfig.FLOW_NEURO_*` fields with 0 callers.
- **`local.properties` duplicate line**: `sdk.dir` is listed twice.

---

## 9. Potentially Removable Files

| File / Path | Reason | Risk |
|---|---|---|
| `app/src/main/kotlin/com/music/chorus/api/FlowNeuroengineApi.kt` | 0 references in `:app` | Safe & reversible |
| `app/src/main/kotlin/com/music/chorus/lyrics/bitchord/{BetterLyrics,KuGou,LyricsPlus,Musixmatch,PaxSenix,SimpMusicLyrics,Unison}.kt` | 0 references; superseded by submodules & `MusixmatchClient` | Safe & reversible (verify each has 0 internal callers first) |
| `canvas/bin/` | Stray build/IDE output directory | Safe & reversible |

---

## 10. Potentially Removable Dependencies

*(Detailed in `docs/DEPENDENCY_AUDIT.md`.)*
- **Zero-usage in `:app`**: `firebase-bom`, `firebase-analytics`, `firebase-crashlytics`, `play-services-auth`, `google-api-client-android`, `google-api-services-drive`, `haze`, `androidx-glance-appwidget`, `media3-cast`, `mediarouter`, `cast-framework`.
- **Unused-caller only**: `retrofit`, `retrofit-gson` (only in dead `FlowNeuroengineApi.kt`).
- **Trivial stdlib replacement**: `apache-lang3` (only `RandomStringUtils` in `ArtistEntity.kt` and `PlaylistEntity.kt`).
- **Unused catalog entries**: `accompanist-lyrics-ui`, `accompanist-lyrics-core`, `quickjs-kt`, `kotlinx-atomicfu`, `youtubedl-android-*`, `compose-material-icons-core`.
- **Duplicate/inconsistent declaration**: Hardcoded `androidx.compose.material:material-icons-extended:1.7.8` in `app/build.gradle.kts` (while `libs.versions.toml` defines `compose-material-icons-extended`); hardcoded `kotlinx-serialization-json:1.6.3` in `:chorusmusiccanvas` and `:applecanvas`.

---

## 11. Risk Assessment

- **Low Risk**: Removing unused dependencies with 0 references (`haze`, `glance-appwidget`, `play-services-auth`, `google-api-*`, `firebase-*`, `retrofit*` + `FlowNeuroengineApi.kt`), replacing `apache-lang3` `RandomStringUtils`, tuning `gradle.properties` (`-Xmx3g`, `parallel=true`, `caching=true`), removing unused `bitchord/` duplicates.
- **Medium Risk**: Removing `media3-cast` / `mediarouter` / `cast-framework` (must check `AndroidManifest.xml` `<meta-data>` for `CastOptionsProvider` and `Player.kt` / `CastConnectionHandler.kt` references); unifying Ktor CIO -> OkHttp in `:lrclib`, `:betterlyrics`, `:simpmusic`, `:paxsenixlyrics`; enabling `configuration-cache` (needs verification against `gradle.taskGraph.whenReady` and `copyChangelogToAssets`).
- **High Risk (Do NOT do without explicit user approval)**: Removing `kuromoji-ipadic` (breaks Japanese kanji-to-romaji transliteration in `LyricsUtils.kt`), removing `ffmpeg-kit-audio` (breaks `AudioExportService`), merging the 12 subprojects into `:app`, upgrading AGP/Kotlin/Room/Media3 versions, or altering Room schemas/migrations.

---

## 12. Components That Must Remain Untouched (Functional Preservation)

- `MusicService.kt`, `PlayerConnection.kt`, `MediaLibrarySessionCallback.kt`, `ChorusNotificationProvider.kt`, audio focus, silence skipping, EQ (`eq/`).
- `LockscreenActivity.kt` & all `ui/screens/lockscreen/*` + AOD 60s burn-in protection.
- Room `InternalDatabase` v47, all 17 entities, 47 schema JSONs, and migrations.
- DataStore `PreferenceKeys.kt` and user settings persistence.
- `LocalRecommendation` / `HomeViewModel` / `HistoryViewModel` / `StatsViewModel` local listening history & Innertube integration.
- All 14 active lyrics providers, `LyricsHelper`, `LyricsUtils` (including `kuromoji-ipadic` & `tinypinyin` unless user approves removal), `AudioExportService` (`ffmpeg-kit-audio`), `LocalPlaylistScreen` (`ucrop`), `SeasonalIconWorker`, `MainActivity` Lottie/adaptive UI.

---

## 13. Recommended Cleanup Plan (For Approval)

### Tier 1 — Safe & Reversible (Recommended to execute first)
1. **Tune `gradle.properties`**: Set `org.gradle.jvmargs=-Xmx3g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8`, `kotlin.daemon.jvmargs=-Xmx2g`, `org.gradle.parallel=true`, `org.gradle.caching=true`, `org.gradle.workers.max=8` (sized for 7.73 GB RAM / 12-thread CPU; avoids 10 GB swap thrashing).
2. **Remove 0-usage dependencies from `app/build.gradle.kts` & `libs.versions.toml`**: `haze`, `androidx-glance-appwidget`, `play-services-auth`, `google-api-client-android`, `google-api-services-drive`, `firebase-bom`/`analytics`/`crashlytics` (and unused root buildscript classpath if unused), plus unused catalog entries (`accompanist-lyrics-*`, `quickjs-kt`, `kotlinx-atomicfu`, `youtubedl-android-*`, `compose-material-icons-core`).
3. **Remove dead `FlowNeuroengineApi.kt` + `retrofit` / `retrofit-gson`** (0 callers).
4. **Replace `apache-lang3` (`RandomStringUtils`)** in `ArtistEntity.kt` and `PlaylistEntity.kt` with a 3-line Kotlin stdlib helper and remove `apache-lang3`.
5. **Remove verified dead `bitchord/` provider duplicates** (`BetterLyrics.kt`, `KuGou.kt`, `LyricsPlus.kt`, `Musixmatch.kt`, `PaxSenix.kt`, `SimpMusicLyrics.kt`, `Unison.kt`) and stale `VibraSignature` ProGuard rule.
6. **Align `kotlinx-serialization-json`** in `:chorusmusiccanvas` and `:applecanvas` to `libs.kotlinx.serialization.json` (`1.8.0`) and `material-icons-extended` in `app/build.gradle.kts` to `libs.compose.material.icons.extended` (or keep `1.7.8` if intentional—will verify).

### Tier 2 — Moderate Risk (Requires careful verification)
1. **Remove `media3-cast`, `mediarouter`, `cast-framework`** along with the stub `CastOptionsProvider` manifest meta-data (since `CAST_AVAILABLE = false` and `CastOptionsProvider`/`CastConnectionHandler` are empty stubs).
2. **Standardize Ktor engine on `ktor-client-okhttp`** across `:lrclib`, `:betterlyrics`, `:simpmusic`, `:paxsenixlyrics` (eliminating duplicate `ktor-client-cio` transitive graph).
3. **Fix root `build.gradle.kts` `taskGraph.whenReady`** and `copyChangelogToAssets` so Gradle **Configuration Cache** (`org.gradle.configuration-cache=true`) can be enabled safely.
4. **Fix verified lyrics bugs**: `LyricsHelper.currentLyricsJob` cross-cancellation, `MusicService.preloadLyrics` saving `provider = "Unknown"`, `LyricsMenuViewModel.refetchLyrics` `runBlocking` on Room thread, `Lyrics.kt` running `withFrameMillis` while paused.

### Tier 3 — Potentially Breaking / Architectural / Version-Changing (NOT recommended without explicit approval)
- Removing `kuromoji-ipadic` (saves ~13 MB compressed APK, ~31.5 MB uncompressed, but degrades Japanese kanji-to-romaji).
- Splitting or ABI-filtering `ffmpeg-kit-audio` (reduces debug APK size, but `arm64-v8a`-only breaks x86/x86_64 emulators unless configurable).
- Consolidating the 9 tiny (1–3 file) Gradle submodules into `:app`.
- Upgrading AGP/Kotlin/Room/Compose versions or modifying Room schemas/migrations.
