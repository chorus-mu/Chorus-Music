# Chorus-Music — Complete Lyrics System Technical Documentation

> **Scope & Verification**: This document describes the actual lyrics subsystem implemented in `Chorus-Music` (`app/` and its supporting Gradle modules), verified directly from source files. It does not describe an idealized or planned architecture.

---

## A. Lyrics Acquisition

### Provider Interface
All lyrics providers implement `LyricsProvider` (`app/src/main/kotlin/com/music/chorus/lyrics/LyricsProvider.kt`):
- `val name: String`
- `fun isEnabled(context: Context): Boolean`
- `suspend fun getLyrics(id: String, title: String, artist: String, duration: Int, album: String? = null): Result<String>`
- `suspend fun getAllLyrics(id: String, title: String, artist: String, duration: Int, album: String? = null, callback: (String) -> Unit)` (defaults to invoking `getLyrics` and forwarding `onSuccess`).

### Registered Providers (14 Total)
`LyricsProviderRegistry` (`app/src/main/kotlin/com/music/chorus/lyrics/LyricsProviderRegistry.kt`) registers 14 providers in `getDefaultProviderOrder()`:

| Priority | Registry Name | Wrapper Class (`:app`) | Underlying Implementation / Module | Network Client | Output Format |
|---:|---|---|---|---|---|
| 1 | `LrcLib` | `LrcLibLyricsProvider` | `:lrclib` (`com.music.lrclib.LrcLib`) | Ktor CIO | Synced LRC / Plain |
| 2 | `Kugou` | `KuGouLyricsProvider` | `:kugou` (`com.music.kugou.KuGou`) | Ktor OkHttp | Base64-decoded LRC |
| 3 | `Musixmatch` | `MusixmatchLyricsProvider` | `lyrics/musixmatch/MusixmatchClient.kt` (HMAC-SHA256 signed API) | Ktor OkHttp | Synced LRC / Plain |
| 4 | `YouLyPlus` | `YouLyPlusLyricsProvider` | `:youlyplus` (`com.music.youlyplus.YouLyPlus`, races 6 servers) | Ktor OkHttp | Rich-Sync LRC (`[mm:ss.SSS]<mm:ss.SSS>word`) |
| 5 | `YouTubeSubtitle` | `YouTubeSubtitleLyricsProvider` | `:innertube` (`YouTube.transcript(id)`) | Ktor OkHttp | Plain / Timed captions |
| 6 | `LrcRed` | `LrcRedLyricsProvider` | `lyrics/bitchord/LrcRed.kt` (`lrc.red`) | OkHttp | TTML -> Chorus LRC |
| 7 | `BiniLyrics` | `BiniLyricsProvider` | `lyrics/bitchord/BiniLyrics.kt` (`lyrics-api.binimum.org`) | OkHttp | TTML -> Chorus LRC |
| 8 | `Paxsenix` | `PaxSenixLyricsProvider` | `:paxsenixlyrics` (`com.music.paxsenix.Paxsenix`) | Ktor CIO | TTML / Syllable JSON -> LRC + `<word:start:end\|...>` |
| 9 | `Unison` | `UnisonLyricsProvider` | `:unison` (`com.music.chorus.unison.Unison`) | Ktor OkHttp | LRC / TTML -> Chorus LRC |
| 10 | `BetterLyrics` | `BetterLyricsProvider` | `:betterlyrics` (`com.music.chorus.betterlyrics.BetterLyrics`) | Ktor CIO | TTML -> LRC + `<word:start:end\|...>` |
| 11 | `SimpMusic` | `SimpMusicLyricsProvider` | `:simpmusic` (`com.music.simpmusic.SimpMusicLyrics`) | Ktor CIO | LRC / Plain |
| 12 | `YouTubeMusic` | `YouTubeLyricsProvider` | `:innertube` (`YouTube.next` + `YouTube.lyrics`) | Ktor OkHttp | Plain |
| 13 | `Megalobiz` | `MegalobizLyricsProvider` | `lyrics/bitchord/Megalobiz.kt` (HTML scrape) | OkHttp | LRC |
| 14 | `Genius` | `GeniusLyricsProvider` | `lyrics/bitchord/Genius.kt` (HTML scrape + Jsoup) | OkHttp | Plain |

> **Note on unused catalog entries**: `gradle/libs.versions.toml` declares `accompanist-lyrics-core` (`0.4.7`) and `accompanist-lyrics-ui` (`1.0.19`), but neither is imported in `app/build.gradle.kts` or referenced in Kotlin source.

