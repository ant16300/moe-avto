"""Review-only plate-shaped region screening; never reads registration text."""
from pathlib import Path

def candidate_boxes(rectangles,width,height):
    boxes=set()
    for x,y,w,h in rectangles:
        x,y,w,h=map(int,(x,y,w,h))
        if w<24 or h<8 or not 1.5<=w/h<=7:continue
        l,t=max(0,x),max(0,y)
        r,b=min(width,x+w),min(height,y+h)
        if r>l and b>t:boxes.add((l,t,r,b))
    return [list(box) for box in sorted(boxes)]

class PlateScreen:
    def __init__(self):
        import cv2
        self.cv=cv2
        path=Path(cv2.data.haarcascades)/"haarcascade_russian_plate_number.xml"
        self.detector=cv2.CascadeClassifier(str(path))
        if self.detector.empty():raise RuntimeError("Plate screening classifier unavailable")
    def detect(self,image):
        import numpy as np
        gray=self.cv.cvtColor(np.asarray(image.convert("RGB")),self.cv.COLOR_RGB2GRAY)
        raw=self.detector.detectMultiScale(gray,scaleFactor=1.08,minNeighbors=3,minSize=(24,8))
        return candidate_boxes(raw,image.width,image.height)
