<div align="center">

<img src="./src-tauri/icons/128x128@2x.png" alt="ChorusDeck Logo" width="128" height="128">

# ChorusDeck

**Independent, local-first, privacy-focused desktop music player with cloud streaming and audiophile local playback.**  
*Crafted with Rust, Tauri v2, libmpv, and Svelte 5 Runes.*

<p align="center">
  <img alt="Project Status" src="https://img.shields.io/badge/Status-Active%20Development-amber?style=for-the-badge&logo=git&logoColor=white">
  <img alt="Platform" src="https://img.shields.io/badge/Platform-Windows%20%7C%20Linux%20%7C%20macOS-00E5FF?style=for-the-badge">
  <img alt="Architecture" src="https://img.shields.io/badge/Architecture-Local--First%20%26%20Account--Free-blueviolet?style=for-the-badge">
  <img alt="Engine" src="https://img.shields.io/badge/Engine-libmpv-critical?style=for-the-badge&logo=vlc&logoColor=white">
  <img alt="Tauri 2" src="https://img.shields.io/badge/Tauri_2-24C8D8?style=for-the-badge&logo=tauri&logoColor=white">
  <img alt="Rust" src="https://img.shields.io/badge/Rust-000000?style=for-the-badge&logo=rust&logoColor=white">
  <img alt="License" src="https://img.shields.io/badge/License-GPL--3.0--or--later-10B981?style=for-the-badge">
</p>

</div>

---

> [!WARNING]
> ### 🚧 Active Development Notice
> **ChorusDeck is currently under active development.**  
> Architecture, playback features, lyrics integrations, and user interfaces are rapidly evolving. APIs and internal structures may change. Bug reports, feature suggestions, and contributions are warmly welcome!

---

## ✨ Overview

**ChorusDeck** is a fast, lightweight, and completely private desktop music application designed to solve the modern streaming dilemma: forced account creation, aggressive telemetry, cookie harvesting, and memory-heavy Electron runtimes.

ChorusDeck pairs **unauthenticated, guest-mode cloud streaming** with a high-performance **local offline audio engine**. Your listening history, playlists, favorites, and analytics stay 100% on your machine in an open SQLite database. No login is ever required.

```mermaid
flowchart LR
    subgraph UI ["Frontend (Svelte 5 Runes + Tailwind CSS)"]
        A[DeckAcoustic UI] --> B[Player & Controls]
        A --> C[Dual-Line Lyrics View]
        A --> D[Library & Queue Manager]
    end

    subgraph Core ["Rust Tauri Core (src-tauri)"]
        E[Tauri IPC Bridge]
        F[Audio Deck Engine]
        G[Lyrics Provider Cascade]
        H[Romanization Engine]
        I[Local SQLite DB]
    end

    subgraph Backend ["Native Hardware & External Services"]
        J[libmpv Audiophile Core]
        K[Cloud Audio Streams]
        L[Local Audio Files]
        M[11x Lyrics Providers]
    end

    B <--> E
    C <--> E
    D <--> E

    E --> F
    E --> G
    E --> I

    F --> J
    J --> K
    J --> L
    G --> H
    G --> M
```

---

## 🎵 Key Features

<table>
<tr>
<td width="50%" valign="top">

### 🎧 Audiophile Playback Engine
* **High-Performance `libmpv` Core:** Ultra-low latency, low memory footprint, and bit-perfect hardware audio rendering.
* **Dual-Deck Crossfade:** Smooth, configurable crossfading (0–12 seconds) across two independent playback decks.
* **True Gapless Playback:** Lookahead track preloading eliminates silence between songs during live concerts and concept albums.
* **Loudness Normalization:** Integrated EBU R128 and ReplayGain for unified volume levels across sources.
* **Real-Time DSP Effects:** 10-band parametric equalizer, pitch shifting ($\pm 12$ semitones), tempo scaling without pitch distortion, and reverb.
* **Comprehensive Format Support:** Native decoding for FLAC, WAV, ALAC, MP3, AAC, OGG Opus/Vorbis, and more.

</td>
<td width="50%" valign="top">

### 🔒 100% Local-First & Account-Free
* **Zero Registration:** Start listening immediately. No Google account, passwords, or personal data required.
* **Local SQLite Database (`chorusdeck.sqlite`):** Playlists, listening history, scrobbles, and settings never leave your computer.
* **Universal Library Backup:** Complete one-click JSON export and atomic database restore.
* **Seamless Legacy Migration:** Automatically imports and upgrades playlists and preferences from previous desktop music players.
* **Zero Telemetry:** No tracking, no diagnostic beacons, no phone-home servers, and no advertising.

</td>
</tr>
<tr>
<td width="50%" valign="top">

