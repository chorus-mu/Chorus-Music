# Seasonal App Icons

This folder stores source artwork for seasonal Chorus launcher icons, separate from `app/src/main/res/`.

## Structure
- `seasonal/<season_name>/<image>.png` — Master artwork for a season (for example, `seasonal/christmas/hohologo.png`).
- `app/src/main/res-seasonal/` — Auto-generated Android mipmaps, adaptive icon XMLs, and background colors wired into `app/build.gradle.kts`.

## Adding or Changing a Seasonal Icon
1. Add or replace the image inside `seasonal/<season_name>/` (e.g. `seasonal/halloween/logo.png` or replace `seasonal/christmas/hohologo.png`).
2. Run the generator from the repo root:
   ```powershell
   python seasonal\generate_seasonal_icons.py
   ```
3. For a **brand-new** season name, also add an `<activity-alias>` in `app/src/main/AndroidManifest.xml` (e.g. `.MainActivityHalloween`) and an entry in `IconUtils.SeasonalIcon`.
