#!/usr/bin/env python3
"""Builds design/photo.png, which shows several stickers made from the same picture.

The picture and the stickers are drawn here with the font and the borders of the app. The last
sticker comes from design/screenshot_draw.png, so run it again after updating that file:

    python3 tools/photo_image.py [file for the picture alone]

Needs Pillow, fontconfig and the font Noto Color Emoji.
"""
import math
import random
import sys

from PIL import Image, ImageDraw, ImageFilter, ImageFont

from flow_image import (
    BACKGROUND, DESIGN, PRIMARY, S, TEXT, TEXT_SOFT, edited_sticker, font, rounded_mask,
)
from sample_packs import draw_emoji

FONTS = DESIGN.parent / "app/src/main/res/font"


def picture():
    """A cat in a meadow, 900 x 1200 pixels."""
    random.seed(7)  # Always the same flowers
    width, height = 900, 1200
    image = Image.new("RGB", (width, height))
    draw = ImageDraw.Draw(image)
    for y in range(height):
        part = min(1, y / 700)
        color = tuple(round(a + (b - a) * part) for a, b in zip((92, 172, 238), (206, 210, 238)))
        draw.line((0, y, width, y), fill=color)
    for base, size, length, shift, color in (
        (690, 45, 210, 0.4, (124, 186, 112)), (800, 40, 260, 2.6, (82, 158, 80)),
    ):
        hill = [(x, base + size * math.sin(x / length + shift)) for x in range(0, width + 10, 10)]
        draw.polygon([(0, height), *hill, (width, height)], fill=color)

    def place(emoji, x, y, size):
        drawn = draw_emoji(emoji)
        drawn.thumbnail((size, size), Image.Resampling.LANCZOS)
        image.paste(drawn, (round(x - drawn.width / 2), round(y - drawn.height / 2)), drawn)

    place("☁️", 200, 140, 220)
    place("☁️", 700, 250, 190)
    for index in range(14):
        place("🌻🌷"[index % 2], 60 + index * 61 + random.randint(-15, 15), random.randint(960, 1150), 72)
    shadow = Image.new("L", image.size, 0)
    ImageDraw.Draw(shadow).ellipse((240, 850, 680, 930), fill=90)
    image.paste((20, 60, 20), (0, 0), shadow.filter(ImageFilter.GaussianBlur(18)))
    place("🐱", 460, 660, 500)
    return image


def with_border(sticker, width):
    """The sticker with a white outline, like the border in the app."""
    result = Image.new("RGBA", (sticker.width + 2 * width, sticker.height + 2 * width))
    shape = Image.new("L", result.size, 0)
    shape.paste(sticker.getchannel("A").point(lambda alpha: 255 if alpha > 100 else 0), (width, width))
    outline = shape.filter(ImageFilter.GaussianBlur(width / 2)).point(lambda a: min(255, max(0, (a - 12) * 12)))
    result.paste("white", (0, 0), outline)
    result.alpha_composite(sticker, (width, width))
    return result


def with_text(sticker, text):
    result = Image.new("RGBA", (sticker.width, sticker.height + 30))
    result.alpha_composite(sticker)
    ImageDraw.Draw(result).text(
        (result.width / 2, result.height - 8), text, anchor="mb", fill="white",
        font=ImageFont.truetype(str(FONTS / "bangers.ttf"), 104), stroke_width=9, stroke_fill="black",
    )
    return result


def main():
    margin, gap, tile, photo_width, arrow = 70, 40, 400, 400, 150
    top, height = 190, 800
    cat = draw_emoji("🐱")
    stickers = [
        ("Cut out", "Without background", cat),
        ("Border", "Width and colour", with_border(cat, 18)),
        ("Text", "Several fonts", with_text(with_border(cat, 18), "HELLO!")),
        ("Drawing", "With pen and eraser", edited_sticker()),
    ]
    width = 2 * margin + photo_width + arrow + len(stickers) * tile + (len(stickers) - 1) * gap
    canvas = Image.new("RGB", (width * S, height * S), BACKGROUND)
    draw = ImageDraw.Draw(canvas)
    title_font, text_font = font("Bold", 48), font("Regular", 38)

    def caption(center, title, text):
        draw.text((center * S, 52 * S), title, font=title_font, fill=TEXT, anchor="ma")
        draw.text((center * S, 112 * S), text, font=text_font, fill=TEXT_SOFT, anchor="ma")

    caption(margin + photo_width / 2, "One photo", "From your device")
    photo = picture().resize((photo_width * S, photo_width * 4 // 3 * S), Image.Resampling.LANCZOS)
    canvas.paste(photo, (margin * S, top * S), rounded_mask(photo.size, 34 * S))

    middle = top + photo_width * 2 // 3
    left = margin + photo_width + 28
    right = margin + photo_width + arrow - 28
    draw.line((left * S, middle * S, (right - 16) * S, middle * S), fill=PRIMARY, width=6 * S)
    draw.polygon(
        [(right * S, middle * S), ((right - 24) * S, (middle - 16) * S), ((right - 24) * S, (middle + 16) * S)],
        fill=PRIMARY,
    )

    for index, (title, text, sticker) in enumerate(stickers):
        x = margin + photo_width + arrow + index * (tile + gap)
        caption(x + tile / 2, title, text)
        bottom = top + photo_width * 4 // 3
        draw.rounded_rectangle((x * S, top * S, (x + tile) * S, bottom * S), 34 * S, fill="#0E1514")
        scale = (tile - 50) * S / max(sticker.size)
        sticker = sticker.resize(
            (round(sticker.width * scale), round(sticker.height * scale)), Image.Resampling.LANCZOS
        )
        canvas.paste(
            sticker,
            (round((x + tile / 2) * S - sticker.width / 2), round(middle * S - sticker.height / 2)), sticker,
        )

    canvas.putalpha(rounded_mask(canvas.size, 40 * S))
    canvas.resize((width, height), Image.Resampling.LANCZOS).save(DESIGN / "photo.png", optimize=True)


if __name__ == "__main__":
    if len(sys.argv) > 1:
        picture().save(sys.argv[1])
    else:
        main()
