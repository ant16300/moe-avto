#!/usr/bin/env python3
"""Review-only contour refinement. Preserve the interior; never install images into APK."""
import argparse
import hashlib
import io
import json
from pathlib import Path
from PIL import Image, ImageDraw, ImageFilter
import cv2
import numpy as np

def refine(image, mask, radius=12):
    rgb = np.asarray(image.convert("RGB"))
    h, w = rgb.shape[:2]
    if mask.size != (w,h) or mask.mode != "L" or mask.getextrema() != (0,255):
        raise ValueError("A nonempty grayscale outline is required")
    if not 1 <= radius <= 24:
        raise ValueError("Invalid contour correction radius")
    scale = min(1.,640/max(w,h))
    size = (max(1,round(w*scale)),max(1,round(h*scale)))
    src = cv2.resize(rgb,size,interpolation=cv2.INTER_AREA)
    rough = cv2.resize(np.asarray(mask),size,interpolation=cv2.INTER_NEAREST)>127
    k = max(1,round(radius*scale))
    kernel = cv2.getStructuringElement(cv2.MORPH_ELLIPSE,(2*k+1,2*k+1))
    inside = cv2.erode(rough.astype(np.uint8),kernel)>0
    outside = cv2.dilate(rough.astype(np.uint8),kernel)==0
    if not inside.any() or not outside.any():
        raise ValueError("Outline lacks reliable foreground or background")
    seeds = np.where(rough,cv2.GC_PR_FGD,cv2.GC_PR_BGD).astype(np.uint8)
    seeds[inside] = cv2.GC_FGD
    seeds[outside] = cv2.GC_BGD
    cv2.setNumThreads(2)
    cv2.setRNGSeed(123)
    cv2.grabCut(src,seeds,None,None,None,3,cv2.GC_INIT_WITH_MASK)
    foreground = (seeds==cv2.GC_FGD)|(seeds==cv2.GC_PR_FGD)
    if not foreground[inside].all() or foreground[outside].any():
        raise ValueError("Protected contour seeds changed")
    result = cv2.resize(foreground.astype(np.uint8)*255,(w,h),interpolation=cv2.INTER_LINEAR)
    return Image.fromarray(result).filter(ImageFilter.GaussianBlur(.6))

def inward_only(mask, updated):
    """Never expand beyond the manually traced, feathered outline."""
    if mask.size != updated.size or mask.mode != "L" or updated.mode != "L":
        raise ValueError("Contour masks must be matching grayscale images")
    baseline = mask.filter(ImageFilter.GaussianBlur(.6))
    result = np.minimum(np.asarray(baseline), np.asarray(updated))
    if not np.any(result == 255):
        raise ValueError("Refinement removed solid foreground")
    return Image.fromarray(result)

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("staged",type=Path)
    parser.add_argument("recipe",type=Path)
    parser.add_argument("output",type=Path)
    parser.add_argument("--inward-only", action="store_true", help="Constrain correction to the original contour")
    args = parser.parse_args()
    if "assets" in args.output.resolve().parts:
        raise SystemExit("Review only: no APK assets")
    r = json.loads(args.recipe.read_text(encoding="utf-8"))
    rows = json.loads((args.staged/"review.json").read_text(encoding="utf-8"))
    matching = [e for e in rows if e.get("source")==r["source"] and e.get("sourceSha256")==r["sourceSha256"]]
    if len(matching)!=1 or matching[0].get("status")!="staged_unreviewed":
        raise ValueError("Pinned review source not available")
    row = matching[0]
    if Path(row["preview"]).name!=row["preview"]:
        raise ValueError("Invalid staged filename")
    data = (args.staged/row["preview"]).read_bytes()
    if hashlib.sha256(data).hexdigest()!=r["previewSha256"]:
        raise ValueError("Staged image hash mismatch")
    image = Image.open(io.BytesIO(data)).convert("RGB").resize(tuple(r["sourceSize"]),Image.Resampling.LANCZOS)
    mask = Image.new("L",image.size)
    ImageDraw.Draw(mask).polygon([tuple(p) for p in r["outline"]],fill=255)
    updated = refine(image,mask)
    if args.inward_only:
        updated = inward_only(mask,updated)
    background = Image.new("RGB",image.size,"#20272b")
    background.paste(image,(0,0),updated)
    args.output.mkdir(parents=True,exist_ok=True)
    background.save(args.output/"preview.webp",quality=90)
    updated.save(args.output/"outline-mask.png")
    report = {"id":r["id"],"reviewed":False,"rightsVerified":False,
              "inwardOnly":args.inward_only,
              "added_outline_pixels":int(np.count_nonzero((np.asarray(updated)>127)&(np.asarray(mask.filter(ImageFilter.GaussianBlur(.6)))<=127))),
              "changed_outline_pixels":int(np.count_nonzero((np.asarray(updated)>127)!=(np.asarray(mask)>127))),
              "files":{name:hashlib.sha256((args.output/name).read_bytes()).hexdigest() for name in ("preview.webp","outline-mask.png")}}
    (args.output/"contour-review.json").write_text(json.dumps(report,indent=2),encoding="utf-8")
    print("Unapproved refined contour:",r["id"],report["changed_outline_pixels"])

if __name__=="__main__":
    main()
