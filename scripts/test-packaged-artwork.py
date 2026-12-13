import hashlib
import importlib.util
import json
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

spec = importlib.util.spec_from_file_location("verify_artwork", Path(__file__).with_name("verify-packaged-artwork.py"))
module = importlib.util.module_from_spec(spec)
spec.loader.exec_module(module)

class PackageTests(unittest.TestCase):
    def test_exact_package_and_fail_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            photo = b"fixture only, not a production image"
            mask = b"fixture only, not a production mask"
            digest = lambda b: hashlib.sha256(b).hexdigest()
            entries = [{"reviewed": True, "sourceType": "generated", "file": "fixture.webp", "sha256": digest(photo),
                        "paintMask": {"reviewed": True, "file": "fixture.png", "sha256": digest(mask)}}]
            index = json.dumps(entries).encode()
            files = {"index.json": index, "fixture.webp": photo, "fixture.png": mask}
            for name, data in files.items():
                (root / name).write_bytes(data)
            apk = root / "fixture.apk"
            def write(values, extra=None):
                with ZipFile(apk, "w") as archive:
                    for name, data in values.items():
                        archive.writestr(module.PREFIX + name, data)
                    if extra:
                        archive.writestr(extra, b"unexpected")
            write(files)
            self.assertEqual(module.verify(apk, root), 1)
            write(dict(files, **{"fixture.png": b"changed"}))
            with self.assertRaisesRegex(ValueError, "hash mismatch"):
                module.verify(apk, root)
            write({k:v for k,v in files.items() if k != "fixture.png"})
            with self.assertRaisesRegex(ValueError, "missing"):
                module.verify(apk, root)
            write(files, module.PREFIX + "unknown.webp")
            with self.assertRaisesRegex(ValueError, "Unexpected"):
                module.verify(apk, root)
            write(files, module.LEGACY[0] + "legacy.webp")
            with self.assertRaisesRegex(ValueError, "Legacy"):
                module.verify(apk, root)

    def test_package_rejects_debug_fixtures_and_unverified_rights(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            photo = b"synthetic test data"
            (root / "car.webp").write_bytes(photo)
            apk = root / "test.apk"
            entry = {"reviewed": True, "sourceType": "generated",
                     "file": "car.webp", "sha256": hashlib.sha256(photo).hexdigest()}
            def check(candidate):
                index = json.dumps([candidate]).encode()
                (root / "index.json").write_bytes(index)
                with ZipFile(apk, "w") as archive:
                    archive.writestr(module.PREFIX+"index.json", index)
                    archive.writestr(module.PREFIX+"car.webp", photo)
                return module.verify(apk, root, allow_empty=True)
            with self.assertRaisesRegex(ValueError, "Debug fixture"):
                check(dict(entry, fixtureOnly=True))
            with self.assertRaisesRegex(ValueError, "source type"):
                check(dict(entry, sourceType="cc-by"))
            cc0 = dict(entry, sourceType="cc0", rightsVerified=True,
                       rightsEvidence="synthetic test evidence", sourceSha256="a"*64,
                       sourceUrl="https://example.org/photo",
                       licenseUrl="https://creativecommons.org/publicdomain/zero/1.0/")
            self.assertEqual(check(cc0), 1)
            with self.assertRaisesRegex(ValueError, "Unverified artwork rights"):
                check(dict(cc0, rightsVerified=False))
            with self.assertRaisesRegex(ValueError, "Unverified artwork rights"):
                check(dict(cc0, licenseUrl="https://creativecommons.org/licenses/by/4.0/"))

    def test_empty_is_debug_only(self):
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            (root / "index.json").write_bytes(b"[]")
            apk = root / "fixture.apk"
            with ZipFile(apk, "w") as archive:
                archive.writestr(module.PREFIX+"index.json", b"[]")
            self.assertEqual(module.verify(apk, root, True), 0)
            with self.assertRaisesRegex(ValueError, "No approved"):
                module.verify(apk, root)

if __name__ == "__main__":
    unittest.main()
