#!/usr/bin/env python3
"""Block release while even the minimum catalog photo/lamp coverage is incomplete."""
import json
import pathlib
import sys
summary=json.loads(pathlib.Path(sys.argv[1]).read_text(encoding="utf-8"))
gaps=json.loads(pathlib.Path(sys.argv[2]).read_text(encoding="utf-8"))
total=summary["catalogPairs"]
counts=summary["counts"]
if total<=0 or sum(counts.values())!=total:
    raise SystemExit("Invalid coverage report")
if gaps or counts.get("reviewed_lamp_candidate",0)!=total:
    raise SystemExit(f"Publication blocked: {len(gaps)} unresolved catalog entries. All model photo/lamp candidates are required, plus separate visual verification.")
print("Minimum coverage gate passed. Exact generation and visual quality still require review.")
