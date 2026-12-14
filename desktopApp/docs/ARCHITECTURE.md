# ChorusDeck — System Architecture Documentation (C4 Model)

> **Document Version:** 1.0.0  
> **Date:** November 20, 2026  
> **Status:** Architecture Blueprint  
> **Architecture Pattern:** Local-First Hybrid Desktop Application (Tauri v2 + Rust + Svelte 5)  

---

## 1. Overview & Architectural Principles

**ChorusDeck** is an independent, account-free, local-first desktop music application engineered for high-performance audio playback, local library organization, and internet music discovery.

### Architectural Core Tenets:
1. **Local-First & Account-Free:** The application requires zero registration, zero accounts, and zero cloud synchronization credentials to function. User preferences, playlists, playback history, and metadata caches reside entirely on the local machine in SQLite.
2. **Hybrid Music Engine:** ChorusDeck handles both locally stored audio files (FLAC, MP3, AAC, OGG, WAV, ALAC) and legitimate remote streaming sources through a unified, provider-agnostic domain model.
3. **Strict Separation of Concerns:** The playback engine is strictly decoupled from UI views and remote stream resolvers. Navigation never interrupts audio playback.
4. **Resilient Offline Mode:** The UI seamlessly degrades to local playback when offline, preserving instant access to imported files, cached metadata, and offline playlists.
5. **Deterministic IPC Boundaries:** All communication between the frontend renderer and the Rust core occurs across typed, validated Tauri IPC channels. Stream URLs are never leaked or handled in the browser context.

---

## 2. Level 1: System Context Diagram

The following diagram illustrates how ChorusDeck interacts with the user, the local operating system, and external network services.

```mermaid
flowchart TD
    User["Desktop User (Listener)"]
    ChorusDeck["ChorusDeck Desktop Application\n(Tauri v2 + Rust Core + Svelte 5)"]
    LocalFS["Local Filesystem\n(Audio Files: MP3, FLAC, WAV, AAC)"]
    LocalDB["Local Database\n(SQLite / rusqlite)"]
    StreamingProviders["Internet Streaming & Discovery\n(YouTube / InnerTube, Web Services)"]
    MetadataProviders["Lyrics & Metadata Services\n(LRCLIB, MusicBrainz, Open APIs)"]
    OSMedia["Operating System Media Controls\n(Windows SMTC, MPRIS / D-Bus, macOS NowPlaying)"]

    User -->|Interacts with UI| ChorusDeck
    ChorusDeck -->|Reads & Scans Audio Tags| LocalFS
    ChorusDeck -->|Persists Playlists, History & Settings| LocalDB
    ChorusDeck -->|Streams Audio & Fetches Catalog| StreamingProviders
    ChorusDeck -->|Fetches Synchronized Lyrics| MetadataProviders
    ChorusDeck -->|Reports Playback State & Hotkeys| OSMedia
```

---

## 3. Level 2: Container Diagram

ChorusDeck consists of four primary software containers executing within a single desktop process boundary:

```mermaid
flowchart LR
    subgraph ChorusDeck Desktop Runtime
        Renderer["Frontend Container\n(SvelteKit 2 + Svelte 5 Runes + Tailwind v4)\nWebView2 / WebKitGTK / WKWebView"]
        RustIPC["Tauri IPC Command Layer\n(commands.rs & State Manager)"]
        AudioCore["Audio Engine Container\n(crates/player + libmpv2 runtime)"]
        LocalData["Persistence Container\n(src-tauri/src/db.rs - rusqlite WAL)"]
        ProviderCore["Provider & Discovery Engine\n(crates/innertube + Provider Adapters)"]
        AudioProxy["Local Loopback Audio Proxy\n(Hyper HTTP Server - 127.0.0.1)"]
    end

    Renderer <-->|Asynchronous IPC (JSON / serde)| RustIPC
    RustIPC -->|Dispatches Commands| AudioCore
    RustIPC <-->|Reads & Writes| LocalData
    RustIPC <-->|Queries Search & Feeds| ProviderCore
    ProviderCore -->|Resolves Audio Stream URL| AudioCore
    AudioCore -->|Streams via Local Proxy| AudioProxy
    AudioProxy -->|Fetches Remote Chunks| Internet[Internet Audio CDNs]
```

### Container Specifications:

1. **Frontend Container (`ui/`):**
   - Single-Page Application built with Svelte 5 runes (`$state`, `$derived`, `$props`, `$effect`).
   - Uses `bits-ui` headless primitives with TailwindCSS v4 design tokens.
   - Completely client-side rendered; loads via Tauri's asset protocol in production and Vite dev server in development.
2. **Tauri IPC Command Layer (`src-tauri/src/commands.rs`):**
   - Validates UI requests, enforces rate-limiting, and orchestrates calls between the database, the audio player, and remote providers.
   - Manages global state in `AppState` wrapped in thread-safe `Arc<RwLock<T>>` and `Arc<Mutex<T>>`.
