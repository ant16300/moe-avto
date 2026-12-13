#!/usr/bin/env python3
"""Review-only batch foreground extraction. No color transforms, no automatic approval."""
import argparse,hashlib,json,time,os
from pathlib import Path
from PIL import Image,ImageDraw,ImageOps

def cutout(source,mask):
    if source.mode!="RGB" or mask.mode!="L" or source.size!=mask.size:
        raise ValueError("RGB source and same-size grayscale alpha required")
    if mask.getextrema()[1]<230:
        raise ValueError("No solid foreground")
    box=mask.point(lambda p:255 if p>=16 else 0).getbbox()
    if not box:raise ValueError("Empty foreground")
    x0,y0,x1,y1=box
    w,h=source.size
    flags=[]
    if x0<=2 or y0<=2 or x1>=w-2 or y1>=h-2:flags.append("Foreground touches source edge")
    area=mask.point(lambda p:255 if p>=128 else 0).histogram()[255]/(w*h)
    if not .12<=area<=.90:flags.append("Unusual foreground area")
    # Keep original coordinates, with padding to make transparent corners.
    pad=16
    result=Image.new("RGB",(w+2*pad,h+2*pad))
    result.paste(source,(pad,pad))
    alpha=Image.new("L",result.size)
    alpha.paste(mask,(pad,pad))
    assert result.crop((pad,pad,pad+w,pad+h)).tobytes()==source.tobytes()
    result.putalpha(alpha)
    return result,flags,area

