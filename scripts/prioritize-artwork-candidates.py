#!/usr/bin/env python3
"""Rank unapproved CC0 sources for visual review. Metadata is never proof of suitability."""
import argparse
import csv
import json
import re
from collections import defaultdict, Counter
from pathlib import Path
from urllib.parse import unquote, urlparse
from artwork_source_hash import normalize_sha1

def source_key(url):
    p = urlparse(url)
    if p.scheme != "https" or p.hostname != "commons.wikimedia.org" or not p.path.startswith("/wiki/File:"):
        return ""
    return unquote(p.path[len("/wiki/"):]).replace("_", " ").strip().casefold()

def score(row):
    title = source_key(row.get("source",""))
    if not title or row.get("license_claim") != "CC0" or row.get("credit") != "Own work":
        return None
    if row.get("reviewed") is not False or row.get("rightsVerified") is not False:
        return None
    # Prefer explicit front view in the filename or description. Exclude obvious
    # detail shots and rear views. All scores are only review priorities.
    desc = row.get("description","").casefold()
    combined = title+" "+desc
    if re.search(r"\b(rear|back view|interior|dashboard|engine|wheel close|headlight close|crash|wreck|damaged|steering wheel|speedometer)\b", title):
        return None
    if not re.search(r"\b(front|frontal|frontale|передний|спереди)\b",combined):
        return None
    score = 10
    if re.search(r"\bfront\b",title): score += 12
    if re.search(r"\b(white|silver|белый|серебристый)\b",combined): score += 8
    # Head-on or shallow-angle images are better candidates for two visible
    # headlights. This is a metadata hint, not an actual visibility check.
    if re.search(r"\b(front view|front on|head on|straight on|прямо спереди)\b",title): score += 9
    elif re.search(r"\b(front left|front right|three quarter|3/4)\b",combined): score += 3
    if re.search(r"\b(rally|dakar|wrc|race car|racing|concept|prototype)\b",title): score -= 18
    if re.search(r"\b(headlights on|lights on|night|illuminated headlights)\b",combined): score -= 12
    if re.search(r"\b(19\d{2}|20\d{2})\b",title): score += 2
    return score

def select(rows, existing, limit):
    known = {source_key(r["source"]) for r in existing}
    seen_hashes = set()
    for existing_row in existing:
        if existing_row.get("sourceSha1"):
            try:
                seen_hashes.add(normalize_sha1(existing_row["sourceSha1"]))
            except ValueError:
                continue
    grouped = defaultdict(list)
    ranked = []
    for row in rows:
        k = source_key(row.get("source",""))
        s = score(row)
        try:
            digest = normalize_sha1(row.get("sourceSha1", ""))
        except ValueError:
            continue
        if s is None or k in known or digest in seen_hashes:
            continue
        model = row.get("model","").strip()
        if not model: continue
        ranked.append((s, k, digest, model, row))
    # Prefer the highest-scoring metadata record of duplicate bytes, not
    # whichever Wikimedia query happened to return first.
    ranked.sort(key=lambda t:(-t[0],t[1],t[3].casefold(),t[3],t[2]))
    for s,k,digest,model,row in ranked:
        if k in known or digest in seen_hashes:
            continue
        known.add(k); seen_hashes.add(digest)
        grouped[model].append((s, dict(row, sourceSha1=digest)))
    for group in grouped.values():
        group.sort(key=lambda t:(-t[0],source_key(t[1]["source"])))
    # Round-robin across models, instead of filling the batch with one make.
    models=sorted(grouped,key=lambda m:(-grouped[m][0][0],m.casefold()))
    selected=[]
    while len(selected)<limit and any(grouped.values()):
        for model in models:
            if grouped[model] and len(selected)<limit:
                s,row=grouped[model].pop(0)
                selected.append(dict(row,priority=s))
    return selected

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("discovery",type=Path)
    parser.add_argument("existing",type=Path)
    parser.add_argument("out",type=Path)
    parser.add_argument("--limit",type=int,default=40)
    parser.add_argument("--exclusions",type=Path,default=Path(__file__).resolve().parents[1]/"docs/artwork-source-exclusions.tsv")
    args=parser.parse_args()
    if not 1<=args.limit<=80: parser.error("limit must be 1–80")
    data=json.loads(args.discovery.read_text(encoding="utf-8"))
    with args.existing.open(encoding="utf-8") as f:
        existing=list(csv.DictReader(f,delimiter="\t"))
    if args.exclusions.is_file():
        with args.exclusions.open(encoding="utf-8") as f:
            existing.extend(csv.DictReader(f,delimiter="\t"))
    rows=select(data["candidates"],existing,args.limit)
    args.out.mkdir(parents=True,exist_ok=True)
    with (args.out/"priority-candidates.tsv").open("w",encoding="utf-8",newline="") as f:
        fields=["status","model","observed_year","body","license_claim","source","sourceSha1"]
        writer=csv.DictWriter(f,fieldnames=fields,delimiter="\t",extrasaction="ignore")
        writer.writeheader();writer.writerows(rows)
    (args.out/"priority-review.json").write_text(json.dumps(rows,ensure_ascii=False,indent=2),encoding="utf-8")
    print(json.dumps({"selected":len(rows),"models":len(set(r["model"] for r in rows)),
        "by_model":dict(Counter(r["model"] for r in rows)),"approved":0},ensure_ascii=False))
    if not rows and data.get("errors"):
        raise SystemExit("No new front-view metadata candidates; search errors occurred")

if __name__=="__main__": main()
