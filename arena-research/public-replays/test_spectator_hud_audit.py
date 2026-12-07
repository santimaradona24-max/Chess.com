import unittest

import numpy as np
from PIL import Image

from spectator_hud_audit import detect,normalize,shapes

class TestConservativeVeto(unittest.TestCase):
    def test_quiet_background(self):
        self.assertFalse(detect(np.full((710,320,3),120,dtype=np.int16)))
    def test_purple_effect_alone(self):
        a=np.full((710,320,3),(80,119,41),dtype=np.int16)
        a[43:48,25:111]=(240,37,194)
        self.assertFalse(shapes(a))
        self.assertFalse(detect(a))
    def test_bar_and_red_backing_without_card_panels(self):
        a=np.full((710,320,3),(145,61,47),dtype=np.int16)
        a[43:48,25:111]=(240,37,194)
        self.assertTrue(shapes(a))
        self.assertFalse(detect(a))
    def test_seasonal_hud_left_marker_is_not_replay_elixir(self):
        a=np.full((710,320,3),(145,61,47),dtype=np.int16)
        a[120:125,55:99]=(240,37,194)
        self.assertFalse(shapes(a))
    def test_portrait_normalization_preserves_bar_and_no_panes(self):
        a=np.full((710,320,3),(145,61,47),dtype=np.int16)
        a[43:48,25:111]=(240,37,194)
        im=Image.fromarray(a.astype('uint8')).resize((480,1065))
        n=normalize(im)
        self.assertTrue(shapes(n))
        self.assertFalse(detect(n))
if __name__=='__main__':unittest.main()
