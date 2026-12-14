# Chorus-Deck Lyrics System Architecture

This document describes the end-to-end lyrics pipeline in Chorus-Deck—from provider acquisition and format parsing to synchronization, rendering, animation, caching, and performance characteristics—based directly on the current implementation.

---

## A. Lyrics Acquisition

### Entry Points
- **Frontend API (`ui/src/lib/api.ts`)**: `getLyrics(args)` invokes the Tauri command `get_lyrics` (`src-tauri/src/commands.rs`), which delegates to `lyrics::get_lyrics` (`src-tauri/src/lyrics.rs`).
- **Two Fetch Modes (`src-tauri/src/lyrics.rs`)**:
  - `source: None` → `cached_or_fetched()` checks the SQLite `lyrics_cache` table first, and on a cache miss (or expired miss) calls `fetch()`.
  - `source: Some(id)` → `preview()` queries a single provider directly without writing to `lyrics_cache` (used by `ui/src/lib/components/LyricsSourcePicker.svelte` when previewing alternate sources).

### Metadata Pre-Resolution (`resolve`)
- For non-local tracks (`!local::is_local_song(&req.video_id)`), `resolve()` calls `state.it.next(METADATA_CLIENT, ...)` (`crates/innertube`) to backfill `duration` (parsed via `duration_str_secs`), `album`, and `lyrics_browse_id`.
- **Local files (`src-tauri/src/local.rs`)**: Local tracks do **not** read embedded lyrics tags or sidecar `.lrc` files; they skip `resolve()` and query online providers using the track's file-tag metadata (`title`, `artists`, `album`, `duration`).

### Staggered Concurrent Provider Cascade (`fetch`)
1. `provider_order(db.get_setting("lyrics_providers"))` builds the ordered list of enabled provider IDs.
2. `fetch()` launches each enabled provider concurrently inside `FuturesOrdered`, with a staggered start delay of `STAGGER * slot` (`300ms * slot`) and a per-provider `PROVIDER_BUDGET` timeout of `10s`.
3. Results are consumed **in user-configured provider order**:
   - `settles(&l, prefer_words)` returns immediately if `l.instrumental` is true or `l.synced && (word_timed(l) || !prefer_words)`. Dropping the `FuturesOrdered` stream cancels any remaining in-flight or unstarted providers.
   - If `lyrics_prefer_words == "true"`, line-synced hits are held in `lines` while waiting for a word-timed hit from a subsequent provider.
   - Plain-text hits are held in `plain` and returned only if no synced or instrumental result arrives (`lines.or(plain)`).

### Supported Providers (`PROVIDERS` in `src-tauri/src/lyrics.rs`)
| ID | Function | Transport / Endpoint | Format Preference |
|---|---|---|---|
| `paxsenix` | `paxsenix_get` | `lyrics.paxsenix.org/apple-music/search` → `/lyrics?id=` (6s timeout) | `elrcMultiPerson` → `elrc` → `plain` |
| `binimum` | `binimum_get` | `lyrics-api.binimum.org` (sorts for `word`/`syllable` + closest duration) → HTTPS `lyricsUrl` | TTML (`parse_ttml_aaml`) |
| `boidu` | `boidu_get` | `lyrics-api.boidu.dev/getLyrics` (8s timeout, requires `duration > 0`; retries without `al` on `401`) | `ttml` → `syncedLyrics` → `lyrics` → `lrc` |
| `unison` | `unison_get` | `unison.betterlyrics.org/lyrics` (8s timeout; `?v=` or `?song=&artist=&duration=`; `404` → `None`) | TTML / LRC / `plain` |
| `lyricsplus` | `lyricsplus_get` | 4 `LYRICSPLUS_MIRRORS` sequentially (6s timeout each, `±5.0s` `MATCH_TOLERANCE_SECS`) | KPOE JSON (`kpoe_to_lyrics`) |
| `musixmatch` | `musixmatch_get` | `token.get` (cached in `MXM_TOKEN`) → `macro.subtitles.get` (validates `±5.0s`, title, `is_musixmatch_scrambled`) | `richsync_body` → `subtitle_body` (LRC) |
| `simpmusic` | `simpmusic_get` | Non-local only: `api-lyrics.simpmusic.org/v1/{vid}` → `vivi-yt-music-server.onrender.com/v1/{vid}` (5s timeout) | `richSyncLyrics` → `syncedLyrics` → `plainLyrics` |
| `lrclib` | `lrclib` | `lrclib.net/api/get` (15s timeout) → fallback `/api/search` (closest duration within `±5.0s`) | Synced / Instrumental / Plain |
| `youtube` | `youtube_get` | InnerTube `lyrics_timed` (`IOS_MUSIC`) → fallback `lyrics_plain` (`WEB_REMIX`) via `lyrics_browse_id` | Timed cues / Plain text |
| `qq` | `qqmusic_get` | `smartbox_new.fcg` → `fcg_play_single_song.fcg` (`±5s`) → `fcg_query_lyric_new.fcg` (base64-decoded) | LRC / Plain |
| `kugou` | `kugou_get` | `song_search_v2` (`±5s`) → `krcs.kugou.com/search` → `fmt=krc` (XOR + zlib) → fallback `fmt=lrc` | KRC (word-timed) / LRC |

