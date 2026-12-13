#!/usr/bin/env python3
"""Find color-specific candidates, never infer exact generation/color or approve a pair."""
import argparse,csv,importlib.util,json,re,time,unicodedata
from pathlib import Path
from urllib.parse import quote,urlencode
from urllib.request import Request,urlopen
from urllib.error import HTTPError,URLError
from commons_photo_license import check_license

spec=importlib.util.spec_from_file_location("commons",Path(__file__).with_name("discover-cc0-vehicle-sources.py"))
commons=importlib.util.module_from_spec(spec);spec.loader.exec_module(commons)

def title_words(value):
    folded=unicodedata.normalize("NFKD",value.casefold())
    folded="".join(c for c in folded if not unicodedata.combining(c))
    return re.findall(r"[a-z0-9]+",folded)

def score(title,color,hint,model=""):
    words=title_words(title)
    # Reject unrelated model names (e.g. Datsun in Granta results).
    if model and not set(title_words(model)).issubset(words):return -100
    if any(w in words for w in ("rear","back","interior","engine","dashboard","wheel","logo","brochure","render")):
        return -100
    other="black" if color=="white" else "white"
    if other in words:return -100
    points=5 if color in words else 0
    points+=6 if "front" in words else 0
    points+=3 if "frontal" in words or "head on" in " ".join(words) else 0
    if "front" in words and ("left" in words or "right" in words):points+=1
    hint_words=title_words(hint)
    if hint_words and set(hint_words).issubset(words):points+=3
    if "side" in words and "front" not in words:points-=4
    return points

def search(query):
    params={"action":"query","format":"json","formatversion":"2","generator":"search",
            "gsrnamespace":"6","gsrlimit":"30","gsrsearch":query,
            "prop":"imageinfo","iiprop":"url|sha1|extmetadata|mime",
            "iiextmetadatafilter":"LicenseShortName|LicenseUrl|AttributionRequired|Artist|Credit|ImageDescription|Restrictions"}
    req=Request(commons.API+"?"+urlencode(params),headers={"User-Agent":commons.UA})
    for i in range(3):
        try:
            with urlopen(req,timeout=40) as r:
                if r.geturl().split("/")[2]!="commons.wikimedia.org":raise ValueError("Unexpected host")
                raw=r.read(8*1024*1024+1)
                if len(raw)>8*1024*1024:raise ValueError("Oversized response")
                data=json.loads(raw)
                if "error" in data:raise ValueError(str(data["error"]))
                return data.get("query",{}).get("pages",[])
        except (HTTPError,URLError,TimeoutError) as err:
            if i==2 or isinstance(err,HTTPError) and err.code not in (429,500,502,503,504):raise
            time.sleep(5*(i+1))

def rank(pages,color,hint,rejected=frozenset(),model="",by_only=False):
    rows={}
    for page in pages:
        title=page.get("title","")
        if not title.startswith("File:"):continue
        points=score(title,color,hint,model)
        if points<0:continue
        for info in page.get("imageinfo",[]):
            meta=info.get("extmetadata",{})
            claim="CC BY 4.0" if by_only else "CC0"
            if by_only:
                if info.get("mime") not in ("image/jpeg","image/png"):continue
                try:check_license({k:commons.text(meta,k) for k in ("LicenseShortName","LicenseUrl","AttributionRequired","Artist","Credit")},claim,True)
                except ValueError:continue
            elif not commons.eligible(info):continue
            if commons.text(meta,"Credit")!="Own work":continue
            sha=info.get("sha1","")
            if not re.fullmatch(r"[a-f0-9]{40}",sha) or sha in rejected:continue
            candidate={"title":title,"sourceSha1":sha,"score":points,
                "source":"https://commons.wikimedia.org/wiki/"+quote(title.replace(" ","_"),safe=":"),
                "artist":commons.text(meta,"Artist"),"licenseClaim":claim,"reviewed":False,"rightsVerified":False}
            rows[sha]=candidate
    return sorted(rows.values(),key=lambda row:(-row["score"],row["title"]))

def main():
    p=argparse.ArgumentParser()
    p.add_argument("input",type=Path);p.add_argument("out",type=Path)
    p.add_argument("--per-color",type=int,default=3)
    p.add_argument("--rejected",type=Path,default=Path(__file__).resolve().parents[1]/"docs/photo-pair-candidates/rejected.tsv")
    p.add_argument("--cc-by-only",action="store_true",help="Review-only search for author-uploaded CC BY 4.0 sources")
    a=p.parse_args()
    if not 1<=a.per_color<=5 or "assets" in a.out.resolve().parts:raise SystemExit("Invalid review batch")
    with a.input.open(encoding="utf-8") as f:variants=list(csv.DictReader(f,delimiter="\t"))
    if not 1<=len(variants)<=25:raise SystemExit("Use 1–25 variant hints per batch")
    a.out.mkdir(parents=True,exist_ok=True)
    with a.rejected.open(encoding="utf-8") as f:
        rejected={r["sourceSha1"] for r in csv.DictReader(f,delimiter="\t")}
    if any(not re.fullmatch(r"[a-f0-9]{40}",s) for s in rejected):raise ValueError("Invalid rejected SHA-1")
    records=[];staging={};errors=[]
    for variant in variants:
        model=variant["brand"]+" "+variant["model"]
        hint=variant["generationHint"]
        result={"variantHint":variant["variantHint"],"model":model,"requestedColors":{}}
        for color in ("white","black"):
            pages=[]
            for q in (f'"{model}" {hint} {color} front filetype:bitmap',f'"{model}" {color} filetype:bitmap'):
                if a.cc_by_only:q+=' incategory:"CC-BY-4.0"'
                try:pages+=search(q)
                except Exception as error:errors.append({"query":q,"error":str(error)})
                time.sleep(1)
            candidates=rank(pages,color,hint,rejected,model=variant["model"],by_only=a.cc_by_only)[:a.per_color]
            result["requestedColors"][color]=candidates
            for row in candidates:
                staging.setdefault(row["sourceSha1"],{"status":"candidate","model":model,"observed_year":"",
                    "body":variant["body"],"license_claim":row["licenseClaim"],"source":row["source"],"sourceSha1":row["sourceSha1"]})
            print(model,color,len(candidates),flush=True)
        records.append(result)
    (a.out/"pair-discovery.json").write_text(json.dumps({"variants":records,"errors":errors,"approvedPairs":0},ensure_ascii=False,indent=2),encoding="utf-8")
    fields=["status","model","observed_year","body","license_claim","source","sourceSha1"]
    with (a.out/"candidates.tsv").open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=fields,delimiter="\t");writer.writeheader();writer.writerows(staging.values())
    if not staging and errors:raise SystemExit("No candidates; search errors occurred")
if __name__=="__main__":main()
