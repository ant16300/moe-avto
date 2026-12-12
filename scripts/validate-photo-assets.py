#!/usr/bin/env python3
"""Check all bundled images, credit metadata, bounds and manifest counts before packaging."""
import collections
import json
import math
import pathlib
import re
from PIL import Image

root=pathlib.Path("app/src/main/assets")
Image.MAX_IMAGE_PIXELS=1440*1440
ids=set()
total=0
bytes_total=0
for folder in ("vehicle-photo-seed","vehicle-photo-library"):
    directory=root/folder
    entries=json.loads((directory/"index.json").read_text(encoding="utf-8"))
    seen=set()
    files=set()
    reviewed=[]
    for e in entries:
        assert all(isinstance(e.get(k),str) and e[k].strip() for k in ("id","file","name","brand","author","source","license","licenseUrl")),e
        assert e["id"] not in seen,e["id"]
        seen.add(e["id"])
        assert re.fullmatch(r"[A-Za-z0-9_-]+\.(webp|jpg)",e["file"]),e["file"]
        assert e["file"] not in files,e["file"]
        files.add(e["file"])
        assert e["source"].startswith("https://commons.wikimedia.org/wiki/File:"),e["id"]
        assert e["licenseUrl"].startswith("https://creativecommons.org/"),e["id"]
        assert re.fullmatch(r"CC BY(?:-SA)? (?:2\.0|2\.5|3\.0|4\.0)|CC0 1\.0",e["license"]),e["id"]
        path=directory/e["file"]
        assert path.stat().st_size<=160*1024,e["id"]
        with Image.open(path) as image:
            assert image.format in ("WEBP","JPEG") and 0<image.width<=1440 and 0<image.height<=1440,e["id"]
            assert getattr(image,"n_frames",1)==1,e["id"]
            image.load()
        regions=e.get("headlightRegions",[])
        assert isinstance(regions,list) and len(regions)<=6,e["id"]
        for region in regions:
            assert len(region)==4 and all(isinstance(n,(float,int)) and math.isfinite(n) for n in region),e["id"]
            l,t,r,b=region
            assert 0<=l<r<=1 and 0<=t<b<=1 and r-l>=.008 and b-t>=.008,e["id"]
        if regions:reviewed.append(e["id"])
        total+=1
        bytes_total+=path.stat().st_size
        ids.add(e["id"])
    assert files=={p.name for p in directory.iterdir() if p.suffix.lower() in (".webp",".jpg")},folder
    if folder.endswith("library"):
        coverage=json.loads((directory/"coverage.json").read_text(encoding="utf-8"))
        assert coverage["photos"]==len(entries)
        assert set(coverage["curatedMasks"])==set(reviewed)
        assert coverage["unreviewedPhotos"]==len(entries)-len(reviewed)
    print(folder,len(entries),"images,",len(reviewed),"with lamp layouts")
assert bytes_total<=49*1024*1024,"Photo asset budget exceeded"
print(json.dumps({"decodedFiles":total,"uniqueIds":len(ids),"photoBytes":bytes_total}))
