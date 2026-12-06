import json
from collections import Counter
from dataclasses import asdict
from itertools import product
from random import Random
from pathlib import Path
from central_defense import *

def gen(start,num):
    for seed in range(start,start+num):
        r=Random(77+seed)
        for family in ('two_ground','mixed','air','spell','single_ground','no_budget'):
            kinds={'two_ground':('tower_targeter','ground'),'mixed':('tower_targeter','flying'),
                   'air':('flying','flying'),'spell':('spell','spell'),'single_ground':('ground',),
                   'no_budget':('tower_targeter','tower_targeter')}[family]
            attackers=tuple(Attacker(i,lane,r.randint(-1,2),lane,r.randint(120,260),r.randint(35,90),kind)
                            for i,(lane,kind) in enumerate(zip(LANES,kinds)))
            s=ArenaState(attackers,(r.randint(100,340),r.randint(100,340)),2 if family=='no_budget' else 4)
            yield family,seed,s

def main():
    out=[]
    for start,count,name in ((0,6,'development'),(50,12,'held_out')):
        stats=Counter()
        for family,seed,s in gen(start,count):
            a,ap=pick(s,False)
            b,bp=pick(s,True)
            # No choice increase can worsen an exhaustive oracle in identical mechanics.
            assert b>=a
            # Treat improvement only as more surviving towers or more tower HP.
            result='mejor' if b[:2]>a[:2] else 'igual'
            for k in (family,'total'):
                stats[k,result]+=1
                stats[k,'torres extra']+=b[0]-a[0]
                stats[k,'diferencia hp']+=b[1]-a[1]
            out.append({'set':name,'family':family,'seed':seed,'state':asdict(s),
                        'baseline':a,'baseline_location':ap,'central':b,'central_location':bp,'outcome':result})
        for k in ('two_ground','mixed','air','spell','single_ground','no_budget','total'):
            print(name,k,[(v,stats[k,v]) for v in ('mejor','igual','torres extra','diferencia hp')])
    Path('audit/central-defense.json').write_text(json.dumps(out,indent=1))
if __name__=='__main__':main()
