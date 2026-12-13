#!/usr/bin/env python3
"""Reproduce the reviewed but UNAPPROVED Vesta matte; never writes into APK."""
import argparse
import hashlib
import io
import zipfile
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter

parser = argparse.ArgumentParser()
parser.add_argument("archive", type=Path)
parser.add_argument("--output", type=Path, default=Path("artwork-review/vesta-prototype.webp"))
args = parser.parse_args()
with zipfile.ZipFile(args.archive) as z:
    data = z.read("candidate-001.webp")
assert hashlib.sha256(data).hexdigest() == "338937b968c8080c5e3c7fe299cb8ba5a262450d99a09d2770e99e6ea48b6047"
im = Image.open(io.BytesIO(data)).convert("RGB").resize((900,581), Image.Resampling.LANCZOS)
contour = [(15,370),(25,333),(30,297),(37,277),(54,252),(77,230),(109,210),(158,185),(207,168),(230,153),(242,145),(244,140),(239,136),(238,127),(251,120),(268,121),(285,105),(321,77),(351,55),(381,40),(414,30),(490,25),(570,24),(650,22),(694,24),(736,34),(772,49),(804,73),(825,101),(849,118),(862,144),(870,169),(870,209),(865,235),(865,307),(861,328),(851,346),(838,357),(824,364),(812,363),(796,351),(782,350),(662,418),(651,442),(648,481),(639,517),(625,541),(607,553),(583,559),(560,555),(539,543),(524,530),(508,529),(379,534),(329,531),(311,527),(75,487),(43,480),(28,468),(24,449),(22,416),(16,395)]
mask = Image.new("L", im.size)
ImageDraw.Draw(mask).polygon(contour, fill=255)
mask = mask.filter(ImageFilter.GaussianBlur(.65))
bg = Image.new("RGB", (960,640))
px = bg.load()
for y in range(640):
    c = int(24+15*y/640)
    for x in range(960):
        px[x,y] = (c,c+3,c+5)
shadow = Image.new("L", bg.size)
ImageDraw.Draw(shadow).ellipse((64,492,898,607),fill=140)
shadow = shadow.filter(ImageFilter.GaussianBlur(25))
bg.paste((5,7,8),(0,0,960,640),shadow)
bg.paste(im,(30,20),mask)
if "assets" in args.output.resolve().parts:
    raise SystemExit("Prototype must not be written into assets")
args.output.parent.mkdir(parents=True,exist_ok=True)
bg.save(args.output,quality=87)
print("UNAPPROVED prototype; contour artifacts remain, no paint mask or verified headlights.")
