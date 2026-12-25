#!/usr/bin/env python3
"""Builds the graphics design/flow*.png, which show typical ways through the app step by step.

It reuses the screenshots in design/, so run it again after updating them. Only the chat in
the last step is drawn here, because it is not part of the app:

    python3 tools/flow_image.py

Needs Pillow, fontconfig and the font Noto Color Emoji.
"""
import subprocess
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

from sample_packs import PACKS, draw_emoji

DESIGN = Path(__file__).resolve().parent.parent / "design"

# Drawn at twice the size and scaled down at the end, for smooth edges.
S = 2
MARGIN, GAP, PHONE_W = 70, 65, 400
PHONE_H = PHONE_W * 1600 // 720
BADGE_Y, TITLE_Y, TEXT_Y, PHONE_Y = 80, 132, 192, 268

# Colours of the light theme, see ui/theme/Color.kt
BACKGROUND, PRIMARY, TEXT, TEXT_SOFT, LINE = "#F4FBFA", "#006A6A", "#161D1D", "#3F4948", "#BEC9C8"
HIGHLIGHT = "#FDD835"

# The pack page with "Add to WhatsApp" is only shown in the demo, at this time.
DEMO_MS = 3000

WHATSAPP_BUTTON = (227, 1432, 692, 1529)

# Title, description, screenshot, area to highlight in its 720 x 1600 pixels
FLOWS = {
    "flow.png": [
        ("Add images", "Photos, GIFs or 7TV", "screenshot_create.png", (28, 1403, 692, 1530)),
        ("Cut out", "Keep only the subject", "screenshot_cut_out.png", None),
        ("Decorate", "Text, border, drawing", "screenshot_draw.png", None),
        ("Assign emojis", "To find it in WhatsApp", "screenshot_emojis.png", None),
        ("Add to WhatsApp", "The whole pack at once", "demo.gif", WHATSAPP_BUTTON),
        ("Use in chats", "Ready to send", "chat", None),
    ],
    "flow_7tv.png": [
        ("Create a pack", "Import from 7TV", "screenshot_7tv_new_pack.png", (256, 1403, 463, 1530)),
        ("Pick emotes", "Several at once", "screenshot_7tv_search.png", (590, 1457, 692, 1528)),
        ("Trim", "Keep the best part", "screenshot_7tv_trim.png", None),
        ("Add to WhatsApp", "The whole pack at once", "screenshot_7tv_pack.png", WHATSAPP_BUTTON),
        ("Use in chats", "Ready to send", "chat_7tv", None),
    ],
    "flow_share.png": [
        ("Share an image", "From any app", "screenshot_share_gallery.png", (544, 56, 600, 112)),
        ("Choose StickerLink", "In the share menu", "screenshot_share_sheet.png", (10, 1388, 150, 1534)),
        ("Pick a pack", "Or create a new one", "screenshot_share_pick.png", (28, 962, 692, 1086)),
        ("Done", "Ready to edit or save", "screenshot_share_added.png", (28, 752, 240, 964)),
    ],
}
HEIGHT = 1250


def font(style, size):
    path = subprocess.run(
        ["fc-match", "-f", "%{file}", f"Roboto,Noto Sans,sans-serif:style={style}"],
        check=True, capture_output=True, text=True,
    ).stdout
    return ImageFont.truetype(path, size * S)


def edited_sticker():
    """The cat from the step "Decorate", without the background of the editor."""
    image = Image.open(DESIGN / "screenshot_draw.png").convert("RGB").crop((36, 177, 684, 824))
    marker = (255, 0, 255)
    right, bottom = image.width - 1, image.height - 1
    edge = [(x, y) for x in range(image.width) for y in (0, bottom)]
    edge += [(x, y) for y in range(image.height) for x in (0, right)]
    for point in edge:
        # The background and its dashed frame are dark green, the border of the sticker is white
        red, green, blue = image.getpixel(point)
        if (red, green, blue) != marker and red < 110 and max(green, blue) < 170:
            ImageDraw.floodfill(image, point, marker, thresh=70)
    mask = Image.new("L", image.size)
    # The green itself also shows inside the heart, which the filling does not reach
    mask.putdata([
        0 if pixel == marker or sum(abs(a - b) for a, b in zip(pixel, (0, 79, 79))) < 60 else 255
        for pixel in image.getdata()
    ])
    # Also removes the green tint along the outline
    mask = mask.filter(ImageFilter.MinFilter(5)).filter(ImageFilter.GaussianBlur(1))
    image.putalpha(mask)
    return image.crop(mask.getbbox())


