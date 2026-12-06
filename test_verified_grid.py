import unittest
from verified_grid import GroundWitness, overlay_geometry, verify_standard_grid

class GridTests(unittest.TestCase):
    def setUp(self):
        self.size=(400,800)
        self.corners=((20,90),(380,90),(380,730),(20,730))
        self.w=[GroundWitness((20+360*x,90+640*y),(x,y)) for x,y in (
            (.25,.25),(.75,.25),(.25,.75),(.75,.75)
        )]
    def fit(self,points=None,mode='standard-18x32',corners=None):
        return verify_standard_grid(self.size,self.corners if corners is None else corners,
                                    self.w if points is None else points,verified_mode=mode)
    def test_exact_or_quarter_tile_with_four_witnesses(self):
        self.assertIsNotNone(self.fit())
        updated=list(self.w)
        p=updated[-1]
        updated[-1]=GroundWitness((p.pixel[0],p.pixel[1]+4.8),p.board)
        self.assertIsNotNone(self.fit(updated))
    def test_reject_vertical_error_hidden_by_old_normalized_threshold(self):
        updated=list(self.w)
        p=updated[-1]
        updated[-1]=GroundWitness((p.pixel[0],p.pixel[1]+8),p.board)
        self.assertIsNone(self.fit(updated))
    def test_reject_shared_bridge_row_and_unknown_modes(self):
        only_bridges=[GroundWitness((i,410),((i-20)/360,.5)) for i in (80,100,300,320)]
        self.assertIsNone(self.fit(only_bridges))
        self.assertIsNone(self.fit(mode='unproven-mode'))
    def test_reject_bad_corners_and_duplicate_witness(self):
        self.assertIsNone(self.fit(corners=(self.corners[1],self.corners[0],*self.corners[2:])))
        self.assertIsNone(self.fit(self.w+[self.w[0]]))
    def test_mild_perspective_checks_real_tile_indices(self):
        def pin(u,v):
            scale=1+.17*v
            return ((28+328*u+13*v)/scale,(80+640*v)/scale)
        corners=tuple(pin(u,v) for u,v in ((0,0),(1,0),(1,1),(0,1)))
        witnesses=[GroundWitness(pin(u,v),(u,v)) for u,v in (
            (.22,.24),(.80,.28),(.31,.73),(.72,.79)
        )]
        arena=self.fit(witnesses,corners=corners)
        self.assertIsNotNone(arena)
        for col,row in ((2,3),(14,5),(3,24),(15,28)):
            pos=arena.locate(*pin((col+.5)/18,(row+.5)/32))
            self.assertEqual((pos.col,pos.row),(col,row))

    def test_projected_overlay_center_roundtrips_under_perspective(self):
        def pin(u,v):
            scale=1+.17*v
            return ((28+328*u+13*v)/scale,(80+640*v)/scale)
        corners=tuple(pin(u,v) for u,v in ((0,0),(1,0),(1,1),(0,1)))
        witnesses=[GroundWitness(pin(u,v),(u,v)) for u,v in (
            (.22,.24),(.80,.28),(.31,.73),(.72,.79)
        )]
        kwargs=dict(mode='standard-18x32',arena_key='current',session=1,revision=2,frame=3,at=500)
        for col,row in ((0,0),(17,31),(2,3),(14,5),(3,24),(15,28)):
            g=overlay_geometry(self.size,corners,witnesses,cell=(col,row),**kwargs)
            x,y=pin((col+.5)/18,(row+.5)/32)
            self.assertAlmostEqual(g['target']['x'],x)
            self.assertAlmostEqual(g['target']['y'],y)
            self.assertLess(g['grid']['maxErrorTiles'],1.e-9)
        for cell in ((18,31),(17,32),(-1,2),(False,20),(3,1.5),None,(1,),(1,2,3)):
            self.assertIsNone(overlay_geometry(self.size,corners,witnesses,cell=cell,**kwargs))
        self.assertIsNone(overlay_geometry(self.size,corners,witnesses[:3],cell=(2,3),**kwargs))
