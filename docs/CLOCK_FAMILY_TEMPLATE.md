# Chorus Music — Reusable Clock Family Template

Reference blueprint based on the working **MIUI** clock family (`MIUI - 1` through `MIUI - 12`). Follow this exact pattern when adding future families (e.g., `Nothing`, `Pixel`, `One UI`) to the Lock Screen and Always-On Display (AOD) surfaces.

---

## 1. Architecture & Files Touched

| File | Role & Exact Pattern |
|---|---|
| `shared/src/jvmSharedMain/kotlin/pushkar/chorus/music/constants/PreferenceKeys.kt` | Define new face constants inside `enum class ClockFaceStyle(val displayName: String)`. Uses `LockscreenClockFaceEnabledKey` (`"lockscreen_clock_face_enabled"`) and `ClockFaceStyleKey` (`"lockscreen_clock_face_style"`). **Never delete already-persisted enum constants** — leave legacy values (e.g., `CLASSIC_CENTER`, `COMPACT_LEFT_STACK`, `STACKED_SIMPLE_CENTER`, `CLASSIC_CLEAN_INLINE`) in the enum for DataStore backward compatibility and omit them from visible lists instead. |
| `androidApp/proguard-rules.pro` | Keep enum names intact under R8 full mode (`-keep enum pushkar.chorus.music.constants.** { *; }`, `-keep enum pushkar.chorus.music.constants.ClockFaceStyle { *; }`, `-keep enum pushkar.chorus.music.constants.LockscreenClockColorMode { *; }`). |
| `androidApp/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/ChorusClockFaceRenderer.kt` | Register active faces in `ChorusClockFaceRegistry.all` as `ClockFaceSpec(style, displayName, shortLabel, usesOutlineInAod, supportsDualTone, previewScaleFactor, renderer)`. Keep `ChorusClockFaceRegistry.specFor(style)` falling back safely (`byStyle[style] ?: byStyle[ClockFaceStyle.EDITORIAL_STAGGERED_SERIF] ?: all.first()`). Pass dimensions through `ClockFaceRenderContext` (`heightScale`, `widthScale`, `letterSpacingSp`, `numberWidth`) and apply `TextStyle.withNumberWidth(numberWidth)` (`fontFeatureSettings = "tnum"` + `TextGeometricTransform(scaleX = ...)` + subtle weight mapping) so static bundled `.ttf` fonts visibly respond. |
| `androidApp/src/main/kotlin/com/music/chorus/ui/screens/settings/LockscreenSettings.kt` | Define `<Family>ClockFaceVariants: List<Pair<ClockFaceStyle, String>>`, `<Family>ClockFaceLabelByStyle`, `<Family>ClockFaceStyleSet`, and `Default<Family>ClockFace`. Keep a **single top-level** `ClockThemeThumbnailRow` (`iOS`, `One UI`, `Nothing`, `Pixel`, `MIUI`, `<NewFamily>`, `Customise` always last) and render one mutually exclusive `AnimatedVisibility` slide-down drawer directly underneath (`visible = is<Family>FamilySelected`, computed as `clockFaceEnabled && clockFaceStyle in <Family>ClockFaceStyleSet`). Keep bottom color-mode chips (`ClockColorModeChipRow`), the redundant static `"Clock faces"` row, and the `"Lock Screen & AOD"` header label removed. Include `LockscreenClockFaceEnabledKey` and `ClockFaceStyleKey` in `AllLockscreenPreferenceKeys` so Cancel/Discard reverts edits cleanly. |
| `androidApp/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/LockscreenClock.kt` | Delegate to `ChorusClockFaceRenderer` when `clockFaceEnabled && !isNothing`. Forward all 4 dimension props including `numberWidth = customNumberWidth`, plus `colorMode`, `customAccentColor`, `colorOverride`, `isAodMode`, `applyBurnInShift`, and `previewScaleFactor`. Default `clockFaceStyle = ClockFaceStyle.EDITORIAL_STAGGERED_SERIF`. |
| `androidApp/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/LockscreenPlayer.kt` | Read `LockscreenClockFaceEnabledKey` (default `false`) and `ClockFaceStyleKey` (default `ClockFaceStyle.EDITORIAL_STAGGERED_SERIF`). Forward both to `LockscreenClock` (with `applyAodBurnInShift = isDimmedWallpaperAod`) and `PureAmoledAodOverlay`. |
| `androidApp/src/main/kotlin/com/music/chorus/ui/screens/lockscreen/LockscreenAodOverlay.kt` | Accept `clockFaceEnabled` and `clockFaceStyle` (default `ClockFaceStyle.EDITORIAL_STAGGERED_SERIF`). Keep the single outer `Modifier.burnInProtection(enabled = true)` on `PureAmoledAodOverlay` and pass `applyAodBurnInShift = false` into `LockscreenClock` to avoid double-shifting. Allow `colorOverride = null` when `clockFaceEnabled && aodColorMode == LockscreenAodColorMode.ALBUM_COLORED` so dual-tone faces keep luminance-clamped album colors. |
| `androidApp/src/main/kotlin/com/music/chorus/ui/component/PlayerSlider.kt` | `ChorusSlider` wraps `onValueChange` in `handleValueChange` to update `sliderState.value = nextClamped` synchronously on every drag event before invoking `onValueChange(nextClamped)`. Do not revert this to a bare `!sliderState.isDragging` gate or the thumb/track will freeze mid-drag and teleport on release. |

