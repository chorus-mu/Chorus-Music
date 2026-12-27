# Chorus-Music KMP Migration — Live Progress

> Single source of truth for where the migration stands. Update it after every step.
> Any new chat or IDE session must read this file and `KMP_MIGRATION.md` first.

## ▶ RESUME HERE (read this first in a new session)

**Documents (read both, in this order):**
1. `.planning/PROGRESS.md` (this file): current state, every step done, decisions, results.
   Wins if the two files disagree.
2. `.planning/KMP_MIGRATION.md`: the rules (Rule 1–5), the D0–D10 plan with a status column
   that points back to the sections here, rollback, known risks.
Update both when a step changes the plan; update this file after every step.

**Where we are (keep this block short and current):**

**Desktop App:** Planned as a **KMP Compose Desktop** thin shell (`:desktopApp`) sharing **both UI and backend** from `:shared` (`desktopApp/` is not currently on disk).

**Current on-disk notes (measured 2026-12-27, after `e5c299f`):**
- `shared/build.gradle.kts` uses `jvm()` / `shared/src/jvmMain/` (5 platform helper files currently on disk; no `DesktopPlayerController`, `DesktopDatabase`, or `desktopModule` file on disk yet).
- **Found gap:** `tuiApp/src/main/kotlin/pushkar/chorus/music/tui/Main.kt` imports `pushkar.chorus.music.di.desktopModule`, which is currently missing from `shared/src/jvmMain/`. Step 2 will restore/add `DesktopDatabase`, desktop DataStore, `desktopModule()`, and the JVM `PlayerController` impl so both `:desktopApp` and `:tuiApp` compile and share the same backend.
- Version catalog (`gradle/libs.versions.toml`): `kotlin = 2.5.0`, `androidGradlePlugin = 9.3.3`, `composeMultiplatform = 1.13.0`, `composeMultiplatformMaterial3 = 1.13.0` (aligned in Step 1 from `1.10.0-alpha05`), `compose = 1.13.1`, `material3 = 1.5.0`, `lifecycle = 2.11.1`, `navigation = 2.10.2`, `jbNavigation = 2.10.0`, `room = 2.8.5`, `koin = 4.2.2`, `ktor = 3.6.3`.

**Staged (Step 1 — not committed, waiting for build check):**
- `gradle/libs.versions.toml`: bumped `composeMultiplatformMaterial3` from `1.10.0-alpha05` → `1.13.0` (stable, matches `composeMultiplatform = 1.13.0` and Android `material3 = 1.5.0`).
- `.planning/PROGRESS.md`, `.planning/KMP_MIGRATION.md`: updated Step 1 status and Step 2 finding (`tuiApp` → missing `desktopModule()`).

**Last pushed commit:** `e5c299f` "Release v2.1.1"

**Rule 6 added (2026-12-27) — Platform parity & 3-family UX matrix (see `KMP_MIGRATION.md` Rule 6 for full table):**
- Share backend, ViewModels, state, contracts, and reusable content composables in `:shared` — adapt chrome, input model, and OS integrations per platform family.
- Gate OS-only features via capability flags (`supportsSystemLockscreen`, `supportsHomeWidgets`, `supportsSystemSpatializer`, `supportsPullToRefresh`, `supportsHaptics`, `supportsTopBarHaze`).
- **Mobile (Android + future iOS):** share the mobile shell (bottom bar, MiniPlayer, pull-to-refresh, swipe/long-press, bottom sheets, haptics, progressive `TopBarHazeOverlay`), Share-sheet, shortcuts, rotation/IME/safe-area insets, metered-data toggles, Android Auto / CarPlay, Media3 / AVFoundation, AudioFocus / `AVAudioSession`, becoming-noisy, call interruptions. **Android-only (explicitly excluded from iOS):** Lock Screen AOD / keyguard overlay (`LockscreenBiometricHelper` only detects sensor type for the Android lock screen — Chorus has **no biometric authentication**), **home screen widgets (not planned for iOS)**, Quick Settings tile, APK updater, WorkManager, `ucrop`, `Palette`, `SystemSpatializerInfo`/`Spatial360AudioProcessor`, `GpuStartupWarmup`, `FailsafeCacheHandler`, `smoothCorner`, `lottie-compose`.
- **Desktop (Windows, macOS, Linux):** sidebar rail + full-width bottom playback bar + right-click/hover + global/local hotkeys + drag-and-drop + output device selector + per-app volume + local folder watching + multi-window/tray/startup + native Discord RPC + SMTC/Now Playing/MPRIS + Fullscreen Ambient/AOD/StandBy idle mode (shared clock/AOD UI + OLED burn-in shift + always-on-top mini window) + `jpackage` installers; `TopBarHazeOverlay` opt-in/adapted.
- **Terminal (`tuiApp`, Windows/macOS/Linux):** CLI commands + JSON/plain stdout, pane-based TUI with Vim keys, ANSI/ASCII art, UTF-8 setup (esp. Windows), headless/SSH/`tmux`, zero GPU/Compose/Skiko overhead, local socket/IPC status export, `~/.config/chorus/`, clear `mpv`-missing error.

**What is staged:**
- D9 prereq #1: Compose UI in `:shared` (CMP plugins + `cmp-*` deps, `compose` catalog 1.10.5)
- D9 prereq #2: navigation-compose 2.9.7 pinned (Android), JetBrains 2.9.2 in `:shared` commonMain
- D9 prereq #3 R1: `buildSrc/` converter tasks — `AndroidStrings` + `AndroidDrawables` +
  `AndroidResourcesToComposeResourcesTask` — convert Android `res/values*` and `res/drawable*`
  into CMP resources under `shared/build/generated/chorusResources/composeResources/` (never
  committed). String verifier (`.planning/tools/d9-verify-strings.ps1`) showed 0 mismatches
  across 41,298 string/plural entries in all languages.
- D9 prereq #3 R2: shared string API — `AppStrings`, `ComposeAppStrings` (desktop),
  `AndroidAppStrings` (androidApp); `LocalAppStrings`, `appString(Res.string.x)`,
  `appPluralString(Res.plurals.x, n)`.
- D9 prereq #3 R3: shared drawable API — `AppDrawables`, `ComposeAppDrawables` (desktop),
  `AndroidAppDrawables` (androidApp); `LocalAppDrawables`, `appPainter(Res.drawable.x)`.
  `SharedResourceIdsTask` generates `SharedResourceIds` (string/plural/drawable key → `R` id)
  and `SharedDrawableKeysTask` generates `SharedDrawableKeys` (DrawableResource → key string).

**To complete the staged work:**
1. Phone test on device when ready, then `git commit` + `git push origin main`.

**Next — D9 remaining bottom-up moves:**
1. Move `ItemThumbnail` / `YouTubeGridItem` / `YouTubeListItem` / `SongListItem` (and menus) into `:shared`.
2. Move remaining screens whose ViewModels are already in `:shared` (`YouTubeBrowseScreen`, `BrowseScreen`, `OnlinePlaylistScreen`, `AccountScreen`, `StatsScreen`, `HistoryScreen`, etc.).
3. D10: Scaffold thin Compose Desktop `:desktopApp` shell (window, Koin start, `ComposeAppStrings`/`ComposeAppDrawables`, `PlayerController` backend in `jvmMain`) sharing both UI and backend from `:shared`. Align `composeMultiplatformMaterial3` (`1.10.0-alpha05`) with `composeMultiplatform` (`1.13.0`) / Android `material3` (`1.5.0`) before moving Material3-heavy screens.

**Commits since v2.0 (newest first):**
- `a16ee44` feat(kmp): share mood, new release, browse screens and item components
- `d6e4830` feat(kmp): add compose ui, navigation, desktop resources and shared ui components
- `ef4494b` feat(kmp): add shared app navigator
- `85188c5` feat(kmp): add shared play requests and queue entries to player controller
- `466548a` refactor(kmp): rename terminal app to tuiApp
- `f738b23` feat(kmp): rename app to androidApp, add terminal app and shared player controller
- `39370b8` feat(kmp): share library, album, stats and artist view models
- `8ce86a7` feat(kmp): share page cache, sort functions and more view models
- `74f8ea7` feat(kmp): share online search and datastore viewmodels
- `f27c317` feat(kmp): add shared module, settings keys and desktop koin graph
- `c17a1c9` feat(kmp): add shared database entities and daos
- `94aeb5b` feat(kmp): initial multiplatform setup (D0-D2)
- `7c9981f` v2.0
- Done: D0–D5a, D6a, D6b, D6c1, shared `PageCache`, D6c2a (sort dispatchers in
  `CommonDao`). **13 view models in `:shared` at `8ce86a7`** (an earlier "14" was a miscount); Android still builds them with Hilt
  (`app/.../viewmodels/HiltSharedViewModels.kt`).
- In progress: **D6c2b** (Album + Stats). First design (move 38 blocking DAO functions into a
  shared `LibraryWriteDao`) was tried and reverted (needs `MediaMetadata`; Java serialization,
  see D6c section). New design written and staged as **step-23** (not built): shared
  `LibraryDatabase` interface + app adapter `MusicLibraryDatabase`; 15 view models in `:shared`.
- Also staged: **step-24** pinned `PersistPlayerState` `serialVersionUID`; **step-25**
  shared `LibrarySync` + Playlists, AutoPlaylist; **step-26** the 7 library view models;
  **step-27** Artist (`ArtistVideoLookup`); **step-28** MoodAndGenres (`AppDirectories`, `ConnectivityCheck`).
  **26 view models in `:shared`**, 12 left in app. desktopTest green through step-25;
  Steps 23–26: `:shared:desktopTest` 6/6 green, `:androidApp:compileReleaseKotlin` green (Kotlin of
  adapters, Hilt subclasses, 13 screens compiles). Not yet checked: Hilt graph
  (`.\gradlew.bat :androidApp:hiltJavaCompileRelease`), release APK, phone test.
