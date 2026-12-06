import unittest
from arena import Arena
from timeline import Reading,combine,relation,card_actions,as_known_at,overlap_groups

class ArenaTests(unittest.TestCase):
    def setUp(self):
        self.c=[(100,200),(500,200),(600,1100),(0,1100)]
        self.mid=((300,560),(.5,.5))
    def standard(self, flipped=False):
        return Arena((600,1400),self.c,self.mid,(18,32),flipped)
    def test_perspective_and_region(self):
        a=self.standard()
        self.assertEqual((a.locate(410,400).side,a.locate(410,400).lane),('opponent','right'))
        self.assertEqual((a.locate(150,850).side,a.locate(150,850).lane),('local','left'))
        self.assertEqual(a.locate(300,560).side,'center')
    def test_rotation(self):
        normal=self.standard().locate(410,400)
        inverted=self.standard(True).locate(410,400)
        self.assertEqual((normal.col+inverted.col,normal.row+inverted.row),(17,31))
        self.assertEqual((inverted.side,inverted.lane),('local','left'))
    def test_wrong_marker_fails(self):
        with self.assertRaises(ValueError): Arena((600,1400),self.c,((300,650),(.5,.5)),(18,32))
    def test_crossed_geometry(self):
        with self.assertRaises(ValueError): Arena((600,1400),[self.c[i] for i in (0,2,1,3)],self.mid,(18,32))
    def test_hud_never_is_an_arena_cell(self):
        for p in [(300,80),(599,380),(300,1320)]:
            self.assertIsNone(self.standard().locate(*p))
    def test_resolution_invariance(self):
        q=Arena((1200,2800),[(2*x,2*y) for x,y in self.c],((600,1120),(.5,.5)),(18,32))
        self.assertEqual(q.locate(820,800),self.standard().locate(410,400))

def observations(id,first,last,kind='deploy',card='x',player='opponent',source=''):
    return [Reading(id,1,first,last,player,kind,card,source),
            Reading(id,2,first,last+20,player,kind,card,source)]

class TimelineTests(unittest.TestCase):
    def test_multiple_detections_in_one_frame_not_independent(self):
        p=observations('a',80,100)[0]
        self.assertEqual(combine([p,p]),((),()))
    def test_duplicates_and_scrambled_frames(self):
        data=observations('a',80,100)+observations('b',110,120)
        a,b=combine(reversed(data+data))[0]
        self.assertEqual((a.supporting_frames,b.supporting_frames,relation(a,b)),(2,2,'before'))
        self.assertEqual(relation(b,a),'after')
    def test_later_visual_appearance_is_not_proof_of_order(self):
        a,b=combine(observations('slow',80,400)+observations('fast',85,105))[0]
        self.assertEqual(relation(a,b),'undetermined')
    def test_spawn_and_ability_not_card_plays(self):
        data=observations('play',20,30)+observations('child',40,50,'spawn',source='play')+observations('ability',60,70,'ability')
        accepted,_=combine(data)
        self.assertEqual(len(accepted),3)
        self.assertEqual([x.id for x in card_actions(accepted,'opponent')],['play'])
    def test_conflicting_identity_abstains(self):
        data=[*observations('a',80,100),*observations('a',80,100,card='other')]
        self.assertEqual(combine(data),((),('a',)))
    def test_distinct_same_card_deployments_kept(self):
        accepted,_=combine(observations('one',100,110)+observations('two',115,120))
        self.assertEqual(len(card_actions(accepted,'opponent')),2)
    def test_no_guess_support_on_impossible_window(self):
        a,b=observations('one',100,110)
        b=Reading('one',2,120,140,'opponent','deploy','x')
        self.assertEqual(combine([a,b]),((),('one',)))
    def test_no_hindsight_before_confirmation(self):
        data=observations('a',85,100)+observations('b',110,120)
        self.assertEqual([x.id for x in as_known_at(data,120)[0]],['a'])
        self.assertEqual([x.id for x in as_known_at(data,140)[0]],['a','b'])
    def test_transitive_temporal_overlap_keeps_a_group(self):
        data=observations('a',80,105)+observations('b',100,120)+observations('c',110,130)+observations('d',140,150)
        self.assertEqual([len(g) for g in overlap_groups(combine(data)[0])],[3,1])
    def test_unknown_spawn_parent_rejected(self):
        with self.assertRaises(ValueError): combine(observations('child',40,50,'spawn'))

if __name__=='__main__':unittest.main()
