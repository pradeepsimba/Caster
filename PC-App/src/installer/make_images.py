"""Draws the two pictures of the Windows installer (dialog.bmp, banner.bmp) from Caster.png.

Run from PC-App:  python src/installer/make_images.py   (needs Pillow). The results are checked in; this is only
needed when the logo or the colours change.
"""
from PIL import Image, ImageDraw, ImageFont
import os

HERE = os.path.dirname(os.path.abspath(__file__))
LOGO = Image.open(os.path.join(HERE, "..", "main", "resources", "Caster.png")).convert("RGBA")
S = 4  # draw 4x larger, then shrink: smooth edges
INDIGO, BLUE, CYAN = (79, 70, 229), (59, 130, 246), (14, 165, 233)


def gradient(w, h):
    img = Image.new("RGB", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            t = (x / w * 0.35 + y / h * 0.65)
            a, b, u = (INDIGO, BLUE, t * 2) if t < 0.5 else (BLUE, CYAN, (t - 0.5) * 2)
            px[x, y] = tuple(round(a[i] + (b[i] - a[i]) * u) for i in range(3))
    return img


def font(name, size):
    return ImageFont.truetype(os.path.join("C:/Windows/Fonts", name), size)


def dialog():
    w, h, side = 493, 312, 164
    img = Image.new("RGB", (w * S, h * S), "white")
    panel = gradient(side * S // 4, h * S // 4).resize((side * S, h * S), Image.BICUBIC)
    img.paste(panel, (0, 0))
    d = ImageDraw.Draw(img, "RGBA")
    # soft circles for depth
    d.ellipse((-70 * S, 190 * S, 110 * S, 370 * S), fill=(255, 255, 255, 22))
    d.ellipse((60 * S, -60 * S, 220 * S, 100 * S), fill=(255, 255, 255, 16))
    logo = LOGO.resize((84 * S, 84 * S), Image.LANCZOS)
    shadow = Image.new("RGBA", logo.size, (0, 0, 0, 0))
    img.paste(logo, ((side - 84) // 2 * S, 62 * S), logo)
    title, sub = font("segoeuib.ttf", 26 * S), font("segoeui.ttf", 12 * S)
    for text, f, y, alpha in (("Caster", title, 156, 255), ("PC Remote", sub, 192, 215)):
        tw = d.textlength(text, font=f)
        d.text(((side * S - tw) / 2, y * S), text, font=f, fill=(255, 255, 255, alpha))
    img.resize((w, h), Image.LANCZOS).save(os.path.join(HERE, "dialog.bmp"))


def banner():
    w, h = 493, 58
    img = Image.new("RGB", (w * S, h * S), "white")
    d = ImageDraw.Draw(img)
    line = gradient(w * S // 4, 3 * S // 4 + 1).resize((w * S, 3 * S), Image.BICUBIC)
    img.paste(line, (0, (h - 3) * S))
    logo = LOGO.resize((38 * S, 38 * S), Image.LANCZOS)
    img.paste(logo, ((w - 38 - 14) * S, 8 * S), logo)
    img.resize((w, h), Image.LANCZOS).save(os.path.join(HERE, "banner.bmp"))


dialog()
banner()
