#!/usr/bin/env python3
"""Generates NexTube brand assets: crisp vector mark + launcher PNGs."""
import math
import os

from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "app", "src", "main", "res")

RED_TOP = (255, 62, 90)
RED_BOT = (191, 0, 32)


def lerp(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def rounded_triangle_path(a, b, c, r):
    pts = [a, b, c]
    out = []
    for i, v in enumerate(pts):
        prev = pts[i - 1]
        nxt = pts[(i + 1) % 3]
        def step(p, q):
            dx, dy = q[0] - p[0], q[1] - p[1]
            d = math.hypot(dx, dy)
            return (p[0] + dx / d * r, p[1] + dy / d * r)
        p_in = step(v, prev)
        p_out = step(v, nxt)
        out.append((v, p_in, p_out))
    # start at the outgoing point of the first vertex
    v0, _, o0 = out[0]
    d = "M%.2f,%.2f" % o0
    for i in range(1, 4):
        v, p_in, p_out = out[i % 3]
        d += " L%.2f,%.2f Q%.2f,%.2f %.2f,%.2f" % (
            p_in[0], p_in[1], v[0], v[1], p_out[0], p_out[1])
    return d + " Z"


def vector(mark_path, size):
    return """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="{s}dp"
    android:height="{s}dp"
    android:viewportWidth="{s}"
    android:viewportHeight="{s}">
    <path android:pathData="{d}">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="0"
                android:startY="0"
                android:endX="{s}"
                android:endY="{s}"
                android:startColor="#FF3E5A"
                android:endColor="#C40022" />
        </aapt:attr>
    </path>
</vector>
""".format(s=size, d=mark_path)


def white_vector(mark_path, size):
    return """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="{s}dp"
    android:height="{s}dp"
    android:viewportWidth="{s}"
    android:viewportHeight="{s}">
    <path
        android:pathData="{d}"
        android:fillColor="#FFFFFFFF" />
</vector>
""".format(s=size, d=mark_path)


def bg_vector(size):
    return """<?xml version="1.0" encoding="utf-8"?>
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="{s}dp"
    android:height="{s}dp"
    android:viewportWidth="{s}"
    android:viewportHeight="{s}">
    <path android:pathData="M0,0h{s}v{s}h-{s}z">
        <aapt:attr name="android:fillColor">
            <gradient
                android:type="linear"
                android:startX="0"
                android:startY="0"
                android:endX="0"
                android:endY="{s}"
                android:startColor="#FF3E5A"
                android:endColor="#B8001F" />
        </aapt:attr>
    </path>
</vector>
""".format(s=size)


def write(path, text):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(text)


# --- vector drawables -------------------------------------------------------
mark48 = rounded_triangle_path((13.0, 9.0), (38.5, 24.0), (13.0, 39.0), 4.2)
header_mark = rounded_triangle_path((24.0, 6.0), (70.0, 36.0), (24.0, 66.0), 7.0)
fg_mark = rounded_triangle_path((40.0, 33.0), (73.0, 54.0), (40.0, 75.0), 5.0)

write(os.path.join(RES, "drawable", "ic_app_logo.xml"), vector(header_mark, 72))
write(os.path.join(RES, "drawable", "ic_launcher_background.xml"), bg_vector(108))
write(os.path.join(RES, "drawable", "ic_launcher_foreground.xml"), white_vector(fg_mark, 108))


# --- legacy launcher PNGs --------------------------------------------------
def make_icon(size, round_icon):
    ss = 8
    s = size * ss
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))

    grad = Image.new("RGB", (s, s))
    gd = ImageDraw.Draw(grad)
    for y in range(s):
        gd.line([(0, y), (s, y)], fill=lerp(RED_TOP, RED_BOT, y / max(1, s - 1)))

    mask = Image.new("L", (s, s), 0)
    md = ImageDraw.Draw(mask)
    inset = round(s * 0.04)
    if round_icon:
        md.ellipse([inset, inset, s - inset, s - inset], fill=255)
    else:
        md.rounded_rectangle([inset, inset, s - inset, s - inset],
                             radius=round(s * 0.235), fill=255)
    img.paste(grad, (0, 0), mask)

    # white play mark, optically centred
    mw = s * 0.40
    mh = s * 0.46
    cx = s * 0.525
    cy = s * 0.5
    tri = [(cx - mw / 2, cy - mh / 2), (cx + mw / 2, cy), (cx - mw / 2, cy + mh / 2)]
    tri_mask = Image.new("L", (s, s), 0)
    td = ImageDraw.Draw(tri_mask)
    td.polygon(tri, fill=255)
    tri_mask = tri_mask.filter(ImageFilter.GaussianBlur(radius=s * 0.035))
    tri_mask = tri_mask.point(lambda v: 255 if v > 128 else 0)
    white = Image.new("RGBA", (s, s), (255, 255, 255, 255))
    img.paste(white, (0, 0), tri_mask)

    return img.resize((size, size), Image.LANCZOS)


DENSITIES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

for dpi, px in DENSITIES.items():
    folder = os.path.join(RES, "mipmap-" + dpi)
    make_icon(px, False).save(os.path.join(folder, "ic_launcher.png"))
    make_icon(px, True).save(os.path.join(folder, "ic_launcher_round.png"))

print("assets written")
