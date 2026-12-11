# Chorus-Music KMP Migration — Live Progress

> Single source of truth for where the migration stands. Update it after every step.
> Any new chat or IDE session must read this file and `KMP_MIGRATION.md` first.

---

## Project

**Repo:** `C:\Users\pushk\OneDrive\Desktop\Chorus-Music`
**Goal:** Turn Chorus into one cohesive multiplatform app (shared database, settings,
view models, player logic and screens) for Android, desktop (Windows/macOS/Linux),
a terminal frontend, and later iOS, without breaking the existing Android app.

**Order (decided):** 1. Desktop → 2. Terminal → 3. iOS. iOS is on hold; do no iOS work.

**Reference:** `.planning/KMP_MIGRATION.md` has all rules, phases and rollback steps.
**Architecture reference:** Metrolist (`C:\Users\pushk\OneDrive\Desktop\Metrolist`).
Study only. It is GPL-3.0, so never copy its code (see Rule 4).

---

## Rules (summary, full text in KMP_MIGRATION.md)

1. **Never break Android.** (amended, approved) `app` changes only by moving code into
   `:shared` and updating imports; Android behavior stays identical. Android build
   after every step, device test at the end of each phase.
   **Allowed boundary fixes** (approved): local `val` for a lost smart cast, and
   `internal` → `public` on moved declarations `app` uses. Each one is logged below
   under "Boundary fixes".
2. **Nothing pushed to GitHub until it works** on a real device, confirmed by the user.
3. **No local commits until it works.** Changes stay staged (`git add`) only.
4. **Clean room.** Never copy GPL-3.0 code (Metrolist included). Learn structure and
   library choices, then write Chorus code from scratch.
5. One step at a time. Verify the build before the next step.