> **Note on duplicate provider files**: `app/src/main/kotlin/com/music/chorus/lyrics/bitchord/` contains unreferenced provider files (`BetterLyrics.kt`, `KuGou.kt`, `LyricsPlus.kt`, `Musixmatch.kt`, `PaxSenix.kt`, `SimpMusicLyrics.kt`, `Unison.kt`) that duplicate the separate Gradle modules and `MusixmatchClient.kt`. Only `LrcRed`, `BiniLyrics`, `Genius`, `Megalobiz`, and shared parsing/HTTP helpers (`LyricLine`, `TtmlLyrics`, `EnhancedLrc`, `LrcLib`, `LyricsHttp`, `ProviderHttpClient`, `LyricsQuery`) are invoked by `BitChordLyricsProvider.kt`.

### Provider Selection, Concurrency & Upgrade Policy
Orchestrated by `LyricsHelper.getLyrics(...)` (`app/src/main/kotlin/com/music/chorus/lyrics/LyricsHelper.kt`):
1. **Order resolution**: Reads `LyricsProviderOrderKey` from DataStore, or migrates legacy `PreferredLyricsProviderKey` (defaulting to `YOULYPLUS`) to the front of `getDefaultProviderOrder()`.
2. **Local track filtering**: When `mediaMetadata.id.startsWith("content://")`, `"YouTube Music"` and `"YouTube Subtitle"` are excluded. All providers are filtered by `isEnabled(context)`.
3. **LrcLib fallback positioning**: If `LrcLib` is at index > 2, it is moved to index 2 in `remaining`.
4. **Concurrent execution with 20s deadline**: Cleans title via `LyricsUtils.cleanSongTitleForLyrics(mediaMetadata.title)`, launches providers on `Dispatchers.IO` inside `coroutineScope`, and collects results via `Channel<Pair<Int, Result<String>>>(Channel.UNLIMITED)`.
5. **Quality-based upgrade (`LyricsUpgradePolicy` in `LyricsSyncLevel.kt`)**:
   - Classifies each valid response into `LyricsSyncLevel`: `WORD` > `LINE` > `PLAIN`.
   - Breaks ties by lower provider priority index.
   - When a `WORD`-synced result arrives, `fillWindow()` stops launching lower-priority providers, invokes `onUpgrade(upgradedResult)`, and breaks early once all higher-priority providers (`0 until best.priority`) have completed.
6. **Validation**: `LyricsUtils.isValidLyrics(it, cleanTitle)` rejects `"lyrics not available"`, `"instrumental"`, `"no lyrics"`, and `[ti:...]` title mismatches.
7. **ISRC hook**: `LyricsHelper.resolveIsrc(mediaId)` is currently a stub returning `null`.

### Local Lyrics & Error Handling
- **Local files**: There is **no** embedded audio tag (`USLT`/`SYLT`) or sidecar `.lrc` file parser. Local `content://` tracks query online providers using cleaned title/artist/duration/album metadata. Users can manually enter/edit lyrics via `LyricsMenu.kt` (`provider = "Manual"`).
- **Error handling**: Providers catch non-cancellation exceptions (re-throwing `CancellationException`) and return `Result.failure`. If offline, no providers are enabled, or all fail/time out, `LyricsHelper.getLyrics` returns `LyricsWithProvider(LYRICS_NOT_FOUND, "Unknown")`.

---

## B. Lyrics Parsing

### 1. Primary App Parser (`LyricsUtils.parseLyrics`)
Implemented in `app/src/main/kotlin/com/music/chorus/lyrics/LyricsUtils.kt`:
- **Normalization**: Unescapes `\"`, `\n`, `\r`, `\t`, decodes HTML entities (`decodeHtmlEntities`), strips blank lines, and filters out `[offset:...]` lines (**note: LRC `[offset:...]` tags are discarded rather than applied**).
- **Rich-Sync / Enhanced LRC (`parseRichSyncLyrics` + `parseRichSyncWords`)**:
  - Detected when lines contain inline `<mm:ss.xx>` or `<mm:ss.xxx>` word timestamps (`RICH_SYNC_LINE_REGEX`: `\[(\d{1,2}):(\d{2})\.(\d{2,3})\](.+)`, `RICH_SYNC_WORD_REGEX`: `<(\d{1,2}):(\d{2})\.(\d{2,3})(?:\|[^>]+)?>\s*([^<]+)`).
  - Extracts `{agent:...}` (`AGENT_REGEX`) for duet/multi-singer alignment and `{bg}` (`BACKGROUND_REGEX`) for background vocals.
  - Builds `WordTimestamp(text, startTimeSeconds, endTimeSeconds)` using the next word's start time or next line's start time (`+0.5s` for the final word).