### Error Handling & Unavailable Lyrics
- Network/timeout/decode failures return `Err(...)` in `ask()` (except `binimum_get` and `musixmatch_get`, which convert transport errors to `Ok(None)`).
- In `fetch()`, `definitive` is set to `true` only if at least one provider returns `Ok(...)`. If all providers error (e.g., offline), `cacheable` is `false` so nothing is written to SQLite.
- If `definitive` is `true` and no provider returned lyrics, `None` is cached as a SQL `NULL` miss for 24 hours (`MISS_TTL_SECS`).

---

## B. Lyrics Parsing

### Format Auto-Detection (`parse_lrc_or_ttml` in `src-tauri/src/lyrics.rs`)
1. **JSON / KPOE-like**: Triggered when trimmed text starts with `[` or `{` and contains `"text"`, `"time"`, `"words"`, `"start"`, or `"startTime"`. Reads arrays from root, `.lyrics`, `.lines`, or `.element`; normalizes timestamps via `parse_time_val` (values `< 500` are treated as seconds and multiplied by `1000`; `>= 500` as milliseconds); sorts by `time_ms`.
2. **TTML / Apple AAML XML (`parse_ttml_aaml`)**: Triggered when trimmed text starts with `<` or contains `<p ` or `<tt`.
   - Extracts `<p begin="..." end="..." itunes:key="...">` and nested `<span>`s (`parse_ttml_spans`).
   - Preserves background vocals (`ttm:role="x-bg"` → `bg: true` on `LyricWord`).
   - Extracts `<transliteration>` (`ttml_transliterations`) and `<translation>` (`ttml_translations`), matched by `itunes:key` → `for`.
   - `parse_ttml_time` supports `ms`, `s`, `hh:mm:ss.fff`, `mm:ss.fff`, and bare float seconds.
   - `strip_xml_tags` + `decode_xml_entities` decodes `&amp;`, `&lt;`, `&gt;`, `&quot;`, `&apos;`, and numeric/hex character references.
3. **LRC & Enhanced LRC (`parse_lrc`, `parse_elrc`)**:
   - `parse_lrc` supports multiple `[mm:ss.xx]` tags per line (duplicating the line per timestamp), skips metadata tags (`[ar:...]`, `[ti:...]`, etc.), preserves bracketed lyric text like `[Chorus]`, keeps empty timestamped lines for instrumental gaps, and sorts by `time_ms`.
   - `parse_lrc_time` supports `mm:ss`, `mm:ss.x` (`* 100`), `mm:ss.xx` (`* 10`), and `mm:ss.xxx`.
   - `parse_elrc` splits lines containing inline `<mm:ss.xx>` tags into `LyricWord` entries; each word runs until the next tag, or for the final word `min(next_line_time, start_ms + 3000)` (`LAST_WORD_MAX_MS`).
