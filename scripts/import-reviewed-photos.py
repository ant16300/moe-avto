#!/usr/bin/env python3
"""Import only visually reviewed additions from the immutable staging archive."""
import hashlib
import json
import pathlib
import sys
import zipfile

ROOT=pathlib.Path(__file__).resolve().parents[1]
OUT=ROOT/"app/src/main/assets/vehicle-photo-library"
archive=pathlib.Path(sys.argv[1])
expected="9db834884bde7f5bfa1a7a476ae09b30a4b2ffafc95da57fcdeef0f380bff987"
assert hashlib.sha256(archive.read_bytes()).hexdigest()==expected
review=json.loads((ROOT/"scripts/reviewed-new-photos.json").read_text())
entries=json.loads((OUT/"index.json").read_text())
coverage=json.loads((OUT/"coverage.json").read_text())
ids={e["id"] for e in entries}
added=[]
with zipfile.ZipFile(archive) as z:
    for source in json.loads(z.read("index.json")):
        if source["id"] not in review:continue
        r=review[source["id"]]
        blob=z.read(source["file"])
        assert hashlib.sha256(blob).hexdigest()==r["sha256"]
        assert source["id"] not in ids
        assert all(0<=l<rr<=1 and 0<=t<b<=1 for l,t,rr,b in r["headlightRegions"])
        assert len(blob)<=160*1024
        file=source["id"]+".webp"
        (OUT/file).write_bytes(blob)
        entry={k:source[k] for k in ("id","brand","title","author","license","source")}
        entry.update(name=r["name"],file=file,licenseUrl=source["licenseUrl"].replace("http:","https:",1),
                     changes="Уменьшение размера и кодирование WebP; визуальный эффект фар.",
                     headlightRegions=r["headlightRegions"])
        entries.append(entry)
        ids.add(entry["id"])
        added.append(entry["id"])
assert set(added)==set(review)
entries.sort(key=lambda e:(e["brand"].casefold(),e["name"].casefold(),e["id"]))
coverage.update(photos=len(entries),brands=len({e["brand"] for e in entries}),
                photoBytes=sum((OUT/e["file"]).stat().st_size for e in entries),
                curatedMasks=[e["id"] for e in entries if e.get("headlightRegions")])
coverage["unreviewedPhotos"]=len(entries)-len(coverage["curatedMasks"])
assert coverage["photoBytes"]<=48*1024*1024
(OUT/"index.json").write_text(json.dumps(entries,ensure_ascii=False,separators=(",",":")),encoding="utf-8")
(OUT/"coverage.json").write_text(json.dumps(coverage,ensure_ascii=False,indent=2),encoding="utf-8")
print("Imported",len(added),"reviewed new photos;",coverage["photos"],"total.")
