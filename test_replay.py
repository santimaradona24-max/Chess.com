from fractions import Fraction as F
import unittest
from replay_engine import Event, Range, Replay

class ReplayTests(unittest.TestCase):
    def setUp(self):
        # Synthetic phases/costs: these are fixtures, not a claim about game timings.
        self.r = Replay(Range(F(5),F(5)),((0,F(1,2)),(4000,F(1)),(9000,F(3,2))))
    def test_phase_boundaries(self):
        self.assertEqual(self.r.regen(3000,5000),F(3,2))
        self.assertEqual(self.r.regen(8000,10000),F(5,2))
    def test_full_does_not_bank_elixir(self):
        self.r.add(Event('a',11000,'play',2,2,'card'))
        self.assertEqual(self.r.at(11000)[0],Range(F(8),F(8)))
    def test_ability_spends_without_cycling(self):
        self.r.add(Event('a',1000,'play',1,1,'card'))
        self.r.add(Event('b',2000,'ability',2,2))
        state,cycle,_ = self.r.at(2000)
        self.assertEqual((state,cycle),(Range(F(3),F(3)),{'card':4}))
    def test_four_other_plays_cycle(self):
        self.r.add(Event('a',0,'play',1,1,'card'))
        for i in range(1,5):
            self.r.add(Event(str(i),300*i,'play',1,1,'other'+str(i)))
        self.assertEqual(self.r.at(1400)[1]['card'],0)
    def test_duplicate_not_charged_twice(self):
        event=Event('a',0,'play',2,2,'card')
        self.r.add(event);self.r.add(event)
        self.assertEqual(self.r.at(0)[0],Range(F(3),F(3)))
        with self.assertRaises(ValueError): self.r.add(Event('a',1,'spend',2,2))
    def test_correction_and_timestamp(self):
        self.r.add(Event('b',1000,'play',1,1,'card'))
        self.r.add(Event('a',500,'sync',2,3))
        self.assertEqual(self.r.at(499)[0],Range(F(10499,2000),F(10499,2000)))
        self.assertEqual(self.r.at(1000)[0],Range(F(5,4),F(9,4)))
    def test_extra_income_and_uncertain_cost(self):
        self.r.add(Event('a',0,'gain',1,2));self.r.add(Event('b',0,'spend',2,4,order=1))
        self.assertEqual(self.r.at(0)[0],Range(F(2),F(5)))
    def test_infeasible_spend_exposes_issue(self):
        self.r.add(Event('a',0,'ability',6,6))
        self.assertEqual(self.r.at(0),(Range(F(0),F(10)),{},('a',)))
    def test_gap_invalidates_old_estimate(self):
        self.r.add(Event('a',0,'play',1,1,'card'))
        self.r.add(Event('b',1,'gap'))
        self.assertEqual(self.r.at(1),(Range(F(0),F(10)),{},('b',)))
    def test_unknown_spend_does_not_claim_exact_cycle(self):
        self.r.add(Event('a',0,'play',1,1,'card'))
        self.r.add(Event('b',1,'spend',1,3))
        self.assertEqual(self.r.at(1)[1],{})
    def test_timestamp_collision_requires_order(self):
        self.r.add(Event('late',0,'gain',4,4,order=1))
        with self.assertRaises(ValueError): self.r.add(Event('same',0,'spend',3,3,order=1))
        self.r.add(Event('early',0,'spend',3,3))
        self.assertEqual(self.r.at(0)[0],Range(F(6),F(6)))

    def test_invalid_schema(self):
        with self.assertRaises(ValueError): self.r.add(Event('bad',1,'play'))
        with self.assertRaises(ValueError): self.r.add(Event('bad',1,'gain',5,2))
        with self.assertRaises(ValueError): Replay(Range(F(0),F(10)),((5000,F(1)),))

if __name__ == '__main__': unittest.main()
