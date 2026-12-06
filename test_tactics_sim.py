import unittest
from tactics_sim import *
class TacticsTests(unittest.TestCase):
    def test_no_unaffordable_or_unavailable_card(self):
        s=scenarios()['sin elixir']
        self.assertEqual(list(candidates(s,0)),[WAIT])
        with self.assertRaises(ValueError): step(s,(Action('Gigante',0,5),WAIT))
        with self.assertRaises(ValueError): step(replace(s,elixir=(20,20)),(Action('Flechas',0,12),WAIT))
    def test_hand_queue(self):
        s=step(scenarios()['captura'],(Action('Caballero',0,2),WAIT))
        self.assertEqual(s.elixir[0],11)
        self.assertEqual((s.cycle[0][3],s.cycle[0][-1]),('Flechas','Caballero'))
    def test_air_targeting(self):
        s=State(units=(unit(0,0,6,'Caballero'),unit(1,0,7,'Esbirros')))
        after=step(s,(WAIT,WAIT))
        self.assertEqual(next(u.hp for u in after.units if u.side==1),140)
    def test_spawn_side_legality(self):
        for s in scenarios().values():
            for side in (0,1):
                a,_=choose(s,side)
                self.assertIn(a,list(candidates(s,side)))
    def test_split_prioritizes_tower_in_danger(self):
        a,_=choose(scenarios()['presión doble'],0)
        self.assertEqual(a.lane,0)
        self.assertTrue(a.card)
    def test_stock_never_grows_above_cap(self):
        s=step(State(elixir=(20,20)),(WAIT,WAIT))
        self.assertEqual(s.elixir,(20,20))
