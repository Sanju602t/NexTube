#!/usr/bin/env python3
"""Renders a preview of the NexTube header lockup (mark + wordmark) for review."""
import glob
import os

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RED_TOP = (255, 62, 90)
RED_BOT = (196, 0, 34)


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def draw_mark(size, ss=4):
    s = size * ss
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    grad = Image.new("RGB", (s, s))
    gd = ImageDraw.Draw(grad)
    for y in range(s):
        gd.line([(0, y), (s, y)], fill=lerp(RED_TOP, RED_BOT, y / max(1, s - 1)))

    mw, mh = s * 0.62, s * 0.86
    cx, cy = s * 0.53, s * 0.5
    tri = [(cx - mw / 2, cy - mh / 2), (cx + mw / 2, cy), (cx - mw / 2, cy + mh / 2)]
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).polygon(tri, fill=255)
    mask = mask.filter(ImageFilter.GaussianBlur(radius=s * 0.055))
    mask = mask.point(lambda v: 255 if v > 128 else 0)
    img.paste(grad, (0, 0), mask)
    return img.resize((size, size), Image.LANCZOS)


def load_font(px):
    for pattern in ("/usr/share/fonts/**/DejaVuSans-Bold.ttf", "/usr/share/fonts/**/*Bold*.ttf"):
        hits = glob.glob(pattern, recursive=True)
        if hits:
            return ImageFont.truetype(hits[0], px)
    return ImageFont.load_default(px)


canvas = Image.new("RGB", (960, 320), (15, 15, 15))
mark = draw_mark(96)
canvas.paste(mark, (48, (320 - 96) // 2), mark)

d = ImageDraw.Draw(canvas)
font = load_font(86)
d.text((168, 320 / 2), "NexTube", font=font, fill=(255, 255, 255), anchor="lm")

d.text((48, 300), "header lockup preview", font=load_font(20), fill=(120, 120, 120))
canvas.save(os.path.join(ROOT, "tools", "brand", "preview.png"))
print("preview written")
