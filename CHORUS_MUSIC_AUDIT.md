# CHORUS-MUSIC — Architecture & Root-Cause Audit

**Target Hardware & SDK Baseline**
- **Application ID:** `pushkar.chorus.music` (`.debug` for debug builds)
- **SDK:** `minSdk = 26`, `targetSdk = 36`, `compileSdk = 36` (`app/build.gradle.kts:33-37`)
- **Stack:** AGP `9.0.0`, Kotlin `2.3.10`, Jetpack Compose `1.10.2`, Material3 `1.5.0-alpha18`, Media3 `1.7.1`, Room `2.8.4`, Hilt `2.59.1`, Coil `3.3.0`, Ktor `3.4.0`, ONNX Runtime `1.20.0`, FFmpegKit Audio `6.0-2` (`gradle/libs.versions.toml`)
- **Target Device Budget:** CMF Phone 1 (`Nothing A015`), Android 16 (SDK 36), `1080 x 2400` AMOLED @ 120 Hz (`8.33 ms` frame budget)

---

## 1. Application Architecture Overview

### 1.1 Entry Point, Activity & Service Ownership
- **`App`** (`app/src/main/kotlin/com/music/chorus/App.kt`): `@HiltAndroidApp`, initializes `CrashHandler`, `CipherDeobfuscator`, `SeasonalIconWorker`, DataStore settings, and `SingletonImageLoader.Factory` (`newImageLoader`).
- **`MainActivity`** (`app/src/main/kotlin/com/music/chorus/MainActivity.kt`): Single-task `ComponentActivity` hosting Compose UI (`chorusmusicApp`), `AppNavHost`, `AppTopBar`, `AppBottomBar`, and `BottomSheetPlayer`. Binds to `MusicService` in `onStart()` (`:310-314`) and unbinds in `onStop()` (`:322`).
- **`MusicService`** (`app/src/main/kotlin/com/music/chorus/playback/MusicService.kt`): Owns the sole audio `ExoPlayer` (`createExoPlayer()`), `MediaLibrarySession`, `ChorusNotificationProvider`, `SilenceDetectorAudioProcessor`, `LockscreenPlayerManager`, and background playback lifecycle.
- **`PlayerConnection`** (`app/src/main/kotlin/com/music/chorus/playback/PlayerConnection.kt`): Activity-scoped bridge created in `MainActivity.serviceConnection.onServiceConnected` (`MainActivity.kt:278`), exposing reactive `StateFlow`s to UI composables via `LocalPlayerConnection`.
- **`MusicVideoEngine`** (`app/src/main/kotlin/com/music/chorus/ui/player/MusicVideoEngine.kt`): Singleton managing the muted secondary `ExoPlayer` (`volume = 0f`) synced to `PlayerConnection`'s audio timeline for Music Video mode.
- **`CanvasArtworkPlayer`** (`app/src/main/kotlin/com/music/chorus/ui/player/CanvasArtworkPlayer.kt`): Live album canvas video player (Apple Music Motion / Boidu / Tidal canvas), currently instantiated per-composable instead of sharing a persistent playback/cache owner.
- **`LockscreenActivity` & `LockscreenPlayerManager`** (`app/src/main/kotlin/com/music/chorus/playback/LockscreenPlayerManager.kt`, `app/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/LockscreenActivity.kt`): App-owned full-screen lockscreen player + AOD overlay, while native Android SystemUI renders the `MediaSession` / `MediaStyle` lockscreen card via `ChorusNotificationProvider` and `CoilBitmapLoader`.

---

## 2. Root-Cause Findings Across All Eight Issues

### Issue 1: Application Crashes, Unexpected Closures & Lifecycle Leaks
1. **`MusicService.scope` and child jobs never cancelled on destroy** (`MusicService.kt:254, 3071-3197`): `scope` and periodic jobs (`saveQueueToDisk` loop, `preloadUpcomingItems`, `retryJob`, `silenceSkipJob`, `widgetUpdateJob`) continue running after `player.release()`, risking calls on a released `ExoPlayer` / `MediaSession`.
2. **`PlayerConnection` leaked on every `onStop()` -> `onStart()` cycle** (`MainActivity.kt:275-299, 321-329`): `unbindService()` does not invoke `onServiceDisconnected()`, so `playerConnection?.dispose()` (`:296`) is never called when backgrounding. Returning to foreground creates a new `PlayerConnection` (and new `SponsorBlockRepository` + `OkHttpClient`, new `Player.Listener`, new 500ms `sponsorBlockJob`), leaving old instances alive and attached to `ExoPlayer`.
3. **`SponsorBlockRepository` concurrency & resource leaks** (`SponsorBlockRepository.kt:15-65`):
   - `cache` is an unsynchronized `mutableMapOf` accessed concurrently on `Dispatchers.IO`.
   - `client.newCall(request).execute()` response is never wrapped in `.use { ... }`, leaking OkHttp response bodies/connections on HTTP errors or JSON parse failures.
