import importlib.util,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location("pairs",Path(__file__).with_name("discover-photo-pairs.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class Tests(unittest.TestCase):
    def test_title_priority(self):
        self.assertGreater(m.score("File:Nissan Juke F15 black front.jpg","black","F15"),m.score("File:Nissan Juke black.jpg","black","F15"))
        for title in ("File:Nissan Juke white front.jpg","File:Nissan Juke black rear.jpg","File:Nissan Juke black interior.jpg"):
            self.assertLess(m.score(title,"black","F15"),0)
    def test_rank_requires_license_and_source(self):
        def page(title,sha,credit="Own work",license="CC0"):
            return {"title":title,"imageinfo":[{"sha1":sha,"mime":"image/jpeg","extmetadata":{k:{"value":v} for k,v in {
                "Credit":credit,"LicenseShortName":license,"LicenseUrl":"https://creativecommons.org/publicdomain/zero/1.0/",
                "AttributionRequired":"false","Artist":"Test"}.items()}}]}
        a=page("File:Nissan Juke black front.jpg","a"*40)
        rows=m.rank([a,a,page("File:Nissan Juke black front 2.jpg","b"*40,"Unknown"),page("File:Nissan Juke black front 3.jpg","c"*40,license="CC BY-SA")],"black","F15")
        self.assertEqual(len(rows),1)
        self.assertFalse(rows[0]["rightsVerified"])
        self.assertEqual(m.rank([a],"black","F15",{"a"*40}),[])
if __name__=="__main__":unittest.main()
