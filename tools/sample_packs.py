#!/usr/bin/env python3
"""Creates sample-packs.zip with sticker packs for screenshots and for trying out the app.

Needs Pillow and the font Noto Color Emoji. Import the file in the settings of the app:
    python3 tools/sample_packs.py [output file]
"""
import io
import json
import math
import random
import subprocess
import sys
import zipfile

from PIL import Image, ImageDraw, ImageFont

SIZE = 512
MAX_STICKER_SIZE = 500 * 1024

# Name, identifier, one emoji per sticker, and which stickers are solid pictures (every n-th)
PACKS = [
    ("Sample: Animals", "animals", "🐶🐱🐭🐹🐰🦊🐻🐼🐨🐯🦁🐮🐷🐸", 0),
    ("Sample: Food", "food", "🍎🍕🍔🍟🍣🍩🍪🎂", 0),
    ("Sample: Mixed", "mixed", "🚗🌵🚀🌻🚲🍄⛵🌍🎈🌴🚂🌈🎸🌙🏀", 2),
    ("Sample: Three", "three", "👻🎃🤖", 0),
    ("Sample: Full pack with a very long name to test", "full",
     "😀😂😍😎🤔😴😭😡🥳🤯🥶😇🤠🤡👽💩🙈🙉🙊🐵🐔🐧🐦🦄🐝🐛🦋🐌🐞🐢", 3),
]

FONT = ImageFont.truetype(
    subprocess.check_output(["fc-match", "-f", "%{file}", "Noto Color Emoji"], text=True), 109
)


def draw_emoji(emoji):
    image = Image.new("RGBA", (136, 136))
    ImageDraw.Draw(image).text((0, 0), emoji, font=FONT, embedded_color=True)
    image = image.crop(image.getbbox())
    scale = 440 / max(image.size)
    return image.resize((round(image.width * scale), round(image.height * scale)), Image.LANCZOS)


def to_webp(frames):
    buffer = io.BytesIO()
    frames[0].save(buffer, "WEBP", save_all=True, append_images=frames[1:],
                   duration=140, loop=0, quality=70, method=2)
    assert buffer.tell() < MAX_STICKER_SIZE
    return buffer.getvalue()


def cutout(emoji):
    """An emoji without a background that moves from side to side."""
    image = draw_emoji(emoji)
    frames = []
    for angle in (-6, 0, 6, 0):
        frame = Image.new("RGBA", (SIZE, SIZE))
        rotated = image.rotate(angle, expand=True, resample=Image.BICUBIC)
        rotated.thumbnail((500, 500))
        frame.alpha_composite(rotated, ((SIZE - rotated.width) // 2, (SIZE - rotated.height) // 2))
        frames.append(frame)
    return to_webp(frames)


def scene(emoji):
    """A picture that fills the whole sticker, like a photo."""
    top, bottom = [tuple(random.randint(40, 230) for _ in range(3)) for _ in range(2)]
    image = draw_emoji(emoji).resize((230, 230))
    frames = []
    for index in range(4):
        frame = Image.new("RGBA", (SIZE, SIZE))
        draw = ImageDraw.Draw(frame)
        for y in range(SIZE):
            color = tuple(int(a + (b - a) * y / (SIZE - 1)) for a, b in zip(top, bottom))
            draw.line([(0, y), (SIZE, y)], fill=color + (255,))
        wave = [(x, 380 + 30 * math.sin(x / 70 + index * math.pi / 2)) for x in range(0, 513, 16)]
        draw.polygon([(0, SIZE), (0, 380), *wave, (SIZE, SIZE)], fill=(30, 60, 70, 255))
        frame.alpha_composite(image, (141, 150 - 10 * (index % 2)))
        frames.append(frame)
    return to_webp(frames)


def main(output):
    random.seed(4)  # Always the same colors
    manifest = []
    with zipfile.ZipFile(output, "w") as archive:
        for number, (name, identifier, emojis, solid) in enumerate(PACKS, 1):
            stickers = []
            for position, emoji in enumerate(emojis, 1):
                path = f"pack{number}/sticker{position}.webp"
                is_solid = solid and position % solid == 0
                archive.writestr(path, (scene if is_solid else cutout)(emoji))
                stickers.append({"image": path, "emojis": [emoji]})
            manifest.append({
                "identifier": f"stickerlink_sample_{identifier}", "imageDataVersion": "1",
                "name": name, "publisher": "StickerLink", "stickers": stickers
            })
        archive.writestr(
            "stickerlink.json", json.dumps({"version": 1, "packs": manifest}, ensure_ascii=False)
        )


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "sample-packs.zip")
