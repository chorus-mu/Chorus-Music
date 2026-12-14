# ChorusDeck Playback Engine Architecture (`docs/PLAYBACK_ENGINE.md`)

## 1. Overview & Core Philosophy

The ChorusDeck playback engine is engineered for low-latency, audiophile-grade audio reproduction across both **local audio libraries** (lossless FLAC, WAV, ALAC, MP3, AAC, OGG) and **internet audio streams** (Opus 160kbps, AAC 128kbps).

The engine is encapsulated inside `crates/player` and driven by `src-tauri/src/orchestrator.rs`:
- **Core Engine:** `libmpv2` (C bindings to `libmpv`).
- **Input Neutrality:** Fully decoupled from streaming services. The player receives a fully resolved URL or local filesystem path with appropriate headers/parameters, completely independent of how the track was sourced ([ADR-004](file:///c:/Users/pushk/OneDrive/Desktop/limusic/docs/TECHNICAL_DECISIONS.md#adr-004)).
- **Event-Driven Architecture:** Asynchronous event pump translating mpv property changes (`time-pos`, `pause`, `idle-active`, `end-file`) into strongly typed Rust and UI events.

---

## 2. Dual-Deck Architecture & Seamless Transitions

```
               +--------------------------------------+
               |             Orchestrator             |
               +--------------------------------------+
                                   |
                  +----------------+----------------+
                  |                                 |
                  v                                 v
        +-------------------+             +-------------------+
        |      Deck A       |             |      Deck B       |
        |  (Active Track)   |             | (Lookahead / XFade|
        +-------------------+             +-------------------+
                  |                                 |
                  +----------------+----------------+
                                   |
                                   v
                         +-------------------+
                         |  System Audio Out |
                         |   (WASAPI / ALSA) |
                         +-------------------+
```

### 2.1 Gapless Playback
For contiguous tracks (live concerts, classical movements, concept albums):
1. While Track *N* is playing, the orchestrator resolves Track *N+1* via the lookahead preloader.
2. The URL/path for Track *N+1* is appended directly to mpv's internal playlist (`loadfile <uri> append`).
3. When Track *N* finishes, mpv seamlessly transitions into Track *N+1* at sample boundaries with zero gap.

### 2.2 Dual-Deck Crossfading
When crossfading is enabled (0 to 12 seconds user configurable):
1. ChorusDeck instantiates two independent mpv playback instances (`Decks`).
2. Deck A plays the active track while Deck B preloads the incoming track in a paused state.
3. At `duration - crossfade_duration`, Deck B begins playback with volume ascending while Deck A descends along an equal-power logarithmic fade curve.
4. When Deck A reaches zero volume, it is unloaded and becomes the standby lookahead deck for the subsequent track.

---

## 3. Audio Processing & DSP Pipeline

ChorusDeck integrates real-time DSP audio filters:

1. **Loudness Normalization (ReplayGain / EBU R128):**
   - Stream metadata reports `loudnessDb`.
   - Local tracks are inspected for `REPLAYGAIN_TRACK_GAIN` and `REPLAYGAIN_ALBUM_GAIN`.
   - The engine computes target gain and applies volume adjustment so quiet classical tracks and modern compressed tracks play at uniform perceived loudness.

2. **Tempo & Pitch Shifting (Rubberband):**
   - Real-time time-stretching and pitch transposition without altering playback speed, powered by `librubberband`.
   - Pitch: $\pm 12$ semitones in 100-cent microtones.
   - Speed: $0.5\times$ to $2.0\times$ speed scaling.

3. **Parametric Equalizer & Reverb:**
   - 10-band graphic / parametric EQ profiles.
   - Optional room reverberation filter for spatial audio enhancement.

4. **Hardware Acceleration:**
   - Automatically utilizes native audio APIs (`WASAPI Exclusive / Shared` on Windows, `PipeWire / ALSA` on Linux, `CoreAudio` on macOS).

---

## 4. Local File vs. Remote Stream Handling

| Feature | Remote Stream (InnerTube) | Local Audio File |
| :--- | :--- | :--- |
| **URI Format** | `https://*.googlevideo.com/videoplayback?...` | `file:///C:/Users/.../song.flac` or raw path |
| **Buffering** | `demuxer-max-bytes=32MiB`, `demuxer-readahead-secs=30` | Direct asynchronous memory map / minimal disk cache |
| **Extraction** | InnerTube JSON metadata + decipher / PoToken | `lofty` ID3v2, FLAC Vorbis Comments, MP4 Atoms |
| **Network Failure** | Retries across secondary clients or triggers lookahead re-resolution | Not applicable (offline local storage) |
| **Loudness Metric** | Sourced from `playerResponse.playerConfig.audioConfig.loudnessDb` | Parsed from Vorbis / ID3 tags or scanned via ffmpeg |

---

## 5. Event Loop & State Synchronization

The background event pump (`spawn_event_pump` in `src-tauri/src/lib.rs`):
- Monitors mpv events on an unbuffered channel.
- Dispatches `player-tick` events every 250ms to the frontend for silky-smooth progress scrubber updates.
- Emits `track-ended` when playback finishes, allowing `orchestrator` to advance the queue or loop according to repeat mode settings.
- Automatically handles OS audio device transitions (sleep, wake, headphone disconnect) by cleanly pausing and restoring playback state.
