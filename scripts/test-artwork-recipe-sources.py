import unittest
from artwork_recipe_sources import select_recipe_rows

def row(source,status="candidate"):
    return {"source":source,"status":status}

class RecipeSourcesTests(unittest.TestCase):
    def test_exact_sources_only_and_shared_recipe_source(self):
        rows=[row("a"),row("unused"),row("b")]
        self.assertEqual(select_recipe_rows(rows,[{"source":"b"},{"source":"a"},{"source":"a"}]),[row("a"),row("b")])
    def test_missing_rejected_and_duplicate_fail(self):
        with self.assertRaisesRegex(ValueError,"Missing"):
            select_recipe_rows([row("a","rejected")],[{"source":"a"}])
        with self.assertRaisesRegex(ValueError,"Duplicate"):
            select_recipe_rows([row("a"),row("a")],[{"source":"a"}])
        with self.assertRaisesRegex(ValueError,"No valid"):
            select_recipe_rows([row("a")],[])
    def test_no_fuzzy_match(self):
        with self.assertRaisesRegex(ValueError,"Missing"):
            select_recipe_rows([row("Car front.jpg")],[{"source":"Car%20front.jpg"}])

if __name__=="__main__":
    unittest.main()
