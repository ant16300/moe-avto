#!/usr/bin/env python3
"""Install unapproved rendered samples ONLY into an ephemeral debug test build."""
import hashlib
import json
import shutil
from pathlib import Path
from PIL import Image
from artwork_mask_checks import check_paint_mask

base = Path(__file__).resolve().parents[1]
staged = base / "artwork-review"
cases = (
    ("camry-xv10-us", "camry-xv10"),
    ("granta-drive-active", "granta-drive-active"),
    ("vesta-2022-sedan", "vesta-2022"),
    ("lada-2110-2002", "lada-2110"),
    ("kia-k5-2021", "kia-k5"),
    ("lada-2114-2007", "lada-2114"),
    ("nissan-juke-f15-16gt", "nissan-juke-f15"),
)
target = base / "app/src/debug/assets/vehicle-render-library"
assert not target.exists(), "Refusing to overwrite an existing debug asset directory"
entries = []
copies = []
for recipe_name, key in cases:
    recipe = json.loads((base / "docs/artwork-recipes" / (recipe_name + ".json")).read_text(encoding="utf-8"))
    rendered = staged / "rendered" / key
    report = json.loads((rendered / "review.json").read_text(encoding="utf-8"))
    assert report["id"] == recipe["id"] and report["sourceSha256"] == recipe["sourceSha256"]
    assert report["reviewed"] is False and report["rightsVerified"] is False
    photo = rendered / "white.webp"
    mask = rendered / "paint-mask.png"
    for resource in (photo, mask):
        assert hashlib.sha256(resource.read_bytes()).hexdigest() == report["files"][resource.name]
    assert 0 < photo.stat().st_size <= 360*1024 and 0 < mask.stat().st_size <= 192*1024
    with Image.open(photo) as image, Image.open(mask) as paint:
        assert max(image.size) <= 1440
        check_paint_mask(paint, image.size, report["headlightRegions"])
    photo_name = "test-" + key + ".webp"
    mask_name = "test-" + key + "-mask.png"
    entry = {k: recipe[k] for k in ("name","brand","model","generation","phase","market","bodyType","yearFrom","yearTo","vehicleType")}
    # Placeholder metadata is valid only for this debug fixture, not evidence of a variant.
    for field in ("generation", "phase", "market"):
        if not entry[field].strip():
            entry[field] = "Тестовый вариант"
    entry.update(id="fixture-"+key, fixtureOnly=True, sourceType="generated", reviewed=True,
                 generationMethod="CI TEST FIXTURE ONLY; unapproved processed CC0 source, not a production image",
                 color="white", file=photo_name, sha256=report["files"][photo.name],
                 headlightRegions=report["headlightRegions"],
                 paintMask={"file":mask_name,"sha256":report["files"][mask.name],"reviewed":True})
    entries.append(entry)
    copies.extend(((photo, photo_name), (mask, mask_name)))
# No production assets are modified. Validate every fixture before copying.
target.mkdir(parents=True)
for resource, filename in copies:
    shutil.copyfile(resource, target / filename)
(target/"index.json").write_text(json.dumps(entries,ensure_ascii=False),encoding="utf-8")
print(f"Installed {len(entries)} integration fixtures in debug-only assets; NOT approved for distribution")
