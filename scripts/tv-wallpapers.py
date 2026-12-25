#!/usr/bin/env python3
"""1080p copies of the wallpapers for the Android TV build. Needs Pillow."""
import glob, os
from PIL import Image

HERE = os.path.join(os.path.dirname(__file__), "..", "src", "assets")
os.makedirs(f"{HERE}/wallpapers-tv", exist_ok=True)
for f in glob.glob(f"{HERE}/wallpapers/*"):
    im = Image.open(f)
    icc = im.info.get("icc_profile")
    im = im.convert("RGB")
    k = max(1920 / im.width, 1080 / im.height)
    out = f"{HERE}/wallpapers-tv/{os.path.basename(f)}"
    extra = {"icc_profile": icc} if icc else {}
    im.resize((round(im.width * k), round(im.height * k)), Image.LANCZOS).save(out, quality=82, **extra)
