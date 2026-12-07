import csv
import os
from pathlib import Path
import unittest

from index_official_card_headings import UNQUALIFIED
from index_official_sections import index

KEYS={"knight":"knight","arrows":"arrows","archers":"archers","archer queen":"archer-queen",
      "musketeer":"musketeer","mini p e k k a":"mini-pekka"}
KNOWN={(key,"base") for key in KEYS.values()}|{("archer-queen","evolution"),("mini-pekka","hero")}

def n(kind,value,bold=False):
    return {"nodeType":kind,"content":[{"nodeType":"text","value":value,"marks":[{"type":"bold"}] if bold else []}]}
def block(*content,title=""):
    return {"__typename":"TextBlock","title":title,"text":{"json":{"content":list(content)}}}
def feature(title,*content):
    return {"__typename":"FeatureBlock","title":title,"featureText":{"json":{"content":list(content)}}}

class ScopeTests(unittest.TestCase):
    def test_no_modifiers_escape_new_main_section(self):
        fixture=[block(n("heading-2","More C.H.A.O.S.")),
            block(n("paragraph","Arrows",True),n("unordered-list","changed"),title="Full list of C.H.A.O.S changes"),
            block(n("heading-2","General update")),feature("Knight")]
        self.assertEqual(index("December Update",fixture,KEYS,KNOWN),{
            ("arrows",UNQUALIFIED,"chaos-event","bold-body-label","family-only"),
            ("knight",UNQUALIFIED,"unscoped","feature","family-only")})
    def test_new_evolution_context_is_documented(self):
        fixture=[block(n("heading-2","New Evolution")),feature("Archer Queen",n("paragraph","Cycles: 1")),
                 block(n("heading-2","Other news")),feature("Archers",n("paragraph","Cycles: 1"))]
        self.assertIn(("archer-queen","evolution","unscoped","feature","known"),index("Update",fixture,KEYS,KNOWN))
        self.assertNotIn(("archers","evolution","unscoped","feature","known"),index("Update",fixture,KEYS,KNOWN))
    def test_whole_merge_article_never_infers_standard(self):
        self.assertEqual(index("Merge Tactics: July", [feature("Archers")],KEYS,KNOWN),
                         {("archers",UNQUALIFIED,"merge-tactics","feature","family-only")})
    def test_no_aliasing_of_squad_or_bold_prose_without_body(self):
        fixture=[feature("Mini P.E.K.K.A. hero"),feature("Archer Queen Evolution"),
            feature("Three Musketeers"),block(n("paragraph","Knight",True),n("paragraph","A prose sentence"))]
        self.assertEqual({(k,f) for k,f,*_ in index("Update",fixture,KEYS,KNOWN)},
                         {("mini-pekka","hero"),("archer-queen","evolution")})
    def test_actual_curated_excerpt_landmarks(self):
        p=os.environ.get("ARENA_FULL_SECTION_INDEX")
        if not p:self.skipTest("optional full index")
        with Path(p).open() as f: rows=list(csv.DictReader(f,delimiter="\t"))
        self.assertGreaterEqual(len(rows),900)
        holiday=[r for r in rows if r["official_url"].endswith("/new-season-fight-the-holiday-spirit/")]
        for card in ["arrows","knight","giant","musketeer"]:
            hit=[r for r in holiday if r["key"]==card]
            self.assertTrue(hit,card)
            self.assertTrue(all(r["scope_as_published"]=="chaos-event" for r in hit),hit)
        self.assertTrue(any(r["key"]=="archer-queen" and r["role_as_published"]=="evolution"
                            and r["scope_as_published"]=="unscoped" and r["identity"]=="known" for r in holiday))
        self.assertFalse(any(r["key"]=="archers" and r["role_as_published"]=="evolution" for r in holiday))
if __name__=="__main__":unittest.main()