def pack_stickers():
    """The six stickers on the page of the 7TV pack, without the background of the page."""
    page = Image.open(DESIGN / "screenshot_7tv_pack.png").convert("RGB")
    stickers = []
    for index in range(6):
        x, y = 40 + index % 3 * 226, 362 + index // 3 * 226
        image = page.crop((x, y, x + 188, y + 188))
        marker = (255, 0, 255)
        cell = page.getpixel((x + 94, y - 8))
        for point in [(i, j) for i in range(188) for j in (0, 187)] + [(i, j) for i in (0, 187) for j in range(188)]:
            pixel = image.getpixel(point)
            if pixel != marker and sum(abs(a - b) for a, b in zip(pixel, cell)) < 24:
                ImageDraw.floodfill(image, point, marker, thresh=24)
        mask = Image.new("L", image.size)
        mask.putdata([0 if pixel == marker else 255 for pixel in image.getdata()])
        image.putalpha(mask)
        stickers.append(image.crop(mask.getbbox()))
    return stickers


def chat(pack, stickers, messages, sent, shown=4, pressed=None):
    """A neutral chat that shows the stickers in use, in the pixels of the screenshots.

    Only the first messages are shown if a number is given, and one sticker can look pressed.
    """
    # Colours of the dark theme
    background, surface, text, soft, accent = "#0E1514", "#232B2B", "#DDE4E3", "#BEC9C8", "#80D5D4"
    image = Image.new("RGB", (720, 1600), background)
    draw = ImageDraw.Draw(image)
    # font() returns twice the given size
    name_font, message_font, small_font = font("Medium", 17), font("Regular", 15), font("Regular", 11)

    def sticker(picture, x, y, size):
        scale = size / max(picture.size)
        picture = picture.resize(
            (round(picture.width * scale), round(picture.height * scale)), Image.Resampling.LANCZOS
        )
        image.paste(picture, (x + (size - picture.width) // 2, y + (size - picture.height) // 2), picture)

    def bubble(y, message, time):
        right = 28 + 48 + draw.textlength(message, font=message_font) + 80
        draw.rounded_rectangle((28, y, right, y + 72), 28, fill=surface)
        draw.text((52, y + 36), message, font=message_font, fill=text, anchor="lm")
        draw.text((right - 20, y + 60), time, font=small_font, fill=soft, anchor="rs")

    # Status bar and title
    with Image.open(DESIGN / "screenshot_draw.png") as other:
        image.paste(other.convert("RGB").crop((0, 0, 720, 44)), (0, 0))
    draw.line([(62, 84), (46, 100), (62, 116)], fill=text, width=4, joint="curve")
    draw.line((46, 100, 76, 100), fill=text, width=4)
    draw.ellipse((100, 68, 164, 132), fill="#004F4F")
    draw.text((132, 100), "A", font=name_font, fill=accent, anchor="mm")
    draw.text((184, 100), "Alex", font=name_font, fill=text, anchor="lm")

    # Messages
    if shown > 0:
        bubble(172, messages[0], "11:58")
    if shown > 1:
        sticker(stickers[sent[0]], 352, 262, 340)
        draw.text((688, 632), "11:59", font=small_font, fill=soft, anchor="rs")
    if shown > 2:
        bubble(660, messages[1], "11:59")
    if shown > 3:
        sticker(stickers[sent[1]], 452, 742, 240)
        draw.text((688, 1010), "12:00", font=small_font, fill=soft, anchor="rs")

    # Text field and the stickers of the pack
    draw.rounded_rectangle((28, 1034, 692, 1114), 40, fill=surface)
    draw.text((60, 1074), "Message", font=message_font, fill=soft, anchor="lm")
    draw.rectangle((0, 1138, 720, 1600), fill="#161D1D")
    draw.text((28, 1178), pack, font=message_font, fill=text, anchor="lm")
    for index, picture in enumerate(stickers[:8]):
        x, y = 28 + index % 4 * 169, 1210 + index // 4 * 169
        draw.rounded_rectangle((x, y, x + 157, y + 157), 28, fill="#006A6A" if index == pressed else surface)
        sticker(picture, x + 18, y + 18, 121)
    draw.rounded_rectangle((266, 1577, 454, 1583), 3, fill="white")
    return image


def screenshot(name):
    if name == "chat":
        stickers = [draw_emoji(emoji) for emoji in PACKS[0][2]]
        stickers[1] = edited_sticker()
        image = chat(PACKS[0][0], stickers, ("Are you awake?", "Nice sticker!"), (1, 0))
        return image.resize((PHONE_W * S, PHONE_H * S), Image.Resampling.LANCZOS)
    if name == "chat_7tv":
        image = chat("Peepo", pack_stickers(), ("Time for a coffee?", "Nice sticker!"), (2, 1))
        return image.resize((PHONE_W * S, PHONE_H * S), Image.Resampling.LANCZOS)
    image = Image.open(DESIGN / name)
    if getattr(image, "is_animated", False):
        elapsed = 0
        for index in range(image.n_frames):
            image.seek(index)
            elapsed += image.info["duration"]
            if elapsed > DEMO_MS:
                break
    return image.convert("RGB").resize((PHONE_W * S, PHONE_H * S), Image.Resampling.LANCZOS)


def rounded_mask(size, radius):
    mask = Image.new("L", size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] - 1, size[1] - 1), radius, fill=255)
    return mask