**Build commands on this machine (PowerShell):**
- Android: `.\gradlew.bat assembleDebug --no-daemon` (per chorus-qa-and-safety skill)
- Desktop: `.\gradlew.bat :desktopApp:run`
- Clear stale daemons: `.\gradlew.bat --stop`
- The `.\` prefix is required in PowerShell.

---

## Current Git State

- **Branch:** `chore/kmp-infrastructure`
- **Commit 1 (D2 milestone):** everything through D2c2, made after the user confirmed
  the release APK works on the phone (Rules 2 and 3 satisfied). Pushed to
  `origin` = https://github.com/chorus-mu/Chorus-Music as branch
  `chore/kmp-infrastructure`. `main` is untouched until the user merges.
- **From D3 on:** back to staged-only (Rule 3) until the next phone test passes.
- **Review changes since the commit:** `git diff --staged`

---

## Done

### Phase 1 — Infrastructure ✅
- KMP plugin aliases in `gradle/libs.versions.toml`
- `gradle/kmp-library.gradle.kts` convention script (not applied by anything yet)

### Phase 2 — Library modules converted to KMP ✅
`canvas`, `unison`, `kugou`, `lrclib`, `betterlyrics`, `simpmusic`, `youlyplus`,
`innertube` (105 files). Sources moved `src/main` → `src/commonMain`.
`AndroidManifest.xml` dropped where present. Android build passed after each.

### Phase 3 Part A — Platform targets on the 8 modules ✅
Each has `jvm("desktop")`, `iosArm64()`, `iosSimulatorArm64()`.
- Desktop target: used by `desktopApp` and later `terminalApp`.
- iOS targets: declared only, never compiled (Windows can't build Apple targets).
- Redundant hand-written `iosMain` wiring removed (it caused hierarchy-template warnings).

### Desktop shell ✅ (placeholder)
- `desktopApp/` module, Compose Multiplatform, `:desktopApp:run` opens a window that
  shows "Chorus Music — Desktop". No real screens yet. That is expected: all screens
  live in `app` and are Android-only today.
- `desktopApp` now names its Compose libraries directly (`libs.cmp.*` in the version
  catalog) instead of the deprecated `compose.runtime`-style shortcuts. Removed the
  unused `components-resources` dependency.
- Compose Multiplatform bumped 1.7.3 → **1.10.3** (verified on Android and desktop).
  Reason: 1.10.3 is built on Jetpack Compose 1.10.5, the same generation as the
  Android app's Compose 1.10.2. Only `desktopApp` applies this plugin.

---

## Verification

- ✅ Android: `.\gradlew.bat :app:assembleDebug` BUILD SUCCESSFUL (14 min, config
  cache invalidated by the catalog change). Covers the `iosMain` cleanup, CMP 1.10.3
  and the `libs.cmp.*` entries.
- ✅ Desktop: `.\gradlew.bat :desktopApp:run` opens the "Chorus Music — Desktop"
  window on CMP 1.10.3 with `libs.cmp.*`. No deprecation warnings.
- Note: 32 stale Gradle daemons were running. Run `.\gradlew.bat --stop` before builds.

---

## Full `app` analysis (measured)

492 files, about 136,000 lines.

| Category | Files | Meaning |
|---|---|---|
| Clean | 152 | No platform imports |
| Java-only | 30 | Only `java.*`. Fine on desktop, replace for iOS |
| Needs KMP library | 47 | Room, DataStore, lifecycle, navigation |
| Hard | 263 | Android APIs, Hilt, Media3, etc. (upper bound) |

By package: `ui` 222 files (123 hard), `lyrics` 46, `utils` 44, `db` 33 (30 need Room
KMP), `viewmodels` 28 (all hard), `playback` 21 (20 hard), `spotify` 15 (0 hard).

Files per dependency: `android.*` 200, Compose 239 (same API in CMP), Navigation 83,
Media3 63, `PlayerConnection` 62, Coil 59 (already KMP), Hilt 56, `androidx.core` 54,
Timber 53, lifecycle 46, Room 31, DataStore 14, WorkManager 3.

Stays Android-only no matter what: widgets, notifications, lock screen player, media
session / Android Auto, equalizer, FFmpeg audio export, WorkManager jobs.

---

## How Metrolist does it (studied, not copied)

| Area | Metrolist approach | Chorus today |
|---|---|---|
| Layout | One `:shared` module (835 common files: UI 353, db 64, playback 51, viewmodels 22) + thin `:androidApp` (290 files) + thin `:desktopApp` | Everything in `:app` |
| Source sets | `commonMain`, `jvmSharedMain` (Android+desktop), `skikoMain` (desktop+iOS), `androidMain`, `desktopMain`, `iosMain` | n/a |
| DI | Koin, `startKoin` in Android `App.kt` and desktop `Main.kt` | Hilt |
| Database | Room multiplatform, `expect fun getDatabaseBuilder(context: Any?)` per platform | Room 2.8.4 (Android) |
| Settings | DataStore + multiplatform-settings | DataStore (Android) |
| Player | Common `PlayerSession` interface; Media3 lives in `androidApp`; desktop backend in `desktopMain` | `MusicService` + `PlayerConnection` (Media3) |
| Navigation | navigation3 (multiplatform) | androidx navigation-compose |
| Material3 | JetBrains `org.jetbrains.compose.material3` on all platforms | Google material3 1.5.0-alpha18 |
| Platform APIs | 51 `expect` declarations in `commonMain` | direct `android.*` calls |
| Versions | Kotlin 2.5.0, CMP 1.13.0, AGP 9.5.3, Room 3 | Kotlin 2.3.10, AGP 9.0.0, Room 2.8.4 |

---

## Desktop plan (bottom-up, one step at a time)

Goal: desktop shows the same screens as Android, from one shared codebase.

| Step | What | Touches `app`? | Status |
|---|---|---|---|
| D0 | Align Compose Multiplatform to 1.10.3 | No | ✅ Done (Android + desktop verified) |
| D1 | Create empty `:shared` KMP module (android + desktop targets) | No | ✅ Done (`:shared:assemble` + Android verified) |
| D2 | Move models, constants, clean utils into `shared` | Yes | D2a ✅ (22), D2b ✅ (15), D2c1 ✅ (11), D2c2 ✅ (7). 55 moved. Phone test next |
| D3 | Database → Room multiplatform (same DB name + schema version) | Yes | Not started |
| D4 | Preferences → multiplatform DataStore | Yes | Not started |
| D5 | Hilt → Koin | Yes | Not started |
| D6 | ViewModels → multiplatform ViewModel | Yes | Not started |
| D7 | Player interface in `shared`; Media3 stays in `app`; desktop backend | Yes | Not started |
| D8 | Navigation → multiplatform navigation | Yes | Not started |
| D9 | Screens → `shared`, one feature at a time | Yes | Not started |
| D10 | `desktopApp` renders the shared UI | No | Not started |

Open technical question for D9 (Material3 versions, from JetBrains release notes):

| Compose Multiplatform | Jetpack Compose | Material3 |
|---|---|---|
| 1.10.3 | 1.10.5 | 1.5.0-alpha08 |
| 1.11.x | 1.11 | 1.5.0-alpha15 |
| 1.12.2 | 1.12.1 | 1.5.0-alpha22 |
| 1.13.0 | 1.13 | 1.5.0 (needs Kotlin 2.4.20) |

The Android app uses Material3 1.5.0-alpha18. With 1.10.3, shared screens can only
use Material3 APIs that exist in alpha08. 1.12.x covers alpha18 but would raise the
Android app's Compose from 1.10 to 1.12. Decide before D9, with a device test.

---

## Decisions (approved by the user)

1. **Rule 1 amended.** `app` may change only by moving code into `:shared` and
   updating imports. Android behavior must stay identical. Android build after every
   step, device test at the end of each phase.
2. **Patch checkpoints on.** After each verified step:
   `git diff --staged --binary --output=.planning/patches/step-NN-<name>.patch`.
   `.planning/patches/` is in `.git/info/exclude`, so patches are never staged.

| Patch | State it captures |
|---|---|
| `step-00-D0-cmp-1.10.3.patch` | Phases 1, 2, 3A + desktop shell + CMP 1.10.3 (Android + desktop verified) |
| `step-01-D1-shared-module.patch` | + empty `:shared` module (Android + desktop verified) |
| `step-02-D2a-models-constants-utils.patch` | + 22 files moved to `:shared`, `app` depends on `:shared` (Android + shared desktop compile verified) |
| `step-03-D2b-lyrics-core.patch` | + 15 lyrics-core files, boundary fixes (Android 2m58s + shared desktop verified) |
| `step-04-D2c1-jvmshared.patch` | + `jvmSharedMain` source set, 11 more files (Android 3m41s + shared desktop verified) |
| `step-05-D2c2-logger-orgjson.patch` | + `ChorusLog`, org.json compile-only, Ktor in `:shared`, 7 more files (Android 3m18s + shared desktop verified) |

### D2 details

**How files move:** `git mv` into `shared/src/commonMain/kotlin/<package path>/`.
Package names stay the same, so no import in `app` changes. The only `app` edit is
`implementation(project(":shared"))` in `app/build.gradle.kts`.

**`:shared` now has:** kotlinx-serialization plugin, `api` dependencies on
`kotlinx-coroutines-core` (1.10.2, same as `app`) and `kotlinx-serialization-json`,
and the same coroutines opt-ins as `app`.

**D2a moved (22):** `constants/HistorySource`, `constants/LibraryFilter`,
`extensions/CoroutineExt`, `extensions/UtilExt`, `models/SponsorBlockModels`,
`models/lastfm/Authentication`, `utils/potoken/PoTokenException`,
`utils/potoken/PoTokenResult`, `utils/sabr/SabrException`,
`utils/cipher/RendererRecoveryPolicy`, `ui/utils/YouTubeUtils`, all 11 `spotify/models/*`.

**D2b first batch moved (10) ✅:** `lyrics/LyricsEntry`, `lyrics/LyricsSyncLevel`,
`lyrics/musixmatch/MusixmatchModels`, `lyrics/synced/BackgroundVocals`,
`lyrics/synced/LrcWriter`, `lyrics/synced/LyricLine`, `lyrics/synced/LyricSections`,
`lyrics/synced/LyricsQuery`, `spotifyimport/parsers/UniversalLinkParser`,
`ui/screens/search/suggestions/SuggestionModels`.

**Pre-move check (do this before every batch):** scan for (A) a moved file using a
same-package top-level name that stays in `app` (no import line, so plain import
scans miss it) and (B) `internal` declarations in a moved file that `app` still uses
(`internal` is module-scoped, so `app` loses access). Script logic is described in
the D2b notes; the compiler is the final check.

**D2b second batch moved (5) ✅:** `lyrics/synced/LyricAlignments`,
`lyrics/synced/LyricGaps`, `lyrics/synced/SyllableRuns`, `lyrics/synced/EnhancedLrc`,
`ui/component/SyncedLyricClock`. D2b total: 15 files. Moved so far: 37.

**Still held back:** `LyricsSource`, `ProviderLyrics`. They use provider classes
(`LrcLib`, `Genius`, `Megalobiz`, `BiniLyrics`, `TtmlLyrics`, `lyricsJson`) that need
OkHttp/jsoup/`java.*` → D2c.

### Boundary fixes (allowed under Rule 1, behavior unchanged)

| Step | File | Change | Why |
|---|---|---|---|
| D2b | `app/.../lyrics/synced/LrcToTtmlConverter.kt` (~line 115) | `line.sungUntilMs` copied into local `val sungUntil` before the `when` | first Android build of D2b failed: "Smart cast to 'Long' is impossible, because 'sungUntilMs' is a public API property declared in different module" (`LyricLine` is now in `:shared`) |
| D2b | `shared/.../lyrics/synced/LyricAlignments.kt` | `internal fun lineAlignments` → public | used by `TtmlLyrics` in `app` |
| D2b | `shared/.../lyrics/synced/LyricGaps.kt` | `internal const val MIN_GAP_MS`, `internal fun withInstrumentalGaps` → public | used by `LrcLib`, `TtmlLyrics`, `PlainTextToTtmlConverter`, `SyncedLyricsView` |
| D2b | `shared/.../lyrics/synced/SyllableRuns.kt` | `internal class TimedRun`, `internal fun wordsFromRuns` → public | used by `LrcLib` |
| D2b | `shared/.../ui/component/SyncedLyricClock.kt` | `internal data class LyricClockReading`, `internal class LyricClock` → public | used by `SyncedLyricsView`, `PlayerComponents` |

### Logger changes (approved separately, D2c2)

| File | Change | Same Android tag? |
|---|---|---|
| `utils/Wikipedia.kt` | `Timber.d(...)`, `Timber.w(...)` → `ChorusLog.tag("Wikipedia").d/w(...)` | yes: calls sit in `object Wikipedia`, which is the tag Timber's DebugTree derived |
| `utils/AppleMusicAboutAlbum.kt` | `Timber.w(...)` → `ChorusLog.tag("AppleMusicAboutAlbum").w(...)` | yes: inside `object AppleMusicAboutAlbum` |
| `discord/GatewayClient.kt` | `Timber.tag(TAG).v(msg)` → `ChorusLog.tag(TAG).v(msg)` | yes: explicit tag |
In each file, `import timber.log.Timber` → `import pushkar.chorus.music.shared.log.ChorusLog`.

**D2c (approved: `jvmSharedMain`):** `:shared` now has a `jvmSharedMain` source set
used by both `androidMain` and `desktopMain`. Files that use `java.*` go there;
everything else goes to `commonMain`. `applyDefaultHierarchyTemplate()` is called
explicitly because `jvmSharedMain` adds its own `dependsOn` edges.

**D2c1 moved (11) ✅ (Android 3m41s + shared desktop verified):**
- `jvmSharedMain`: `extensions/FileExt`, `localmedia/SupportedLocalAudio`,
  `ui/utils/KeyUtils`, `ui/utils/StringUtils`, `utils/StringUtils`,
  `utils/PlaybackLogManager`, `models/PersistPlayerState`,
  `spotify/SpotifyHashProvider`, `lyrics/synced/LrcToTtmlConverter`,
  `lyrics/synced/TtmlLyrics`
- `commonMain`: `spotify/SpotifyMapper`
Moved so far: 48.

**Held back from D2c1:**
| File | Depends on (stays in `app`) |
|---|---|
| `models/PersistQueue` | `MediaMetadata` (Android imports) |
| `spotify/SpotifyAuth` | `Spotify` (needs Ktor in `:shared`) |
| `lyrics/synced/PlainTextToTtmlConverter` | `NeuralVocalAligner`, `Genius` |
| `lyrics/LyricsProviderRegistry` | every lyrics provider + `PreferredLyricsProvider` |

**D2c2 moved (7) to `jvmSharedMain` ✅ (Android 3m18s + shared desktop verified):** `utils/Wikipedia`,
`utils/AppleMusicAboutAlbum`, `utils/AppleMusicTokenProvider`, `utils/lastfm/LastFM`,
`discord/GatewayClient`, `discord/GatewayModels`, `discord/GatewayUtils`. Moved so far: 55.

**D2c2 correction:** the first build failed with 12 errors, all in
`PlayerConfigParser` (`Unresolved reference 'FunctionNameExtractor'`). It uses
`FunctionNameExtractor`, which was held back after the pre-move check had already run
(both were in the checked batch, so the link wasn't flagged). `PlayerConfigParser` was
`git mv`'d back to `app` unchanged. The other 7 files compiled, which also proved the
org.json `compileOnly` setup and OkHttp (via Ktor) work.

**D2c2 decisions (approved by the user):**
1. **Logger:** new `ChorusLog` in `:shared` (`shared/.../shared/log/`). `commonMain`
   has the API (`ChorusLog.tag(tag).v/d/i/w/e`). `androidMain` forwards every call
   to `Timber.tag(tag)`, so logcat is unchanged (Timber is still planted only in
   debug builds). `desktopMain` prints to stderr. Moved files call `ChorusLog`
   instead of `Timber`.
2. **org.json:** `compileOnly(libs.json)` in `jvmSharedMain`, `implementation(libs.json)`
   in `desktopMain`. Android keeps using its built-in org.json; nothing new is packaged
   in the APK.

**`:shared` dependencies added in D2c2** (same catalog entries as `app`):
`jvmSharedMain`: ktor client core, okhttp engine, content negotiation,
kotlinx-json serialization, org.json (compile only). `androidMain`: timber.
`desktopMain`: org.json.

**Held back from D2c2:**
| File | Depends on (stays in `app`) |
|---|---|
| `utils/cipher/FunctionNameExtractor` | `PlayerConfigStore` |
| `utils/cipher/PlayerConfigParser` | `FunctionNameExtractor` (moved back after the first D2c2 build) |
| `utils/cipher/PlayerJsFetcher` | `PlayerConfigStore`, `CipherDeobfuscator` |
| `discord/DiscordSocialPresenceClient` | `DiscordAssetRegistrar` (uses `BuildConfig`), `DiscordPresenceModels` |

**Library limits found (affects D2c2 and later):**
- **Timber is Android-only** (published as an Android library). Files that log
  through Timber can't go to `jvmSharedMain`: `Wikipedia`, `AppleMusicAboutAlbum`,
  `ScrobbleManager`, `utils/cipher/*`, `discord/*`. They need a multiplatform logger
  first. That is a code change, not a move, so it needs its own decision.
- **`org.json` is part of Android.** Adding the `org.json` library to the Android
  side would put a second copy beside the system one. Files using `org.json`
  (`discord/*`, `PlayerConfigParser`) wait for a decision.
- OkHttp, jsoup, Ktor, Coil are plain JVM/KMP libraries. They can be added to
  `:shared` at the exact versions `app` already resolves.

**Not movable yet:** files using `BuildConfig` (`Fix403`, `DiscordAssetRegistrar`),
`db/entities/LocalItem` (sealed type, subclasses stay in `app` until D3), files that
depend on classes still in `app`.

**Build time note:** any change in `:shared` makes `app` (136k lines, Hilt/KSP)
recompile, so Android builds after a `:shared` change take about 12 minutes.

---

## Terminal (after desktop)

New `terminalApp/` (`kotlin("jvm")`), no Compose, no `app` dependency. Uses
`innertube` and the lyrics modules through their desktop targets. Once `shared`
exists, it can also reuse shared non-UI logic (database, queue, player interface).
Player backend shared with desktop (mpv subprocess or FFmpeg, decided once).
MVP: search, play, queue, synced lyrics. Then a full-screen TUI.
Libraries to evaluate: picocli, Mordant, Lanterna.

---

## iOS (on hold, last)

- Kotlin Apple targets compile only on macOS. Not possible on this Windows machine.
- The iOS Simulator exists only in Xcode on macOS.
- `xtool` (https://github.com/xtool-org/xtool) builds and sideloads the Swift app to a
  physical iPhone from Windows/WSL. It cannot build the Kotlin `Shared` framework.
- Testing options when iOS starts: rented cloud Mac (best), GitHub Actions macOS
  runner (needs user approval because of Rule 2), or own a Mac/iPhone later.
- The macOS `.dmg` for desktop also has to be packaged on macOS.

---

## Phone test for D2 (Rule 1 end-of-phase gate) — ✅ PASSED

APK: `.planning/apks/app-debug-kmp-d2.apk` (copy of the D2c2 build; `.planning/apks/`
is in `.git/info/exclude`). Device: CMF Phone 1 (Nothing A015), Android 16.
Result: user reported "the app is working perfectly" on Android, using the
**release** build (`.\gradlew.bat :app:assembleRelease --no-daemon`, R8 minify +
resource shrinking on). Tested file: `app/build/outputs/apk/release/app-release.apk`
(93.3 MB). A copy with a phase name, `.planning/apks/app-release-kmp-d2.apk`, is kept so
the next build can't overwrite it (chorus-qa-and-safety rule); git ignores that folder.
Note: a local release build is signed with the local keystore (fallback password) or
the debug key, not the GitHub Secrets key. The official published APK should come
from GitHub Actions so its signature matches earlier releases.

## Device checklist (Rule 2 gate, before any commit/push)

Install the debug APK on the phone, then check:
- [ ] App opens, home screen loads
- [ ] Search returns results
- [ ] A song plays, pause/next/seek work, notification controls work
- [ ] Synced lyrics show and scroll
- [ ] Library, playlists and history still have your existing data
- [ ] Settings changes persist after closing and reopening the app

---

## Lessons learned

- Don't declare the KMP plugin version in submodules. Use
  `id("org.jetbrains.kotlin.multiplatform")` without a version.
- Never declare both `jvm()` and `jvm("desktop")` on one module. It causes a Gradle
  attribute ambiguity error. Use `jvm("desktop")` only.
- Don't hand-write `iosMain` / `dependsOn` wiring. The default hierarchy template
  creates it.
- Scan source files, not just build files (`paxsenixlyrics` hid an `android.content.Context`).
- `AndroidManifest.xml` is dropped when a module leaves `com.android.library`.
- A placeholder desktop window is expected until screens move into `shared`.
- **Re-run the pre-move check after removing any file from a batch.** D2c2 broke because
  `PlayerConfigParser` depended on a file removed from the batch after the check ran.
  After each move, also run the whole-`:shared` check (every shared file against
  everything still in `app`).
- "Deprecated Gradle features were used" comes from the Kotlin Multiplatform Gradle
  plugin 2.3.10 (archives configuration), not from our scripts. Harmless on Gradle
  9.3.1. Upgrade Kotlin together with any move to Gradle 10.

---

## Module classification

- **Converted (KMP):** `canvas`, `unison`, `kugou`, `lrclib`, `betterlyrics`,
  `simpmusic`, `youlyplus`, `innertube`
- **Android-only for now:** `paxsenixlyrics` (needs `Context` → `String` refactor),
  `artistvideo`, `chorusmusiccanvas`, `applecanvas`
- **App:** `app` (see Rule 1 decision)
- **New:** `desktopApp` (placeholder shell)
