---
name: chorus-qa-and-safety
description: Enforces Chorus repository safety, Material UI preservation, clean-room licensing, unique debug APK naming, and CMF Phone 1 manual testing checklists. Use for every implementation phase, build, or refactor in Chorus.
---

# Chorus QA, Repository Safety & Device Verification

Follow these non-negotiable guardrails for every implementation phase, refactor, or build in the Chorus repository (`C:\Users\naska\Downloads\Chorus`).

## 1. Git & Repository Safety

- **MUST** check `git status` and current branch before making edits.
- **MUST NEVER** run destructive git commands: `git reset --hard`, `git clean -fd`, `git checkout -- .`, `git restore .`, or `git stash drop`.
- Keep changes focused and modular; do not rewrite unrelated screens or delete existing user preferences/migrations.

## 2. Architecture & UI Preservation

- **MUST** keep Chorus's core Material 3 UI experience clean and intact across existing screens.
- **MUST** share existing repositories, ViewModels, `MusicService`, and `PlayerConnection` / Media3 playback state across new screens and modes — never duplicate ExoPlayer instances, queue state, or service receivers.
- Respect the target hardware budget: **CMF Phone 1 (`Nothing A015`)**, Android 16 (SDK 36), `1080 × 2400` AMOLED @ 120 Hz (`8.33 ms` nominal frame budget). Avoid main-thread I/O, bitmap allocations during composition, or unnecessary recompositions.

## 3. Clean-Room Licensing

- **MUST NEVER** copy GPL-3.0 code into Chorus.
- Write all new Android Compose UI, modifiers, clock renderers, palette helpers, and state management cleanly from scratch following Chorus's own conventions.

## 4. Build & Debug APK Artifact Rules

- Application ID: `pushkar.chorus.music` (debug: `pushkar.chorus.music.debug`).
- **MUST** build debug APKs with:
  ```powershell
  .\gradlew.bat assembleDebug --no-daemon
  ```
- **MUST NOT** overwrite or delete earlier phase APKs. Copy each phase build to a distinct filename (for example, `app-debug-lockscreen-p1.apk`, `app-debug-lockscreen-p2.apk`, `app-debug-lockscreen.apk`).

## 5. Mandatory Manual Testing Checklist

Every implementation phase or debug build **MUST** conclude with a concise, scannable **Manual Testing Checklist** written directly for Shubhrajit to verify on a **CMF Phone 1 (`Nothing A015`, Android 16 / SDK 36, 120 Hz)**:

- Group checks into practical sections:
  - Settings & DataStore persistence (across app restarts)
  - Lock Screen clock & player templates (visual checks & live preview)
  - AOD modes (iOS Dimmed vs. Pure `#000000` AMOLED Black) & 60s burn-in pixel shift
  - Playback controls, queue state, unlock gesture, and zero regressions in main app UI
- Specify the exact screen to open, what to tap or toggle, and what visual behavior to verify by eye.
- Keep it checklist-style and easy to scan — no walls of text.
