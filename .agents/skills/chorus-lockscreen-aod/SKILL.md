---
name: chorus-lockscreen-aod
description: Guides enhancements to Chorus's existing Lock Screen Player, customizable OS clock templates, album-art Palette adaptation, and AMOLED Always-On Display (AOD) with 60-second burn-in protection. Use when modifying lock screen UI, clocks, AOD, or album artwork palette extraction.
---

# Chorus Lock Screen Player, Clocks & AOD

Use this skill whenever designing, implementing, or modifying Chorus's lock screen player, customizable clock templates, album-art color extraction, or Always-On Display (AOD) experience.

## 1. Extend Existing Architecture — Never Duplicate

Chorus already has a lock screen player pipeline. Always locate and extend these existing components rather than creating a second lock-screen `Activity`, duplicate `BroadcastReceiver`, or duplicate `PlayerConnection`:

- **Manifest & Theme:** `androidApp/src/main/AndroidManifest.xml` (`.ui.screens.lockscreen.LockscreenActivity`) and `androidApp/src/main/res/values/styles.xml` (`Theme.Chorus.Lockscreen`).
- **Lifecycle & Wake Trigger:** `androidApp/src/main/kotlin/com/music/chorus/playback/LockscreenPlayerManager.kt` (owned by `MusicService`, handles `ACTION_SCREEN_OFF`, `ACTION_SCREEN_ON`, `ACTION_USER_PRESENT`, overlay launch, and `FullScreenIntent` notification) and `ChorusNotificationProvider.kt` (`VISIBILITY_SECRET` suppression of duplicate system lock-screen media cards).
- **Host Activity & Playback Binding:** `androidApp/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/LockscreenActivity.kt` (`setShowWhenLocked`, `setTurnScreenOn` if needed for AOD wake, edge-to-edge window insets, `KeyguardManager.requestDismissKeyguard`, and `PlayerConnection` binding).
- **UI & Helpers:** `LockscreenPlayer.kt`, `PhoneOsAdapter.kt`, `LockscreenBiometricHelper.kt`.
- **Settings & Persistence:** `PreferenceKeys.kt`, `AppearanceSettings.kt`, `SettingsScreen.kt`, `NavigationBuilder.kt`, `SearchableSettings.kt`.

## 2. Clock Engine & Templates

Implement a modular clock composable (`LockscreenClock`) shared across the Lock Screen Player, AOD overlay, and Settings live preview:

- **4 OS Clock Templates:**
  1. **iOS Style:** Bold rounded/condensed stacked or centered numerals, clean date/day header above, subtle depth shadow over artwork.
  2. **One UI Style:** Clean typographic hierarchy (left-aligned or centered options, distinct weight contrast between hours and minutes, crisp date label).
  3. **Nothing OS Style:** Dotted-matrix / N-Dot inspired geometric display aesthetic matching the CMF Phone 1 / Nothing visual language.
  4. **Pixel / Material Expressive Style:** Large two-line stacked numerals with album-adaptive pastel/vibrant tones.
- **"Customised" Clock Option (always placed as the last option in the selector):**
  - Persist all controls in DataStore (`PreferenceKeys.kt`):
    - Font family / weight selector (`Thin`, `Regular`, `Bold`, `Condensed`, `Dotted/Geometric`)
    - Font scale / size slider
    - Color mode: `Album Adaptive (Auto)`, `Pure White`, or `Custom Accent`
    - Alignment (`Left`, `Center`, `Right`) and vertical position offset
    - Date visibility and Seconds visibility toggles

## 3. Player & Album Art Templates

Support full-screen or framed Lock Screen album artwork backgrounds (with adjustable blur and dim intensity sliders) paired with 4 selectable player control templates:

1. **iOS Lock Screen Player:** Compact frosted/glassmorphic bottom media card with small left-aligned artwork thumbnail (when full-screen art is active), scrubbed timeline with elapsed/remaining timestamps, bold track/artist text, and transport controls.
2. **One UI Lock Screen Player:** Clean rounded translucent card with sleek progress bar, balanced action buttons, and album-derived tinting.
3. **Nothing OS / Minimalist Player:** High-contrast geometric layout with clean transport buttons and minimal chrome.
4. **Classic Full-Art:** Edge-to-edge album artwork background with subtle bottom gradient scrim and floating bottom transport controls.

Preserve existing playback actions, seekbar scrubbing, like toggle, unlock gesture (`requestDismissKeyguard`), and in-display/side biometric affordances.

## 4. Album-Art Palette Extraction

- **MUST** run `androidx.palette.graphics.Palette` extraction off the main thread (`Dispatchers.Default`).
- **MUST** cache extracted swatches/colors in an `android.util.LruCache` keyed by track/media ID (or artwork URL + track ID).
- Animate color transitions smoothly via `animateColorAsState` without per-frame bitmap extraction.
- Clamp luminance for AMOLED AOD colors so text and icons remain crisp and readable on `#000000` without blowing out brightness.

## 5. Always-On Display (AOD) & AMOLED Burn-In Protection

Integrate AOD directly into the existing lock screen player (auto-triggered after a configurable idle timeout while playing, and manually toggleable on the lock screen):

- **Style 1 — iOS-Style Dimmed Wallpaper AOD:** Retains the lock screen album art and chosen layout, heavily dims luminance, lowers contrast, and applies a dark scrim for low power draw.
- **Style 2 — Pure AMOLED Black (`#000000`) AOD:** Pitch-black `#000000` background displaying **ONLY** four elements:
  1. Selected Lock Screen Clock
  2. Song Name
  3. Artist Name
  4. Working Player Control Buttons (`Previous`, `Play/Pause`, `Next` — fully interactive on touch)
  - Supports **Album Colored Elements** (luminance-clamped) and **Pure White** element modes.
- **Mandatory Burn-In Protection (CMF Phone 1 AMOLED, 1080 × 2400 @ 120 Hz):**
  - Apply a layout-phase `Modifier.burnInProtection()` using `Modifier.offset { IntOffset(x, y) }` that shifts the entire visible AOD root container by `±6dp` to `±10dp` on X/Y axes along a deterministic path every **60 seconds** while AOD is active (zero recomposition on shift).
  - Cap maximum element alpha/luminance in AOD mode and avoid thick solid white shapes.
  - Pause heavy continuous animations, shaders, and blur updates while AOD is active to conserve battery and GPU cycles.
