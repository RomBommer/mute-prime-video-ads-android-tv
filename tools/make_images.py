#!/usr/bin/env python3
"""Builds the README images in docs/: the hero GIF, the how-it-works diagram and the social preview.
Everything here is drawn (an illustration, not a capture). Needs Python 3 with Pillow and numpy.
Usage: python3 tools/make_images.py"""
import math, os
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
DOCS = os.path.join(HERE, "..", "docs")
FONT, BOLD = "DejaVuSans.ttf", "DejaVuSans-Bold.ttf"   # DejaVu fonts (fonts-dejavu-core on Debian/Ubuntu)
FONT_DIRS = ("", "/usr/share/fonts/truetype/dejavu/", "/usr/share/fonts/TTF/", "/Library/Fonts/", os.path.expanduser("~/Library/Fonts/"))
BG = (16, 24, 40)          # the app's own background (Main.java 0xFF101828)
GOLD = (255, 204, 51)
WHITE = (240, 244, 250)
GREY = (150, 160, 178)
RED = (235, 87, 87)
GREEN = (88, 201, 120)


def f(size, bold=False):
    name = BOLD if bold else FONT
    for d in FONT_DIRS:
        try:
            return ImageFont.truetype(d + name, size)
        except OSError:
            pass
    raise SystemExit("DejaVu fonts not found: install fonts-dejavu-core (Debian/Ubuntu) or the DejaVu fonts")


def show_scene(w, h):
    """The 'show': a calm evening landscape."""
    y = np.linspace(0, 1, h)[:, None]
    top, bottom = np.array([38, 52, 96]), np.array([214, 120, 84])
    sky = (top * (1 - y) + bottom * y)[:, None, :].repeat(w, 1)
    im = Image.fromarray(sky.astype(np.uint8).reshape(h, w, 3))
    d = ImageDraw.Draw(im)
    d.ellipse([w * 0.62, h * 0.38, w * 0.74, h * 0.38 + w * 0.12], fill=(255, 214, 150))
    far = [(0, h * 0.70), (w * 0.18, h * 0.52), (w * 0.33, h * 0.64), (w * 0.52, h * 0.47), (w * 0.70, h * 0.62), (w * 0.86, h * 0.53), (w, h * 0.63), (w, h), (0, h)]
    d.polygon(far, fill=(70, 58, 92))
    near = [(0, h * 0.82), (w * 0.22, h * 0.70), (w * 0.45, h * 0.80), (w * 0.66, h * 0.72), (w, h * 0.84), (w, h), (0, h)]
    d.polygon(near, fill=(36, 34, 58))
    return im


def ad_scene(w, h):
    """The 'ad': flat, loud and bright, the way ads tend to be."""
    im = Image.new("RGB", (w, h), (255, 250, 235))
    d = ImageDraw.Draw(im)
    d.rectangle([0, h * 0.68, w, h], fill=(255, 216, 0))
    d.text((w / 2, h * 0.36), "MEGA SALE!", font=f(int(h * 0.17), True), fill=(220, 30, 40), anchor="mm")
    d.text((w / 2, h * 0.55), "Everything must go", font=f(int(h * 0.07)), fill=(40, 40, 40), anchor="mm")
    d.text((w / 2, h * 0.84), "50% OFF", font=f(int(h * 0.12), True), fill=(30, 30, 30), anchor="mm")
    return im


def speaker(d, x, y, s, muted, color):
    """A speaker icon with sound waves, or with a cross when muted."""
    d.polygon([(x, y + s * 0.35), (x + s * 0.28, y + s * 0.35), (x + s * 0.6, y + s * 0.08), (x + s * 0.6, y + s * 0.92), (x + s * 0.28, y + s * 0.65), (x, y + s * 0.65)], fill=color)
    if muted:
        lw = max(3, int(s * 0.09))
        d.line([(x + s * 0.72, y + s * 0.32), (x + s * 1.06, y + s * 0.68)], fill=RED, width=lw)
        d.line([(x + s * 0.72, y + s * 0.68), (x + s * 1.06, y + s * 0.32)], fill=RED, width=lw)
    else:
        for i, r in enumerate((0.22, 0.38)):
            d.arc([x + s * (0.62 - r), y + s * (0.5 - r) - s * 0.05 * i, x + s * (0.62 + r) + s * 0.1, y + s * (0.5 + r) + s * 0.05 * i], -50, 50, fill=color, width=max(2, int(s * 0.07)))