- **Standard LRC & Piped Word-Sync (`parseStandardLyrics` + `parseLine` + `parseWordTimestamps`)**:
  - Supports multi-timestamp LRC lines (`[mm:ss.xx][mm:ss.yy]text`) with 2- or 3-digit fractional seconds.
  - If the line immediately following a standard LRC line is `<word:startSec:endSec|...>`, `parseWordTimestamps` parses it into `List<WordTimestamp>`.

### 2. TTML Parsers
- **`:betterlyrics` `TTMLParser.parseTTML(ttml: String)`** (`betterlyrics/src/main/kotlin/com/music/chorus/betterlyrics/TTMLParser.kt`):
  - Uses DOM (`DocumentBuilderFactory`), parses `<p begin="...">` and child `<span>` nodes, recognizes `ttm:role="x-bg"` (background) and `ttm:agent`, skips `x-translation` and `x-roman`, merges contiguous spans without whitespace into words (`mergeSpansIntoWords`), and emits LRC + `<word:start:end|...>` via `TTMLParser.toLRC`. Used by `BetterLyrics`, `Paxsenix`, and `UnisonLyricsProvider`.
- **`bitchord/TtmlLyrics.kt` `TtmlLyrics.parse(ttml: String)`**:
  - Hardened `DocumentBuilderFactory` (disables DOCTYPE/external entities), parses `<p>`, `ttm:agent`, `x-bg`, and syllables (`LyricSyllable`), inserts instrumental gaps (`withInstrumentalGaps()`), and converts to Chorus's Rich-Sync LRC format via `List<LyricLine>.toChorusLyrics()` in `BitChordLyricsProvider.kt`. Used by `LrcRed` and `BiniLyrics`.

### 3. Provider-Specific & Plain Text Parsers
- **Musixmatch**: `MusixmatchClient.subtitleToLrc` converts `MxmSubtitleLine` JSON to `[mm:ss.SSS]text`.
- **YouLyPlus**: `YouLyPlus.convertToLrc` converts `LyricsItem` + `syllabus` to `[mm:ss.SSS]<mm:ss.SSS>word`.
- **BitChord helpers**: `EnhancedLrc.parse` and `LrcLib.parseLrc` (used by `Megalobiz`).
- **Plain text**: Handled in `Lyrics.kt` when `!lyrics.startsWith("[")` by splitting `lyrics.lines()` into `LyricsEntry(index * 100L, line)`.

---

## C. Lyrics Data Model

| Class | File Path | Key Properties & Role |
|---|---|---|
| `LyricsEntity` | `app/src/main/kotlin/com/music/chorus/db/entities/LyricsEntity.kt` | Room `@Entity(tableName = "lyrics")`: `id: String` (PK), `lyrics: String`, `provider: String = "Unknown"`, `translatedLyrics: String`, `translationLanguage: String`, `translationMode: String`. Constant `LYRICS_NOT_FOUND = "LYRICS_NOT_FOUND"`. |
| `LyricsEntry` | `app/src/main/kotlin/com/music/chorus/lyrics/LyricsEntry.kt` | `time: Long` (ms), `text: String`, `words: List<WordTimestamp>?`, `romanizedTextFlow: MutableStateFlow<String?>`, `translatedTextFlow: MutableStateFlow<String?>`, `agent: String?`, `isBackground: Boolean`; implements `Comparable<LyricsEntry>`. |
| `WordTimestamp` | `app/src/main/kotlin/com/music/chorus/lyrics/LyricsEntry.kt` | `text: String`, `startTime: Double` (sec), `endTime: Double` (sec). |
| `LyricsResult` | `app/src/main/kotlin/com/music/chorus/lyrics/LyricsHelper.kt` | `providerName: String`, `lyrics: String`. |
| `LyricsWithProvider` | `app/src/main/kotlin/com/music/chorus/lyrics/LyricsHelper.kt` | `lyrics: String`, `provider: String`. |
| `LyricsSyncLevel` | `app/src/main/kotlin/com/music/chorus/lyrics/LyricsSyncLevel.kt` | Enum: `PLAIN`, `LINE`, `WORD` + `LyricsUpgradePolicy`. |
| `LyricsAvailability` | `app/src/main/kotlin/com/music/chorus/playback/PlayerConnection.kt` | Sealed state: `Idle`, `Checking`, `Available(isSynced, syncLevel)`, `Unavailable`. |
| `LyricLine` / `LyricWord` / `LyricSyllable` | `app/src/main/kotlin/com/music/chorus/lyrics/bitchord/LyricLine.kt` | Intermediate models used by BitChord providers before `toChorusLyrics()`. |

