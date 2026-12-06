from dataclasses import replace
import unittest
from match100 import geometry
from marker import cue,screen_point
from tactics_sim import *
from timing import plan,idle

class MarkerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scenario=scenarios()['captura']
        cls.plan=plan(cls.scenario,0)

    def test_all_cells_round_trip_in_both_orientations(self):
        for flipped in (False,True):
            a=geometry(flipped)
            for x in range(18):
                for y in range(26):
                    u,v=(x+.5)/18,(y+.5)/26
                    px=screen_point(a,*((1-u,1-v) if flipped else (u,v)))
                    loc=a.locate(*px)
                    self.assertEqual((loc.col,loc.row),(x,y))

    def test_snaps_an_exact_boundary_to_center(self):
        p=self.plan
        a=geometry()
        m=cue(p,self.scenario,a)
        self.assertEqual((a.locate(m.x,m.y).col,a.locate(m.x,m.y).row),(4,21))
        self.assertEqual(m.style,'prepare')

    def test_only_switches_to_ready_on_known_step(self):
        p=self.plan
        m=cue(p,p.predicted[p.first-p.origin.time],geometry())
        self.assertEqual(m.style,'ready')
        self.assertEqual(m.card,p.action.card)

    def test_drops_marker_for_changed_field_or_missing_geometry(self):
        p=self.plan
        self.assertIsNone(cue(p,replace(self.scenario,hp=(1,1,1,1)),geometry()))
        self.assertIsNone(cue(p,self.scenario,None))
        self.assertIsNone(cue(p,self.scenario,geometry(),False))

    def test_expiration(self):
        p=self.plan
        self.assertIsNone(cue(p,idle(p.origin,p.last-p.origin.time+1)[-1],geometry()))

if __name__=='__main__': unittest.main()
