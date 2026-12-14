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
from libreyolo import LibreYOLO, LibreSAM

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
    sam_repo = "LibreYOLO/LibreMobileSAM"
    sam_rev = "b4dea80585b935c12d4243d604abd222645d8845"
    sam_file = "LibreMobileSAM.pt"
    sam_info = HfApi().model_info(sam_repo, revision="main", files_metadata=True)
    assert sam_info.sha == sam_rev
    sam_entry = next(x for x in sam_info.siblings if x.rfilename == sam_file)
    sam_weights = hf_hub_download(sam_repo, sam_file, revision="main")
    assert Path(sam_weights).parent.name == sam_rev
    assert sam_entry.lfs and sam_entry.size < 50000000
    assert digest(sam_weights) == sam_entry.lfs.sha256 == "79f09a3671f38696d45da0aed49ef382fde2efd1bc966d172ac9822b952e35fe"
    for name in ("LICENSE", "NOTICE", "README.md"):
        path = hf_hub_download(sam_repo, name, revision=sam_rev)
        Path("sam-" + name).write_bytes(Path(path).read_bytes())
    # Factory uses the audited main snapshot in the local HF cache.
    sam = LibreSAM("mobilesam", device="cpu", multimask=False)
    assert HfApi().model_info(sam_repo, revision="main").sha == sam_rev
    # Keep validation images first. Training-set images are only a diagnostic
    # fallback: pretrained COCO weights may already have seen those images.
    groups = defaultdict(list)
    annotations = {}
    with ZipFile("annotations.zip") as archive:
        for split in ("val2017", "train2017"):
            if all(len(groups[g]) >= LIMIT for g in ("one_annotated_car", "multiple_annotated_cars", "no_annotated_vehicle")):
                break
            data = json.loads(archive.read("annotations/instances_" + split + ".json"))
            categories = {x["name"]: x["id"] for x in data["categories"]}
            car_id = categories["car"]
            vehicles = {categories[x] for x in ("car", "truck", "bus", "motorcycle", "bicycle", "train")}
            eligible = {x["id"]: x for x in data["images"] if x["license"] in (4, 5, 7, 8)}
            split_annotations = defaultdict(list)
            for a in data["annotations"]:
                if a["image_id"] in eligible:
                    split_annotations[a["image_id"]].append(a)
            candidates = defaultdict(list)
            for image in eligible.values():
                anns = split_annotations[image["id"]]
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
                candidates[group].append(image)
            print(split, "eligible counts", {g:len(v) for g,v in candidates.items()}, flush=True)
            for group, items in candidates.items():
                items.sort(key=lambda x:x["id"])
                random.Random(20261214).shuffle(items)
                for im in items[:max(0,LIMIT-len(groups[group]))]:
                    item = dict(im, sourceSplit=split)
                    groups[group].append(item)
                    annotations[(split,im["id"])] = split_annotations[im["id"]]
            del data, eligible, split_annotations, candidates
    rng = random.Random(20261214)
    records = []
    for group in ("one_annotated_car", "multiple_annotated_cars", "no_annotated_vehicle"):
        images = sorted(groups[group], key=lambda x:x["id"])
        rng.shuffle(images)
        assert len(images) >= 10, (group, len(images))
        for im in images[:LIMIT]:
            filename = f'{im["id"]:012d}.jpg'
            assert filename == im["file_name"]
            with urllib.request.urlopen("https://s3.amazonaws.com/images.cocodataset.org/" + im["sourceSplit"] + "/" + filename, timeout=30) as response:
                raw = response.read(12000001)
            assert len(raw) <= 12000000
            with Image.open(io.BytesIO(raw)) as source:
                image = source.convert("RGB")
            w,h = image.size
            assert (w,h) == (im["width"],im["height"])
            gt = []
            for a in annotations[(im["sourceSplit"],im["id"])]:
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
            # Refine only when the detector yields one candidate at a fixed
            # threshold. Never use ground truth to prompt or select a mask.
            car_indices = np.flatnonzero(classes == 2)
            chosen = set()
            for threshold in THRESHOLDS:
                indices = [int(i) for i in car_indices if scores[i] >= threshold]
                if len(indices)==1: chosen.add(indices[0])
            refined_seconds = 0.0
            if chosen:
                started = time.monotonic()
                boxes = array(result.boxes.xyxy)
                sam.set_image(image)
                try:
                    for i in sorted(chosen):
                        box = boxes[i].astype(float)
                        assert np.isfinite(box).all()
                        box = np.clip(box,[0,0,0,0],[w,h,w,h])
                        assert box[2]>box[0] and box[3]>box[1]
                        with torch.inference_mode():
                            refined = sam.predict(bboxes=box.tolist(),conf=0.0,multimask=False)
                        assert refined.masks is not None
                        refined_masks = array(refined.masks.data)
                        assert refined_masks.shape == (1,h,w), (refined_masks.shape,h,w)
                        refined_mask = refined_masks[0]>.5
                        overlaps=[float(np.logical_and(refined_mask,g).sum()/max(1,np.logical_or(refined_mask,g).sum())) for g in gt]
                        pred[list(car_indices).index(i)]["refinedIoU"] = max(overlaps,default=0.0)
                finally:
                    sam.reset_image()
                refined_seconds=time.monotonic()-started
            records.append({"refineSeconds":refined_seconds,"id":im["id"],"group":group,"sourceSplit":im["sourceSplit"],"license":im["license"],"source":im["coco_url"],"sourceSha256":hashlib.sha256(raw).hexdigest(),"seconds":elapsed,"predictions":pred})
            print(group,im["id"],len(pred),round(elapsed,2),flush=True)
    summary={}
    for threshold in THRESHOLDS:
        summary[str(threshold)]={}
        for group in sorted(groups):
            items=[r for r in records if r["group"]==group]
            detections=[[p for p in r["predictions"] if p["score"]>=threshold] for r in items]
            summary[str(threshold)][group]={"n":len(items),"exactlyOne":sum(len(p)==1 for p in detections),
                "correctSingleMaskIoU80":sum(len(p)==1 and p[0]["bestIoU"]>=.8 for p in detections),
                "correctRefinedMaskIoU80":sum(len(p)==1 and p[0].get("refinedIoU",0)>=.8 for p in detections),
                "noDetection":sum(len(p)==0 for p in detections),"multipleDetection":sum(len(p)>1 for p in detections)}
    by_split = {}
    for threshold in THRESHOLDS:
        by_split[str(threshold)] = {}
        for split in ("val2017","train2017"):
            by_split[str(threshold)][split] = {}
            for group in sorted(groups):
                items = [r for r in records if r["sourceSplit"] == split and r["group"] == group]
                detections = [[p for p in r["predictions"] if p["score"] >= threshold] for r in items]
                by_split[str(threshold)][split][group] = {"n":len(items),"exactlyOne":sum(len(p)==1 for p in detections),"correctSingleMaskIoU80":sum(len(p)==1 and p[0]["bestIoU"]>=.8 for p in detections)}
    report={"samRevision":sam_rev,"samWeightsSha256":digest(sam_weights),"bySplit":by_split,"model":REPO,"revision":REV,"weightsSha256":digest(weights),"weightsBytes":Path(weights).stat().st_size,
            "annotationSha256":digest("annotations.zip"),"summary":summary,"records":records,
            "releaseApproved":False,"limitations":["COCO labels are not exhaustive suitability labels","Train2017 fallback may overlap pretraining and is diagnostic only; not independent validation","No documents, crop, lighting or headlight acceptance established","CPU evaluation is not Android runtime parity","Threshold comparison is calibration, not an independent release test"]}
    Path("sam-refinement-review.json").write_text(json.dumps(report,indent=2))
    print(json.dumps(summary,indent=2))
if __name__=="__main__":
    main()
