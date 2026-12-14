# ChorusDeck Build & Packaging Guide (`docs/BUILDING.md`)

## 1. Overview

ChorusDeck is packaged across all three major desktop operating systems using Tauri v2. Releases produce standalone, optimized binaries and platform-native installers.

---

## 2. Platform Build Instructions

### 2.1 Windows (MSVC)
- **Artifacts:** `ChorusDeck.exe` (portable), `ChorusDeck_x64_en-US.msi`, `ChorusDeck_x64_setup.exe` (NSIS)
- **Prerequisites:**
  - Visual Studio 2022 C++ Build Tools
  - `libmpv-2.dll` (64-bit Windows build of mpv shared library, placed in `src-tauri/`)

```powershell
# Build frontend and Rust binary in release mode
cd ui
pnpm install
pnpm build
cd ..
cargo tauri build
```

The output installer is generated in `src-tauri/target/release/bundle/nsis/`.

---

### 2.2 Linux (x86_64 / aarch64)
- **Artifacts:** `.AppImage`, `.deb`, `.rpm`
- **Prerequisites:**
  ```bash
  sudo apt-get update
  sudo apt-get install -y \
      libwebkit2gtk-4.1-dev \
      build-essential \
      curl \
      wget \
      file \
      libssl-dev \
      libayatana-appindicator3-dev \
      librsvg2-dev \
      libmpv-dev \
      libasound2-dev
  ```

```bash
cd ui && pnpm install && pnpm build && cd ..
cargo tauri build
```

---

### 2.3 macOS (Apple Silicon & Intel Universal)
- **Artifacts:** `ChorusDeck.app`, `ChorusDeck_x64.dmg`, `ChorusDeck_aarch64.dmg`
- **Prerequisites:**
  - Xcode Command Line Tools
  - `mpv` via Homebrew (`brew install mpv`)

```bash
cd ui && pnpm install && pnpm build && cd ..
cargo tauri build --target universal-apple-darwin
```

---

## 3. Build Optimizations & Release Profiles

ChorusDeck release builds use the following `[profile.release]` configuration in `Cargo.toml`:

```toml
[profile.release]
opt-level = 3
lto = "thin"
codegen-units = 1
panic = "abort"
strip = true
```

This guarantees minimal binary size and optimized startup latency for the desktop bundle.