---

## D. Playback Synchronization

Synchronization is performed entirely in **Kotlin** (`:app`):
1. **Position polling**:
   - `Player.kt` polls `playerConnection.player.currentPosition` every `100ms` into `positionState` and passes `positionProvider` to `InlineLyricsView`.
   - Inside `Lyrics.kt`, `positionProvider` is used only for seeking (`sliderPositionProvider()`). Instead, `Lyrics.kt` runs `LaunchedEffect(lyrics)` with `while (isActive) { withFrameMillis { ... } }`, reading `playerConnection.player.currentPosition` directly on every VSync frame (even when paused).
   - `MetroLyrics.kt` (`WordLevelCanvasLyrics`) runs an additional per-active-line `LaunchedEffect(isActiveLine)` `withFrameMillis` loop interpolating `smoothPosition = lastPlayerPos + lyricsOffset + (if (currentlyPlaying) elapsed else 0L)` (does not scale `elapsed` by playback speed).
2. **Offset & Active Line Selection**:
   - `effectivePos = position + (currentSong?.song?.lyricsOffset ?: 0)` (`SongEntity.lyricsOffset` edited via `ShowOffsetDialog.kt`).
   - `LyricsUtils.findCurrentLineIndex(lines, position)` performs an O(n) linear scan returning `index - 1` where `lines[index].time >= position + 300L`.
   - `Lyrics.kt` calls `findCurrentLineIndex` twice per frame: once for `baseIndex`, then computes `leadMs = (nextLine.time - lines[baseIndex].time).coerceIn(350L, 500L)` and calls `findCurrentLineIndex(lines, effectivePos + leadMs)`.
3. **Seeking**: Tapping a lyric line calls `playerConnection.seekTo((item.time - lyricsOffset).coerceAtLeast(0))`.

---

## E. Lyrics UI & Rendering

The lyrics UI is **100% Jetpack Compose** (`app/src/main/kotlin/com/music/chorus/ui/component/`):
- **Containers**: `InlineLyricsView` (`Player.kt`) -> `Lyrics(...)` (`Lyrics.kt`) using `LazyColumn` + `rememberLazyListState()`, `fadingEdge(vertical = 64.dp)`, and a `NestedScrollConnection` that pauses auto-scroll (`isAutoScrollEnabled = false`) on user scroll/fling until `LyricsPreviewTime` elapses.
- **Keep-screen-on**: `DisposableEffect(showLyrics)` toggles `WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON`.
- **Romanization & Translation**: `LyricsUtils` uses `kuromoji-ipadic` (Japanese romaji), `tinypinyin` (Chinese pinyin), and `HANGUL_ROMAJA_MAP` (Korean).
- **Related UI**: `LyricsMenu.kt`, `LyricsMenuViewModel.kt`, `LyricsImageCard.kt` (shareable lyric card), `ShowOffsetDialog.kt`, `DraggableLyricsProviderList.kt`.

---

## F. Lyrics Animation and Transitions

`Lyrics.kt` switches rendering per `LyricsAnimationStyle`:
- **`chorusmusic_1` (`ChorusMusicLyrics.kt`)**: Per-word `animateFloatAsState(tween(150, LinearEasing))` driving `Brush.horizontalGradient` + `Shadow`.
- **`METRO_LYRICS` (`MetroLyrics.kt` `MetroLyricsLine` / `WordLevelCanvasLyrics`)**: `Canvas` + `TextMeasurer` word-level fill driven by `smoothPosition`.
- **`LYRICS_V2` (`LyricsV2.kt` `LyricsLineV2` / `AnimatedWordV2`)**: Sine-curve vertical lift/scale and `CompositingStrategy.Offscreen` + `BlendMode.DstIn` gradient mask.
- **`NONE` / `FADE` / `GLOW` / fallback**: `buildAnnotatedString` with per-word `SpanStyle`.
- **Auto-scroll**: `performSmoothPageScroll` uses `animateScrollBy` with `tween((duration * 1.18f).toInt(), CubicBezierEasing(0.41f, 0f, 0.12f, 0.99f))` (or `scrollToItem` if off-screen).

