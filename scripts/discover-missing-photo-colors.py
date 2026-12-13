#!/usr/bin/env python3
"""Find missing colors in exact Commons model categories, not across generations."""
import argparse,csv,importlib.util,json,time
from pathlib import Path
spec=importlib.util.spec_from_file_location("pairs",Path(__file__).with_name("discover-photo-pairs.py"))
pairs=importlib.util.module_from_spec(spec);spec.loader.exec_module(pairs)

def queries(row):
    for key in ("category","colorCategory","trimHint"):
        if '"' in row[key] or "\n" in row[key]:raise ValueError("Invalid category hint")
    category='incategory:"'+row["category"]+'"'
    color=row["color"]
    if color not in ("white","black"):raise ValueError("Invalid color")
    return [category+' incategory:"'+row["colorCategory"]+'" filetype:bitmap',
            category+' '+color+' front filetype:bitmap']

def select(pages,row,rejected,by_only=False):
    # Category narrows the regional body. Trim and color are still only hints.
    return pairs.rank(pages,row["color"],row["trimHint"],rejected,model=row["model"],by_only=by_only)[:5]

def main():
    p=argparse.ArgumentParser()
    p.add_argument("input",type=Path);p.add_argument("out",type=Path)
    p.add_argument("--rejected",type=Path,required=True)
    p.add_argument("--cc-by-only",action="store_true",help="Require author-uploaded CC BY 4.0")
    a=p.parse_args()
    if "assets" in a.out.resolve().parts:raise SystemExit("Review only")
    with a.input.open(encoding="utf-8") as f:targets=list(csv.DictReader(f,delimiter="\t"))
    with a.rejected.open(encoding="utf-8") as f:rejected={r["sourceSha1"] for r in csv.DictReader(f,delimiter="\t")}
    if not 1<=len(targets)<=12:raise SystemExit("Invalid targeted batch size")
    records=[];errors=[];staging={}
    for row in targets:
        pages=[]
        for q in queries(row):
            if a.cc_by_only:q+=' incategory:"CC-BY-4.0"'
            try:pages+=pairs.search(q)
            except Exception as error:errors.append(dict(query=q,error=str(error)))
            time.sleep(2)
        candidates=select(pages,row,rejected,by_only=a.cc_by_only)
        records.append(dict(target=row,candidates=candidates,approved=False))
        for c in candidates:
            staging.setdefault(c["sourceSha1"],dict(status="candidate",model=row["model"],observed_year="",body=row["body"],
                license_claim=c["licenseClaim"],source=c["source"],sourceSha1=c["sourceSha1"]))
    a.out.mkdir(parents=True,exist_ok=True)
    (a.out/"missing-colors.json").write_text(json.dumps(dict(records=records,errors=errors,approvedPairs=0),ensure_ascii=False,indent=2),encoding="utf-8")
    fields=["status","model","observed_year","body","license_claim","source","sourceSha1"]
    with (a.out/"candidates.tsv").open("w",encoding="utf-8",newline="") as f:
        writer=csv.DictWriter(f,fieldnames=fields,delimiter="\t");writer.writeheader();writer.writerows(staging.values())
    if not staging and errors:raise SystemExit("No candidates; search errors occurred")
if __name__=="__main__":main()
