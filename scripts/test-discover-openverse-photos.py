import unittest,importlib.util
from pathlib import Path
spec=importlib.util.spec_from_file_location("ov",Path(__file__).with_name("discover-openverse-photos.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class Tests(unittest.TestCase):
    def test_known_commons_and_unapproved_licenses(self):
        a=dict(title="Nissan Juke black front",license="cc0",license_url=m.LICENSE,foreign_landing_url="https://commons.wikimedia.org/wiki/File:Black_Juke.jpg")
        b=dict(a,foreign_landing_url="https://example.org/photo")
        known={m.commons_key("https://commons.wikimedia.org/wiki/File:Black%20Juke.jpg")}
        result=m.rank([a,b,b,dict(b,license="by"),dict(b,mature=True),dict(b,title="Nissan Juke white rear")],"black",known)
        self.assertEqual(len(result),1)
        self.assertFalse(result[0]["rightsVerified"])
        self.assertFalse(result[0]["releaseApproved"])
    def test_attribution_license_requires_author_and_exact_version(self):
        a=dict(title="Nissan Juke black front",license="by",license_url=m.BY,creator="Photographer",foreign_landing_url="https://www.flickr.com/photos/example/123")
        result=m.rank([a],"black",set())
        self.assertEqual(len(result),1)
        self.assertTrue(result[0]["attributionRequired"])
        self.assertFalse(result[0]["releaseApproved"])
        for bad in (dict(a,creator=""),dict(a,license="by-nc"),dict(a,license_url="https://creativecommons.org/licenses/by/2.0/")):
            self.assertEqual(m.rank([bad],"black",set()),[])
    def test_invalid_source(self):
        self.assertEqual(m.rank([dict(license="cc0",license_url=m.LICENSE,foreign_landing_url="http://example.org/x")],"black",set()),[])
if __name__=="__main__":unittest.main()
