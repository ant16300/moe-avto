#!/usr/bin/env python3
"""Install exactly the calibrated review pair into ephemeral DEBUG assets, never release."""
import hashlib,json,shutil,subprocess,sys
from pathlib import Path
base=Path(__file__).resolve().parents[1]
cutouts=Path(sys.argv[1]).resolve()
review=base/"docs/photo-recipes/granta-drive-active-ai-review.json"
subprocess.run([sys.executable,str(base/"scripts/check-calibrated-photo-review.py"),str(review),str(cutouts)],check=True)
target=base/"app/src/debug/assets/vehicle-render-library"
if target.exists():raise SystemExit("Refusing to overwrite debug assets")
rows=[row for row in json.loads(review.read_text(encoding="utf-8"))["entries"] if row["color"]=="white"]
assert len(rows)==1
entries=[]
for row in rows:
    # Test metadata does not assert release rights or production year coverage.
    entry={k:row[k] for k in ("color","sha256","headlightRegions","sourceSha256")}
    entry.update(id="fixture-granta-"+row["color"],variantId="fixture-granta",
        name="Lada Granta Drive Active",brand="Lada",model="Granta Drive Active",
        generation="I (test)",phase="Restyling (test)",market="RU (test)",
        bodyType="Седан",vehicleType="passenger",yearFrom=2021,yearTo=2023,
        file="fixture-"+row["color"]+".webp",fixtureOnly=True,reviewed=True,
        sourceType="generated",generationMethod="DEBUG TEST FIXTURE ONLY; processed source photograph, not generated or rights-approved")
    entries.append(entry)
target.mkdir(parents=True)
for row,entry in zip(rows,entries):
    shutil.copyfile(cutouts/row["file"],target/entry["file"])
    assert hashlib.sha256((target/entry["file"]).read_bytes()).hexdigest()==entry["sha256"]
(target/"index.json").write_text(json.dumps(entries,ensure_ascii=False),encoding="utf-8")
print("Installed one unapproved white test-only photo in debug assets")