def build(file, steps):
    width = 2 * MARGIN + len(steps) * PHONE_W + (len(steps) - 1) * GAP
    canvas = Image.new("RGB", (width * S, HEIGHT * S), BACKGROUND)
    draw = ImageDraw.Draw(canvas)
    number_font, title_font, text_font = font("Bold", 40), font("Bold", 48), font("Regular", 38)
    radius, bezel = 10 * S, 14 * S

    centers = [(MARGIN + PHONE_W // 2 + i * (PHONE_W + GAP)) * S for i in range(len(steps))]

    # Arrows between the numbers
    y = BADGE_Y * S
    for start, end in zip(centers, centers[1:]):
        left, right = start + 58 * S, end - 58 * S
        draw.line((left, y, right - 6 * S, y), fill=LINE, width=5 * S)
        draw.polygon([(right, y), (right - 20 * S, y - 13 * S), (right - 20 * S, y + 13 * S)], fill=LINE)

    for number, (center, (title, text, name, area)) in enumerate(zip(centers, steps), 1):
        r = 34 * S
        draw.ellipse((center - r, y - r, center + r, y + r), fill=PRIMARY)
        draw.text((center, y), str(number), font=number_font, fill="white", anchor="mm")
        draw.text((center, TITLE_Y * S), title, font=title_font, fill=TEXT, anchor="ma")
        draw.text((center, TEXT_Y * S), text, font=text_font, fill=TEXT_SOFT, anchor="ma")

        image = screenshot(name)
        x, top = center - image.width // 2, PHONE_Y * S
        draw.rounded_rectangle(
            (x - bezel, top - bezel, x + image.width + bezel, top + image.height + bezel),
            radius + 2 * bezel, fill="#2B3232",
        )
        canvas.paste(image, (x, top), rounded_mask(image.size, radius))
        if area:
            scale, pad = image.width / 720, 6 * S
            box = [round(v * scale) for v in area]
            draw.rounded_rectangle(
                (x + box[0] - pad, top + box[1] - pad, x + box[2] + pad, top + box[3] + pad),
                30 * S, outline=HIGHLIGHT, width=5 * S,
            )

    if steps[-1][2].startswith("chat"):
        draw.text(((width - MARGIN) * S, (HEIGHT - 26) * S), f"Step {len(steps)} is an illustration.", font=font("Regular", 28), fill=TEXT_SOFT, anchor="rs")

    # Transparent corners, so that it fits on light and dark pages
    canvas.putalpha(rounded_mask(canvas.size, 40 * S))
    canvas = canvas.resize((width, HEIGHT), Image.Resampling.LANCZOS)
    canvas.save(DESIGN / file, optimize=True)


def main():
    for file, steps in FLOWS.items():
        build(file, steps)


if __name__ == "__main__":
    main()
