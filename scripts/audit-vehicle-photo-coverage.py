#!/usr/bin/env python3
"""Conservative coverage audit: name matches are candidates, not verified generation matches."""
import argparse
import collections
import json
import pathlib
import re
import unicodedata

def normal(s):
    s=unicodedata.normalize("NFKC",s).casefold()
    return " ".join(re.findall(r"[^\W_]+",s,flags=re.UNICODE))

def main():
    p=argparse.ArgumentParser()
    p.add_argument("--assets",type=pathlib.Path,default=pathlib.Path("app/src/main/assets"))
    p.add_argument("--out",type=pathlib.Path,default=pathlib.Path("photo-audit"))
    args=p.parse_args()
    args.out.mkdir(parents=True,exist_ok=True)
    by_brand=collections.defaultdict(list)
    ids=set()
    for folder in ("vehicle-photo-seed","vehicle-photo-library"):
        root=args.assets/folder
        for e in json.loads((root/"index.json").read_text(encoding="utf-8")):
            if e["id"] in ids:
                continue
            ids.add(e["id"])
            assert (root/e["file"]).is_file(),e["id"]
            e["_tokens"]=set(normal(e["brand"]+" "+e["name"]+" "+e.get("aliases","")).split())
            by_brand[normal(e["brand"])].append(e)
    pairs=set()
    for line in (args.assets/"vehicle-catalog.tsv").read_text(encoding="utf-8").splitlines():
        fields=line.split("\t")
        brand=fields[0].strip()
        for model in fields[1:]:
            if brand and model.strip():
                pairs.add((brand,model.strip()))
    counts=collections.Counter()
    gaps=[]
    stats=collections.defaultdict(collections.Counter)
    for brand,model in sorted(pairs):
        q=set(normal(model).split())
        candidates=[e for e in by_brand[normal(brand)] if q and q<=e["_tokens"]]
        masks=[e for e in candidates if e.get("headlightRegions")]
        status="reviewed_lamp_candidate" if masks else "photo_candidate" if candidates else "missing_photo"
        counts[status]+=1
        stats[brand][status]+=1
        if status!="reviewed_lamp_candidate":
            gaps.append({"brand":brand,"model":model,"status":status,
                         "candidateIds":[e["id"] for e in candidates]})
    # Flag clearly non-car-oriented makes without changing catalog membership.
    motorcycle_makes={"harley davidson","yamaha","kawasaki","ducati","ktm","aprilia","husqvarna","moto guzzi","royal enfield","vespa","indian","bajaj","benelli"}
    rail_makes={"alstom","stadler","bombardier transportation"}
    review_groups=collections.defaultdict(collections.Counter)
    for brand,c in stats.items():
        key=normal(brand)
        group="motorcycle_oriented_make" if key in motorcycle_makes else "rail_oriented_make" if key in rail_makes else "mixed_or_unclassified"
        review_groups[group].update(c)
    report={"reviewGroups":{k:dict(v) for k,v in review_groups.items()},"catalogPairs":len(pairs),"photoEntries":len(ids),"counts":dict(counts),
            "brands":{b:dict(c) for b,c in sorted(stats.items())},
            "note":"Conservative exact make and model token candidates only. Not a verification of body, generation, photograph accuracy or automatic lamp detection. Missing candidates may have alternative spellings."}
    (args.out/"summary.json").write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding="utf-8")
    (args.out/"gaps.json").write_text(json.dumps(gaps,ensure_ascii=False),encoding="utf-8")
    print(json.dumps({k:v for k,v in report.items() if k!="brands"},ensure_ascii=False))

if __name__=="__main__":
    main()
