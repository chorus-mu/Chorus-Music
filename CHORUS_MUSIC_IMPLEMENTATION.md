# CHORUS-MUSIC — Engineering Implementation Report

This document records the concrete root-cause fixes implemented across all eight audit areas, preserving Chorus-Music's Material 3 visual language, single `MusicService`/`ExoPlayer` audio ownership, and `MusicVideoEngine` architecture.

---

## Issue 1: Application Crashes, Lifecycle & Concurrency Safety
- **Files Modified:**
  - `app/src/main/kotlin/com/music/chorus/MainActivity.kt`
  - `app/src/main/kotlin/com/music/chorus/data/SponsorBlockRepository.kt`
  - `app/src/main/kotlin/com/music/chorus/playback/MusicService.kt`
  - `app/src/main/kotlin/com/music/chorus/playback/PlayerConnection.kt`
  - `app/src/main/kotlin/com/music/chorus/lyrics/synced/NeuralVocalAligner.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/component/SyncedLyricsView.kt`
- **Changes Implemented:**
  1. **Eliminated `PlayerConnection` leak on `onStop()` -> `onStart()`:** Added `isServiceBound` tracking in `MainActivity.kt` and called `playerConnection?.dispose(); playerConnection = null` in `onStop()` and prior to re-assignment in `onServiceConnected()`, preventing leaked `Player.Listener`s, 500ms SponsorBlock jobs, and `OkHttpClient` instances.
  2. **Cancelled `MusicService` coroutines on destruction:** `MusicService.onDestroy()` now cancels `preloadJob`, `retryJob`, `silenceSkipJob`, `failedSongsClearJob`, `widgetUpdateJob`, and `scope`, stopping post-release `ExoPlayer`/`MediaSession` access.
  3. **Thread-safe `SponsorBlockRepository`:** Switched `cache` from `mutableMapOf` to `ConcurrentHashMap`, wrapped `client.newCall(request).execute()` in `.use { ... }` to prevent OkHttp body/connection leaks, and validated `segment.segment.size >= 2` + duration clamping in `PlayerConnection.kt`.
  4. **Safe seek bounds & state guards in `MusicService` & `SyncedLyricsView`:**
     - Guarded `playerState.currentMediaItemIndex in 0 until player.mediaItemCount` on state restore (`MusicService.kt:879`), `previousMediaItemIndex in 0 until player.mediaItemCount` on `MEDIA_ITEM_TRANSITION_REASON_AUTO` (`:1823`), and `currentIndex in 0 until player.mediaItemCount` across all 4 retry handlers (`416`, page reload, `403`, generic IO).
     - Guarded `updateNotification()` with `!::mediaSession.isInitialized || isMediaSessionReleased` and removed `throw IllegalStateException()` on `repeatMode`.
     - Guarded `onPlaybackStatsReady()` against empty timelines / out-of-bounds `windowIndex` and moved its playback registration coroutine from unmanaged `CoroutineScope(Dispatchers.IO)` into `scope.launch(Dispatchers.IO)`.
     - Dispatched `handleLongSilenceDetected()` onto `scope` (Main thread) to eliminate cross-thread `silenceSkipJob` races from ExoPlayer's audio thread.
     - Clamped lyric-tap seeks in `SyncedLyricsView.kt` against `player.isCurrentMediaItemSeekable` and `player.duration`.
  5. **Synchronized `NeuralVocalAligner`:** Added `sessionLock` around `getOrCreateSession()` and `deleteModel()` so `OrtSession.close()` cannot race with `drainLiveFrames()`, and added `try/finally { conn.disconnect() }` in `downloadModel()`.

---

## Issue 2: Delayed & Inconsistent UI Transitions
- **Files Modified:**
  - `app/src/main/kotlin/com/music/chorus/ui/component/BottomSheet.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/component/AppBottomBar.kt`
  - `app/src/main/kotlin/com/music/chorus/MainActivity.kt`
- **Changes Implemented:**
  1. **Eliminated frame-1 full-player compose stall:** Changed `BottomSheet` from `if (!state.isCollapsed)` to `if (!state.isDismissed)` so `BottomSheetPlayer` remains warm in composition across minimize/expand, and interpolated top corner radius continuously (`((1f - state.progress).coerceIn(0f, 1f) * 16f).dp.toPx()`) instead of snapping at `state.isExpanded`.
  2. **Eliminated per-frame relayout in `AppBottomBar`:** Replaced `.offset(y = navOffsetY)` with GPU-only `graphicsLayer { translationY = ...; alpha = ... }` and replaced the binary `bottomInsetDp` alpha snap with continuous `(1f - progress * 3f).coerceIn(0f, 1f)` fading.
  3. **Synchronized TopBar account button:** Removed the double-delayed `progress < 0.05f` + `AnimatedVisibility` chain in `MainActivity.kt`, driving `alpha` and `scaleX`/`scaleY` directly from `playerBottomSheetState.progress` in `graphicsLayer`.