### Current Active MIUI Variant Mapping (Reference)
| Label | `ClockFaceStyle` | Notes |
|---|---|---|
| `MIUI - 1` | `EDITORIAL_STAGGERED_SERIF` | Default / family tile preview (`0.16f` in top tile, `0.21f` in drawer) |
| `MIUI - 2` | `GIANT_STACK_SOLID_SPLIT` | Solid accent `HH` / solid white `mm` + right-edge `M / d` & `EEE` pill |
| `MIUI - 3` | `GIANT_STACK_HYBRID_SPLIT` | Solid accent `HH` / outline white `mm` + right-edge rail |
| `MIUI - 4` | `SERIF_SPACED_INLINE` | Wide-spaced serif `0 1 \| 1 2` with vertical accent divider |
| `MIUI - 5` | `STACKED_DATE_SPLIT` | `01` over `01 JANUARY` / `FRIDAY` over `12` |
| `MIUI - 6` | `TALL_OUTLINE` | Dual-tone hollow outline `0112` + bottom-left `1/1` / `Friday` |
| `MIUI - 7` | `TALL_SOLID` | Single-tone solid `0112` (outline in AOD) + bottom-left date |
| `MIUI - 8` | `VERTICAL_STACK_CONDENSED` | Tight left-aligned 3-row stack (`0112` / `FRIDAY` / `1/1`) |
| `MIUI - 9` | `SPLIT_HALF_FILL` | Solid `01` / outline `12` + bottom-left date |
| `MIUI - 10` | `DUAL_TONE_SOLID` | Dual-tone solid `0112` (outline in AOD) + bottom-left date |
| `MIUI - 11` | `GIANT_STACK_OUTLINE_SPLIT` | Dual outline `01` / `12` + right-edge rail |
| `MIUI - 12` | `ULTRA_TALL_MONO` | Stretched full-width `0112` + bottom-left date |

*(Excluded legacy enum constants kept for DataStore safety: `CLASSIC_CENTER`, `COMPACT_LEFT_STACK`, `STACKED_SIMPLE_CENTER`, `CLASSIC_CLEAN_INLINE`.)*

---

## 2. Slider Wiring & Drag Safety

1. **Routing Guard (`LockscreenSettings.kt`):**
   - Use `val isIosClockActive = !clockFaceEnabled && (clockStyle == LockscreenClockStyle.IOS)` (never bare `clockStyle == LockscreenClockStyle.IOS`).
   - All `clockFaceEnabled = true` families bind to `clockHeightScale`, `clockWidthScale`, `clockLetterSpacing`, and `clockNumberWidth`.
