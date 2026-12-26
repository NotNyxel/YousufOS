"""Draws the Windows installer's pictures (src-tauri/windows/*.bmp): python3 scripts/installer-art.py"""
from pathlib import Path
from PIL import Image, ImageDraw, ImageFont, ImageFilter
import io, cairosvg
from fontTools.ttLib import TTFont

root = Path(__file__).resolve().parent.parent
out = root / "src-tauri/windows"
photo = Image.open(root / "src/assets/wallpapers-tv/mosques-sheikh-zayed-grand-mosque-2-night.jpg").convert("RGB")
font = root / "src-tauri/gen/android/app/src/main/assets/fonts/manrope.ttf"
GOLD, INK, NIGHT = "#d9b45a", (246, 244, 239), (7, 8, 16)
MOON = '<path d="M38 14a18 18 0 1 0 12 31.4A15 15 0 1 1 38 14z" fill="%s"/><path d="m45 20 1.9 4.6 4.9.4-3.8 3.2 1.2 4.8L45 30.4 40.8 33l1.2-4.8-3.8-3.2 4.9-.4z" fill="%s"/>'

def svg(body, px, box="0 0 64 64"):
    s = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{box}">{body}</svg>'
    return Image.open(io.BytesIO(cairosvg.svg2png(s.encode(), output_width=px, output_height=px))).convert("RGBA")

def text(d, xy, s, size, fill, weight, anchor="mm"):
    f = ImageFont.truetype(str(font), size)
    f.set_variation_by_axes([weight])
    d.text(xy, s, font=f, fill=fill, anchor=anchor)

def side(k):
    """Beside the first and the last page: the night sky, the name, the mosque."""
    S = 3  # drawn larger, then brought down
    W, H = 164 * k * S, 314 * k * S
    h = int(H * 0.6)
    p = photo.resize((int(photo.width * h / photo.height), h), Image.LANCZOS)
    x = int(p.width * 0.517 - W / 2)
    p = p.crop((x, 0, x + W, h))
    im = Image.new("RGB", (W, H), NIGHT)
    fade = Image.new("L", (1, h))
    for y in range(h):
        fade.putpixel((0, y), min(255, int(255 * y / (h * 0.28))))
    im.paste(p, (0, H - h), fade.resize((W, h)))
    # Down to the dark at the foot.
    foot = Image.new("L", (1, H))
    for y in range(H):
        foot.putpixel((0, y), int(150 * max(0, (y / H - 0.82) / 0.18)))
    im.paste(NIGHT, (0, 0), foot.resize((W, H)))
    m = int(W * 0.44)
    moon = svg(MOON % (GOLD, GOLD), m, "17 11 38 40")
    glow = Image.new("RGBA", (W, H))
    glow.paste(moon, ((W - m) // 2, int(H * 0.1)), moon)
    im.paste(glow.filter(ImageFilter.GaussianBlur(W * 0.07)), (0, 0), glow.filter(ImageFilter.GaussianBlur(W * 0.07)).getchannel("A").point(lambda a: a // 2))
    im.paste(moon, ((W - m) // 2, int(H * 0.1)), moon)
    d = ImageDraw.Draw(im)
    text(d, (W / 2, H * 0.395), "YousufOS", int(W * 0.145), INK, 700)
    return im.resize((164 * k, 314 * k), Image.LANCZOS)

def head(k):
    """The corner of the pages in between: the app's icon on their white."""
    S = 3
    W, H = 150 * k * S, 57 * k * S
    im = Image.new("RGB", (W, H), "white")
    n = int(H * 0.7)
    icon = svg('<rect width="64" height="64" rx="16" fill="#0b0d12"/>' + MOON % (GOLD, GOLD), n)
    im.paste(icon, (W - n - int(H * 0.17), (H - n) // 2), icon)
    return im.resize((150 * k, 57 * k), Image.LANCZOS)

for k, tail in ((1, ""), (2, "@2x")):
    side(k).save(out / f"sidebar{tail}.bmp")
    head(k).save(out / f"header{tail}.bmp")
