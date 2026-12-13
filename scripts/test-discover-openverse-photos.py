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
    def test_invalid_source(self):
        self.assertEqual(m.rank([dict(license="cc0",license_url=m.LICENSE,foreign_landing_url="http://example.org/x")],"black",set()),[])
if __name__=="__main__":unittest.main()
