import importlib.util
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("policy", Path(__file__).with_name("verify-personal-photo-package.py"))
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)

class PersonalPhotoPackageTests(unittest.TestCase):
    def test_source(self):
        with tempfile.TemporaryDirectory() as tmp:
            assets = Path(tmp)
            root = assets / "vehicle-render-library"
            root.mkdir()
            index = root / "index.json"
            index.write_text("[]")
            policy.verify_source(assets)
            for value in ('[{}]', '{}', 'null'):
                index.write_text(value)
                with self.assertRaises(ValueError):
                    policy.verify_source(assets)
            index.write_text("[]")
            (root / "hidden.webp").write_bytes(b"fixture")
            with self.assertRaises(ValueError):
                policy.verify_source(assets)
            (root / "hidden.webp").unlink()
            (assets / "legacy-photo").mkdir()
            with self.assertRaises(ValueError):
                policy.verify_source(assets)

    def test_package(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "test.apk"
            def create(entries):
                with ZipFile(apk, "w") as archive:
                    for name, value in entries:
                        archive.writestr(name, value)
            good = [(policy.INDEX, "[]"), ("assets/vehicle-catalog.json", "{}")]
            create(good)
            policy.verify_apk(apk)
            cases = [
                [(policy.INDEX, "[{}]")], [], good + [(policy.PREFIX + "car.webp", "photo")],
                good + [(policy.INDEX, "[]")],
                good + [("assets/legacy-photo/photo.b64", "fixture")],
                good + [("assets/vehicle-photo-library/car.webp", "old")]
            ]
            for bad in cases:
                with self.subTest(bad=bad):
                    create(bad)
                    with self.assertRaises(ValueError):
                        policy.verify_apk(apk)

if __name__ == "__main__":
    unittest.main()
