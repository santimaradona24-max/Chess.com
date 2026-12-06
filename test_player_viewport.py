import unittest
from PIL import Image
from player_viewport import measure_viewport
import test_field_landmarks as fixtures

class ViewportTests(unittest.TestCase):
    def test_symmetric_black_bars_recover_coordinates(self):
        scene=fixtures.FieldTests().scene((208,150,70),(65,18,5),(170,132,94))
        outer=Image.new('RGB',(454,806))
        outer.paste(scene,(35,0))
        m=measure_viewport(outer)
        self.assertIsNotNone(m)
        self.assertEqual(m.box,(35,0,419,806))
        self.assertEqual(m.device_point(m.field.left_x,m.field.divider_y),
                         (35+m.field.left_x+.5,m.field.divider_y+.5))
    def test_asymmetric_or_unidentifiable_does_not_get_guessed(self):
        scene=fixtures.FieldTests().scene((208,150,70),(65,18,5),(170,132,94))
        outer=Image.new('RGB',(454,806))
        outer.paste(scene,(12,0))
        self.assertIsNone(measure_viewport(outer))
        self.assertIsNone(measure_viewport(Image.new('RGB',(454,806))))
