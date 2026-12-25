#!/usr/bin/env python3
"""Builds design/demo_chat.gif, a drawn chat in which animated stickers are sent.

It has the size of the recordings design/demo.gif and design/demo_trim.gif:

    python3 tools/chat_animation.py

Needs Pillow, fontconfig and the font Noto Color Emoji.
"""
from PIL import Image

from flow_image import DESIGN, chat, edited_sticker
from sample_packs import PACKS, draw_emoji

SIZE = (360, 800)
# The stickers move like the ones in the sample packs
ANGLES, FRAME_MS = (-6, 0, 6, 0), 140
CAT, DOG = 1, 0

# Number of frames, visible messages, pressed sticker
SCENES = [(8, 1, None), (2, 1, CAT), (14, 2, None), (8, 3, None), (2, 3, DOG), (18, 4, None)]


def moving(sticker):
    """The sticker at every angle, always in the middle of a square of the same size."""
    size = round(max(sticker.size) * 1.12)
    frames = {}
    for angle in set(ANGLES):
        rotated = sticker.rotate(angle, expand=True, resample=Image.Resampling.BICUBIC)
        frame = Image.new("RGBA", (size, size))
        frame.paste(rotated, ((size - rotated.width) // 2, (size - rotated.height) // 2))
        frames[angle] = frame
    return frames


def main():
    stickers = [draw_emoji(emoji) for emoji in PACKS[0][2][:8]]
    stickers[CAT] = edited_sticker()
    stickers = [moving(sticker) for sticker in stickers]

    drawn, frames = {}, []
    for count, shown, pressed in SCENES:
        for _ in range(count):
            angle = ANGLES[len(frames) % len(ANGLES)]
            key = (angle, shown, pressed)
            if key not in drawn:
                drawn[key] = chat(
                    PACKS[0][0], [sticker[angle] for sticker in stickers],
                    ("Are you awake?", "Nice sticker!"), (CAT, DOG), shown, pressed,
                ).resize(SIZE, Image.Resampling.LANCZOS)
            frames.append(drawn[key])

    # The last picture contains every colour
    palette = frames[-1].quantize(255, dither=Image.Dither.NONE)
    frames = [frame.quantize(palette=palette, dither=Image.Dither.NONE) for frame in frames]
    frames[0].save(
        DESIGN / "demo_chat.gif", save_all=True, append_images=frames[1:], duration=FRAME_MS, loop=0,
    )


if __name__ == "__main__":
    main()
