# Chorus-Music — KMP Migration Plan

> **Read `PROGRESS.md` → "RESUME HERE" first.** That file is the current state and wins if
> anything here disagrees. The two files are linked: the D0–D10 table below has a status
> column pointing to the matching PROGRESS.md section, and PROGRESS.md's "RESUME HERE" lists
> both documents. When a step changes the plan, update both. This file holds the rules (below) and the plan. The older sections
> further down (Group A/B lists, per-module branches, "Phase 2 conversion steps") describe the
> early phases and are partly historical: work now happens on `main`, staged only, one step
> at a time, with `jvm("desktop")` targets (not `jvm()`), and `:shared` holds moved app code.
>
> **Desktop App:** Target is a **KMP Compose Desktop** thin shell (`:desktopApp`) that shares **both UI and backend** via `:shared` (`desktopApp/` is not currently on disk).


## The Strict Rules

> **Rule 1 — Never break Android.** (amended, approved by the user)
> `app` may change only by moving code into `:shared` and updating imports. Android
> behavior must stay identical. The Android build must pass after every step, and the
> app is tested on a device at the end of each phase.
>
> **Allowed boundary fixes** (approved by the user): compile fixes that the module
> boundary forces, as long as behavior is unchanged:
> - copy a property into a local `val` where Kotlin can no longer smart-cast it
>   ("Smart cast ... is impossible, because ... declared in different module")
> - change `internal` to `public` on a moved declaration that `app` still uses
> Every such edit is listed in PROGRESS.md.

> **Rule 2 — Nothing goes to GitHub until it actually works.**
> Do not push any KMP migration branch to `origin`. No `git push`, no PR, no remote
> branch. All work stays local only. The trigger for pushing is not "the phase is done"
> but "it works" — meaning the Android app builds, runs on a device, and behaves
> correctly after the change. Only after that manual confirmation is a push to GitHub
> allowed. This applies to all agents and tools working on this project.

> **Rule 3 — No local commits until it works.**
> Do not run `git commit` on any KMP migration change. Keep all changes in the
> staging area only (`git add`). This way every stage change is visible and
> comparable with `git diff --staged` at any point, without any commit history
> being created. A commit — local or remote — only happens after the Android app
> is confirmed working on a device. Only after that is a push to GitHub allowed.

> **Rule 4 — Clean room.**
> Never copy GPL-3.0 code into Chorus. Metrolist is GPL-3.0. It may be studied for
> module layout and library choices only. All Chorus code is written from scratch.

> **Rule 5 — Patch checkpoints.** (approved by the user, keeps Rule 3)
> After each verified step, save the full staged diff:
> `git diff --staged --binary --output=.planning/patches/step-NN-<name>.patch`
> (`--output` keeps the file UTF-8; PowerShell `>` would write UTF-16.)
> `.planning/patches/` is listed in `.git/info/exclude`, so patches are never staged.
> Each patch is cumulative from `main`. To return to step NN: unstage everything,
> then `git apply --index .planning/patches/step-NN-<name>.patch` (ask the user first).