---

## G. Mini-Player and Full-Player Integration

- **Full Player (`Player.kt`)**: Hosts `InlineLyricsView` in both portrait and landscape layouts.
- **Ambient Mode (`AmbientModeScreen.kt`)**: Hosts `InlineLyricsView`.
- **Mini-Player (`MiniPlayer.kt`)**: **Not implemented** — MiniPlayer does not display or subscribe to lyrics lines.
- **Lockscreen / AOD (`ui/screens/lockscreen/`)**: **Not implemented** — Lockscreen/AOD displays track metadata, clock, and playback controls without lyrics.

---

## H. Caching and Lifecycle

- **Room (`LyricsEntity` via `DatabaseDao`)**:
  - `MusicService.kt` observes `currentMediaMetadata.distinctUntilChangedBy { it?.id }` + DataStore settings via `collectLatest`, so switching tracks cancels any in-flight `lyricsHelper.getLyrics(...)`.
  - Preloading (`MusicService.kt:3412-3444`) fetches upcoming queue lyrics when `cachedPreloadLyrics` is enabled and Room has no entry.
- **In-Memory LRU (`LyricsHelper.kt`)**:
  - `cache = LruCache<String, List<LyricsResult>>(50)` keyed by `"$id|$artists|$title|$duration|$album"` (or with provider list for `getAllLyrics`).
  - `isrcCache = LruCache<String, String>(100)` (currently unused).
  - **Bug**: `LyricsMenuViewModel.refetchLyrics` deletes the Room `LyricsEntity` and calls `lyricsHelper.getLyrics`, which still hits the in-memory `LruCache` if present.

---

## I. Lyrics Performance Analysis

Measurable / demonstrable inefficiencies observed in the current code:
1. **Per-frame full-list recomposition (`Lyrics.kt`)**: `currentPlaybackPosition` (`mutableLongStateOf`) updates on every VSync frame (`withFrameMillis`, even when paused) and is read inside `LazyColumn { ... itemsIndexed(...) }`, recomposing all visible lines at 60–120 Hz.
2. **Double O(n) scan per frame (`Lyrics.kt`)**: `LyricsUtils.findCurrentLineIndex` runs twice per frame across the full `lines` list.
3. **Per-line coroutine fan-out in `remember` (`Lyrics.kt`)**: `remember(lyrics, scope)` launches a separate coroutine for every line needing romanization, and does not key on romanization preference changes.
4. **Per-frame allocations & offscreen layers**: `Brush.horizontalGradient` + `Shadow` (`ChorusMusicLyrics.kt`), `CompositingStrategy.Offscreen` + `DstIn` (`LyricsV2.kt`), `buildAnnotatedString` (`Lyrics.kt`), and duplicate `withFrameMillis` loops (`MetroLyrics.kt`).
5. **Preload `provider = "Unknown"` bug (`MusicService.kt:3434-3438`)**: Preload omits `lyricsResult.provider`, causing `MusicService` to treat preloaded lyrics as `"Unknown"` and re-fetch when the track becomes active.
6. **`runBlocking` on Room query thread (`LyricsMenuViewModel.kt:91-98`)**: `refetchLyrics` runs `runBlocking { lyricsHelper.getLyrics(...) }` inside `database.query { ... }`, blocking a Room executor thread for up to 20s.
7. **`currentLyricsJob` cross-cancellation (`LyricsHelper.kt:70, 193`)**: `getLyrics()` cancels `currentLyricsJob` (which belongs to `getAllLyrics()`), so background preloading can cancel an active manual lyrics search.

---

## J. Architecture Diagram

```mermaid
flowchart TD
    MS["MusicService (collectLatest on track change)"] --> LH["LyricsHelper.getLyrics"]
    IP["InlineLyricsView (Player.kt / AmbientModeScreen.kt)"] --> LH
    LH --> MEM["In-Memory LruCache (50 entries)"]
    LH --> REG["LyricsProviderRegistry (14 providers)"]
    REG --> MODS["Submodules: :lrclib, :kugou, :youlyplus, :paxsenixlyrics, :unison, :betterlyrics, :simpmusic, :innertube"]
    REG --> BC["BitChord & MusixmatchClient (LrcRed, BiniLyrics, Genius, Megalobiz, Musixmatch)"]
    MODS --> POL["LyricsUpgradePolicy (WORD > LINE > PLAIN, 20s deadline)"]
    BC --> POL
    POL --> DB["Room Database (LyricsEntity)"]
    DB --> LY["Lyrics.kt (LazyColumn)"]
    LU["LyricsUtils.parseLyrics (LRC, Rich-Sync, Word-Sync)"] --> LY
    POS["ExoPlayer.currentPosition (withFrameMillis in Lyrics.kt)"] --> LY
    LY --> R1["ChorusMusicLyrics / MetroLyrics / LyricsV2 / AnnotatedString"]
```

