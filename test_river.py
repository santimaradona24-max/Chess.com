import unittest
from pathlib import Path
from PIL import Image,ImageEnhance,ImageFilter,ImageDraw
from river import find_river
from arena import Arena,project

A=Path(__file__).parent/'audit'

class VisualTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.shot=Image.open(A/'store-2.jpg')
        cls.splash=Image.open(A/'store-1.jpg')

    def reference(self, image):
        res=find_river(image)
        self.assertIsNotNone(res)
        # Ground truth was measured by visual inspection of the full-size reference.
        self.assertLess(abs(res.y*1434-695),14)
        for actual,label in zip(res.bridges,(80,575)):
            self.assertLess(abs(actual*660-label),16)

    def test_official_arena(self): self.reference(self.shot)
    def test_resize_and_mild_processing(self):
        self.reference(self.shot.resize((390,847)))
        self.reference(ImageEnhance.Brightness(self.shot).enhance(.77))
        self.reference(self.shot.filter(ImageFilter.GaussianBlur(2)))
    def test_splash_and_blank_negative_controls(self):
        self.assertIsNone(find_river(self.splash))
        self.assertIsNone(find_river(Image.new('RGB',self.shot.size,'#17333b')))
    def test_occlusion_invalidates_where_no_two_bridges_visible(self):
        im=self.shot.copy()
        ImageDraw.Draw(im).rectangle((450,645,659,750),fill='#472f18')
        self.assertIsNone(find_river(im))
    def test_river_alone_never_proves_full_calibration(self):
        with self.assertRaises(ValueError):
            Arena(self.shot.size,[(80,695),(575,695)],((330,695),(.5,.5)),(18,32))
