#!/usr/bin/env python3
"""Stage Commons candidates OUTSIDE APK assets. No automatic visual/legal approval."""
import argparse
import csv
import hashlib
import html
import io
import json
import re
import time
import urllib.parse
import urllib.request
import urllib.error
from pathlib import Path
from PIL import Image, ImageOps, ImageDraw
from artwork_source_hash import require_source_revision
from artwork_recipe_sources import select_recipe_rows, load_recipes
from photo_source_cache import load as load_source, save as save_source
from commons_photo_license import source_params, check_license

BASE = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser()
parser.add_argument("--input", type=Path, default=BASE/"docs/vehicle-image-candidates.tsv")
parser.add_argument("--out", type=Path, default=BASE/"artwork-review")
parser.add_argument("--recipes", type=Path, nargs="+", help="Download only exact sources required by these review recipes")
parser.add_argument("--source-cache", type=Path, help="Reuse exact original bytes; always check current source metadata")
parser.add_argument("--allow-cc-by",action="store_true",help="Review only; require author and exact CC BY 4.0 declaration")
parser.add_argument("--allow-cc-by-sa-review",action="store_true",help="Review only, no release authorization")
args = parser.parse_args()
OUT = args.out
if "assets" in OUT.resolve().parts:
    raise SystemExit("Review downloads cannot enter APK assets")
OUT.mkdir(parents=True, exist_ok=True)
UA = "MoeAvtoArtworkReview/1.1.1 (https://github.com/ant16300/moe-avto)"
Image.MAX_IMAGE_PIXELS = 40_000_000

def download(url, host, limit):
    if urllib.parse.urlparse(url).scheme != "https" or urllib.parse.urlparse(url).hostname != host:
        raise ValueError("unexpected source host")
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=40) as response:
                if urllib.parse.urlparse(response.geturl()).hostname != host:
                    raise ValueError("unexpected redirect host")
                data = response.read(limit + 1)
                if len(data) > limit:
                    raise ValueError("response exceeds size limit")
                return data
        except urllib.error.HTTPError as error:
            if error.code not in (429, 500, 502, 503, 504) or attempt == 2:
                raise
            delay = error.headers.get("Retry-After", "")
            time.sleep(min(60, int(delay)) if delay.isdigit() else 3 * (attempt + 1))
        except (urllib.error.URLError, TimeoutError):
            if attempt == 2:
                raise
            time.sleep(3 * (attempt + 1))

def plain(value):
    return html.unescape(re.sub(r"<[^>]*>", "", value)).strip()

def metadata(locator,claim):
    params = {"action":"query","format":"json","formatversion":"2",
              "prop":"imageinfo|categories","cllimit":"max","iiprop":"url|sha1|extmetadata|mime",**locator}
    url = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(params)
    page = json.loads(download(url, "commons.wikimedia.org", 2_000_000))["query"]["pages"][0]
    info = page["imageinfo"][0]
    meta = info["extmetadata"]
    def value(key):
        return plain(meta.get(key, {}).get("value", ""))
    if page.get("ns")!=6 or not page.get("title","").startswith("File:"):
        raise ValueError("Not a Commons file")
    fields=("LicenseShortName","LicenseUrl","Artist","Credit","ImageDescription","AttributionRequired","Restrictions","Copyrighted","Attribution","CopyrightNotice","Disclaimer","ObjectName")
    evidence={k:value(k) for k in fields}
    check_license(evidence,claim,args.allow_cc_by,args.allow_cc_by_sa_review)
    if claim in ("CC BY 4.0","CC BY-SA 4.0") and any("license review needed" in c.get("title","").casefold() or "copyright violations" in c.get("title","").casefold() or "deletion requests" in c.get("title","").casefold() for c in page.get("categories",[])):
        raise ValueError("Source page flagged for rights review")
    if info["mime"] not in ("image/jpeg","image/png"):
        raise ValueError("unsupported format")
    canonical="https://commons.wikimedia.org/wiki/"+urllib.parse.quote(page["title"].replace(" ","_"),safe=":")
    return info,evidence,canonical,{k:meta[k] for k in fields if k in meta}

with args.input.open(encoding="utf-8") as source:
    rows = list(csv.DictReader(source, delimiter="\t"))
