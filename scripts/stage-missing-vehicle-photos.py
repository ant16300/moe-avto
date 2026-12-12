#!/usr/bin/env python3
"""Stage individually licensed car photo candidates. Never silently add them to the shipping catalog."""
import argparse
import hashlib
import io
import json
import pathlib
import re
import time
import urllib.parse
import urllib.request
from urllib.error import HTTPError, URLError
from PIL import Image, ImageOps, ImageDraw

UA="MoeAvtoCatalogPreparation/1.1.1 (https://github.com/ant16300/moe-avto; offline photo catalog)"
p=argparse.ArgumentParser()
p.add_argument("--candidates",type=pathlib.Path,required=True)
p.add_argument("--out",type=pathlib.Path,required=True)
p.add_argument("--limit",type=int,default=142)
a=p.parse_args()
a.out.mkdir(parents=True,exist_ok=True)
entries=json.loads(a.candidates.read_text(encoding="utf-8"))
accepted=[]
errors=[]
skipped=[]
sources=set()
Image.MAX_IMAGE_PIXELS=25_000_000
def trusted_image_url(url):
    parsed=urllib.parse.urlsplit(url or "")
    return parsed.scheme=="https" and parsed.netloc in ("upload.wikimedia.org","thumb.wikimedia.org") and parsed.path.startswith("/wikipedia/")

def eligible(e):
    return (re.fullmatch(r"Q[0-9]+",e.get("id","")) and
            re.fullmatch(r"CC BY(?:-SA)? (?:2\.0|2\.5|3\.0|4\.0)",e.get("license","")) and
            re.fullmatch(r"https?://creativecommons\.org/licenses/(?:by|by-sa)/(?:2\.0|2\.5|3\.0|4\.0)/?",e.get("licenseUrl","")) and
            bool(e.get("author")) and
            trusted_image_url(e.get("thumbnail")) and
            urllib.parse.urlsplit(e.get("source") or "").netloc=="commons.wikimedia.org")
def persist():
    (a.out/"index.json").write_text(json.dumps(accepted,ensure_ascii=False,indent=2),encoding="utf-8")
    (a.out/"errors.json").write_text(json.dumps(errors,ensure_ascii=False,indent=2),encoding="utf-8")
    (a.out/"skipped.json").write_text(json.dumps(skipped,ensure_ascii=False,indent=2),encoding="utf-8")
for e in entries[:a.limit]:
    if not eligible(e) or e["source"] in sources:
        skipped.append({"id":e.get("id"),"title":e.get("title"),"reason":"invalid metadata or duplicate source","thumbnailHost":urllib.parse.urlsplit(e.get("thumbnail") or "").netloc})
        continue
    sources.add(e["source"])
    try:
        req=urllib.request.Request(e["thumbnail"],headers={"User-Agent":UA})
        with urllib.request.urlopen(req,timeout=40) as response:
            if not trusted_image_url(response.geturl()):
                raise ValueError("Unexpected image host")
            data=response.read(5*1024*1024+1)
        if len(data)>5*1024*1024:
            raise ValueError("Image too large")
        with Image.open(io.BytesIO(data)) as original:
            im=ImageOps.exif_transpose(original).convert("RGB")
            im.thumbnail((640,640))
            if min(im.size)<90:
                raise ValueError("Image too small")
            buffer=io.BytesIO()
            im.save(buffer,format="WEBP",quality=82,method=4)
        blob=buffer.getvalue()
        if len(blob)>160*1024:
            raise ValueError("Compressed candidate exceeds size budget")
        digest=hashlib.sha256(blob).hexdigest()
        file=f"{e['id']}-{digest[:12]}.webp"
        (a.out/file).write_bytes(blob)
        accepted.append(dict(e,file=file,name=e["brand"]+" "+e["model"],sha256=digest,
            changes="Reduced size and converted to WebP; candidate for review.",review="pending visual identity and headlight review"))
    except HTTPError as exc:
        errors.append({"title":e["title"],"error":str(exc)})
        if exc.code in (429,503):
            persist()
            print("Download service rate limit reached. Retaining staged candidates; stopping.")
            break
    except (ValueError,OSError,URLError) as exc:
        errors.append({"title":e["title"],"error":str(exc)})
    persist()
    time.sleep(2)
persist()
for offset in range(0,len(accepted),24):
    sheet=Image.new("RGB",(1200,840),"white")
    d=ImageDraw.Draw(sheet)
    for i,e in enumerate(accepted[offset:offset+24]):
        with Image.open(a.out/e["file"]) as im:
            im.thumbnail((190,145))
            x=(i%6)*200;y=(i//6)*210
            sheet.paste(im,(x,y))
        d.text((x+3,y+150),e["id"],fill="black")
        d.text((x+3,y+166),e["name"][:26],fill="black")
    sheet.save(a.out/f"review-{offset//24:03d}.jpg",quality=88)
print(json.dumps({"licensedPhotosStaged":len(accepted),"errors":len(errors),"skipped":len(skipped),"includedInRelease":0}))
