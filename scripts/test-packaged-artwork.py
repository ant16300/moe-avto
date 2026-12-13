import hashlib, importlib.util, json, tempfile, unittest
from pathlib import Path
from zipfile import ZipFile
from artwork_pair_checks import CONTENT_CHECKS
spec=importlib.util.spec_from_file_location("verify",Path(__file__).with_name("verify-packaged-artwork.py"))
m=importlib.util.module_from_spec(spec);spec.loader.exec_module(m)

class PackageTests(unittest.TestCase):
    def test_pairs_and_exact_package(self):
        with tempfile.TemporaryDirectory() as tmp:
            root=Path(tmp);apk=root/"test.apk"
            photos={"white.webp":b"white test","black.webp":b"black test"}
            entries=[dict(id=color,variantId="test",color=color,reviewed=True,sourceType="generated",file=color+".webp",sha256=hashlib.sha256(photos[color+".webp"]).hexdigest()) for color in ("white",)]
            for entry in entries:entry["contentReview"]=dict.fromkeys(CONTENT_CHECKS,True)|{"sha256":entry["sha256"]}
            for name,data in photos.items():(root/name).write_bytes(data)
            def run(rows,extra=None):
                index=json.dumps(rows).encode();(root/"index.json").write_bytes(index)
                with ZipFile(apk,"w") as z:
                    z.writestr(m.PREFIX+"index.json",index)
                    for e in rows:z.writestr(m.PREFIX+e["file"],photos[e["file"]])
                    if extra:z.writestr(extra,b"unexpected")
                return m.verify(apk,root)
            self.assertEqual(run(entries),1)
            with self.assertRaisesRegex(ValueError,"content review"):run([dict(entries[0],contentReview=None)])
            with self.assertRaisesRegex(ValueError,"content review"):run([dict(entries[0],contentReview=dict(entries[0]["contentReview"],noPeople=False))])
            with self.assertRaisesRegex(ValueError,"white-only"):run([dict(entries[0],color="black")])
            with self.assertRaisesRegex(ValueError,"Paint masks"):run([dict(entries[0],paintMask={})])
            with self.assertRaisesRegex(ValueError,"Debug fixture"):run([dict(entries[0],fixtureOnly=True)])
            with self.assertRaisesRegex(ValueError,"Unverified"):run([dict(entries[0],sourceType="cc0")])
            by=dict(entries[0],sourceType="cc-by",license="CC BY 4.0",
                licenseUrl="https://creativecommons.org/licenses/by/4.0/",
                rightsVerified=True,rightsEvidence="test",sourceSha256="a"*64,
                sourceUrl="https://example.org/photo",author="Test author",title="Test photo",
                changes="Background removed",attributionEvidence="test source notice review",thirdPartyRightsReviewed=True)
            self.assertEqual(run([by]),1)
            for key in ("author","title","changes","attributionEvidence","thirdPartyRightsReviewed"):
                bad=dict(by);del bad[key]
                with self.assertRaisesRegex(ValueError,"attribution"):run([bad])
            with self.assertRaisesRegex(ValueError,"Unverified"):run([dict(by,licenseUrl="https://creativecommons.org/licenses/by-nc/4.0/")])
            with self.assertRaisesRegex(ValueError,"Unexpected"):run(entries,m.PREFIX+"extra.webp")
            with self.assertRaisesRegex(ValueError,"Legacy"):run(entries,m.LEGACY[0]+"old.webp")
            with self.assertRaisesRegex(ValueError,"No approved"):run([])
if __name__=="__main__":unittest.main()
