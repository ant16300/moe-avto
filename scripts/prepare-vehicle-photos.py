#!/usr/bin/env python3
"""Validate reviewed generated, CC0 and documented public-domain vehicle images."""
import argparse
import hashlib
import json
import re
from urllib.parse import urlparse
from datetime import date
from pathlib import Path
from PIL import Image
from artwork_mask_checks import check_paint_mask, check_release_cutout

parser = argparse.ArgumentParser()
parser.add_argument("--allow-empty", action="store_true", help="Debug checks only; release remains blocked")
args = parser.parse_args()
assets = Path(__file__).resolve().parents[1] / "app/src/main/assets"
for name in ("vehicle-photo-seed", "vehicle-photo-library"):
    if (assets / name).exists():
        raise SystemExit("Legacy photo resources forbidden: " + name)
root = assets / "vehicle-render-library"
entries = json.loads((root / "index.json").read_text(encoding="utf-8"))
if not entries and not args.allow_empty:
    raise SystemExit("Release blocked: reviewed generated vehicle images not yet supplied")
ids = set()
files = set()
for e in entries:
    assert not e.get("fixtureOnly"), "Integration fixtures are forbidden in production assets"
    assert e["sourceType"] in ("generated", "cc0", "public-domain") and e["reviewed"] is True
    if e["sourceType"] != "generated":
        assert e["rightsVerified"] is True
        assert isinstance(e["rightsEvidence"], str) and e["rightsEvidence"].strip()
        assert re.fullmatch(r"[a-f0-9]{64}", e["sourceSha256"])
        source = urlparse(e["sourceUrl"])
        assert source.scheme == "https" and source.hostname
        expected = "zero" if e["sourceType"] == "cc0" else "mark"
        assert e["licenseUrl"] == f"https://creativecommons.org/publicdomain/{expected}/1.0/"
    assert e["id"] and e["brand"] and e["name"] and e["generationMethod"]
    assert e["color"] == "white"
    assert all(isinstance(e[k], str) and e[k].strip() for k in ("model", "generation", "phase", "market"))
    assert type(e["yearFrom"]) is int and type(e["yearTo"]) is int
    assert 1886 <= e["yearFrom"] <= e["yearTo"] <= date.today().year + 1
    assert e["bodyType"] in ("Седан","Хэтчбек","Лифтбек","Универсал","Купе","Кабриолет","Кроссовер","Внедорожник","Минивэн","Пикап","Фургон","Грузовик","Автобус","Мотоцикл","Прицеп","Другой")
    assert e["vehicleType"] in ("passenger","lightCommercial","commercial","motorcycle","trailer")
    assert all(isinstance(alias, str) and alias.strip() for alias in e.get("modelAliases", []))
    assert e["id"] not in ids and e["file"] not in files
    ids.add(e["id"])
    files.add(e["file"])
    p = root / e["file"]
    assert p.parent == root and re.fullmatch(r"[A-Za-z0-9_-]+\.webp", p.name)
    assert hashlib.sha256(p.read_bytes()).hexdigest() == e["sha256"]
    assert 0 < p.stat().st_size <= 360 * 1024
    with Image.open(p) as im:
        assert im.width <= 1440 and im.height <= 1440
        dimensions = im.size
        im.verify()
    assert "paintMask" in e, "Release artwork requires reviewed paint mask"
    if "paintMask" in e:
        mask = e["paintMask"]
        assert mask["reviewed"] is True
        assert re.fullmatch(r"[A-Za-z0-9_-]+\.png", mask["file"])
        assert mask["file"] not in files
        files.add(mask["file"])
        mp = root / mask["file"]
        assert 0 < mp.stat().st_size <= 192 * 1024
        assert hashlib.sha256(mp.read_bytes()).hexdigest() == mask["sha256"]
        with Image.open(p) as photo, Image.open(mp) as im:
            check_release_cutout(photo, im, e["headlightRegions"], e["vehicleType"])
    assert 1 <= len(e["headlightRegions"]) <= 6
    for l,t,r,b in e["headlightRegions"]:
        assert 0 <= l < r <= 1 and 0 <= t < b <= 1
        assert r-l >= .008 and b-t >= .008
assert set(p.name for p in root.iterdir() if p.suffix in (".webp", ".jpg", ".jpeg", ".png")) == files
print("Reviewed permitted images:", len(entries))
