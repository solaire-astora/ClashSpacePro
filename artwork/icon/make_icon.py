#!/usr/bin/env python3
"""Draws the Junction XR app icon and writes every file made from it.

The picture is a rail junction: a track running straight up (traffic going direct) and a
branch leaving it (traffic going through a proxy), with the switch point as a node. It follows
PICO's app icon rules ("应用图标与分层设计"): a round 1024 px icon split into a background
layer and a foreground layer, each with a distance-field (SDF) image the launcher uses for its
highlight and edge effects. The layer and SDF files, and the manifest entries that list them
(icon.3d.list / icon.sdf.list), have the same layout as in PICO's PICO-Spatial-SDK-Sample-SpatialUI.

Writes:
  spatial/src/main/res/drawable/icon_3d_layer_{0,1}.png   background, foreground
  spatial/src/main/res/drawable/icon_3d_sdf_{0,1}.png     their SDFs
  spatial/src/main/res/mipmap-xxxhdpi/ic_spatial_launcher.png   the flat icon (android:icon)
  spatial/src/main/res/drawable/ic_logo_service.xml        monochrome notification icon
  artwork/icon/store/                                      store upload files

Needs Pillow, numpy and scipy. Run from anywhere: python3 artwork/icon/make_icon.py
"""
import os

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage

SIZE = 1024
SS = 4  # supersampling factor for anti-aliased edges

# Geometry, in 1024 px icon coordinates.
TRACK_X = 392
TRACK_TOP = 236
TRACK_BOTTOM = 800
BRANCH_X = 636
# The branch leaves the straight track at SPLIT_Y and curves right (cubic Bezier), then runs
# straight up to TRACK_TOP.
SPLIT_Y = 640
BRANCH = [(TRACK_X, SPLIT_Y), (TRACK_X, 500), (BRANCH_X, 540), (BRANCH_X, 380)]
TRACK_WIDTH = 88
NODE_CENTER = (TRACK_X, SPLIT_Y)
NODE_RADIUS = 76
NODE_HOLE = 28

# Colors. No black: the launcher adds shadows (see PICO's layer rules).
BG_TOP = (79, 70, 229)       # indigo
BG_BOTTOM = (6, 182, 212)    # cyan
TRACK_COLOR = (255, 255, 255)
NODE_COLOR = (255, 181, 71)  # amber

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
RES = os.path.join(ROOT, "spatial", "src", "main", "res")
STORE = os.path.join(ROOT, "artwork", "icon", "store")


def bezier(points, steps=256):
    (x0, y0), (x1, y1), (x2, y2), (x3, y3) = points
    t = np.linspace(0.0, 1.0, steps)
    x = (1 - t) ** 3 * x0 + 3 * (1 - t) ** 2 * t * x1 + 3 * (1 - t) * t ** 2 * x2 + t ** 3 * x3
    y = (1 - t) ** 3 * y0 + 3 * (1 - t) ** 2 * t * y1 + 3 * (1 - t) * t ** 2 * y2 + t ** 3 * y3
    return list(zip(x, y))


def downsample(img):
    # Premultiplied alpha, so transparent pixels do not bleed their color into the edges.
    return img.convert("RGBa").resize((SIZE, SIZE), Image.LANCZOS).convert("RGBA")


def circle_mask(scale):
    s = SIZE * scale
    mask = Image.new("L", (s, s), 0)
    ImageDraw.Draw(mask).ellipse((0, 0, s - 1, s - 1), fill=255)
    return mask


def background(round_shape):
    s = SIZE * SS
    t = np.linspace(0.0, 1.0, s)[:, None, None]
    top = np.array(BG_TOP, dtype=float)[None, None, :]
    bottom = np.array(BG_BOTTOM, dtype=float)[None, None, :]
    rgb = np.broadcast_to(top * (1 - t) + bottom * t, (s, s, 3)).round().astype(np.uint8)
    img = Image.fromarray(np.ascontiguousarray(rgb), "RGB").convert("RGBA")
    if round_shape:
        img.putalpha(circle_mask(SS))
    return downsample(img)