---

## K. File Reference Index

- **Orchestration & Registry**: `app/src/main/kotlin/com/music/chorus/lyrics/LyricsHelper.kt`, `LyricsProviderRegistry.kt`, `LyricsProvider.kt`, `LyricsSyncLevel.kt`
- **Parsing & Models**: `app/src/main/kotlin/com/music/chorus/lyrics/LyricsUtils.kt`, `LyricsEntry.kt`, `app/src/main/kotlin/com/music/chorus/db/entities/LyricsEntity.kt`
- **App Providers**: `LrcLibLyricsProvider.kt`, `KuGouLyricsProvider.kt`, `MusixmatchLyricsProvider.kt`, `YouLyPlusLyricsProvider.kt`, `YouTubeSubtitleLyricsProvider.kt`, `BitChordLyricsProvider.kt`, `PaxSenixLyricsProvider.kt`, `UnisonLyricsProvider.kt`, `BetterLyricsProvider.kt`, `SimpMusicLyricsProvider.kt`, `YouTubeLyricsProvider.kt`
- **Submodules**: `:lrclib`, `:kugou`, `:betterlyrics` (`TTMLParser.kt`), `:simpmusic`, `:youlyplus`, `:paxsenixlyrics`, `:unison`, `:innertube`
- **UI & Animation**: `app/src/main/kotlin/com/music/chorus/ui/component/Lyrics.kt`, `ChorusMusicLyrics.kt`, `MetroLyrics.kt`, `LyricsV2.kt`, `LyricsImageCard.kt`, `app/src/main/kotlin/com/music/chorus/ui/menu/LyricsMenu.kt`, `app/src/main/kotlin/com/music/chorus/viewmodels/LyricsMenuViewModel.kt`, `app/src/main/kotlin/com/music/chorus/ui/player/Player.kt`

---

## L. Current Implementation vs. Recommendations

| Aspect | Current Implementation | Status | Recommendation (Requires Approval) |
|---|---|---|---|
| **14-provider concurrent fetch + `LyricsUpgradePolicy`** | Races providers, upgrades `PLAIN -> LINE -> WORD` | Works well | Keep architecture; fix `currentLyricsJob` cross-cancellation and `preloadLyrics` saving `"Unknown"` provider |
| **LRC / Rich-Sync / TTML parsing** | `LyricsUtils`, `TTMLParser`, `TtmlLyrics` | Mostly works | Parse and apply `[offset:...]` instead of stripping it; deduplicate overlapping TTML/LRC helpers later |
| **Per-frame `withFrameMillis` + O(n) scan in `Lyrics.kt`** | Updates `State` every frame even when paused; 2× O(n) scan | Inefficient | Pause frame loop when `!isPlaying`; use binary search (`findCurrentLineIndex`); defer position reads to draw/graphicsLayer where possible |
| **`LyricsMenuViewModel.refetchLyrics`** | `runBlocking` inside `database.query` | Bug / blocking | Use `viewModelScope.launch(Dispatchers.IO)` and invalidate `LyricsHelper.cache` entry |
| **Duplicate `bitchord/` provider files** | 7 unused provider files (`BetterLyrics.kt`, `KuGou.kt`, `LyricsPlus.kt`, `Musixmatch.kt`, `PaxSenix.kt`, `SimpMusicLyrics.kt`, `Unison.kt`) | Dead code | Remove unused files after verifying zero references |
| **Unused `accompanist-lyrics-*` in catalog** | Declared in `libs.versions.toml`, not used | Unused catalog entry | Remove from `libs.versions.toml` |
| **`kuromoji-ipadic` (~31.5 MB uncompressed in APK)** | Used in `LyricsUtils.kt` for Japanese romaji | Active feature, heavy footprint | Retain by default (preserves Japanese romaji); only remove/replace if user explicitly opts to trade Japanese kanji-to-romaji accuracy for ~13 MB compressed APK savings |
