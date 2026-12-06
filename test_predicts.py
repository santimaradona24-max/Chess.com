from dataclasses import replace
from unittest import TestCase
from match100 import PACKS
from predicts import *
from tactics_sim import State,unit,DECK
def repeated(cards,match='scene'):
    return [Response(match,i*2,i*2+1,'push',0,c,0) for i,c in enumerate(cards)]
def d(events,**kw):
    inputs=dict(match='scene',now=20,trigger='push',lane=0,expected='Esqueletos',
                reply_lane=0,cycle=(0,1),hit_value=90,miss_value=-65,reserve=5,estimated_cost=3,reaction_value=12)
    return decision(events,**(inputs|kw))
class PredictTests(TestCase):
    def test_repeated_stable_response_and_value(self):
        p=d(repeated(['Esqueletos']*4))
        self.assertTrue(p.use)
        self.assertAlmostEqual(p.estimate,5/6)
    def test_no_automatic_predict_in_first_encounter(self):
        self.assertFalse(d(repeated([])).use)
    def test_failures_and_no_reply_stay_in_denominator(self):
        self.assertFalse(d(repeated(['Esqueletos','', 'Esqueletos','Caballero'])).use)
    def test_no_future_or_same_tick_lookahead(self):
        self.assertEqual(d(repeated(['Esqueletos']*5),now=7).n,3)
    def test_cycle_and_reserve_override_predict(self):
        e=repeated(['Esqueletos']*5)
        self.assertFalse(d(e,cycle=(1,2)).use)
        self.assertFalse(d(e,reserve=2).use)
        self.assertFalse(d(e,miss_value=-600).use)
    def test_no_read_across_game_or_shift_to_wrong_lane(self):
        self.assertFalse(d(repeated(['Esqueletos']*5,'other')).use)
        self.assertFalse(d(repeated(['Esqueletos']*5),reply_lane=1).use)
    def test_dedup_and_contradiction(self):
        e=repeated(['Esqueletos']*3)
        self.assertEqual(d(e+e).n,3)
        self.assertFalse(d(e+[replace(e[0],card='Caballero')]).use)
    def test_outcycle_not_enough_if_another_counter_or_pressure(self):
        self.assertTrue(bridge_opportunity((1,2),5,4,False,False))
        self.assertFalse(bridge_opportunity((1,2),5,4,True,False))
        self.assertFalse(bridge_opportunity((1,2),5,4,False,True))
        self.assertFalse(bridge_opportunity((0,2),5,4,False,False))
    def test_cross_lane_is_conditional(self):
        for lane in (0,1):
            s=State(units=(unit(1,lane,10,'Gigante'),), elixir=(20,3))
            push=opposite_pressure(s,0,lane,'Gigante')
            self.assertIsNotNone(push)
            self.assertEqual(push.lane,1-lane)
            self.assertIsNone(opposite_pressure(replace(s,units=(unit(1,lane,3,'Gigante'),)),0,lane,'Gigante'))
            self.assertIsNone(opposite_pressure(replace(s,elixir=(10,3)),0,lane,'Gigante'))
