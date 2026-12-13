#!/usr/bin/env python3
"""Separate CC BY-SA source review; never change the distributable catalog."""
import argparse,csv,importlib.util,json,re,time
from pathlib import Path
from urllib.parse import quote
from commons_photo_license import check_license
spec=importlib.util.spec_from_file_location("pairs",Path(__file__).with_name("discover-photo-pairs.py"))
pairs=importlib.util.module_from_spec(spec);spec.loader.exec_module(pairs)

def select(pages,model,color,hint,rejected):
    found={}
    for page in pages:
        title=page.get("title","")
        if not title.startswith("File:"):continue
        score=pairs.score(title,color,hint,model)
        if score<0:continue
        for info in page.get("imageinfo",[]):
            if info.get("mime") not in ("image/jpeg","image/png"):continue
            meta=info.get("extmetadata",{})
            try:check_license({k:pairs.commons.text(meta,k) for k in ("LicenseShortName","LicenseUrl","AttributionRequired","Artist","Credit")},"CC BY-SA 4.0",allow_sa=True)
            except ValueError:continue
            sha=info.get("sha1","")
            if not re.fullmatch(r"[a-f0-9]{40}",sha) or sha in rejected:continue
            found[sha]=dict(title=title,source="https://commons.wikimedia.org/wiki/"+quote(title.replace(" ","_"),safe=":"),
                sourceSha1=sha,score=score,rightsVerified=False,releaseApproved=False,shareAlikeReviewRequired=True)
    return sorted(found.values(),key=lambda x:(-x["score"],x["title"]))[:3]

def main():
    p=argparse.ArgumentParser()
    p.add_argument("input",type=Path);p.add_argument("out",type=Path);p.add_argument("--rejected",type=Path,required=True)
    a=p.parse_args()
    if "assets" in a.out.resolve().parts:raise SystemExit("Review only")
    with a.input.open(encoding="utf-8") as f:variants=list(csv.DictReader(f,delimiter="\t"))
    with a.rejected.open(encoding="utf-8") as f:rejected={r["sourceSha1"] for r in csv.DictReader(f,delimiter="\t")}
    if not 1<=len(variants)<=12:raise SystemExit("Invalid batch")
    records=[];errors=[];staging={}
    for v in variants:
        model=v["brand"]+" "+v["model"]
        for color in ("white","black"):
            pages=[]
            for q in (f'"{model}" {v["generationHint"]} {color} front filetype:bitmap',f'"{model}" {color} filetype:bitmap'):
                q+=' incategory:"CC-BY-SA-4.0"'
                try:pages+=pairs.search(q)
                except Exception as error:errors.append(dict(query=q,error=str(error)))
                time.sleep(1)
            candidates=select(pages,v["model"],color,v["generationHint"],rejected)
            records.append(dict(variantHint=v["variantHint"],color=color,candidates=candidates))
            for lead in candidates:
                staging.setdefault(lead["sourceSha1"],dict(status="candidate",model=model,observed_year="",body=v["body"],
                    license_claim="CC BY-SA 4.0",source=lead["source"],sourceSha1=lead["sourceSha1"]))
    a.out.mkdir(parents=True,exist_ok=True)
    (a.out/"sa-leads.json").write_text(json.dumps(dict(records=records,errors=errors,approvedPairs=0),ensure_ascii=False,indent=2),encoding="utf-8")
    fields=["status","model","observed_year","body","license_claim","source","sourceSha1"]
    with (a.out/"candidates.tsv").open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=fields,delimiter="\t");writer.writeheader();writer.writerows(staging.values())
    print("Unique review-only candidates:",len(staging),"errors:",len(errors))
    if not staging and errors:raise SystemExit("No candidates; search errors occurred")
if __name__=="__main__":main()
