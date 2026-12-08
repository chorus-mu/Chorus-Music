# CHORUS-MUSIC — Verification & Test Report

## 1. Build Verification
- **Command Executed:** `.\gradlew.bat :app:compileReleaseKotlin --no-daemon`
- **Result:** `BUILD SUCCESSFUL in 4m 58s` (exit code `0`, 118 actionable tasks: 2 executed, 116 up-to-date)
- **Compiler Warnings:** `0` warnings, `0` errors in Kotlin compilation.
- **Note:** Full APK packaging (`assembleRelease` / `assembleDebug`) and on-device ADB instrumentation/profiling were not run in this session; runtime visual & endurance checks below are structured for immediate verification on the target **CMF Phone 1 (`Nothing A015`, Android 16 / SDK 36, 120 Hz)**.

---

## 2. Verification Status by Issue

| Category | Status | What Was Verified | What Requires Device Verification |
|---|---|---|---|
| **Crashes & Lifecycle** | Implemented & compile-verified | `MainActivity` `isServiceBound` + `playerConnection?.dispose()`, `MusicService.scope` job cancellation, `SponsorBlockRepository` `ConcurrentHashMap` + `.use`, `NeuralVocalAligner` `sessionLock` + `conn.disconnect()`, `MusicService`/`SyncedLyricsView` seek bounds | Prolonged background/notification pause-resume & rapid Lyrics/Queue navigation |
| **UI Transitions** | Implemented & compile-verified | `BottomSheet` warm `!state.isDismissed` mount + smooth corner radius, `AppBottomBar` `graphicsLayer` translation/alpha, `MainActivity` synchronized `TopBarAccountButton` | 120 Hz frame pacing & visual sync during expand/collapse from Home/Library |
| **Library UI & Haze** | Implemented & compile-verified | `Type.kt` complete tokens, `NavigationTitle` in `LibraryMixScreen` & `LibraryPlaylistsScreen`, `LocalPlaylistScreen` `headlineMedium`, `LocalSongScreen` background color, `AppTopBar` `FOOT_FADE_START = 0.72f` | Side-by-side visual scroll comparison against Home & Explore |
| **Audio/Video Sync** | Implemented & compile-verified | `MusicVideoEngine` `STATE_BUFFERING` skip, `STATE_READY` sync trigger, `_frameOn` preservation on surface swap, `PlayerConnection.switchToAudioOnly` switching indicator | Repeated Audio <-> Video switching while playing, paused, buffering, and after seek |
| **Live Canvas Quality & Persistence** | Implemented & compile-verified | `CanvasArtworkPlayer` 60fps / 8 Mbps caps, `BottomSheet` persistent mount across collapse/expand | Visual clarity vs still artwork & continuity across MiniPlayer/FullPlayer/AlbumScreen |
| **Full-Screen Cover Art Live Canvas** | Implemented & compile-verified | `Player.kt` `defaultHeroMode` renders `CanvasArtworkPlayer` from `CanvasArtworkPlaybackCache` over `AsyncImage` fallback | Full-screen cover art live canvas playback & track switching |
| **Background Art Integration** | Implemented & compile-verified | `DefaultPlayerBackdrop` accepts `canvasFrame` and forwards `liveCanvasFrame` to `rememberArtworkMeshPalette` | Color reactivity on bright/dark/live tracks |
| **Lockscreen & MediaSession** | Implemented & compile-verified | `CoilBitmapLoader` uses `uri.toString()` (activating `ArtworkQualityInterceptor`), adds `MediaMetadataRetriever` fallback, and drops the 64x64 transparent bitmap | SystemUI lockscreen card palette & local-track artwork rendering |

---

## 3. Mandatory Manual Testing Checklist (CMF Phone 1 / Android 16 / 120 Hz)

### A. Stability, Lifecycle & SponsorBlock
1. Start playback of a track, open **Lyrics**, switch to **Queue**, return to player, collapse to **MiniPlayer**, and background the app.
2. Pause and resume from the **Android Notification** twice, skip next/previous, then reopen Chorus-Music.
3. Repeat with **SponsorBlock** enabled (`Settings -> Content -> SponsorBlock`) and with **Video mode** enabled.
   - *Expected:* Zero crashes, no duplicate audio/video playback, no frozen seekbar.

### B. Transitions & TopBar Sync
1. From **Home**, **Explore**, and **Library**, expand **MiniPlayer -> Full Player** and swipe/tap to collapse **Full Player -> MiniPlayer**.
   - *Expected:* Continuous corner-radius morph, bottom navigation bar slides cleanly via GPU translation, and top-right account icon fades/scales synchronously with the collapsing sheet.

### C. Library Typography & Haze
1. Open **Library -> Playlists** and **Local Playlist**, then compare against **Home**.
   - *Expected:* Section titles match `Home` (`NavigationTitle` primary accent + consistent spacing), playlist titles match online playlists (`headlineMedium`), and top-bar haze responds smoothly as soon as content scrolls under `AppTopBar`.

### D. Audio/Video, Live Canvas, Full-Screen Cover Art & Backdrop
1. Play a track with **Canvas** enabled; verify sharp playback in card mode, enable **Full-Screen Cover Art**, minimize to **MiniPlayer**, and expand back.
2. Switch **Audio -> Video** and **Video -> Audio** mid-track and enter landscape fullscreen.
   - *Expected:* Live canvas remains crisp, persists across minimize/expand, plays in Full-Screen Cover Art, tints `DefaultPlayerBackdrop` in `LEGACY` mesh mode, and Audio/Video switches maintain position without spinner stalls.

### E. Lockscreen & MediaSession
1. Lock the device while playing both remote tracks and local `content://` tracks (with and without custom Lockscreen Player enabled).
   - *Expected:* Native lockscreen media card shows proper album artwork and album-derived SystemUI colors (never a blank/black 64x64 fallback).