> **Rule 6 — Share logic & building blocks, adapt UX per platform family.** (approved 2026-12-27)
> Share backend, ViewModels, state, navigation contracts, design tokens, and reusable
> content/component composables in `:shared` — **never** force a phone shell onto Desktop
> or GUI assumptions onto Terminal. Each platform family keeps its own native feel:
> - Gate OS-only features behind capability flags (e.g., `supportsSystemLockscreen`,
>   `supportsHomeWidgets`, `supportsSystemSpatializer`,
>   `supportsPullToRefresh`, `supportsHaptics`, `supportsTopBarHaze`).
> - **Top bar Haze (`TopBarHazeOverlay`):** Skiko/Desktop renders `Haze` fine technically,
>   but mobile `statusBarTop + AppBarHeight` progressive fade-blur assumes a phone status bar
>   and edge-to-edge scrolling under transparent system bars. Keep it Android/mobile-default
>   and opt-in/adapted on Desktop (solid/translucent header or subtle hairline divider).
> - **Lock Screen / AOD / Ambient:** Share the visual UI (`LockscreenClock`,
>   `LockscreenFonts`, `LockscreenAodOverlay`, `LockscreenPlayer`, `AmbientModeScreen`,
>   `AmbientGlowBackground`). Keep OS lockscreen/keyguard/biometric hooks mobile-only, and
>   expose the shared UI on Desktop as a **Fullscreen Ambient / StandBy Mode** (hotkey / idle
>   timer / optional OLED burn-in shift) or always-on-top mini overlay.
>
> | Platform family | Targets | Distinct UX & OS-specific features |
> |---|---|---|
> | **Mobile** | Android (`:androidApp`) & future iOS (`iosApp/`) | Bottom bar + floating `MiniPlayer`, pull-to-refresh, swipe/long-press menus, bottom sheets, haptics, progressive top-bar haze (`TopBarHazeOverlay`). OS media/audio: Media3 (Android) / AVFoundation (iOS), Android Auto / CarPlay, notifications, becoming-noisy/headset disconnect, AudioFocus / `AVAudioSession`, call interruptions, battery-optimization/background rules. OS surfaces (both): app shortcuts, Share-sheet, rotation lock, dynamic/system colors, IME/safe-area insets, metered/Wi-Fi-only downloads. **Android-only (explicitly excluded from iOS):** Lock Screen AOD / keyguard overlay (`LockscreenActivity`, `LockscreenPlayerManager`, and `LockscreenBiometricHelper` — note: Chorus has **no biometric authentication**, this helper only detects sensor type for the Android lock screen), **home screen widgets (`widget/`, explicitly not planned for iOS)**, Quick Settings tile, APK updater (`chorusmusic/updater`), WorkManager, `ucrop`, Android `Palette`, `SystemSpatializerInfo`, `Spatial360AudioProcessor`, `GpuStartupWarmup`, `FailsafeCacheHandler`, `smoothCorner`, `lottie-compose`. |
> | **Desktop** | Windows, macOS, Linux (`:desktopApp`) | Persistent **sidebar rail** + full-width **bottom playback bar**, centered modals / popovers / side drawers, hover states, **right-click context menus**, explicit refresh button / `Ctrl+R` / `F5`. Windowing & OS: custom/frameless title bar, window size/position persistence, multi-window / detachable lyrics or queue, minimize/close-to-tray, launch at startup, global/local hotkeys, drag-and-drop audio/playlist/backup files, scroll-wheel volume & seek. Audio & files: `mpv` (via `PlayerController`), output device selector, per-app volume, local folder watching, direct filesystem paths & *Open in Explorer/Finder*. Extras: native Discord Rich Presence, SMTC (Windows) / Now Playing (macOS) / MPRIS (Linux), Fullscreen Ambient / AOD / StandBy idle mode (+ OLED burn-in shift & always-on-top mini window), `jpackage` installers (MSI/DMG/AppImage). |
> | **Terminal** | Windows, macOS, Linux (`:tuiApp`) | One-shot CLI commands (`search`, `play`, `pause`, `next`), scriptable JSON/plain stdout + exit codes. Pane-based TUI (search/queue/synced lyrics/library), Vim-style keys (`j/k`, `/`, `q`, `Space`), adaptive ANSI colors & ASCII/Unicode art, UTF-8 console setup (esp. Windows). Headless/SSH/`tmux` friendly, zero Compose/Skiko/GPU overhead, local socket/IPC status export (e.g., `waybar`/`polybar`/prompt), plain config (`~/.config/chorus/`), clear `mpv`-missing error. |

This means:
- You can stop the migration at any point and still have a fully working Android app.
- Nothing is ever deleted from existing code — only new things are added alongside it.
- Each phase is independently reversible. If something breaks, one file reverts it.
- Every phase runs on its own local git branch. `main` on GitHub is never touched until done.
- All changes stay staged (`git add`) only — no local commits, no pushes, until it works.

---

## Escape Hatch (Rollback) for Any Module

If a converted module breaks anything, the rollback is:

1. Change the plugin back to `id("com.android.library")` in that module's `build.gradle.kts`.
2. Move `src/commonMain/kotlin` back to `src/main/kotlin`.
3. Done — the Android app works again.

No other file in the project changes. Each module is independently reversible in under
5 minutes. This applies to every module converted in Phase 2.

---

## Module Classification

> These groups were verified by scanning every source file for `android.*` and
> `androidx.*` imports — not just build file plugins. Trust the scan, not assumptions.

### Group A — Safe to convert (zero Android API usage, confirmed by source scan)