2. **Ranges & Defaults (Non-iOS / Clock Families):**
   - **Height:** `0.7f..1.6f`, reset `1.0f`
   - **Width:** `0.7f..1.25f`, reset `1.0f`
   - **Spacing:** `-4.0f..12.0f`, reset `0f`
   - **Number Width:** `0.65f..1.45f`, reset `1.0f`
3. **Instant Drag State (`LockscreenSettings.kt`):**
   - Maintain local `mutableFloatStateOf` drafts (`draftHeight`, `draftWidth`, `draftSpacing`, `draftNumberWidth`) above `Crossfade` so **both** `LockscreenCustomiserCanvas` and `ClockDimensionSelectorRow` read live draft values every frame.
   - Guard DataStore-to-draft sync inside `LaunchedEffect` with `if (activeDragDimension != ClockDimensionOption.<DIM>)`.
   - Update `activeDragDimension` and `draft*` synchronously in `onValueChange`.
   - Commit to DataStore inside `onValueChangeFinished = onSliderCommit`, and wait `delay(180L)` before clearing `activeDragDimension` so async DataStore emissions never snap the thumb back on release.
   - **Reset** clears `activeDragDimension = null` and updates **both** the draft value and persisted DataStore value immediately.
4. **Control Layer (`PlayerSlider.kt`):**
   - Keep `handleValueChange` updating `sliderState.value = nextClamped` synchronously before forwarding `onValueChange(nextClamped)`.

---

## 3. Renderer Safety & Min-Height Rules

- **Parameter Clamps (`ChorusClockFaceRenderer.kt`):**
  - `scale = previewScaleFactor.coerceIn(0.14f, 1.5f)`
  - `heightScale = heightScale.coerceIn(0.70f, 1.6f)`
  - `widthScale = widthScale.coerceIn(0.70f, 1.30f)`
  - `letterSpacingSp = letterSpacingSp.coerceIn(-6f, 16f)`
  - `numberWidth = numberWidth.coerceIn(0.65f, 1.45f)`
- **Prevent Wrapping & Collapse:**
  - Set `softWrap = false` and `maxLines = 1` on every digit, pair, and stacked label slot.
  - Wrap stretched numerals in `Modifier.stretchedVertical(scaleYFactor)` so Compose reserves scaled layout height and prevents overlap/clipping in `74.dp` thumbnails and under AOD pixel-shifting.
  - Keep internal stagger/gap floors collision-free at minimum `Height` (`0.70f`):
    - Multi-row gaps: `coerceAtLeast(2f * ctx.scale)` to `coerceAtLeast(6f * ctx.scale)` depending on face size.
    - Stretched tall rows: floor `stretchedVertical` factor (e.g., `(1.38f * ctx.heightScale).coerceAtLeast(0.95f)` for tall/hybrid/giant faces, `ctx.heightScale.coerceIn(0.76f, 1.55f)` for tight 3-row stacks).
    - Staggered faces (`EDITORIAL_STAGGERED_SERIF`): keep cluster bounds fixed (`204f..286f * ctx.scale`), floor `staggerOffsetDp` (`22f..52f * ctx.scale`) and `colonGapDp` (`>= 10f * ctx.scale`), and compress the whole cluster around center via `stretchedVertical(ctx.heightScale.coerceIn(0.72f, 1.38f))`.
  - In split/rail faces (`GIANT_STACK_*_SPLIT`), apply `scaleX = ctx.widthScale` and `stretchedVertical(...)` **only to the numeral column**, keeping the right-edge `M / d` + `EEE` pill rail undistorted.
- **AOD Rules:**
  - Convert solid fills to single hollow `Stroke(...)` outlines in AOD (never double-stroke already-outlined digits; omit `shadow` when `drawStyle` is `Stroke`).
  - Pass `applyBurnInShift = false` when rendered inside `PureAmoledAodOverlay` (outer container already shifts every 60s).
- **Precompute Locale Strings:** Compute uppercase strings inside `remember` / `ClockFaceRenderContext` rather than calling `Locale.getDefault()` directly inside `@Composable` bodies (avoids Lint `NonObservableLocale` errors).

---

## 4. Mandatory Guardrails