4. **Unsafe `seekTo` & index bounds checks**:
   - `MusicService.kt:879-881` checks `< player.mediaItemCount` but not `>= 0` (`C.INDEX_UNSET == -1` throws `IllegalSeekPositionException`).
   - `MusicService.kt:1827, 2411, 2434, 2463, 2484` call `player.seekTo(...)` without checking `C.INDEX_UNSET` or `< mediaItemCount`.
   - `MusicService.kt:1537, 1548` call `removeAt(position)` without bounds checks; `playNext()` (`:1614`) can write `-1` into `DefaultShuffleOrder`.
   - `MusicService.kt:2959` (`onPlaybackStatsReady`) accesses `eventTime.timeline.getWindow(...)` without checking `!timeline.isEmpty` / valid `windowIndex`.
   - `PlayerConnection.kt:535` (SponsorBlock skip) & `SyncedLyricsView.kt:1110, 1117` seek without validating `segment.segment.size >= 2` or clamping to duration.
5. **Cross-thread races in `SilenceDetectorAudioProcessor` & `NeuralVocalAligner`**:
   - `SilenceDetectorAudioProcessor.detectSilence()` invokes `onLongSilence()` on ExoPlayer's audio thread, mutating `MusicService.silenceSkipJob` unsynchronized against the Main thread (`MusicService.kt:2565-2574`).
   - `NeuralVocalAligner.deleteModel()` closes `cachedSession` without synchronization against `drainLiveFrames()` (`Dispatchers.Default`) or `scoreFrames16k()`. `liveState` is mutated outside `liveLock`. `downloadModel()` does not call `conn.disconnect()` in `finally`.
6. **Main-thread `runBlocking` in `Service.onCreate()` & `App`**: `MusicService.createExoPlayer()` (`:915-919, 946-950`) and `App.newImageLoader()` (`App.kt:256-258`) run `runBlocking { dataStore... }` on main thread.

### Issue 2: Delayed & Inconsistent UI Transitions (MiniPlayer, FullPlayer, TopBar)
1. **Unmounting `BottomSheetPlayer` & `MiniPlayer` mid-transition** (`BottomSheet.kt:112-123`): `BottomSheet` gates `BottomSheetPlayer` behind `if (!state.isCollapsed)` and `MiniPlayer` behind `if (!state.isExpanded && state.progress < 1f)`. Every expand/collapse composes the entire player or mini-player tree from scratch on frame 1.
2. **Exact `Dp` equality checks delay `isCollapsed`/`isExpanded`** (`BottomSheet.kt:173-183`): `value == collapsedBound` / `value == expandedBound` stays `false` throughout the long spring tail (`StiffnessMediumLow`), snapping `cornerRadius` at `100%` (`BottomSheet.kt:101-106`) and delaying dependent UI.
3. **TopBar icon double-delay** (`MainActivity.kt:1043-1084`): `showPersistentSettingsButton` waits until `!isExpanded && progress < 0.05f` (95% into the collapse spring), *and only then* starts a second `AnimatedVisibility(scaleIn(StiffnessMedium))` spring.
4. **Post-composition `shouldShowTopBar` & nested `AppTopBar` animations** (`MainActivity.kt:815-821`, `AppTopBar.kt:123-163`): `LaunchedEffect(navBackStackEntry)` delays `shouldShowTopBar` by >=1 frame behind `AppNavHost`, and `AppTopBar`'s `animateContentSize` + nested `AnimatedVisibility` add sequential spring delays.
5. **Per-frame composition & layout reads of `state.progress`**:
   - `AppBottomBar.kt:131-141` passes `progress` into `.offset(y = navOffsetY)` (`Dp` modifier, triggering relayout every frame) and uses binary `alpha = if (progress > 0f ...) 0f else 1f` (`:174, 194`).
   - `Player.kt:948, 1086, 1814, 1831` reads `state.progress` directly in composition for `Modifier.alpha(...)`.
6. **Two-pass `headerRowHeightPx` measurement** (`Player.kt:1938, 2055`): `onSizeChanged` feeds sibling `padding(bottom = ...)` causing a 2-pass layout on mount.

