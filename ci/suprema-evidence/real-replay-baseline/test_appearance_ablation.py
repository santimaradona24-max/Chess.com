import unittest
import numpy as np
from appearance_ablation import compare, patch_at, retain

class LocalDiscrimination(unittest.TestCase):
    def test_exact_confuser_in_same_region(self):
        rng=np.random.default_rng(14)
        for x in range(18,60,3):
            frame=rng.random((100,100,3),dtype=np.float32)
            for shift in (-4,0,4):
                expected=patch_at(frame,x+shift,55,9)
                other=rng.random((19,19,3),dtype=np.float32)
                found=compare(frame,(x,55),{"correct":[expected],"other":[other]})
                self.assertEqual(found[1],"correct")
                self.assertAlmostEqual(found[0],1,places=4)
                self.assertFalse(retain(.9,found,0.0))
    def test_invalid_or_absent_cues(self):
        frame=np.zeros((70,70,3),dtype=np.float32)
        self.assertIsNone(compare(frame,(1,1),{}))
        self.assertIsNone(compare(frame,(30,30),{}))
        self.assertFalse(retain(.9,None,0))
        with self.assertRaises(ValueError):
            patch_at(frame,70,30,9)

if __name__=="__main__":
    unittest.main()
