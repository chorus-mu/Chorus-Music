# ChorusDeck Development Guide (`docs/DEVELOPMENT.md`)

## 1. Prerequisites & Toolchain

To contribute to or develop ChorusDeck, ensure the following prerequisites are installed on your workstation:

- **Rust:** `rustc 1.80+` (recommended: latest stable `1.90+`) and `cargo`
- **Node.js:** `v20+` or `v22+` (tested on Node `v24.x`)
- **Package Manager:** `pnpm 9+` or `pnpm 10+`
- **Tauri CLI:** Tauri v2 CLI (`cargo install tauri-cli --version "^2.0.0"`) or via `pnpm tauri`
- **C/C++ Build Tools:**
  - **Windows:** Visual Studio 2022 C++ Build Tools (MSVC) + Windows SDK
  - **Linux:** `build-essential`, `pkg-config`, `libssl-dev`, `libasound2-dev`, `libwebkit2gtk-4.1-dev`
  - **macOS:** Xcode Command Line Tools

---

## 2. Repository Structure

```
chorusdeck/
├── Cargo.toml                  # Cargo workspace root
├── crates/
│   ├── innertube/              # Unauthenticated InnerTube guest client
│   ├── karaoke/                # Vocal removal and karaoke engine (Demucs/ONNX)
│   ├── listen-protocol/        # Shared Listen Together & Device Link protocol types
│   └── player/                 # libmpv2 audio engine with dual-deck crossfade
├── docs/                       # Architectural specifications & documentation
│   ├── ARCHITECTURE.md
│   ├── BUILDING.md
│   ├── CHANGELOG.md
│   ├── DATABASE.md
│   ├── DESIGN_SYSTEM.md
│   ├── DEVELOPMENT.md
│   ├── LICENSES_AND_ATTRIBUTION.md
│   ├── MUSIC_PROVIDERS.md
│   ├── PLAYBACK_ENGINE.md
│   ├── TECHNICAL_DECISIONS.md
│   ├── TESTING.md
│   └── TRANSFORMATION_PLAN.md
├── src-tauri/                  # Tauri v2 Rust desktop application core
│   ├── Cargo.toml              # Rebranded "chorusdeck-app"
│   ├── tauri.conf.json         # Window, bundle, and security permissions
│   ├── icons/                  # ChorusDeck branding assets (.ico, .icns, .png)
│   └── src/
│       ├── lib.rs              # App orchestration and Tauri command dispatch
│       ├── commands.rs         # Tauri IPC endpoints
│       ├── db.rs               # Local-first SQLite database (`chorusdeck.sqlite`)
│       ├── orchestrator.rs     # Queue management and lookahead preloading
│       ├── providers/          # MusicProvider trait implementations
│       └── ...
└── ui/                         # Svelte 5 + Vite desktop frontend
    ├── package.json            # Rebranded "chorusdeck-ui"
    ├── svelte.config.js
    ├── tailwind.config.js      # DeckAcoustic theme tokens
    └── src/
        ├── lib/
        │   ├── api.ts          # Strongly typed Tauri IPC wrappers
        │   ├── player.svelte.ts# Svelte 5 reactive player state
        │   └── components/     # UI widgets and DeckAcoustic views
        └── routes/             # SvelteKit client routes
```

---

## 3. Quick Start

### 3.1 Install Frontend Dependencies
```bash
cd ui
pnpm install
```

### 3.2 Satisfy Local Build Prerequisite on Windows (`libmpv-2.dll`)
On Windows, `tauri-build` packages `libmpv-2.dll` alongside the executable. For local development:
```powershell
# Place libmpv-2.dll in src-tauri/
if (!(Test-Path src-tauri\libmpv-2.dll)) {
    New-Item -ItemType File -Path src-tauri\libmpv-2.dll
}
```

### 3.3 Run Development Server
From the repository root:
```bash
cargo tauri dev
# or from ui directory:
cd ui && pnpm tauri dev
```

---

## 4. Code Standards & Architecture Guidelines

1. **Account-Free Invariant:** Never introduce user login requirements, Google webview authentication, or proprietary cookie scraping. All network interactions must operate in guest mode or open standard protocols.
2. **Local-First Invariant:** User data belongs on the workstation. All library changes must persist to `chorusdeck.sqlite`.
3. **No Placeholders:** All commands and components must be fully compiling, typed, and error-handled.
4. **DeckAcoustic Design System:** Follow tokens defined in [DESIGN_SYSTEM.md](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/DESIGN_SYSTEM.md):
   - Background: Obsidian (`#0B0E14`)
   - Surface: Deep Slate (`#141923`)
   - Accent: Electric Cyan (`#00E5FF`)
   - Success/Local: Emerald Green (`#10B981`)
