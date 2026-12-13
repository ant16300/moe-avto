import unittest
from artwork_pair_checks import check_pairs,check_photo,check_content_review,CONTENT_CHECKS
from PIL import Image,ImageDraw
from io import BytesIO

class PairTests(unittest.TestCase):
    def test_independent_sources(self):
        a=dict(variantId="a",color="white",sha256="a",sourceType="cc0",sourceSha256="a",generation="I")
        b=dict(a,color="black",sha256="b",sourceSha256="b")
        for entry in (a,b):entry["contentReview"]=dict.fromkeys(CONTENT_CHECKS,True)|{"sha256":entry["sha256"]}
        check_pairs([a])
        second=dict(a,variantId="b",generation="II",sha256="b",sourceSha256="b",contentReview=dict(b["contentReview"]))
        check_pairs([a,second])
        for rows in ([b],[a,b],[a,a],[a,dict(second,variantId="a")],[a,dict(second,generation="I")],[a,dict(second,sourceSha256="a")],[dict(a,paintMask={})]):
            with self.assertRaises(ValueError):check_pairs(rows)
    def test_content_review_is_explicit_and_bound_to_file(self):
        entry={"id":"test","sha256":"a","contentReview":dict.fromkeys(CONTENT_CHECKS,True)|{"sha256":"a"}}
        check_content_review(entry)
        for key in CONTENT_CHECKS:
            for bad in (False,None,"true",1):
                with self.assertRaises(ValueError):
                    check_content_review(dict(entry,contentReview=dict(entry["contentReview"],**{key:bad})))
            missing=dict(entry["contentReview"]);del missing[key]
            with self.assertRaises(ValueError):check_content_review(dict(entry,contentReview=missing))
        with self.assertRaises(ValueError):check_content_review(dict(entry,sha256="b"))
        with self.assertRaises(ValueError):check_content_review({"sha256":"a"})
    def test_photo_geometry(self):
        im=Image.new("RGBA",(100,100))
        ImageDraw.Draw(im).rectangle((10,10,90,90),fill=(160,160,160,255))
        buf=BytesIO();im.save(buf,"WEBP",lossless=True);buf.seek(0)
        with Image.open(buf) as photo:
            check_photo(photo,[[.2,.3,.3,.4],[.7,.3,.8,.4]],"passenger")
            with self.assertRaises(ValueError):check_photo(photo,[[.2,.3,.3,.4]],"passenger")
    def test_headlight_requires_nearly_opaque_entire_region(self):
        im=Image.new("RGBA",(100,100))
        draw=ImageDraw.Draw(im)
        draw.rectangle((10,10,90,90),fill=(160,160,160,255))
        draw.rectangle((20,30,29,39),fill=(160,160,160,254))
        regions=[[.2,.3,.3,.4],[.7,.3,.8,.4]]
        def validate():
            buf=BytesIO();im.save(buf,"WEBP",lossless=True);buf.seek(0)
            with Image.open(buf) as photo:check_photo(photo,regions,"passenger")
        validate()
        im.putpixel((22,32),(160,160,160,100))
        with self.assertRaises(ValueError):validate()
if __name__=="__main__":unittest.main()
