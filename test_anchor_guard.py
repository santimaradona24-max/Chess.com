import unittest
import numpy as np
from PIL import Image
from anchor_guard import patch, verify, gray

class GuardTests(unittest.TestCase):
    def setUp(self):
        self.img=np.random.default_rng(4).integers(40,220,size=(160,150),dtype=np.uint8)
        self.p=[patch(self.img,x,y,9,9) for x,y in ((25,25),(105,25),(25,105),(105,105))]
        self.hud=patch(self.img,69,138,9,9)
    def test_agreed_small_motion_and_dimming(self):
        warped=np.roll(np.roll(self.img.astype(float)*.8+5,7,axis=1),-4,axis=0)
        self.assertEqual(verify(warped,self.p,self.hud),(7,-4))
    def test_hud_is_not_used_to_estimate_translation(self):
        changed=self.img.copy()
        changed[138:147,69:78]=0
        self.assertIsNone(verify(changed,self.p,self.hud))
    def test_ambiguity_and_excess_motion_hide(self):
        dbl=np.zeros_like(self.img)
        for p in self.p+[self.hud]:
            for dx in (-7,7):
                dbl[p.y:p.y+9,p.x+dx:p.x+dx+9]=p.pixels
        self.assertIsNone(verify(dbl,self.p,self.hud))
        self.assertIsNone(verify(np.roll(self.img,18,axis=1),self.p,self.hud))
    def test_rotated_or_bad_calibration(self):
        self.assertIsNone(gray(Image.new('RGB',(806,384))))
        with self.assertRaises(ValueError):
            patch(np.ones((80,120)),20,30)
