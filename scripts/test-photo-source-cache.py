import hashlib,tempfile,unittest
from photo_source_cache import load,save,path_for
class Tests(unittest.TestCase):
    def test_exact_revision_and_corruption(self):
        data=b"original photograph bytes"
        sha=hashlib.sha1(data).hexdigest()
        with tempfile.TemporaryDirectory() as root:
            self.assertIsNone(load(root,sha))
            save(root,sha,data)
            self.assertEqual(load(root,sha),data)
            self.assertIsNone(load(root,"0"*40))
            path_for(root,sha).write_bytes(b"corrupt")
            self.assertIsNone(load(root,sha))
            with self.assertRaises(ValueError):save(root,sha,b"wrong")
            with self.assertRaises(ValueError):path_for(root,"../bad")
if __name__=="__main__":unittest.main()
