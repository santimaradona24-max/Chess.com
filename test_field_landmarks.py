import unittest
from PIL import Image,ImageDraw
from field_landmarks import landmarks

class FieldTests(unittest.TestCase):
    def scene(self,field,seam,crossing,gap=0):
        pic=Image.new('RGB',(384,806),field)
        d=ImageDraw.Draw(pic)
        d.rectangle((0,346,383,362),fill=seam)
        for x in (81,302):
            d.rectangle((x-15,339,x+15,368),fill=crossing)
            if gap:
                d.rectangle((x-1,346,x+1,362),fill=seam)
        d.rectangle((328,50,359,55),fill='white')
        d.rectangle((0,680,383,805),fill=(19,85,153))
        return pic

    def test_pair_of_crossings_on_two_palettes(self):
        for floor,river,bridge in [
            ((208,150,70),(65,18,5),(170,132,94)),
            ((130,166,68),(5,80,133),(160,120,106)),
        ]:
            got=landmarks(self.scene(floor,river,bridge,gap=1))
            self.assertIsNotNone(got)
            self.assertLessEqual(abs(got.divider_y-354),5)
            self.assertLessEqual(abs(got.left_x-81),3)
            self.assertLessEqual(abs(got.right_x-302),3)

    def test_no_calibration_when_crossing_or_match_hud_missing(self):
        floor,river,bridge=(208,150,70),(65,18,5),(170,132,94)
        for rect,c in [
            ((61,339,104,368),river),
            ((307,29,383,81),(0,0,0)),
            ((0,680,383,805),floor),
        ]:
            pic=self.scene(floor,river,bridge)
            ImageDraw.Draw(pic).rectangle(rect,fill=c)
            self.assertIsNone(landmarks(pic))
