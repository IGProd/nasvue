#!/usr/bin/env python3
"""Drawing helpers for the website's pictures (build.py): the phone frame around a picture of the app, the
backgrounds and the wide picture with the app's icon and name. Fonts: Inter, as in the app.

The pictures of the app are drawn with sample data by Roborazzi (no NAS needed) and land in the modules'
build/outputs/roborazzi/:
    ./gradlew :feature:home:testDebugUnitTest --tests '*StorePictures*' -Pscreenshots     store-home, store-home-dark
    ./gradlew :feature:storage:testDebugUnitTest -Pscreenshots                            page-storage
    ./gradlew :feature:services:testDebugUnitTest -Pscreenshots                           page-antivirus
    ./gradlew :feature:photos:testDebugUnitTest --tests '*PhotosPictures*' -Pscreenshots  photos-timeline-dark
    ./gradlew :feature:protection:testDebugUnitTest -Pscreenshots                         page-pro-trial
    ./gradlew :app:testDebugUnitTest --tests '*LayoutScreenshots*' -Pscreenshots          phone-modules
"""

import argparse
import sys
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parents[2]
FONTS = ROOT / "core/designsystem/src/main/res/font"
LAUNCHER = ROOT / "app/src/main/ic_launcher-playstore.png"

ORANGE = (255, 122, 26)
LIGHT = {"top": (255, 247, 240), "bottom": (255, 224, 204), "ink": (27, 29, 34), "muted": (92, 96, 108)}
DARK = {"top": (11, 15, 30), "bottom": (30, 22, 38), "ink": (255, 255, 255), "muted": (190, 196, 212)}



def font(name, size):
    return ImageFont.truetype(str(FONTS / f"{name}.ttf"), size)


def find(name, extra):
    places = [*ROOT.glob(f"*/build/outputs/roborazzi/{name}.png"), *ROOT.glob(f"*/*/build/outputs/roborazzi/{name}.png")]
    if extra:
        places += list(Path(extra).rglob(f"{name}.png"))
    if not places:
        raise SystemExit(f"no picture {name}.png: run its picture test (see the top of this file) or pass --pictures")
    return Image.open(max(places, key=lambda p: p.stat().st_mtime)).convert("RGB")


