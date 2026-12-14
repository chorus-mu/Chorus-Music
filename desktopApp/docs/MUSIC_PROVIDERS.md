# ChorusDeck Music Provider Architecture (`docs/MUSIC_PROVIDERS.md`)

## 1. Overview & Provider Philosophy

ChorusDeck is designed to be an account-free, modular music streaming and local audio player. To support this without tightly coupling the core playback engine to any single remote backend, ChorusDeck defines an extensible **Music Provider Interface** ([ADR-003](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-003)).

The provider abstraction is located in `src-tauri/src/providers/` and decouples:
1. **Catalog Search & Discovery** (tracks, artists, albums)
2. **Metadata Normalization** (unified `ProviderTrack` structure)
3. **Stream Resolution** (fetching playable audio stream URLs and quality metrics)

---

## 2. Core Provider Trait

Located in `src-tauri/src/providers/mod.rs`:

```rust
pub trait MusicProvider: Send + Sync {
    /// Return the provider's unique identifier (e.g. "innertube", "local").
    fn id(&self) -> &'static str;

    /// Return display name for UI presentation.
    fn display_name(&self) -> &'static str;

    /// Check if the provider can resolve streams for a given track id or URI.
    fn can_handle(&self, track_id: &str) -> bool;

    /// Search for tracks across the provider's catalog.
    fn search(&self, query: &str) -> impl std::future::Future<Output = Result<Vec<ProviderTrack>, String>> + Send;

    /// Resolve a playable audio stream for a track ID.
    fn resolve_stream(&self, track_id: &str) -> impl std::future::Future<Output = Result<ResolvedAudioStream, String>> + Send;
}
```

### Unified Data Types

```rust
#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ProviderTrack {
    pub id: String,
    pub title: String,
    pub artists: Vec<String>,
    pub album: Option<String>,
    pub duration_secs: Option<i64>,
    pub thumbnail_url: Option<String>,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
pub struct ResolvedAudioStream {
    pub url: String,
    pub itag: i64,
    pub expires_at: i64,
    pub loudness_db: Option<f64>,
}
```

---

## 3. Implemented Providers

### 3.1 `InnerTubeProvider` (Unauthenticated Internet Streaming)
- **Module:** `src-tauri/src/providers/innertube_provider.rs`
- **Catalog:** YouTube Music catalog via the InnerTube API in strict **guest mode**.
- **Authentication:** `None`. Operates with empty cookie jars and no user identity. Generates anonymous `visitor_data` tokens and BotGuard PoTokens in a sandboxed Deno DOM environment.
- **Handling:** Handles standard 11-character video IDs (`can_handle` returns `true` if not prefixed with `local:`).
- **Stream Formats:** Opus (itag 251, ~160 kbps), AAC (itag 140, 128 kbps), WebM audio.

### 3.2 `LocalAudioProvider` (Offline Filesystem)
- **Module:** `src-tauri/src/providers/local_provider.rs`
- **Catalog:** Local user folders scanned recursively on disk.
- **Handling:** Handles track IDs prefixed with `local:` or valid filesystem paths.
- **Supported Codecs:** FLAC (lossless), MP3, WAV, AAC, M4A, ALAC, OGG Vorbis, OPUS.
- **Metadata Extraction:** Handled via `lofty` / tag readers extracting title, artist, album, track number, disc number, embedded artwork, and ReplayGain / loudness normalization tags.

---

## 4. Multi-Client Stream Resolution Pipeline

When an internet stream is requested by the playback engine:
1. **Cache Lookup:** Check `stream_url_cache` in `chorusdeck.sqlite`. If a stream URL is cached and unexpired, reuse it immediately for zero-latency start.
2. **Multi-Client Fallback Chain:**
   - **Primary Client:** `WEB_REMIX` (rich metadata + high bitrate Opus).
   - **Secondary Fallback:** `ANDROID` / `IOS` client profiles (bypasses geographical or web client restrictions).
   - **Tertiary Fallback:** `TV_HTML5` / `VISIONOS` client tokens.
3. **Decipher & PoToken Binding:** If signature cipher or BotGuard challenge is present, solver runs within `rustypipe-botguard` to mint an acceptable PoToken.
4. **Cache & Play:** The resolved stream URL is cached with its expiration timestamp and fed directly into `mpv`.

---

## 5. Adding New Providers

ChorusDeck's provider architecture is designed for community expansion (e.g. Subsonic, Jellyfin, Navidrome, Bandcamp):

1. Create `src-tauri/src/providers/<provider_name>.rs`.
2. Implement `MusicProvider` for `<ProviderStruct>`.
3. Register the provider in `src-tauri/src/providers/mod.rs`.
4. Add the provider selection toggle in ChorusDeck Settings.