4. **Kugou KRC (`parse_kugou_krc`)**: Decrypts `decode_kugou_krc` (`KRC_XOR_KEY` + zlib inflate) and parses `[line_start,line_dur]<rel_start,word_dur,0>word` into `LyricLine` + `LyricWord`.
5. **Plain Text (`plain_from_text`)**: Splits on `\n`, trims trailing whitespace, sets `synced: false`.

### Normalization & Romanization
- `from_parsed` strips leading metadata headers (`Written by`, `Composed by`, `Produced by`, `Lyrics by`, `All rights reserved`, `Songwriter`, `feat.`, `©`) via `is_metadata_header`, and normalizes smart quotes and Cyrillic homoglyphs via `clean_lyric_text`.
- `unsync_flat` / `is_flat` detects synced lyrics where every cue shares the exact same timestamp (e.g., all `[00:00.00]`) and demotes them to `synced: false` with `None` timings.
- **Post-fetch Romanization (`romanize::fill` in `src-tauri/src/romanize.rs`)**: Runs on every `get_lyrics` and `choose_source` response (never persisted in `lyrics_cache`) if no line already carries Apple `romanized` text. Uses `lindera` (IPADIC) + `wana_kana` for Japanese, Revised Romanization for Korean, `pinyin` for Chinese, `deunicode`/schwa rules for Indic scripts, and `any_ascii` for Cyrillic/Greek/Armenian/Georgian. When `words` are present, `time_readings` maps romanized syllables onto `romanized_words`.

---

## C. Lyrics Data Structure

### Backend (`src-tauri/src/lyrics.rs`)
- **`LyricWord`**: `{ text: String, start_ms: u64, end_ms: u64, bg: bool }`
- **`LyricLine`**: `{ time_ms: Option<u64>, end_time_ms: Option<u64>, text: String, words: Option<Vec<LyricWord>>, translation: Option<String>, romanized: Option<String>, romanized_words: Option<Vec<LyricWord>>, agent: Option<String> }`
- **`Lyrics`**: `{ source: String, provider: String, synced: bool, instrumental: bool, lines: Vec<LyricLine>, pinned: bool, offset_ms: i64, revision: Option<i64>, authors: Vec<String>, via: Option<String> }`
- **`LyricsRequest`**: `{ video_id: String, title: String, artists: String, album: String, duration: u64, searched: bool }`
- **`ProviderInfo`**: `{ id: &'static str, name: &'static str, on: bool }`

### Frontend (`ui/src/lib/api.ts` & `ui/src/lib/lyricvoices.ts`)
- `ui/src/lib/api.ts` mirrors `LyricWord`, `LyricLine`, `Lyrics`, `LyricsTrack`, and `LyricsProvider`.
- `voices(lines)` in `ui/src/lib/lyricvoices.ts` computes `Voice[] | null` once per lyric (`$derived`), assigning duet alignment (`far: boolean` for even/odd `v1`/`v2`... agents, excluding `v1000`), splitting lead vs `bg` word runs (`runsOf`), and computing `until` (maximum `end_ms` of background words so an overlapping line stays lit).

---

## D. Synchronization

1. **Backend Position Stream (`src-tauri/src/lib.rs`)**: `spawn_event_pump` receives `PlayerEvent::Position(p)` from `mpv` and passes it through `PositionThrottle`, emitting Tauri `"position"` events at **~4 Hz** (`dt >= 250ms`) or **immediately** on discontinuities (`|pos - last_pos| > dt + 0.75s`, such as seeking or track changes) and pauses.
2. **Frontend Clock (`ui/src/lib/player.svelte.ts`)**: Updates `playback.position = p` and `playback.positionAt = performance.now()`.
3. **Frame-Rate Interpolation (`ui/src/lib/components/LyricsView.svelte`, `CoverLyric.svelte`)**:
   - When `!playback.paused && needsFrameClock` (visible, synced, and either word-timed or `enhancedLyricsLineSync` enabled), a `requestAnimationFrame` loop interpolates `interpolatedPosSecs` from `playback.position + ((performance.now() - playback.positionAt) / 1000) * playback.speed`.
   - Line-synced-only lyrics (without `enhancedLyricsLineSync`) skip the rAF loop and update on the 4 Hz `playback.position` ticks.
   - `posMs = interpolatedPosSecs * 1000 - offsetMs` (positive `offset_ms` delays lyrics).
