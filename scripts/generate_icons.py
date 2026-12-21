#!/usr/bin/env python3
"""
Generates AeroFlow Android launcher icons (adaptive v26 + monochrome + legacy mdpi..xxxhdpi)
for all 4 AppIconVariant options using Pillow.

Variants:
  - DEFAULT      (ic_launcher)        : Cosmic Black Hole pixel-art on #000000
  - AMOLED_DARK  (ic_launcher_amoled) : Glowing white orbital ring + spark on #000000
  - NEON_GLASS   (ic_launcher_neon)   : Purple -> cyan glassmorphic ring on #05050A
  - MINIMAL_MONO (ic_launcher_mono)   : High-contrast monochrome eclipse glyph on #111114
"""

from __future__ import annotations

import math
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

REPO_ROOT = Path(__file__).resolve().parent.parent
RES_DIR = REPO_ROOT / "app" / "src" / "main" / "res"
DEFAULT_SOURCE = Path(
    "/home/antigravity/upload/d9f54846-9210-4ca1-9fa7-1b50b06ec693/2fcbcf49f175cd1999dbca865ea1ddfe.jpg"
)

DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

# 108dp adaptive icon rendered at 4x (432px) for crispness
ADAPTIVE_SIZE = 432
SAFE_ZONE_RATIO = 66.0 / 108.0  # Android adaptive icon inner safe circle (~61.1%)


def ensure_dir(path: Path) -> None:
    path.mkdir(parents=True, exist_ok=True)


def circular_mask(size: int) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    return mask


def rounded_square_mask(size: int, radius_ratio: float = 0.22) -> Image.Image:
    mask = Image.new("L", (size, size), 0)
    draw = ImageDraw.Draw(mask)
    r = int(size * radius_ratio)
    draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=r, fill=255)
    return mask


def save_adaptive_xml(base_name: str, bg_color_name: str, fg_name: str, mono_name: str) -> None:
    anydpi_dir = RES_DIR / "mipmap-anydpi-v26"
    ensure_dir(anydpi_dir)
    xml = f"""<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/{bg_color_name}" />
    <foreground android:drawable="@drawable/{fg_name}" />
    <monochrome android:drawable="@drawable/{mono_name}" />
</adaptive-icon>
"""
    (anydpi_dir / f"{base_name}.xml").write_text(xml, encoding="utf-8")
    (anydpi_dir / f"{base_name}_round.xml").write_text(xml, encoding="utf-8")


def save_legacy_mipmaps(base_name: str, composite_432: Image.Image) -> None:
    for density, px in DENSITIES.items():
        out_dir = RES_DIR / f"mipmap-{density}"
        ensure_dir(out_dir)

        sq = composite_432.resize((px, px), Image.Resampling.LANCZOS)
        sq_out = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        sq_out.paste(sq, (0, 0), rounded_square_mask(px))
        sq_out.save(out_dir / f"{base_name}.png")

        rd_out = Image.new("RGBA", (px, px), (0, 0, 0, 0))
        rd_out.paste(sq, (0, 0), circular_mask(px))
        rd_out.save(out_dir / f"{base_name}_round.png")


def build_default_cosmic() -> None:
    """Builds the default Cosmic Black Hole icon from the uploaded pixel-art source."""
    src = Image.open(DEFAULT_SOURCE).convert("RGB")
    safe_px = int(ADAPTIVE_SIZE * SAFE_ZONE_RATIO)
    # Trim pure-black outer margin slightly if large, keeping square centering
    w, h = src.size
    side = min(w, h)
    left = (w - side) // 2
    top = (h - side) // 2
    cropped = src.crop((left, top, left + side, top + side))

    # Crisp nearest-neighbor scale to preserve pixel-art aesthetic inside safe zone
    scaled = cropped.resize((safe_px, safe_px), Image.Resampling.NEAREST).convert("RGBA")

    # Adaptive foreground (transparent background, artwork centered inside 66dp circle)
    fg = Image.new("RGBA", (ADAPTIVE_SIZE, ADAPTIVE_SIZE), (0, 0, 0, 0))
    offset = (ADAPTIVE_SIZE - safe_px) // 2
    # Fade pure near-black corners of source into transparency on the adaptive foreground
    px_data = scaled.getdata()
    cleaned = []
    for r, g, b, _ in px_data:
        lum = max(r, g, b)
        if lum <= 10:
            cleaned.append((0, 0, 0, 0))
        else:
            cleaned.append((r, g, b, 255))
    scaled.putdata(cleaned)
    fg.paste(scaled, (offset, offset), scaled)

    # Monochrome silhouette for Android 13+ themed icons
    mono = Image.new("RGBA", (ADAPTIVE_SIZE, ADAPTIVE_SIZE), (0, 0, 0, 0))
    mono_src = fg.convert("L").point(lambda p: 255 if p > 48 else 0)
    mono_white = Image.new("RGBA", (ADAPTIVE_SIZE, ADAPTIVE_SIZE), (255, 255, 255, 255))
    mono.paste(mono_white, (0, 0), mono_src)

    drawable_dir = RES_DIR / "drawable"
    ensure_dir(drawable_dir)
    fg.save(drawable_dir / "ic_launcher_foreground.png")
    mono.save(drawable_dir / "ic_launcher_monochrome.png")

    # Composite for legacy mipmaps
    comp = Image.new("RGBA", (ADAPTIVE_SIZE, ADAPTIVE_SIZE), (0, 0, 0, 255))
    comp.alpha_composite(fg)
    save_adaptive_xml("ic_launcher", "ic_launcher_background", "ic_launcher_foreground", "ic_launcher_monochrome")
    save_legacy_mipmaps("ic_launcher", comp)


