"""Shared release and review mask rules. Coordinates follow Android HeadlightPhoto."""
import math
from PIL import Image, ImageChops, ImageDraw

def pixel_box(region, size):
    w, h = size
    if len(region) != 4:
        raise ValueError("Invalid lamp rectangle")
    l,t,r,b = region
    if not (0 <= l < r <= 1 and 0 <= t < b <= 1 and r-l >= .008 and b-t >= .008):
        raise ValueError("Invalid lamp rectangle")
    return (max(0,math.floor(l*w)),max(0,math.floor(t*h)),
            min(w,math.ceil(r*w)),min(h,math.ceil(b*h)))

def protect_headlights(mask, regions):
    result = mask.copy()
    draw = ImageDraw.Draw(result)
    for region in regions:
        l,t,r,b = pixel_box(region, result.size)
        draw.rectangle((l,t,r-1,b-1), fill=0)
    return result

def check_paint_mask(mask, size, regions):
    if mask.mode != "L" or mask.size != size:
        raise ValueError("Mask must be grayscale with artwork dimensions")
    lo,hi = mask.getextrema()
    if lo != 0 or hi == 0:
        raise ValueError("Mask must contain painted and protected pixels")
    if not 1 <= len(regions) <= 6:
        raise ValueError("Invalid number of headlights")
    for region in regions:
        if mask.crop(pixel_box(region,size)).getextrema()[1] != 0:
            raise ValueError("Paint mask overlaps protected headlight region")

def protected_polygons(size, polygons):
    """Rasterize explicit non-paint geometry as a hard, independent exclusion mask."""
    protected = Image.new("L", size)
    draw = ImageDraw.Draw(protected)
    for polygon in polygons:
        if len(polygon) < 3:
            raise ValueError("Invalid protected polygon")
        draw.polygon([tuple(point) for point in polygon], fill=255)
    return protected

def protect_details(mask, protected):
    if mask.mode != "L" or protected.mode != "L" or mask.size != protected.size:
        raise ValueError("Protected details must match grayscale paint mask")
    return ImageChops.multiply(mask, ImageChops.invert(protected))

def check_protected_details(mask, protected):
    if mask.mode != "L" or protected.mode != "L" or mask.size != protected.size:
        raise ValueError("Protected details must match grayscale paint mask")
    if ImageChops.multiply(mask, protected).getextrema()[1] != 0:
        raise ValueError("Paint mask overlaps protected vehicle details")

def check_release_cutout(image, mask, regions, vehicle_type):
    """Check technical release requirements; visual and rights review remain separate."""
    if image.format != "WEBP" or image.mode != "RGBA":
        raise ValueError("Release artwork must be transparent WebP")
    alpha = image.getchannel("A")
    if alpha.getextrema() != (0,255):
        raise ValueError("Artwork needs transparent background and solid foreground")
    if any(alpha.getpixel(point) != 0 for point in
           ((0,0),(image.width-1,0),(0,image.height-1),(image.width-1,image.height-1))):
        raise ValueError("Artwork must have transparent corners")
    check_paint_mask(mask, image.size, regions)
    if ImageChops.subtract(mask, alpha).getextrema()[1] != 0:
        raise ValueError("Paint extends beyond vehicle alpha")
    if vehicle_type in ("passenger","lightCommercial","commercial") and len(regions) < 2:
        raise ValueError("Road vehicle needs two separate visible headlight regions")
    boxes = []
    for region in regions:
        box = pixel_box(region, image.size)
        if alpha.crop(box).getextrema()[1] != 255:
            raise ValueError("Headlight region lacks solid foreground")
        for l,t,r,b in boxes:
            if max(l,box[0]) < min(r,box[2]) and max(t,box[1]) < min(b,box[3]):
                raise ValueError("Headlight regions overlap")
        boxes.append(box)