4. **Active Line & Lingering (`lineAt`, `LyricsView.svelte`)**:
   - `lineAt(ms)` scans `lyrics.lines` in order, skipping `undefined` `time_ms`, returning the last index with `time_ms <= ms` (`-1` before the first cue).
   - `scrollIndex = lineAt(posMs + 500)` leads the active highlight by **500 ms** so the target line scrolls into view slightly ahead of vocals.
   - `lingering` inspects up to 3 preceding lines (`activeIndex - 1` to `activeIndex - 3`) and keeps a line lit if `posMs < voice[j].until`.
5. **Seek & User Scroll**:
   - Clicking a line calls `seekTo(line)`, optimistically updating `playback.position`, resetting `userScrollUntil = 0`, and invoking `api.seek(secs)`.
   - User wheel/touch/pointer interaction (`onUserScroll`) cancels `springRaf` and pauses auto-scroll for `3000ms`.

---

## E. Lyrics Display and Rendering

### View Containers
- **Side Panel / Expanded Drawer (`ui/src/lib/components/SidePanels.svelte`)**: Mounts a single `<LyricsView expanded={isExpanded} visible={lyricsOpen && !ui.settingsOpen} />`, preserving instance state across dock/expand toggles.
- **Now Playing Tab (`ui/src/lib/components/NowPlaying.svelte`)**: Mounts `<LyricsView expanded={big} />` when `np.tab === 'lyrics'`.
- **Full Screen (`ui/src/lib/components/FullScreen.svelte`)**: Lazily mounts `<LyricsView expanded visible={open && lyricsShown} ... />` (`{#if everLyrics}`) and hides via `opacity`/`inert` when closed, preserving state.
- **Mini Player (`ui/src/lib/components/MiniPlayer.svelte`)**: Mounts `<LyricsView compact />` (220px column, no footer/scrollbar) when `tab === 'lyrics'` (default `'queue'`).
- **Cover Lyric (`ui/src/lib/components/CoverLyric.svelte`)**: Renders a 2-line height-clamped lyric slot beneath album artwork in `NowPlaying`.

### Styling & Word Rendering
- Active line uses `text-foreground scale-100 opacity-100` with primary `text-shadow`; past lines use `opacity-55` (dark `opacity-40`) `scale-[0.93]`; upcoming lines use `opacity-85` (dark `opacity-65`) `scale-[0.93]`. Optional `blurLyrics` applies distance-based `--line-blur` when `expanded && !scrolling`.
- Word-by-word sweep (`sweep` in `ui/src/lib/animations.ts`) uses `background-clip: text` (`-webkit-text-fill-color: transparent`) with a per-frame `linear-gradient(90deg, ...)` inline `background-image`. Unsung/sung words outside the active window return constant strings so only the active word's inline style mutates per frame.

---

## F. Animation and Transitions

- **Spring Auto-Scroll (`LyricsView.svelte`, `ui/src/lib/animations.ts`)**: Uses a symplectic Euler spring (`LYRICS_SCROLL_SPRING`: `stiffness: 170`, `damping: 23`) driving `box.scrollTo({ top, behavior: 'instant' })` per rAF tick, plus per-row staggered `lagSpring` `translate3d(0, y, 0)` drift on visible rows (`relTop` within `[-40, clientHeight + 40]`).
- **Held Notes (`ui/src/lib/animations.ts`, `ui/src/routes/layout.css`)**: Words `>= 1000ms` in separable scripts (≤ 12 graphemes) split into per-letter `.lyric-held` spans using CSS `@keyframes lyric-held` (`translate` + `scale`) plus a duplicated `.lyric-halo` layer on dark themes (animating `opacity: 0 → 0.999` with static `text-shadow`, GPU-composited).
- **Enhanced Lyrics (`LyricsView.svelte`)**: When `appearance.enhancedLyrics` is enabled, `getEnhancedWordStyle` adds per-frame `translate3d(...)` (`slide`, `bounce`, `float`, `wave`, `pop`) and `word`/`crisp`/`accent` gradient styles; `enhancedLyricsLineSync` synthesizes word timings for line-synced lyrics in `getLineWords`.
- **CoverLyric Handoff (`CoverLyric.svelte`)**: Uses a custom Svelte `handoff` transition (`translate: 0 ±35%`, `opacity`, `blur`).
- **Frontend vs Backend**: All animations and frame interpolation run on the frontend (`requestAnimationFrame` + CSS `@keyframes`); the backend only supplies ~4 Hz position ticks and discontinuity events.

