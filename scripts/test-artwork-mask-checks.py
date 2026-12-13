import unittest
from PIL import Image, ImageDraw
from artwork_mask_checks import check_paint_mask, protect_headlights

class MaskTests(unittest.TestCase):
    def test_overlap_rejected_and_removed(self):
        mask = Image.new("L",(100,100))
        ImageDraw.Draw(mask).rectangle((10,10,89,89),fill=255)
        lamps = [[.2,.3,.4,.5],[.7,.3,.8,.5]]
        with self.assertRaisesRegex(ValueError,"headlight"):
            check_paint_mask(mask,mask.size,lamps)
        protected = protect_headlights(mask,lamps)
        check_paint_mask(protected,protected.size,lamps)
        self.assertEqual(protected.getpixel((20,30)),0)
        self.assertEqual(protected.getpixel((60,60)),255)
        self.assertEqual(mask.getpixel((20,30)),255)

    def test_invalid_masks(self):
        for mask in [Image.new("L",(100,100)),Image.new("L",(100,100),255),Image.new("RGB",(100,100))]:
            with self.assertRaises(ValueError):
                check_paint_mask(mask,(100,100),[[.2,.3,.4,.5]])

if __name__ == "__main__":
    unittest.main()
