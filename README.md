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

## 🚀 Version 2.0 update (December 6-10, 2026)

This release brings together the major changes made from December 6-10, 2026, including a startup update popup, expanded synchronized lyrics, voice and library search, proximity-based pocket mode, and extensive player, artwork, and interface refinements.

### New Features & Improvements
- **Fluid and Solid Player Styles**: Added distinct layouts with translucent mesh-backed chrome and seamless gestures in Fluid, and grounded controls, tactile covers, and a bottom queue dock in Solid; artwork options vary by style
- **Artwork and Player Architecture**: Added Card, immersive full-bleed, spinning vinyl record and sleeve, and Clover art, with an optional tonearm for the record; tune mesh, legacy, simple-blur, gradient, blur, glow, live-mesh, static-color, and custom-gradient backdrops, button colors, mini-player backgrounds, and sliders; refactored the player into dedicated chrome, controls, menus, artwork, backdrop, and video components
- **Startup Update Popup**: Shows the available version, GitHub release date and APK size, plus a shortened change summary with Later and Update Now actions
- **Voice and Library Search**: Added a voice-search sheet, a library search screen, and navigation and foreground-state support
- **Synchronized Lyrics and Music Videos**: Expanded lyrics providers, added TTML conversion and neural vocal alignment, and refined music-video playback overlays
- **Pocket Mode and Seasonal Icons**: Added proximity-based pocket mode for lock-screen/AOD use and seasonal app icon switching
- **Data and Settings Updates**: Updated Room schemas to versions 46-47 and refined Explore, Search, Settings, app icons, and splash styles

### Bug Fixes & Refinements
- **Playback and Artwork Refinements**: Improved service/player state handling, playback transitions, queue interactions, and artwork and thumbnail rendering
- **Interface and AOD Polish**: Refined AOD preview controls, lock-screen settings, player chrome, library title alignment, and album screens
- **Build Cleanup**: Fixed an experimental Haze API warning and updated Gradle configuration and dependencies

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
