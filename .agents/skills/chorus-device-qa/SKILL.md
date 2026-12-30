---
name: chorus-device-qa
description: Unified end-to-end Android device QA & control loop for Chorus-Music (`pushkar.chorus.music`). Combines UI control (uiautomator dump + tap/swipe/long-press), visual verification (screencap/screenrecord), background daemon/service/notification health (dumpsys activity services, media_session, notification, PID-scoped logcat), and frame/GPU jank profiling (dumpsys gfxinfo + optional Perfetto). Use whenever asked to test Chorus on a connected phone, check animations, verify playback/notifications, or audit crashes and stalls.
---

# Chorus Device QA — Unified Mobile Control & Verification

Run one clean, repeatable loop on any connected Android device (`adb devices -l`) without leaving stale logs or guessing.

> **Windows PowerShell 5.1:** Do not use `&&` or `||`; chain commands with `;`. Use `adb exec-out screencap -p > out.png` or PowerShell binary-clean stream for screenshots.

## Step 1 — Detect Device & Install APK
```powershell
adb devices -l
adb -s <SERIAL> install -r "androidApp\build\outputs\apk\universal\release\androidApp-universal-release.apk"
```
- Common test devices:
  - CMF Phone 1 (`A015`): `001206477004007`
  - RMX2156: `JJEITC59LVLVWGPR`

## Step 2 — Clean Launch & Crash Check
Clear buffers and reset gfxinfo before launching:
```powershell
adb -s <SERIAL> logcat -c
adb -s <SERIAL> shell dumpsys gfxinfo pushkar.chorus.music reset
adb -s <SERIAL> shell am start -n pushkar.chorus.music/pushkar.chorus.music.MainActivityChristmas
Start-Sleep -Seconds 5
$pidC = (adb -s <SERIAL> shell pidof -s pushkar.chorus.music).Trim()
"PID=$pidC"
adb -s <SERIAL> logcat -d -b crash -v threadtime
```
*(Seasonal alias changes per season — if `MainActivityChristmas` fails, resolve via `adb -s <SERIAL> shell cmd package resolve-activity --brief pushkar.chorus.music`.)*

## Step 3 — Controls & Navigation (`uiautomator` + `input`)
Dump the live UI hierarchy to inspect real buttons, labels, and bounds before tapping:
```powershell
adb -s <SERIAL> shell uiautomator dump /sdcard/window_dump.xml
adb -s <SERIAL> pull /sdcard/window_dump.xml "$env:TEMP\chorus_ui.xml"
```
Execute gestures:
- **Tap:** `adb -s <SERIAL> shell input tap <X> <Y>`
- **Long-press (e.g. Immersive ↔ Card morph, Jamming member moderation):** `adb -s <SERIAL> shell input swipe <X> <Y> <X> <Y> 700`
- **Home scroll:** `adb -s <SERIAL> shell input swipe 540 1600 540 500 300`
- **Back:** `adb -s <SERIAL> shell input keyevent 4`

*(If `mobile-mcp` or `scrcpy-mcp` is connected, prefer its native element/click/stream tools over raw coordinates.)*

## Step 4 — Visual Check (Screenshots & Short Video)
Always capture PNGs via `exec-out` (binary-safe on Windows) or pull from `/sdcard/`:
```powershell
adb -s <SERIAL> shell screencap -p /sdcard/chorus_qa.png
adb -s <SERIAL> pull /sdcard/chorus_qa.png "<artifact_dir>\chorus_qa.png"
```
For animation verification (MiniPlayer slide-up, Lyrics open/close, Morph transition, Chat collapse):
```powershell
adb -s <SERIAL> shell screenrecord --time-limit 10 /sdcard/chorus_anim.mp4
adb -s <SERIAL> pull /sdcard/chorus_anim.mp4 "<artifact_dir>\chorus_anim.mp4"
```
Open captured PNGs with `read_file` to inspect visually — never guess layout or rendering state.

## Step 5 — Background Daemon, MediaSession & Notification Health
Check that `MusicService` is promoted to foreground (`startForegroundCount > 0`), MediaSession matches the live track, and notification `#888` (`music_channel_01`) is actually posted:
```powershell
adb -s <SERIAL> shell dumpsys activity services pushkar.chorus.music | Select-String "ServiceRecord|startForegroundCount|isForeground|foregroundId"
adb -s <SERIAL> shell dumpsys media_session | Select-String -Pattern "pushkar\.chorus\.music|state=|metadata=" -Context 0,2
adb -s <SERIAL> shell dumpsys notification --noredact | Select-String -Pattern "pkg=pushkar\.chorus\.music.*id=|music_channel_01"
```

## Step 6 — Frame, GPU & Codec Jank Telemetry
Capture frame stats and PID-scoped logs for Media3, `Codec2`, `MotionArt`, `Choreographer`, and exceptions:
```powershell
adb -s <SERIAL> shell dumpsys gfxinfo pushkar.chorus.music | Select-Object -First 32
adb -s <SERIAL> logcat -d --pid="$pidC" -v threadtime | Select-String -Pattern "FATAL|Exception|Choreographer|Skipped|Codec2|BufferQueue|c2\.mtk|MotionArt|CanvasVideo|NtAudioManager" | Select-Object -Last 40
```
Flag clearly:
- **Good:** `50th <= 12ms`, `90th <= 20ms`, `0` crashes, `0` `4950ms` GPU stalls, `startForegroundCount > 0` while playing, notification `id=888` active.
- **Investigate:** `4950ms` GPU stall bucket, `c2 sleep hint` / `dead thread` codec churn, repeated `NtAudioManager: getStreamVolume` main-thread IPC spam, missing `id=888`, or blank `TextureView` frames.

## Step 7 — Honest Report Format
Always report strictly what ADB and screenshots proved:
1. Device, APK timestamp/size, and PID (plus any crash stack trace verbatim).
2. `gfxinfo` numbers (`Total`, `Janky %`, `50th/90th/95th/99th`, `GPU 99th`, `4950ms` stalls).
3. `MusicService` foreground state + notification `#888` + `MediaSession` state.
4. Screenshot links / visual observations + exact bugs fixed or still open.
