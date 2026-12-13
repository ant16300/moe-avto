#!/usr/bin/env python3
"""Reproduce studio previews from hash-pinned staged sources. Never approves or installs artwork."""
import argparse
import hashlib
import io
import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter
import numpy as np
from artwork_mask_checks import (protect_headlights, check_paint_mask,
    protected_polygons, protect_details, check_protected_details)

parser = argparse.ArgumentParser()
parser.add_argument("staged", type=Path)
parser.add_argument("recipe", type=Path)
parser.add_argument("output", type=Path)
parser.add_argument("--transparent", action="store_true", help="Render without a baked studio background or shadow")
args = parser.parse_args()
r = json.loads(args.recipe.read_text(encoding="utf-8"))
if "assets" in args.output.resolve().parts:
    raise SystemExit("Review artwork must remain outside app assets")
rows = json.loads((args.staged / "review.json").read_text(encoding="utf-8"))
matches = [row for row in rows if row.get("sourceSha256") == r["sourceSha256"] and row.get("source") == r["source"]]
if len(matches) != 1:
    raise SystemExit("Exact reviewed source not found")
record = matches[0]
if record["status"] != "staged_unreviewed" or record["metadata"]["Credit"] != "Own work":
    raise SystemExit("Source provenance needs separate review")
data = (args.staged / record["preview"]).read_bytes()
assert hashlib.sha256(data).hexdigest() == r["previewSha256"]
im = Image.open(io.BytesIO(data)).convert("RGB").resize(tuple(r["sourceSize"]), Image.Resampling.LANCZOS)
def polygon(points):
    mask = Image.new("L", im.size)
    ImageDraw.Draw(mask).polygon([tuple(p) for p in points], fill=255)
    return mask

rough_outline = polygon(r["outline"])
if r.get("refineContour"):
    import importlib.util
    spec = importlib.util.spec_from_file_location("refine_contour", Path(__file__).with_name("refine-artwork-contour.py"))
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    outline = module.refine(im, rough_outline)
else:
    outline = rough_outline.filter(ImageFilter.GaussianBlur(.6))
paint = Image.new("L", im.size, 255) if r.get("paintFromRefinedContour") else polygon(r["paint"])
protected = protected_polygons(im.size, r["holes"])
paint = protect_details(paint, protected)
a = np.asarray(im).astype(float)
luma = a @ np.array([.2126,.7152,.0722])
chroma = a.max(2)-a.min(2)
base = np.asarray(paint)
expanded = np.asarray(paint.filter(ImageFilter.MaxFilter(13)))
repair = Image.new("L",im.size)
for box in r["repair"]:
    ImageDraw.Draw(repair).rectangle(tuple(box),fill=255)
addition = (expanded>0)&(base==0)&(np.asarray(repair)>0)&(luma>r.get("repairLuminance",110))&(chroma<38)
paint = Image.fromarray(np.where(addition,255,base).astype(np.uint8)).filter(ImageFilter.GaussianBlur(.6))
# Reapply hard exclusions after repair and feathering: neither operation may
# introduce paint into explicitly protected glazing, tyres, grilles or trim.
paint = protect_details(paint, protected)
check_protected_details(paint, protected)
w,h = r["outputSize"]
x,y = r["offset"]
bg = np.empty((h,w,3), np.uint8)
for row in range(h):
    c = int(23+20*row/h)
    bg[row,:,:] = (c,c+3,c+5)
background = Image.fromarray(bg)
shadow = Image.new("L",(w,h))
ImageDraw.Draw(shadow).ellipse(tuple(r["shadow"]),fill=180)
background.paste((8,10,12),(0,0,w,h),shadow.filter(ImageFilter.GaussianBlur(25)))
background.paste(im,(x,y),outline)
fullmask = Image.new("L",(w,h))
fullmask.paste(paint,(x,y))
bound = Image.new("L",(w,h))
bound.paste(outline,(x,y))
if args.transparent:
    # Keep straight source RGB at feathered edges; do not blend against dark pixels.
    background = Image.new("RGB",(w,h))
    background.paste(im,(x,y))
    background.putalpha(bound)
fullmask = Image.fromarray(np.minimum(np.asarray(fullmask),np.asarray(bound)))
regions = [[(l+x)/w,(t+y)/h,(right+x)/w,(b+y)/h] for l,t,right,b in r["headlights"]]
# Remove even partially covered lamp pixels after all repairs and feathering.
fullmask = protect_headlights(fullmask, regions)
check_paint_mask(fullmask, (w,h), regions)
full_protected = Image.new("L",(w,h))
full_protected.paste(protected,(x,y))
check_protected_details(fullmask, full_protected)
args.output.mkdir(parents=True,exist_ok=True)
def save_preview(image, name):
    if args.transparent:
        image.putalpha(bound)
    path = args.output / name
    image.save(path, quality=86)
    if args.transparent:
        with Image.open(path) as decoded:
            assert decoded.mode == "RGBA"
            assert np.array_equal(np.asarray(decoded.getchannel("A")), np.asarray(bound))
save_preview(background, "white.webp")
fullmask.save(args.output/"paint-mask.png",optimize=True)
src = np.array(background.convert("RGB")).astype(float)
alpha = np.array(fullmask).astype(float)[...,None]/255
light = (src[:,:,0]*.2126+src[:,:,1]*.7152+src[:,:,2]*.0722)/255
shading = np.minimum(1,light/.90)[...,None]
highlight = np.maximum(0,(light-.90)/.10)[...,None]*.28
colors = {"black":[41,43,46],"gray":[120,125,131],"silver":[190,196,202],"red":[184,34,50],"blue":[35,86,162],"green":[56,103,75]}
for name,color in colors.items():
    target = np.rint(np.array(color)*shading)
    target += (255-target)*highlight
    output = np.rint(src+(target-src)*alpha).clip(0,255).astype("uint8")
    assert np.array_equal(output[alpha[:,:,0]==0],src[alpha[:,:,0]==0])
    save_preview(Image.fromarray(output), name+".webp")
assert fullmask.getextrema() == (0,255)
report = {"id":r["id"],"transparent":args.transparent,"reviewed":False,"rightsVerified":False,"headlightRegions":regions,
          "sourceSha256":r["sourceSha256"],"protectedDetailPixels":int(np.count_nonzero(np.asarray(full_protected))),"files":{p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in args.output.iterdir() if p.suffix in (".webp",".png")}}
(args.output/"review.json").write_text(json.dumps(report,indent=2),encoding="utf-8")
print("Unapproved review assets rendered; no APK files modified.")