- **Default Color Mode:** Always keep `LockscreenClockColorMode.ALBUM_ART_DYNAMIC` (`LockscreenClockColorMode.DEFAULT`) as the default, falling back cleanly to `MaterialTheme.colorScheme` tokens when `palette.backdropKey.isNullOrBlank()`.
- **AOD Safety:** Keep `computeIosAodDimMetrics` and `burnInProtection(enabled = isDimmedWallpaperAod)` intact.
- **Artwork & Blur Layout:** Do not override `rawArtworkStyle == PlayerArtworkStyle.FULL_BLEED` (`songFullBleedMode` in `LockscreenPlayer.kt` / `previewFullBleed` in `LockscreenSettings.kt`) or inject `Modifier.blur(...)` into the full-bleed background `AsyncImage`.
- **Overlay Permission Gating:** Keep `hasOverlayPermission` (refreshed on `ON_RESUME`) and `launchOverlayPermissionSetting(context)` wired inside the `Lock Screen Player` group in `LockscreenSettings.kt` (prompting on toggle ON when `Settings.canDrawOverlays(context)` is `false`, and showing the `R.drawable.warning` action row whenever `lockscreenEnabled && !hasOverlayPermission`).
- **Picker Hygiene:** Keep **Customise** as the last tile in `ClockThemeThumbnailRow`, keep only one top-level family row, and keep no duplicate static clock rows or bottom color-mode chips.

---

## 5. Copy-Paste Checklist for Adding a New Family

1. **Enum (`PreferenceKeys.kt`)**
   - Append new `<FAMILY>_*` entries to `ClockFaceStyle` (never delete existing entries).
   - Confirm `proguard-rules.pro` keeps `pushkar.chorus.music.constants.ClockFaceStyle`.
2. **Renderer (`ChorusClockFaceRenderer.kt`)**
   - Implement each face composable using `ctx.colors`, `ctx.scale`, `ctx.heightScale`, `ctx.widthScale`, `ctx.letterSpacingSp`, `ctx.numberWidth` (`withNumberWidth`).
   - Add `softWrap = false`, `maxLines = 1`, safe spacing/scale floors, and single-stroke AOD rendering.
   - Precompute any uppercase/localized text inside `ClockFaceRenderContext`.
   - Append each `ClockFaceSpec` to `ChorusClockFaceRegistry.all` with a tuned `previewScaleFactor` sized for the `74.dp` thumbnail box.
3. **Drawer & Top-Level Tile (`LockscreenSettings.kt`)**
   - Add `<Family>ClockFaceVariants`, `<Family>ClockFaceLabelByStyle`, `<Family>ClockFaceStyleSet`, and `Default<Family>ClockFace`.
   - Add the family tile to `ClockThemeThumbnailRow` **before** `Customise`, previewing its default face via `ChorusClockFaceRenderer`.
   - Add `is<Family>FamilySelected = clockFaceEnabled && clockFaceStyle in <Family>ClockFaceStyleSet` and wrap its variant `LazyRow` inside `AnimatedVisibility(visible = is<Family>FamilySelected, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut())`.
   - Ensure tapping any other family tile switches cleanly and collapses the drawer (`onClockFaceEnabledChange(false)` for OS presets, or switching `clockFaceStyle` for another `ClockFaceStyle` family).
   - Update the sheet header subtitle mapping if you want custom labels like `"<Family> - X · <ColorMode>"`.
4. **Static Checks (Before Building)**
   - Confirm 1:1 count parity between `ChorusClockFaceRegistry.all` and the union of visible `*ClockFaceVariants` lists.
   - Confirm `specFor(style)` falls back to a valid active face.
   - Confirm balanced braces, zero duplicate imports, and zero changes to `PlayerSlider.kt` drag handling, `ALBUM_ART_DYNAMIC` defaults, AOD dimming/burn-in protection, artwork/blur layout, or overlay permission gating.
   - Run `:androidApp:assembleArm64Debug` and verify on device: slider drag moves smoothly every frame, min `Height` (`0.70f`) never collapses/wraps, thumbnails fit cleanly in `74.dp`, and AOD renders single outlines with pixel shifting.
