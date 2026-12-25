#!/usr/bin/env python3
"""Builds most of site/media for the website: the animations as small videos and the stickers of
one photo. The files clip_* and packs_* are recordings of the app.

Run it again after updating design/demo*.gif or design/photo.png:

    python3 tools/site_media.py

Needs Pillow and ffmpeg.
"""
import subprocess
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parent.parent
DESIGN, MEDIA = ROOT / "design", ROOT / "site/media"
STICKERS = ["photo", "cut_out", "border", "text", "drawing"]


def videos():
    for name in ("demo", "demo_trim", "demo_chat"):
        source, poster = DESIGN / f"{name}.gif", MEDIA / f"{name}.webp"
        subprocess.run([
            "ffmpeg", "-v", "error", "-y", "-i", source, "-an", "-c:v", "libx264", "-crf", "20",
            "-preset", "veryslow", "-pix_fmt", "yuv420p", "-movflags", "+faststart",
            MEDIA / f"{name}.mp4",
        ], check=True)
        frames = Image.open(source)
        frames.seek(frames.n_frames * 2 // 3)
        frames.convert("RGB").save(poster, quality=85)


def stickers():
    """Cuts the five pictures out of design/photo.png, without their rounded corners."""
    image = Image.open(DESIGN / "photo.png").convert("RGB")
    # Below the stickers, so that only the space between the pictures has the color of the background
    y = 690
    row = image.crop((0, y, image.width, y + 1))
    difference = ImageChops.difference(row, Image.new("RGB", row.size, "#F4FBFA")).convert("L")
    filled = [difference.getpixel((x, 0)) > 12 for x in range(image.width)]
    starts = [x for x in range(1, image.width) if filled[x] and not filled[x - 1]]
    ends = [x for x in range(1, image.width) if not filled[x] and filled[x - 1]]
    areas = [area for area in zip(starts, ends) if area[1] - area[0] > 200]
    assert len(areas) == len(STICKERS), areas
    for name, (left, right) in zip(STICKERS, areas):
        x = (left + right) // 2 - 150
        column = image.crop((x, 0, x + 1, image.height))
        difference = ImageChops.difference(column, Image.new("RGB", column.size, "#F4FBFA")).convert("L")
        bottom = max(y for y in range(image.height) if difference.getpixel((0, y)) > 12) + 1
        height = (right - left) * 4 // 3
        image.crop((left + 2, bottom - height + 2, right - 2, bottom - 2)).save(MEDIA / f"{name}.webp", quality=90)


if __name__ == "__main__":
    MEDIA.mkdir(parents=True, exist_ok=True)
    videos()
    stickers()
