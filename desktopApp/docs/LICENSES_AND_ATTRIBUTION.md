# ChorusDeck — Licenses and Attribution

> **Application:** ChorusDeck  
> **Primary License:** GNU General Public License v3.0 or later ([LICENSE](../../LICENSE))  
> **Original Source Base:** Derived and transformed from Limusic (v1.4.0) by SimoHypers and contributors  

---

## 1. Upstream Project Attribution & Open Source Lineage

ChorusDeck originated as a re-engineered fork of **Limusic** (created by SimoHypers and the Limusic community under the GPL-3.0-or-later license). Limusic itself incorporated playback engine concepts from **Metrolist** (by Mostafa Alagamy).

In strict adherence to the **GNU General Public License v3.0 (GPL-3.0-or-later)**:
- All inherited code retains its original copyright notices and license grants.
- Modifications and architectural extensions introduced by ChorusDeck are likewise licensed under GPL-3.0-or-later.
- Complete corresponding source code is maintained and made available in this repository.

---

## 2. Core Third-Party Components & Notice Ledger

### 2.1 libmpv & Audio Core
- **Project:** [mpv](https://mpv.io/) / [libmpv](https://github.com/mpv-player/mpv)
- **License:** LGPL-2.1-or-later / GPL-2.0-or-later
- **Usage:** Provides core media playback, audio decoding, video rendering, and filtergraph routing. Bound via the `libmpv2` crate.

### 2.2 UVR MDX-Net Karaoke Isolation Models
- **Authors:** Anjok07 and aufr33 ([Ultimate Vocal Remover GUI](https://github.com/Anjok07/ultimatevocalremovergui))
- **License:** MIT License
- **Attribution:** ChorusDeck honors the MIT license by crediting UVR and its developers. The vocal isolation models (`UVR-MDX-NET-Inst_HQ_3`, `UVR-MDX-NET-Inst_Main`, `UVR_MDXNET_3_9662`) are downloaded exclusively on-demand from the official `TRvlvr/model_repo` when enabled by the user.

### 2.3 ONNX Runtime & DirectML
- **Vendor:** Microsoft Corporation
- **License:** MIT License / Microsoft Software License Terms
- **Usage:** Dynamic neural network inference engine utilized for client-side vocal removal DSP. Bound via `ort`.

### 2.4 Desktop & GUI Framework
- **Tauri Framework:** [Tauri Apps](https://tauri.app/) (MIT OR Apache-2.0)
- **Frontend Framework:** [Svelte](https://svelte.dev/) (MIT License) & [SvelteKit](https://kit.svelte.dev/) (MIT License)
- **UI Primitives:** [bits-ui](https://next.bits-ui.com/) and [shadcn-svelte](https://shadcn-svelte.com/) (MIT License)
- **Styling:** [Tailwind CSS v4](https://tailwindcss.com/) (MIT License)
- **Iconography:** [Hugeicons](https://hugeicons.com/) (Free License)

### 2.5 Audio Tagging & Metadata
- **Lofty:** [Lofty-rs](https://github.com/Serial-ATA/lofty-rs) (MIT OR Apache-2.0)
  - Provides reading and writing of audio metadata across FLAC, MP3, MP4, OGG, WAV, and AIFF local files.
- **SQLite:** [rusqlite](https://github.com/rusqlite/rusqlite) / SQLite (Public Domain)

---

## 3. Data Privacy & Terms Compliance

1. **No Account / No Credentials:** ChorusDeck does not collect, store, or transmit user credentials, email addresses, or personal identity information.
2. **Standard API Use:** Public and documented endpoints (LRCLIB, MusicBrainz) are accessed strictly in accordance with their respective rate-limiting and user-agent guidelines.
3. **Local Storage:** All listening history, created playlists, audio library indices, and application settings remain strictly local to the user's computer.
