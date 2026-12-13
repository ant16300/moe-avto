import importlib.util,unittest
from pathlib import Path
spec=importlib.util.spec_from_file_location("pairs",Path(__file__).with_name("discover-photo-pairs.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class Tests(unittest.TestCase):
    def test_title_priority(self):
        self.assertGreater(m.score("File:Nissan Juke F15 black front.jpg","black","F15"),m.score("File:Nissan Juke black.jpg","black","F15"))
        for title in ("File:Nissan Juke white front.jpg","File:Nissan Juke black rear.jpg","File:Nissan Juke black interior.jpg"):
            self.assertLess(m.score(title,"black","F15"),0)
    def test_model_tokens_and_diacritics(self):
        self.assertLess(m.score("File:Datsun on-DO black front.jpg","black","","Granta"),0)
        self.assertLess(m.score("File:BMW X10 white front.jpg","white","","X1"),0)
        self.assertGreater(m.score("File:Škoda Octavia white front.jpg","white","","Octavia"),0)
        self.assertGreater(m.score("File:Lada Granta Cross white front.jpg","white","","Granta Cross"),0)
        self.assertLess(m.score("File:Lada Granta white front.jpg","white","","Granta Cross"),0)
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
    def test_by_search_excludes_imports_and_other_licenses(self):
        def page(sha,credit="Own work",license="CC BY 4.0",author="Author"):
            return {"title":"File:Nissan Juke black front.jpg","imageinfo":[{"sha1":sha,"mime":"image/jpeg","extmetadata":{k:{"value":v} for k,v in {
                "Credit":credit,"LicenseShortName":license,"LicenseUrl":"https://creativecommons.org/licenses/by/4.0/",
                "AttributionRequired":"true","Artist":author}.items()}}]}
        rows=[page("a"*40),page("b"*40,"External source"),page("c"*40,license="CC BY-SA 4.0"),page("d"*40,author="")]
        self.assertEqual(m.rank(rows,"black","F15"),[])
        selected=m.rank(rows,"black","F15",by_only=True)
        self.assertEqual(len(selected),1)
        self.assertEqual(selected[0]["licenseClaim"],"CC BY 4.0")
        self.assertFalse(selected[0]["rightsVerified"])
if __name__=="__main__":unittest.main()
