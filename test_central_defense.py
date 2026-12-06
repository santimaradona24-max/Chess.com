import unittest
from dataclasses import replace
from audit_central import gen
from central_defense import *

class CenterTests(unittest.TestCase):
    def test_center_redirects_compatible_units_from_both_lanes(self):
        post=Post(0,1)
        for lane in LANES:
            u=Attacker(0,lane,1,lane,200,50)
            self.assertTrue(post_target(u,post,(lane,5)))
            self.assertEqual(toward(u,post.x,post.y).x,-2 if lane<0 else 2)
    def test_not_across_river_or_outside_radius(self):
        post=Post(0,4)
        self.assertFalse(post_target(Attacker(0,-3,-1,-3,200,50),post,(-3,5)))
        self.assertFalse(post_target(Attacker(0,-3,0,-3,200,50),post,(-3,5)))
    def test_no_pull_when_tower_is_closer(self):
        self.assertFalse(post_target(Attacker(0,-3,4,-3,200,50),Post(0,3),(-3,5)))
    def test_air_behavior_depends_on_target_class(self):
        a=Attacker(0,-3,1,-3,200,50,'flying')
        self.assertFalse(post_target(a,Post(0,1),(-3,5)))
        self.assertTrue(post_target(replace(a,family='flying_tower_targeter'),Post(0,1),(-3,5)))
    def test_direct_spell_does_not_follow(self):
        s=place(ArenaState((Attacker(0,3,1,3,200,50,'spell'),)),0,1)
        after=advance(s)
        self.assertEqual((after.hp,after.post.hp),((350,300),180))
    def test_legality_and_payment(self):
        s=ArenaState((Attacker(0,0,2,-3,200,30),))
        for x,y in ((0,0),(0,-3),(0,2),(3,5),(8,4)):
            self.assertFalse(legal(s,x,y))
            with self.assertRaises(ValueError):place(s,x,y)
        self.assertFalse(legal(replace(s,stock=2),0,1))
        post=place(s,0,1)
        self.assertEqual(post.stock,2)
        self.assertFalse(legal(post,1,3))
    def test_destroyed_post_is_not_a_target(self):
        s=ArenaState((Attacker(0,-2,1,-3,200,120),),post=Post(-1,1,hp=20))
        self.assertIsNone(advance(s).post)
    def test_both_perspectives_normalize_mirrored_coordinates(self):
        for lane,y in ((-3,2),(3,3),(0,2)):
            self.assertEqual(from_screen(0,lane,y),from_screen(1,-lane,-y))
    def test_only_central_option_changes_same_model(self):
        for _,_,s in gen(50,4):
            a,ap=pick(s,False)
            b,bp=pick(s,True)
            self.assertGreaterEqual(b,a)
            if b[:2]>a[:2]:self.assertNotIn(bp[0],LANES)

if __name__=='__main__':unittest.main()
