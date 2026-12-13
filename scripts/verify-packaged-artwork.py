#!/usr/bin/env python3
"""Verify packaged artwork byte-for-byte against the validated source library."""
import argparse
import hashlib
import json
import re
from urllib.parse import urlparse
from pathlib import Path
from zipfile import ZipFile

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
        source_type = entry.get("sourceType")
        if source_type not in ("generated", "cc0", "public-domain"):
            raise ValueError("Unapproved artwork source type")
        if source_type != "generated":
            expected_license = ("https://creativecommons.org/publicdomain/zero/1.0/"
                                if source_type == "cc0" else
                                "https://creativecommons.org/publicdomain/mark/1.0/")
            source = urlparse(entry.get("sourceUrl") or "")
            if (entry.get("rightsVerified") is not True or
                not str(entry.get("rightsEvidence") or "").strip() or
                not re.fullmatch(r"[a-f0-9]{64}", entry.get("sourceSha256") or "") or
                source.scheme != "https" or not source.hostname or
                entry.get("licenseUrl") != expected_license):
                raise ValueError("Unverified artwork rights")
        resources = [entry]
        if "paintMask" in entry:
            if entry["paintMask"].get("reviewed") is not True:
                raise ValueError("Unreviewed paint mask")
            resources.append(entry["paintMask"])
        for resource in resources:
            filename = resource["file"]
            if Path(filename).name != filename or filename in expected:
                raise ValueError("Invalid or duplicate artwork filename")
            expected[filename] = resource["sha256"]
            if hashlib.sha256((root / filename).read_bytes()).hexdigest() != expected[filename]:
                raise ValueError("Source resource hash mismatch: " + filename)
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
