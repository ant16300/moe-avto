#!/usr/bin/env python3
"""Find review-only leads from the pinned CarImages metadata snapshot.
No image bytes or licence approvals are imported from the third-party index.
"""
import argparse,csv,hashlib,json,re,unicodedata
from pathlib import Path
from urllib.parse import urlparse,unquote

REVISION="affd7bfeb2ac3a46b0122a372eedc02da37cc392"
CC0="https://creativecommons.org/publicdomain/zero/1.0/"
BY="https://creativecommons.org/licenses/by/4.0/"

def words(s):
    return re.findall(r"[a-z0-9]+","".join(c for c in unicodedata.normalize("NFKD",s.casefold()) if not unicodedata.combining(c)))

def page_key(url):
    p=urlparse(url)
    if p.scheme!="https" or p.hostname!="commons.wikimedia.org" or not p.path.startswith("/wiki/File:"):
        return None
    if p.username or p.password or p.query:return None
    return unquote(p.path[6:]).replace("_"," ").casefold()

def license_claim(row):
    url=row.get("license_url","").rstrip("/")
    if url==CC0.rstrip("/"):return "CC0"
    if url==BY.rstrip("/") and row.get("creator_name","").strip():return "CC BY 4.0"
    return None

def candidate(row,variant,color,known):
    license=license_claim(row)
    if license is None:return None
    url=row.get("source_page_url","")
    key=page_key(url)
    if not key or key in known:return None
    title=row.get("source_filename","") or unquote(urlparse(url).path)
    tokens=set(words(title))
    archive=set(words(unquote(row.get("carimages_url",""))))
    model=set(words(variant["model"]))
    if not model or not (model.issubset(tokens) or model.issubset(archive)):return None
    if tokens & {"rear","back","interior","dashboard","engine","brochure","render","logo","wheel"}:return None
    other="black" if color=="white" else "white"
    if other in tokens or color not in tokens:return None
    if "front" not in tokens and "frontal" not in tokens:return None
    hint=set(words(variant.get("generationHint","")))
    score=10+3*bool(hint and hint.issubset(tokens|archive))+2*(license=="CC0")
    if tokens & {"night","taxi","police","rally","race","side"}:score-=5
    try:
        if max(int(row["width"]),int(row["height"]))<1200:return None
    except (ValueError,KeyError):return None
    return dict(sourcePage=url,title=title,licenseClaim=license,licenseUrl=row["license_url"],
        creator=row.get("creator_name"),creditText=row.get("credit_text"),sourceSha256Hint=row.get("sha256"),
        archivePage=row.get("carimages_url"),requestedColor=color,score=score,
        rightsVerified=False,visualApproved=False,releaseApproved=False)

def main():
    p=argparse.ArgumentParser()
    p.add_argument("index",type=Path);p.add_argument("output",type=Path)
    p.add_argument("--variants",type=Path,nargs="+",required=True)
    p.add_argument("--known",type=Path,nargs="+",required=True)
    a=p.parse_args()
    if "assets" in a.output.resolve().parts:raise SystemExit("Review only")
    known=set()
    for path in a.known:
        with path.open(encoding="utf-8") as f:
            known.update(page_key(r["source"]) for r in csv.DictReader(f,delimiter="\t"))
    variants=[]
    for path in a.variants:
        with path.open(encoding="utf-8") as f:variants.extend(csv.DictReader(f,delimiter="\t"))
    if not 1<=len(variants)<=40:raise SystemExit("Use 1–40 variant hints")
    results={(v["variantHint"],c):[] for v in variants for c in ("white","black")}
    total=0
    with a.index.open(encoding="utf-8-sig",newline="") as f:
        reader=csv.DictReader(f)
        required={"source_page_url","source_filename","license_url","creator_name","width","height","sha256"}
        if not required.issubset(reader.fieldnames or []):raise ValueError("Unexpected index schema")
        for row in reader:
            total+=1
            if license_claim(row) is None:continue
            for v in variants:
                for color in ("white","black"):
                    lead=candidate(row,v,color,known)
                    if lead:results[(v["variantHint"],color)].append(lead)
    records=[];seen=set();staging=[]
    for (variant,color),leads in results.items():
        dedup={}
        for lead in sorted(leads,key=lambda r:(-r["score"],r["title"])):
            dedup.setdefault(page_key(lead["sourcePage"]),lead)
        selected=list(dedup.values())[:8]
        records.append(dict(variantHint=variant,color=color,candidates=selected))
        for lead in selected:
            key=page_key(lead["sourcePage"])
            if key in seen:continue
            seen.add(key)
            # Only CC0 sources may enter existing staging; BY is held pending attribution support.
            if lead["licenseClaim"]=="CC0":
                v=next(v for v in variants if v["variantHint"]==variant)
                staging.append(dict(status="candidate",model=v["brand"]+" "+v["model"],observed_year="",
                    body=v["body"],license_claim="CC0",source=lead["sourcePage"],sourceSha1=""))
    a.output.mkdir(parents=True,exist_ok=True)
    (a.output/"carimages-leads.json").write_text(json.dumps(dict(indexRevision=REVISION,rowsScanned=total,
        records=records,uniqueLeads=len(seen),cc0Staging=len(staging),approvedPairs=0),ensure_ascii=False,indent=2),encoding="utf-8")
    fields=["status","model","observed_year","body","license_claim","source","sourceSha1"]
    with (a.output/"cc0-candidates.tsv").open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=fields,delimiter="\t");writer.writeheader();writer.writerows(staging)
    print("Index rows:",total,"unique review leads:",len(seen),"CC0 staging candidates:",len(staging))
if __name__=="__main__":main()
