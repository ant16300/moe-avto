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
            (assets / "tessdata").mkdir()
            (assets / "tessdata/eng.traineddata").write_bytes(b"OCR")
            policy.verify_source(assets)
            for name in ("vehicle-render-library/index.json", "vehicle-catalog.tsv", "legacy-photo/photo.b64", "segmentation/model.onnx", "unexpected.tflite"):
                with self.subTest(name=name):
                    path = assets / name
                    path.parent.mkdir(parents=True, exist_ok=True)
                    path.write_bytes(b"fixture")
                    with self.assertRaises(ValueError):
                        policy.verify_source(assets)
                    path.unlink()
                    if path.parent != assets:
                        path.parent.rmdir()

    def test_package(self):
        with tempfile.TemporaryDirectory() as tmp:
            apk = Path(tmp) / "test.apk"
            def create(entries):
                with ZipFile(apk, "w") as archive:
                    for name, value in entries:
                        archive.writestr(name, value)
            good = [("assets/tessdata/eng.traineddata", "OCR"), ("res/drawable/garage_art.webp", "illustration")]
            create(good)
            policy.verify_apk(apk)
            for name in ("assets/vehicle-render-library/index.json", "assets/vehicle-catalog.tsv",
                         "assets/legacy-photo/photo.b64", "assets/vehicle-photo-library/car.webp",
                         "assets/model.onnx", "lib/arm64-v8a/libonnxruntime.so"):
                with self.subTest(name=name):
                    create(good + [(name, "obsolete")])
                    with self.assertRaises(ValueError):
                        policy.verify_apk(apk)

if __name__ == "__main__":
    unittest.main()
