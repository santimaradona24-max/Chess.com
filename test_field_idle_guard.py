import unittest
from PIL import ImageDraw
from field_idle_guard import has_deployment_trace,idle_landmarks
import test_field_landmarks as fixtures

class IdleFieldTests(unittest.TestCase):
    def test_horizontal_placement_line_forces_abstention(self):
        scene=fixtures.FieldTests().scene((208,150,70),(65,18,5),(170,132,94))
        self.assertIsNotNone(idle_landmarks(scene))
        d=ImageDraw.Draw(scene)
        d.rectangle((36,358,348,360),fill=(238,62,62))
        self.assertTrue(has_deployment_trace(scene))
        self.assertIsNone(idle_landmarks(scene))
    def test_local_patch_is_not_a_boundary(self):
        scene=fixtures.FieldTests().scene((208,150,70),(65,18,5),(170,132,94))
        ImageDraw.Draw(scene).rectangle((150,340,175,365),fill=(238,62,62))
        self.assertFalse(has_deployment_trace(scene))
