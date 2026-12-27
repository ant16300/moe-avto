#!/usr/bin/env python3
"""Reject a release that does not contain the owner-approved icon."""
import hashlib
import json
from pathlib import Path
import xml.etree.ElementTree as ET
from PIL import Image

root = Path(__file__).resolve().parents[1]
approval = json.loads((root / "docs/approved-app-icon.json").read_text(encoding="utf-8"))
for path, digest in approval["files"].items():
    file = root / path
    if not file.is_file() or hashlib.sha256(file.read_bytes()).hexdigest() != digest:
        raise SystemExit("Release blocked: approved icon asset missing or changed: " + path)
app = ET.parse(root / "app/src/main/AndroidManifest.xml").getroot().find("application")
if app is None or app.get("{http://schemas.android.com/apk/res/android}icon") != "@mipmap/ic_car":
    raise SystemExit("Release blocked: approved launcher icon is not active")
ns = "{http://schemas.android.com/apk/res/android}"
if app.get(ns + "roundIcon") != "@mipmap/ic_car":
    raise SystemExit("Release blocked: round launcher icon is not active")
for api in (26, 33):
    file = root / f"app/src/main/res/mipmap-anydpi-v{api}/ic_car.xml"
    icon = ET.parse(file).getroot()
    expected = {"background": "@drawable/car_adaptive_background",
                "foreground": "@drawable/car_adaptive_foreground"}
    if api == 33:
        expected["monochrome"] = "@drawable/car_adaptive_mono"
    if icon.tag != "adaptive-icon" or {child.tag: child.get(ns+"drawable") for child in icon} != expected:
        raise SystemExit(f"Invalid adaptive icon XML for API {api}")
layer_dir = root / "app/src/main/res/drawable-xxxhdpi"
for layer in ("background", "foreground", "mono"):
    with Image.open(layer_dir / f"car_adaptive_{layer}.png") as bitmap:
        if bitmap.size != (432,432):
            raise SystemExit("Adaptive icon layer must be 108 dp at xxxhdpi")
        if layer == "background":
            if bitmap.convert("RGBA").getchannel("A").getextrema() != (255,255):
                raise SystemExit("Background must be full bleed")
        else:
            bounds = bitmap.getchannel("A").getbbox()
            if not bounds or min(bounds[0],bounds[1]) < 84 or max(bounds[2],bounds[3]) > 348:
                raise SystemExit("Artwork outside centered 66 dp safe square")
with Image.open(root/"docs/rustore-icon.png") as store_icon:
    if store_icon.size != (512,512) or store_icon.convert("RGBA").getchannel("A").getextrema() != (255,255):
        raise SystemExit("RuStore icon must be opaque 512x512")
for density,size in (("mdpi",48),("hdpi",72),("xhdpi",96),("xxhdpi",144),("xxxhdpi",192)):
    with Image.open(root/f"app/src/main/res/mipmap-{density}/ic_car.png") as bitmap:
        if bitmap.size != (size,size):
            raise SystemExit(f"Legacy icon size incorrect: {density}")
print("Owner-approved adaptive, themed, store and fallback icons verified")