def foreground():
    s = SIZE * SS
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    w = TRACK_WIDTH * SS

    def stroke(points):
        # A round-capped stroke: discs stamped along the path, well under a pixel apart.
        r = w / 2
        for (xa, ya), (xb, yb) in zip(points, points[1:]):
            n = max(1, int(np.hypot(xb - xa, yb - ya) * SS / 2))
            for t in np.linspace(0.0, 1.0, n + 1):
                x, y = (xa + (xb - xa) * t) * SS, (ya + (yb - ya) * t) * SS
                draw.ellipse((x - r, y - r, x + r, y + r), fill=TRACK_COLOR)

    stroke([(TRACK_X, TRACK_BOTTOM), (TRACK_X, TRACK_TOP)])
    stroke(bezier(BRANCH, steps=512) + [(BRANCH_X, TRACK_TOP)])

    cx, cy = NODE_CENTER
    r, h = NODE_RADIUS * SS, NODE_HOLE * SS
    draw.ellipse((cx * SS - r, cy * SS - r, cx * SS + r, cy * SS + r), fill=NODE_COLOR)
    draw.ellipse((cx * SS - h, cy * SS - h, cx * SS + h, cy * SS + h), fill=TRACK_COLOR)
    return downsample(img)


def sdf(layer):
    """Distance from each opaque pixel to the nearest transparent one, 8 levels per pixel."""
    alpha = np.array(layer)[..., 3]
    distance = ndimage.distance_transform_edt(alpha >= 128)
    v = np.clip(np.round(distance * 8), 0, 255).astype(np.uint8)
    return Image.fromarray(np.dstack([v, v, v, v]), "RGBA")


def service_icon_xml():
    """The foreground as a 24 dp monochrome vector, for notifications."""
    scale = 20.0 / (TRACK_BOTTOM - TRACK_TOP + TRACK_WIDTH)
    cx = (TRACK_X - TRACK_WIDTH / 2 + BRANCH_X + TRACK_WIDTH / 2) / 2
    cy = (TRACK_TOP + TRACK_BOTTOM) / 2
    tx, ty = 12 - cx * scale, 12 - cy * scale
    (x0, y0), (x1, y1), (x2, y2), (x3, y3) = BRANCH
    nx, ny = NODE_CENTER
    r = NODE_RADIUS
    return f"""<?xml version="1.0" encoding="utf-8"?>
<!-- Generated by artwork/icon/make_icon.py. Replaces the service module's icon of the same name. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <group
        android:scaleX="{scale:.5f}"
        android:scaleY="{scale:.5f}"
        android:translateX="{tx:.4f}"
        android:translateY="{ty:.4f}">
        <path
            android:pathData="M {TRACK_X},{TRACK_BOTTOM} L {TRACK_X},{TRACK_TOP} M {x0},{y0} C {x1},{y1} {x2},{y2} {x3},{y3} L {BRANCH_X},{TRACK_TOP}"
            android:strokeWidth="{TRACK_WIDTH}"
            android:strokeColor="#FFFFFFFF"
            android:strokeLineCap="round"
            android:strokeLineJoin="round" />
        <path
            android:pathData="M {nx - r},{ny} a {r},{r} 0 1,0 {2 * r},0 a {r},{r} 0 1,0 {-2 * r},0 Z"
            android:fillColor="#FFFFFFFF" />
    </group>
</vector>
"""


def save(img, path):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)
    print(os.path.relpath(path, ROOT))


def main():
    bg = background(round_shape=True)
    fg = foreground()

    drawable = os.path.join(RES, "drawable")
    save(bg, os.path.join(drawable, "icon_3d_layer_0.png"))
    save(fg, os.path.join(drawable, "icon_3d_layer_1.png"))
    save(sdf(bg), os.path.join(drawable, "icon_3d_sdf_0.png"))
    save(sdf(fg), os.path.join(drawable, "icon_3d_sdf_1.png"))
    save(Image.alpha_composite(bg, fg), os.path.join(RES, "mipmap-xxxhdpi", "ic_spatial_launcher.png"))

    with open(os.path.join(drawable, "ic_logo_service.xml"), "w") as f:
        f.write(service_icon_xml())
    print(os.path.relpath(os.path.join(drawable, "ic_logo_service.xml"), ROOT))

    # Store uploads: the full-bleed square icon, and the layers named as PICO's layer rules ask.
    square = Image.alpha_composite(background(round_shape=False), fg)
    save(square, os.path.join(STORE, "icon_1024.png"))
    save(bg, os.path.join(STORE, "icon_bg.png"))
    save(fg, os.path.join(STORE, "icon_fg2.png"))


if __name__ == "__main__":
    main()