### Issue 3: Library UI Consistency (Typography & Haze)
1. **Typography inconsistencies**:
   - `Type.kt` leaves `displayMedium`, `displaySmall`, `headlineSmall`, `titleSmall`, and `bodySmall` uncustomized (falling back to default Material3 metrics).
   - `LibraryMixScreen` (`:326-331, 529-534`) & `LibraryPlaylistsScreen` (`:290-295, 371-376`) use raw `Text("Playlists", titleLarge, onSurface)` with `padding(start = 16.dp, top = 16.dp, bottom = 8.dp)` instead of `NavigationTitle` (`colorScheme.primary`, `horizontal = 12.dp, vertical = 12.dp`, `systemBars` horizontal insets) used by `HomeScreen` and `ExploreScreen`.
   - `LocalPlaylistScreen.kt:1282` uses `headlineSmall` (`24.sp`) while `OnlinePlaylistScreen`, `AutoPlaylistScreen`, `TopPlaylistScreen`, and `CachePlaylistScreen` use `headlineMedium` (`22.sp`).
2. **Haze inconsistencies**:
   - `LibraryMixScreen` / `LibraryPlaylistsScreen` / `LibrarySongsScreen` / `LibraryAlbumsScreen` / `LibraryArtistsScreen` start their `LazyColumn`/`LazyVerticalGrid` with `ChipsRow` (`padding(top = 8.dp, bottom = 4.dp)`), creating an empty/sparse gap before content reaches `TopFadeBlur`'s active blur zone (`FootFade` fades out the bottom 40% of `TopFadeBlur`).
   - `LibraryFilter.LOCAL` (`LocalSongScreen.kt:268-276`) creates an unused local `HazeState` and paints `colorScheme.surface` while `MainActivity`'s `AppTopBar` `TopFadeBlur` tints with `colorScheme.background` / `pureBlack`.
   - Playlist detail screens (`LocalPlaylistScreen`, `OnlinePlaylistScreen`, `AutoPlaylistScreen`, `CachePlaylistScreen`, `TopPlaylistScreen`) hardcode `pageColor = MaterialTheme.colorScheme.background` in `TopFadeBlur` instead of respecting `pureBlack`.

### Issue 4: Audio-to-Video & Video-to-Audio Synchronization
1. **Buffering desync loop in `MusicVideoEngine.sync()`** (`MusicVideoEngine.kt:403-438`): `sync()` only skips `STATE_IDLE` and `STATE_ENDED`, not `STATE_BUFFERING`. When `videoPlayer` buffers, `controller` advances ahead, causing `sync()` to hammer `exo.seekTo()` every `1.5s` (`SEEK_COOLDOWN_MS`) in a re-buffering loop.
2. **Initial prepare latency** (`MusicVideoEngine.kt:384-387`): `startPos` is read *before* `exo.prepare()`, so by `onRenderedFirstFrame()` the video starts behind live audio.
3. **Surface swap stalls `frameOn`** (`MusicVideoEngine.kt:273-321`): `claim()` sets `_frameOn.value = null` when swapping surfaces and calls `repaint()`, which only seeks if `!exo.playWhenReady`. While playing, `onRenderedFirstFrame()` does not re-fire on `setVideoTextureView(newView)`, leaving `frameOn == null` and showing a spinner over live video.
4. **Uncompensated `seamlessSwapMediaItem` & premature audio resume** (`PlayerConnection.kt:556-596, 693-723`):
   - `switchToVideo` fades back in before checking `MusicVideoEngine` readiness.
   - `switchToAudioOnly` calls `MusicVideoEngine.disallowVideo` before `audioMeta` resolves and never sets `_isSwitchingVideo = true`.

### Issue 5: Live Album Canvas Quality & Persistence
1. **Quality degradation (`CanvasArtworkPlayer.kt:130-143, 249`)**:
   - `trackSelectionParameters` caps canvas streams at `setMaxVideoBitrate(2_500_000)` and `setMaxVideoFrameRate(30)`, forcing Apple Music HLS streams onto low-res variants.
   - `RESIZE_MODE_ZOOM` + `VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING` upscales/crops narrow/low-res canvas streams.
   - `AlbumScreen.kt:292-360` stacks 3 heavy gradient scrims over `CanvasArtworkPlayer`, washing out contrast, while `Thumbnail.kt:677-695, 851` renders `CanvasArtworkPlayer` over `ThumbnailImage` without fading out the static underlying image.
