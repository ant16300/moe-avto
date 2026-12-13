#!/usr/bin/env python3
"""Check exact candidate files and their manually calibrated lamp geometry, not approval."""
import argparse,hashlib,json
from pathlib import Path
from PIL import Image
from artwork_pair_checks import check_photo

def main():
    p=argparse.ArgumentParser()
    p.add_argument("review",type=Path);p.add_argument("cutouts",type=Path)
    a=p.parse_args()
    record=json.loads(a.review.read_text(encoding="utf-8"))
    report=json.loads((a.cutouts/"batch-review.json").read_text(encoding="utf-8"))
    rows={r["file"]:r for r in report if "file" in r}
    assert record["releaseApproved"] is False
    assert {e["color"] for e in record["entries"]}=={"white","black"}
    assert len(record["entries"])==2
    for e in record["entries"]:
        assert e["reviewed"] is False and e["rightsVerified"] is False and e["releaseApproved"] is False
        assert e["contentReview"] is None
        name=e["file"];assert Path(name).name==name
        row=rows[name]
        assert row["sourceSha256"]==e["sourceSha256"] and row["sha256"]==e["sha256"]
        path=a.cutouts/name
        assert hashlib.sha256(path.read_bytes()).hexdigest()==e["sha256"]
        with Image.open(path) as im:
            assert list(im.size)==record["dimensions"]
            check_photo(im,e["headlightRegions"],"passenger")
        print(e["color"],"exact file and two lamp regions checked; NOT approved")
if __name__=="__main__":main()