def normalize_frame(image):
    """Fit the entire extracted object into a common 1280x800 transparent frame.
    No recoloring, stretching, threshold clipping, or artificial upscaling."""
    if image.mode!="RGBA":raise ValueError("RGBA cutout required")
    box=image.getchannel("A").getbbox()
    if not box:raise ValueError("Empty cutout")
    cropped=image.crop(box)
    # Reserve 5% horizontal and 7% vertical margins on each side.
    cropped.thumbnail((1152,688),Image.Resampling.LANCZOS)
    frame=Image.new("RGBA",(1280,800))
    offset=((1280-cropped.width)//2,(800-cropped.height)//2)
    frame.paste(cropped,offset)
    return frame,{"cropBox":list(box),"contentSize":list(cropped.size),"offset":list(offset)}

def composite(image,color):
    background=Image.new("RGBA",image.size,color)
    background.alpha_composite(image)
    return background.convert("RGB")

def contact_sheet(items,out):
    width=360;height=246
    sheet=Image.new("RGB",(width*3,height*len(items)),"#202529")
    draw=ImageDraw.Draw(sheet)
    for i,(label,src,cut) in enumerate(items):
        for j,im in enumerate((src,composite(cut,"#f4f4f4"),composite(cut,"#202529"))):
            im=ImageOps.contain(im,(width-12,height-35))
            sheet.paste(im,(j*width+(width-im.width)//2,i*height+24))
        draw.text((8,i*height+5),label,fill="white")
    sheet.save(out,quality=92)

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("staged",type=Path);parser.add_argument("output",type=Path)
    parser.add_argument("--object-screen",action="store_true")
    parser.add_argument("--plate-screen",action="store_true")
    parser.add_argument("--mask-cache",type=Path)
    args=parser.parse_args()
    if "assets" in args.output.resolve().parts:raise SystemExit("Review only, never APK assets")
    args.output.mkdir(parents=True,exist_ok=True)
    from rembg import new_session,remove
    detector=None
    if args.object_screen:
        from photo_object_screen import Detector,screen,source_blockers
        detector=Detector()
    plate_screen=None
    if args.plate_screen:
        from photo_plate_screen import PlateScreen
        plate_screen=PlateScreen()
    from photo_mask_cache import fingerprint,cache_key,load_mask,save_mask
    model_path=Path(os.environ.get("U2NET_HOME",str(Path.home()/".u2net")))/"birefnet-general.onnx"
    model_fingerprint=fingerprint(model_path) if args.mask_cache else None
    session=None
    records=[];items=[];seen=set()
    for row in json.loads((args.staged/"review.json").read_text(encoding="utf-8")):
        report={"source":row.get("source"),"model":row.get("model"),"sourceSha256":row.get("sourceSha256"),
                "visualApproved":False,"rightsVerified":False,"headlightsReviewed":False,"releaseApproved":False,
                "contentReview":None}
        start=time.monotonic()
        try:
            if row.get("status")!="staged_unreviewed":raise ValueError("Source staging failed")
            if row["sourceSha256"] in seen:raise ValueError("Duplicate original")
            seen.add(row["sourceSha256"])
            name=row["preview"]
            if Path(name).name!=name:raise ValueError("Invalid preview path")
            data=(args.staged/name).read_bytes()
            if hashlib.sha256(data).hexdigest()!=row["previewSha256"]:raise ValueError("Preview hash mismatch")
            import io
            with Image.open(io.BytesIO(data)) as original:
                src=original.convert("RGB")
            src.thumbnail((1200,1200),Image.Resampling.LANCZOS)
            if detector is not None:
                source_detections=detector.detect(src)
                source_flags=screen(source_detections)
                report["sourceDetections"]=source_detections
                report["sourceObjectFlags"]=source_flags
                blockers=source_blockers(source_flags)
                if blockers:
                    report.update(status="held_for_visual_review",flags=source_flags,seconds=round(time.monotonic()-start,2))
                    records.append(report)
                    print(json.dumps(report,ensure_ascii=False),flush=True)
                    continue
            key=cache_key(src,model_fingerprint) if args.mask_cache else None
            mask=load_mask(args.mask_cache,key,src.size) if key else None
            report["maskCacheHit"]=mask is not None
            if mask is None:
                if session is None:
                    session=new_session("birefnet-general",providers=["CPUExecutionProvider"])
                    if args.mask_cache and model_fingerprint is None:
                        model_fingerprint=fingerprint(model_path)
                mask=remove(src,session=session,only_mask=True,post_process_mask=False)
                if args.mask_cache:
                    key=cache_key(src,model_fingerprint)
                    save_mask(args.mask_cache,key,mask)
            result,flags,area=cutout(src,mask)
            flags.extend(report.get("sourceObjectFlags",[]))
            result, framing=normalize_frame(result)
            if framing["contentSize"][0]<800:flags.append("Low effective vehicle width")
            key=row["sourceSha256"][:16]
            path=args.output/(key+".webp")
            result.save(path,quality=92,method=4)
            with Image.open(path) as decoded:
                if decoded.getchannel("A").tobytes()!=result.getchannel("A").tobytes():
                    raise ValueError("Encoded alpha changed")
            if detector is not None:
                with Image.open(path) as decoded:
                    encoded=decoded.convert("RGBA")
                final_detections=detector.detect(composite(encoded,"#f4f4f4"))
                final_flags=screen(final_detections,final=True)
                dark_detections=detector.detect(composite(encoded,"#202529"))
                final_flags=list(dict.fromkeys(final_flags+screen(dark_detections,final=True)))
                report["finalDetections"]=final_detections
                report["finalDarkDetections"]=dark_detections
                report["finalObjectFlags"]=final_flags
                flags.extend(final_flags)
            if plate_screen is not None:
                # Inspect the exact encoded file, not just the intermediate buffer.
                with Image.open(path) as decoded:
                    plate_boxes=plate_screen.detect(composite(decoded.convert("RGBA"),"#f4f4f4"))
                report["plateCandidates"]=plate_boxes
                report["plateScreenStatus"]="review_required" if plate_boxes else "no_candidate_detected"
                if plate_boxes:flags.append("Potential license plate region; check for any readable symbols")
            if path.stat().st_size>360*1024:flags.append("File exceeds size limit")
            report.update(status="held_for_visual_review" if report.get("finalObjectFlags") or report.get("plateCandidates") else "needs_visual_review",file=path.name,sha256=hashlib.sha256(path.read_bytes()).hexdigest(),
                          sizeBytes=path.stat().st_size,foregroundFraction=round(area,3),flags=flags,
                          headlightRegions=[],color="unverified",dimensions=list(result.size),framing=framing)
            items.append((key,src,result))
        except Exception as error:
            report.update(status="failed",error=str(error))
        report["seconds"]=round(time.monotonic()-start,2)
        records.append(report)
        print(json.dumps(report,ensure_ascii=False),flush=True)
    (args.output/"batch-review.json").write_text(json.dumps(records,ensure_ascii=False,indent=2)+"\n",encoding="utf-8")
    for start in range(0,len(items),6):
        contact_sheet(items[start:start+6],args.output/f"comparison-{start//6+1}.jpg")
    if not items and not any(r.get("status")=="held_for_visual_review" for r in records):raise SystemExit("No successful cutouts or screened candidates")
if __name__=="__main__":main()
