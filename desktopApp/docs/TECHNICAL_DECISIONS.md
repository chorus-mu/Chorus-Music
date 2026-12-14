# ChorusDeck — Architecture Decision Records (ADRs)

> **Document Version:** 1.0.0  
> **Date:** November 20, 2026  
> **Status:** Approved Architectural Foundations  

---

## ADR-001: Total Removal of User Sign-in & Authentication Scrapers

### Status: Accepted
### Context:
The inherited application relies on Google sign-in by spawning an embedded webview (`src-tauri/src/session.rs`), spoofing desktop browser User Agents, and intercepting Google/YouTube cookies (`SAPISID`, `__Secure-*SIDTS`). This approach introduces:
1. Severe fragility when Google updates authentication or detects automated webviews ("browser or app may not be secure" blocks).
2. Privacy compromises by managing and storing live Google credentials in local files.
3. Code bloat across the frontend and backend (multi-account switchers, channel pickers, auth state listeners).

### Decision:
1. Eradicate `src-tauri/src/session.rs` and all associated Tauri IPC commands (`sign_in`, `sign_out`, `get_accounts`, etc.).
2. Delete the `accounts` table from the local database.
3. Configure `crates/innertube` to exclusively use anonymous guest sessions (`Session::guest` with ephemeral `VISITOR_INFO1_LIVE` cookies).
4. Remove all sign-in buttons, account dropdowns, avatar badges, and login-wall checks from the UI.
5. The application will launch straight into the music player and discovery interface in under 1 second.

### Consequences:
- **Positive:** Maximum privacy, zero credential risk, instant startup, simplified state machine, zero "account expired" errors.
- **Trade-off:** Cloud-synced user playlists cannot be loaded automatically from Google; users manage local playlists or import standard formats (M3U, JSON, Spotify export).

---

## ADR-002: Local-First Relational Database Architecture

### Status: Accepted
### Context:
The inherited SQLite setup in `src-tauri/src/db.rs` relies on unindexed queries, raw `ALTER TABLE` statements inside initialization blocks, and lacks strict normalization for artists, albums, genres, and audio files.

### Decision:
1. Transition the database to a formally versioned migration runner (`PRAGMA user_version` with discrete migration stages).
2. Retain `rusqlite` bundled with SQLite 3.45+ and enable Write-Ahead Logging (`PRAGMA journal_mode=WAL`) and `PRAGMA synchronous=NORMAL`.
3. Separate cached network metadata from permanent user assets:
   - **Permanent User Tables:** `local_tracks`, `local_playlists`, `local_playlist_tracks`, `listens`, `favorites`, `user_preferences`.
   - **Disposable Cache Tables:** `stream_url_cache`, `lyrics_cache`, `metadata_cache`.
4. Ensure all database operations succeed offline with zero network pings.

### Consequences:
- **Positive:** Crash-resilience, instant querying, proper referential integrity, and isolated user data that survives network disconnects.

---

## ADR-003: Extensible Provider-Agnostic Music Discovery Architecture

### Status: Accepted
### Context:
The original codebase hardcoded all music searches, album browsing, and streaming URL lookups to YouTube InnerTube endpoints. This creates vendor lock-in and prevents integrating other legitimate audio streams, podcasts, internet radio, or independent artists.

### Decision:
1. Define a standardized Rust trait `MusicProvider`:
   ```rust
   #[async_trait]
   pub trait MusicProvider: Send + Sync {
       fn id(&self) -> &'static str;
       fn name(&self) -> &'static str;
       async fn search(&self, query: &str) -> Result<SearchResults, ProviderError>;
       async fn get_album(&self, id: &str) -> Result<AlbumPage, ProviderError>;
       async fn get_artist(&self, id: &str) -> Result<ArtistPage, ProviderError>;
       async fn resolve_stream(&self, id: &str) -> Result<StreamInfo, ProviderError>;
   }
   ```
2. Wrap `crates/innertube` as the default `InnerTubeProvider` implementing this interface.
3. Introduce an adapter registry allowing addition of legitimate streaming providers (e.g. Jamendo, Free Music Archive, SomaFM radio, Bandcamp discovery).
4. Enforce legal and technical boundaries: only use documented APIs or sources permitting the intended streaming use; never bypass DRM, paywalls, or platform restrictions.

### Consequences:
- **Positive:** Decoupled discovery infrastructure; future-proof provider expansion; modular testing with mock providers.

---

## ADR-004: Decoupled High-Fidelity Audio Playback Engine

### Status: Accepted
### Context:
Audio playback is driven by `crates/player` via `libmpv2`. While the underlying wrapper is performant, high-level queue transitions were entangled with YouTube video IDs and googlevideo CDN error recovery logic.

### Decision:
1. Retain `crates/player` and its dual-deck crossfading architecture (`Decks`).
2. Generalize track loading to accept a normalized URI (`file:///path/to/song.flac` or `http://127.0.0.1:proxy/stream`).
3. Ensure the queue orchestrator seamlessly handles mixed queues (e.g., local FLAC followed by a remote stream).
4. Isolate the loopback proxy (`audioproxy.rs`) so it transparently buffers audio chunks and standardizes HTTP headers before feeding MPV.

### Consequences:
- **Positive:** Uninterrupted playback across all UI route navigations; seamless local and internet music transitions.

---

## ADR-005: Original ChorusDeck Design System & UI Language

### Status: Accepted
### Context:
The inherited UI borrowed heavily from the YouTube Music interface (mood chips, shelf carousels, account badges). ChorusDeck requires an original, refined desktop design that feels like a precision audio workstation.

### Decision:
1. Build a distinctive visual identity:
   - **Theme Tone:** Deep Obsidian slate (`#0B0E14`) paired with energetic Cyan/Emerald acoustic accents (`#00E5FF` / `#10B981`).
   - **Typography:** Clean sans-serif hierarchy (Geist / Inter / Outfit).
   - **Layout:** Sleek left-side rail navigation, persistent high-precision deck player bar at the bottom, and flexible multi-panel workspaces (queue, synchronized lyrics, audio EQ).
2. Avoid generic gradients, heavy glassmorphism, or AI-dashboard cliches.
3. Enforce strict WCAG 2.2 AA contrast compliance and support custom user accent theming.

---

## ADR-006: Open-Source Licensing & Attribution Integrity

### Status: Accepted
### Context:
The inherited code is licensed under GPL-3.0-or-later. ChorusDeck transforms the codebase into an original product while honoring all legal obligations.

### Decision:
1. Preserve the top-level `LICENSE` file (GNU General Public License v3.0).
2. Maintain `THIRD-PARTY-NOTICES.md` detailing all inherited and third-party libraries (Rust crates, npm packages, font licenses).
3. Clearly state the origin and transformation history in documentation without misrepresenting upstream work or removing copyright notices.
