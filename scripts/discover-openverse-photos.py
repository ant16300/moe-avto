#!/usr/bin/env python3
"""Find CC0 and CC BY 4.0 leads only; Openverse metadata is not rights approval."""
import argparse,csv,json,time,re
from pathlib import Path
from urllib.parse import urlparse,urlencode,unquote
from urllib.request import Request,urlopen
from urllib.error import HTTPError,URLError

API="https://api.openverse.org/v1/images/"
LICENSE="https://creativecommons.org/publicdomain/zero/1.0/"
BY="https://creativecommons.org/licenses/by/4.0/"

def commons_key(url):
    p=urlparse(url)
    if p.scheme=="https" and p.hostname=="commons.wikimedia.org" and p.path.startswith("/wiki/File:"):
        return unquote(p.path[6:]).replace("_"," ").casefold()
    return None

def rank(items,color,known):
    seen=set()
    out=[]
    for item in items:
        license_url=(item.get("license_url") or "").rstrip("/")
        cc0=item.get("license")=="cc0" and license_url==LICENSE.rstrip("/")
        by=item.get("license")=="by" and license_url==BY.rstrip("/") and bool((item.get("creator") or "").strip())
        if not (cc0 or by):continue
        if item.get("mature") or item.get("category") not in (None,"photograph"):
            continue
        url=item.get("foreign_landing_url") or ""
        parsed=urlparse(url)
        if parsed.scheme!="https" or not parsed.hostname or parsed.username or parsed.password:continue
        key=commons_key(url) or url
        if key in known or key in seen:continue
        title=item.get("title") or ""
        words=set(re.findall(r"[a-z0-9]+",title.casefold()))
        if words & {"rear","interior","dashboard","engine","brochure","render"}:continue
        if ("black" if color=="white" else "white") in words:continue
        score=5*(color in words)+5*("front" in words)
        seen.add(key)
        out.append(dict(title=title,sourcePage=url,provider=item.get("provider"),creator=item.get("creator"),
                        licenseClaim="CC0" if cc0 else "CC BY 4.0",licenseUrl=item.get("license_url"),score=score,
                        attributionRequired=by,
                        openverseId=item.get("id"),rightsVerified=False,visualApproved=False,
                        releaseApproved=False))
    return sorted(out,key=lambda r:(-r["score"],r["title"],r["sourcePage"]))

def search(query):
    params={"q":query,"license":"cc0,by","page_size":20}
    req=Request(API+"?"+urlencode(params),headers={"User-Agent":"MoeAvtoPhotoReview/1.0 (github.com/ant16300/moe-avto)","Accept":"application/json"})
    for attempt in range(3):
        try:
            with urlopen(req,timeout=30) as response:
                if urlparse(response.geturl()).hostname!="api.openverse.org":raise ValueError("Unexpected API host")
                raw=response.read(4*1024*1024+1)
                if len(raw)>4*1024*1024:raise ValueError("Oversized API response")
                return json.loads(raw).get("results",[])
        except (HTTPError,URLError,TimeoutError) as error:
            if attempt==2 or isinstance(error,HTTPError) and error.code not in (429,500,502,503,504):raise
            time.sleep(10*(attempt+1))

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("variants",type=Path);parser.add_argument("output",type=Path)
    parser.add_argument("--known",type=Path,nargs="+",required=True)
    args=parser.parse_args()
    if "assets" in args.output.resolve().parts:raise SystemExit("Review only")
    with args.variants.open(encoding="utf-8") as f:variants=list(csv.DictReader(f,delimiter="\t"))
    if not 1<=len(variants)<=8:raise SystemExit("Use 1–8 variants per batch")
    known=set()
    for path in args.known:
        with path.open(encoding="utf-8") as f:
            for row in csv.DictReader(f,delimiter="\t"):
                url=row.get("source","")
                known.add(commons_key(url) or url)
    records=[];errors=[]
    for variant in variants:
        model=variant["brand"]+" "+variant["model"]
        for color in ("white","black"):
            q=model+" "+variant["generationHint"]+" "+color+" front"
            try:
                leads=rank(search(q),color,known)[:5]
                records.append(dict(variantHint=variant["variantHint"],requestedColor=color,candidates=leads))
                print(model,color,len(leads),flush=True)
            except Exception as error:errors.append(dict(query=q,error=str(error)))
            time.sleep(4)
    args.output.mkdir(parents=True,exist_ok=True)
    (args.output/"openverse-leads.json").write_text(json.dumps(dict(records=records,errors=errors,approvedPairs=0),ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    if len(errors)==2*len(variants):raise SystemExit("All Openverse queries failed")
if __name__=="__main__":main()
