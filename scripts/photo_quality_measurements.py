"""Research measurements only; no automatic suitability decision.
Use vehicle masks from a separately validated detector. Measurements do not
prove that a vehicle is complete or that an image is free of private data.
"""
import numpy as np

def measure(rgb, vehicle_mask):
    rgb = np.asarray(rgb)
    mask = np.asarray(vehicle_mask)
    if rgb.ndim != 3 or rgb.shape[2] != 3 or rgb.dtype != np.uint8:
        raise ValueError("Expected uint8 RGB image")
    if mask.dtype != np.bool_ or mask.shape != rgb.shape[:2] or not mask.any():
        raise ValueError("Expected nonempty aligned boolean vehicle mask")
    h, w = mask.shape
    if min(h,w) < 3:
        raise ValueError("Image too small")
    y = rgb.astype(np.float32) @ np.array([.2126,.7152,.0722], dtype=np.float32)
    values = y[mask]
    # Compare only neighboring pixels inside the car, never the mask silhouette.
    dx = np.diff(y,axis=1)[mask[:,1:] & mask[:,:-1]]
    dy = np.diff(y,axis=0)[mask[1:,:] & mask[:-1,:]]
    gradients = np.concatenate((dx,dy))
    rows, cols = np.where(mask)
    return {
        "width":w, "height":h,
        "vehicle_fraction":float(mask.mean()),
        "border_pixels":{"left":int(mask[:,0].sum()),"right":int(mask[:,-1].sum()),
                         "top":int(mask[0,:].sum()),"bottom":int(mask[-1,:].sum())},
        "margins_pixels":{"left":int(cols.min()),"right":int(w-1-cols.max()),
                          "top":int(rows.min()),"bottom":int(h-1-rows.max())},
        "luma_p05":float(np.percentile(values,5)),
        "luma_p50":float(np.percentile(values,50)),
        "luma_p95":float(np.percentile(values,95)),
        "dark_fraction":float((values<=10).mean()),
        "bright_fraction":float((values>=245).mean()),
        "interior_gradient_rms":float(np.sqrt(np.mean(gradients**2))) if gradients.size else None,
        "interior_gradient_count":int(gradients.size),
    }
