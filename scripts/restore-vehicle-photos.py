#!/usr/bin/env python3
"""Restore a byte-pinned, previously built offline photo archive; add reviewed masks."""
import hashlib
import json
import pathlib
import re
import shutil
import sys
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
OUT = ROOT / "app/src/main/assets/vehicle-photo-library"
EXPECTED = "33622015335f0f498dcd3c86ceef4ca62e3974f2239f9d06cdfabad248859a89"
archive = pathlib.Path(sys.argv[1])
if hashlib.sha256(archive.read_bytes()).hexdigest() != EXPECTED:
    raise SystemExit("Pinned photo archive checksum mismatch")
extra = json.loads((ROOT / "scripts/additional-reviewed-headlights.json").read_text())
tmp = OUT.with_name(OUT.name + ".tmp")
if tmp.exists():
    shutil.rmtree(tmp)
tmp.mkdir(parents=True)
with zipfile.ZipFile(archive) as z:
    names = z.namelist()
    assert len(names) == len(set(names))
    assert all(re.fullmatch(r"[A-Za-z0-9_-]+\.webp|index\.json|coverage\.json", n) for n in names)
    assert sum(i.file_size for i in z.infolist()) < 55 * 1024 * 1024
    z.extractall(tmp)
entries = json.loads((tmp / "index.json").read_text())
coverage = json.loads((tmp / "coverage.json").read_text())
assert len(entries) == coverage["photos"] == 2071
assert len({e["id"] for e in entries}) == len(entries)
seen = set()
for e in entries:
    path = tmp / e["file"]
    assert path.is_file() and path.stat().st_size <= 160 * 1024
    if e["id"] in extra:
        mask = extra[e["id"]]
        assert hashlib.sha256(path.read_bytes()).hexdigest() == mask["sha256"]
        assert all(0 <= l < r <= 1 and 0 <= t < b <= 1
                   for l, t, r, b in mask["headlightRegions"])
        e["headlightRegions"] = mask["headlightRegions"]
        seen.add(e["id"])
assert seen == set(extra)
coverage["curatedMasks"] = [e["id"] for e in entries if e.get("headlightRegions")]
assert len(coverage["curatedMasks"]) == 99
coverage["archiveSha256"] = EXPECTED
coverage["unreviewedPhotos"] = len(entries) - len(coverage["curatedMasks"])
coverage["note"] = "Source metadata is not proof of exact generation. Only curatedMasks have reviewed lamp rectangles."
(tmp / "index.json").write_text(json.dumps(entries, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
(tmp / "coverage.json").write_text(json.dumps(coverage, ensure_ascii=False, indent=2), encoding="utf-8")
if OUT.exists():
    shutil.rmtree(OUT)
tmp.rename(OUT)
print(f"Restored {len(entries)} licensed candidates; {len(coverage['curatedMasks'])} reviewed lamp layouts.")