3. **Audio Engine (`crates/player`):**
   - Direct bindings to `libmpv2` with multi-deck crossfading support (`Decks`).
   - Low-latency real-time DSP effects (Rubberband pitch/tempo shifting, 10-band equalization, and spatial reverb).
   - Autonomous background event thread emitting `Position`, `Duration`, `Playing`, and `TrackEnded` events.
4. **Persistence Layer (`src-tauri/src/db.rs`):**
   - Embedded SQLite engine utilizing Write-Ahead Logging (`WAL`) mode for non-blocking concurrent reads.
   - Versioned database migrations enforcing referential integrity.
5. **Provider & Discovery Engine (`crates/innertube` & `providers/`):**
   - Independent provider subsystem delivering catalog search, album browsing, artist discographies, and audio stream resolution.

---

## 4. Level 3: Component Diagram (Core Subsystems)

```mermaid
flowchart TD
    subgraph UI Subsystems
        Nav[Sidebar Navigation]
        PlayerBar[Deck Player Bar]
        HomeView[Home Feed & Recents]
        LibraryView[Unified Library Manager]
        SearchView[Universal Search]
        LyricsView[Synchronized Lyrics Panel]
    end

    subgraph Rust Core Services
        StateMgr[AppState Coordinator]
        Orchestrator[Queue & Playback Orchestrator]
        DBService[SQLite Database Service]
        LocalScanner[Local File Scanner & Tag Extractor]
        LyricsService[Multi-Source Lyrics Resolver]
        ProviderRegistry[Music Provider Registry]
    end

    subgraph Engine & Hardware
        MPV[MPV Player Pipeline]
        OSIntegrations[SMTC / Tray / Global Hotkeys]
    end

    PlayerBar -->|IPC: play, pause, seek, volume| Orchestrator
    HomeView -->|IPC: get_home, get_recent| StateMgr
    LibraryView -->|IPC: scan_directory, get_local_tracks| LocalScanner
    LibraryView -->|IPC: get_playlists, create_playlist| DBService
    SearchView -->|IPC: search_all| ProviderRegistry
    LyricsView -->|IPC: get_lyrics| LyricsService

    Orchestrator -->|Queue Advancement| MPV
    Orchestrator -->|Track Updates| OSIntegrations
    Orchestrator -->|Persist History| DBService
    ProviderRegistry -->|Stream Resolution| Orchestrator
    LocalScanner -->|Index Audio Files| DBService
```

---

## 5. Domain Models & Data Flow

### 5.1 Unified Track Abstraction (`SongItem`)
Every audio asset in ChorusDeck conforms to a single normalized structure regardless of origin:

```rust
pub struct SongItem {
    pub video_id: String,           // Unique identifier: "yt-{id}" or "local-{hash}"
    pub title: String,              // Track title
    pub artists: Vec<ArtistItem>,   // Primary and featured artists
    pub album: Option<AlbumItem>,   // Album metadata
    pub duration_secs: Option<u32>, // Track length
    pub thumbnail: Option<String>,  // Cover artwork URL or local file path
    pub source: AudioSourceType,    // LocalFile | InternetStream
    pub local_path: Option<String>, // Absolute path if local
}
```

### 5.2 Stream Playback Sequence

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as Svelte UI (PlayerBar)
    participant IPC as Tauri IPC (commands.rs)
    participant Orch as Orchestrator
    participant Prov as MusicProvider
    participant DB as SQLite DB
    participant Audio as MPV Player (crates/player)

    User->>UI: Clicks track to play
    UI->>IPC: invoke("play", { item })
    IPC->>Orch: play_song(item)
    Orch->>DB: Record in history (listens table)
    alt Track is Local File
        Orch->>Audio: loadfile(local_path)
    else Track is Internet Stream
        Orch->>Prov: resolve_stream_url(video_id)
        Prov-->>Orch: Stream URL + expiry + itag
        Orch->>Audio: loadfile("http://127.0.0.1:proxy/...")
    end
    Audio-->>Orch: PlayerEvent::Playing(true)
    Orch-->>UI: emit("playback-state", { playing: true, ... })
    Audio-->>UI: Realtime Position updates (60fps animation frame)
```

---

## 6. Security & Sandboxing Constraints

1. **Local-Only Audio Proxy:** `audioproxy.rs` and `videoproxy.rs` bind exclusively to `127.0.0.1` on random high ports with secret one-time authorization tokens. No network interfaces outside `localhost` are exposed.
2. **Asset Protocol Scoping:** Tauri's asset protocol (`asset://`) is strictly scoped to designated music directories configured by the user in Settings.
3. **No Credential Harvesting:** ChorusDeck holds no user passwords or external account secrets. Guest streaming sessions use ephemeral, anonymized tokens with no persistent identity.
4. **C4 Code Standard:** Zero usage of unconstrained `unsafe` blocks outside well-tested FFI calls in `libmpv2` and Windows API interop.
