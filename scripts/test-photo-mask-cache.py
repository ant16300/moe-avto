import tempfile,unittest
from pathlib import Path
from PIL import Image
from photo_mask_cache import cache_key,load_mask,save_mask

class Tests(unittest.TestCase):
    def test_exact_input_and_model(self):
        src=Image.new("RGB",(24,16),"white")
        mask=Image.new("L",src.size,128)
        key=cache_key(src,"model-a")
        self.assertNotEqual(key,cache_key(src,"model-b"))
        self.assertNotEqual(key,cache_key(Image.new("RGB",src.size,"black"),"model-a"))
        self.assertIsNone(cache_key(src,None))
        with tempfile.TemporaryDirectory() as temp:
            self.assertIsNone(load_mask(temp,key,src.size))
            save_mask(temp,key,mask)
            self.assertEqual(load_mask(temp,key,src.size).tobytes(),mask.tobytes())
            self.assertIsNone(load_mask(temp,key,(10,10)))
            (Path(temp)/key/"mask.png").write_bytes(b"damaged")
            self.assertIsNone(load_mask(temp,key,src.size))
if __name__=="__main__":unittest.main()
