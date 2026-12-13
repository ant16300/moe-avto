#!/usr/bin/env python3
"""Research-only object-level scoring. Calibrate on validation, never final test."""
import math
import numpy as np
from scipy.ndimage import label, find_objects
from scipy.optimize import linear_sum_assignment


def boxes(mask, reference_side=256, min_reference_pixels=12):
    mask=np.asarray(mask,dtype=bool)
    if mask.ndim!=2 or min(mask.shape)<1:
        raise ValueError("Expected a nonempty two-dimensional mask")
    area_limit=math.ceil(min_reference_pixels*mask.size/reference_side**2)
    edge_limit=max(2,math.ceil(2*min(mask.shape)/reference_side))
    regions,_=label(mask,structure=np.ones((3,3),dtype=np.uint8))
    result=[]
    for i,area in enumerate(find_objects(regions),1):
        if area is None:
            continue
        yy,xx=area
        if xx.stop-xx.start<edge_limit or yy.stop-yy.start<edge_limit:
            continue
        if np.count_nonzero(regions[area]==i)>=area_limit:
            result.append((xx.start,yy.start,xx.stop,yy.stop))
    return result


def iou(a,b):
    intersection=max(0,min(a[2],b[2])-max(a[0],b[0]))*max(0,min(a[3],b[3])-max(a[1],b[1]))
    union=(a[2]-a[0])*(a[3]-a[1])+(b[2]-b[0])*(b[3]-b[1])-intersection
    return intersection/max(1,union)


def counts(expected,found,minimum_iou=.5):
    """Maximize valid one-to-one matches before maximizing overlap."""
    if not expected or not found:
        return dict(tp=0,fp=len(found),fn=len(expected))
    overlaps=np.array([[iou(a,b) for b in found] for a in expected])
    valid=overlaps>=minimum_iou
    reward=valid*(min(len(expected),len(found))+1+overlaps)
    rows,cols=linear_sum_assignment(reward,maximize=True)
    tp=int(valid[rows,cols].sum())
    return dict(tp=tp,fp=len(found)-tp,fn=len(expected)-tp)


def evaluate(samples,threshold):
    """Samples: (H×W integer ground truth, 3×H×W predicted probabilities)."""
    if not 0<threshold<=1:
        raise ValueError("Invalid confidence threshold")
    total={k:dict(tp=0,fp=0,fn=0) for k in (1,2)}
    accepted=unsafe=missed=images=0
    for truth,prob in samples:
        truth=np.asarray(truth)
        prob=np.asarray(prob)
        if prob.shape!=(3,*truth.shape) or not np.isfinite(prob).all():
            raise ValueError("Invalid prediction")
        pred=np.where(prob.max(0)>=threshold,prob.argmax(0),0)
        images+=1
        found_any=bad=miss=False
        for k in (1,2):
            c=counts(boxes(truth==k),boxes(pred==k))
            for key in c:
                total[k][key]+=c[key]
            found_any|=c["tp"]+c["fp"]>0
            bad|=c["fp"]>0
            miss|=c["fn"]>0
        accepted+=int(found_any)
        unsafe+=int(bad)
        missed+=int(miss)
    for c in total.values():
        c["precision"]=c["tp"]/max(1,c["tp"]+c["fp"])
        c["recall"]=c["tp"]/max(1,c["tp"]+c["fn"])
    return dict(classes=total,images=images,animated=accepted,
                unsafe_images=unsafe,missed_images=missed,
                unsafe_fraction=unsafe/max(1,accepted),
                coverage=accepted/max(1,images))


def calibrate(validation_samples,thresholds,max_unsafe=.05,min_animated=10):
    """Provisional research target; never select a threshold on test images.

    Return None if no validation threshold satisfies both safety and coverage.
    The target is not a release approval or a statistical confidence guarantee.
    """
    samples=list(validation_samples)
    results=[dict(threshold=t,**evaluate(samples,t)) for t in thresholds]
    eligible=[r for r in results if r["animated"]>=min_animated
              and r["unsafe_fraction"]<=max_unsafe]
    best=max(eligible,key=lambda r:(sum(c["tp"] for c in r["classes"].values()),
                                    -r["unsafe_images"],r["threshold"]),default=None)
    return best,results


def self_test():
    for side in (256,384):
        truth=np.zeros((side,side),dtype=np.uint8)
        start=side//4
        truth[start:start+side//8,start:start+side//8]=1
        prob=np.zeros((3,side,side),dtype=np.float32)
        prob[0]=1
        active=truth==1
        prob[0,active]=.04
        prob[1,active]=.96
        assert evaluate([(truth,prob)],.9)["classes"][1]["tp"]==1
        assert evaluate([(truth,prob)],.99)["animated"]==0
        bad=prob.copy()
        bad[0,-32:,-32:]=.2
        bad[2,-32:,-32:]=.8
        report=evaluate([(truth,bad)],.7)
        assert report["unsafe_images"]==1
        best,_=calibrate([(truth,bad)]*12,[.7,.9,.99])
        assert best["threshold"]==.9
        best,_=calibrate([(truth,bad)]*12,[.7,.99])
        assert best is None
        tiny=np.zeros_like(truth)
        tiny[:2,:2]=1
        assert not boxes(tiny)
    print("Lamp instance scorer self-tests passed")


if __name__=="__main__":
    self_test()
