import unittest,importlib.util
from pathlib import Path
spec=importlib.util.spec_from_file_location("missing",Path(__file__).with_name("discover-missing-photo-colors.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)
class Tests(unittest.TestCase):
    def test_exact_category_and_missing_color(self):
        row={"category":"Toyota Camry (XV50, Asia, 2014)","colorCategory":"Black Toyota sedans","trimHint":"Exclusive","color":"black"}
        qs=m.queries(row)
        self.assertEqual(len(qs),2)
        for q in qs:self.assertIn('incategory:"Toyota Camry (XV50, Asia, 2014)"',q)
        self.assertIn('incategory:"Black Toyota sedans"',qs[0])
        self.assertIn("black front",qs[1])
        with self.assertRaises(ValueError):m.queries(dict(row,color="red"))
        with self.assertRaises(ValueError):m.queries(dict(row,category='x"'))
if __name__=="__main__":unittest.main()
