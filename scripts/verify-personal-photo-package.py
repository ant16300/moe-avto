#!/usr/bin/env python3
"""Verify absence of stock photo assets in personal-photo-only builds."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

PREFIX = "assets/vehicle-render-library/"
INDEX = PREFIX + "index.json"
FORBIDDEN = ("assets/vehicle-photo-seed/", "assets/vehicle-photo-library/",
             "assets/legacy-photo/")

def verify_source(assets):
    for prefix in FORBIDDEN:
        if (assets / prefix.removeprefix("assets/")).exists():
            raise ValueError("Forbidden photo source: " + prefix)
    root = assets / "vehicle-render-library"
    if not root.is_dir():
        raise ValueError("Expected compatibility index directory")
    if set(p.name for p in root.iterdir()) != {"index.json"}:
        raise ValueError("Stock photo source must contain only an empty compatibility index")
    if json.loads((root / "index.json").read_text(encoding="utf-8")) != []:
        raise ValueError("Stock photo index must be empty")

def verify_apk(apk):
    with ZipFile(apk) as archive:
        names = archive.namelist()
        if any(name.startswith(FORBIDDEN) for name in names):
            raise ValueError("Stock or test-only photos in APK")
        photo_entries = [name for name in names if name.startswith(PREFIX)
                         and not name.endswith("/")]
        if photo_entries != [INDEX]:
            raise ValueError("APK must contain only the empty stock compatibility index")
        if json.loads(archive.read(INDEX)) != []:
            raise ValueError("Packaged stock photo index must be empty")

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path, nargs="?")
    args = parser.parse_args()
    verify_source(Path(__file__).resolve().parents[1] / "app/src/main/assets")
    if args.apk:
        verify_apk(args.apk)
    print("Personal-photo-only package policy verified")