| Module | Notes |
|---|---|
| `innertube` | No Android imports. Uses NewPipeExtractor (JVM-compatible, see caveat below) |
| `kugou` | Clean |
| `lrclib` | Clean |
| `betterlyrics` | Clean |
| `simpmusic` | Clean |
| `youlyplus` | Clean |
| `canvas` | Already `kotlin("jvm")`, not Android |
| `unison` | Already `kotlin("jvm")`, not Android |

**NewPipeExtractor caveat (`innertube`):** The library itself is pure JVM and can go in
`commonMain`. However it requires a `Downloader` implementation injected at startup.
The `app` currently provides this. When adding desktop/iOS targets in Phase 3, each
platform will need its own `Downloader`. This is one extra step in Phase 3 — not a
blocker for Phase 2.

### Group B — Android-only, convert only after Group A is fully stable

| Module | Reason |
|---|---|
| `paxsenixlyrics` | Uses `android.content.Context` — calls `context.packageManager.getPackageInfo()` to read the app version name. Must be refactored before it can go to `commonMain`. |
| `artistvideo` | Uses Compose UI + Media3 |
| `chorusmusiccanvas` | Uses Compose |
| `applecanvas` | Uses Compose |

> **Note on `paxsenixlyrics`:** It was originally listed as Group A because its build
> file looks clean (Ktor only). The source scan caught the hidden `Context` usage.
> This is exactly why you scan source files, not just build files.

### Group C — The Android app

| Module | Reason |
|---|---|
| `app` | Hilt, Media3, Compose, everything Android. Changes only under amended Rule 1: code moves into `:shared`, behavior stays identical. Ends as a thin Android shell. |

---

## Phase 1 — Infrastructure (zero code changes, zero risk)

**Branch:** `chore/kmp-infrastructure`

**Goal:** Add KMP tooling to the project without touching any existing module.

Steps:
1. Add the `kotlin.multiplatform` plugin alias to `libs.versions.toml` (additive only).
2. Add a `multiplatform-library.gradle.kts` convention script in `gradle/` for reuse
   across Group A modules.
3. Verify the Android app still builds: `./gradlew :androidApp:assembleDebug`.
4. Merge to `main` only after the build passes.

**What changes:** Only `libs.versions.toml` and one new convention file.
**What doesn't change:** Every existing module, every existing source file, the app.
**Rollback:** Delete the two added files. Done.

---

## Phase 2 — Convert Group A modules one at a time

**Branch:** One branch per module, e.g. `kmp/innertube`, `kmp/kugou`, etc.
Never convert two modules on the same branch. If one breaks, it stays isolated.

**Goal:** Each Group A module becomes a KMP library. The `app` module's
`implementation(project(":innertube"))` lines do not change — Gradle resolves
the Android artifact from a KMP module transparently.

### Conversion steps for each module

1. In `build.gradle.kts`, replace:
   ```kotlin
   id("com.android.library")
   ```
   with:
   ```kotlin
   alias(libs.plugins.kotlin.multiplatform)
   alias(libs.plugins.android.kotlin.multiplatform.library)
   ```

2. Add target declarations inside `kotlin {}`:
   ```kotlin
   kotlin {
       android { ... }
       jvm("desktop")
       // iosArm64() and iosSimulatorArm64() added only in Phase 3
   }
   ```

3. Move source files:
   - `src/main/kotlin/` → `src/commonMain/kotlin/`

4. Split Ktor engine dependency:
   - Keep `ktor-client-core` in `commonMain`
   - Move `ktor-client-okhttp` to `androidMain`

5. Run `./gradlew :androidApp:assembleDebug` after each module. If it passes, merge that
   branch to `main` and start the next module on a fresh branch. If it fails, do
   not touch any other file — apply the rollback and investigate on that branch only.

### Recommended conversion order

1. `canvas` *(already `kotlin("jvm")`, lowest friction — good first test)*
2. `unison` *(same)*
3. `kugou`
4. `lrclib`
5. `betterlyrics`
6. `simpmusic`
7. `youlyplus`
8. `innertube` *(last among clean modules — largest, most files)*

> `paxsenixlyrics` is **not** in this list. It moves to Group B and waits for
> Phase 3 after the `Context` dependency is refactored out.

**Checkpoint after each module:** Android app builds and runs on a device or emulator.
If it doesn't, stop completely and revert before touching anything else.

---

