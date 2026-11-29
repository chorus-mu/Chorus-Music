<div align="center">
  <img src="assets/Chorus-new.png" alt="Chorus Music Logo" width="160"/>

  # 🎵 Chorus Music

  ### *A premium, open-source Android music player delivering high-fidelity streaming, offline playback, and multi-source synchronized lyrics—completely ad-free.*

  <p align="center">
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-32CD32?style=for-the-badge" alt="GPL-3.0 License"/></a>
    <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Platform: Android"/>
    <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Language: Kotlin"/>
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="UI: Jetpack Compose"/>
    <img src="https://img.shields.io/badge/Experience-Ad--Free-FF8C00?style=for-the-badge" alt="Ad-Free"/>
  </p>
</div>

---

## 🌟 Overview

**Chorus Music** is a meticulously designed music streaming client built for both casual listeners and audiophiles. It combines multiple online music sources into a unified, high-performance playback engine. Enjoy gapless transitions, smart synchronization, and real-time karaoke-style lyrics without any advertisements or user tracking.

<p align="center">
  <img src="https://raw.githubusercontent.com/chorus-mu/chorusweb/main/ss/hero.png" alt="Chorus Music Screenshot" width="85%"/>
</p>

---

## 🚀 New update v1.2.3

Welcome to Chorus Music v1.2.3! This release graduates the Lock Screen Player into production with full-screen interactive Clock & AOD customisation, iOS optical Liquid Glass shaders, 20 bundled + custom .ttf font importing, AMOLED burn-in protection, and major offline playback and artwork reliability fixes.

### New Features & Improvements
- **Lock Screen & AOD Customiser**: Live full-bleed preview canvas with OS clock face presets (iOS, One UI, Nothing OS, Pixel, and Customise) and instant hold-to-peek inspection
- **iOS Liquid Glass Clock**: Real-time optical Liquid Glass refraction with specular rim highlights, album-palette color absorption, and smooth scaling on Android 13+
- **Always-On Display (AOD)**: Choose between Pure AMOLED Black (`#000000`) for zero battery drain or iOS Dimmed Wallpaper with adjustable artwork dimness (10%–95%)
- **AMOLED Burn-In Protection**: Automatically shifts clock and playback controls every 60 seconds on Always-On Display to preserve OLED panels
- **Custom Font Importer**: Import and preview your own `.ttf` font files directly from device storage alongside 20 bundled premium open-source typefaces
- **Collapsible Dimension Sliders**: Fine-tune Clock Height, Width, Spacing, and Digit Width with intuitive drop-up adjustment drawers
- **Clean Production Player**: Removed foreground album art tiles so controls and clock sit cleanly over full-bleed ambient artwork with status-bar cutout safety
- **Dedicated Settings Category**: Added a dedicated 'Lock Screen & AOD' category in Settings with quick toggles, overlay permission guidance, and live customisation

### Bug Fixes & Refinements
- **Material 3 Theme Harmonization**: Lock Screen Player cards, sliders, customiser bottom drawer, dimension panels, and chips now strictly adopt the app's dynamic Material You color scheme in both Light and Dark mode, removing hardcoded dark surfaces
- **Opt-In Always-On Display**: AOD now defaults to disabled so regular music playback does not unexpectedly black out or dim the player screen after 30 seconds of inactivity
- **Universal Background Lock Screen Wake**: Hardened background lock screen wake with direct activity launch, universal pending intents, and high-priority alarm-elevated full-screen intents so the player wakes reliably across all Android devices and OEMs
- **Dynamic Overlay Permission Handling**: Added robust fallback routing across OEM skins (One UI, MIUI/HyperOS, ColorOS, OriginOS, Pixel, Nothing OS) and reactive `ON_RESUME` detection so the permission card instantly dismisses once granted
- **Offline List Playback**: Fixed queue index shift when tapping songs deep in Downloaded, Cached, Library, and Local lists with filters active
- **Offline Home Queue**: Downloaded track cards on the Home screen now correctly queue all downloaded songs starting from the tapped track
- **Artwork Rescue Fallback**: Added multi-resolution disk-cache rescue, embedded local audio tag fallback, and clean placeholders so album art never displays blank
- **High-DPI Shader Polish**: Eliminated interior digit pixellation and edge banding artifacts on high-resolution displays
- **Biometric Warning Fixes**: Modernized biometric authentication checks and suppressed legacy Android framework deprecations
- **UI Cleanup & Polish**: Added clear Beta indicator badge in Appearance Settings and updated developer credits in About