---

## G. Mini-Player and Full-Player Behavior

- **Full-Screen Player (`FullScreen.svelte`)**: Uses `{#if everLyrics}` and toggles `opacity`/`inert`, so `LyricsView` stays mounted, preserving scroll position, active-line state, and fetched lyrics across open/close transitions.
- **Side Panel (`SidePanels.svelte`)**: Keeps one `<LyricsView>` mounted across docked/expanded transitions.
- **Mini-Player (`MiniPlayer.svelte`)**: Runs in a separate Tauri webview window (`mini`), so it maintains its own `nowLyrics` and `LyricsView` instance (reading from the shared SQLite `lyrics_cache` via IPC). Preferences (`lyrics_romanized_v2`, `lyrics_translated`, `lyrics_size`) sync across windows via `window.addEventListener('storage', ...)`.

---

## H. Caching and State

- **Persistent SQLite Cache (`src-tauri/src/db.rs`)**:
  - Table: `lyrics_cache(video_id TEXT PRIMARY KEY, lyrics TEXT, fetched_at INTEGER NOT NULL)`.
  - **Hits**: Serialized `Lyrics` JSON (without `romanize::fill` output); **never expire**.
  - **Misses**: Stored as `lyrics = NULL`; expire after `24h` (`MISS_TTL_SECS`).
  - **Pinning & Offsets**: `choose_source` and `set_offset` set `pinned: true` in the cached JSON.
  - **Invalidation**: Changing `lyrics_providers` or `lyrics_prefer_words` in `commands.rs` calls `db.clear_lyrics_cache()`, deleting all `NULL` and non-pinned rows (`CLEAR_LYRICS`). `delete_lyrics` removes even pinned rows when reverting to Automatic.
- **In-Memory Window State (`ui/src/lib/nowlyrics.svelte.ts`)**:
  - `nowLyrics` (`$state({ id, lyrics })`) shares the current track's lyrics between `CoverLyric` and `LyricsView` in the same window; `pending` deduplicates concurrent `getLyrics` IPC calls for the same `videoId`.

---

## I. Performance

- **Existing Optimizations**: `needsFrameClock` disables the rAF loop when paused, hidden, unsynced, or line-synced-only; `sweep()` short-circuits outside a word's active window; `lineWordCache` and `voice` are `$derived` once per lyric.
- **Remaining Bottlenecks**:
  1. `LyricsView.svelte` `glide()` runs `querySelectorAll("[data-line]")` on scroll target changes and interleaves layout reads (`offsetTop`, `offsetHeight`, `scrollHeight`, `clientHeight`) with `scrollTo` / `row.style.transform` writes in the rAF tick.
  2. `lineAt(ms)` performs a linear scan from index `0` on every frame for both `activeIndex` and `scrollIndex`.
  3. `getEnhancedWordStyle` allocates new `linear-gradient(..., color-mix(...))` and `translate3d(...)` strings for every word on the active/lingering line per frame when `enhancedLyrics` is enabled.
  4. `romanize::fill` is not cached in SQLite, so cache hits for non-Latin tracks re-run `lindera` / `pinyin` / `deunicode` on every `get_lyrics` IPC call.

---

## J. Architecture Overview

