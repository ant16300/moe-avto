#!/usr/bin/env python3
"""Verify packaged artwork byte-for-byte against the validated source library."""
import argparse
import hashlib
import json
import re
from urllib.parse import urlparse
from pathlib import Path
from zipfile import ZipFile
from artwork_pair_checks import check_pairs
from artwork_rights import check_rights

PREFIX = "assets/vehicle-render-library/"
LEGACY = ("assets/vehicle-photo-seed/", "assets/vehicle-photo-library/")

def verify(apk, root, allow_empty=False):
    index = (root / "index.json").read_bytes()
    entries = json.loads(index)
    if not isinstance(entries, list) or (not entries and not allow_empty):
        raise ValueError("No approved artwork for release")
    expected = {"index.json": hashlib.sha256(index).hexdigest()}
    for entry in entries:
        if entry.get("fixtureOnly"):
            raise ValueError("Debug fixture in production artwork")
        if entry.get("reviewed") is not True:
            raise ValueError("Unreviewed artwork")
        check_rights(entry)
        resources = [entry]
        if "paintMask" in entry:
            raise ValueError("Paint masks forbidden in independent photo catalog")
        for resource in resources:
            filename = resource["file"]
            if Path(filename).name != filename or filename in expected:
                raise ValueError("Invalid or duplicate artwork filename")
            expected[filename] = resource["sha256"]
            if hashlib.sha256((root / filename).read_bytes()).hexdigest() != expected[filename]:
                raise ValueError("Source resource hash mismatch: " + filename)
    check_pairs(entries)
    with ZipFile(apk) as archive:
        names = archive.namelist()
        if any(name.startswith(LEGACY) for name in names):
            raise ValueError("Legacy artwork is packaged")
        artwork = [name for name in names if name.startswith(PREFIX) and not name.endswith("/")]
        if len(artwork) != len(set(artwork)):
            raise ValueError("Duplicate packaged artwork")
        if set(artwork) != {PREFIX + name for name in expected}:
            raise ValueError("Unexpected or missing packaged artwork")
        for filename, digest in expected.items():
            if hashlib.sha256(archive.read(PREFIX + filename)).hexdigest() != digest:
                raise ValueError("Packaged resource hash mismatch: " + filename)
    return len(entries)

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk", type=Path)
    parser.add_argument("--allow-empty", action="store_true", help="Debug only")
    args = parser.parse_args()
    root = Path(__file__).resolve().parents[1] / "app/src/main/assets/vehicle-render-library"
    count = verify(args.apk, root, args.allow_empty)
    print(f"Verified packaged artwork: {count} reviewed entries")
