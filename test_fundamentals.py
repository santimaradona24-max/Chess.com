from dataclasses import replace
from unittest import TestCase
from fundamentals import *
from tactics_sim import unit,scenarios
from replay_engine import Event

class Basics(TestCase):
    def test_all_phase_boundaries_exclude_future_regen(self):
        r=standard_elixir(F(1),Range(F(0),F(0)))
        self.assertEqual(r.regen(119000,121000),3)
        self.assertEqual(r.regen(179000,181000),4)
        self.assertEqual(r.regen(239000,241000),5)

    def test_burned_elixir_does_not_reappear(self):
        r=standard_elixir(F(1),Range(F(9),F(9)))
        r.add(Event('late',7000,'play',3,3,'Caballero'))
        self.assertEqual(r.at(7000)[0],Range(F(7),F(7)))

    def test_wait_under_no_threat(self):
        result=defend(State(elixir=(20,20)))
        self.assertEqual(result.action,WAIT)

    def test_air_defense_is_affordable_and_targets_air(self):
        s=scenarios()['aéreo derecha']
        q=defend(s,enemy_cost=4)
        self.assertEqual(q.action.lane,1)
        self.assertTrue(CARDS[q.action.card].targets_air)
        self.assertEqual(q.trade,4-q.cost)
        self.assertEqual(sum(q.damage),0)

    def test_dont_count_trade_if_tower_takes_unacceptable_hits(self):
        s=scenarios()['sin elixir']
        result=defend(s,enemy_cost=2,tolerance=0)
        self.assertEqual(result.action,WAIT)
        self.assertIsNone(result.trade)

    def test_protect_towers_before_spending_less(self):
        s=scenarios()['presión doble']
        q=defend(s,tolerance=100)
        self.assertEqual(q.towers_lost,0)
        self.assertGreater(q.cost,0)
        self.assertEqual(q.action.lane,0)

    def test_arena_rotation_preserves_ability_to_defend(self):
        s=scenarios()['aéreo derecha']
        mirrored=State(s.hp,tuple(replace(u,side=1-u.side,x=12-u.x) for u in s.units),
                       tuple(reversed(s.elixir)),tuple(reversed(s.cycle)))
        self.assertEqual(defend(s,0).damage,defend(mirrored,1).damage)

    def test_counterpush_requires_survivor_and_reserve(self):
        s=State(units=(unit(0,0,7,'Caballero'),),elixir=(14,8))
        self.assertTrue(counterpush_allowed(s,0,0,4,3))
        self.assertFalse(counterpush_allowed(s,0,1,4,3))
        self.assertFalse(counterpush_allowed(replace(s,elixir=(13,8)),0,0,4,3))
        self.assertFalse(counterpush_allowed(replace(s,units=s.units+(unit(1,1,3,'Duendes'),)),0,0,4,3))

    def test_outcycle_still_needs_room_to_defend(self):
        self.assertTrue(attack_window((1,3),4,7,3))
        self.assertFalse(attack_window((0,3),4,7,3))
        self.assertFalse(attack_window((1,3),4,7,3,True))
        self.assertFalse(attack_window((1,3),4,6,3))