### 📜 Dual-Line Synced Lyrics & Karaoke
* **11-Provider Fallback Cascade:** Automatically queries LRCLIB, QQ Music, Kugou, Binimum, Paxsenix, Unison, LyricsPlus, SimpMusic, Boidu, Musixmatch, and YouTube Music.
* **Dual-Line Display by Default:** Displays original native script alongside real-time phonetic pronunciation (Romaji, Pinyin, Hangul, Devanagari) without manual toggling.
* **Word-by-Word Syllable Animations:** Real-time character/word sweeps for karaoke (TTML, KRC, QRC, ELRC).
* **Anti-Scraping Honeypot Defense:** Built-in validation filters out scrambled anti-bot responses and verifies track accuracy.
* **Integrated Lyrics Editor:** Visual interface to offset, sync, edit, and export `.lrc` files.

</td>
<td width="50%" valign="top">

### 🎨 DeckAcoustic Design & Desktop UX
* **Svelte 5 Runes Architecture:** Instantaneous, 60fps reactive UI updates with minimal CPU and memory usage.
* **Obsidian & Electric Cyan Theme:** Modern dark aesthetic designed for high legibility and long listening sessions.
* **Multi-View Modes:** Standard queue, Full screen mode, Fullscreen lyric view, and compact Mini-Player window.
* **Desktop Integration:** Native system tray controls, customizable global media shortcuts, and Discord Rich Presence.
* **Multi-Language Support:** Localized in over 25 languages including English, Japanese, Chinese, Spanish, German, French, and Hindi.

</td>
</tr>
</table>

---

## 🎤 Synced Lyrics Architecture

ChorusDeck features one of the most comprehensive lyric engines available on the desktop:

| Provider | Sync Precision | Word-Level Timing | Dual-Line Romanization | Best For |
| :--- | :---: | :---: | :---: | :--- |
| **LRCLIB** | Line-Synced | — | ✅ (Engine transliterated) | Global library, English, Western Pop |
| **QQ Music** | Line & Word | ✅ (QRC Syllable) | ✅ (Phonetic Romaji / Pinyin) | Japanese, Korean, Mandopop |
| **Kugou** | Line & Word | ✅ (KRC Syllable) | ✅ (Phonetic Romaji / Pinyin) | Word-timed anime, East Asian catalog |
| **Binimum** | Line-Synced | — | ✅ (Engine transliterated) | Broad commercial pop & Spotify sync |
| **Paxsenix / Unison** | Line-Synced | — | ✅ (Engine transliterated) | Independent releases & community syncs |
| **Musixmatch** | Line-Synced | Line Sync | ✅ (Verified & anti-scramble) | Multilingual catalog |
| **YouTube Music** | Line / Plain | — | ✅ (Engine transliterated) | Official video & live track releases |

* **Automatic Script Romanization:** Powered by Lindera (Japanese morphological analysis), Pinyin (Mandarin Chinese), Hangul transliteration (Korean), and native Devanagari mapping (Hindi).

---

## 📁 Repository Structure

```
chorusdeck/
├── src-tauri/                 # Rust Core & Tauri v2 Backend
│   ├── src/
│   │   ├── commands.rs        # Tauri IPC commands & frontend bindings
│   │   ├── db.rs              # SQLite schema, migrations, and query engine
│   │   ├── lyrics.rs          # 11-source lyrics provider cascade & parser
│   │   ├── media.rs           # libmpv audio deck playback controller
│   │   ├── romanize.rs        # Morphological romanization & transliteration
│   │   ├── state.rs           # Global state, queue, and configuration
│   │   └── providers/         # Music provider traits (InnerTube, Local, etc.)
│   ├── Cargo.toml             # Rust dependencies & metadata
│   └── tauri.conf.json        # Tauri v2 window and security configuration
├── ui/                        # Frontend Application (Svelte 5)
│   ├── src/
│   │   ├── lib/
│   │   │   ├── components/    # Svelte components (LyricsView, PlayerBar, etc.)
│   │   │   ├── locales/       # 25+ language i18n translation bundles
│   │   │   ├── player.svelte.ts # Reactive audio state rune store
│   │   │   ├── lyricsSources.ts # Lyrics provider configuration
│   │   │   └── theme.svelte.ts  # Appearance & DeckAcoustic theme engine
│   │   └── routes/            # SvelteKit pages (Explore, Album, Artist, Playlists)
│   └── package.json           # Frontend dependencies & scripts
└── docs/                      # Architectural specifications & technical guides
    ├── ARCHITECTURE.md        # C4 models & subsystem documentation
    ├── BUILDING.md            # Platform-specific build prerequisites & packaging
    ├── DATABASE.md            # SQLite schema reference & migrations
    ├── DESIGN_SYSTEM.md       # DeckAcoustic visual design specifications
    ├── DEVELOPMENT.md         # Setup, debugging, and contribution workflows
    ├── MUSIC_PROVIDERS.md     # Music provider trait interface specification
    ├── PLAYBACK_ENGINE.md     # libmpv dual-deck architecture & DSP pipelines
    ├── TECHNICAL_DECISIONS.md # Architectural Decision Records (ADR-001 – ADR-006)
    └── TESTING.md             # Verification, unit tests, and test suites
```

