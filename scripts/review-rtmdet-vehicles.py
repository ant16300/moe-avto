"""Research only: compare fixed detection thresholds on COCO validation annotations.
Annotation counts are proxies, not verified photo-suitability labels. No model is approved.
"""
import hashlib, io, json, random, time, urllib.request
from collections import defaultdict
from pathlib import Path
from zipfile import ZipFile

import numpy as np
from PIL import Image
from pycocotools import mask as mu
import torch
from huggingface_hub import hf_hub_download, HfApi
from libreyolo import LibreYOLO

REPO = "LibreYOLO/LibreRTMDett-seg"
REV = "d496ae91f672c8e6e7d552846d0cfedbdf2271aa"
FILE = "LibreRTMDett-seg.pt"
THRESHOLDS = (.25, .50, .70)
LIMIT = 30

def digest(path):
    with open(path, "rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def array(value):
    return value.detach().cpu().numpy() if hasattr(value, "detach") else np.asarray(value)

def main():
    torch.set_num_threads(2)
    torch.set_num_interop_threads(1)
    Image.MAX_IMAGE_PIXELS = 25000000
    info = HfApi().model_info(REPO, revision=REV, files_metadata=True)
    assert info.sha == REV
    entry = next(s for s in info.siblings if s.rfilename == FILE)
    assert entry.lfs and entry.size < 30000000
    weights = hf_hub_download(REPO, FILE, revision=REV)
    assert digest(weights) == entry.lfs.sha256 == "55c387ce50424e9bf1816b59f6eff7ec1ea9455db35049be46f946670c18d775"
    for name in ("LICENSE", "NOTICE", "README.md"):
        path = hf_hub_download(REPO, name, revision=REV)
        Path("candidate-" + name).write_bytes(Path(path).read_bytes())
    model = LibreYOLO(weights, device="cpu")
    with ZipFile("annotations.zip") as archive:
        data = json.loads(archive.read("annotations/instances_val2017.json"))
    categories = {x["name"]: x["id"] for x in data["categories"]}
    car_id = categories["car"]
    vehicles = {categories[x] for x in ("car", "truck", "bus", "motorcycle", "bicycle", "train")}
    annotations = defaultdict(list)
    for a in data["annotations"]:
        annotations[a["image_id"]].append(a)
    groups = defaultdict(list)
    for image in data["images"]:
        if image["license"] not in (4, 5, 7, 8):
            continue
        anns = annotations[image["id"]]
        cars = [a for a in anns if a["category_id"] == car_id]
        if any(a["iscrowd"] for a in cars):
            continue
        area = image["width"] * image["height"]
        if len(cars) == 1 and cars[0]["area"] >= .10 * area:
            group = "one_annotated_car"
        elif len(cars) >= 2 and sum(a["area"] for a in cars) >= .10 * area:
            group = "multiple_annotated_cars"
        elif not any(a["category_id"] in vehicles for a in anns):
            group = "no_annotated_vehicle"
        else:
            continue
        groups[group].append(image)
    rng = random.Random(20261214)
    records = []
    for group in ("one_annotated_car", "multiple_annotated_cars", "no_annotated_vehicle"):
        images = sorted(groups[group], key=lambda x:x["id"])
        rng.shuffle(images)
        assert len(images) >= 10, (group, len(images))
        for im in images[:LIMIT]:
            filename = f'{im["id"]:012d}.jpg'
            assert filename == im["file_name"]
            with urllib.request.urlopen("https://images.cocodataset.org/val2017/" + filename, timeout=30) as response:
                raw = response.read(12000001)
            assert len(raw) <= 12000000
            with Image.open(io.BytesIO(raw)) as source:
                image = source.convert("RGB")
            w,h = image.size
            assert (w,h) == (im["width"],im["height"])
            gt = []
            for a in annotations[im["id"]]:
                if a["category_id"] != car_id: continue
                seg = a["segmentation"]
                rle = mu.merge(mu.frPyObjects(seg,h,w)) if isinstance(seg,list) else mu.frPyObjects(seg,h,w) if isinstance(seg["counts"],list) else seg
                gt.append(mu.decode(rle).astype(bool))
            begin=time.monotonic()
            with torch.inference_mode():
                result = model(image, conf=.25, imgsz=640, device="cpu", save=False)
            elapsed=time.monotonic()-begin
            classes = array(result.boxes.cls).reshape(-1)
            scores = array(result.boxes.conf).reshape(-1)
            assert len(classes)==len(scores) and np.isfinite(scores).all()
            assert result.names[2] == "car"
            pred=[]
            if len(classes):
                assert result.masks is not None
                masks=array(result.masks.data)
                assert masks.shape == (len(classes),h,w), (masks.shape,h,w)
                for i in np.flatnonzero(classes==2):
                    mask=masks[i]>.5
                    overlaps=[float(np.logical_and(mask,g).sum()/max(1,np.logical_or(mask,g).sum())) for g in gt]
                    pred.append({"score":float(scores[i]),"bestIoU":max(overlaps,default=0.0)})
            records.append({"id":im["id"],"group":group,"license":im["license"],"source":im["coco_url"],"sourceSha256":hashlib.sha256(raw).hexdigest(),"seconds":elapsed,"predictions":pred})
            print(group,im["id"],len(pred),round(elapsed,2),flush=True)
    summary={}
    for threshold in THRESHOLDS:
        summary[str(threshold)]={}
        for group in sorted(groups):
            items=[r for r in records if r["group"]==group]
            detections=[[p for p in r["predictions"] if p["score"]>=threshold] for r in items]
            summary[str(threshold)][group]={"n":len(items),"exactlyOne":sum(len(p)==1 for p in detections),
                "correctSingleMaskIoU80":sum(len(p)==1 and p[0]["bestIoU"]>=.8 for p in detections),
                "noDetection":sum(len(p)==0 for p in detections),"multipleDetection":sum(len(p)>1 for p in detections)}
    report={"model":REPO,"revision":REV,"weightsSha256":digest(weights),"weightsBytes":Path(weights).stat().st_size,
            "annotationSha256":digest("annotations.zip"),"summary":summary,"records":records,
            "releaseApproved":False,"limitations":["COCO labels are not exhaustive suitability labels","No documents, crop, lighting or headlight acceptance established","CPU evaluation is not Android runtime parity","Threshold comparison is calibration, not an independent release test"]}
    Path("rtmdet-review.json").write_text(json.dumps(report,indent=2))
    print(json.dumps(summary,indent=2))
if __name__=="__main__":
    main()