def draw_orbital_ring(size: int, center: tuple[int, int], rx: int, ry: int, angle_deg: float, width: int, color: tuple[int, int, int, int]) -> Image.Image:
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(layer)
    cx, cy = center
    draw.ellipse((cx - rx, cy - ry, cx + rx, cy + ry), outline=color, width=width)
    return layer.rotate(angle_deg, resample=Image.Resampling.BICUBIC, center=center)


def build_amoled_dark() -> None:
    """Minimal glowing white orbital ring + hand spark on pure #000000."""
    size = ADAPTIVE_SIZE
    cx, cy = size // 2, size // 2
    fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # Subtle outer glow
    glow = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.ellipse((cx - 102, cy - 102, cx + 102, cy + 102), outline=(255, 255, 255, 110), width=16)
    glow = glow.filter(ImageFilter.GaussianBlur(14))
    fg.alpha_composite(glow)

    # Crisp primary orbital ring
    draw = ImageDraw.Draw(fg)
    draw.ellipse((cx - 98, cy - 98, cx + 98, cy + 98), outline=(255, 255, 255, 245), width=12)

    # Tilted secondary orbit
    orbit = draw_orbital_ring(size, (cx, cy), 124, 52, -26, 8, (226, 232, 240, 210))
    fg.alpha_composite(orbit)

    # Central geometric 4-point spark (air gesture touchpoint)
    spark_r = 26
    spark_in = 7
    pts = [
        (cx, cy - spark_r),
        (cx + spark_in, cy - spark_in),
        (cx + spark_r, cy),
        (cx + spark_in, cy + spark_in),
        (cx, cy + spark_r),
        (cx - spark_in, cy + spark_in),
        (cx - spark_r, cy),
        (cx - spark_in, cy - spark_in),
    ]
    draw = ImageDraw.Draw(fg)
    draw.polygon(pts, fill=(255, 255, 255, 255))

    # Small orbiting satellite dot
    draw.ellipse((cx + 96, cy - 52, cx + 114, cy - 34), fill=(255, 255, 255, 255))

    # Monochrome
    mono = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    mono_mask = fg.split()[3].point(lambda a: 255 if a > 90 else 0)
    mono.paste(Image.new("RGBA", (size, size), (255, 255, 255, 255)), (0, 0), mono_mask)

    drawable_dir = RES_DIR / "drawable"
    fg.save(drawable_dir / "ic_launcher_amoled_foreground.png")
    mono.save(drawable_dir / "ic_launcher_amoled_monochrome.png")

    comp = Image.new("RGBA", (size, size), (0, 0, 0, 255))
    comp.alpha_composite(fg)
    save_adaptive_xml(
        "ic_launcher_amoled",
        "ic_launcher_amoled_background",
        "ic_launcher_amoled_foreground",
        "ic_launcher_amoled_monochrome",
    )
    save_legacy_mipmaps("ic_launcher_amoled", comp)


