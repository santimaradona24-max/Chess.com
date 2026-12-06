from unittest import TestCase
from dataclasses import replace
from central_defense import *
class LureTests(TestCase):
    def test_golem_class_ignores_lure_and_can_follow_building(self):
        golem=Attacker(0,-3,1,-3,200,90,'tower_targeter')
        lure=send_lure(ArenaState((golem,)),0,1,'señuelo').lure
        self.assertFalse(lure_target(golem,lure,(-3,5)))
        self.assertTrue(post_target(golem,Post(0,1),(-3,5)))
    def test_ground_melee_changes_route_from_both_lanes(self):
        for x in LANES:
            u=Attacker(0,x,1,x,220,28,'ground')
            s=ArenaState((u,))
            after=advance(send_lure(s,0,1,'señuelo'))
            self.assertEqual(abs(after.attackers[0].x),2)
            self.assertNotEqual(after.lure.x,0)
    def test_air_target_requires_compatible_attacker(self):
        x=Attacker(0,-3,1,-3,220,28,'ground')
        s=send_lure(ArenaState((x,)),0,1,'apoyo aéreo')
        self.assertFalse(lure_target(x,s.lure,(-3,5)))
        self.assertTrue(lure_target(replace(x,family='ranged'),s.lure,(-3,5)))
    def test_ranged_enemy_can_take_a_shot_instead_of_moving(self):
        x=Attacker(0,-3,1,-3,220,25,'ranged',range=3)
        s=send_lure(ArenaState((x,)),0,1,'señuelo')
        after=advance(s)
        self.assertEqual(after.attackers[0].x,-3)
        self.assertEqual(after.lure.hp,s.lure.hp-25)
    def test_lure_is_not_a_building_and_respects_budget(self):
        q=ArenaState(())
        with self.assertRaises(ValueError):send_lure(replace(q,stock=1),0,1,'señuelo')
        with self.assertRaises(ValueError):send_lure(q,0,0,'tanque')
        self.assertIsNone(send_lure(q,0,1,'tanque').post)
    def test_no_river_pull_or_far_outside_range(self):
        lure=Lure(0,4,115,0)
        for y in (-1,0):
            a=Attacker(0,-3,y,-3,170,30,'ground')
            self.assertFalse(lure_target(a,lure,(-3,5)))
    def test_direct_spell_keeps_tower_target(self):
        a=Attacker(0,3,1,3,200,60,'spell')
        s=advance(send_lure(ArenaState((a,)),0,1,'tanque'))
        self.assertEqual((s.hp,s.lure.hp),((350,290),290))
