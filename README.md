<div align="center">
  <img src="assets/Chorus-new.png" alt="Chorus Music Logo" width="160"/>

  # 🎵 Chorus Music

  ### *A premium, open-source Android music player delivering high-fidelity streaming, offline playback, and multi-source synchronized lyrics—completely ad-free.*

  <p align="center">
    <img src="https://img.shields.io/badge/Version-v2.1-6366F1?style=for-the-badge" alt="Version v2.1"/>
    <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-32CD32?style=for-the-badge" alt="GPL-3.0 License"/></a>
    <img src="https://img.shields.io/badge/Platform-Android-3DDC84?style=for-the-badge&logo=android&logoColor=white" alt="Platform: Android"/>
    <img src="https://img.shields.io/badge/Language-Kotlin-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Language: Kotlin"/>
    <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=for-the-badge&logo=jetpackcompose&logoColor=white" alt="UI: Jetpack Compose"/>
    <img src="https://img.shields.io/badge/Experience-Ad--Free-FF8C00?style=for-the-badge" alt="Ad-Free"/>
  </p>
</div>

---

## 🌟 Overview

**Chorus Music** is a meticulously crafted music streaming client built for both casual listeners and audiophiles. It unifies multiple online music sources, local files, and offline caches into a single high-performance playback engine—delivering gapless transitions, real-time word-synced lyrics, rich visual customization, and zero ads or tracking.

<p align="center">
  <img src="https://raw.githubusercontent.com/chorus-mu/chorusweb/main/ss/hero.png" alt="Chorus Music Screenshot" width="85%"/>
</p>

---

## ⚡ Features

### 🎧 Streaming, Offline & Playback
- **Ad-Free by Default:** Uninterrupted listening across albums, playlists, and radio queues with zero ads or user tracking.
- **High-Fidelity Audio:** Integrated support for high-quality audio streams with gapless playback and smooth crossfade transitions.
- **Seamless Offline Mode:** An adaptive **Chorus Bar** offline home screen automatically surfaces your downloaded, cached, and local tracks whenever you lose connection.
- **Smart Queueing:** Artist Top Songs queue priority and listening-history-aware radio/automix generation keep your queue fresh and relevant.
- **Listen Together:** Sync playback in real time with friends using the built-in shared session engine.
- **Music Video Overlays:** Watch synchronized artist music videos directly inside the player experience.

### 🔍 Discovery & Smart Tools
- **Chorus Brain:** An on-device recommendation engine that maps your listening momentum to build tailored queues.
- **Voice & Library Search:** Multi-word ranked online and local library search with voice-search support.
- **Spotify Import & YouTube Links:** Import your existing Spotify playlists and tracks, or intercept and play YouTube links directly in-app.
- **Home Screen Widgets:** Control playback right from your home screen with customizable Jetpack Glance widgets.
- **In-App Update Checker:** Built-in GitHub release notifications with version details, release summary, and one-tap updates.

### ✍️ Next-Gen Synchronized Lyrics
- **Word-by-Word & Adaptive Chrome Lyrics:** Karaoke-style word-level timing with adaptive brightness that stays crisp over dark and vibrant background meshes.
- **Multi-Provider Engine:** Powered by **Lyrics+**, **BetterLyrics**, **LrcLib**, **KuGou**, **SimpMusic**, **Paxsenix**, and **YouLy+** with TTML support and neural vocal alignment.
- **AI Translations:** Translate non-native lyrics in real time using built-in translation models.

### 🎨 Player Styles, Customization & Lock Screen
- **Fluid & Solid Player Styles:** Switch between translucent mesh-backed chrome with seamless gestures (**Fluid**) and grounded controls with tactile covers and a bottom queue dock (**Solid**).
- **Custom Artwork & Seekbars:** Choose from Card, immersive Full-Bleed, Spinning Vinyl (with optional tonearm), Clover, or Minimalist artwork modes, paired with Capsule, Waveform, Dot Matrix, Minimal, Wavy, or Squiggly seekbars.
- **Dynamic Canvas & Backdrops:** Audio-reactive canvas visualizations, live mesh gradients, blur, glow, and custom color backdrops derived from album art.
- **Adaptive Lock Screen & AMOLED AOD:** Show the player over your lock screen with customizable clock faces, dynamic album-art palettes, Dark & Tinted styles, Always-On Display modes, and proximity-based **Pocket Mode**.
- **Tailored Feel:** Seasonal app icons, UI density scaling, and 120 Hz+ high refresh rate support across devices.

---

## 🏗️ Architecture

Chorus Music is built with modularity and clean architecture principles across independent Gradle modules:

- [`androidApp`](androidApp) — Main Android application entry point, Jetpack Compose UI, Glance widgets, and media playback service.
- [`shared`](shared) — Shared multiplatform core logic and models.
- [`tuiApp`](tuiApp) — Terminal user interface client.
- [`innertube`](innertube) — Internal client wrapper interfacing with the InnerTube API.
- [`canvas`](canvas) / [`applecanvas`](applecanvas) / [`chorusmusiccanvas`](chorusmusiccanvas) — Visualizer engines and audio-reactive background animations.
- [`artistvideo`](artistvideo) — Artist music video integration and playback overlays.
- [`unison`](unison) — Real-time sync engine powering Listen Together sessions.
- [`betterlyrics`](betterlyrics) / [`lrclib`](lrclib) / [`kugou`](kugou) / [`paxsenixlyrics`](paxsenixlyrics) / [`simpmusic`](simpmusic) / [`youlyplus`](youlyplus) — Dedicated lyric providers, parsers, and synchronization engines.

---

## 💻 Integrations & Under the Hood

- **Discord Rich Presence (RPC):** Display what you're currently listening to directly on your Discord profile.
- **Last.fm Integration:** Built-in authentication and scrobbling support.
- **Optional SponsorBlock:** Configurable segment skipping (disabled by default).
- **Automated FOSS Releases:** Built with GitHub Actions workflows for reproducible open-source builds.
- **Modern Kotlin Stack:** Powered by Kotlin, Jetpack Compose, Media3, Room, and Baseline Profiles for smooth performance.

---

<div align="center">
  Released under the <a href="LICENSE">GPL-3.0 License</a>.
</div>