---


## ⚡ Features at a Glance

### 🎧 Superior Streaming & Playback
*   **Ad-Free by Default:** Dive into uninterrupted sessions of your favorite albums.
*   **High-Fidelity Audio:** Integrated support for high-quality audio streams.
*   **Seamless Offline Mode:** Enjoy an exclusive "Chorus Bar" Offline Home Screen that automatically adapts to show only your downloaded, cached, and local tracks when you lose connection.
*   **Crossfade & Smooth Transitions:** No abrupt cuts between songs.
*   **Listen Together:** Sync and enjoy music in real time with your friends.

### 🔍 Discovery & Smart Tools
*   **Chorus Find:** Identify music playing in your surroundings instantly via advanced audio fingerprinting.
*   **Chorus Brain:** An intelligent on-device recommendation engine that maps your listening momentum to build the perfect next queue.
*   **Spotify Import:** Migrating is simple—import your existing Spotify playlists and tracks seamlessly.
*   **App Widgets:** Control playback right from your home screen with customizable Jetpack Glance widgets.

### ✍️ Next-Gen Synchronized Lyrics
*   **Word-by-Word Syncing:** Karaoke-style, precise word highlights.
*   **Multiple Engines:** Powered by **Lyrics+**, **LrcLib**, **KuGou**, and **SimpMusic** API providers.
*   **AI Translations:** Auto-translate non-native lyrics in real time using built-in translation models.

### 🎨 Premium Customization
*   **Adaptive Lock Screen Player:** Show Chorus player directly over your phone's lock screen with customizable clock faces, dynamic album artwork theme backgrounds, Dark & Tinted player styles, AOD modes, and SystemUI notification access.
*   **Dynamic Canvas Visualizations:** Immersive background animations matching the album art.
*   **UI Density Scaling:** Customize spacing to fit any screen resolution perfectly.
*   **High Refresh Rate Support:** Smooth scrolling and transitions at up to 120Hz+.
*   **Minimalist Player:** Optional toggle to hide thumbnails and focus entirely on the sound.

---

## 🏗️ Architecture

Chorus Music is built with modularity and clean architecture principles. The project is split into several independent Gradle modules:

*   [`app`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/app): Main Android application entry point containing UI components and Jetpack Compose screens.
*   [`innertube`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/innertube): Internal client wrapper interfacing with the InnerTube API.
*   [`canvas`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/canvas) / [`applecanvas`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/applecanvas) / [`chorusmusiccanvas`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/chorusmusiccanvas): Visualizer engines and audio-reactive animations.
*   [`unison`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/unison): Real-time sync engine supporting shared sessions (Listen Together).
*   [`lrclib`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/lrclib) / [`kugou`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/kugou) / [`paxsenixlyrics`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/paxsenixlyrics) / [`simpmusic`](file:///c:/Users/pushk/OneDrive/Desktop/Chorus-Music/simpmusic): Dedicated APIs and scrapers to fetch and sync lyrics.

---

## 💻 Integrations & Under the Hood

*   **Discord Rich Presence (RPC):** Show off what you're listening to directly on your Discord profile.
*   **YouTube Link Parsing:** Native capability to intercept and parse YouTube links directly into the app for immediate playback.
*   **Automated Releases:** Built with robust GitHub Actions workflows for automated FOSS (Free and Open Source Software) releases.
*   **Modern Android Tech Stack:** Leverages the power of Kotlin and Jetpack Compose to deliver a fluid, high-performance UI experience.

---

<div align="center">
  Released under the GPL-3.0 License.
</div>
