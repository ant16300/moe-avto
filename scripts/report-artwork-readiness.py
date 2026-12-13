#!/usr/bin/env python3
"""Technical readiness report for unapproved review assets; never publishes."""
import argparse
import hashlib
import json
from pathlib import Path
from PIL import Image
from artwork_mask_checks import check_release_cutout

def inspect(directory, recipes):
    report = json.loads((directory / "review.json").read_text(encoding="utf-8"))
    recipe = recipes[report["id"]]
    if report["sourceSha256"] != recipe["sourceSha256"] or report["reviewed"] is not False or report["rightsVerified"] is not False:
        raise ValueError("Invalid unapproved review provenance")
    for name, digest in report["files"].items():
        if Path(name).name != name or hashlib.sha256((directory/name).read_bytes()).hexdigest() != digest:
            raise ValueError("Review resource hash mismatch: "+name)
    photo, mask = directory/"white.webp", directory/"paint-mask.png"
    blockers = []
    with Image.open(photo) as image, Image.open(mask) as paint:
        dimensions = list(image.size)
        try:
            check_release_cutout(image, paint, report["headlightRegions"], recipe["vehicleType"])
        except ValueError as error:
            blockers.append(str(error))
        if max(dimensions)>1440 or photo.stat().st_size>360*1024 or mask.stat().st_size>192*1024:
            blockers.append("Resource exceeds release size limit")
        if image.mode=="RGBA":
            for color in ("black","gray","silver","red","blue","green"):
                with Image.open(directory/(color+".webp")) as variant:
                    if variant.mode!="RGBA" or variant.size!=image.size or variant.getchannel("A").tobytes()!=image.getchannel("A").tobytes():
                        blockers.append("Alpha differs for "+color)
    return {"id":report["id"],"dimensions":dimensions,
            "photoAndMaskBytes":photo.stat().st_size+mask.stat().st_size,
            "visibleHeadlightRegions":len(report["headlightRegions"]),
            "technicalBlockers":blockers,"technicallyReady":not blockers,
            "visualApproved":False,"rightsVerified":False,"releaseApproved":False}

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("rendered",type=Path)
    parser.add_argument("recipes",type=Path)
    parser.add_argument("output",type=Path)
    args=parser.parse_args()
    recipes={}
    for path in args.recipes.glob("*.json"):
        recipe=json.loads(path.read_text(encoding="utf-8"))
        # Outline-only experiment can share the identity of a production-style recipe.
        if "headlights" in recipe and "paint" in recipe:
            recipes[recipe["id"]]=recipe
    entries=[inspect(path.parent,recipes) for path in sorted(args.rendered.glob("*/review.json"))]
    if not entries:
        raise ValueError("No review assets")
    result={"entries":entries,"technicallyReady":sum(e["technicallyReady"] for e in entries),
            "releaseApproved":0,"total":len(entries)}
    args.output.write_text(json.dumps(result,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(result,ensure_ascii=False))

if __name__=="__main__":
    main()
