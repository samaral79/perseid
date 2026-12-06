#!/usr/bin/env python3
"""Draws Perseid's bundled wallpapers, banner and icon from scratch. Needs numpy and Pillow."""
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).parent.parent
OUT = ROOT / "app/src/main/res/drawable-nodpi"
PHONE_OUT = ROOT / "phone/src/main/res/drawable-nodpi"
W, H = 1920, 1080
rng = np.random.default_rng(812)  # the Perseids peak around 12 August


def noise(octaves=5, base=3):
    """Smooth noise in 0..1, built from stretched random grids."""
    total = np.zeros((H, W))
    for o in range(octaves):
        n = base * 2**o
        grid = Image.fromarray((rng.random((n, n * 2)) * 255).astype("uint8"))
        total += np.asarray(grid.resize((W, H), Image.BICUBIC), float) / 255 / 2**o
    return (total - total.min()) / (total.max() - total.min())


def sky():
    y = np.linspace(0, 1, H)[:, None, None]
    stops = [(0, (4, 6, 20)), (0.45, (14, 20, 62)), (0.72, (52, 36, 104)), (0.88, (132, 62, 118)), (1, (196, 98, 104))]
    xs = [s[0] for s in stops]
    img = np.concatenate([np.interp(y, xs, [s[1][c] for s in stops]) for c in range(3)], axis=2)
    img = np.broadcast_to(img, (H, W, 3)).copy()
    # A faint diagonal Milky Way.
    yy, xx = np.mgrid[0:H, 0:W]
    band = np.exp(-(((yy - 0.95 * H + 0.5 * xx) / 190) ** 2)) * (0.35 + 0.65 * noise())
    img += band[..., None] * np.array([46, 58, 104])
    density = 0.0005 + 0.0035 * band
    lit = rng.random((H, W)) < density
    img[lit] += (rng.random(lit.sum()) ** 3 * 215 + 30)[:, None]
    img += rng.normal(0, 1.2, (H, W, 1))  # dither, so the gradient does not band
    return Image.fromarray(img.clip(0, 255).astype("uint8"))


def glow(img, draw_fn, radius):
    layer = Image.new("RGB", img.size)
    draw_fn(ImageDraw.Draw(layer))
    blurred = np.asarray(layer.filter(ImageFilter.GaussianBlur(radius)), int)
    layer = layer.filter(ImageFilter.GaussianBlur(radius / 6))  # softens the jagged edge
    return Image.fromarray((np.asarray(img, int) + blurred + np.asarray(layer, int) // 2).clip(0, 255).astype("uint8"))


def meteor(img, head, tail, width):
    def draw(d):
        steps = 120
        for i in range(steps):
            t = i / steps
            p = [tail[k] + (head[k] - tail[k]) * t for k in (0, 1)]
            q = [tail[k] + (head[k] - tail[k]) * (t + 1 / steps) for k in (0, 1)]
            c = t**2
            d.line([*p, *q], fill=(int(200 * c), int(225 * c), int(255 * c)), width=max(1, round(width * t)))
    return glow(img, draw, width * 1.5)


def hills(img):
    d = ImageDraw.Draw(img)
    x = np.arange(0, W + 8, 8)
    for base, amp, color in [(800, 70, (46, 32, 78)), (880, 60, (26, 20, 52)), (960, 50, (10, 9, 26))]:
        phase = rng.random(5) * 6.28
        ridge = sum(np.sin(x / W * 6.28 * (k + 1) * 0.8 + phase[k]) / (k + 1) for k in range(5))
        d.polygon([(0, H), *zip(x.tolist(), (H - 1080 + base - ridge * amp).tolist()), (W, H)], fill=color)
    return img


def main(font_path):
    global W, H
    OUT.mkdir(parents=True, exist_ok=True)
    wall = hills(meteor(sky(), (1430, 330), (1130, 180), 5))
    wall.save(OUT / "wallpaper.jpg", quality=92)

    banner = wall.crop((560, 60, 1520, 600)).resize((640, 360), Image.LANCZOS)
    text = ImageDraw.Draw(banner)
    text.text((320, 245), "Perseid", font=ImageFont.truetype(font_path, 84), fill="white", anchor="mm")
    banner.resize((320, 180), Image.LANCZOS).save(OUT / "banner.png")

    icon = wall.crop((500, 60, 1040, 600)).resize((384, 384), Image.LANCZOS)
    icon = meteor(icon, (285, 265), (90, 110), 16).resize((192, 192), Image.LANCZOS)
    mask = Image.new("L", (768, 768))
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 767, 767), 170, fill=255)
    icon.putalpha(mask.resize((192, 192), Image.LANCZOS))
    icon.save(OUT / "icon.png")

    W, H = 1080, 2340
    PHONE_OUT.mkdir(parents=True, exist_ok=True)
    icon.save(PHONE_OUT / "icon.png")
    hills(meteor(sky(), (800, 960), (480, 790), 6)).save(PHONE_OUT / "wallpaper.jpg", quality=92)


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit(f"usage: {sys.argv[0]} FONT.ttf")
    main(sys.argv[1])
