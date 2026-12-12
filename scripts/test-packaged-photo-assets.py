#!/usr/bin/env python3
import importlib.util
import json
import pathlib
import tempfile
import unittest
import zipfile

spec=importlib.util.spec_from_file_location("checker",pathlib.Path(__file__).with_name("check-packaged-photo-assets.py"))
mod=importlib.util.module_from_spec(spec)
spec.loader.exec_module(mod)

class PackagedAssetTest(unittest.TestCase):
    def setUp(self):
        self.temp=tempfile.TemporaryDirectory()
        self.root=pathlib.Path(self.temp.name)
        self.assets=self.root/"assets"
        self.assets.mkdir()
        (self.assets/"vehicle-catalog.tsv").write_text("Toyota\tCamry\n")
        for folder in ("vehicle-photo-seed","vehicle-photo-library"):
            d=self.assets/folder
            d.mkdir()
            entry={"id":"Q1","name":"Toyota Camry","brand":"Toyota","file":"Q1.webp"}
            if folder=="vehicle-photo-seed":
                entry["headlightRegions"]=[[.1,.2,.3,.4]]
            (d/"index.json").write_text(json.dumps([entry]))
            (d/"Q1.webp").write_bytes(folder.encode())
        self.apk=self.root/"test.apk"
    def tearDown(self):
        self.temp.cleanup()
    def package(self,omit=None,modify=None):
        with zipfile.ZipFile(self.apk,"w") as z:
            for file in self.assets.rglob("*"):
                if not file.is_file():continue
                name="assets/"+file.relative_to(self.assets).as_posix()
                if name==omit:continue
                z.writestr(name,b"unexpected" if name==modify else file.read_bytes())
    def test_seed_priority(self):
        self.package()
        report=mod.check(self.apk,self.assets)
        self.assertEqual(report["packagedPhotoFiles"],2)
        self.assertEqual(report["uniquePhotoIds"],1)
        self.assertEqual(report["effectiveReviewedIds"],1)
        self.assertEqual(report["duplicateIds"],["Q1"])
    def test_missing_asset(self):
        self.package(omit="assets/vehicle-photo-library/Q1.webp")
        with self.assertRaisesRegex(ValueError,"Missing packaged assets"):
            mod.check(self.apk,self.assets)
    def test_changed_asset(self):
        self.package(modify="assets/vehicle-photo-library/Q1.webp")
        with self.assertRaisesRegex(ValueError,"differs from validated source"):
            mod.check(self.apk,self.assets)
    def test_conflicting_model(self):
        f=self.assets/"vehicle-photo-library/index.json"
        entries=json.loads(f.read_text())
        entries[0]["name"]="Toyota Corolla"
        f.write_text(json.dumps(entries))
        self.package()
        with self.assertRaisesRegex(ValueError,"Conflicting model"):
            mod.check(self.apk,self.assets)
    def test_shadowed_review(self):
        first=self.assets/"vehicle-photo-seed/index.json"
        second=self.assets/"vehicle-photo-library/index.json"
        a,b=json.loads(first.read_text()),json.loads(second.read_text())
        b[0]["headlightRegions"]=a[0].pop("headlightRegions")
        first.write_text(json.dumps(a))
        second.write_text(json.dumps(b))
        self.package()
        with self.assertRaisesRegex(ValueError,"shadowed"):
            mod.check(self.apk,self.assets)

if __name__=="__main__":
    unittest.main()
