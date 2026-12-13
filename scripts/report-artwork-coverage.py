#!/usr/bin/env python3
"""Measure name coverage only; this does not certify year/body/generation coverage."""
import argparse
import csv
import json
import unicodedata
from collections import Counter
from pathlib import Path

BASE = Path(__file__).resolve().parents[1]
ASSETS = BASE / "app/src/main/assets"
def key(value):
    return " ".join(unicodedata.normalize("NFKC", value).casefold().split())

def report(catalog, images):
    brands, models = {}, {}
    for line in catalog.splitlines():
        fields = line.split("\t")
        brand = fields[0].strip()
        if not brand:
            continue
        brands.setdefault(key(brand), brand)
        for model in fields[1:]:
            if model.strip():
                models.setdefault((key(brand), key(model)), (brand, model.strip()))
    approved = [e for e in images if e.get("reviewed") is True]
    matched = set()
    for entry in approved:
        pair = (key(entry.get("brand", "")), key(entry.get("model", "")))
        if pair in models:
            matched.add(pair)
    missing = [models[pair] for pair in sorted(models.keys() - matched)]
    summary = {
        "catalog_brand_labels": len(brands),
        "catalog_make_model_labels": len(models),
        "reviewed_image_entries": len(approved),
        "exact_catalog_name_pairs_with_image": len(matched),
        "exact_catalog_name_pairs_without_image": len(missing),
        "reviewed_paint_masks": sum(isinstance(e.get("paintMask"), dict) and e["paintMask"].get("reviewed") is True for e in approved),
        "complete_year_body_generation_coverage": "not established",
        "scope": "Text labels only; aliases, duplicates, non-road vehicles and historical variants require separate review. Exact matching is conservative and does not establish full model coverage."
    }
    return summary, missing

if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=BASE / "artwork-coverage")
    args = parser.parse_args()
    summary, missing = report((ASSETS/"vehicle-catalog.tsv").read_text(encoding="utf-8"),
        json.loads((ASSETS/"vehicle-render-library/index.json").read_text(encoding="utf-8")))
    args.out.mkdir(parents=True, exist_ok=True)
    (args.out/"summary.json").write_text(json.dumps(summary,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    with (args.out/"missing-model-labels.tsv").open("w",encoding="utf-8",newline="") as out:
        writer=csv.writer(out,delimiter="\t")
        writer.writerow(["brand","model"])
        writer.writerows(missing)
    print(json.dumps(summary,ensure_ascii=False))
