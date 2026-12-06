import unittest
from fractions import Fraction as F
from itertools import product, permutations
from replay_engine import Range,Replay
from timeline import Reading
from replay_uncertainty import summarize, UNKNOWN

def obs(id,lo,hi,kind='deploy',card='x',player='opponent'):
    return [Reading(id,hi,lo,hi,player,kind,card,'origin' if kind=='spawn' else ''),
            Reading(id,hi+1,lo,hi+1,player,kind,card,'origin' if kind=='spawn' else '')]

class EstimateTests(unittest.TestCase):
    def setUp(self):
        self.rules=Replay(Range(F(8),F(8)),((0,F(1)),))
    def calc(self,data,now,values,gaps=()):
        return summarize(data,now,self.rules,'opponent',values,gaps)
    def test_no_future_confirmation(self):
        data=obs('a',900,1000)
        self.assertEqual(self.calc(data,1000,{'a':(2,2)}).elixir,UNKNOWN)
        self.assertEqual(self.calc(data,1001,{'a':(2,2)}).elixir.low,F('7.001'))
    def test_ambiguous_order_counts_as_range(self):
        data=obs('a',0,10,card='A')+obs('b',5,20,card='B')
        result=self.calc(data,30,{'a':(1,1),'b':(1,1)})
        self.assertEqual(result.until_return,{'A':(3,4),'B':(3,4)})
        self.assertEqual(len(result.unordered),1)
    def test_abilities_and_spawn_do_not_rotate(self):
        data=obs('a',10,20)+obs('b',30,40,'ability')+obs('c',50,60,'spawn')
        result=self.calc(data,70,{'a':(2,2),'b':(1,1)})
        self.assertEqual(result.until_return,{'x':(4,4)})
        self.assertEqual(result.elixir,Range(F('5.07'),F('5.07')))
    def test_loser_other_side_not_mixed(self):
        data=obs('a',10,20,player='local')+obs('b',30,40)
        self.assertEqual(self.calc(data,50,{'b':(3,3)}).elixir,Range(F('5.05'),F('5.05')))
    def test_gap_does_not_restore_exact_card_cycle(self):
        data=obs('a',10,20)+obs('b',50,60,card='y')
        r=self.calc(data,70,{'a':(1,1),'b':(1,1)},gaps=(30,))
        self.assertEqual(r.until_return,{'y':(4,4)})
    def test_cross_side_identity_conflict_invalidates_estimate(self):
        data=obs('a',0,20)+obs('a',0,20,player='local')
        r=self.calc(data,25,{'a':(3,3)})
        self.assertEqual((r.unknown,r.elixir,r.until_return),(('a',),UNKNOWN,{}))
    def test_unknown_cost_never_treated_as_free(self):
        data=obs('a',10,20)
        r=self.calc(data,21,{})
        self.assertEqual((r.unknown,r.until_return),(('a',),{}))
        self.assertGreater(r.elixir.high-r.elixir.low,9)
    def test_bounds_against_discrete_exhaustive_oracle(self):
        # Evaluate exact realisations independently at 1-second resolution. Includes
        # cap leakage, a debit, income and a different order for simultaneous events.
        for start,fee,gain in product(range(11),range(1,6),range(1,6)):
            rules=Replay(Range(F(start),F(start)),((0,F(1)),))
            data=obs('d',0,2000)+obs('g',1000,3000,'income')
            found=summarize(data,4000,rules,'opponent',{'d':(fee,fee),'g':(gain,gain)})
            for td,tg in product(range(3),range(1,4)):
                for order in permutations(((td,-fee),(tg,gain))):
                    if order[0][0]>order[1][0]:continue
                    elixir=start; t=0
                    for time,delta in order:
                        elixir=min(10,elixir+time-t);t=time
                        if elixir+delta<0:break
                        elixir=min(10,elixir+delta)
                    else:
                        real=min(10,elixir+4-t)
                        self.assertTrue(found.elixir.low<=real<=found.elixir.high,
                                        (start,fee,gain,order,real,found))

if __name__=='__main__':unittest.main()