```mermaid
flowchart TD
    A["UI Request (LyricsView / CoverLyric / nowLyrics.svelte.ts)"] --> B["Tauri IPC: get_lyrics (commands.rs)"]
    B --> C{"source: Some(id)?"}
    C -- Yes --> D["preview() (single provider, uncached)"]
    C -- No --> E["cached_or_fetched() (SQLite lyrics_cache)"]
    E -- "Hit (non-null JSON)" --> K["romanize::fill() (src-tauri/src/romanize.rs)"]
    E -- "Miss / Expired NULL" --> F["resolve() via InnerTube (non-local only)"]
    F --> G["fetch() staggered 300ms FuturesOrdered (11 providers)"]
    G --> H["parse_lrc_or_ttml / parse_kugou_krc / plain_from_text"]
    H --> I["from_parsed() + unsync_flat() normalization"]
    I --> J["Cache JSON or 24h NULL miss in SQLite"]
    J --> K
    D --> H
    K --> L["Lyrics JSON -> UI ($derived voices + lineWordCache)"]
    M["mpv PlayerEvent::Position -> PositionThrottle (~4 Hz / seek)"] --> N["playback.position + performance.now()"]
    N --> O["rAF Interpolation (needsFrameClock) -> posMs - offset_ms"]
    L --> P["lineAt(posMs) & lineAt(posMs + 500) + lingering"]
    O --> P
    P --> Q["LyricsView / CoverLyric Render + Spring Scroll + Word Sweep"]
```

---

## K. File Reference Index

| File | Role |
|---|---|
| `src-tauri/src/lyrics.rs` | Provider cascade (`fetch`, `preview`), all 11 provider clients, TTML/eLRC/LRC/KRC/JSON/plain parsers, normalization, `Lyrics` data models |
| `src-tauri/src/romanize.rs` | Post-fetch morphological romanization (`lindera`, `wana_kana`, `pinyin`, `deunicode`, `any_ascii`) and word-timing split |
| `src-tauri/src/commands.rs` | Tauri IPC handlers (`get_lyrics`, `choose_lyrics_source`, `set_lyrics_offset`, `delete_lyrics`, settings cache invalidation) |
| `src-tauri/src/db.rs` | SQLite `lyrics_cache` persistence, 24h miss TTL, pinning, and `clear_lyrics_cache` |
| `src-tauri/src/lib.rs` | `PositionThrottle` and `spawn_event_pump` emitting ~4 Hz `"position"` events from `mpv` |
| `crates/innertube/src/endpoints.rs` | InnerTube `lyrics_timed` (`IOS_MUSIC`) and `lyrics_plain` (`WEB_REMIX`) endpoints |
| `crates/innertube/src/models/lyrics.rs` | InnerTube timed/plain lyrics response models |
| `ui/src/lib/api.ts` | TypeScript `Lyrics`/`LyricLine`/`LyricWord` types and Tauri `invoke` wrappers |
| `ui/src/lib/nowlyrics.svelte.ts` | In-memory shared `nowLyrics` state and in-flight IPC deduplication |
| `ui/src/lib/lyricvoices.ts` | Duet alignment (`far`), lead/background run splitting (`runsOf`), and `until` linger calculation |
| `ui/src/lib/animations.ts` | `sweep()` word gradient, `splitHeldGraphemes()`, `LYRICS_SCROLL_SPRING`, `lagSpring` |
| `ui/src/lib/player.svelte.ts` | `playback.position` and `playback.positionAt` clock state |
| `ui/src/lib/components/LyricsView.svelte` | Primary synced/plain lyrics renderer, rAF clock, spring scroll, word sweep, enhanced modes |
| `ui/src/lib/components/CoverLyric.svelte` | 2-line artwork-adjacent synced lyric display with `handoff` transition |
| `ui/src/lib/components/LyricsSourcePicker.svelte` | Per-provider preview & pinning modal |
| `ui/src/lib/components/SidePanels.svelte` | Docked/expanded side panel hosting `LyricsView` |
| `ui/src/lib/components/NowPlaying.svelte` | Now Playing view hosting `CoverLyric` and tabbed `LyricsView` |
| `ui/src/lib/components/FullScreen.svelte` | Full-screen player hosting persistent lazy `LyricsView` |
| `ui/src/lib/components/MiniPlayer.svelte` | Separate-window compact `LyricsView` host |
| `ui/src/routes/layout.css` | `.lyric-held` and `.lyric-halo` CSS keyframe animations |
