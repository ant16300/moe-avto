#!/usr/bin/env python3
"""Stage Commons candidates OUTSIDE APK assets. No automatic visual/legal approval."""
import csv
import hashlib
import html
import io
import json
import re
import time
import urllib.parse
import urllib.request
from pathlib import Path
from PIL import Image, ImageOps, ImageDraw

BASE = Path(__file__).resolve().parents[1]
OUT = BASE / "artwork-review"
OUT.mkdir(exist_ok=True)
UA = "MoeAvtoArtworkReview/1.1.1 (https://github.com/ant16300/moe-avto)"
Image.MAX_IMAGE_PIXELS = 40_000_000

def download(url, host, limit):
    if urllib.parse.urlparse(url).scheme != "https" or urllib.parse.urlparse(url).hostname != host:
        raise ValueError("unexpected source host")
    request = urllib.request.Request(url, headers={"User-Agent": UA})
    with urllib.request.urlopen(request, timeout=40) as response:
        if urllib.parse.urlparse(response.geturl()).hostname != host:
            raise ValueError("unexpected redirect host")
        data = response.read(limit + 1)
        if len(data) > limit:
            raise ValueError("response exceeds size limit")
        return data

def plain(value):
    return html.unescape(re.sub(r"<[^>]*>", "", value)).strip()

def metadata(title):
    params = {"action":"query","format":"json","formatversion":"2",
              "titles":title,"prop":"imageinfo","iiprop":"url|sha1|extmetadata|mime"}
    url = "https://commons.wikimedia.org/w/api.php?" + urllib.parse.urlencode(params)
    page = json.loads(download(url, "commons.wikimedia.org", 2_000_000))["query"]["pages"][0]
    info = page["imageinfo"][0]
    meta = info["extmetadata"]
    def value(key):
        return plain(meta.get(key, {}).get("value", ""))
    if value("LicenseShortName").upper() != "CC0":
        raise ValueError("individual file is not CC0")
    license_url = value("LicenseUrl").replace("http://", "https://").rstrip("/")
    if license_url != "https://creativecommons.org/publicdomain/zero/1.0":
        raise ValueError("license URL mismatch")
    if value("AttributionRequired").lower() != "false":
        raise ValueError("attribution condition not confirmed")
    if not value("Artist"):
        raise ValueError("uploader/author metadata missing")
    if info["mime"] not in ("image/jpeg", "image/png"):
        raise ValueError("unsupported format")
    return info, {k: value(k) for k in ("LicenseShortName", "LicenseUrl", "Artist", "Credit", "ImageDescription", "AttributionRequired", "Restrictions")}

rows = list(csv.DictReader((BASE / "docs/vehicle-image-candidates.tsv").open(encoding="utf-8"), delimiter="\t"))
report, thumbs = [], []
for n, row in enumerate(rows, 1):
    if row["status"] != "candidate":
        continue
    record = dict(row, reviewed=False, rightsVerified=False)
    try:
        page_url = urllib.parse.urlparse(row["source"])
        if page_url.hostname != "commons.wikimedia.org" or not page_url.path.startswith("/wiki/File:"):
            raise ValueError("unsupported candidate URL")
        title = urllib.parse.unquote(page_url.path.removeprefix("/wiki/"))
        info, meta = metadata(title)
        data = download(info["url"], "upload.wikimedia.org", 16 * 1024 * 1024)
        digest = hashlib.sha1(data).hexdigest()
        if digest != info["sha1"].lower():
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
    except Exception as error:
        record.update(status="rejected_or_unavailable", error=str(error))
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
print(f"Staged {len(thumbs)} of {len(report)} candidates; none approved for APK.")
if not thumbs:
    raise SystemExit("No usable candidate files retrieved")