2. **No persistence across navigation**:
   - `CanvasArtworkPlayer` owns an internal `ExoPlayer` per composable instance (`:123-148`), tearing down and cold-reloading whenever navigating between `AlbumScreen`, `BottomSheetPlayer`, or scrolling `Thumbnail`'s `LazyHorizontalGrid`.
   - `MiniPlayer.kt:467-588` never renders `CanvasArtworkPlayer`.

### Issue 6: Live Canvas in Full-Screen Cover-Art Mode
- `Player.kt:1064, 1088-1105, 1937-1960`: When `defaultHeroMode` (`defaultFullBleedArt && !isBgLandscape && !videoMode`) is active, `BottomSheet`'s `background` renders a **static `AsyncImage`** (`:1088-1105`), while `heroHideInResting` forces `Thumbnail`'s container `alpha = 0f` at rest (`:1957-1959`). Thus live canvas is hidden at `alpha = 0f` while still decoding invisibly offscreen.

### Issue 7: Background Artwork & Live Canvas Visual Integration
- `DefaultPlayerBackdrop` (`DefaultPlayerChrome.kt:129-209`, `ArtworkMeshBackdrop.kt:67-219`) has no `canvasFrame` input; `DefaultPlayerTheme.MESH`, `SIMPLE`, and `LEGACY` only use static `artworkUrl` (with `LEGACY` explicitly passing `canvasFrame = null`).
- Classic `BLUR`, `GRADIENT`, `GLOW_ANIMATED`, and `LIVE_MESH` (`Player.kt:1107-1373`) ignore `liveCanvasFrame` (only `FLUID_MESH` at `:1378` uses it).

### Issue 8: Android Lockscreen Player & `MediaSession` Presentation
1. **`CoilBitmapLoader` poisons SystemUI palette extraction** (`CoilBitmapLoader.kt:28-85`): Returns a 64x64 all-transparent `Bitmap` on any load failure, causing SystemUI to extract a blank/black palette for the native lockscreen card.
2. **`ArtworkQualityInterceptor` bypassed for `MediaSession`** (`CoilBitmapLoader.kt:57`, `ArtworkQualityInterceptor.kt:20`): `CoilBitmapLoader` passes a `Uri` instead of `String`, skipping `ArtworkQualityInterceptor`'s fallback candidate URLs; it also lacks `rememberEmbeddedAudioArtwork` / `MediaMetadataRetriever` fallback for Android 10+ local `content://` tracks.
3. **`MusicService.updateNotification()`** (`MusicService.kt:700, 1160-1214`): Uses legacy `setCustomLayout` without Media3 1.7.1 `setMediaButtonPreferences` / explicit slots, throws `IllegalStateException()` on unexpected `repeatMode`, and debounces `currentSong` by 1000ms (delaying Like icon updates on lockscreen).
4. **`ChorusNotificationProvider`** (`ChorusNotificationProvider.kt:66-71`): Hides native lockscreen notification via `VISIBILITY_SECRET` whenever `LockscreenPlayerManager.isEnabled`, leaving no lockscreen player at all if `LockscreenActivity` launch is blocked on Android 14+.
5. **Custom `LockscreenPlayer` (`LockscreenPlayer.kt:335-355`, `LockscreenActivity.kt:181-259`, `LockscreenPaletteExtractor.kt:141-226`)**:
   - No `CanvasArtworkPlayer` support in `LockscreenPlayer` (only static `AsyncImage`).
   - Triggers 3 redundant artwork requests (two Coil `execute` + one `AsyncImage`), lacks local embedded artwork fallback, exposes raw `colorScheme.background` when `cropAlbumArt == false`, and `LockscreenActivity` polls `playerConnection` every `600ms` instead of observing `StateFlow`.

---

## 3. Cross-Issue Dependency Map
- **Unmounting `BottomSheetPlayer` (`BottomSheet.kt`)** directly drives **Issue 2** (frame-1 compose stutter) and **Issue 5** (destroying `CanvasArtworkPlayer` & `Thumbnail` state on every minimize).
- **`Player.kt` `defaultHeroMode` static `AsyncImage` + `heroHideInResting`** drives **Issue 6** (invisible live canvas in full-screen cover art) and **Issue 7** (static backdrop disconnected from live canvas).
- **`PlayerConnection` lifecycle leak (`MainActivity.kt`)** + **`MusicService.scope` leak** drive **Issue 1** (background/foreground crashes, SponsorBlock thread/client leaks) and **Issue 4** (duplicate listeners / audio-video swap races).
- **`CoilBitmapLoader` + `ChorusNotificationProvider`** drive **Issue 8** (native SystemUI lockscreen colors, artwork fallbacks, and visibility).
