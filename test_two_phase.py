from dataclasses import replace
from unittest import TestCase
from match100 import PACKS
from tactics_sim import *
from tactical_audit import propose
from two_phase import search,active_lanes,audited_recommend

class TwoPhaseTests(TestCase):
    def test_defense_tracks_two_lanes_without_collapsing_to_one(self):
        s=scenarios()['presión doble']
        self.assertEqual(active_lanes(s,0),{0,1})
        d=search(s,0,mode='defense')
        self.assertEqual(d.phase,'defensa')
        self.assertIn(d.first,tuple(candidates(s,0)))
        self.assertTrue(d.branch_followups)

    def test_attack_and_defense_can_be_enabled_separately(self):
        s=scenarios()['presión doble']
        self.assertEqual(search(s,0,mode='attack').first,propose(s,0)[0])
        self.assertEqual(search(s,0,mode='attack').branch_followups,())
        s=scenarios()['elixir lleno']
        self.assertEqual(search(s,0,mode='defense').first,propose(s,0)[0])
        self.assertEqual(search(s,0,mode='attack').phase,'ataque')

    def test_candidate_is_legal_with_many_elixir_and_both_orientations(self):
        for s in scenarios().values():
            for side in (0,1):
                self.assertIn(search(s,side).first,tuple(candidates(s,side)))

    def test_audited_default_keeps_incumbent_under_pressure(self):
        s=scenarios()['presión doble']
        self.assertEqual(audited_recommend(s,0),propose(s,0)[0])
    def test_experimental_rescue_is_not_default(self):
        s=replace(scenarios()['presión doble'],hp=(60,700,700,700))
        self.assertIn(search(s,0,mode='rescue').first,tuple(candidates(s,0)))
        self.assertEqual(audited_recommend(s,0),propose(s,0)[0])
    def test_unknown_hand_does_not_leak_into_two_phase_plan(self):
        s=scenarios()['presión doble']
        concealed=replace(s,cycle=(s.cycle[0],PACKS['Presión aérea']))
        self.assertEqual(search(s,0,('Duendes',)),search(concealed,0,('Duendes',)))

    def test_rechecks_after_new_opponent_action(self):
        s=scenarios()['elixir lleno']
        p=search(s,0)
        after=step(s,(p.first,Action('Esbirros',1,7)))
        updated=search(after,0)
        self.assertEqual(updated.phase,'defensa')
        self.assertIn(updated.first,tuple(candidates(after,0)))

    def test_critical_tower_is_not_the_same_as_end_of_game(self):
        s=State(hp=(700,0,700,700),elixir=(16,16))
        self.assertNotEqual(search(s,0).phase,'terminada')
        self.assertEqual(search(replace(s,hp=(0,0,700,700)),0).first,WAIT)