if args.recipes:
    rows = select_recipe_rows(rows, load_recipes(args.recipes))
    print(f"Targeted recipe staging: {len(rows)} distinct sources", flush=True)
report, thumbs = [], []
for n, row in enumerate(rows, 1):
    if row["status"] != "candidate":
        continue
    record = dict(row, reviewed=False, rightsVerified=False)
    try:
        locator=source_params(row["source"])
        info,meta,canonical,raw_meta=metadata(locator,row["license_claim"])
        record["canonicalSource"]=canonical
        record["sourceMetadataEvidence"]=raw_meta
        pinned_sha1 = (row.get("sourceSha1") or "").strip()
        expected_sha1 = require_source_revision(info["sha1"], pinned_sha1)
        if pinned_sha1 and meta["Credit"] != "Own work":
            raise ValueError("source credit changed since discovery")
        # Revalidate metadata and source revision above even on a cache hit.
        original_url=urllib.parse.urlparse(info["url"])
        if original_url.scheme!="https" or original_url.hostname!="upload.wikimedia.org":
            raise ValueError("unexpected source host")
        data=load_source(args.source_cache,expected_sha1) if args.source_cache else None
        record["sourceCacheHit"]=data is not None
        if data is None:
            data=download(info["url"],"upload.wikimedia.org",16*1024*1024)
            if args.source_cache:save_source(args.source_cache,expected_sha1,data)
        digest = hashlib.sha1(data).hexdigest()
        if digest != expected_sha1:
            raise ValueError("source SHA-1 mismatch")
        with Image.open(io.BytesIO(data)) as original:
            image = ImageOps.exif_transpose(original).convert("RGB")
            image.thumbnail((1440, 1440))
            name = f"candidate-{n:03d}.webp"
            image.save(OUT / name, "WEBP", quality=86)
            preview = image.copy()
            preview.thumbnail((300, 180))
        record.update(status="staged_unreviewed", metadata=meta, originalUrl=info["url"],
                      sourceSha256=hashlib.sha256(data).hexdigest(), sourceSha1=digest,
                      preview=name, previewSha256=hashlib.sha256((OUT / name).read_bytes()).hexdigest())
        thumbs.append((n, preview))
        print(f"candidate-{n:03d}: staged for review", flush=True)
    except Exception as error:
        record.update(status="rejected_or_unavailable", error=str(error))
        print(f"candidate-{n:03d}: {type(error).__name__}: {error}", flush=True)
    report.append(record)
    time.sleep(1)
(OUT / "review.json").write_text(json.dumps(report, ensure_ascii=False, indent=2), encoding="utf-8")
if thumbs:
    sheet = Image.new("RGB", (960, ((len(thumbs)+2)//3)*210), "#20272b")
    draw = ImageDraw.Draw(sheet)
    for i, (n, thumb) in enumerate(thumbs):
        x, y = (i%3)*320, (i//3)*210
        sheet.paste(thumb, (x+(320-thumb.width)//2, y))
        draw.text((x+10, y+184), f"candidate-{n:03d} / NOT APPROVED", fill="white")
    sheet.save(OUT / "contact-sheet.jpg", quality=90)
    # Additional bounded pages for rapid inspection of large discovery batches.
    if len(thumbs)>12:
        for start in range(0,len(thumbs),12):
            page_thumbs=thumbs[start:start+12]
            page=Image.new("RGB",(960,((len(page_thumbs)+2)//3)*210),"#20272b")
            page_draw=ImageDraw.Draw(page)
            for i,(n,thumb) in enumerate(page_thumbs):
                x,y=(i%3)*320,(i//3)*210
                page.paste(thumb,(x+(320-thumb.width)//2,y))
                page_draw.text((x+10,y+184),f"candidate-{n:03d} / NOT APPROVED",fill="white")
            page.save(OUT/f"contact-page-{start//12+1:02d}.jpg",quality=90)
print(f"Staged {len(thumbs)} of {len(report)} candidates; none approved for APK.")
if not thumbs:
    raise SystemExit("No usable candidate files retrieved")
if args.recipes and len(thumbs) != len(rows):
    raise SystemExit("Required recipe source unavailable; inspect review.json")