def badge(d, right, top, time, font):
    """A generic 'Ad 0:15' countdown pill: 'Ad' in gold, the time in white."""
    gap = font.size * 0.4
    wa, wt = d.textlength("Ad", font=font), d.textlength(time, font=font)
    h = font.size * 1.6; pad = h * 0.45
    left = right - (pad + wa + gap + wt + pad)
    d.rounded_rectangle([left, top, right, top + h], radius=h / 2, fill=(40, 44, 52))
    d.text((left + pad, top + h / 2), "Ad", font=font, fill=GOLD, anchor="lm")
    d.text((right - pad, top + h / 2), time, font=font, fill=WHITE, anchor="rm")


def hero():
    W, H = 960, 600
    sx, sy, sw, sh = 110, 40, 740, 416           # the screen inside the TV
    show, ad = show_scene(sw, sh), ad_scene(sw, sh)
    # (scene, darkness 0..1, muted, ad seconds left or None, caption)
    plan = []
    fps = 10
    def add(n, scene, dark0, dark1, muted, left0, caption):
        for k in range(n):
            t = k / max(1, n - 1)
            left = None if left0 is None else max(1, left0 - k / fps)
            plan.append((scene, dark0 + (dark1 - dark0) * t, muted, left, caption))
    add(22, "show", 0, 0, False, None, "The show: normal picture and sound")
    add(8, "ad", 0, 0, False, 6.0, "An ad starts, loud and bright...")
    add(8, "ad", 0, 0, True, 5.2, "...Prime Ad Dimmer mutes it at once")
    add(5, "ad", 0, 0.88, True, 4.4, "...and darkens it about a second later")
    add(34, "ad", 0.88, 0.88, True, 3.9, "Muted and dark until the ad ends")
    add(10, "show", 0.88, 0.88, False, None, "The show is back: sound first...")
    add(5, "show", 0.88, 0, False, None, "...then your own picture settings")
    add(22, "show", 0, 0, False, None, "...then your own picture settings")
    frames = []
    cap_font, badge_font = f(30, True), f(22)
    for scene, dark, muted, left, caption in plan:
        im = Image.new("RGB", (W, H), BG)
        d = ImageDraw.Draw(im)
        d.rounded_rectangle([sx - 14, sy - 14, sx + sw + 14, sy + sh + 14], radius=18, fill=(8, 8, 10))
        d.polygon([(W / 2 - 60, sy + sh + 14), (W / 2 + 60, sy + sh + 14), (W / 2 + 90, sy + sh + 40), (W / 2 - 90, sy + sh + 40)], fill=(30, 30, 36))
        base = (ad if scene == "ad" else show).copy()
        if left is not None:   # Prime's own overlay is part of the picture, so it darkens too
            badge(ImageDraw.Draw(base), sw - 18, 18, "0:%02d" % math.ceil(left), badge_font)
        if dark > 0:
            base = Image.blend(base, Image.new("RGB", base.size, (0, 0, 0)), dark)
        im.paste(base, (sx, sy))
        d.rounded_rectangle([sx + 12, sy + sh - 80, sx + 84, sy + sh - 12], radius=12, fill=(40, 44, 52))
        speaker(d, sx + 22, sy + sh - 70, 48, muted, WHITE)
        d.text((W / 2, sy + sh + 72), caption, font=cap_font, fill=WHITE, anchor="mm")
        d.text((W / 2, H - 22), "Illustration of Prime Ad Dimmer on a TV", font=f(17), fill=GREY, anchor="mm")
        frames.append(im)
    pal = [fr.convert("P", palette=Image.ADAPTIVE, colors=128) for fr in frames]
    out = os.path.join(DOCS, "hero.gif")
    pal[0].save(out, save_all=True, append_images=pal[1:], duration=1000 // fps, loop=0, optimize=True, disposal=1)
    return out


def diagram():
    W, H = 1600, 760
    im = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(im)
    d.text((60, 50), "How it works", font=f(46, True), fill=WHITE)
    d.text((60, 112), "Everything runs on the TV. Nothing leaves it.", font=f(26), fill=GREY)
    boxes = [
        (60, "Prime Video", ["plays an ad:", "player state 'playing'", "at speed 0"]),
        (580, "Prime Ad Dimmer", ["sees the ad through", "Android's media session", "(notification access)"]),
        (1100, "The TV", ["Android mute", "Sony picture settings", "on 127.0.0.1"]),
    ]
    for x, title, lines in boxes:
        d.rounded_rectangle([x, 180, x + 440, 400], radius=22, fill=(30, 40, 62), outline=(70, 86, 120), width=3)
        d.text((x + 220, 224), title, font=f(34, True), fill=GOLD if title == "Prime Ad Dimmer" else WHITE, anchor="mm")
        for i, ln in enumerate(lines):
            d.text((x + 220, 284 + i * 36), ln, font=f(25), fill=WHITE, anchor="mm")
    for x in (510, 1030):
        d.line([(x, 290), (x + 60, 290)], fill=GOLD, width=6)
        d.polygon([(x + 60, 276), (x + 78, 290), (x + 60, 304)], fill=GOLD)
    # timeline
    tx0, tx1, ty = 260, 1520, 470
    segs = [(0, 0.35, "Show", WHITE), (0.35, 0.65, "Ad", GOLD), (0.65, 1.0, "Show", WHITE)]
    for a, b, name, col in segs:
        xa, xb = tx0 + (tx1 - tx0) * a, tx0 + (tx1 - tx0) * b
        d.rounded_rectangle([xa + 4, ty, xb - 4, ty + 50], radius=12, fill=(48, 58, 84) if name == "Show" else (92, 76, 24))
        d.text(((xa + xb) / 2, ty + 25), name, font=f(26, True), fill=col, anchor="mm")
    rows = [("Sound", 590, [(0, 0.35, "on", GREEN), (0.35, 0.65, "muted", RED), (0.65, 1.0, "on", GREEN)]),
            ("Picture", 670, [(0, 0.35, "your settings", GREEN), (0.35, 0.65, "darkened", RED), (0.65, 1.0, "your settings, restored", GREEN)])]
    for label, y, parts in rows:
        d.text((60, y + 20), label, font=f(30, True), fill=WHITE, anchor="lm")
        for a, b, txt, col in parts:
            xa, xb = tx0 + (tx1 - tx0) * a, tx0 + (tx1 - tx0) * b
            d.line([(xa + 6, y + 20), (xb - 6, y + 20)], fill=col, width=10)
            d.text(((xa + xb) / 2, y + 52), txt, font=f(23), fill=WHITE, anchor="mm")
    xa = tx0 + (tx1 - tx0) * 0.35
    d.line([(xa, ty - 14), (xa, ty + 220)], fill=GREY, width=2)
    d.text((xa + 12, ty - 22), "muted in about 0.5 s, dark in 1 to 2 s", font=f(21), fill=GREY, anchor="lm")
    out = os.path.join(DOCS, "how-it-works.png")
    im.save(out, optimize=True)
    return out


def social():
    W, H = 1280, 640
    im = Image.new("RGB", (W, H), BG)
    d = ImageDraw.Draw(im)
    sw, sh = 440, 248
    scene = ad_scene(sw, sh)
    dark = Image.blend(scene, Image.new("RGB", scene.size, (0, 0, 0)), 0.88)
    split = scene.copy(); split.paste(dark.crop((sw // 2, 0, sw, sh)), (sw // 2, 0))
    x0, y0 = 790, 170
    d.rounded_rectangle([x0 - 10, y0 - 10, x0 + sw + 10, y0 + sh + 10], radius=14, fill=(8, 8, 10))
    im.paste(split, (x0, y0))
    speaker(d, x0 + sw - 56, y0 + sh - 48, 36, True, (200, 200, 200))
    d.text((x0 + sw * 0.25, y0 + sh + 34), "without", font=f(20), fill=GREY, anchor="mm")
    d.text((x0 + sw * 0.75, y0 + sh + 34), "with Prime Ad Dimmer", font=f(18), fill=GOLD, anchor="mm")
    d.text((60, 160), "Mute Prime Video ads", font=f(54, True), fill=WHITE)
    d.text((60, 236), "on Android TV and Google TV", font=f(36), fill=WHITE)
    d.text((60, 318), "Darkens them on Sony BRAVIA.", font=f(30), fill=GOLD)
    d.text((60, 366), "Your sound and picture come back", font=f(30), fill=WHITE)
    d.text((60, 406), "when the show does.", font=f(30), fill=WHITE)
    d.text((60, 586), "Not affiliated with Amazon or Sony.", font=f(20), fill=GREY)
    d.text((60, 540), "Unofficial  |  no root  |  no cloud  |  GPL-3.0", font=f(26), fill=GREY)
    out = os.path.join(DOCS, "social-preview.png")
    im.save(out, optimize=True)
    return out


if __name__ == "__main__":
    os.makedirs(DOCS, exist_ok=True)
    for p in (hero(), diagram(), social()):
        print(p, os.path.getsize(p), "bytes")
