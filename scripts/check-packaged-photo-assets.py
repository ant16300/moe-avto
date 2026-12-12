#!/usr/bin/env python3
"""Check that the APK includes exactly the already validated assets and report runtime-visible coverage."""
import argparse
import hashlib
import json
import pathlib
import zipfile

def check(apk, assets):
    folders=("vehicle-photo-seed","vehicle-photo-library")
    expected={"assets/vehicle-catalog.tsv":assets/"vehicle-catalog.tsv"}
    for folder in folders:
        root=assets/folder
        for file in root.iterdir():
            if file.is_file():
                expected[f"assets/{folder}/{file.name}"]=file
    with zipfile.ZipFile(apk) as archive:
        names=archive.namelist()
        if len(set(names))!=len(names):
            raise ValueError("Duplicate APK paths")
        actual={n for n in names if not n.endswith("/") and
                (n=="assets/vehicle-catalog.tsv" or any(n.startswith(f"assets/{f}/") for f in folders))}
        if actual!=set(expected):
            raise ValueError(f"Missing packaged assets: {sorted(set(expected)-actual)}; unexpected: {sorted(actual-set(expected))}")
        for name,path in sorted(expected.items()):
            if archive.read(name)!=path.read_bytes():
                raise ValueError(f"Packaged asset differs from validated source: {name}")
        effective={}
        duplicates=[]
        raw_photos=raw_reviewed=photo_bytes=0
        for folder in folders:
            prefix=f"assets/{folder}/"
            entries=json.loads(archive.read(prefix+"index.json"))
            for entry in entries:
                raw_photos+=1
                raw_reviewed+=bool(entry.get("headlightRegions"))
                photo_bytes+=archive.getinfo(prefix+entry["file"]).file_size
                if entry["id"] in effective:
                    primary=effective[entry["id"]]
                    if (primary["name"],primary["brand"])!=(entry["name"],entry["brand"]):
                        raise ValueError("Conflicting model metadata for duplicate ID: "+entry["id"])
                    if entry.get("headlightRegions") and not primary.get("headlightRegions"):
                        raise ValueError("Reviewed headlight layout shadowed by unreviewed duplicate: "+entry["id"])
                    duplicates.append(entry["id"])
                else:
                    effective[entry["id"]]=entry
        return {"apkSha256":hashlib.sha256(apk.read_bytes()).hexdigest(),
                "apkBytes":apk.stat().st_size,"packagedPhotoFiles":raw_photos,
                "packagedReviewedFiles":raw_reviewed,"uniquePhotoIds":len(effective),
                "effectiveReviewedIds":sum(bool(e.get("headlightRegions")) for e in effective.values()),
                "duplicateIds":sorted(duplicates),"photoBytes":photo_bytes}

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("apk",type=pathlib.Path)
    p.add_argument("--assets",type=pathlib.Path,default=pathlib.Path("app/src/main/assets"))
    p.add_argument("--report",type=pathlib.Path,default=pathlib.Path("packaged-photo-assets.json"))
    a=p.parse_args()
    report=check(a.apk,a.assets)
    a.report.write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(report))
