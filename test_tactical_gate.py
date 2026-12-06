import unittest
from dataclasses import replace as change
from tactical_gate import choose, Intent, Observation, ObservedCard, Place

F = 34
BASE = Observation(F, 7, ObservedCard('miner', 0, 3, F, True),
                   Place(77, 238, 'left', 'opponent', F, True),
                   True, False, True, True, opponent_target_standing=True,
                   friendly_pressure_lane='right')


class TacticalGate(unittest.TestCase):
    def test_attack_with_reserve_and_opposite_pressure(self):
        out = choose(BASE)
        self.assertIsNotNone(out)
        self.assertEqual((Intent.ATTACK, 'miner', 0, (77,238)),
                         (out.intent, out.card, out.slot, out.point))

    def test_attack_never_assumes_no_threat(self):
        for flag in (False, None):
            self.assertIsNone(choose(change(BASE, own_left_clear=flag)))
            self.assertIsNone(choose(change(BASE, own_right_clear=flag)))
        for e in (None, 0, 3, 6, 11):
            self.assertIsNone(choose(change(BASE, elixir=e)))
        self.assertIsNone(choose(change(BASE, approaching='hog_rider')))
        self.assertIsNone(choose(change(BASE, friendly_pressure_lane='left')))
        self.assertIsNone(choose(change(BASE, opponent_target_standing=False)))

    def test_card_cost_drag_ui_and_geometry(self):
        for c in (change(BASE.card, price=2), change(BASE.card, frame=F-1),
                  change(BASE.card, price_confirmed=False), change(BASE.card, slot=4)):
            self.assertIsNone(choose(change(BASE, card=c)))
        for p in (change(BASE.place, ownership='own'), change(BASE.place, measured_and_clear=False),
                  change(BASE.place, frame=F-1), change(BASE.place, lane='unknown'),
                  change(BASE.place, x=float('nan'))):
            self.assertIsNone(choose(change(BASE, place=p)))
        self.assertIsNone(choose(change(BASE, dragging=True)))
        self.assertIsNone(choose(change(BASE, in_battle=False)))

    def test_two_elixir_intercept_not_blind_attack(self):
        b = change(BASE, elixir=2, card=ObservedCard('bats', 2, 2, F, True),
                   place=Place(57, 383, 'left', 'own', F, True), approaching='skeleton_barrel',
                   approach_lane='left', own_target_standing=True, defense_line_has_splash=False)
        out = choose(b)
        self.assertEqual((Intent.DEFENSE, 'bats', (57, 383)), (out.intent, out.card, out.point))
        self.assertIsNone(choose(change(b, elixir=1)))
        self.assertIsNone(choose(change(b, approach_lane='right')))
        self.assertIsNone(choose(change(b, defense_line_has_splash=None)))
        self.assertIsNone(choose(change(b, defense_line_has_splash=True)))
        self.assertIsNone(choose(change(b, own_target_standing=False)))


if __name__ == '__main__':
    unittest.main()
