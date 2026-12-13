import importlib.util,unittest
from pathlib import Path
from PIL import Image,ImageDraw
spec=importlib.util.spec_from_file_location("batch",Path(__file__).with_name("batch-photo-cutouts.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)

class BatchTests(unittest.TestCase):
    def test_rgb_and_alpha_preserved(self):
        src=Image.new("RGB",(100,100),(240,230,220))
        mask=Image.new("L",src.size)
        ImageDraw.Draw(mask).rectangle((10,20,90,80),fill=255)
        mask.putpixel((10,20),128)
        out,flags,area=m.cutout(src,mask)
        self.assertEqual(out.convert("RGB").crop((16,16,116,116)).tobytes(),src.tobytes())
        self.assertEqual(out.getchannel("A").crop((16,16,116,116)).tobytes(),mask.tobytes())
        self.assertEqual(out.getpixel((0,0))[3],0)
        self.assertEqual(flags,[])
    def test_empty_and_border(self):
        src=Image.new("RGB",(100,100))
        with self.assertRaises(ValueError):m.cutout(src,Image.new("L",src.size))
        mask=Image.new("L",src.size)
        ImageDraw.Draw(mask).rectangle((0,10,90,90),fill=255)
        self.assertIn("Foreground touches source edge",m.cutout(src,mask)[1])
    def test_normalize_frame_preserves_full_object_without_upscale(self):
        im=Image.new("RGBA",(1200,700))
        ImageDraw.Draw(im).rectangle((300,200,899,499),fill=(23,45,67,255))
        out,info=m.normalize_frame(im)
        self.assertEqual(out.size,(1280,800))
        self.assertEqual(info["contentSize"],[600,300])
        self.assertEqual(out.getchannel("A").getbbox(),(340,250,940,550))
        self.assertEqual(out.crop((340,250,940,550)).tobytes(),im.crop((300,200,900,500)).tobytes())
        tall=Image.new("RGBA",(100,1000),(0,0,0,255))
        framed,meta=m.normalize_frame(tall)
        self.assertEqual(meta["contentSize"],[69,688])
        self.assertEqual(framed.getpixel((0,0))[3],0)
if __name__=="__main__":unittest.main()
