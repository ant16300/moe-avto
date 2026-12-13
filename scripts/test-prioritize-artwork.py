import importlib.util
import unittest
from pathlib import Path

spec=importlib.util.spec_from_file_location("priority",Path(__file__).with_name("prioritize-artwork-candidates.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)

def row(title,model="Example A",sha="a"*40,**extra):
    result={"source":"https://commons.wikimedia.org/wiki/File:"+title,"model":model,
        "license_claim":"CC0","credit":"Own work","reviewed":False,"rightsVerified":False,
        "sourceSha1":sha,"description":""}
    result.update(extra)
    return result

class PriorityTests(unittest.TestCase):
    def test_round_robin_and_rejections(self):
        rows=[row("A_white_front.jpg"),row("A_silver_front.jpg",sha="b"*40),
              row("B_front.jpg",model="Example B",sha="c"*40),
              row("A_rear.jpg",sha="d"*40),row("A_engine_front.jpg",sha="e"*40),
              row("A_other_front.jpg",sha="f"*40,credit="Flickr"),
              row("A_wrong_front.jpg",sha="1"*40,license_claim="CC BY"),
              row("A_front_copy.jpg",sha="a"*40)]
        selected=m.select(rows,[],3)
        self.assertEqual(len(selected),3)
        self.assertEqual(len({r["model"] for r in selected[:2]}),2)
        self.assertTrue(all(not r["reviewed"] and not r["rightsVerified"] for r in selected))
        self.assertEqual(len({r["sourceSha1"] for r in selected}),3)
    def test_encoded_source_dedup(self):
        selected=m.select([row("A_white_front.jpg")],
            [{"source":"https://commons.wikimedia.org/wiki/File:A%20white%20front.jpg"}],10)
        self.assertEqual(selected,[])

if __name__=="__main__": unittest.main()
