from dataclasses import replace
from unittest import TestCase
from tactical_audit import hypotheses,propose
from tactics_sim import *

class TacticalAuditTests(TestCase):
    def test_hidden_hand_is_not_used(self):
        a=State()
        b=replace(a,cycle=(a.cycle[0],tuple(reversed(a.cycle[1]))))
        self.assertEqual(tuple(hypotheses(a,0,('Duendes',))),tuple(hypotheses(b,0,('Duendes',))))
        self.assertEqual(propose(a,0,('Duendes',)),propose(b,0,('Duendes',)))

    def test_recent_observations_update_hand_hypothesis(self):
        hand=next(hypotheses(State(),0,('Mosquetera','Esbirros'))).cycle[1][:4]
        self.assertIn('Esbirros',hand)

    def test_legal_per_side_and_known_cue(self):
        for s in scenarios().values():
            for side in (0,1):
                for mode in ('guard','chain'):
                    a,_=propose(s,side,mode=mode)
                    self.assertIn(a,tuple(candidates(s,side)))

    def test_avoid_spending_without_elixir(self):
        self.assertEqual(propose(scenarios()['sin elixir'],0)[0],WAIT)