def is_dark(image):
    top = image.crop((0, 0, image.width, image.height // 5)).convert("L").resize((1, 1), Image.BOX)
    return top.getpixel((0, 0)) < 110


def backdrop(size, look):
    """A vertical gradient of the look with a soft orange glow."""
    width, height = size
    column = Image.new("RGB", (1, height))
    for y in range(height):
        t = y / max(1, height - 1)
        column.putpixel((0, y), tuple(round(a + (b - a) * t) for a, b in zip(look["top"], look["bottom"])))
    canvas = column.resize(size)
    glow = Image.new("L", size, 0)
    r = round(max(size) * 0.42)
    cx, cy = round(width * 0.62), round(height * 0.58)
    ImageDraw.Draw(glow).ellipse((cx - r, cy - r, cx + r, cy + r), fill=70 if look is DARK else 90)
    glow = glow.filter(ImageFilter.GaussianBlur(r // 2))
    return Image.composite(Image.new("RGB", size, ORANGE), canvas, glow)


def wrap(draw, text, face, width):
    lines, line = [], ""
    for word in text.split():
        candidate = f"{line} {word}".strip()
        if draw.textlength(candidate, font=face) <= width or not line:
            line = candidate
        else:
            lines.append(line)
            line = word
    return lines + [line]


def status_bar(screen, height, dark_page):
    """A clean status bar over the top of the page: 9:41, signal, Wi-Fi and a full battery."""
    draw = ImageDraw.Draw(screen)
    top = screen.crop((0, height, screen.width, height + 4)).resize((1, 1), Image.BOX).getpixel((0, 0))
    draw.rectangle((0, 0, screen.width, height), fill=top)
    ink = (255, 255, 255) if dark_page else (20, 22, 26)
    size = round(height * 0.46)
    draw.text((round(height * 0.9), height // 2), "9:41", font=font("inter_semibold", size), fill=ink, anchor="lm")
    right, mid, unit = screen.width - round(height * 0.9), height // 2, height / 10
    # battery
    w, h = round(unit * 5.2), round(unit * 2.6)
    draw.rounded_rectangle((right - w, mid - h // 2, right, mid + h // 2), radius=round(unit * 0.8), fill=ink)
    # Wi-Fi: three arcs and a dot
    cx = right - w - round(unit * 3.6)
    for k in range(3):
        rr = round(unit * (1.2 + k * 1.1))
        draw.arc((cx - rr, mid + round(unit * 1.2) - rr, cx + rr, mid + round(unit * 1.2) + rr), 225, 315, fill=ink, width=max(2, round(unit * 0.45)))
    # signal: four bars
    x = cx - round(unit * 6.4)
    for k in range(4):
        bh = round(unit * (0.9 + k * 0.6))
        draw.rectangle((x + k * round(unit * 0.95), mid + round(unit * 1.3) - bh, x + k * round(unit * 0.95) + round(unit * 0.6), mid + round(unit * 1.3)), fill=ink)


def phone(picture, screen_width):
    """The picture in a graphite phone with a punch-hole camera; returns the phone (RGBA) and its shadow (L)."""
    scale = screen_width / picture.width
    page = picture.resize((screen_width, round(picture.height * scale)), Image.LANCZOS)
    bar = round(screen_width * 0.072)
    screen = Image.new("RGB", (screen_width, bar + page.height))
    screen.paste(page, (0, bar))
    status_bar(screen, bar, is_dark(picture))
    bezel = round(screen_width * 0.022)
    body_w, body_h = screen_width + 2 * bezel, screen.height + 2 * bezel
    radius = round(body_w * 0.13)
    body = Image.new("RGBA", (body_w, body_h), (0, 0, 0, 0))
    draw = ImageDraw.Draw(body)
    draw.rounded_rectangle((0, 0, body_w - 1, body_h - 1), radius=radius, fill=(24, 26, 31, 255), outline=(70, 74, 84, 255), width=max(2, bezel // 6))
    mask = Image.new("L", screen.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, screen.width - 1, screen.height - 1), radius=radius - bezel, fill=255)
    body.paste(screen, (bezel, bezel), mask)
    camera = round(bar * 0.17)
    cx, cy = body_w // 2, bezel + bar // 2
    draw.ellipse((cx - camera, cy - camera, cx + camera, cy + camera), fill=(8, 9, 11, 255), outline=(40, 44, 54, 255), width=2)
    shadow = Image.new("L", (body_w, body_h), 0)
    ImageDraw.Draw(shadow).rounded_rectangle((0, 0, body_w - 1, body_h - 1), radius=radius, fill=150)
    return body, shadow


def place(canvas, device, shadow, x, y):
    blur = max(8, device.width // 18)
    halo = Image.new("L", canvas.size, 0)
    halo.paste(shadow, (x, y + blur // 2))
    halo = halo.filter(ImageFilter.GaussianBlur(blur))
    canvas.paste(Image.new("RGB", canvas.size, (0, 0, 0)), (0, 0), ImageChops.multiply(halo, Image.new("L", canvas.size, 140)))
    canvas.paste(device, (x, y), device)


def captions(draw, title, line, look, box, align):
    """The caption and its line in [box] (left, top, width); returns the bottom of the text."""
    left, top, width = box
    big = font("inter_display_bold", round(width * 0.085) if align == "mm" else round(width * 0.105))
    small = font("inter_medium", round(big.size * 0.5))
    y = top
    for text, face, colour, gap in ((title, big, look["ink"], 1.18), (line, small, look["muted"], 1.45)):
        for row in wrap(draw, text, face, width):
            x = left + width // 2 if align == "mm" else left
            draw.text((x, y), row, font=face, fill=colour, anchor="ma" if align == "mm" else "la")
            y += round(face.size * gap)
        y += round(big.size * 0.35)
    return y


def phone_shot(picture, title, line):
    width, height = 1080, 1920
    look = DARK if is_dark(picture) else LIGHT
    canvas = backdrop((width, height), look)
    bottom = captions(ImageDraw.Draw(canvas), title, line, look, (90, 120, width - 180), "mm")
    device, shadow = phone(picture, round(width * 0.76))
    place(canvas, device, shadow, (width - device.width) // 2, bottom + 40)
    return canvas


def tablet_shot(pictures, title, line, size):
    width, height = size
    look = DARK if is_dark(pictures[0]) else LIGHT
    canvas = backdrop(size, look)
    draw = ImageDraw.Draw(canvas)
    text_w = round(width * 0.34)
    bottom = captions(draw, title, line, look, (round(width * 0.07), 0, text_w), "la")
    # the caption sits a little above the middle
    lifted = backdrop(size, look)
    captions(ImageDraw.Draw(lifted), title, line, look, (round(width * 0.07), round(height * 0.44 - bottom / 2), text_w), "la")
    canvas = lifted
    screen = round(height * 0.40)
    for k, picture in enumerate(pictures):
        device, shadow = phone(picture, screen)
        x = round(width * 0.47) + k * round(device.width * 1.12)
        place(canvas, device, shadow, x, round(height * (0.12 + 0.07 * k)))
    return canvas


def icon():
    art = Image.open(LAUNCHER).convert("RGB")
    return art.resize((512, 512), Image.LANCZOS)


def feature_graphic(home_dark):
    width, height = 1024, 500
    canvas = backdrop((width, height), DARK)
    draw = ImageDraw.Draw(canvas)
    art = Image.open(LAUNCHER).convert("RGB").resize((104, 104), Image.LANCZOS)
    mask = Image.new("L", art.size, 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, 103, 103), radius=24, fill=255)
    canvas.paste(art, (74, 62), mask)
    draw.text((72, 268), "Nasvue", font=font("inter_display_extrabold", 84), fill=(255, 255, 255), anchor="ls")
    draw.text((74, 326), "Your NAS, in your pocket.", font=font("inter_medium", 34), fill=DARK["muted"], anchor="ls")
    draw.text((74, 388), "Storage  ·  Files  ·  Photos  ·  Docker  ·  Alerts", font=font("inter_semibold", 22), fill=(255, 160, 90), anchor="ls")
    device, shadow = phone(home_dark, 250)
    place(canvas, device, shadow, 700, 58)
    return canvas


