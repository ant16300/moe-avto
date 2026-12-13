import unittest
from PIL import Image, ImageDraw, ImageFilter
from artwork_mask_checks import (check_paint_mask, protect_headlights,
    protected_polygons, protect_details, check_protected_details, check_release_cutout)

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

    def test_details_stay_protected_after_feathering_and_repair(self):
        protected = protected_polygons((100,100),[
            [(20,20),(40,20),(40,40),(20,40)],
            [(65,65),(85,65),(85,85),(65,85)]])
        paint = protect_details(Image.new("L",(100,100),255),protected)
        expanded = paint.filter(ImageFilter.MaxFilter(13)).filter(ImageFilter.GaussianBlur(.6))
        with self.assertRaisesRegex(ValueError,"protected vehicle details"):
            check_protected_details(expanded,protected)
        result = protect_details(expanded,protected)
        check_protected_details(result,protected)
        self.assertEqual(result.getpixel((20,30)),0)
        self.assertEqual(result.getpixel((85,85)),0)
        self.assertEqual(result.getpixel((50,50)),255)
        with self.assertRaises(ValueError):
            protect_details(result,Image.new("L",(10,10)))

    def test_release_cutout_requirements(self):
        import io
        image = Image.new("RGBA",(100,100))
        ImageDraw.Draw(image).rectangle((10,10,89,89),fill=(160,160,160,255))
        stream = io.BytesIO()
        image.save(stream,"WEBP",lossless=True)
        stream.seek(0)
        with Image.open(stream) as decoded:
            lamps = [[.2,.3,.3,.4],[.7,.3,.8,.4]]
            paint = protect_headlights(decoded.getchannel("A"),lamps)
            check_release_cutout(decoded,paint,lamps,"passenger")
            with self.assertRaisesRegex(ValueError,"two separate"):
                check_release_cutout(decoded,paint,lamps[:1],"passenger")
            check_release_cutout(decoded,paint,lamps[:1],"motorcycle")
            with self.assertRaisesRegex(ValueError,"overlap"):
                check_release_cutout(decoded,paint,[lamps[0],lamps[0]],"passenger")
            with self.assertRaisesRegex(ValueError,"solid foreground"):
                check_release_cutout(decoded,paint,[[.01,.01,.05,.05],lamps[1]],"passenger")
            outside=paint.copy()
            outside.putpixel((0,0),255)
            with self.assertRaisesRegex(ValueError,"beyond vehicle alpha"):
                check_release_cutout(decoded,outside,lamps,"passenger")
            with self.assertRaisesRegex(ValueError,"transparent WebP"):
                check_release_cutout(decoded.convert("RGB"),paint,lamps,"passenger")

if __name__ == "__main__":
    unittest.main()
