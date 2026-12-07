import unittest
from temporal_witness import Sight,pair,persistent

def s(x,y=40,kind="giant", badge=None):
    return Sight(kind,(x,y),badge if badge is not None else (x-6,y-12))

class TemporalGate(unittest.TestCase):
    def test_rejects_relabel_or_teleport(self):
        self.assertEqual(pair([s(20),s(70,kind="balloon")],[s(40),s(71,kind="giant")]),{})
        self.assertEqual(pair([s(20)],[s(22,badge=(100,100))]),{})
    def test_rejects_fusion_and_duplicate(self):
        self.assertEqual(pair([s(20)],[s(18),s(22)]),{})
        self.assertEqual(pair([s(18),s(22)],[s(20)]),{})
    def test_needs_consecutive_current_frames(self):
        self.assertEqual(persistent([[s(20)],[s(21)],[],[s(23)]],2),[])
        self.assertEqual(persistent([[s(20)],[s(21)],[],[s(23)]],1),[s(23)])
    def test_two_lanes_and_two_card_kinds(self):
        for x in range(12,135):
            a=s(x); b=s(x+17,kind="balloon")
            c=s(x+2); d=s(x+16,39,kind="balloon")
            self.assertEqual(persistent([[a,b],[d,c]],2),[d,c])
    def test_bad_sample_threshold(self):
        with self.assertRaises(ValueError): persistent([[]],0)

if __name__=="__main__":
    unittest.main()