- D7 (player) measured, see "D7 measured" in the D6c section.
- Steps 23–28 ✅ built: `:shared:desktopTest` 6/6, `:androidApp:compileReleaseKotlin` and
  `:androidApp:assembleRelease` green (release build also runs Hilt's graph check).
- Phone test for steps 23–28 ✅ PASSED (user: "yes" after the test list). Committed as one
  commit on `main`: `39370b8` "feat(kmp): share library, album, stats and artist view models", pushed.
- Since `39370b8`: **step-29** LibrarySearch (`MediaCache`, 3 more `LibraryDatabase` writes)
  staged, not built; **27 view models in `:shared`**, 11 left. D7 call sites catalogued
  ("D7 catalogue" in the D6c section).
- Step-29 built: `:shared:desktopTest` green, `:androidApp:compileReleaseKotlin` green (after clearing
  the Kotlin incremental cache, see Lessons learned).
- **D7a written, staged (step-30; built: desktopTest + compileReleaseKotlin green, `javap` confirms `PlayerConnectionController implements PlayerController`):** shared `PlayerController` + `PlayerRepeatMode` +
  `PlaybackStatus`; app `PlayerConnectionController`. Nothing creates it yet, so Android
  behavior is unchanged. See "D7a" in the D6c section.
- Step-31 staged (SuggestionsViewModel via `PlayerController`, see D6c section); 28 VMs shared.
- Step-31 built: `:shared:desktopTest` and `:androidApp:compileReleaseKotlin` green.
- Steps 29–31 release APK built (`:androidApp:assembleRelease` green, also Hilt's graph check).
- **Step-32:** empty `tuiApp/` (Kotlin/JVM + `application`, depends on `:shared`, starts the
  same Koin graph as desktop, prints a placeholder); `settings.gradle.kts` includes it.
- **Step-33: `app` renamed to `androidApp`** (user request; folder and Gradle project). Folder
  rename was refused by Windows (folder held open), so the 9 tracked top-level items were
  moved one by one with `git mv` (996 files) and the untracked `keystore/` (release.keystore,
  2714 bytes) with Move-Item; old `app/build` deleted (build output). Updated:
  `settings.gradle.kts`, `.github/workflows/android-build.yml` (paths; APK is now
  `androidApp-release.apk`, renamed to Chorus-Music.apk as before), `.gitignore`, `automation/*`,
  the lock-screen skill, all `.planning/tools` scripts. Package name, signing, data unchanged.
  Not updated: `docs/*.md` file paths (descriptive). Commands are now `:androidApp:...`.
- Steps 32–33 built: `:androidApp:compileReleaseKotlin`, `:tuiApp:run` (printed the
  placeholder; "—" showed as "?" because the Windows console code page is not UTF-8, so the
  placeholder now uses "-"; the real TUI must configure UTF-8 output), `:shared:desktopTest` green.
- iOS: no `iosApp/` yet (on hold; needs Xcode/xtool on a Mac). Library modules declare iOS
  targets only.
- Phone test of steps 29–33 ✅ PASSED (user: "It's working perfectly now", release APK from
  `androidApp`, installed as an update). Committed `f738b23` "feat(kmp): rename app to androidApp, add terminal app and shared player controller", pushed.
  Known open bugs (fix after the migration, user's choice): suggestions tab empty, typing
  suggestions empty (see TEST_CHECKLIST.md).
- **Renamed `terminalApp` → `tuiApp`** (user: "make it a TUI, not a terminal app"): folder,
  Gradle project `:tuiApp`, package `pushkar.chorus.music.tui`, placeholder text "TUI". Built:
  `.\gradlew.bat :tuiApp:run` printed "Chorus Music - TUI (placeholder)". Committed + pushed (no Android change, no phone test needed).
- **D7b written, staged (step-35, not built):** 12 play requests on `PlayerController`
  (`playSongs`, `playAlbumRadio`, `playYouTubeAlbum`, `playYouTubePlaylist`, `playNext` /
  `playNextSongs` / `addToQueue` / `addSongsToQueue` for `Song`, and the same 4 for `SongItem`),
  forwarded by `PlayerConnectionController` to the same `ListQueue` / `LocalAlbumRadio` /
  `YouTubeAlbumRadio` / `YouTubePlaylistQueue` / `toMediaItem()` calls the call sites make today
  (no call site passes `preloadItem` to `YouTubePlaylistQueue`, so the shared version has none).
  25 interface functions = 25 overrides; resolve check 0. Nothing calls them yet.
- **D7c written, staged (step-36, not built):** shared `QueueEntry` + `QueueEntryArtist`
  (commonMain; index, id, title, artists, album id/title, thumbnail, `durationSeconds` = null
  for the app's -1, explicit, isVideoSong) and `PlayerController.queue: StateFlow<List<QueueEntry>>`.
  Android: lazy `queueWindows.map { mapIndexedNotNull { i, w -> w.mediaItem.metadata?.toQueueEntry(i) } }`
  (`metadata` = `localConfiguration?.tag as? MediaMetadata`, what the queue screen reads).
  37 interface members = 37 overrides; resolve check 0. Nothing reads it yet.
  User asked to go on before building D7b ("start with next, after that I will do it").
  Switching screens to the new commands was not done: only screens call them now, and that
  shares nothing until screens move (D9).
- Steps 35–36 built: `:shared:desktopTest` and `:androidApp:compileReleaseKotlin` green; `javap`
  shows `getQueue`, `playSongs`, `playYouTubePlaylist`, `addYouTubeSongsToQueue` on the adapter.
  Nothing calls them, so no runtime change: committed + pushed without a phone test (like step-34).
- **D8a written, staged (step-37, not built):** shared `navigation/AppNavigator.kt` (commonMain;
  openAlbum, openArtist, openArtistSongs/Albums/Items, openOnlinePlaylist, openLocalPlaylist,
  openBrowse, openYouTubeBrowse, openSearch, openSettings(page), navigate(route), back,
  backToMain) and app `ui/utils/NavControllerNavigator.kt`: calls `navigateToAlbum`,
  `navigateToArtist`, `backToMain`, `navigateUp()` and the exact route strings call sites build
  today (measured: `online_playlist/$id`, `local_playlist/$id`, `browse/$id`,
  `youtube_browse/$id?params=$p`, `artist/$id/items?browseId=$b?params=$p`, `artist/$id/songs|albums`,
  `settings[/page]`, `search/${URLEncoder.encode(q, "UTF-8")}` (4 of 6 search sites; the
  `Uri.encode` ones keep their own call)). `highlightKey` left out (only SettingsScreen builds
  it; reachable via `navigate(route)`). Nothing uses it yet.
- Step-37 built (`:shared:desktopTest`, `:androidApp:compileReleaseKotlin` green; `javap`: `NavControllerNavigator
  implements AppNavigator`). No runtime change: committed + pushed without a phone test. The comment
  stripper had removed the comments from committed `QueueEntry.kt` on disk and staged it; that change
  was unstaged and left out of the commit (not ours; asked the user what tool does this).
- Committed `ef4494b` "feat(kmp): add shared app navigator", pushed. It also contains the user's
  own removal of the comments in `QueueEntry.kt` (the user removes comments by hand; intended).
- **D9 prerequisite #1 written, not built (Compose UI in `:shared`):** `shared/build.gradle.kts`
  applies `org.jetbrains.compose` + the compose compiler plugin; `commonMain` gets `api` on
  `cmp-runtime`, `cmp-foundation`, `cmp-ui`, `cmp-material3` (CMP 1.10.3 / M3 1.10.0-alpha05).
  Correction (measured with dependencyInsight + the material3-android 1.5.0-alpha18 POM): Android's
  Compose was already 1.11.0-beta02 before #1, because material3 1.5.0-alpha18 depends on
  foundation/ui/runtime 1.11.0-beta02. The catalog `compose` value (1.10.2 or 1.10.5) does not
  decide Android's Compose version; material3 does. So #1 changes no Compose version on Android. The
  old `api(libs.compose.runtime)` in `jvmSharedMain` was removed (cmp-runtime covers it). Catalog
  `compose` 1.10.2 → 1.10.5, because CMP 1.10.3 maps to androidx compose 1.10.5 on Android and
  Gradle would pick 1.10.5 anyway; the bump makes it explicit. Material3 on Android stays
  1.5.0-alpha18 (CMP M3 maps to alpha08, lower, so no downgrade). Side effect: `:shared` classes
  now carry Compose stability info, so Android screens may skip more recompositions with shared
  types (expected harmless; covered by the phone test). Built by the user: `:shared:desktopTest`,
  `:androidApp:compileReleaseKotlin` and `:androidApp:assembleRelease` all green. Waiting for the
  phone test before commit.
- #1 not committed yet: the user said "next" without a phone-test result, so #1 and #2 are
  staged together and get one phone test.
- **D9 prerequisite #2 written, not built (navigation libraries, checkpoint step-39):**
  - Catalog: `navigation = "2.9.7"` + `navigation-compose` (androidx), `jbNavigation = "2.9.2"`
    + `jb-navigation-compose` (`org.jetbrains.androidx.navigation:navigation-compose`).
  - `androidApp`: `implementation(libs.navigation.compose)`. Android moves from 2.9.0 (from
    hilt-navigation-compose 1.3.0) to 2.9.7 (the version JetBrains 2.9.2 maps to on Android).
  - First try pinned 2.10.0 and failed `checkReleaseAarMetadata`: androidx navigation-compose
    2.10.0 and the lifecycle 2.11.0 it pulls in require compileSdk 37 and AGP 9.1.0. The earlier
    note "Android already resolves 2.10.0" was wrong (2.10.0 in the Gradle cache came from a
    measurement; the #1 release build passed the same check, so Android was on 2.9.0). Moving to
    navigation 2.10 waits for AGP 9.1 + compileSdk 37, as its own step.
  - `:shared` commonMain: `implementation(libs.jb.navigation.compose)`. Nothing uses it yet.
  - Why 2.9.2 and not JetBrains 2.10.0 (corrects the earlier D8c note): the 2.10.0 POM depends on
    CMP 1.11.0 (runtime, ui, animation, foundation-layout) and JetBrains lifecycle 2.11.0, which
    would raise Android to compose 1.11 / lifecycle 2.11. 2.9.2 depends on CMP 1.8.2–1.9.3,
    lifecycle 2.9.6, savedstate 1.3.6, and on Android maps to androidx navigation-compose 2.9.7:
    all lower than what the app already uses, so Android resolution does not change.
  - Upgrade JetBrains navigation to 2.10.x together with CMP 1.11 later, as its own step.
- #2 fixed build by the user: `checkReleaseAarMetadata` green, lifecycle-runtime-compose = 2.10.0,
  navigation-compose = 2.9.7, `assembleRelease` green. Waiting for the phone test.
- **D9 prerequisite #3 (resources), design chosen with the user ("robust, nothing breaks, no copy"):**
  - Measured (`.planning/tools/d9-resources-measure.ps1`): values/ has 1479 strings + 15 plurals
    in strings.xml, chorus_strings.xml, discord_strings.xml, updater_strings.xml, app_name.xml,
    values.xml; 60 values-* dirs. androidApp uses `stringResource(R.string` 1727×,
    `pluralStringResource` 52×, `painterResource(R.drawable` 666×, `getString(R.string` 160×,
    `getQuantityString` 9×, R.string passed as Int 233×, R.drawable as Int 476×. Manifest, widget
    layouts and xml/ reference 17 strings. 231 vector drawables (72 use `?attr`/`@color`), 29 fonts.
  - Why Android must not switch to CMP resources (CMP 1.10.3 source checked):
    `replaceWithArgs` only handles `%N$s`/`%N$d` (57 English strings use `%s`/`%d`, 5 use `%%`,
    and Android `%d` uses locale digits); the CMP plugin only unescapes `\n`, `\t`, `\uXXXX`, `\\`
    (45 strings use `\'`/`\"`), keeps unquoted edge spaces (6 strings); CMP picks the language
    from `Locale.getDefault()`, but on API < 33 the app sets its language with
    `updateConfiguration` only (MainActivity → `setAppLocale`), so CMP would show the system
    language there; CMP 1.10.3 has no `b+`, `night`, `-vNN` qualifiers.
  - Design: Android `res/values*` stays the single source and Android keeps `R.string`
    unchanged (no call-site changes). A build task generates CMP resources from those files into
    `shared/build/generated/chorusResources/composeResources` (never committed), applying aapt2's
    rules (escapes, quotes, whitespace collapse/trim; ASCII spaces only, NBSP kept). Directory
    mapping: `values-night` → `values-dark`, `iw` → `he`, `in` → `id`, `b+sr+Latn` → `sr`,
    `-vNN` dirs skipped (desktop has no API level). Screens moved later use a shared string API
    whose Android implementation calls the real `R.string` (key → id), desktop uses CMP.
  - Found, not fixed (user: bugs later): `values-fa` source files contain mojibake (UTF-8 read
    as cp1252 and saved again, e.g. U+00D8 U+00A7 for "ا"), so Persian is garbled on Android
    today. `values-night/strings.xml` holds 367 English strings, 29 differ from values/ (dark
    mode shows those older texts). Release resource shrinking keeps 947 of the strings.
- **D9 #3 step R1 written, not built:**
  - `buildSrc/` (new, `kotlin-dsl`): `pushkar.chorus.gradle.AndroidStrings` (parser + aapt2 text
    rules + CMP writer) and `AndroidStringsToComposeResourcesTask` (cacheable). Unknown markup,
    CDATA, references, `string-array`, `<item type="string">` and unknown qualifiers fail the
    build instead of being converted silently. Unit tests: `buildSrc/src/test/.../AndroidStringsTest.kt`
    (includes a copy of CMP's decoder to check the round trip).
  - `shared/build.gradle.kts`: task `androidStringsToComposeResources`, `compose.resources`
    (`packageOfResClass = pushkar.chorus.music.shared.resources`, internal `Res`,
    `customDirectory` on commonMain = task output), `implementation(libs.cmp.resources)` in
    commonMain, and the CMP `copy…ComposeResourcesToAndroidAssets` tasks disabled so the APK
    gets no extra assets (Android reads `R`). Catalog: `cmp-resources`.
  - Desktop test `ConvertedStringsTest` loads converted strings/plurals through CMP.
  - First verifier run (41,298 strings/plural items, all 59 generated dirs): 1 real mismatch
    (`delete_profile_confirmation` keeps a trailing space on Android). Cause: AGP does not compile
    values with the aapt2 binary but with its JVM port `com.android.tools.build:aaptcompiler`
    (AGP 9.0.0 → aaptcompiler 9.0.0), whose `XmlStringBuilder` trims differently from aapt2 when
    the text contains an unescaped `"`: the leading side is trimmed only if the first
    non-whitespace char is that quote, the trailing side only if the last one is. Without quotes
    both sides are trimmed. Found by running `XmlStringBuilder` in jshell on 26 samples
    (`.planning/tools/tmp/aapt-probe/`); the converter now follows that rule, and the samples
    were unit tests (`matchesAgpTrimmingWhenQuotesArePresent`; buildSrc tests later removed by the user, the verifier script is the guard). The aapt2 CLI trims in all cases,
    so it is not the reference for AGP builds.
  - After the fix (user ran `-p buildSrc test`, converter, `:shared:desktopTest`): buildSrc
    AndroidStringsTest 10/10, desktop tests 7/7 incl. ConvertedStringsTest; verifier: 41,298
    checked, **0 mismatches**, 0 app entries left unconverted. Waiting: release build + APK
    check (no composeResources assets, same size) + phone test.
  - The other 353 "missing" entries are `night` values equal to the default: aapt2 drops
    duplicate config values, so Android shows the default text; `values-dark` gives the same.
  - `desktopTest` needed `compose.desktop.currentOs` (Skiko native library; CMP's desktop
    resource environment reads the system theme through Skiko).
  - Lesson: a source folder named `build` is ignored by `.gitignore` (`build/`), so the buildSrc
    package is `pushkar.chorus.gradle`, not `pushkar.chorus.build`.
  - Verifier `.planning/tools/d9-verify-strings.ps1`: compares every generated string/plural
    with aapt2's dump of the unshrunk release resources
    (`linked-resources-proto-format-release.ap_`).
- **D9 #3 step R2 written, not built (checkpoint step-41): shared string API.**
  - `shared/commonMain/.../ui/strings/AppStrings.kt`: `interface AppStrings` (`@Composable
    string(StringResource, vararg)`, `pluralString(PluralStringResource, quantity, vararg)`),
    `LocalAppStrings` (no default, must be provided), helpers `appString(...)`,
    `appPluralString(...)`. Shared screens will call these with `Res.string.x` / `Res.plurals.x`.
  - Desktop `ComposeAppStrings` (desktopMain): CMP `stringResource`/`pluralStringResource` give
    the raw template, then `String.format(Locale.getDefault(), template, args)` only when args
    are passed, which is what Android `Resources.getString(id, args)` does (no args → raw text,
    so `%%` stays `%%` exactly like Android). Test `FormatAndroidStyleTest`.
  - Android `AndroidAppStrings` (androidApp `ui/strings/`): `SharedStringIds.string(key)` /
    `.plural(key)` → `R` id → androidx `stringResource` / `pluralStringResource`, the same calls
    screens use today, so language (incl. API < 33 `setAppLocale`), plurals and number format are
    Android's own.
  - `SharedStringIds` is generated (androidApp task `generateSharedStringIds`, buildSrc
    `SharedStringIdsTask`, added through `androidComponents.onVariants { sources.kotlin
    .addGeneratedSourceDirectory }`): it scans shared commonMain/jvmSharedMain/androidMain for
    `Res.string.x` / `Res.plurals.x` and emits a `when(key)` with `R.string.x` for exactly those
    keys. Only used keys get an `R` reference, so release resource shrinking keeps exactly the
    same strings as before (947 today; no shared screen uses strings yet → empty `when`). A key
    missing from values/ or used with the wrong type fails the build.
  - `:shared` now has `api(libs.cmp.resources)` (androidApp sees `StringResource` in the API).
  - Converter reads `src/main/res` **and** `src/main/res-seasonal` (androidApp's second res dir;
    no strings there today; duplicates across both fail like Android does).
  - Not yet wired: `LocalAppStrings` is provided at the root (MainActivity / desktop window)
    together with the first screen that moves.
- The user deleted `buildSrc/src/test` (AndroidStringsTest, SharedStringIdsGeneratorTest) on purpose;
  buildSrc test setup removed. Converter correctness is checked by `.planning/tools/d9-verify-strings.ps1`.
- User ran `:shared:desktopTest` after R2: 10/10 green (FormatAndroidStyleTest 3/3).
- User asked to remove the test files: `ConvertedStringsTest` and `FormatAndroidStyleTest` deleted,
  and the desktopTest `compose.desktop.currentOs` dependency (only needed by ConvertedStringsTest)
  removed. The 4 older desktop tests (CommonDaoSortTest, DesktopModuleTest,
  PersistPlayerStateSerialTest, DesktopSettingsTest, committed earlier) are kept. User preference:
  don't add new test files; verify with the `.planning/tools` scripts instead.
- **D9 #3 step R3 written, not built (checkpoint step-42): drawables, same pattern as strings.**
  - Renames (nothing used them yet): converter task → `AndroidResourcesToComposeResourcesTask` /
    `androidResourcesToComposeResources`, output `shared/build/generated/chorusResources/
    composeResources`; string API files → package `pushkar.chorus.music.ui.resources`
    (`AppStrings`, `ComposeAppStrings`, `AndroidAppStrings`); Android generator →
    `SharedResourceIdsTask` / `generateSharedResourceIds` producing `SharedResourceIds`
    (`string`, `plural`, `drawable`); buildSrc file `SharedResourceIdsTask.kt`.
  - Measured (`.planning/tools/d9-drawables-measure.ps1`): drawable/ 231 vectors, 12 PNG, 18
    other XML (shape, layer-list, bitmap, clip); in vectors `fillColor=@android:color/white` 209,
    `tint=?attr/colorControlNormal` 57, `tint=@android:color/white` 12,
    `strokeColor=@android:color/white` 11, `fillColor=@color/widget_*` 8; drawable-night 8,
    drawable-v31 16, drawable-night-v31 8 (widget and launcher art); res-seasonal
    drawable-nodpi 2 PNG; no nine-patch.
  - CMP 1.10.3 vector parser (source checked): colors must be `#…` (`parseColorValue` throws on
    references); `android:tint` is not read at all; gradients via `aapt:attr` are supported.
  - Desktop conversion (`AndroidDrawables`): vectors copied with `@android:color/white|black|
    transparent` and `@color/x` (resolved from values/ colors, recursively) replaced by `#…`;
    any other `@`/`?` reference left in an attribute other than `android:tint`/`tintMode` fails
    the build; PNG/JPG/WebP copied; `drawable-night` → `drawable-dark`, densities kept, `nodpi` →
    `drawable`, `-vNN` dirs skipped; non-vector XML skipped (CMP cannot draw them). Two files
    mapping to the same CMP name fail the build.
  - API (`ui/resources/AppDrawables.kt`): `interface AppDrawables { @Composable painter(
    DrawableResource): Painter }`, `LocalAppDrawables`, `appPainter(Res.drawable.x)`. Desktop
    `ComposeAppDrawables` = CMP `painterResource`. Android `AndroidAppDrawables` = androidx
    `painterResource(R.drawable.x)` (theme `?attr` tints, night/v31 variants: all Android's own).
  - `DrawableResource` has no public name, and `Res` stays internal, so `:shared` generates
    `SharedDrawableKeys.key(resource)` (`when (resource) { Res.drawable.x -> "x" }`, task
    `generateSharedDrawableKeys`, output added to commonMain) for the drawables shared code uses;
    Android's `SharedResourceIds.drawable("x")` gives `R.drawable.x`. Both scan the same shared
    source dirs, so the key sets match. Unknown Android drawable name fails the build.
  - Desktop differences (desktop only): `android:tint` ignored (Icon() tints anyway), widget
    shapes/layer-lists and API-31 variants not available.
- **Status:** all D9 prerequisites (#1–#3 R1–R3) staged and APK verified unchanged (97,855,707 B,
  947 strings, 0 composeResources assets). Screen moves are a follow-on phase (bottom-up: shimmer
  → NavigationTitle → AppTopBar → screens). NewReleaseScreen and MoodAndGenresScreen both have
  10/9 Android-only deps — not the starting point.
- **Next action:** build `:shared:desktopTest` + `:androidApp:assembleRelease`, phone test
  #1 + #2 + R1–R3, commit `feat(kmp): add compose ui, navigation and desktop resources to shared`.
  Then D9 screen-move phase begins.
- Comments disappearing from source files: answered, the user removes them by hand on purpose.
- Still open from D5a: confirm closing the desktop window with X ends `:desktopApp:run`
  with BUILD SUCCESSFUL.
- Full history of each step: sections "D2" … "D6c2" below.

**How every step is done (do not skip):**
1. Measure / pre-check (`.planning/tools/premove-check.ps1`), report findings, get approval.
2. Move with `git mv` (packages unchanged) or copy lines by script (never retype code).
3. Verify by script (line/key comparisons), then `.planning/tools/shared-backlinks-check.ps1`
   **and** `.planning/tools/shared-resolve-check.ps1` (catches full names written in code and
   other modules `:shared` can't see; added after the D6c1 build failure).
4. Stage only (`git add`). Save a checkpoint:
   `git diff --staged --binary --output=.planning/patches/step-NN-<name>.patch`.
5. The **user** runs builds (they asked to run them themselves):
   `.\gradlew.bat :shared:compileKotlinDesktop`, `.\gradlew.bat :androidApp:assembleRelease --no-daemon`,
   `git status androidApp/schemas shared/schemas` (must show no change), plus
   `.\gradlew.bat :shared:desktopTest` when tests change.
6. Don't trust "BUILD SUCCESSFUL" alone when it is suspiciously fast: check output files /
   timestamps / `javap` (done in D4a and D4b).
7. Update this file after every step.
8. Commit and push only after the user confirms a phone test (release APK:
   `.\gradlew.bat :androidApp:assembleRelease --no-daemon`). Commit message: **one short line**
   (user preference). Commit straight to `main`, push to `origin` only, never force-push
   again without asking.

**User preferences learned:** run builds themselves; **no debug builds**: give `.\gradlew.bat :androidApp:assembleRelease --no-daemon` instead of `:androidApp:assembleDebug`; short one-line commit messages; no
mention of Echo/Echo Music anywhere; **no comments in source code** (the user removes them by hand; put explanations in PROGRESS.md, not in code); be very careful with user data (database, settings).

**Helper scripts:** `.planning/tools/` (see its README). Local only: listed in `.gitignore`
at the user's request, so they are not in the repo.

**File encoding:** in PowerShell 5 never round-trip files with `Get-Content`/`Set-Content`
(it re-encodes UTF-8 as ANSI and adds a BOM; this garbled ✅ → — once). Use
`[IO.File]::ReadAllText/WriteAllText` with `New-Object Text.UTF8Encoding($false)`, or the
editor's replace tool.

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

1. **Never break Android.** (amended, approved) `androidApp` changes only by moving code into
   `:shared` and updating imports; Android behavior stays identical. Android build
   after every step, device test at the end of each phase.
   **Allowed boundary fixes** (approved): local `val` for a lost smart cast, and
   `internal` → `public` on moved declarations `androidApp` uses. Each one is logged below
   under "Boundary fixes".
2. **Nothing pushed to GitHub until it works** on a real device, confirmed by the user.
3. **No local commits until it works.** Changes stay staged (`git add`) only.
4. **Clean room.** Never copy GPL-3.0 code (Metrolist included). Learn structure and
   library choices, then write Chorus code from scratch.
5. One step at a time. Verify the build before the next step.

**Build commands on this machine (PowerShell):**
- Android: `.\gradlew.bat :androidApp:assembleRelease --no-daemon` (user wants release builds only, no debug builds)
- Desktop: `.\gradlew.bat :desktopApp:run`
- Clear stale daemons: `.\gradlew.bat --stop`
- The `.\` prefix is required in PowerShell.

---

## Current Git State

- **Working branch:** `main` (user's choice: commit straight to `main`, no feature branch)
- **History starts at v2.0** (user's choice: Chorus v2.0 is the starting point of the
  multiplatform app). Commits on `main` (oldest first; newest is in "RESUME HERE"):
  - `7c9981f` v2.0 (10 Dec 2026), first commit, tag `v2.0`
  - `94aeb5b` "feat(kmp): start multiplatform conversion with shared module and desktop app":
    everything through D2c2, made after the user confirmed the release APK works on the phone
  Both have the same files, authors and dates as before the rewrite (tree hashes compared).
  - `c17a1c9` "feat(kmp): share database entities and DAOs, add desktop database":
    all of D3, committed and pushed after the D3 phone test passed
  - `f27c317` "feat(kmp): share settings keys and add Koin for desktop": D4 + D5a
  - `74f8ea7` "feat(kmp): move first view models to shared": D6a + D6b
  - `8ce86a7` "feat(kmp): share page cache, sort functions and more view models":
    OnlineSearch, D6c1, PageCache, D6c2a (steps 17–22)
  - `39370b8` "feat(kmp): share library, album, stats and artist view models": steps 23–28
  - `f738b23` "feat(kmp): rename app to androidApp, add terminal app and shared player controller":
    steps 29–33 (LibrarySearch + MediaCache, D7a PlayerController, SuggestionsViewModel, tuiApp
    (then named terminalApp), app → androidApp; 28 view models shared)
- **Checkpoints** (`.planning/patches/step-NN-*.patch`) are diffs from the commit that was
  `main` when the step was made (steps 10–13 from `c17a1c9`, 14–16 from `f27c317`, 17–22
  from `74f8ea7`). New steps are diffs from `8ce86a7`.
  Only tag: `v2.0`. Older tags and releases were removed at the user's request.
- **Backup of the full old history:** `C:\Users\pushk\OneDrive\Desktop\Chorus-Music-backup-before-reborn.bundle`
  (all 94 refs, verified complete). Restore with `git clone <bundle>` if ever needed.
- **Remote:** `origin` = https://github.com/chorus-mu/Chorus-Music (the only remote).
  GitHub has `main` (same as local, see "RESUME HERE"), tag `v2.0` = `7c9981f`, and no other
  branches or tags.
  Old releases v1.0.0–v1.2.3 were deleted by the user; only the v2.0 release remains.
  GitHub keeps read-only `refs/pull/3`, `refs/pull/4`, `refs/pull/5` for past pull
  requests; they still point at old commits and only GitHub Support can remove them.
- **Workflow:** the user disabled `android-build.yml` for the push. Re-enable it in
  Actions → Chorus.
- **Commit identity:** `pushkarverse <pushkarkumarsingh.18@gmail.com>` (already set in git
  config, same as all earlier commits).
- **From D3 on:** staged-only (Rule 3) until the next phone test passes, then commit to
  `main` and push to `origin`.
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
| D3 | Database → Room multiplatform (same DB name + schema version) | Yes | D3a ✅, D3b1 ✅ (CommonDao), D3b2 ✅ (DesktopDatabase), D3c ✅ (SpeedDialDao). Phone test ✅. Committed |
| D4 | Preferences → multiplatform DataStore | Yes | D4a ✅ keys, D4b ✅ helpers, D4c ✅ desktop store + test. Phone test pending |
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
| `step-09-D3c-speeddialdao.patch` | diff from `94aeb5b`: all of D3 (release build verified) |
| `step-08-D3b2-desktop-database.patch` | diff from `94aeb5b`: + Converters moved, DesktopDatabase, desktop KSP, `shared/schemas/1.json` |
| `step-07-D3b1-commondao.patch` | diff from `94aeb5b`: everything in step-06 + `CommonDao` split + DAO-level suppression |
| `step-06-D3a-entities.patch` | **diff from `94aeb5b`** (history was rewritten, so step-00…05 apply only to the old history in the backup bundle): 29 entities, innertube dep, 11 boundary fixes |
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

| D3a | `app/.../ui/component/Items.kt` (~line 438) | `song.format?.contentLength` → local `val contentLength` inside `run { }` | smart cast to `FormatEntity` across modules |
| D3a | `app/.../ui/component/Items.kt` (~lines 866, 975, two places) | `playlist.playlist.remoteSongCount` → local `val remoteSongCount` | smart cast to `Int` |
| D3a | `app/.../ui/menu/SongMenu.kt` (~line 574) | `playlistSong.map.setVideoId` → local `val setVideoId` | smart cast to `String` |
| D3a | `app/.../ui/screens/StatsScreen.kt` (~line 361) | `album.songCountListened!!` → local `val songCountListened` (same `!!`) | second use relied on the smart cast |
| D3a | `app/.../ui/screens/playlist/LocalPlaylistScreen.kt` (~lines 1086, 1224, 1297) | `playlist.playlist.browseId` → local `val remoteBrowseId` before the check | smart cast to `String` |
| D3a | `app/.../ui/screens/playlist/LocalPlaylistScreen.kt` (~line 1349) | `playlist.playlist.remoteSongCount` → local `val remoteSongCount`; `songCount` is `Int` again | fixes the errors at lines 1356 and 1525 |
| D3a | `app/.../viewmodels/LocalPlaylistViewModel.kt` (~line 160) | `p.syncUrl`, `p.browseId` → local `val syncUrl`, `val remoteBrowseId` | smart cast to `String` |

| D3b1 | `app/.../db/DatabaseDao.kt` (declaration) | added `@SuppressWarnings(RoomWarnings.QUERY_MISMATCH)` on the interface | after the split, Room printed ~30 QUERY_MISMATCH warnings for `CommonDao` functions. Each already had that suppression, but `@SuppressWarnings` is source-only and is lost when `:shared` is compiled. Room applies DAO-level suppression to inherited functions. Warnings only; generated code is unchanged |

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

## D3 — Database

### Measured (before D3)

| Area | Count | OK for desktop Room? |
|---|---|---|
| DAO functions returning `Flow` | 156 (154 `DatabaseDao` + 2 `SpeedDialDao`) | yes |
| DAO `suspend` functions | 13 | yes |
| DAO blocking functions | 77 (all in `DatabaseDao`) | no: must be `suspend`, or Android-only |
| `@RawQuery` with `SupportSQLiteQuery` | 1 | no: `RoomRawQuery` |
| Migrations on `SupportSQLiteDatabase` | 14 manual `Migration` + 11 `onPostMigrate` | no: `SQLiteConnection` |
| Other Android SQLite APIs in `MusicDatabase.kt` | `contentValuesOf` ×7, `SQLiteDatabase.CONFLICT_*` ×6, `SupportSQLiteOpenHelper` ×2 | no |
| Database | version 47, file `song.db`, 36 auto-migrations, 17 specs, 47 schema JSONs in `app/schemas` | must not change |
| Android-only DB calls outside `db` | `BackupRestoreViewModel` 5, `SyncUtils` 3, `OnlinePlaylistScreen` 2, `StringExt` 2, `LocalSongScanner` 2, `SpotifyImportRepository`, `YouTubeSongMenu`, `MusicService` | |
| Files outside `db` that use the database | 34 | |

Room KMP rules (developer.android.com/kotlin/multiplatform/room): DAO functions compiled for
non-Android targets must be `suspend` or return `Flow`; `androidx.sqlite.db.*` APIs are
Android-only; on Android, Room keeps "compatibility mode" (old APIs still work) as long as
no `SQLiteDriver` is set.

### D3a: entities to `:shared` (database, DAO, migrations stay in `app`)

- **Moved (29) to `jvmSharedMain` ✅ (shared desktop + Android verified, `app/schemas` unchanged):** every file in `db/entities/`.
  All go to `jvmSharedMain` because 5 use `java.time.LocalDateTime` (`AlbumEntity`,
  `ArtistEntity`, `Event`, `PlaylistEntity`, `SongEntity`) and others embed them.
- **`:shared` dependencies added** (same versions as `app`): `room-runtime` 2.8.4 and
  `androidx.compose.runtime:runtime-annotation` 1.10.2 (only `@Immutable`, which 13
  entities use; it has a JVM/desktop build, and app's Compose 1.10.2 already ships it).
- **Pre-move checks:** no entity depends on anything still in `app`; no `internal` issues.
- **D3a first build failed** (`Unresolved reference 'innertube'`): 6 entities
  (`AlbumEntity`, `ArtistEntity`, `PlaylistEntity`, `SearchHistory`, `SongEntity`,
  `SpeedDialItem`) use `com.music.innertube` types, and `:shared` didn't depend on
  `:innertube`. The check script missed it because it treated every `com.music.*` import as
  internal. Fixed: `api(project(":innertube"))` in `jvmSharedMain`, and the check now
  reports sibling-module imports.
- **Schema check after the Android build:** Room rewrites `app/schemas/.../47.json` on every
  build. `git status app/schemas` must show **no change**; any change means the move altered
  the database schema.
- Moved so far: 84.

### D3b: chosen option 3 (user approved)

Android keeps its database exactly as it is (`InternalDatabase`, version 47, all migrations,
`song.db`). Desktop gets its own database (version 1, same entities). Shared code talks to a
shared `CommonDao` that both databases provide.

**D3b1 — split the DAO ✅ (Android 4m31s, no Room warnings, `app/schemas` unchanged):**
- New `shared/src/jvmSharedMain/.../db/CommonDao.kt` (`@Dao interface CommonDao`) holds the
  104 plain Room functions that already work on desktop: 97 return `Flow`, 7 are `suspend`.
  They were moved byte-for-byte (same annotations, SQL and signatures).
- `app/.../db/DatabaseDao.kt` is now `interface DatabaseDao : CommonDao` and keeps 86:
  66 blocking Room functions, 1 `@RawQuery` (`SupportSQLiteQuery`), and 19–20 functions
  with bodies (sort dispatchers etc. that use `SongSortType`/`AlbumSortType`/...,
  `reversed`, `MediaMetadata`). Those call the moved functions through inheritance.
- Verified by script: the 1552 non-blank original lines are all present exactly once across
  the two files; the only changed line is the `interface DatabaseDao` declaration.
- `MusicDatabase` (`DatabaseDao by delegate.dao`) is unchanged; delegation covers the
  inherited functions. Room in `app` still generates the same DAO implementation.
- Risk to watch: Room must read the `@Query` annotations of functions inherited from a
  library module. D3a already proved Room reads Room annotations across modules (entities).

**D3b2 — desktop database ✅ (shared desktop 2m10s, Android 10m38s, `app/schemas` unchanged):**
- Room exported `shared/schemas/pushkar.chorus.music.db.DesktopDatabase/1.json`: 17 tables and
  3 views; its table SQL is identical to Android's `47.json` (compared by script). Staged.
- `Converters.kt` moved `app/.../db/` → `shared/src/jvmSharedMain/.../db/` (no app deps;
  Room + `java.time` only). Android's `InternalDatabase` uses it from `:shared`.
- New `shared/src/desktopMain/.../db/DesktopDatabase.kt`: `@Database` with the same 17
  entities and 3 views as `InternalDatabase` (lists compared by script: identical),
  `version = 1`, `exportSchema = true`, `@TypeConverters(Converters::class)`,
  `abstract fun commonDao(): CommonDao`. `createDesktopDatabase()` opens
  `~/.chorus/song.db` with `BundledSQLiteDriver` and `Dispatchers.IO`. Nothing calls it yet.
- `:shared` build: KSP plugin; `kspDesktop` = `room-compiler` 2.8.4 (desktop only, so the
  Android target has no KSP); `room.schemaLocation` = `shared/schemas` (desktop schema
  history, separate from `app/schemas`). `desktopMain` gets `androidx.sqlite:sqlite-bundled`
  2.6.2 (the sqlite version Room 2.8.4 itself depends on).
- On desktop (JVM), `Room.databaseBuilder(name)` finds the generated class by reflection,
  so no `@ConstructedBy` is needed.
- **Keep in sync:** when an entity or view is added to `InternalDatabase`, add it to
  `DesktopDatabase` too.
**D3c — `SpeedDialDao` ✅ (shared desktop + release build 20m48s, both schema folders unchanged):** `app/.../db/daos/SpeedDialDao.kt`
→ `shared/src/jvmSharedMain/.../db/daos/` unchanged (3 `suspend`, 2 `Flow`, Room only).
Android's `InternalDatabase.speedDialDao` and `MusicDatabase.speedDialDao` are unchanged
(same package). `DesktopDatabase` now also has `abstract fun speedDialDao(): SpeedDialDao`.
This completes D3; next is the phone test, then commit + push.

### D3b: options that were considered

Options to discuss before starting:
1. Split the DAO: the 169 `Flow`/`suspend` functions go to a common DAO, the 77 blocking
   ones and the raw query stay in an Android-only DAO. Android keeps compatibility mode.
2. Convert the 77 blocking functions to `suspend` and update their callers (behavior change).
Either way, migrations stay Android-only (desktop starts with a fresh database), and
`LocalDateTime` in the 5 entities is replaced with a multiplatform date type that the
converter stores the same way, so `song.db` is unchanged.

## D4 — Settings (DataStore). User asked for this phase to be done very carefully.

### Measured (before D4)

- **One settings store:** `utils/DataStore.kt:23`
  `val Context.dataStore by preferencesDataStore(name = "settings")` → Android file
  `files/datastore/settings.preferences_pb` (the file the in-app backup contains).
- **`constants/PreferenceKeys.kt`:** 951 lines, **308 keys** (147 boolean, 106 string,
  27 float, 14 int, 12 long, 2 stringSet), ~40 enums (incl. the sort types `DatabaseDao`
  needs), 3 code→name maps. Imports only `androidx.datastore.preferences.core.*`
  (multiplatform), `java.time`, `innertube`'s `IpVersion`. **No Android imports.**
  (Earlier notes said it had Android imports; that came from a regex counting
  `androidx.datastore` as Android.)
- All 308 keys use literal names, none computed, none declared outside `PreferenceKeys.kt`.
  No name is used with two different types.
- **Pre-existing bug, left as is (user decision):** line 182
  `MixSortDescendingKey = booleanPreferencesKey("albumSortDescending")`: Mix and Album
  sort direction share one stored value. Fixing it changes behavior, so it is a separate,
  later change, not part of the conversion.
- **Access:** `rememberPreference` 376 uses / 57 files, `rememberEnumPreference` 108 / 43,
  `context.dataStore` 323 / 52, reads `dataStore[key]` 150 / 29, `dataStore.data` 72 / 24,
  writes `dataStore.edit` 22 / 11; 147 files import from `constants`.
- **Separate SharedPreferences stores (Android-only features, not in D4, not in backups):**
  `DensityScaler`, `chorusmusicupdater`, `UpdateDownloadWorker` ("update_settings"),
  `EQProfileRepository`, `AxionEqViewModel` ("chorus_eq_prefs"), `AppearanceSettings`
  ("chorusmusic_settings").
- **Must stay in `app`:** the `Context.dataStore` instance (DataStore allows one instance per
  file per process; a second one crashes), `preference`/`enumPreference` (take `Context`),
  `rememberPreference`/`rememberEnumPreference` (use `LocalContext`; move with UI in D9).

### D4 rules
1. Every key keeps its exact Kotlin name, type and stored name (script-compared).
2. Android keeps its single `Context.dataStore`; no code creates a second store on that file.
3. `settings.preferences_pb` is read and written exactly as before.

### D4a — `PreferenceKeys.kt` to `:shared` ✅
- `git mv` to `shared/src/jvmSharedMain/.../constants/PreferenceKeys.kt`: pure rename
  (0 lines added, 0 removed). Package unchanged, so the 147 importing files are untouched.
- Key check: 308 keys before (from `HEAD`) and after, **identical** (Kotlin name | type |
  stored name, case-sensitive compare), including both `albumSortDescending` entries.
- Added `androidx.datastore:datastore-preferences-core` **1.2.0** (`api`, `jvmSharedMain`),
  the same version as app's `datastore-preferences` 1.2.0, which already depends on it.
- Pre-move check clean. (A first run flagged `ThumbnailCornerRadius`: false positive, the
  check used case-insensitive `-match`; now `-cmatch`.) Whole-`:shared` check: only comment
  mentions and the known Ktor `get`.
- **Build verification (not just "BUILD SUCCESSFUL"):** the pasted run reused the
  configuration cache and took 11 s, so the outputs were checked. Edits saved 05:55; the real
  builds ran at 06:00 and 06:10 (new config-cache entries, debug APK 06:10:49). `:shared`
  desktop output has `PreferenceKeysKt` and the enums (05:59). App's current debug Kotlin
  output (06:06) no longer contains `PreferenceKeysKt` or `SongSortType`; the only other app
  copy is a stale Hilt unit-test copy from 10 Dec. Schemas unchanged.
- Checkpoint: `step-10-D4a-preferencekeys.patch` (diff from `c17a1c9`).

### D4b — settings read helpers and `toEnum` to `:shared` ✅
Verified in bytecode (`javap`), compiled after the 09:22 edits: app `DataStoreKt` now has
`getDataStore, preference, enumPreference, rememberPreference, rememberEnumPreference` (no
`get`); app `StringExtKt` has `toSQLiteQuery, toInetSocketAddress` (no `toEnum`); `:shared`
`DataStoreAccessKt` has `get, get`; `EnumExtKt` present. Android 3m15s, schemas unchanged.
Checkpoint: `step-11-D4b-helpers.patch`.

### D4c — desktop settings store ✅
`:shared:desktopTest` (from `shared/build/test-results/desktopTest`): **2 tests, 0 failures,
0 skipped** — `valuesSurviveClosingAndReopeningTheFile` passed (0.51 s),
`mixAndAlbumSortDescendingShareOneStoredValue` passed. Android 13 s (desktop-only change),
schemas unchanged. Checkpoint: `step-12-D4c-desktop-settings.patch`.
- New `shared/src/desktopMain/.../utils/DesktopSettings.kt`:
  `createDesktopSettings(file, scope)` uses `PreferenceDataStoreFactory.create(scope) { file }`
  (signature confirmed with `javap` on datastore-preferences-core-jvm 1.2.0);
  `defaultDesktopSettingsFile()` = `~/.chorus/settings.preferences_pb` (same name and format as
  Android's file, separate location); `desktopSettings` = the one lazily created store the
  desktop app will use (desktop counterpart of `Context.dataStore`; keeps rule 2).
  Nothing uses it yet.
- New test `shared/src/desktopTest/.../utils/DesktopSettingsTest.kt` (`kotlin("test")` added
  to `desktopTest`):
  1. writes 6 real keys (float `ThumbnailCornerRadiusKey`, boolean `AlbumSortDescendingKey`,
     string `AlbumSortTypeKey`, int `LastOpenedVersionCodeKey`, long `CipherLastUpdatedKey`,
     stringSet `LocalSongsExcludedFoldersKey`) to a temp file, closes the store, reopens the
     same file and reads them back through the shared `get` helpers and `toEnum`;
  2. pins the existing Mix/Album shared key: writing `AlbumSortDescendingKey` is read back
     through `MixSortDescendingKey`.
- Run with `.\gradlew.bat :shared:desktopTest`.
- `app/.../utils/DataStore.kt` lines 25–36 → new
  `shared/src/jvmSharedMain/.../utils/DataStoreAccess.kt`: `operator fun <T>
  DataStore<Preferences>.get(key)` and `fun <T> DataStore<Preferences>.get(key, defaultValue)`
  (both `runBlocking(Dispatchers.IO) { data.first()[key] ... }`).
- `app/.../extensions/StringExt.kt` lines 7–16 → new
  `shared/src/commonMain/.../extensions/EnumExt.kt`: `inline fun <reified T : Enum<T>>
  String?.toEnum(defaultValue)`.
- Lines copied by script, not retyped; verified: each block is verbatim in its new file and
  gone from the old one. Packages unchanged, so the 26 files importing `utils.get` and the
  10 importing `extensions.toEnum` are untouched.
- **New file names on purpose:** every Kotlin file compiles to a class named after the file
  (`DataStore.kt` → `pushkar.chorus.music.utils.DataStoreKt`). A `DataStore.kt` in `:shared`
  in the same package as app's would create that class twice. `DataStoreAccess.kt` and
  `EnumExt.kt` were checked: no existing file or `@file:JvmName` with those names.
- Still in app `DataStore.kt`: the `Context.dataStore` instance, `preference`,
  `enumPreference`, `rememberPreference`, `rememberEnumPreference`. Some of its imports
  (`first`, `runBlocking`) are now unused there: warnings only, left to keep the diff minimal.

## D5 — Dependency injection (Hilt → Koin): plan approved, D5a staged

Measured with `.planning/tools/measure-hilt.ps1` (read-only):

| Hilt use in `app` | Uses | Files |
|---|---|---|
| `@HiltAndroidApp` | 1 | 1 |
| `@AndroidEntryPoint` (activities, services) | 5 | 5 |
| `@HiltViewModel` | 38 | 32 |
| `hiltViewModel()` in screens | 46 | 44 |
| `@Inject` | 65 | 49 |
| `@ApplicationContext` | 40 | 32 |
| `@Singleton` | 16 | 10 |
| `@EntryPoint` / `EntryPointAccessors` | 5 | 4 |
| Modules: `AppModule` (6 providers: app scope, `DatabaseDao`, `MusicDatabase`, `InternalDatabase`, `DatabaseProvider`, `@PlayerCache`/`@DownloadCache` caches), `NetworkModule` (1), `LyricsHelperEntryPoint`; 3 qualifiers | | |

Constructor-injected non-VM classes: `SyncUtils`, `SpotifyImportRepository`,
`SponsorBlockRepository`, `EQProfileRepository`, `EqualizerService`,
`ChorusMusicWidgetManager`, `PlaylistWidgetManager`.

**Proposed plan (not started):** replacing Hilt everywhere at once would rewrite ~100 files
and the singletons Android depends on (database, Media3 caches: a second `SimpleCache` on the
same folder crashes). Instead:
- **D5a:** add Koin to `:shared` and `desktopApp` only; a desktop Koin module provides
  `DesktopDatabase`, `CommonDao`, `SpeedDialDao`, `desktopSettings`. No Android change.
- Keep Hilt on Android for now. Code in `:shared` uses plain constructors (no DI annotations),
  so both Hilt (Android) and Koin (desktop) can create it.
- When view models move (D6), move them one at a time; Hilt and Koin can run side by side
  in `app` during that time, and Hilt is removed only when nothing uses it.

### D5a — Koin for desktop ✅ written, staged (checkpoint step-13-D5a-koin-desktop.patch)
User approved the plan. Koin **4.2.2** (latest stable on Maven Central).
- `libs.versions.toml`: `koin = "4.2.2"`, `koin-core`.
- `shared/build.gradle.kts`: `api(libs.koin.core)` in **desktopMain only**. androidMain and
  jvmSharedMain get nothing, so the Android APK has no Koin and `app` is untouched.
- New `shared/src/desktopMain/.../di/DesktopModule.kt`: `desktopModule(databaseFile, settings)`
  with `single`s for `DesktopDatabase` (closed via `withOptions { onClose }`), `CommonDao`,
  `SpeedDialDao`, `DataStore<Preferences>` (defaults: `~/.chorus/song.db`, `desktopSettings`).
- New `shared/src/desktopTest/.../di/DesktopModuleTest.kt`: same instance on every `get`,
  a real query on a temp database file, a settings write and read, clean shutdown.
- `desktopApp`: depends on `:shared`; `main()` calls `startKoin { modules(desktopModule()) }`
  and `stopKoin()` on window close. Window content unchanged (placeholder). Singles are lazy,
  so starting the app does not create any files yet.

Builds for the user:
`.\gradlew.bat :shared:desktopTest`, `.\gradlew.bat :desktopApp:run` (window opens and closes
normally), `.\gradlew.bat :app:assembleDebug`, `git status app/schemas shared/schemas`.

Results (user ran them): desktopTest green, test XML shows 3 tests / 0 failures
(DesktopModuleTest 1, DesktopSettingsTest 2). `:app:assembleDebug` successful; the debug APK's
38 dex files contain 0 `org/koin` references (Hilt still there: 411). Schemas unchanged.
`:desktopApp:run` showed the placeholder window; whether closing it with X ends the Gradle
task cleanly is still to confirm (the user stopped the second run with Ctrl+C).

## D6 — View models: plan approved, D6a staged

Measured with `.planning/tools/measure-viewmodels.ps1` (read-only). 32 files, 38 view models
(`LibraryViewModels.kt` holds 7). Caveat: the script sees imports only, so references to
other classes in the same package are not counted; the per-move pre-check catches those.

Most common things only `app` has (files using them):
| Dependency | Files | Note |
|---|---|---|
| `MusicDatabase` | 20 | app class: `DatabaseDao` + `query {}` (20 uses, runs blocking DAO calls on Room's executor), `transaction {}`, `openHelper`. 7 files call the 51 app-only DAO functions directly. |
| `context.dataStore` | 20 | 68 calls; needs `Context` only for this in most VMs |
| `reportException` | 19 | `Timber.e(t)` + `printStackTrace()` in app `utils/Utils.kt` |
| `SyncUtils` | 6 | app class |
| `filterExplicit`/`filterVideoSongs`/... | 6 | app extensions |
| Android-only libs | 6 | media3 `SimpleCache` (3), coil, navigation, `PlayerConnection`, `MainActivity`, `MusicService`, `contentResolver`, `EqualizerService` |

Tiers:
- **0, no app dependency:** `ChartsViewModel` (no constructor arguments).
- **1, `reportException` + `SavedStateHandle` only:** `BrowseViewModel`.
- **2, + settings via `Context`, no database:** `YouTubeBrowseViewModel`, `AccountViewModel`,
  `MoodAndGenresViewModel`, `OnlineSearchViewModel`, `ArtistItemsViewModel` (some also need
  `ItemsPage`, `NetworkConnectivityObserver`).
- **3, + `MusicDatabase`:** about 14 files, including Home, Album, Artist, Library, Stats, History.
- **4, Android-only (stay in `app` until D7 player interface or later):** `CachePlaylist`,
  `LibrarySearch`, `Home` (media3 caches), `Suggestions` (player, navigation), `BackupRestore`,
  `LocalSongs`, `LyricsMenu`, EQ (2), `SpotifyImport`, `AccountSettings`.

How a moved VM is still created on Android: Hilt's `hiltViewModel()` uses Hilt's generated
factory only for classes marked `@HiltViewModel`; for other classes it falls back to the
default AndroidX factory, which builds VMs with an empty constructor or a `SavedStateHandle`
constructor. So tiers 0–1 can move with screens unchanged. VMs with dependencies need a
different bridge (decided at D6b/D6c).

**Proposed plan:**
- **D6a (pilot):** add the multiplatform `androidx.lifecycle:lifecycle-viewmodel` and
  `lifecycle-viewmodel-savedstate` at the app's version (2.10.0) to `jvmSharedMain`; move
  `reportException` to `:shared` (`expect` in jvmSharedMain, Android actual = the same two
  lines, desktop = `printStackTrace()`); `git mv` `ChartsViewModel` and `BrowseViewModel`,
  removing only their `@HiltViewModel`/`@Inject`. Screens unchanged.
- **D6b (needs its own approval):** give tier-2 VMs a `DataStore<Preferences>` instead of
  `Context`. Android: one Hilt `@Provides` that returns the existing `context.dataStore`
  (same single instance). Changes those VM constructors.
- **D6c (needs its own design + approval):** a database bridge for tier 3 (`MusicDatabase`,
  `query {}`, blocking DAO calls). Measured separately before anything moves.

### D6a — pilot ✅ written, staged (checkpoint step-14-D6a-pilot-viewmodels.patch)
User approved. Pre-check: only `reportException` stayed in app; nothing in app uses
`internal` members of the two files; no app ProGuard rule names view models.
- Catalog: `lifecycle-viewmodel`, `lifecycle-viewmodel-savedstate` (ref `lifecycle` = 2.10.0,
  desktop artifacts exist on Google Maven). `api` in `jvmSharedMain`.
- `reportException`: removed from app `utils/Utils.kt`; `expect` in
  `shared/src/commonMain/.../utils/ReportException.kt`, Android actual = the same two lines
  (`Timber.e(t)`, `printStackTrace()`), desktop actual = `printStackTrace()`. Same package,
  so the 38 app files that call it are unchanged.
- `ChartsViewModel`, `BrowseViewModel`: `git mv` to `shared/src/jvmSharedMain/.../viewmodels/`
  (the move script picked commonMain; moved again because lifecycle and innertube are on
  jvmSharedMain). Only change: `@HiltViewModel`, `@Inject` and their 2 imports removed.
  `ChartsScreen`/`BrowseScreen` still call `hiltViewModel()`; for classes without
  `@HiltViewModel`, Hilt's factory hands off to the default AndroidX factory, which calls
  the empty / `(SavedStateHandle)` constructor. AndroidX's own consumer ProGuard rules keep
  those constructors in release builds.

Builds for the user: `.\gradlew.bat :shared:compileKotlinDesktop`,
`.\gradlew.bat :app:assembleDebug`, `git status app/schemas shared/schemas`.
Phone (release APK): Charts screen loads and "load more" works; open a Browse page (for
example a "More" link on Home or Explore) and check its title and items.

Results (user ran them): `:shared:compileKotlinDesktop` and `:app:assembleDebug` successful,
schemas unchanged. Debug APK dex check: both classes present; no `BrowseViewModel_HiltModules`
/ `ChartsViewModel_HiltModules` and no Hilt key string for them (Hilt VMs such as
`AlbumViewModel` still have theirs); `ReportException_androidKt` present. Note for future
dex searches: match with the package path, `BrowseViewModel` alone also matches
`YouTubeBrowseViewModel`. Waiting for the phone test.

### D6b — settings passed to view models, 3 moved ✅ written, staged (checkpoints step-15, step-16)
User asked for D6b before the D6a phone test.
- `AppModule`: new `provideSettingsDataStore(@ApplicationContext context): DataStore<Preferences>
  = context.dataStore` (`@Singleton`). Returns the existing store; no second DataStore.
  No other Hilt binding of `DataStore<Preferences>` existed.
- `YouTubeBrowseViewModel`, `OnlineSearchViewModel`, `ArtistItemsViewModel`, `AccountViewModel`:
  constructor `@ApplicationContext val context: Context` → `private val dataStore:
  DataStore<Preferences>`; `context.dataStore` → `dataStore` (4 + 9 + 3 + 2 = 18 calls).
  Script `.planning/tools/d6b-datastore-swap.ps1` checked first that every `context` in these
  files was the parameter or a `context.dataStore` call. No screen reads `viewModel.context`.
  They keep `@HiltViewModel` and stay in `app` for now.
- `MoodAndGenresViewModel` left out: it needs `Context` for `cacheDir` and
  `NetworkConnectivityObserver`, not for settings.

Still in `app` for other reasons: `AccountViewModel` (`ui.utils.resize`), `OnlineSearch` and
`ArtistItems` (`models.ItemsPage`; OnlineSearch also uses Compose `mutableStateOf`).

(`resize` was a false hit of the measure script: it is already in `:shared` since D2.)

**D6b part 2 — move (checkpoint step-16-D6b-move-viewmodels.patch).** User: "first do the
D6B, then I will test", so the move was done in the same phase. Bridge for view models with
constructor arguments (the default factory only knows empty / `SavedStateHandle`
constructors), chosen as the smallest Android change:
- Shared class keeps its name, loses `@HiltViewModel`/`@Inject`, becomes `open`.
- New `app/.../viewmodels/HiltSharedViewModels.kt`: one empty `@HiltViewModel` subclass per
  shared VM (`HiltYouTubeBrowseViewModel`, `HiltArtistItemsViewModel`, `HiltAccountViewModel`).
- Screens keep the parameter type; only the default changes:
  `viewModel: AccountViewModel = hiltViewModel<HiltAccountViewModel>()` (+ 1 import each).
- Not chosen: renaming the shared classes (bigger screen changes); Koin on Android (a second
  DI system in the APK).

Moved with `git mv` to `shared/src/jvmSharedMain`: `YouTubeBrowseViewModel`,
`ArtistItemsViewModel`, `AccountViewModel` (+ `AccountContentType`), `models/ItemsPage.kt`
(unchanged; also used by `OnlineSearchViewModel`, `AddToPlaylistDialogOnline`,
`MetadataNavigationHelper`). Pre-check clean. Backlinks check: 3 new hits are the subclass
names in comments only. `OnlineSearchViewModel` stays in app: it uses Compose
`mutableStateOf`, and adding Compose runtime to `:shared` could change the app's Compose
version; decide separately.

Builds for the user: `.\gradlew.bat :shared:compileKotlinDesktop`,
`.\gradlew.bat :app:assembleDebug`. Phone (release APK) covers D6a + D6b:
Charts, a Browse page, a YouTube browse page (Home/Explore section header), search results
(all tabs), an artist's "see all" list, the Account screen (playlists/albums/artists);
toggle "Hide explicit" / "Hide video songs" / "Hide YouTube Shorts" in settings and check the
lists follow.

### D6 — `OnlineSearchViewModel` ✅ written, staged (checkpoint step-17-D6-onlinesearch.patch)
Compose question checked first: Google publishes `androidx.compose.runtime:runtime` 1.10.2
(app's `compose` version) for desktop too (`runtime-desktop`), and Compose Multiplatform
1.10.3's desktop runtime depends on that same artifact at 1.10.5. So `:shared` uses
`api(libs.compose.runtime)` (the app's own catalog entry): Android resolves exactly what app
already has; desktop resolves 1.10.5. Only `mutableStateOf`/`mutableStateMapOf` are used,
no `@Composable`, so `:shared` needs no Compose compiler plugin.
Move like D6b: `git mv`, Hilt lines removed, `open`; `HiltOnlineSearchViewModel` added;
`OnlineSearchResult.kt` asks for it. Pre-check clean.

### D6c — database for view models: measured, plan awaiting user approval
Measured with `.planning/tools/measure-database-usage.ps1` (read-only; it also counts calls
inside `database.query { }` / `transaction { }` blocks and calls split across lines).
20 view models in app use `MusicDatabase`:
- **8 use only `CommonDao` functions** (already in `:shared`) and no `MusicDatabase`
  wrapper (`query {}`, `transaction {}`, ...): History (`events`), OnlineSearchSuggestion
  (`searchHistory`), Explore and NewRelease (`allArtistsByPlayTime`), OnlinePlaylist
  (`playlistByBrowseId`), TopPlaylist (`mostPlayedSongs`), ArtistAlbums and Artist
  (`artist`, `artistAlbumsPreview`, `artistSongsPreview`). No screen reads
  `viewModel.database`. Their other blockers: `context.dataStore` (as in D6b);
  Artist also needs `extensions/ListExt.kt` (pure Kotlin over shared entities, movable).
  `LocalSongsViewModel` also uses only CommonDao but needs `localmedia` (Android), so stays.
- **11 need app-only DAO functions or the wrapper:** 19 distinct app-only functions
  (blocking `insert`/`update`/`delete`/`upsert`, `addSongToPlaylist`, `clearPlaylist`,
  `getArtistById`, `checkpoint`, and the sort dispatchers with bodies `songs`/`albums`/
  `artists`/`playlists`/`likedSongs`/`downloadedSongs`/...), plus `query {}` (Album,
  CachePlaylist, LibrarySearch, Library, Lyrics, Stats), `transaction {}` (Album,
  LocalPlaylist), `openHelper`/`close` (BackupRestore), `speedDialDao` (Home).

**Proposed D6c1:** Hilt provides `CommonDao` (returns the existing DAO, the same object
`MusicDatabase` forwards to); the 8 view models take `database: CommonDao` instead of
`MusicDatabase` (name kept, so no call site changes) and `DataStore` instead of `Context`;
move them (and `ListExt.kt`) like D6b with Hilt subclasses.
**D6c1 ✅ written, staged (checkpoint step-18-D6c1-commondao-viewmodels.patch).** User:
"build will be later, let's proceed to next" (taken as approval).
- `AppModule.provideCommonDao(dao: DatabaseDao): CommonDao = dao` (`@Singleton`): the same
  DAO object `provideDao` returns and `MusicDatabase` forwards to.
- Script `.planning/tools/d6c1-swap.ps1` (dry run, then `-Apply`; stops without writing if
  any count is off): in History, OnlineSearchSuggestion, Explore, OnlinePlaylist, NewRelease,
  TopPlaylist, ArtistAlbums, Artist: `@ApplicationContext context: Context` →
  `dataStore: DataStore<Preferences>` (keeping `private val` / plain parameter as it was),
  `context.dataStore` → `dataStore`, `MusicDatabase` → `CommonDao` (name `database` kept),
  Hilt lines removed, `open class`; each screen → `hiltViewModel<HiltX>()` + import.
  First dry run stopped on 5 files whose header was `class X\n@Inject\nconstructor(`;
  pattern widened, re-run clean.
- `git mv` of the 8 files and `extensions/ListExt.kt` to `shared/src/jvmSharedMain`.
- 8 subclasses added to `HiltSharedViewModels.kt` (argument order checked against each
  shared constructor).
- Overload check: every DAO function these 8 call (`events`, `searchHistory`,
  `allArtistsByPlayTime`, `playlistByBrowseId`, `mostPlayedSongs`, `artist`,
  `artistAlbumsPreview`, `artistSongsPreview`) exists once in `CommonDao` and not at all in
  `DatabaseDao`, so the same function is called as before.
- Backlinks check: new hits are only the `HiltX` names in comments.

**Build failure and fix (checkpoint step-19-D6c1-fix-keep-4-in-app.patch).**
`:shared:compileKotlinDesktop` failed: Artist, Explore, OnlinePlaylist and OnlineSearch call
`pushkar.chorus.music.ui.utils.MediaMetadataResolver` by its full name in code (no import),
an app object built on `android.util.LruCache` + navigation; Artist also imports
`ArtistVideoCanvasProvider` from the Android-only `:artistvideo` module. `premove-check.ps1`
reads only imports and only knows app files, so it missed both.
Fix: those 4 view models and their 4 screens restored from `HEAD` (they are exactly as in
`74f8ea7`: Artist/Explore/OnlinePlaylist with `Context` + `MusicDatabase`, OnlineSearch
with D6b's `DataStore`); their 4 Hilt subclasses removed; `api(libs.compose.runtime)`
removed again (nothing in `:shared` uses it now). Step-17 is therefore undone.
New check `.planning/tools/shared-resolve-check.ps1`: every `pushkar.chorus.music.…` /
`com.music.…` reference in `:shared` (imports and full names in code, comments ignored)
must resolve in `:shared` or a module it depends on; self-test confirms it reports the two
references above. Current result: 0 problems.

Moved in D6c1 (net): History, OnlineSearchSuggestion, NewRelease, TopPlaylist,
ArtistAlbums + `ListExt.kt`. Now **11 view models live in `:shared`**.
Need a shared page cache first (`MediaMetadataResolver`): Artist (+ artist video canvas),
Explore, OnlinePlaylist, OnlineSearch.

Builds for the user: `.\gradlew.bat :shared:compileKotlinDesktop`,
`.\gradlew.bat :app:assembleDebug`, then release APK. Phone: search suggestions (type in
search, history entries show), History, New releases, Top playlist (most played), an
artist's albums list; plus a quick look at search results, Explore, an online playlist and
an artist page (restored, should be unchanged).

User: builds of step-19 green ("compiled everything, and it's working"); phone test later.
"Move forward, but do not commit until I test on my mobile."

### D6 — shared page cache ✅ written, staged (checkpoints step-20, step-21; not built yet)
- **step-20-D6-pagecache.patch:** the page caches (album, artist, playlist, search summary,
  search items, home, explore) and their 16 functions moved from app's
  `MediaMetadataResolver` into `shared/src/jvmSharedMain/.../ui/utils/PageCache.kt` by
  `.planning/tools/d6-pagecache-split.ps1` (copies lines, checks 15 anchor lines and that no
  other line touches the cache fields; only change `LruCache<` → `lruMap<`).
  `LruMap.kt`: `expect fun lruMap()`; **Android actual wraps `android.util.LruCache`**
  (the same class as before), desktop actual = synchronized access-ordered `LinkedHashMap`.
  `MediaMetadataResolver` keeps forwarders; `prefetchForMetadata`'s 5 direct cache lines
  now call `PageCache.get/putCachedAlbumPage/ArtistPage` (ids there are already non-blank,
  so the functions' blank checks change nothing). `resolvedCache`/`inFlight` stay in app.
- **step-21-D6-pagecache-viewmodels.patch:** Explore, OnlinePlaylist (via `d6c1-swap.ps1
  -Names ...`) and OnlineSearch moved like D6c1; their 11 full-name
  `MediaMetadataResolver.` calls → `PageCache.`; 3 Hilt subclasses; 3 screens;
  `api(libs.compose.runtime)` back (OnlineSearch uses `mutableStateOf`). 8 forwarders left
  without callers were removed; 8 remain (home, explore get, prewarmExplore, album, artist).
  Overload check: `allArtistsByPlayTime`, `playlistByBrowseId` not in `DatabaseDao`.
  `shared-resolve-check.ps1`: 0 problems.
- Now **13 view models in `:shared`** (said 14 at the time; recounted later from the files). Artist stays in app (`:artistvideo` is an Android
  library with an ExoPlayer view; `ArtistVideoCanvasProvider` would have to be split out).

Builds for the user: `.\gradlew.bat :shared:compileKotlinDesktop`,
`.\gradlew.bat :app:assembleDebug`. Phone (also covers step-19 list): search results (all
tabs, then back and search again: cached), Explore, an online playlist (open twice: cached),
album page and player artwork (album cache via forwarders), Home.

### D6c2 — measured, design awaiting user approval
Room docs (developer.android.com/kotlin/multiplatform/room, "Convert blocking DAO
functions"): "all DAO functions compiled for non-Android platforms need to be `suspend`
functions". `CommonDao` is compiled for desktop, so **blocking functions cannot move into
it**; the D6c idea is ruled out.
`.planning/tools/measure-dao-apponly.ps1` + body scan, the 19 app-only functions used:
- **11 sort dispatchers with bodies** (`songs`, `likedSongs`, `downloadedSongs`,
  `uploadedSongs`, `artistSongs`, `albums`, `albumsLiked`, `albumsUploaded`, `artists`,
  `artistsBookmarked`, `playlists`): they only call `CommonDao` Flow functions, use
  `Collator`/`Locale` (JVM), the sort-type enums (shared since D4) and `reversed` (shared
  since D6c1). They stayed in app in D3 only because the enums were in app then. They can
  move into `CommonDao` unchanged (no SQL, no schema change).
- **Blocking (stay Android-only):** `insert` (14 overloads), `update` (9), `delete` (10),
  `upsert` (5), `clearPlaylist`, `getArtistById`, `checkpoint` (raw query), and
  `addSongToPlaylist`; used inside `database.query {}` / `transaction {}`.
**D6c2a ✅ written, staged (checkpoint step-22-D6c2a-sort-dispatchers.patch; not built).**
User approved. `.planning/tools/d6c2a-move-dispatchers.ps1` (dry run, then `-Apply`) moved the
11 blocks (282 lines) from `DatabaseDao` to the top of `CommonDao`. Check: the 282 removed
lines appear unchanged in `CommonDao`; the only other additions are 6 imports (5 sort-type
enums, `reversed`) and a 2-line comment. No SQL, entity or schema change; `DatabaseDao`
still extends `CommonDao`, so app callers (`database.songs(...)` etc.) are unchanged.
First functions with bodies in a DAO that Room also processes for desktop: Room skips
non-abstract DAO functions; to be confirmed by the build and by the new
`shared/src/desktopTest/.../db/CommonDaoSortTest.kt` (every sort type, both directions, on a
fresh desktop database). Builds: `.\gradlew.bat :shared:desktopTest` (expect 4 tests),
`.\gradlew.bat :app:assembleDebug`, `git status app/schemas shared/schemas` (no change).
Phone: Library songs / albums / artists / playlists with each sort option and both
directions; liked / downloaded / uploaded lists; an artist's song list sorted.

**D6c2b — measured, design awaiting user approval.**
Other blockers of the 11 database view models (premove-check): `SyncUtils` (Playlists,
Home, AutoPlaylist, LocalPlaylist, Library), Media3 caches/Coil (CachePlaylist,
LibrarySearch), `DownloadUtil` (Library), `LyricsHelper` (LyricsMenu), `MainActivity`/
`MusicService`/`InternalDatabase` (BackupRestore). **Only Album and Stats** are blocked by
the database alone (plus: Album's 2 full-name `MediaMetadataResolver` calls → `PageCache`;
Stats needs `constants/StatPeriod.kt` (pure: java.time + `OptionStats`) and the one-line
`enum class OptionStats` from `StatsScreen.kt`, used by 4 files; plus `context.dataStore`).
Their database use: `database.query { update(...) / delete(...) }`,
`database.transaction { insert(page); update(...) }`, `database.getArtistById(...)`.
Closure of the blocking functions they need (`.planning` scan of `DatabaseDao`): 8 names,
38 declarations: `insert` ×14, `update` ×9, `delete` ×10, `getArtistById`, and helpers
`artistByName`, `getSongByIdBlocking`, `albumArtistMaps`, `songArtistMap`. No raw query,
no `SupportSQLite`, no Android types.
Proposed design (same idea as D3's `CommonDao`):
1. Move those 38 declarations unchanged (with their Room annotations) into a new shared
   interface `LibraryWriteDao` in `jvmSharedMain`; `DatabaseDao : CommonDao, LibraryWriteDao`.
   Room processes it only through app's `DatabaseDao` (Android, where blocking is allowed);
   `DesktopDatabase` never uses it, so desktop Room never sees blocking functions.
2. Shared `interface LibraryDatabase : CommonDao, LibraryWriteDao` with
   `query(block)` / `transaction(block)`. Android implementation in app:
   `MusicLibraryDatabase(musicDatabase)` forwarding every call to the existing
   `MusicDatabase`, and `query {}` / `transaction {}` to `MusicDatabase.query/transaction`
   (same executor, same error logging). Hilt `@Singleton` provider. `MusicDatabase` itself
   is not changed.
3. Album and Stats take `database: LibraryDatabase` (name kept, call sites unchanged),
   `DataStore` instead of `Context`, then move like D6c1.
Desktop gets a `LibraryDatabase` implementation later (D10), when there is a desktop UI.
Risk to check in the build: Room generating `@Transaction` functions with bodies that are
inherited from an interface in another module (`insert(AlbumPage)` etc.).

**Design above tried and reverted (user had approved it).** Script
`.planning/tools/d6c2b-move-writes.ps1` moved the 38 declarations (310 lines) into
`LibraryWriteDao`; text check was exact. `shared-resolve-check.ps1` then reported
`models.MediaMetadata` / `toMediaMetadata`: `insert(MediaMetadata, block)`,
`insert(AlbumPage)`, `update(...)` bodies use app's `models/MediaMetadata.kt`. Moving that
file was checked and stopped because of Java serialization (below). Reverted with
`git checkout -- DatabaseDao.kt` and deleting `LibraryWriteDao.kt`; the attempt is saved as
`.planning/patches/wip-D6c2b-stepA-move-writes-REVERTED.patch`. Tree = `8ce86a7` again.
(Also found: in PowerShell `$d` and `$D` are the same variable; the script's loop variable
overwrote the file lines until renamed.)

**Java serialization (must read before moving any `Serializable` class).**
`MusicService` saves the queue and player state with `ObjectOutputStream`
(`PersistQueue` → `MediaMetadata` (+ nested `Artist`, `Album`), `PersistPlayerState`). No
class declares `serialVersionUID`, so Java computes it from the compiled class. `javap`:
classes compiled in `app` have `public static final int $stable` and a static initializer
(added by the Compose compiler plugin); `:shared` has no Compose compiler plugin, so the same
class compiled there has neither, which gives a different computed ID. Consequences:
- Moving `MediaMetadata` / `PersistQueue` as they are would make the saved queue fail to
  load once after the update (InvalidClassException). Don't move them without pinning
  `serialVersionUID` to the value the current release build uses (R8 may also affect it:
  check the release classes, not the debug ones).
- `PersistPlayerState` already moved to `:shared` in D2, so its saved file most likely
  failed to load once after the D2 update (the app then starts with default player state).
  It has been stable since. Not reported by the user. To decide with the user: pin its
  current `serialVersionUID` so it can never change again.

**New D6c2b design (awaiting approval):** no DAO code moves. Shared plain interface
`LibraryDatabase : CommonDao` with `query(block: LibraryDatabase.() -> Unit)`,
`transaction(...)` and only the operations Album/Stats call: `insert(AlbumPage)`,
`update(AlbumEntity, AlbumPage, List<ArtistEntity>)`, `update(ArtistEntity, ArtistPage)`,
`update(AlbumEntity)`, `delete(AlbumEntity)`, `getArtistById(String)` (exact signatures to be
taken from `DatabaseDao`). Android: `MusicLibraryDatabase(musicDatabase)` in app, `CommonDao
by musicDatabase`, each write forwards to the same `MusicDatabase` function, `query {}` /
`transaction {}` forward to `MusicDatabase.query/transaction` (same executor, same error
logging). Hilt `@Singleton` provider. `DatabaseDao`, `MusicDatabase`, `MediaMetadata`
unchanged. Desktop implementation later (D10).

**D6 — `LibrarySync` + Playlists, AutoPlaylist ✅ written, staged (checkpoint
step-25-D6-librarysync-playlists.patch; not built).** User: step-24 desktopTest green
(6 tests: CommonDaoSort 1, DesktopModule 1, PersistPlayerStateSerial 2, DesktopSettings 2),
"skip the official release APK for now, move to the next one".
- Measured `SyncUtils` (1087 lines, `Context` + `MusicDatabase` + Timber, `@Singleton`):
  view models call 12 of its functions. Moving it is a big job, so same pattern as
  `LibraryDatabase`: shared `utils/LibrarySync.kt` with only the 5 functions these two
  view models call (`syncSavedPlaylists`, `syncLikedSongs`, `syncUploadedSongs`,
  `syncLikedSongsSuspend`, `syncUploadedSongsSuspend`; all return `Unit`, signatures from
  `SyncUtils`); app `utils/SyncUtilsLibrarySync.kt` forwards each call to the existing
  `SyncUtils` singleton; `AppModule.provideLibrarySync(syncUtils)`. `SyncUtils` unchanged.
- Blockers of the 5 `SyncUtils` users: Playlists and AutoPlaylist need nothing else (only
  `CommonDao` reads: `playlists`, `likedSongs`, `downloadedSongs`, `uploadedSongs`,
  `getSongsByIdsFlow`, `importedPlaylistSongs`; none of them in `DatabaseDao`).
  LocalPlaylist also needs `MediaMetadata`, Spotify import, `addSongToPlaylist`/
  `clearPlaylist`; Home needs the Media3 caches, `SimilarRecommendation`,
  `NetworkConnectivityObserver`, `speedDialDao`; Library needs `DownloadUtil`. Those stay.
- `d6c1-swap.ps1` extended: several screens per view model (`PlaylistsViewModel` is used by
  `AddToPlaylistDialog` and `AddToPlaylistDialogOnline`), screen call matched without the
  trailing comma, `SyncUtils` → `LibrarySync` with its own count check. Dry run, then apply.
- `git mv` of both view models; 2 Hilt subclasses. Resolve check 0; backlinks = comments.
- Count corrected: **17 view models in `:shared`** (13 at `8ce86a7`, + Album, Stats,
  Playlists, AutoPlaylist). `HiltSharedViewModels.kt` has 15 subclasses (Charts and Browse
  need none).

Builds for the user (cover steps 23–25): `.\gradlew.bat :shared:desktopTest`,
`.\gradlew.bat :app:assembleRelease --no-daemon`. Phone: Album, Stats (step-23 list); "Add to
playlist" from a song menu (local and online lists, sort order); Liked / Downloaded /
Uploaded auto playlists, pull to refresh on Liked and Uploaded (starts a sync).

**D6 — the 7 library view models ✅ written, staged (checkpoint
step-26-D6-library-viewmodels.patch; not built).** User: steps 23–25 desktopTest green (6/6),
skipped the release build again, "do both simultaneously" (D7 measurement + more view models)
then "continue".
- `viewmodels/LibraryViewModels.kt` (LibrarySongs, LibraryArtists, LibraryAlbums,
  LibraryPlaylists, ArtistSongs, LibraryMix, Library): new script
  `.planning/tools/d6-libraryviewmodels-swap.ps1` (dry run, then apply; checks: 6
  `@ApplicationContext context`, 9 `context.dataStore`, `context` used nowhere else, 6
  `MusicDatabase`, 6 `SyncUtils`, `downloadUtil` used nowhere, 7 class headers, 8 screens
  with exactly one `hiltViewModel()` each). `MusicDatabase` → `LibraryDatabase` (their
  `query {}` blocks only call `update(artist, artistPage)`, `update(album, albumPage,
  artists)`, `delete(album)`, all in `LibraryDatabase`); the 14 `CommonDao` reads are not in
  `DatabaseDao`; no full names in code. `git mv` to `:shared`.
- `LibrarySync` + `SyncUtilsLibrarySync`: 5 more functions (`syncLibrarySongs`,
  `syncArtistsSubscriptions`, `syncLikedAlbums`, `tryAutoSync`, `performFullSyncSuspend`;
  all `Unit`, signatures from `SyncUtils`).
- 7 Hilt subclasses. `HiltLibrarySongsViewModel` keeps the original, unused
  `downloadUtil: DownloadUtil` parameter so Hilt still creates the `DownloadUtil` singleton
  at the same moment as before (the shared class does not take it).
  (Script bug found and fixed: `$args` is a PowerShell automatic variable; the first
  generated subclasses had empty super calls; fixed by exact replacement, checked 7×1.)
- Resolve check 0; backlinks only comments. **24 view models in `:shared`** (18 files);
  21 − 7 = 14 left in app.

Builds for the user (cover steps 23–26): `.\gradlew.bat :shared:desktopTest` (6 tests),
`.\gradlew.bat :app:compileReleaseKotlin` at least (Android compile of the adapters, Hilt
subclasses and 13 screens), release APK before the phone test. Phone: Library tab (songs,
artists, albums, playlists, mix; each sort option; pull to refresh = sync), followed
artists, an artist's "all songs", plus the step-23 and step-25 lists.

**D7 measured (read-only, sub-agent report, 13 Dec):** `playback/PlayerConnection.kt`
871 lines (`PlayerConnection(context, binder, database, scope) : Player.Listener`), 61 files
use it, screens get it from `LocalPlayerConnection` (MainActivity). Most used:
`mediaMetadata` 34 files, `playQueue` 34, `isEffectivelyPlaying` 25, `togglePlayPause` 24,
`player` (raw ExoPlayer) **18**, `addToQueue` 13, `isPlaying` 10, `service` (raw
MusicService) **9**, `currentSong` 9, `playNext` 9. Public API leaks Media3/Android:
`ExoPlayer`, `MusicService`, `MediaItem`, `Timeline.Window`, `PlaybackException`, Int
`Player.STATE_*`/`REPEAT_MODE_*`, several `MutableStateFlow`s. `MusicService` 3769 lines;
`Queue` interface and its 7 implementations use `MediaItem`; `DownloadUtil` exposes Media3
`Download` (used in 22 files outside playback). Java-serialized: `PersistQueue`,
`MediaMetadata`. Next for D7: catalogue what the 18 `.player` and 9 `.service` call sites
do, then design a shared `PlayerController` interface with common types.

**D6 — ArtistViewModel ✅ written, staged (checkpoint step-27-D6-artist-viewmodel.patch; not
built; resolve/backlinks checks NOT run: both runs were interrupted with Ctrl+C).** User:
`:shared:desktopTest` 6/6 and `:app:compileReleaseKotlin` green for steps 23–26; "yes" to
moving more view models.
- New shared `utils/ArtistVideoLookup.kt`: `suspend fun animationUrl(song, artist): String?`.
  App `utils/ArtistVideoCanvasLookup.kt` returns
  `ArtistVideoCanvasProvider.getBySongArtist(song = song, artist = artist)?.preferredAnimationUrl`
  (the view model only ever read `preferredAnimationUrl`; `:artistvideo` unchanged);
  `AppModule.provideArtistVideoLookup()`.
- `d6c1-swap.ps1 -Names ArtistViewModel` (dry run, then apply): 6 settings reads, `CommonDao`
  (`artist`, `artistAlbumsPreview`, `artistSongsPreview`; not in `DatabaseDao`), Hilt lines,
  screen. Then by hand: import swap, new last constructor parameter
  `private val artistVideoLookup: ArtistVideoLookup`, and the call
  `val canvas = ArtistVideoCanvasProvider.getBySongArtist(...)` /
  `if (canvas?.preferredAnimationUrl != null) { _artistVideoUrl.value = canvas.preferredAnimationUrl`
  → `val animationUrl = artistVideoLookup.animationUrl(...)` / `if (animationUrl != null) {
  _artistVideoUrl.value = animationUrl` (same value; it was read twice before, once now).
  2 full-name `MediaMetadataResolver.` → `PageCache.`. `git mv`; Hilt subclass.
- **25 view models in `:shared`**, 13 left in app. User then ran: `shared-resolve-check.ps1` 0
  problems, `:shared:desktopTest` 6/6, `:app:compileReleaseKotlin` green.

**D6 — MoodAndGenresViewModel ✅ written, staged (checkpoint step-28-D6-moodandgenres.patch;
not built; resolve check 0).**
- It used `Context` exactly twice: `File(context.cacheDir, "mood_and_genres_cache.json")` and
  `NetworkConnectivityObserver(context).isCurrentlyConnected()`. New shared
  `utils/AppDirectories.kt` (`val cacheDir: File`) and `utils/ConnectivityCheck.kt`
  (`fun isCurrentlyConnected(): Boolean`; reusable by Home, LyricsMenu). App
  `utils/AndroidPlatformServices.kt`: `AndroidAppDirectories` (`get() = context.cacheDir`, read
  on every access as before), `AndroidConnectivityCheck` (creates a new
  `NetworkConnectivityObserver(context)` per check, exactly as before). `AppModule`:
  `provideConnectivityCheck`, `provideAppDirectories` (`@ApplicationContext`).
- **Existing leak, not changed:** `NetworkConnectivityObserver`'s constructor registers a
  network callback that this code never unregisters, so every check leaves one registered.
  Kept as-is (Rule 1); fix separately if the user wants.
- `org.json` stays: `compileOnly` in jvmSharedMain (Android's built-in copy), `implementation`
  on desktop (D2c decision).
- Edits by hand (exact replacements): imports, constructor → `(appDirectories, connectivity)`,
  the 2 call sites, Hilt lines, `open`. 2 screens (`ExploreScreen`, `MoodAndGenresScreen`),
  `git mv`, Hilt subclass. **26 view models in `:shared`** (20 files), 12 left in app.

**D6 — LibrarySearchViewModel ✅ written, staged (checkpoint step-29-D6-librarysearch.patch;
not built; resolve check 0).** User: phone test of steps 23–28 passed, committed `39370b8`;
then "both 1 and 2 simultaneously" (more view models + D7 catalogue).
- `LibraryDatabase` + `MusicLibraryDatabase`: 3 more functions, signatures from `DatabaseDao`:
  `update(artist: ArtistEntity)`, `update(song: SongEntity)`, `insert(album: AlbumEntity): Long`
  (its 4 `query {}` blocks: `update(artist, artistPage)`, `update(artist.copy(...))`,
  `update(album.album, albumPage, album.artists)`, `insert(AlbumEntity(...))` +
  `update(song.song.copy(...))`). Its 9 `CommonDao` reads are not in `DatabaseDao`.
- New shared `utils/MediaCache.kt` with the 3 `SimpleCache` members it uses, same names and
  types (`keys`, `isCached(key, position, length)`, `getCachedBytes(key, position, length)`),
  so the view model's cache code is unchanged. App `utils/SimpleCacheMediaCache.kt` forwards
  to a `SimpleCache`. The view model takes `playerCache: MediaCache, downloadCache: MediaCache`;
  `HiltLibrarySearchViewModel` still receives `@PlayerCache` / `@DownloadCache SimpleCache`
  (the same singletons) and wraps each in `SimpleCacheMediaCache`. No Hilt qualifier in
  `:shared`.
- `d6c1-swap.ps1 -Names LibrarySearchViewModel -DbType LibraryDatabase` (dry run, apply), then
  5 exact replacements (2 constructor params, 3 imports), `git mv`, subclass.
- **27 view models in `:shared`**, 11 left in app.

**D7 catalogue (read-only sub-agent, 13 Dec):** ~88 raw `playerConnection.player.*` sites in
~25 files, ~45 `playerConnection.service.*` sites in 11 files.
- player members: `currentPosition` 14 sites, `shuffleModeEnabled` 11, `duration` 10,
  `currentMediaItem` 6, `playWhenReady =` 4, `moveMediaItem` 4, `addListener` 4,
  `toggleRepeatMode()` (ext) 4, `seekTo` 5, `seekToNext`/`seekToPreviousMediaItem` 3+3,
  `seekToDefaultPosition` 3, `removeMediaItem` 3, `playbackParameters` 3 (PlayerMenu speed/
  pitch), `addMediaItem` 2, `setShuffleOrder(DefaultShuffleOrder)` 2, singles:
  `audioSessionId` (EqScreen), `currentTracks` (Player.kt), `currentTimeline` (Thumbnail).
- service members: `sleepTimer` 15 (Player.kt, Queue.kt), `castConnectionHandler` 5 files
  (~22 sites into its flows/commands), automix 12 (`automixItems`, `getAutomix`,
  `addToQueueAutomix`, `playNextAutomix`, `clearAutomix`), `playerVolume` 2,
  `preferredDeviceId`/`setPreferredAudioDevice` 4 (AudioDeviceBottomSheet), `playerCache`/
  `downloadCache` 2 (StorageSettings).
- Capability groups that are plain Kotlin: playback state, transport, modes (needs a common
  `RepeatMode`), queue (needs a common queue-item type instead of `MediaItem` /
  `Timeline.Window`), speed/pitch, volume/mute, sleep timer (+ clock), automix, cast *state*.
  Android-only: video (`MusicVideoEngine`, `CanvasArtworkPlayer` own ExoPlayers), EQ
  `audioSessionId`, audio devices, track formats, cache/download types.
- Hardest: `Thumbnail.kt` timeline walk (`getPreviousWindowIndex`/`getNextWindowIndex`),
  `setShuffleOrder` in `PlayerComponents.kt`/`Queue.kt`, remove/undo via
  `Timeline.Window.firstPeriodIndex`, raw `Player.Listener` (`MainActivity`, `Player.kt`),
  `castConnectionHandler` exposed whole, sleep timer mixing player time and wall clock.
- Easy first step: ~20 raw `player.*` sites can switch to existing `PlayerConnection`
  wrappers (`togglePlayPause`, `play`, `pause`, `seekTo`, `seekToNext`, `seekToPrevious`,
  `shuffleModeEnabled`/`repeatMode` flows) without any new API. **Caution:** that changes
  screen code (and `PlayerConnection.togglePlayPause()` adds a cast check that raw
  `player.togglePlayPause()` does not have), so each such switch needs the user's approval.

**D7 design proposal (awaiting user approval).** Goal: shared code (view models now, screens in
D9) can control and observe playback without Media3 types. Same approach as D6: a shared
interface, an Android adapter over the existing `PlayerConnection`, no change to
`MusicService` / `PlayerConnection` behavior.
- **D7a — common types + read/transport interface, no screen changes.** In `:shared`:
  `enum class RepeatMode { OFF, ONE, ALL }`, `enum class PlaybackStatus { IDLE, BUFFERING,
  READY, ENDED }`, and `interface PlayerController` with `StateFlow`s (`isPlaying`,
  `isEffectivelyPlaying`, `playbackStatus`, `repeatMode`, `shuffleEnabled`, `canSkipNext`,
  `canSkipPrevious`, `queueTitle`, `currentIndex`, `currentMediaId: String?`, `isMuted`),
  position getters (`currentPositionMs()`, `durationMs(): Long?` instead of `C.TIME_UNSET`),
  and commands (`play`, `pause`, `togglePlayPause`, `seekTo(ms)`, `seekToNext`,
  `seekToPrevious`, `setRepeatMode`, `setShuffleEnabled`, `setMuted`, `toggleMute`). App:
  `PlayerConnectionController(playerConnection)` maps `Player.REPEAT_MODE_*` /
  `Player.STATE_*` both ways and forwards each call to the `PlayerConnection` function or
  `player` member screens use today. Unit test for the mappings (desktopTest, pure Kotlin).
  Desktop: a no-op/fake controller until there is a desktop player.
- **D7b — queue item type**, needed for `playNext` / `addToQueue` / queue screens: a shared
  `QueueItem` (id, title, artists, album, thumbnail, duration) built from app's
  `MediaMetadata` by an adapter. `MediaMetadata` itself stays in app (Java serialization;
  pin its `serialVersionUID` against the R8 release output before it ever moves).
- **D7c — screens, one capability group per step, each its own approval** (screen code
  changes): the ~20 sites that already have a `PlayerConnection` wrapper first, then
  position/duration polling, then modes, queue edits, speed/pitch, sleep timer, automix.
  Cast, audio device, EQ session, video and downloads stay Android-only.
- **D7a ✅ written, staged (checkpoint step-30-D7a-playercontroller.patch; not built).** User:
  "lets do it". `shared/src/commonMain/.../playback/PlayerController.kt`: `PlayerRepeatMode`
  (named so it does not clash with Compose's `RepeatMode`, used in 3 app files),
  `PlaybackStatus`, `interface PlayerController` as proposed (all `StateFlow`s; `durationMs()`
  returns null for `C.TIME_UNSET`). `app/.../playback/PlayerConnectionController.kt`: forwards
  to `PlayerConnection` (`isPlaying`, `isEffectivelyPlaying`, `shuffleModeEnabled`,
  `canSkipNext/Previous`, `queueTitle`, `currentMediaItemIndex`, `isMuted`, `play`, `pause`,
  `togglePlayPause`, `seekTo`, `seekToNext`, `seekToPrevious`, `setMuted`, `toggleMute`), to
  `connection.player` for `currentPosition`, `duration`, `repeatMode =`,
  `shuffleModeEnabled =` (what screens call today); converts `Player.STATE_*` /
  `REPEAT_MODE_*` with `when` on the Media3 constants themselves (no copied numbers), and
  `mediaMetadata` → `id`. Converted flows use `stateIn(connection.scope, Eagerly, current)`.
  **Not used anywhere yet** (no instance is created), so the APK behaves exactly as before.
  Deviation from the proposal: no mapping unit test, because the mapping uses Media3
  constants and lives in app (no app unit tests run); a desktop fake comes with D10.
- **D7 — SuggestionsViewModel, first `PlayerController` user ✅ written, staged (checkpoint
  step-31-D7-suggestions.patch; not built; resolve check 0).** User skipped the step-29/30 build
  ("move with the next phase"), then "yes" to the 4-part plan.
  - `PlayerController` moved `commonMain` → `jvmSharedMain` (it now uses innertube's
    `SongItem`) and got `playYouTubeSong(song: SongItem)`; Android: exactly
    `connection.playQueue(YouTubeQueue(WatchEndpoint(videoId = song.id), song.toMediaMetadata()))`.
  - `PlayerConnectionController`: the 3 converted flows are now `by lazy`, so creating a
    controller per tap (TabNewsSuggestion) starts no coroutines.
  - New shared `logcatError(tag, message, throwable)` (`expect` in commonMain; Android
    `android.util.Log.e`, desktop stderr): keeps release-build logging identical (ChorusLog goes
    through Timber, which only logs in debug builds).
  - Script `.planning/tools/d7-suggestions-swap.ps1` (dry run, apply; 25 counted replacements +
    the 2 identical `playQueue(YouTubeQueue(...))` blocks): 8 `Log.e` → `logcatError`
    (4 view model, 4 `AppleMusicScraper`), Hilt lines removed (empty constructor, so
    `hiltViewModel()` uses the default factory like Charts; no subclass), `playTrack`/
    `playVideo` take `PlayerController?` and call `player?.playYouTubeSong(bestMatch)`,
    `navigateToArtist`/`navigateToAlbum` take `onArtistFound`/`onAlbumFound: (String) -> Unit`
    (still called inside `withContext(Dispatchers.Main)`). Screen `TabNewsSuggestion.kt` (4
    call sites + 3 imports): passes `playerConnection?.let(::PlayerConnectionController)` and
    `{ navController.navigateToArtist(it) }` / `{ navController.navigateToAlbum(it) }`.
  - `git mv` of `SuggestionsViewModel.kt` and `AppleMusicScraper.kt` (OkHttp and `org.json` are
    already available to `:shared`). **28 view models in `:shared`**, 10 left in app.
  - Phone: Search → news/suggestions tab: lists load (region setting), tap a track and a
    video (radio starts), tap an artist and an album (correct page opens).
- First consumer to prove D7a: `SuggestionsViewModel` (uses `PlayerConnection` and
  navigation; navigation part stays in its screen).

**D7b — measured, design awaiting user approval (14 Dec).**
Measured (read-only):
- `playNext` / `addToQueue`: 28 call sites in 14 files; every one builds a Media3 `MediaItem`
  with `toMediaItem()` from a `Song` (DB entity, shared), a `SongItem` (innertube, shared) or
  app's `MediaMetadata` (`extensions/MediaItemExt.kt`).
- `playQueue`: ~85 call sites in 34 files (script double-counts multi-line calls). Queue
  classes used: `ListQueue` ~46 (items almost always `songs.map { it.toMediaItem() }` or
  `{ it.song.toMediaItem() }`), `YouTubeQueue` ~29 + `YouTubeQueue.radio(x)` 9 (radio(song) is
  exactly `YouTubeQueue(WatchEndpoint(videoId = song.id), song)`), `LocalAlbumRadio` ~6
  (`AlbumWithSongs`, shared), `YouTubePlaylistQueue` 3, `YouTubeAlbumRadio` 2, `LocalMixQueue`.
- The queue classes themselves need Media3 `MediaItem` and app `MediaMetadata` → stay in app.
Design: no new item type is needed for **starting/enqueuing** playback, because callers'
inputs are already shared types. Add play requests to `PlayerController` (shared types in,
the Android adapter builds the same queue / `MediaItem` the callers build today):
- `playSongs(songs: List<Song>, startIndex: Int = 0, title: String? = null, positionMs: Long = 0)`
  → `playQueue(ListQueue(title, songs.map { it.toMediaItem() }, startIndex, positionMs))`
- `playYouTubeSong(song: SongItem)` (exists) also covers `YouTubeQueue.radio(item.toMediaMetadata())`
- `playAlbumRadio(album: AlbumWithSongs, startIndex: Int = 0)` → `LocalAlbumRadio`
- `playYouTubeAlbum(playlistId: String)` → `YouTubeAlbumRadio`
- `playYouTubePlaylist(playlistId, title?, initialSongs: List<SongItem>, continuation?, startIndex)`
  → `YouTubePlaylistQueue` (preloadItem from `initialSongs[startIndex].toMediaMetadata()` only if
  that is what the call sites pass; checked per site before use)
- `playNext(song: Song)`, `playNextSongs(songs: List<Song>)`, `addToQueue(song: Song)`,
  `addSongsToQueue(songs: List<Song>)`, and the same for `SongItem`
  (`playNextYouTube…`, `addYouTube…ToQueue`): distinct names because `List<Song>` and
  `List<SongItem>` overloads clash on the JVM, and `@JvmName` is not allowed on interface members.
- `MediaMetadata`-based calls (queue screen, player menus) stay Android until `MediaMetadata` is
  decided (Java serialization).
- **Reading** the queue (queue screen: `queueWindows` / `Timeline.Window`) is the part that
  needs a display type: a shared `QueueEntry(id, title, artists, album, thumbnailUrl,
  durationMs, explicit)` built from app's `MediaMetadata` by the adapter. Proposed as D7c,
  together with the first queue-reading consumer.
- Implementation step after approval: add the functions + adapter forwarders only (no caller
  changes, nothing uses them yet), like D7a. Callers switch later, view model / screen by
  view model / screen, each with its own approval.

**D8 — navigation: measured (read-only sub-agent + version check, 14 Dec), design awaiting
approval.**
- NavHost `ui/component/AppNavHost.kt` (called from MainActivity:1162), routes in
  `ui/screens/NavigationBuilder.kt`: **52 destinations** (51 `composable` + `dialog("equalizer")`),
  plain **string routes** (`album/{albumId}`, `artist/{artistId}`, `online_playlist/{playlistId}`,
  `search/{query}`, `youtube_browse/{browseId}?params={params}`,
  `artist/{artistId}/items?browseId={browseId}?params={params}` (odd `?..?..` form),
  10 `settings/...?highlightKey=` pages, ...). No nested graphs, no `navDeepLink` (deep links are
  Intent-based in `MainActivity.handleDeepLinkIntent`), global transitions in AppNavHost + 5
  per-route overrides; bottom sheets are not nav destinations.
- `navController: NavController` is a parameter in 76 files (no CompositionLocal); calls:
  `navigate(...)` 88 lines / 31 files, `navigateToArtist` 72 / 29, `navigateToAlbum` 64 / 28
  (`ui/utils/NavControllerExt.kt`: skip blank id, skip if already on top, popBackStack to an
  existing entry else navigate launchSingleTop), `navigateUp()` 20 / 16, `popBackStack` 5,
  `backToMain()` (`NavControllerUtils.kt`). Only result passing: the `"scrollToTop"` flag via
  `currentBackStackEntry.savedStateHandle` (2 setters, 7 readers). Bottom bar / search bar read
  the back stack in MainActivity.
- Arguments: view models (mostly already in `:shared`) read `SavedStateHandle` keys `albumId`,
  `artistId`, `browseId`, `params`, `query` (URL-decoded), `playlistId`, `playlist`, `top`.
  Search query encoding is inconsistent today: `URLEncoder` (space → `+`) in 6 places,
  `Uri.encode` (space → `%20`) in 3; decoding uses `URLDecoder`.
- Versions: `navigation-compose` is not declared; it comes in through
  `androidx.hilt:hilt-navigation-compose` 1.3.0 (unpinned). Compose 1.10.2, CMP 1.10.3.
  `hiltViewModel()` 93 calls / 47 files are tied to NavBackStackEntry scopes.
Proposed:
- **D8a (additive, like D7a):** shared `interface AppNavigator` in `commonMain`:
  `openAlbum(id)`, `openArtist(id)`, `openOnlinePlaylist(id)`, `openLocalPlaylist(id)`,
  `openSearch(query)`, `openBrowse(browseId)`, `openYouTubeBrowse(browseId, params)`,
  `openArtistItems(artistId, browseId, params)`, `openSettings(page, highlightKey)`,
  `navigate(route: String)` (escape hatch for the other routes while they are strings),
  `back()` (= `navigateUp()`), `backToMain()`, plus `scrollToTopRequests: SharedFlow<Unit>`
  later if a shared tab screen needs it. Android `NavControllerNavigator(navController)` in
  androidApp forwarding to the existing `navigateToAlbum` / `navigateToArtist` / `backToMain`
  extensions and the exact `navigate("...")` strings used today. `openSearch` keeps the
  majority encoding (`URLEncoder`, UTF-8); callers that use `Uri.encode` today keep their own
  call until the encoding is unified (separate, approved change). No caller changes.
- **D8b:** screens switch from `NavController` to `AppNavigator` when they move to `:shared`
  in D9 (one by one, each approved).
- **D8c (before D10 desktop UI):** decide the multiplatform navigation library
  (`org.jetbrains.androidx.navigation:navigation-compose`, string routes are supported), pin
  `navigation-compose` explicitly first so versions line up, then move the graph.

**Remaining 14 view models (sub-agent verdicts):** Artist (A: `CommonDao` + `DataStore` +
`PageCache` + a seam for `ArtistVideoCanvasProvider`), LocalSongs (B: scanner takes `Uri`),
MoodAndGenres (A/B: connectivity + cache dir, `org.json`), LibrarySearch (A/B: 3
`LibraryDatabase` writes + a Media3 cache-info interface), CachePlaylist / Home (B: cache
interface, Coil, connectivity, speed dial, `SimilarRecommendation`), LocalPlaylist /
LyricsMenu (B: `MediaMetadata`, Spotify import, lyrics), SpotifyImport (B), EQ ×2,
BackupRestore, Suggestions, AccountSettings (C: stay in app).

**Pinned PersistPlayerState serialVersionUID ✅ written, staged (checkpoint
step-24-pin-persistplayerstate-uid.patch; fix alone: fix-only-pin-persistplayerstate-uid.patch).**
- Value `-7921033973424997752L` = what Java computes for the class as shipped since D2
  (class unchanged since `94aeb5b`). Computed with JDK 21 `serialver` + kotlin-stdlib 2.3.10
  on 3 builds of `:shared` (android classes, desktop classes, AGP's bundled android classes):
  all equal. R8: `proguard-rules.pro` line 82 keeps `PersistPlayerState { *; }`, so the
  release class (and the new field) is unchanged by R8.
- Added `companion object { private const val serialVersionUID: Long = -7921033973424997752L }`
  (Kotlin puts it on the class as `private static final long serialVersionUID`).
- Effect: files saved by current installs keep loading; the ID can no longer change by
  accident. Files from before D2 were already unreadable since D2 (one-time, past).
- Test `shared/src/desktopTest/.../models/PersistPlayerStateSerialTest.kt`: ID equals the
  pinned value; write + read with ObjectOutputStream/ObjectInputStream gives an equal object.
- The explanation comment written above the field was removed from the file after saving
  (see open question in RESUME HERE); this section is the record.
- Not done: `PersistQueue` / `MediaMetadata` (still in app). `MediaMetadata` has no ProGuard
  keep rule, so its release ID must be measured on R8 output before it is ever moved.

**D6c2b ✅ written, staged (checkpoint step-23-D6c2b-librarydatabase.patch; not built).**
User approved the new design ("ok").
- New `shared/src/jvmSharedMain/.../db/LibraryDatabase.kt`: `interface LibraryDatabase :
  CommonDao` with `query`, `transaction`, `getArtistById(id: String): ArtistEntity?`,
  `insert(albumPage: AlbumPage)`, `update(album: AlbumEntity)`, `update(artist, artistPage)`,
  `update(album, albumPage, artists: List<ArtistEntity>? = emptyList())`,
  `delete(album: AlbumEntity)`: signatures copied from `DatabaseDao` (each exists once there).
- New `app/.../db/MusicLibraryDatabase.kt`: `CommonDao by database`; `query`/`transaction`
  call `MusicDatabase.query/transaction { block(this@MusicLibraryDatabase) }` (same
  executor, same Room transaction, same error logging); writes forward to the same
  `MusicDatabase` functions. `AppModule.provideLibraryDatabase(database: MusicDatabase)`.
- `d6c1-swap.ps1 -Names AlbumViewModel,StatsViewModel -DbType LibraryDatabase` (new `-DbType`
  option; dry run first): Album `MusicDatabase` → `LibraryDatabase`; Stats also `Context`
  (2 settings reads) → `DataStore`; Hilt lines removed, `open`; screens →
  `hiltViewModel<HiltX>()`. Album's 2 full-name `MediaMetadataResolver.` calls → `PageCache.`.
- Checked before: every `database.…` call in both files is in `CommonDao` or the 6 above;
  none of the `CommonDao` functions they call exists in `DatabaseDao` (no overload change);
  `CommonDao` has no `query`/`transaction`/`insert`/`update`/`delete`/`getArtistById`.
- Moved: `AlbumViewModel`, `StatsViewModel`, `constants/StatPeriod.kt` (`git mv`);
  `enum class OptionStats` copied unchanged from `StatsScreen.kt` into
  `shared/.../ui/screens/OptionStats.kt` (same package, so `ChipsRow`/`StatsScreen` imports
  unchanged). 2 Hilt subclasses added.
- `shared-resolve-check.ps1`: 0 problems. Backlinks: only comment mentions.
- Now **15 view models in `:shared`** (recounted from the files).

Builds for the user: `.\gradlew.bat :shared:compileKotlinDesktop`,
`.\gradlew.bat :app:assembleRelease --no-daemon`. Phone: open an album (new and already in
the library; description loads; pull to refresh), an album whose artist has no picture
(artist picture appears later), the Stats screen (every period chip, top artists/albums).

Proposal: **D6c2a** move the 11 dispatchers into `CommonDao`. **D6c2b** (own design): a
small shared interface for the write actions view models need (Android implementation =
today's blocking calls on `database.query {}`, so the same executor; desktop = suspend
writes in a desktop DAO). Idea to check first: Room allows blocking DAO
functions on Android and JVM targets, and `CommonDao` is in `jvmSharedMain` (Android +
desktop JVM only), so the blocking functions might move unchanged instead of being rewritten.

## Phone test for D6a + D6b (Rule 1 end-of-phase gate) — ✅ PASSED
User built the release APK and reported "working perfect" (Charts, Browse, YouTube browse,
artist items, Account, search, hide filters).

## Phone test for D4 + D5a (Rule 1 end-of-phase gate) — ✅ PASSED
User built the release APK, installed it over the existing app and reported everything
working as before (settings kept, library and playback normal).

## Phone test for D3 (Rule 1 end-of-phase gate) — ✅ PASSED

APK: `app/build/outputs/apk/release/app-release.apk` (copy: `.planning/apks/app-release-kmp-d3.apk`).
Method: back up in the current app → install new APK (uninstall first if Android reports a
signature conflict) → restore that backup → check library + song counts, playlist covers,
YouTube-synced playlist song removal, Spotify playlist sync, speed dial pin/unpin + home,
Stats screen, file sizes, search, playback, lyrics, settings after restart.
Result: user backed up in the old app, installed the D3 release APK, restored the backup:
"everything came back". App working on Android.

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
- Check `git diff --cached --stat` right before every `git commit`: the user also edits and
  stages files (e.g. removes comments), so the index can change between steps.
- `:app:compileReleaseKotlin` printed "[KOTLIN] [IC] Incremental compilation was attempted but
  failed ... FqNames can't be derived from DirtyData ... com.music.innertube.pages.MoodAndGenres"
  then "Falling back to non-incremental compilation" (step-29, after classes moved from app to
  :shared). A Kotlin incremental-compilation bug, not a code error; the build continues with a
  full compile. Fix used: stop the idle Kotlin compile daemon and delete
  `app\build\kotlin\compileReleaseKotlin` (build output only), then build again.
- Before moving any class that implements `java.io.Serializable`, check whether it is written
  to disk (`ObjectOutputStream`). Moving it out of `app` changes its computed
  `serialVersionUID` (Compose compiler adds `$stable` in `app`, not in `:shared`), so old
  saved files stop loading. Pin the ID first (D6c2b).
- Function closure checks must include every symbol a moved body uses, not only DAO calls:
  run `shared-resolve-check.ps1` on a dry-run copy before applying (D6c2b).
- PowerShell variable names are case-insensitive (`$d` is `$D`).
- Import-based checks are not enough: app code often writes full names inline
  (`pushkar.chorus.music.ui.utils.MediaMetadataResolver.x()`), and imports can point to other
  modules (`:artistvideo`). Run `shared-resolve-check.ps1` before asking for a build (D6c1).
- Ask for a build after each step. Steps 17 and 18 were stacked without a build, and the
  failure came out of both together.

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
