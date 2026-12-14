# ChorusDeck Changelog (`docs/CHANGELOG.md`)

All notable changes to this project will be documented in this file.
The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/), and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [2.0.0] - 2026-11-20

### 🚀 Major Architectural Transformation: Rebirth as ChorusDeck
This release represents a complete, ground-up transformation of the upstream codebase into **ChorusDeck** — an independent, local-first, account-free desktop music streaming and local audio player.

### Added
- **ChorusDeck Brand Identity:** Rebranded desktop application as `ChorusDeck` across Tauri configuration, application manifests, window chrome, and metadata.
- **DeckAcoustic Design System:** New dark aesthetic featuring Obsidian (`#0B0E14`), Deep Slate (`#141923`), Electric Cyan (`#00E5FF`), and Emerald (`#10B981`) color tokens with continuous G2 squircle geometries.
- **Brand Assets:** Multi-resolution platform icon sets generated from light and dark squircle double-note brand marks (`.ico` 16–256px, `.icns`, PNGs up to 512px, Windows tiles, vector SVGs).
- **Music Provider Abstraction:** Introduced `src-tauri/src/providers/` with the unified `MusicProvider` trait ([ADR-003](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-003)).
  - `InnerTubeProvider`: Anonymous, guest-only internet streaming.
  - `LocalAudioProvider`: Offline local audio folder scanner and tag resolver.
- **Local Library Backup & Restore:** Built-in `export_library_json` and `import_library_json` database operations for zero-cloud, fully sovereign user backups.
- **Legacy Database Migration:** Cold launch automatically detects and migrates existing `limusic.sqlite` databases into `chorusdeck.sqlite`.
- **Comprehensive Documentation Suite:**
  - `docs/ARCHITECTURE.md`: C4 Architecture & Sequence Models.
  - `docs/TECHNICAL_DECISIONS.md`: ADR-001 through ADR-006.
  - `docs/TRANSFORMATION_PLAN.md`: Complete 18-stage transformation plan.
  - `docs/LICENSES_AND_ATTRIBUTION.md`: GPL-3.0 attribution and upstream credits.
  - `docs/DESIGN_SYSTEM.md`: DeckAcoustic design tokens and guidelines.
  - `docs/DATABASE.md`: Complete SQLite schema and index specification.
  - `docs/MUSIC_PROVIDERS.md`: Provider trait documentation.
  - `docs/PLAYBACK_ENGINE.md`: Dual-deck crossfade and audio engine architecture.
  - `docs/DEVELOPMENT.md`: Developer guide and prerequisites.
  - `docs/BUILDING.md`: Cross-platform build instructions.
  - `docs/TESTING.md`: Verification and test suites.

### Changed
- **Persistence Architecture:** Migrated primary database from `limusic.sqlite` to `chorusdeck.sqlite` ([ADR-002](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-002)).
- **Log Files:** Centralized application logs to `chorusdeck.log` and `chorusdeck.log.1`.
- **Crate & UI Names:** Rebranded Rust crate to `chorusdeck-app` and frontend package to `chorusdeck-ui`.
- **Localization:** Cleaned up 50+ user-facing strings across `en.json` to reflect ChorusDeck branding.

### Removed
- **Listen Together Feature:** Fully removed the "Listen Together" room-sharing modal, titlebar launch button, and layout mounts (`ListenTogether.svelte`).
- **Player Comments Section:** Permanently removed the comments tab from the Now Playing view, comments toggle button from the player bar, floating comments panel, comment composer, and comments reactive store (`CommentsPanel.svelte`, `CommentsView.svelte`, `CommentRow.svelte`, `CommentComposer.svelte`, `comments.svelte.ts`).
- **Google Account Scraping:** Completely deleted Google webview login, cookie jar harvesting, and background session healing routines (`session.rs`).
- **Upstream Accounts & Review Servers:** Removed `src-tauri/src/limusic.rs`, proprietary review queue endpoints, and upstream account linkages.
- **UI Account Elements:** Deleted `AccountMenu.svelte`, `ChannelPicker.svelte`, `LimusicAccountSettings.svelte`, `/review`, and `/team` routes.
- **Extraneous Website Directory:** Permanently purged the disconnected `website/` React codebase, `.github/workflows/website.yml`, `.github/FUNDING.yml`, and `scripts/announce.sh`.
- **`accounts` Table:** Removed deprecated `accounts` table and user credential rows from SQLite schema.

### Security & Privacy
- **Zero Account Tracking:** No credentials or tokens leave the workstation.
- **Guest-Only Network Protocol:** All internet streaming requests are anonymous and unauthenticated.
