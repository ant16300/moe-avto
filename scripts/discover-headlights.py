#!/usr/bin/env python3
"""Build-time headlight proposal generation. NEVER writes unreviewed masks into the APK."""
import argparse
import hashlib
import json
import pathlib
import re
import torch
from PIL import Image, ImageDraw
from transformers import AutoModelForZeroShotObjectDetection, AutoProcessor

MODEL = "IDEA-Research/grounding-dino-tiny"
REV = "a2bb814dd30d776dcf7e30523b00659f4f141c71"
p = argparse.ArgumentParser()
p.add_argument("--library", type=pathlib.Path, required=True)
p.add_argument("--out", type=pathlib.Path, required=True)
p.add_argument("--shard", type=int, required=True)
p.add_argument("--shards", type=int, default=8)
args = p.parse_args()
args.out.mkdir(parents=True, exist_ok=True)
torch.set_num_threads(2)
processor = AutoProcessor.from_pretrained(MODEL, revision=REV, trust_remote_code=False)
model = AutoModelForZeroShotObjectDetection.from_pretrained(
    MODEL, revision=REV, use_safetensors=True, trust_remote_code=False).eval()
entries = json.loads((args.library / "index.json").read_text(encoding="utf-8"))
entries = sorted(entries, key=lambda x:x["id"])[args.shard::args.shards]
report = []
sheet = None
def iou(a,b):
    w=max(0,min(a[2],b[2])-max(a[0],b[0]))
    h=max(0,min(a[3],b[3])-max(a[1],b[1]))
    inter=w*h
    return inter/max(1e-8,(a[2]-a[0])*(a[3]-a[1])+(b[2]-b[0])*(b[3]-b[1])-inter)
for i,e in enumerate(entries):
    path=args.library/e["file"]
    with Image.open(path) as src:
        im=src.convert("RGB")
    w,h=im.size
    data={"id":e["id"],"name":e["name"],"sha256":hashlib.sha256(path.read_bytes()).hexdigest(),
          "reviewed":e.get("headlightRegions",[]),"proposals":[]}
    with torch.inference_mode():
        inp=processor(images=im,text="front car headlight. rear car taillight.",
                      return_tensors="pt",size={"shortest_edge":480,"longest_edge":800})
        output=model(**inp)
        pred=processor.post_process_grounded_object_detection(output,inp.input_ids,
              threshold=0.35,text_threshold=0.25,target_sizes=[(h,w)])[0]
    labels=pred.get("text_labels",pred["labels"])
    candidates=[]
    for box,score,label in zip(pred["boxes"].tolist(),pred["scores"].tolist(),labels):
        label=str(label).lower()
        if "headlight" not in label or "tail" in label or "rear" in label:
            continue
        x1,y1,x2,y2=box
        b=[max(0,min(1,x1/w)),max(0,min(1,y1/h)),
           max(0,min(1,x2/w)),max(0,min(1,y2/h))]
        if b[2]-b[0]<0.008 or b[3]-b[1]<0.008 or (b[2]-b[0])*(b[3]-b[1])>0.25:
            continue
        candidates.append((score,b))
    for score,b in sorted(candidates,reverse=True):
        if any(iou(b,q["box"])>.45 for q in data["proposals"]):
            continue
        data["proposals"].append({"box":[round(x,5) for x in b],"score":round(score,4)})
        if len(data["proposals"])==2:
            break
    report.append(data)
    if i%24==0:
        sheet=Image.new("RGB",(1200,840),"#ffffff")
    cell=i%24
    preview=im.copy()
    preview.thumbnail((195,112))
    draw=ImageDraw.Draw(preview)
    for proposal in data["proposals"]:
        x1,y1,x2,y2=proposal["box"]
        draw.rectangle((x1*preview.width,y1*preview.height,x2*preview.width,y2*preview.height),outline="#00ff55",width=2)
    for box in data["reviewed"]:
        x1,y1,x2,y2=box
        draw.rectangle((x1*preview.width,y1*preview.height,x2*preview.width,y2*preview.height),outline="#ffcc00",width=1)
    x=cell%6*200;y=cell//6*210
    sheet.paste(preview,(x,y))
    label=ImageDraw.Draw(sheet)
    label.text((x+2,y+115),e["id"],fill="#111111")
    label.text((x+2,y+130),e["name"][:26],fill="#111111")
    if cell==23 or i==len(entries)-1:
        sheet.save(args.out/f"review-{i//24:03d}.jpg",quality=85)
    if i%25==0:
        print(f"Shard {args.shard}: {i+1}/{len(entries)}",flush=True)
    (args.out/"proposals.json").write_text(json.dumps(report,ensure_ascii=False),encoding="utf-8")
print(json.dumps({"photos":len(report),"withProposal":sum(bool(x["proposals"]) for x in report),
                  "reviewed":sum(bool(x["reviewed"]) for x in report)}))
