import importlib.util
import unittest
import json
import subprocess
import sys
import tempfile
from pathlib import Path
from artwork_source_hash import normalize_sha1, require_source_revision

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

    def test_hash_formats_and_revision_change(self):
        self.assertEqual(normalize_sha1("z"), "0"*38+"23")
        self.assertEqual(require_source_revision("z", "0"*38+"23"), "0"*38+"23")
        with self.assertRaisesRegex(ValueError, "revision changed"):
            require_source_revision("z", "1"*40)
        with self.assertRaises(ValueError):
            normalize_sha1("z"*31)
        with self.assertRaises(ValueError):
            normalize_sha1("")
        candidates = [row("A_front.jpg",sha="z"),
                      row("B_front.jpg",model="Example B",sha="0"*38+"23")]
        result=m.select(candidates,[],10)
        self.assertEqual(len(result),1)
        self.assertEqual(result[0]["sourceSha1"],"0"*38+"23")
    def test_excluded_sources_are_not_reselected(self):
        exclusion={"source":"https://commons.wikimedia.org/wiki/File:Wrong%20front.jpg",
                   "reason":"wrong_identity","note":"not the requested model"}
        self.assertEqual(m.select([row("Wrong_front.jpg")],[exclusion],40),[])

    def test_existing_hash_rejects_renamed_source(self):
        existing = [row("Previous_front.jpg",sha="z")]
        self.assertEqual(m.select([row("Renamed_front.jpg",sha="0"*38+"23")],existing,10),[])
    def test_frontal_priority_and_duplicate_order(self):
        direct = row("A_white_front_view.jpg",sha="a"*40)
        angle = row("A_white_front_left.jpg",sha="b"*40)
        race = row("A_white_WRC_front_view.jpg",sha="c"*40)
        lit = row("A_white_front_view_night.jpg",sha="d"*40)
        self.assertGreater(m.score(direct),m.score(angle))
        self.assertGreater(m.score(direct),m.score(race))
        self.assertGreater(m.score(direct),m.score(lit))
        duplicate = row("A_front_left.jpg",sha="a"*40)
        for candidates in ([duplicate,direct],[direct,duplicate]):
            result=m.select(candidates,[],10)
            self.assertEqual(len(result),1)
            self.assertEqual(result[0]["source"],direct["source"])

    def test_empty_batch_is_not_a_failure_unless_search_failed(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp)
            discovery=root/"discovery.json"
            existing=root/"existing.tsv"
            existing.write_text("source\n",encoding="utf-8")
            cmd=[sys.executable,str(Path(m.__file__)),str(discovery),str(existing),str(root/"out")]
            discovery.write_text(json.dumps({"candidates":[],"errors":[]}),encoding="utf-8")
            self.assertEqual(subprocess.run(cmd,capture_output=True).returncode,0)
            self.assertEqual(len((root/"out"/"priority-candidates.tsv").read_text().splitlines()),1)
            discovery.write_text(json.dumps({"candidates":[],"errors":[{"error":"timeout"}]}),encoding="utf-8")
            self.assertNotEqual(subprocess.run(cmd,capture_output=True).returncode,0)

if __name__=="__main__": unittest.main()
