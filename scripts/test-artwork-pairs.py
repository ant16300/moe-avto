import unittest
from artwork_pair_checks import check_pairs,check_photo
from PIL import Image,ImageDraw
from io import BytesIO

class PairTests(unittest.TestCase):
    def test_independent_sources(self):
        a=dict(variantId="a",color="white",sha256="a",sourceType="cc0",sourceSha256="a",generation="I")
        b=dict(a,color="black",sha256="b",sourceSha256="b")
        check_pairs([a,b])
        for rows in ([a],[a,dict(b,generation="II")],[a,dict(b,sourceSha256="a")],[a,dict(b,paintMask={})]):
            with self.assertRaises(ValueError):check_pairs(rows)
    def test_photo_geometry(self):
        im=Image.new("RGBA",(100,100))
        ImageDraw.Draw(im).rectangle((10,10,90,90),fill=(160,160,160,255))
        buf=BytesIO();im.save(buf,"WEBP",lossless=True);buf.seek(0)
        with Image.open(buf) as photo:
            check_photo(photo,[[.2,.3,.3,.4],[.7,.3,.8,.4]],"passenger")
            with self.assertRaises(ValueError):check_photo(photo,[[.2,.3,.3,.4]],"passenger")
if __name__=="__main__":unittest.main()
