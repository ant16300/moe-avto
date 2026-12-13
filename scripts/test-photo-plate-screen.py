import unittest
from photo_plate_screen import candidate_boxes,PlateScreen
from PIL import Image

class Tests(unittest.TestCase):
    def test_candidate_clipping_and_deduplication(self):
        self.assertEqual(candidate_boxes([(10,20,60,15),(10,20,60,15),(-4,20,30,10),(80,90,30,10),(5,5,12,5),(10,10,30,30)],100,100),[[0,20,26,30],[10,20,70,35],[80,90,100,100]])
    def test_empty_image(self):
        self.assertEqual(PlateScreen().detect(Image.new("RGB",(256,256),"white")),[])
if __name__=="__main__":unittest.main()