---

## 🛠️ Getting Started

### Prerequisites

1. **Rust:** Latest stable Rust toolchain (`rustup default stable`).
2. **Node.js & pnpm:** Node.js 18+ and `pnpm` (`npm install -g pnpm`).
3. **libmpv Development Libraries:**
   * **Windows:** Pre-configured with bundled headers and `mpv.lib` in `src-tauri/`. Ensure `mpv-2.dll` is in your system path or application directory.
   * **Linux (Debian/Ubuntu):** `sudo apt install libmpv-dev libasound2-dev libwebkit2gtk-4.1-dev`
   * **Linux (Fedora):** `sudo dnf install mpv-libs-devel alsa-lib-devel webkit2gtk4.1-devel`
   * **macOS:** `brew install mpv`

---

### Running in Development Mode

```bash
# 1. Clone the repository
git clone https://github.com/chorus-mu/Chorus-Deck.git
cd Chorus-Deck

# 2. Install UI dependencies
cd ui
pnpm install

# 3. Launch ChorusDeck with hot reloading
pnpm tauri dev
```

---

### Building for Production

```bash
# Build frontend and compile the native desktop binary
cd ui
pnpm build
pnpm tauri build
```

The output installers (`.msi` / `.exe` on Windows, `.deb` / `.AppImage` on Linux, `.dmg` / `.app` on macOS) will be generated in `src-tauri/target/release/bundle/`.

For complete platform-specific packaging flags and environment variables, consult the [Building & Packaging Guide](docs/BUILDING.md).

---

## 🧪 Testing & Quality Assurance

Run the comprehensive test suites across both the Rust backend and Svelte frontend:

```bash
# Run all backend unit and integration tests (30+ lyrics & database tests)
cargo test --manifest-path src-tauri/Cargo.toml --lib

# Run frontend TypeScript and Svelte diagnostics
pnpm --prefix ui check

# Run frontend linter
pnpm --prefix ui lint
```

---

## 📖 In-Depth Documentation

Detailed guides and architectural references are available in the [`docs/`](docs/) directory:

* 📐 [**Architecture & C4 System Diagrams** (`docs/ARCHITECTURE.md`)](docs/ARCHITECTURE.md)
* 🏛️ [**Technical Architecture Decisions (ADRs)** (`docs/TECHNICAL_DECISIONS.md`)](docs/TECHNICAL_DECISIONS.md)
* 🗄️ [**Database Architecture & Schema** (`docs/DATABASE.md`)](docs/DATABASE.md)
* 🎛️ [**Audiophile Playback Engine** (`docs/PLAYBACK_ENGINE.md`)](docs/PLAYBACK_ENGINE.md)
* 🔌 [**Music Provider Trait Specification** (`docs/MUSIC_PROVIDERS.md`)](docs/MUSIC_PROVIDERS.md)
* 🎨 [**DeckAcoustic Design System** (`docs/DESIGN_SYSTEM.md`)](docs/DESIGN_SYSTEM.md)
* 💻 [**Developer Workflow Guide** (`docs/DEVELOPMENT.md`)](docs/DEVELOPMENT.md)
* 📦 [**Building & Distribution** (`docs/BUILDING.md`)](docs/BUILDING.md)
* 🧪 [**Testing Strategy** (`docs/TESTING.md`)](docs/TESTING.md)
* 📜 [**Changelog & Release Notes** (`docs/CHANGELOG.md`)](docs/CHANGELOG.md)

---

## 🤝 Contributing

We welcome contributions of all sizes! As ChorusDeck is under active development, please read our [Development Guide](docs/DEVELOPMENT.md) before submitting pull requests.

1. **Fork the repository** and create a feature branch (`git checkout -b feature/amazing-feature`).
2. **Commit your changes** following conventional commit standards (`git commit -m 'feat: add amazing feature'`).
3. **Verify tests pass** (`cargo test` and `pnpm --prefix ui check`).
4. **Push to the branch** (`git push origin feature/amazing-feature`).
5. **Open a Pull Request**.

---

## ⚖️ License & Attribution

ChorusDeck is released under the **GNU General Public License v3.0 or later (GPL-3.0-or-later)**. See the [LICENSE](LICENSE) file for the full text.

### Upstream Attribution & Thanks
* **Limusic:** Upstream desktop player by SimoHypers and contributors.
* **Metrolist:** Architecture and UI inspiration by Mostafa Alagamy.
* **MPV Project:** The high-performance `libmpv` media player library.
* Full third-party notices, crate dependencies, and open-source licenses are detailed in [Licenses & Attribution](docs/LICENSES_AND_ATTRIBUTION.md).
