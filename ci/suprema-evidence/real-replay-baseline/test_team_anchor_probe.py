import unittest
from unittest.mock import patch

import numpy as np
from team_anchor_probe import badges, observe

EMPTY = (0.31, 0.58, 0.27)
PINK = (0.83, 0.16, 0.37)
BLUE = (0.16, 0.37, 0.83)
WHITE = (0.94, 0.94, 0.94)
ROI = (5, 5, 165, 125)

def frame():
    y = np.empty((130, 170, 3),dtype=np.float32)
    y[:] = EMPTY
    return y

def draw(img, x,y, shade, glyph=True):
    img[y-4:y+5,x-4:x+5] = shade
    if glyph:
        img[y-2:y+3, x-2] = WHITE
        img[y-2, x+1:x+4] = WHITE
        img[y, x+1:x+4] = WHITE
        img[y+2,x+1:x+4] = WHITE

class CueGate(unittest.TestCase):
    def test_team_and_two_lanes(self):
        for left in range(16,70):
            for right in (90, 112, 152):
                for y in (18, 69, 116):
                    img = frame()
                    draw(img,left,y,PINK)
                    draw(img,right,y+2,PINK)
                    draw(img,84,36,BLUE)
                    draw(img,77,48,WHITE)
                    draw(img,80,90,PINK,glyph=False)
                    cues = sorted(badges(img,ROI))
                    self.assertEqual(len(cues),2)
                    for (x1,y1),(x2,y2) in zip(cues,((left,y),(right,y+2))):
                        self.assertLessEqual(abs(x1-x2),2)
                        self.assertLessEqual(abs(y1-y2),2)

    def test_oversubscription_skips_matching(self):
        with patch('team_anchor_probe.badges',return_value=[(10,10)]*33), \
             patch('team_anchor_probe.score', side_effect=AssertionError("must abstain")):
            self.assertEqual(observe(frame(), {'giant':[None]},ROI)[1], [])

    def test_no_evidence(self):
        img=frame()
        draw(img,40,40,BLUE)
        draw(img,80,60,WHITE)
        with patch('team_anchor_probe.score', side_effect=AssertionError("must abstain")):
            self.assertEqual(observe(img, {'giant':[None]},ROI), ([],[]))

    def test_bad_inputs(self):
        for roi in ((-1,0,170,130), (3,3,3,5), (0,4,171,9)):
            with self.assertRaises(ValueError):
                badges(frame(), roi)
        with self.assertRaises(ValueError):
            badges(frame()[:,:,:2], ROI)

    def test_class_ambiguity_and_distinct_centers(self):
        img=frame()
        t=np.ones((3,3,3))
        a=(.92,'giant',(20,43),(20,25))
        b=(.93,'balloon',(111,90),(111,71))
        with patch('team_anchor_probe.badges',return_value=[(20,25),(111,71)]):
            with patch('team_anchor_probe._peak',side_effect=[a,None,None,b]):
                self.assertEqual({(k,xy) for _,k,xy,_ in observe(img,{'giant':[t],'balloon':[t]},ROI)[1]},
                                 {('giant',(20,43)),('balloon',(111,90))})
            similar=(.91,'balloon',(20,43),(20,25))
            with patch('team_anchor_probe._peak',side_effect=[a,similar,None,b]):
                self.assertEqual([k for _,k,_,_ in observe(img,{'giant':[t],'balloon':[t]},ROI)[1]],['balloon'])

    def test_crop_retains_full_convolution_peak(self):
        from team_anchor_probe import WINDOWS, _peak
        from two_card_probe import score
        rng=np.random.default_rng(505)
        for kind,(dx0,dx1,dy0,dy1) in WINDOWS.items():
            for ax,ay in ((30,21),(47,40),(80,45),(143,65)):
                for n in (3,5,15,19):
                    img=rng.random((130,170,3),dtype=np.float32)
                    refs=[rng.random((n,n,3),dtype=np.float32) for _ in range(3)]
                    full=np.maximum.reduce([score(img,t) for t in refs])
                    x0,y0=ax+dx0,ay+dy0
                    x1,y1=ax+dx1+1,ay+dy1+1
                    patch_=full[y0:y1,x0:x1]
                    iy,ix=np.unravel_index(patch_.argmax(),patch_.shape)
                    val,_,xy,_=_peak(img,refs,kind,(ax,ay))
                    self.assertEqual(xy,(x0+ix,y0+iy))
                    self.assertAlmostEqual(float(patch_[iy,ix]),val,places=4)

if __name__=='__main__':
    unittest.main()
