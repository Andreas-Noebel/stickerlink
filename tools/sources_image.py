#!/usr/bin/env python3
"""Builds design/sources.png, an overview of where stickers can come from and where they go.

It reuses the screenshots in design/ and parts of flow_image.py, so run it again after updating them:

    python3 tools/sources_image.py

Needs Pillow, fontconfig and the font Noto Color Emoji.
"""
from PIL import Image, ImageDraw

from flow_image import (
    BACKGROUND, DESIGN, HIGHLIGHT, LINE, PHONE_H, PHONE_W, PRIMARY, S, TEXT, TEXT_SOFT,
    WHATSAPP_BUTTON, font, rounded_mask, screenshot,
)

MARGIN, GAP, BEZEL = 70, 140, 14
CARD_W, CARD_H = 620, 160
PHONE_Y = 224
WIDTH = 2 * MARGIN + CARD_W + 2 * (PHONE_W + 2 * BEZEL) + 2 * GAP
HEIGHT = 1206

# Colours of the light theme, see ui/theme/Color.kt
ICON_BACKGROUND, ICON = "#9CF1F0", "#004F4F"

SOURCES = [
    ("photo", "Photos and GIFs", "From the device"),
    ("emote", "7TV", "Search for public emotes"),
    ("link", "Links", "To an image or a 7TV emote"),
    ("share", "Other apps", "Share images and links"),
    ("file", "Pack files", "Backups and shared packs"),
]


def icon(name):
    """A simple icon, drawn in a square of 96 units."""
    unit = S * 4
    image = Image.new("L", (96 * unit, 96 * unit), 0)
    draw = ImageDraw.Draw(image)

    def scaled(*values):
        return [value * unit for value in values]

    def dot(x, y, r, fill=255):
        draw.ellipse(scaled(x - r, y - r, x + r, y + r), fill=fill)

    if name == "photo":
        draw.rounded_rectangle(scaled(24, 27, 72, 69), 6 * unit, outline=255, width=5 * unit)
        dot(37, 40, 4)
        draw.polygon(scaled(30, 63, 42, 50, 48, 56, 57, 44, 67, 63), fill=255)
    elif name == "emote":
        draw.ellipse(scaled(23, 23, 73, 73), outline=255, width=5 * unit)
        dot(39, 42, 4)
        dot(57, 42, 4)
        draw.chord(scaled(35, 38, 61, 64), 10, 170, fill=255)
    elif name == "link":
        draw.rounded_rectangle(scaled(19, 37, 46, 59), 11 * unit, outline=255, width=5 * unit)
        draw.rounded_rectangle(scaled(50, 37, 77, 59), 11 * unit, outline=255, width=5 * unit)
        draw.rectangle(scaled(41, 32, 55, 64), fill=0)
        draw.line(scaled(35, 48, 61, 48), fill=255, width=5 * unit)
    elif name == "share":
        draw.line(scaled(63, 31, 33, 48, 63, 65), fill=255, width=5 * unit)
        for x, y in ((63, 31), (33, 48), (63, 65)):
            dot(x, y, 8)
    elif name == "file":
        draw.polygon(scaled(31, 23, 53, 23, 67, 37, 67, 73, 31, 73), fill=255)
        draw.polygon(scaled(53, 23, 53, 37, 67, 37), fill=0)
        draw.polygon(scaled(56, 26, 56, 34, 64, 34), fill=255)
        for y in (48, 60):
            draw.rounded_rectangle(scaled(38, y - 2, 60, y + 2), 2 * unit, fill=0)
    return image.resize((96 * S, 96 * S), Image.Resampling.LANCZOS)


