import unittest,importlib.util
from pathlib import Path
spec=importlib.util.spec_from_file_location("index",Path(__file__).with_name("discover-carimages-index.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class Tests(unittest.TestCase):
    def test_exact_license_and_review_gate(self):
        row=dict(source_page_url="https://commons.wikimedia.org/wiki/File:Nissan_Juke_black_front.jpg",source_filename="Nissan Juke F15 black front.jpg",license_url=m.BY,creator_name="Author",width="1600",height="1000")
        v=dict(model="Juke",generationHint="F15")
        lead=m.candidate(row,v,"black",set())
        self.assertEqual(lead["licenseClaim"],"CC BY 4.0")
        self.assertFalse(lead["releaseApproved"])
        self.assertIsNone(m.candidate(row,v,"white",set()))
        self.assertIsNone(m.candidate(row,v,"black",{m.page_key(row["source_page_url"])}))
        self.assertIsNone(m.candidate(dict(row,creator_name=""),v,"black",set()))
        self.assertIsNone(m.candidate(dict(row,license_url="https://creativecommons.org/licenses/by-nc/4.0/"),v,"black",set()))
        self.assertIsNone(m.candidate(dict(row,source_filename="Nissan Juke black rear.jpg"),v,"black",set()))
        self.assertIsNone(m.candidate(dict(row,source_filename="Nissan Juke black front.jpg",width="400",height="300"),v,"black",set()))
    def test_white_multilingual_front_and_make_filter(self):
        row=dict(source_page_url="https://commons.wikimedia.org/wiki/File:Ford_Focus_weiss_vorne.jpg",source_filename="Ford Focus weiss vorne.jpg",license_url=m.CC0,creator_name="Author",width="1600",height="1000")
        v=dict(brand="Ford",model="Focus",generationHint="",modelOnly=True)
        self.assertIsNotNone(m.candidate(row,v,"white",set()))
        self.assertIsNone(m.candidate(row,v,"black",set()))
        self.assertIsNone(m.candidate(row,dict(v,brand="Toyota"),"white",set()))
        self.assertIsNone(m.candidate(dict(row,source_filename="Ford Focus white rear.jpg"),v,"white",set()))
        self.assertIsNone(m.candidate(dict(row,source_filename="Ford Focus white black front.jpg"),v,"white",set()))
if __name__=="__main__":unittest.main()