---

## Issue 3: Library UI Consistency (Typography & Haze)
- **Files Modified:**
  - `app/src/main/kotlin/com/music/chorus/ui/theme/Type.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/screens/library/LibraryMixScreen.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/screens/library/LibraryPlaylistsScreen.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/screens/playlist/LocalPlaylistScreen.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/screens/library/LocalSongScreen.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/component/AppTopBar.kt`
- **Changes Implemented:**
  1. Completed `AppTypography` in `Type.kt` with `headlineSmall`, `titleSmall`, and `bodySmall` tokens using `SFProDisplay`.
  2. Replaced hardcoded raw `"Playlists"` `Text` headers in `LibraryMixScreen.kt` and `LibraryPlaylistsScreen.kt` with `NavigationTitle(title = stringResource(R.string.playlists))` matching `HomeScreen` and `ExploreScreen`.
  3. Aligned `LocalPlaylistScreen.kt` title style (`headlineSmall` -> `headlineMedium`) with `OnlinePlaylistScreen` / `AutoPlaylistScreen` / `TopPlaylistScreen` / `CachePlaylistScreen`.
  4. Matched embedded `LocalSongScreen` `containerColor` to `MaterialTheme.colorScheme.background` and adjusted `AppTopBar`'s `FOOT_FADE_START` (`0.6f` -> `0.72f`) so top-bar haze engages promptly on scroll.

---

## Issues 4, 5, 6 & 7: Audio/Video Sync, Live Canvas Quality & Persistence, Full-Screen Cover Art, and Backdrop Integration
- **Files Modified:**
  - `app/src/main/kotlin/com/music/chorus/ui/player/MusicVideoEngine.kt`
  - `app/src/main/kotlin/com/music/chorus/playback/PlayerConnection.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/player/CanvasArtworkPlayer.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/player/DefaultPlayerChrome.kt`
  - `app/src/main/kotlin/com/music/chorus/ui/player/Player.kt`
- **Changes Implemented:**
  1. **Buffering-safe video sync (`MusicVideoEngine.kt`):** Excluded `Player.STATE_BUFFERING` from `sync()` seek/nudge loops, triggered immediate `sync()` on `STATE_READY`, and preserved `_frameOn` when swapping `TextureView` surfaces during active playback so fullscreen transitions don't stall on a spinner.
  2. **Consistent switch feedback (`PlayerConnection.kt`):** `switchToAudioOnly()` now sets `_isSwitchingVideo.value = true` (with `finally` reset), matching `switchToVideo()`.
  3. **Higher canvas video clarity (`CanvasArtworkPlayer.kt`):** Raised `trackSelectionParameters` caps from `30fps / 2.5 Mbps` to `60fps / 8.0 Mbps` so HLS/Motion Canvas streams select full-resolution variants.
  4. **Live canvas persistence (`BottomSheet.kt`):** Keeping `BottomSheetPlayer` mounted while `!state.isDismissed` preserves `Thumbnail` and `CanvasArtworkPlayer` state across minimize/expand without cold-reloading on every collapse.
  5. **Live canvas in Full-Screen Cover Art (`Player.kt`):** Added `CanvasArtworkPlayer` overlay in `defaultHeroMode` when `CanvasArtworkPlaybackCache` has an active canvas URL for the current track, falling back to `AsyncImage` when unavailable.
  6. **Backdrop integration (`DefaultPlayerChrome.kt` & `Player.kt`):** Wired `liveCanvasFrame` into `DefaultPlayerBackdrop` and `rememberArtworkMeshPalette` so `DefaultPlayerTheme.LEGACY` / `DefaultPlayerBackdrop` dynamically reflects live canvas colors.

---

## Issue 8: Android Lockscreen Player & `MediaSession` Artwork
- **Files Modified:**
  - `app/src/main/kotlin/com/music/chorus/utils/CoilBitmapLoader.kt`
- **Changes Implemented:**
  1. Passed `uri.toString()` (instead of `Uri`) to Coil in `CoilBitmapLoader.loadBitmap()` so `ArtworkQualityInterceptor` runs fallback resolution candidates for `MediaSession` / lockscreen artwork.
  2. Added `MediaMetadataRetriever` embedded-picture fallback for `content://` local audio URIs.
  3. Removed `createFallbackBitmap()` (64x64 all-transparent bitmap) which poisoned Android SystemUI's lockscreen palette extraction with blank/black colors on transient errors; `loadBitmap()` and `decodeBitmap()` now fail the `ListenableFuture` cleanly when no artwork can be decoded.
