import unittest
from dataclasses import replace
from tactics_sim import State,scenarios,candidates,step,WAIT,Action
from timing import plan,mix,delayed_roll,idle

class TimingTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.scenes=scenarios()
        cls.plans={n:plan(s,0) for n,s in cls.scenes.items()}

    def test_capture_prefers_a_short_wait(self):
        p=self.plans['captura'];s=self.scenes['captura']
        self.assertEqual((p.action.card,p.action.lane),( 'Caballero',0))
        self.assertEqual(p.status(s),'esperar')
        self.assertEqual(p.status(p.predicted[p.first-s.time]),'ahora')
        late=idle(s,p.last+1)[-1]
        self.assertEqual(p.status(late),'vencido')

    def test_immediate_anti_air(self):
        p=self.plans['aéreo derecha']
        self.assertEqual(p.status(p.origin),'ahora')
        self.assertEqual((p.action.card,p.action.lane),('Arqueras',1))

    def test_wait_with_no_play(self):
        p=self.plans['sin elixir']
        self.assertEqual((p.action,p.status(p.origin)),(WAIT,'sin_jugada'))

    def test_visible_change_invalidates_old_countdown(self):
        p=self.plans['captura']
        s=step(p.origin,(WAIT,Action('Caballero',1,10)))
        self.assertEqual(p.status(s),'recalcular')

    def test_unreliable_scene_cancels(self):
        p=self.plans['elixir lleno']
        self.assertEqual(p.status(p.origin,reliable=False),'recalcular')
        self.assertEqual(plan(p.origin,0,verified=False).action,WAIT)

    def test_does_not_treat_backwards_clock_as_same_state(self):
        s=replace(self.scenes['elixir lleno'],time=9)
        p=plan(s,0)
        self.assertEqual(p.status(replace(s,time=8)),'recalcular')
        self.assertGreaterEqual(p.first,9)

    def test_every_active_time_is_legal(self):
        for p in self.plans.values():
            if p.action==WAIT:continue
            for t in range(p.first,p.last+1):
                q=p.predicted[t-p.origin.time]
                self.assertEqual(p.status(q),'ahora')
                self.assertIn(p.action,candidates(q,0))

    def test_mirror_side_action_routing(self):
        a=Action('Caballero',1,10)
        self.assertEqual(mix(1,a,WAIT),(WAIT,a))
        self.assertIsNone(delayed_roll(State(),1,Action('Caballero',0,2),0,WAIT,0,5))

    def test_terminal_fails_closed(self):
        s=State(hp=(0,0,700,700))
        self.assertEqual(plan(s,0).status(s),'sin_jugada')

    def test_one_lost_tower_is_not_game_over(self):
        s=State(hp=(700,0,700,700),elixir=(20,8))
        p=plan(s,0)
        self.assertNotEqual(p.reason,'sin estado fiable o fase terminada')
    def test_hidden_deck_does_not_invalidate_unchanged_field(self):
        from tactical_audit import hypotheses
        s=self.scenes['aéreo derecha']
        p=plan(s,0,hypothetical=hypotheses(s,0,()))
        hidden=replace(s,cycle=(s.cycle[0],tuple(reversed(s.cycle[1]))))
        self.assertEqual(p.status(s),p.status(hidden))
        q=plan(hidden,0,hypothetical=hypotheses(hidden,0,()))
        self.assertEqual((p.action,p.first,p.last),(q.action,q.first,q.last))
    def test_rejects_invalid_search(self):
        for kwargs in ({'max_delay':6},{'horizon':5},{'slack':-1}):
            with self.assertRaises(ValueError):plan(State(),0,**kwargs)

if __name__=='__main__': unittest.main()
