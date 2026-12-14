#!/usr/bin/env python3
"""Research-only conservative front-lamp pair acceptance; not a trained model."""
import math
from dataclasses import dataclass
import numpy as np
from scipy.ndimage import label, find_objects
from scipy.optimize import linear_sum_assignment


@dataclass(frozen=True)
class Policy:
    pixel_threshold: float = .90
    mean_confidence: float = .95
    containment: float = .98
    min_separation: float = .15
    max_vertical_offset: float = .25
    max_area_ratio: float = 6.
    max_component_fraction: float = .12


def components(mask):
    """Return all non-tiny 8-connected regions; do not silently pick top two."""
    region, n = label(mask, structure=np.ones((3, 3), dtype=np.uint8))
    minimum = max(4, math.ceil(12 * mask.size / 256**2))
    out = []
    for i, sl in enumerate(find_objects(region), 1):
        if sl is None:
            continue
        yy, xx = np.where(region[sl] == i)
        if len(xx) < minimum:
            continue
        yy, xx = yy + sl[0].start, xx + sl[1].start
        out.append((yy, xx))
    return out


def select(prob, vehicle, policy=Policy()):
    """prob: 3xHxW probabilities; vehicle: predicted single-car HxW mask.
    Vehicle identity and number of cars must be independently confirmed upstream.
    Returns (reason, list of pixel regions); no partial or guessed pair.
    """
    prob = np.asarray(prob)
    vehicle = np.asarray(vehicle)
    if (vehicle.ndim != 2 or not vehicle.size or
            prob.shape != (3, *vehicle.shape) or
            not np.isfinite(prob).all() or np.any(prob < 0) or np.any(prob > 1) or
            not np.allclose(prob.sum(0), 1, atol=1e-4) or
            not np.isin(vehicle, [0, 1]).all()):
        return "invalid_input", []
    vehicle = vehicle.astype(bool)
    vy, vx = np.where(vehicle)
    if not len(vx):
        return "no_vehicle", []
    width, height = int(vx.max()-vx.min()+1), int(vy.max()-vy.min()+1)
    if min(width, height) < 8:
        return "small_vehicle", []
    predicted = np.where(prob.max(0) >= policy.pixel_threshold, prob.argmax(0), 0)
    front = components(predicted == 1)
    if len(front) != 2:
        return "ambiguous_front_pair", []
    if components(predicted == 2):
        return "conflicting_rear_lamps", []
    for y, x in front:
        if float(vehicle[y, x].mean()) < policy.containment:
            return "outside_vehicle", []
        if float(prob[1, y, x].mean()) < policy.mean_confidence:
            return "low_confidence", []
        if len(x) / len(vx) > policy.max_component_fraction:
            return "oversized_lamp", []
    (y1, x1), (y2, x2) = front
    if abs(x1.mean()-x2.mean()) / width < policy.min_separation:
        return "insufficient_separation", []
    if abs(y1.mean()-y2.mean()) / height > policy.max_vertical_offset:
        return "inconsistent_height", []
    if max(len(x1), len(x2)) / min(len(x1), len(x2)) > policy.max_area_ratio:
        return "inconsistent_area", []
    return "accepted", sorted(front, key=lambda r: r[1].mean())


def evaluate(samples, policy=Policy()):
    """Samples: (independent front-instance masks, suitable bool, prob, predicted vehicle).
    Ground truth is used only for scoring, never for select().
    An accepted unsuitable image counts as wrong even if one lamp matches.
    """
    total = eligible = accepted = correct = false = 0
    reasons = {}
    for reference, suitable, prob, vehicle in samples:
        total += 1
        ref = [np.asarray(r, dtype=bool) for r in reference]
        if any(r.shape != np.asarray(vehicle).shape or not r.any() for r in ref):
            raise ValueError("Invalid reference")
        if suitable and len(ref) != 2:
            raise ValueError("Suitable image requires two independently annotated front lamps")
        eligible += int(suitable)
        reason, found = select(prob, vehicle, policy)
        reasons[reason] = reasons.get(reason, 0) + 1
        if reason != "accepted":
            continue
        accepted += 1
        ok = False
        if suitable:
            masks = []
            for y, x in found:
                m = np.zeros_like(ref[0]); m[y, x] = True
                masks.append(m)
            overlap = np.array([[np.count_nonzero(a & b) / np.count_nonzero(a | b)
                                 for b in masks] for a in ref])
            rows, cols = linear_sum_assignment(overlap, maximize=True)
            ok = bool(np.all(overlap[rows, cols] >= .5))
        correct += int(ok)
        false += int(not ok)
    return dict(images=total, suitable=eligible, accepted=accepted,
                correct_pairs=correct, false_pairs=false,
                false_fraction=false/accepted if accepted else None,
                suitable_coverage=correct/eligible if eligible else None,
                reasons=reasons, releaseApproved=False)


def self_test():
    h=w=128
    car=np.zeros((h,w),dtype=bool)
    car[28:100,12:116]=True
    a=np.zeros_like(car); a[62:70,24:40]=True
    b=np.zeros_like(car); b[61:69,88:104]=True
    def probs(front, rear=None, confidence=.98):
        p=np.zeros((3,h,w),np.float32); p[0]=1
        p[0,front]=1-confidence; p[1,front]=confidence
        if rear is not None:
            p[:,rear]=0; p[0,rear]=.02; p[2,rear]=.98
        return p
    good=probs(a|b)
    assert select(good,car)[0]=="accepted"
    assert select(probs(a),car)[0]=="ambiguous_front_pair"
    third=np.zeros_like(car); third[40:48,60:68]=True
    assert select(probs(a|b|third),car)[0]=="ambiguous_front_pair"
    assert select(probs(a|b,third),car)[0]=="conflicting_rear_lamps"
    outside=np.zeros_like(car); outside[2:10,88:104]=True
    assert select(probs(a|outside),car)[0]=="outside_vehicle"
    assert select(probs(a|b,confidence=.92),car)[0]=="low_confidence"
    close=np.zeros_like(car); close[62:70,42:48]=True
    assert select(probs(a|close),car,Policy(min_separation=.30))[0]=="insufficient_separation"
    invalid=good.copy(); invalid[0,0,0]=np.nan
    assert select(invalid,car)[0]=="invalid_input"
    assert select(good,np.zeros_like(car))[0]=="no_vehicle"
    report=evaluate([([a,b],True,good,car),([],False,good,car),([a],False,probs(a),car)])
    assert report["accepted"]==2 and report["correct_pairs"]==1 and report["false_pairs"]==1
    assert report["false_fraction"]==.5 and report["suitable_coverage"]==1.
    print("Front lamp pair synthetic acceptance tests passed; not a real-photo quality result.")


if __name__=="__main__":
    self_test()