def curve(start, end):
    """Points of a smooth line that leaves and arrives horizontally."""
    (x0, y0), (x1, y1) = start, end
    middle = (x0 + x1) / 2
    points = []
    for step in range(101):
        t = step / 100
        a, b, c, d = (1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t ** 3
        points.append((a * x0 + (b + c) * middle + d * x1, (a + b) * y0 + (c + d) * y1))
    return points


def main():
    canvas = Image.new("RGB", (WIDTH * S, HEIGHT * S), BACKGROUND)
    draw = ImageDraw.Draw(canvas)
    title_font, text_font = font("Bold", 48), font("Regular", 36)
    card_font, card_text_font = font("Bold", 42), font("Regular", 34)

    def heading(center, title, text):
        draw.text((center * S, 64 * S), title, font=title_font, fill=TEXT, anchor="ma")
        draw.text((center * S, 126 * S), text, font=text_font, fill=TEXT_SOFT, anchor="ma")

    def arrow_head(x, y):
        draw.polygon([(x * S, y * S), ((x - 24) * S, (y - 16) * S), ((x - 24) * S, (y + 16) * S)], fill=PRIMARY)

    top, height = PHONE_Y - BEZEL, PHONE_H + 2 * BEZEL
    middle = top + height // 2
    app_x = MARGIN + CARD_W + GAP
    chat_x = app_x + PHONE_W + 2 * BEZEL + GAP

    # Sources, all joined into one arrow
    heading(MARGIN + CARD_W // 2, "Sources", "Static or animated")
    space = (height - len(SOURCES) * CARD_H) / (len(SOURCES) - 1)
    join = app_x - 62
    for index, (name, title, text) in enumerate(SOURCES):
        y = round(top + index * (CARD_H + space))
        center = y + CARD_H // 2
        draw.line(
            [(px * S, py * S) for px, py in curve((MARGIN + CARD_W, center), (join, middle))],
            fill=LINE, width=5 * S, joint="curve",
        )
        draw.rounded_rectangle(
            (MARGIN * S, y * S, (MARGIN + CARD_W) * S, (y + CARD_H) * S),
            32 * S, fill="white", outline=LINE, width=2 * S,
        )
        icon_x = MARGIN + 32
        draw.ellipse((icon_x * S, (center - 48) * S, (icon_x + 96) * S, (center + 48) * S), fill=ICON_BACKGROUND)
        canvas.paste(ICON, (icon_x * S, (center - 48) * S), icon(name))
        draw.text(((icon_x + 124) * S, (center - 26) * S), title, font=card_font, fill=TEXT, anchor="lm")
        draw.text(((icon_x + 124) * S, (center + 28) * S), text, font=card_text_font, fill=TEXT_SOFT, anchor="lm")
    draw.line((join * S, middle * S, (app_x - 30) * S, middle * S), fill=PRIMARY, width=6 * S)
    draw.ellipse(((join - 8) * S, (middle - 8) * S, (join + 8) * S, (middle + 8) * S), fill=PRIMARY)
    arrow_head(app_x - 12, middle)

    # The app and the chat
    for x, title, text, name in (
        (app_x, "StickerLink", "Edit and collect in packs", "demo.gif"),
        (chat_x, "WhatsApp", "Send in any chat", "chat"),
    ):
        heading(x + BEZEL + PHONE_W // 2, title, text)
        image = screenshot(name)
        draw.rounded_rectangle(
            (x * S, top * S, (x + PHONE_W + 2 * BEZEL) * S, (top + height) * S), 38 * S, fill="#2B3232"
        )
        canvas.paste(image, ((x + BEZEL) * S, PHONE_Y * S), rounded_mask(image.size, 10 * S))
    scale, left = PHONE_W / 720, app_x + BEZEL
    x0, y0, x1, y1 = (value * scale for value in WHATSAPP_BUTTON)
    draw.rounded_rectangle(
        [round(value * S) for value in (left + x0 - 6, PHONE_Y + y0 - 6, left + x1 + 6, PHONE_Y + y1 + 6)],
        30 * S, outline=HIGHLIGHT, width=5 * S,
    )
    draw.line(((chat_x - GAP + 14) * S, middle * S, (chat_x - 30) * S, middle * S), fill=PRIMARY, width=6 * S)
    arrow_head(chat_x - 12, middle)

    draw.text(
        ((WIDTH - MARGIN) * S, (HEIGHT - 24) * S), "The chat is an illustration.",
        font=font("Regular", 28), fill=TEXT_SOFT, anchor="rs",
    )

    # Transparent corners, so that it fits on light and dark pages
    canvas.putalpha(rounded_mask(canvas.size, 40 * S))
    canvas.resize((WIDTH, HEIGHT), Image.Resampling.LANCZOS).save(DESIGN / "sources.png", optimize=True)


if __name__ == "__main__":
    main()
