import unittest
from commons_photo_license import source_params,check_license
class Tests(unittest.TestCase):
    def test_file_references(self):
        for url in ("https://commons.wikimedia.org/w/index.php?curid=185230512","https://commons.wikimedia.org/wiki/Special:Redirect/page/185230512"):
            self.assertEqual(source_params(url),{"pageids":"185230512"})
        self.assertEqual(source_params("https://commons.wikimedia.org/wiki/File:Test.jpg"),{"titles":"File:Test.jpg"})
        for url in ("https://example.org/wiki/File:Test.jpg","https://commons.wikimedia.org/w/index.php?curid=1&x=2","https://commons.wikimedia.org/wiki/Special:Redirect/page/abc"):
            with self.assertRaises(ValueError):source_params(url)
    def test_by_opt_in_and_metadata(self):
        meta=dict(LicenseShortName="CC BY 4.0",LicenseUrl="https://creativecommons.org/licenses/by/4.0/",AttributionRequired="true",Artist="Author",Credit="Own work")
        check_license(meta,"CC BY 4.0",True)
        with self.assertRaises(ValueError):check_license(meta,"CC BY 4.0")
        for key,value in (("LicenseShortName","CC BY-SA 4.0"),("LicenseUrl","https://creativecommons.org/licenses/by-nc/4.0/"),("Artist",""),("Credit","Unknown"),("AttributionRequired","false")):
            with self.assertRaises(ValueError):check_license(dict(meta,**{key:value}),"CC BY 4.0",True)
        check_license(dict(meta,LicenseShortName="CC0",LicenseUrl="https://creativecommons.org/publicdomain/zero/1.0/",AttributionRequired="false"),"CC0")
    def test_sa_separate_opt_in_and_review_only(self):
        meta=dict(LicenseShortName="CC BY-SA 4.0",LicenseUrl="https://creativecommons.org/licenses/by-sa/4.0/",AttributionRequired="true",Artist="Author",Credit="Own work")
        check_license(meta,"CC BY-SA 4.0",allow_sa=True)
        for kwargs in ({},{"allow_by":True}):
            with self.assertRaises(ValueError):check_license(meta,"CC BY-SA 4.0",**kwargs)
        for bad in (dict(meta,Credit="External"),dict(meta,LicenseUrl="https://creativecommons.org/licenses/by-nc-sa/4.0/")):
            with self.assertRaises(ValueError):check_license(bad,"CC BY-SA 4.0",allow_sa=True)
if __name__=="__main__":unittest.main()
