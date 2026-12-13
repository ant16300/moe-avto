#!/usr/bin/env python3
"""Install an unapproved rendered sample ONLY into an ephemeral debug test build."""
import hashlib
import json
import shutil
from pathlib import Path
from PIL import Image
from artwork_mask_checks import check_paint_mask

base = Path(__file__).resolve().parents[1]
staged = base / "artwork-review"
recipe = json.loads((base / "docs/artwork-recipes/camry-xv10-us.json").read_text(encoding="utf-8"))
rendered = staged / "rendered/camry-xv10"
report = json.loads((rendered / "review.json").read_text(encoding="utf-8"))
assert report["id"] == recipe["id"] and report["sourceSha256"] == recipe["sourceSha256"]
assert report["reviewed"] is False
photo = rendered / "white.webp"
mask = rendered / "paint-mask.png"
for p in (photo, mask):
    assert hashlib.sha256(p.read_bytes()).hexdigest() == report["files"][p.name]
assert photo.stat().st_size <= 360*1024 and mask.stat().st_size <= 192*1024
with Image.open(photo) as image, Image.open(mask) as paint:
    assert max(image.size) <= 1440
    check_paint_mask(paint, image.size, report["headlightRegions"])
# The production manifest and resources remain untouched. This directory is
# created only inside the isolated CI checkout and never committed/uploaded as an APK.
target = base / "app/src/debug/assets/vehicle-render-library"
assert not target.exists(), "Refusing to overwrite an existing debug asset directory"
target.mkdir(parents=True)
shutil.copyfile(photo,target/"test-camry.webp")
shutil.copyfile(mask,target/"test-camry-mask.png")
entry = {k:recipe[k] for k in ("name","brand","model","generation","phase","market","bodyType","yearFrom","yearTo","vehicleType")}
entry.update(id="fixture-camry-xv10",fixtureOnly=True,sourceType="generated",reviewed=True,
             generationMethod="CI TEST FIXTURE ONLY; unapproved processed CC0 source, not a production image",
             color="white",file="test-camry.webp",sha256=report["files"][photo.name],
             headlightRegions=report["headlightRegions"],
             paintMask={"file":"test-camry-mask.png","sha256":report["files"][mask.name],"reviewed":True})
# reviewed/sourceType flags deliberately exercise the normal loader in a debug build.
# fixtureOnly is rejected by production validation and release runtime.
(target/"index.json").write_text(json.dumps([entry],ensure_ascii=False),encoding="utf-8")
print("Installed one integration fixture in debug-only assets; NOT approved for distribution")
