"""Generate Android seasonal icon resources using the exact full-resolution source image."""

import shutil
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SEASONAL_DIR = ROOT / "seasonal"
RES_SEASONAL_DIR = ROOT / "app" / "src" / "main" / "res-seasonal"

IMAGE_EXTS = {".png", ".jpg", ".jpeg", ".webp"}


def find_season_images():
    seasons = []
    for entry in sorted(SEASONAL_DIR.iterdir()):
        if not entry.is_dir():
            continue
        images = [p for p in sorted(entry.iterdir()) if p.is_file() and p.suffix.lower() in IMAGE_EXTS]
        if images:
            seasons.append((entry.name.lower().replace("-", "_").replace(" ", "_"), images[0]))
    return seasons


def sample_bg_hex(img_path: Path) -> str:
    rgb = Image.open(img_path).convert("RGB")
    w, h = rgb.size
    px = rgb.getpixel((max(0, w // 12), max(0, h // 12)))
    if max(px) < 12:
        return "#000000"
    return f"#{px[0]:02X}{px[1]:02X}{px[2]:02X}"


def main():
    seasons = find_season_images()
    if not seasons:
        print("No seasonal images found in seasonal/<name>/")
        return

    if RES_SEASONAL_DIR.exists():
        shutil.rmtree(RES_SEASONAL_DIR)

    colors_lines = ["<resources>"]
    anydpi_dir = RES_SEASONAL_DIR / "mipmap-anydpi-v26"
    anydpi_dir.mkdir(parents=True, exist_ok=True)
    nodpi_dir = RES_SEASONAL_DIR / "drawable-nodpi"
    nodpi_dir.mkdir(parents=True, exist_ok=True)
    xxxhdpi_dir = RES_SEASONAL_DIR / "mipmap-xxxhdpi"
    xxxhdpi_dir.mkdir(parents=True, exist_ok=True)

    for season, img_path in seasons:
        bg_hex = sample_bg_hex(img_path)
        res_name = f"ic_launcher_{season}"
        bg_name = f"{res_name}_background"
        src_drawable_name = f"{res_name}_src"
        ext = img_path.suffix.lower()

        colors_lines.append(f'    <color name="{bg_name}">{bg_hex}</color>')

        # Copy exact original image untouched (no downscaling or recompression)
        shutil.copy2(img_path, nodpi_dir / f"{src_drawable_name}{ext}")
        shutil.copy2(img_path, xxxhdpi_dir / f"{res_name}{ext}")
        shutil.copy2(img_path, xxxhdpi_dir / f"{res_name}_round{ext}")

        adaptive_xml = (
            '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            f'    <background android:drawable="@color/{bg_name}"/>\n'
            '    <foreground>\n'
            '        <inset\n'
            f'            android:drawable="@drawable/{src_drawable_name}"\n'
            '            android:inset="16%" />\n'
            '    </foreground>\n'
            '</adaptive-icon>\n'
        )
        (anydpi_dir / f"{res_name}.xml").write_text(adaptive_xml, encoding="utf-8")
        (anydpi_dir / f"{res_name}_round.xml").write_text(adaptive_xml, encoding="utf-8")

        print(f"Copied exact '{img_path.name}' for '{season}' (bg={bg_hex})")

    colors_lines.append("</resources>\n")
    values_dir = RES_SEASONAL_DIR / "values"
    values_dir.mkdir(parents=True, exist_ok=True)
    (values_dir / "seasonal_icon_colors.xml").write_text("\n".join(colors_lines), encoding="utf-8")


if __name__ == "__main__":
    main()
