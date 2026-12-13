import importlib.util
import unittest
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter

spec = importlib.util.spec_from_file_location("refine", Path(__file__).with_name("refine-artwork-contour.py"))
m = importlib.util.module_from_spec(spec)
spec.loader.exec_module(m)

class ContourTests(unittest.TestCase):
    def test_inward_never_adds_pixels_or_opacity(self):
        initial = Image.new("L", (100, 100))
        ImageDraw.Draw(initial).rectangle((20,20,80,80), fill=255)
        candidate = Image.new("L", initial.size)
        ImageDraw.Draw(candidate).rectangle((10,30,90,90), fill=255)
        result = np.asarray(m.inward_only(initial,candidate))
        baseline = np.asarray(initial.filter(ImageFilter.GaussianBlur(.6)))
        self.assertTrue(np.all(result <= baseline))
        self.assertEqual(int(result[15,50]),0)
        self.assertEqual(int(result[50,50]),255)
        self.assertTrue(np.any(result < baseline))

    def test_invalid_or_empty_mask_rejected(self):
        initial = Image.new("L", (100,100),255)
        with self.assertRaises(ValueError):
            m.inward_only(initial,Image.new("L",(100,100)))
        with self.assertRaises(ValueError):
            m.inward_only(initial,Image.new("RGB",(100,100)))

if __name__ == "__main__":
    unittest.main()