def build_neon_glass() -> None:
    """Layered purple (#8B5CF6) -> electric-blue (#38BDF8) glassmorphic ring on #05050A."""
    size = ADAPTIVE_SIZE
    cx, cy = size // 2, size // 2
    fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))

    # Gradient mask for rings & spark
    grad = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    gp = grad.load()
    c1 = (139, 92, 246)  # #8B5CF6
    c2 = (56, 189, 248)  # #38BDF8
    for y in range(size):
        for x in range(size):
            t = max(0.0, min(1.0, (x + y) / (2.0 * size)))
            r = int(c1[0] + (c2[0] - c1[0]) * t)
            g = int(c1[1] + (c2[1] - c1[1]) * t)
            b = int(c1[2] + (c2[2] - c1[2]) * t)
            gp[x, y] = (r, g, b, 255)

    shape = Image.new("L", (size, size), 0)
    sd = ImageDraw.Draw(shape)
    # Outer glass ring
    sd.ellipse((cx - 104, cy - 104, cx + 104, cy + 104), outline=255, width=22)
    # Inner faint ring
    sd.ellipse((cx - 64, cy - 64, cx + 64, cy + 64), outline=160, width=8)
    # Tilted orbital ribbon
    orbit_mask = Image.new("L", (size, size), 0)
    od = ImageDraw.Draw(orbit_mask)
    od.ellipse((cx - 126, cy - 50, cx + 126, cy + 50), outline=235, width=10)
    orbit_mask = orbit_mask.rotate(-22, resample=Image.Resampling.BICUBIC, center=(cx, cy))
    shape = Image.eval(Image.blend(shape, orbit_mask, 0.5), lambda v: min(255, int(v * 1.9)))

    # Center pulse dot
    sd = ImageDraw.Draw(shape)
    sd.ellipse((cx - 22, cy - 22, cx + 22, cy + 22), fill=255)

    colored = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    colored.paste(grad, (0, 0), shape)

    glow = colored.filter(ImageFilter.GaussianBlur(16))
    fg.alpha_composite(glow)
    fg.alpha_composite(colored)

    # Crisp glass highlight arc
    spec = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    spd = ImageDraw.Draw(spec)
    spd.arc((cx - 104, cy - 104, cx + 104, cy + 104), start=205, end=315, fill=(255, 255, 255, 190), width=5)
    fg.alpha_composite(spec)

    # Monochrome
    mono = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    mono_mask = shape.point(lambda a: 255 if a > 100 else 0)
    mono.paste(Image.new("RGBA", (size, size), (255, 255, 255, 255)), (0, 0), mono_mask)

    drawable_dir = RES_DIR / "drawable"
    fg.save(drawable_dir / "ic_launcher_neon_foreground.png")
    mono.save(drawable_dir / "ic_launcher_neon_monochrome.png")

    comp = Image.new("RGBA", (size, size), (5, 5, 10, 255))
    comp.alpha_composite(fg)
    save_adaptive_xml(
        "ic_launcher_neon",
        "ic_launcher_neon_background",
        "ic_launcher_neon_foreground",
        "ic_launcher_neon_monochrome",
    )
    save_legacy_mipmaps("ic_launcher_neon", comp)


def build_minimal_mono() -> None:
    """Clean high-contrast monochrome geometric wave/eclipse glyph on #111114."""
    size = ADAPTIVE_SIZE
    cx, cy = size // 2, size // 2
    fg = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(fg)

    # Eclipse outer disc
    draw.ellipse((cx - 96, cy - 96, cx + 96, cy + 96), fill=(245, 245, 247, 255))
    # Inner cutout shifted slightly to form crisp crescent eclipse
    draw.ellipse((cx - 56, cy - 92, cx + 106, cy + 70), fill=(0, 0, 0, 0))

    # Minimal geometric wave lines below eclipse
    for idx, y_off in enumerate([58, 84]):
        amp = 10
        pts = []
        span = 88 - idx * 20
        for i in range(41):
            t = i / 40.0
            x = cx - span + t * (2 * span)
            y = cy + y_off + math.sin(t * math.pi * 2.0) * amp
            pts.append((x, y))
        draw.line(pts, fill=(245, 245, 247, 255), width=10, joint="curve")

    mono = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    mono_mask = fg.split()[3].point(lambda a: 255 if a > 90 else 0)
    mono.paste(Image.new("RGBA", (size, size), (255, 255, 255, 255)), (0, 0), mono_mask)

    drawable_dir = RES_DIR / "drawable"
    fg.save(drawable_dir / "ic_launcher_mono_foreground.png")
    mono.save(drawable_dir / "ic_launcher_mono_monochrome.png")

    comp = Image.new("RGBA", (size, size), (17, 17, 20, 255))
    comp.alpha_composite(fg)
    save_adaptive_xml(
        "ic_launcher_mono",
        "ic_launcher_mono_background",
        "ic_launcher_mono_foreground",
        "ic_launcher_mono_monochrome",
    )
    save_legacy_mipmaps("ic_launcher_mono", comp)


def write_background_colors() -> None:
    values_dir = RES_DIR / "values"
    ensure_dir(values_dir)
    colors_xml = """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <color name="ic_launcher_background">#FF000000</color>
    <color name="ic_launcher_amoled_background">#FF000000</color>
    <color name="ic_launcher_neon_background">#FF05050A</color>
    <color name="ic_launcher_mono_background">#FF111114</color>
</resources>
"""
    (values_dir / "ic_launcher_colors.xml").write_text(colors_xml, encoding="utf-8")


def main() -> None:
    write_background_colors()
    build_default_cosmic()
    build_amoled_dark()
    build_neon_glass()
    build_minimal_mono()
    print("Generated all 4 AeroFlow launcher icon variants under:", RES_DIR)


if __name__ == "__main__":
    main()
