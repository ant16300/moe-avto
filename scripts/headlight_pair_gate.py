"""Research-only pair rejection; thresholds require validation, not release approval."""
import numpy as np
from scipy.ndimage import label

def accept_pair(left, right, vehicle, *, min_pixels=27, containment=0.98):
    """Return bool for aligned binary masks; vehicle must be independently predicted."""
    masks = [np.asarray(m) for m in (left, right, vehicle)]
    if any(m.ndim != 2 or m.shape != masks[0].shape or m.dtype != np.bool_ for m in masks):
        return False
    if not 0 < containment <= 1 or min_pixels < 1:
        return False
    a, b, v = masks
    if not v.any() or np.any(a & b):
        return False
    structure = np.ones((3, 3), dtype=np.uint8)
    if label(v, structure=structure)[1] != 1:
        return False
    for m in (a, b):
        area = int(m.sum())
        if area < min_pixels or label(m, structure=structure)[1] != 1:
            return False
        if np.count_nonzero(m & v) / area < containment:
            return False
    return bool(np.where(a)[1].mean() < np.where(b)[1].mean())
