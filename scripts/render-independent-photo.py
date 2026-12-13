#!/usr/bin/env python3
"""Cut out a reviewed source candidate without altering its body color."""
import argparse,hashlib,io,json
from pathlib import Path
from PIL import Image,ImageDraw,ImageFilter
from artwork_pair_checks import check_photo

def render(staged,recipe,output):
    if "assets" in output.resolve().parts:
        raise ValueError("Unapproved previews must stay outside APK assets")
    if recipe["color"] not in ("white","black"):
        raise ValueError("Invalid source color")
    rows=json.loads((staged/"review.json").read_text(encoding="utf-8"))
    matching=[r for r in rows if r.get("source")==recipe["source"] and r.get("sourceSha256")==recipe["sourceSha256"]]
    if len(matching)!=1 or matching[0].get("status")!="staged_unreviewed":
        raise ValueError("Exact source unavailable")
    row=matching[0]
    if Path(row["preview"]).name!=row["preview"]:
        raise ValueError("Invalid preview path")
    data=(staged/row["preview"]).read_bytes()
    if hashlib.sha256(data).hexdigest()!=recipe["previewSha256"]:
        raise ValueError("Source preview changed")
    source=Image.open(io.BytesIO(data)).convert("RGB").resize(tuple(recipe["sourceSize"]),Image.Resampling.LANCZOS)
    w,h=recipe["outputSize"];x,y=recipe["offset"]
    if min(x,y)<0 or x+source.width>w or y+source.height>h or max(w,h)>1440:
        raise ValueError("Invalid output geometry")
    outline=Image.new("L",source.size)
    ImageDraw.Draw(outline).polygon([tuple(p) for p in recipe["outline"]],fill=255)
    outline=outline.filter(ImageFilter.GaussianBlur(.6))
    result=Image.new("RGB",(w,h));result.paste(source,(x,y))
    alpha=Image.new("L",(w,h));alpha.paste(outline,(x,y))
    result.putalpha(alpha)
    # No color transformation: RGB before encoding is precisely the resized source.
    assert result.convert("RGB").crop((x,y,x+source.width,y+source.height)).tobytes()==source.tobytes()
    regions=[[(l+x)/w,(t+y)/h,(r+x)/w,(b+y)/h] for l,t,r,b in recipe["headlights"]]
    output.mkdir(parents=True,exist_ok=True)
    photo=output/(recipe["color"]+".webp")
    result.save(photo,quality=90)
    with Image.open(photo) as decoded:
        check_photo(decoded,regions,recipe["vehicleType"])
        if decoded.getchannel("A").tobytes()!=alpha.tobytes():
            raise ValueError("Alpha changed during WebP encoding")
    if photo.stat().st_size>360*1024:raise ValueError("Photo exceeds size limit")
    report={"id":recipe["id"],"variantId":recipe["variantId"],"color":recipe["color"],
            "sourceSha256":recipe["sourceSha256"],"sha256":hashlib.sha256(photo.read_bytes()).hexdigest(),
            "headlightRegions":regions,"bytes":photo.stat().st_size,"reviewed":False,"rightsVerified":False}
    (output/"review.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    print(json.dumps(report))
if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("staged",type=Path);p.add_argument("recipe",type=Path);p.add_argument("output",type=Path)
    a=p.parse_args()
    render(a.staged,json.loads(a.recipe.read_text(encoding="utf-8")),a.output)
