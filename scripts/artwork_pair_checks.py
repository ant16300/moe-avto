"""Independent white and black source images; no recoloring or paint masks."""
from collections import defaultdict

IDENTITY=("brand","model","generation","phase","market","bodyType","yearFrom","yearTo","vehicleType")

CONTENT_CHECKS=("singleVehicle","noPeople","noVisiblePlateText","cleanBackground",
                "completeVehicle","correctIdentity","correctColor","headlightsChecked","lightDarkChecked")

def check_content_review(entry):
    review=entry.get("contentReview")
    if (not isinstance(review,dict) or not entry.get("sha256") or
        review.get("sha256")!=entry["sha256"] or
        any(review.get(key) is not True for key in CONTENT_CHECKS)):
        raise ValueError("Missing or failed final image content review: "+str(entry.get("id","unknown")))

def check_pairs(entries):
    groups=defaultdict(list)
    for e in entries:
        if e.get("color") not in ("white","black") or "paintMask" in e or not e.get("variantId"):
            raise ValueError("Invalid independent photo entry")
        check_content_review(e)
        groups[e["variantId"]].append(e)
    for key, pair in groups.items():
        if len(pair)!=2 or {e["color"] for e in pair}!={"white","black"}:
            raise ValueError("Incomplete color pair: "+key)
        if any(pair[0].get(k)!=pair[1].get(k) for k in IDENTITY):
            raise ValueError("Mismatched vehicle identity: "+key)
        if pair[0]["sha256"]==pair[1]["sha256"]:
            raise ValueError("Identical images in pair: "+key)
        if all(e.get("sourceType")!="generated" for e in pair):
            if pair[0].get("sourceSha256")==pair[1].get("sourceSha256"):
                raise ValueError("Reused source in pair: "+key)

def check_photo(image, regions, vehicle_type):
    from artwork_mask_checks import pixel_box
    if image.format!="WEBP" or image.mode!="RGBA":
        raise ValueError("Transparent WebP required")
    alpha=image.getchannel("A")
    if alpha.getextrema()!=(0,255) or any(alpha.getpixel(p)!=0 for p in ((0,0),(image.width-1,0),(0,image.height-1),(image.width-1,image.height-1))):
        raise ValueError("Transparent background required")
    minimum=2 if vehicle_type in ("passenger","lightCommercial","commercial") else 1
    if not minimum<=len(regions)<=6:
        raise ValueError("Insufficient visible headlights")
    boxes=[]
    for region in regions:
        box=pixel_box(region,image.size)
        if alpha.crop(box).getextrema()[0]<250:
            raise ValueError("Headlight rectangle extends outside nearly opaque vehicle pixels")
        if any(max(l,box[0])<min(r,box[2]) and max(t,box[1])<min(b,box[3]) for l,t,r,b in boxes):
            raise ValueError("Overlapping headlights")
        boxes.append(box)