## Phase 3 — Refactor Group B + desktop first, then terminal, then iOS

**Branch:** `main` (user's choice). Work is staged only; one commit per passed phone test.
Current commit and state: `PROGRESS.md` → "RESUME HERE".

**Goal:** One shared Chorus app on desktop, then a terminal frontend, then iOS.

### Order (decided by the user)

1. **Desktop** — one shared app (steps D0–D10 below)
2. **Terminal** — `tuiApp/`, after desktop
3. **iOS** — on hold, last. No iOS work until desktop and terminal are done.

### Platform targets (done)

The 8 converted modules have `jvm("desktop")`, `iosArm64()`, `iosSimulatorArm64()`.
The iOS targets are declared only. They cannot compile on Windows.

### Desktop: one shared app (Metrolist-style architecture, written from scratch)

Target layout, modeled on how Metrolist is organized (structure only, Rule 4):

- `:shared` — KMP module with `commonMain`, `androidMain`, `desktopMain`
  (later `iosMain`). Holds database, settings, view models, player logic, screens.
- `:androidApp` (was `:app`, renamed in step-33) — becomes a thin Android shell: `MusicService` + Media3, media session,
  notifications, widgets, lock screen, equalizer, FFmpeg export, WorkManager.
- `:desktopApp` — thin desktop shell: window, desktop player backend, Koin start.

| Step | What | Library / approach | Touches `app` | Status (details in PROGRESS.md) |
|---|---|---|---|---|
| D0 | Align Compose Multiplatform with Android's Compose & Material3 | CMP `1.13.0`, `composeMultiplatformMaterial3` `1.13.0` (aligned from `1.10.0-alpha05` in Step 1) | No | ✅ aligned (build check pending) |
| D1 | Create empty `:shared` module (android + desktop targets) | `com.android.kotlin.multiplatform.library` + KMP | No | ✅ committed (`94aeb5b`) |
| D2 | Move models, constants, clean utils | plain moves | Yes | ✅ committed (`94aeb5b`), section "D2 details" |
| D3 | Database | Room multiplatform. As built: entities + `CommonDao` (Flow/suspend) in `:shared`; Android `InternalDatabase` + migrations + blocking `DatabaseDao` stay in `app`; separate `DesktopDatabase` v1 | Yes | ✅ committed (`c17a1c9`), section "D3" |
| D4 | Preferences | multiplatform DataStore. As built: keys + read helpers shared; Android keeps its one `Context.dataStore`; desktop store `~/.chorus/settings.preferences_pb` | Yes | ✅ committed (`f27c317`), section "D4" |
| D5 | Dependency injection | As built: Koin on desktop/TUI only (D5a); Android keeps Hilt, shared classes use plain constructors. **Note (2026-12-27):** `pushkar.chorus.music.di.desktopModule` is currently missing from `shared/src/jvmMain/` (still imported by `tuiApp`) and will be restored in Step 2. | Yes | 🔶 needs `desktopModule()` in `jvmMain` (Step 2) |
| D6 | ViewModels | multiplatform `androidx.lifecycle` ViewModel; Android builds shared VMs through empty `@HiltViewModel` subclasses in `app` | Yes | 🔶 28 of 38 VMs shared (`f738b23`); 12 left need bigger seams; sections "D6", "D6c", "D6c2" |
| D7 | Player | common player interface in `shared`; Media3 implementation stays in `app`; desktop implementation in `desktopMain` (mpv vs FFmpeg, decided once, reused by terminal) | Yes | 🔶 D7a–D7c committed (`85188c5`). **Staged (step-73):** `DesktopPlayerController` in `desktopMain`, registered in `DesktopModule` |
| D8 | Navigation | multiplatform navigation-compose (closest to what `app` uses) | Yes | 🔶 D8a staged (step-37: shared `AppNavigator`, Android adapter over NavController); D8c library choice before D10 |
| D9 | Screens | move one feature at a time; `android.*` calls go behind `expect`/`actual` | Yes | 🔶 Prerequisites + first components/screens (`Dimensions`, shimmer, `NavigationTitle`, `TopBarHazeOverlay`, `AppTopBarTitle`, `TopBarIconButton`, `Menu`, `BottomSheetMenu`, `AppLocals`) committed (`d6e4830`). **Staged (steps 55–63):** `MoodAndGenresScreen`, `NewReleaseScreen`, `GridItem`, `ListItem`, `ItemIcons`, `PlayingIndicator`, `OverlayButtons`, `EmptyPlaceholder`. Full detail: PROGRESS.md → "RESUME HERE" |
| D10 | Desktop renders the shared UI | Thin Compose Desktop `:desktopApp` shell sharing both UI and backend from `:shared` (replaces older Tauri + Svelte note) | No | ⬜ Not on disk yet — scaffold `:desktopApp` + `PlayerController` impl in `jvmMain` |

Rules for every step (full checklist: PROGRESS.md → "RESUME HERE" → "How every step is
done"): pre-check, move by `git mv` or script, run `shared-backlinks-check.ps1` and
`shared-resolve-check.ps1`, stage, save a patch checkpoint, update PROGRESS.md. The user runs
the builds: `.\gradlew.bat :shared:compileKotlinDesktop` (or `:shared:desktopTest`) and
`.\gradlew.bat :androidApp:assembleRelease --no-daemon` (no debug builds). Phone test before every
commit.

**Material3 version question (decide before D9):** Android uses Material3
1.5.0-alpha18. CMP 1.10.3 ships Material3 1.5.0-alpha08, so shared screens can only
use APIs present in alpha08. CMP 1.12.x ships 1.5.0-alpha22 but raises Android's
Compose from 1.10 to 1.12. Pick one with a device test.

**Stays Android-only:** widgets, notifications, lock screen, media session /
Android Auto, equalizer, FFmpeg audio export, WorkManager jobs. Desktop gets its own
equivalents later or goes without.

**NewPipeExtractor:** a JVM `Downloader` already exists in `innertube`
(`NewPipeDownloaderImpl`). Verify it works on desktop before writing a new one.

### Terminal: `tuiApp/` (after desktop; empty module created in step-32)

A plain `kotlin("jvm")` application, main class under `pushkar.chorus.music.tui`.
No Compose, no dependency on `:app`.

**Reuses:** `innertube` (search, browse, stream URLs) and the lyrics modules
(`lrclib`, `kugou`, `betterlyrics`, `simpmusic`, `youlyplus`) through their desktop
targets. After desktop step D7 it can also reuse the shared player interface and
desktop player backend, and the shared database if wanted.

**What it looks like:**
```
$ chorus search "Bohemian Rhapsody"
  1. Bohemian Rhapsody — Queen            5:54
  2. Bohemian Rhapsody (Live Aid) — Queen 6:01

$ chorus play 1
  ♪  Bohemian Rhapsody — Queen
  ████████████░░░░░░  2:34 / 5:54  [p]ause  [n]ext  [q]uit
```

**Build order:**
1. CLI/REPL MVP: search, play, pause, next/previous, seek, queue
2. Synced lyrics printed against playback position
3. Full-screen TUI with search / queue / lyrics panes

**Libraries to evaluate:** picocli (commands), Mordant (colors, tables, progress),
Lanterna (full-screen TUI).

**Config:** JSON file (for example `~/.config/chorus/`) for YouTube cookie, proxy and
player binary path.

**Distribution:** Gradle application distribution or fat jar; needs JRE 21 (and mpv
on `PATH` if mpv is chosen). Must work on Windows, not only Linux.

**How to add it:** create `tuiApp/`, add `":tuiApp"` to
`settings.gradle.kts`, depend on `:innertube` and the lyrics modules. No changes to
existing modules.

### iOS (on hold, last)

- Kotlin Apple targets and the `Shared` framework build only on macOS.
- The iOS Simulator exists only in Xcode on macOS.
- `xtool` builds and sideloads the Swift app to a physical iPhone from Windows/WSL.
  It cannot build the Kotlin framework.
- When iOS starts: rented cloud Mac (best), GitHub Actions macOS runner (needs user
  approval, Rule 2), or own a Mac/iPhone. Player backend: AVFoundation in `iosMain`.

### Fix `paxsenixlyrics` (when needed)

`Context` is only used to read the app version name. Replace `init(context: Context)`
with `init(appVersion: String)`; `app` passes `BuildConfig.VERSION_NAME`.

### Group B UI modules (artistvideo, chorusmusiccanvas, applecanvas)
Convert these last, after the iOS and desktop player backends are proven stable.
These require Compose Multiplatform and cannot share Media3.

---

## Pre-Flight Checklist Before Starting Each Module

Before starting conversion on any module:
- [ ] You are on a fresh branch named `kmp/<module-name>`.
- [ ] `./gradlew :androidApp:assembleDebug` passes on this branch before you change anything.
- [ ] A quick grep confirms zero `import android.` or `import androidx.` in the
      module's `src/main/kotlin/` directory (do not rely on the classification above
      without re-checking if time has passed).
- [ ] You know the rollback: revert `build.gradle.kts`, move `commonMain` back to
      `main`. Two steps, under 5 minutes.

Before starting Phase 3:
- [ ] All Group A modules are converted and their branches merged to `main`.
- [ ] The Android app has been tested on a real device after all Phase 2 merges.
- [ ] You are on a separate `kmp/platform-targets` branch.

---

## What "Revert Everything to Android-Only" Looks Like

At any point, to fully go back to a pure Android project:

1. For each converted module: change plugin back to `id("com.android.library")`,
   move `src/commonMain/kotlin/` back to `src/main/kotlin/`.
2. Remove the convention script added in Phase 1.
3. Remove the KMP plugin alias from `libs.versions.toml`.
4. Run `./gradlew :androidApp:assembleDebug`. It will pass.

No app logic is ever lost. No feature is ever removed. The migration is purely
structural at the module level.

---

## Known Risks and How They Are Contained

| Risk | How it is contained |
|---|---|
| A module has hidden Android API usage not visible in the build file | Source scan before every conversion. The `paxsenixlyrics` case proved this is necessary. |
| A KMP plugin version conflicts with the existing Android plugin versions | Phase 1 is purely additive. The convention script is tested in isolation before any module uses it. |
| Configuration cache breaks after a module change | The user runs `.\gradlew.bat :androidApp:assembleRelease --no-daemon` as the verification step after every step. |
| Moving a `java.io.Serializable` class out of `app` changes its computed `serialVersionUID` (Compose compiler adds `$stable` in `app` only), so saved files (queue, player state) stop loading | Check for `ObjectOutputStream` use first; pin `serialVersionUID` to the current release value before moving. Details: PROGRESS.md → D6c section, "Java serialization". |
| A moved file calls app code by full name (`pushkar.chorus.music.ui.utils.X.f()`) or imports another Android-only module | `shared-resolve-check.ps1` after every move (found in D6c1). |
| Two modules converted at once create a compound failure that is hard to debug | One module per branch, always. Never combine. |
| Phase 3 iOS/desktop work destabilizes the Android build | Phase 3 runs on its own branch. `main` never receives Phase 3 work until Android is confirmed passing. |
| JVM-only reality inside `innertube` `commonMain` (imports `java.*`/OkHttp in `SharedHttpClient`, `NewPipeDownloaderImpl`) | JVM (`desktopApp`, `tuiApp`) is the proven path. Treat iOS targets as unverified until `compileKotlinIosArm64` passes; move JVM-only code to `jvmMain` when iOS work actually starts. |
| mpv (if chosen) is an external runtime dependency for desktop/terminal | Decide mpv vs FFmpeg (Bytedeco) once for both JVM frontends at Part B start; check binary presence at startup with a clear error; keep the path in config. |
| A third frontend (terminal) increases maintenance surface | Terminal reuses Group A modules unchanged and shares the JVM player backend with `desktopApp/`; it adds a frontend only, no new shared-module targets. |
| Migration work accidentally pushed to GitHub before it is ready | **Rule 2 above.** No `git push` of any KMP branch under any circumstance until it works — Android app builds and runs correctly on a device, confirmed by you manually. |
| Local commits pollute history before the work is proven | **Rule 3 above.** Use only `git add`. No `git commit` until it works. Use `git diff --staged` to review what has changed at any point. |
| Moving the database to `shared` loses existing user data | Keep the same database file name, schema version and migrations. Device check: library, playlists and history still present after update. |
| A newer Compose Multiplatform silently upgrades Android's Compose | Only `desktopApp` applies the CMP plugin until D1. Before D9, decide the CMP version on purpose and device-test. |
| Copying GPL-3.0 code from Metrolist | Rule 4. Study structure only; write all Chorus code from scratch. |
| Terminal app accidentally introduces Android or Compose dependencies | `tuiApp/` uses `kotlin("jvm")` only — no Android, no Compose. Verify with a source scan before adding any dependency. |
