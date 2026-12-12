#!/usr/bin/env python3
"""Import only explicitly reviewed checksum-bound candidates from the second staging archive."""
import hashlib
import json
import pathlib
import re
import sys
import zipfile

ROOT=pathlib.Path(__file__).resolve().parents[1]
OUT=ROOT/"app/src/main/assets/vehicle-photo-library"
archive=pathlib.Path(sys.argv[1])
expected="e8a96ef2edf927c33d4f86ecf54d75558b9751e5a633884942bf32ecf222cbd5"
assert hashlib.sha256(archive.read_bytes()).hexdigest()==expected
review=json.loads((ROOT/"scripts/reviewed-expanded-photos.json").read_text())
for id,r in review.items():
    if not re.fullmatch(r"[0-9a-f]{64}",r.get("sha256","")):
        raise ValueError(f"{id}: malformed SHA-256 in reviewed photo manifest")
entries=json.loads((OUT/"index.json").read_text())
coverage=json.loads((OUT/"coverage.json").read_text())
ids={e["id"] for e in entries}
added=[]
with zipfile.ZipFile(archive) as z:
    sources=json.loads(z.read("index.json"))
    for id,r in review.items():
        matches=[e for e in sources if e["id"]==id and e.get("sha256")==r["sha256"]]
        if len(matches)!=1:
            raise ValueError(f"{id}: expected exactly one archived photo with reviewed digest, found {len(matches)}")
    for source in sources:
        r=review.get(source["id"])
        if not r or source.get("sha256")!=r["sha256"]:continue
        blob=z.read(source["file"])
        assert hashlib.sha256(blob).hexdigest()==r["sha256"]
        assert source["id"] not in ids
        assert all(0<=l<rr<=1 and 0<=t<b<=1 and rr-l>=.008 and b-t>=.008 for l,t,rr,b in r["headlightRegions"])
        assert len(blob)<=160*1024
        file=source["id"]+".webp"
        (OUT/file).write_bytes(blob)
        entry={k:source[k] for k in ("id","brand","title","author","license","source")}
        entry.update(name=r["name"],year=r["year"],file=file,licenseUrl=source["licenseUrl"].replace("http:","https:",1),
                     changes="Уменьшение размера и кодирование WebP; визуальный эффект фар.",
                     headlightRegions=r["headlightRegions"])
        entries.append(entry)
        ids.add(entry["id"])
        added.append(entry["id"])
if set(added)!=set(review):
    raise ValueError(f"Unimported reviewed photos: {sorted(set(review)-set(added))}")
entries.sort(key=lambda e:(e["brand"].casefold(),e["name"].casefold(),e["id"]))
coverage.update(photos=len(entries),brands=len({e["brand"] for e in entries}),
                photoBytes=sum((OUT/e["file"]).stat().st_size for e in entries),
                curatedMasks=[e["id"] for e in entries if e.get("headlightRegions")])
coverage["unreviewedPhotos"]=len(entries)-len(coverage["curatedMasks"])
assert coverage["photoBytes"]<=48*1024*1024
(OUT/"index.json").write_text(json.dumps(entries,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
(OUT/"coverage.json").write_text(json.dumps(coverage,ensure_ascii=False,indent=2),encoding="utf-8")
print("Imported",len(added),"reviewed expanded photos;",coverage["photos"],"total.")
