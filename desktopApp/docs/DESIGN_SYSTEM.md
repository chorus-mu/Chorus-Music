# ChorusDeck — Design System & Visual Specification

> **System Name:** DeckAcoustic Design Language  
> **Target Application:** ChorusDeck Desktop Music Player  
> **Design Principles:** Precision Audio Workstation, Modernist Dark Slate, Kinetic Acoustic Feedback, Accessible Contrast  

---

## 1. Visual Philosophy & Foundations

ChorusDeck rejects generic music player templates and garish gradient clutter. Instead, it adopts the aesthetic of a precision modern hardware deck and audio mixing console:
- **Obsidian Dark Canvas:** Minimizes eye strain during extended listening sessions, placing visual prominence on album artwork, waveforms, and typography.
- **Electric Cyan & Acoustic Emerald Tokens:** High-energy visual signals for active playback, scrubbing, volume adjustments, and track queues.
- **Micro-Interactions & Polish:** Precise border definitions, subtle hover elevations, and responsive 60fps waveform animations.

---

## 2. Color Tokens (OKLCH Color Space)

| Token | Semantic Role | Light Mode Value | Dark Mode Value (Primary) |
| :--- | :--- | :--- | :--- |
| `--background` | Root canvas / Window surface | `oklch(0.98 0 0)` | `oklch(0.12 0.015 240)` (#0D1117) |
| `--foreground` | Primary text and headings | `oklch(0.14 0.01 240)` | `oklch(0.98 0.005 240)` (#F0F6FC) |
| `--card` | Panels, shelves, and cards | `oklch(1 0 0)` | `oklch(0.16 0.018 240)` (#161B22) |
| `--card-foreground`| Text on elevated cards | `oklch(0.14 0.01 240)` | `oklch(0.95 0.005 240)` |
| `--primary` | Active deck controls, scrub, primary buttons | `oklch(0.55 0.18 200)` (#008899) | `oklch(0.78 0.16 200)` (#00E5FF) |
| `--primary-foreground`| Text on primary accents | `oklch(0.98 0 0)` | `oklch(0.12 0.02 240)` |
| `--accent` | Secondary indicators, badges, highlights | `oklch(0.52 0.16 160)` (#008855) | `oklch(0.75 0.18 160)` (#10B981) |
| `--muted` | Subdued surfaces, track row backgrounds | `oklch(0.94 0.005 240)` | `oklch(0.20 0.012 240)` |
| `--muted-foreground` | Artist names, durations, subtle hints | `oklch(0.48 0.02 240)` | `oklch(0.65 0.015 240)` |
| `--border` | Dividers, subtle panel frames | `oklch(0.90 0.005 240)` | `oklch(0.24 0.012 240)` |
| `--sidebar` | Left navigation rail surface | `oklch(0.97 0 0)` | `oklch(0.10 0.015 240)` |

---

## 3. Typography Stack

- **Primary Interface Font:** `'Inter Variable'`, `'DM Sans Variable'`, `'Outfit Variable'`
- **Deck Monospace Font:** `'JetBrains Mono'`, `'Oxanium Variable'`, `ui-monospace` (used for track timers, bitrates, sample rates, and audio effects parameters)
- **Hierarchy:**
  - `Display / Album Title:` 28px - 36px, font-weight 700, tracking tight.
  - `Section Heading:` 18px - 20px, font-weight 600, tracking normal.
  - `Track Row Title:` 14px - 15px, font-weight 500.
  - `Metadata / Secondary:` 12px - 13px, font-weight 400.
  - `Deck Timers:` 12px, tabular-nums monospace, tracking wide.

---

## 4. Key Component Blueprints

### 4.1 Deck Player Bar (`PlayerBar.svelte`)
- **Left Wing:** Current album thumbnail (64x64 with rounded-lg border), track title with marquee scroll on overflow, artist link, and favorite toggle icon.
- **Center Deck:** Dual-row layout:
  - Top: Shuffle toggle, Previous track, Primary Play/Pause deck button (large circle with electric cyan glow on active state), Next track, Repeat cycle toggle.
  - Bottom: Current time (monospace), High-precision M3SeekWave scrubber with buffered progress bar, Total duration.
- **Right Wing:** Real-time volume slider with mute toggle, DSP Effects dialog launcher (Tempo/Pitch/EQ), Synchronized Lyrics toggle, and Up Next Queue drawer trigger.

### 4.2 Sidebar Navigation (`Sidebar.svelte`)
- **Top:** ChorusDeck brand icon (Vector waveform/deck glyph) + "ChorusDeck" text.
- **Main Nav Group:**
  - `Home` (`/`) — Listening streaks, recent local plays, discovery rails.
  - `Explore` (`/`) — Trending audio, genres, internet radio streams.
  - `Search` (`/search`) — Instant multi-source search (local + web).
- **Library Group:**
  - `All Songs` (`/library`)
  - `Albums` (`/library?tab=albums`)
  - `Artists` (`/library?tab=artists`)
  - `Folders` (`/library?tab=folders`)
- **Playlists Group:**
  - Pinned and recent playlists list with instant "+ New Playlist" action button.
- **Bottom:** Settings trigger and mini-player switch.

---

## 5. Accessibility & Responsive Targets

- **Minimum Hit Target:** 36px x 36px for desktop clickability; 44px for primary play/pause.
- **Contrast Ratios:** Minimum 4.5:1 for body copy; 7:1 for primary deck indicators.
- **Keyboard Navigation:** Full support for spacebar (play/pause), arrow keys (seek 5s / volume 5%), `Ctrl+F` (focus search), and `Ctrl+Q` (toggle queue).
