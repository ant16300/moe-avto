"""Conservative review-only object screen; no automated content approval."""
MODEL="facebook/detr-resnet-50"
REVISION="ebd66332d81f2ee6d9fbfefd0235026b46a381d0"
VEHICLES={"car","truck","bus","motorcycle"}

def area(box):
    return max(0,box[2]-box[0])*max(0,box[3]-box[1])

def intersection(a,b):
    return area((max(a[0],b[0]),max(a[1],b[1]),min(a[2],b[2]),min(a[3],b[3])))

def screen(detections,final=False):
    cars=[d for d in detections if d["label"] in VEHICLES and d["score"]>=.35 and area(d["box"])>0]
    people=[d for d in detections if d["label"]=="person" and d["score"]>=.30 and area(d["box"])>0]
    cars.sort(key=lambda d:area(d["box"]),reverse=True)
    flags=[]
    if not cars:
        flags.append("No vehicle detected")
    if final:
        if len(cars)>1:flags.append("Multiple vehicles detected in cutout")
        if people:flags.append("Person detected in cutout")
    elif cars:
        primary=cars[0]["box"]
        if any(intersection(primary,d["box"])/area(d["box"])>=.20 for d in cars[1:]):
            flags.append("Overlapping vehicles in source")
        if any(intersection(primary,d["box"])/area(d["box"])>=.20 for d in people):
            flags.append("Person overlapping primary vehicle in source")
    return flags

def source_blockers(flags):
    # A bounding rectangle includes background beyond the vehicle outline.
    # Overlapping car boxes alone do not prove contamination of the cutout.
    return [flag for flag in flags if flag!="Overlapping vehicles in source"]

class Detector:
    def __init__(self):
        import torch
        from transformers import AutoImageProcessor,AutoModelForObjectDetection
        self.torch=torch
        torch.set_num_threads(2)
        self.processor=AutoImageProcessor.from_pretrained(MODEL,revision=REVISION,use_fast=False,trust_remote_code=False)
        self.model=AutoModelForObjectDetection.from_pretrained(MODEL,revision=REVISION,use_safetensors=True,trust_remote_code=False).eval()
    def detect(self,image):
        tensor=self.processor(images=image.convert("RGB"),return_tensors="pt")
        with self.torch.inference_mode():
            output=self.model(**tensor)
        result=self.processor.post_process_object_detection(output,threshold=.25,target_sizes=[(image.height,image.width)])[0]
        rows=[]
        for score,label,box in zip(result["scores"],result["labels"],result["boxes"]):
            name=self.model.config.id2label[int(label)]
            if name in VEHICLES or name=="person":
                rows.append({"label":name,"score":round(float(score),4),"box":[round(float(v),2) for v in box]})
        return rows
