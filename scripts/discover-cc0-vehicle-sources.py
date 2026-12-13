#!/usr/bin/env python3
"""Discover CC0 source candidates via Commons search. No downloads or automatic approval."""
import argparse
import csv
import html
import json
import re
import time
import urllib.parse
import urllib.request
import urllib.error
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
UA = "MoeAvtoArtworkReview/1.1.1 (https://github.com/ant16300/moe-avto)"
API = "https://commons.wikimedia.org/w/api.php"

def text(meta, name):
    return html.unescape(re.sub(r"<[^>]*>", "", str(meta.get(name,{}).get("value","")))).strip()

def eligible(info):
    meta=info.get("extmetadata",{})
    license_url=urllib.parse.urlparse(text(meta,"LicenseUrl"))
    return (text(meta,"LicenseShortName").upper() in ("CC0","CC0 1.0")
        and license_url.scheme in ("https","http")
        and license_url.hostname=="creativecommons.org"
        and re.fullmatch(r"/publicdomain/zero/1\.0(?:/deed(?:\.[a-zA-Z-]+)?|/legalcode(?:\.[a-zA-Z-]+)?)?/?",license_url.path)
        and text(meta,"AttributionRequired").lower()=="false"
        and bool(text(meta,"Artist"))
        and info.get("mime") in ("image/jpeg","image/png"))

def query(brand,model,front=False):
    # Search results are only candidates; filenames are not proof of identity.
    params={"action":"query","format":"json","formatversion":"2","generator":"search",
            "gsrnamespace":"6","gsrlimit":"30","gsrsearch":f'"{brand} {model}" filetype:bitmap'+(" front" if front else ""),
            "prop":"imageinfo","iiprop":"url|sha1|extmetadata|mime",
            "iiextmetadatafilter":"LicenseShortName|LicenseUrl|AttributionRequired|Artist|Credit|ImageDescription|Restrictions"}
    req=urllib.request.Request(API+"?"+urllib.parse.urlencode(params),headers={"User-Agent":UA})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(req,timeout=45) as response:
                if urllib.parse.urlparse(response.geturl()).hostname!="commons.wikimedia.org":
                    raise ValueError("Unexpected response host")
                data=response.read(12*1024*1024+1)
                if len(data)>12*1024*1024:
                    raise ValueError("Response too large")
                result=json.loads(data)
                if "error" in result:
                    raise ValueError(str(result["error"]))
                return result.get("query",{}).get("pages",[])
        except urllib.error.HTTPError as error:
            if attempt==2 or error.code not in (429,500,502,503,504):
                raise
            delay=error.headers.get("Retry-After","")
            time.sleep(min(60,int(delay)) if delay.isdigit() else 5*(attempt+1))
        except (urllib.error.URLError,TimeoutError):
            if attempt==2:
                raise
            time.sleep(5*(attempt+1))

if __name__=="__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("--input",type=Path,default=BASE/"docs/artwork-discovery-priority.tsv")
    parser.add_argument("--out",type=Path,default=BASE/"artwork-discovery")
    parser.add_argument("--offset",type=int,default=0)
    parser.add_argument("--limit",type=int,default=18)
    args=parser.parse_args()
    if args.offset<0 or not 1<=args.limit<=40:
        parser.error("Use a batch of 1–40 queries with nonnegative offset")
    with args.input.open(encoding="utf-8") as source:
        rows=list(csv.DictReader(source,delimiter="\t"))[args.offset:args.offset+args.limit]
    if not rows:
        parser.error("Query offset is outside the priority list")
    args.out.mkdir(parents=True,exist_ok=True)
    results, errors, seen = [], [], set()
    for row in rows:
        brand,model=row["brand"].strip(),row["model"].strip()
        if not brand or not model:
            continue
        try:
            pages=query(brand,model)
            time.sleep(1)
            pages+=query(brand,model,front=True)
            count=0
            for page in pages:
                for info in page.get("imageinfo",[]):
                    if not eligible(info):
                        continue
                    title=page.get("title","")
                    if not title.startswith("File:"):
                        continue
                    identity=info.get("sha1") or title
                    if identity in seen:
                        continue
                    seen.add(identity)
                    count+=1
                    meta=info["extmetadata"]
                    results.append({"status":"candidate","model":brand+" "+model,
                        "observed_year":"","body":"","license_claim":"CC0",
                        "source":"https://commons.wikimedia.org/wiki/"+urllib.parse.quote(title.replace(" ","_"),safe=":"),
                        "sourceSha1":info.get("sha1",""),"reviewed":False,"rightsVerified":False,
                        "credit":text(meta,"Credit"),"artist":text(meta,"Artist"),
                        "description":text(meta,"ImageDescription")})
            print(f"{brand} {model}: {count} new candidates",flush=True)
        except Exception as error:
            errors.append({"brand":brand,"model":model,"error":str(error)})
            print(f"{brand} {model}: {error}",flush=True)
        time.sleep(1)
    (args.out/"discovery.json").write_text(json.dumps({"offset":args.offset,"queries":len(rows),"candidates":results,"errors":errors},ensure_ascii=False,indent=2),encoding="utf-8")
    with (args.out/"candidates.tsv").open("w",encoding="utf-8",newline="") as out:
        writer=csv.DictWriter(out,fieldnames=["status","model","observed_year","body","license_claim","source"],delimiter="\t",extrasaction="ignore")
        writer.writeheader();writer.writerows(results)
    print(f"Discovered {len(results)} unreviewed sources from {len(rows)} queries; errors: {len(errors)}.")
    if not results and errors:
        raise SystemExit("No usable CC0 candidates discovered; search errors occurred")
