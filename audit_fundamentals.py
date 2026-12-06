from itertools import product
from collections import Counter
from pathlib import Path
import json
from fundamentals import *
from tactical_audit import propose
from tactics_sim import State,unit,N

def scenes():
    for side,lane,stock,threat,x,extra in product((0,1),(0,1),(6,12,18),('aérea','terrestre'),(2,4),(False,True)):
        card='Esbirros' if threat=='aérea' else 'Caballero'
        g=unit(1-side,lane,x if side==0 else N-x,card)
        hp=[560]*4;hp[2*side+lane]=220
        mana=(stock,6) if side==0 else (6,stock)
        foes=(g,)
        if extra:
            support=unit(1-side,1-lane,6,'Duendes')
            foes=(*foes,support)
        yield side,lane,stock,threat,State(tuple(hp),foes,mana)

def main():
    counters=Counter();out=[]
    for side,lane,stock,threat,s in scenes():
        old=propose(s,side)[0]
        results=response_results(s,side)
        a=next(q for q in results if q.action==old)
        b=defend(s,side)
        for tag in ('total',threat):
            if a.towers_lost!=b.towers_lost:counters[tag,'torres']+=a.towers_lost-b.towers_lost
            if a.cost>b.cost and a.damage==b.damage:counters[tag,'ahorra con mismo daño']+=1
            if b.damage!=a.damage:counters[tag,'reduce daño' if sum(b.damage)<sum(a.damage) else 'más daño']+=1
            if a.action!=b.action:counters[tag,'cambia']+=1
        out.append(dict(side=side,lane=lane,stock=stock,threat=threat,
                        base=[a.action.display(),a.cost,a.damage,a.towers_lost],
                        simple=[b.action.display(),b.cost,b.damage,b.towers_lost]))
    print(len(out),'escenarios independientes')
    for k,v in counters.items():print(k,v)
    Path('audit/fundamentals.json').write_text(json.dumps(out,ensure_ascii=False,indent=1))
if __name__=='__main__':main()
