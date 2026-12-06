from random import Random
from collections import Counter
from dataclasses import asdict
from pathlib import Path
import json
from central_defense import *

def scenes():
    families={'melee':('ground','ground'),'tanque-edificio':('tower_targeter','tower_targeter'),
              'tanque+apoyo':('tower_targeter','ground'),'distancia':('ranged','ranged'),
              'aire+melee':('flying','ground'),'hechizo':('spell','spell')}
    for seed in range(90,102):
        r=Random(seed)
        for name,kinds in families.items():
            flip=seed%2
            xs=tuple(reversed(LANES)) if flip else LANES
            u=tuple(Attacker(i,x,r.randint(0,2),x,r.randint(135,255),r.randint(37,74),k,3 if k=='ranged' else 1)
                    for i,(x,k) in enumerate(zip(xs,kinds)))
            yield name,seed,ArenaState(u,(r.randint(80,250),r.randint(80,250)),(2,3,5)[seed%3])
def main():
    summary=Counter()
    samples=[]
    for name,seed,s in scenes():
        base,a=pick_troops(s,False)
        better,b=pick_troops(s,True)
        lanes_only,c=pick_troops(s,True,False)
        assert lanes_only<=better
        summary["centro aislado","mejor" if lanes_only[:2]<better[:2] else "igual"]+=1
        summary["centro aislado","torres extra"]+=better[0]-lanes_only[0]
        assert base<=better  # same mechanics and shared choices, extra options only
        key='mejor' if better[:2]>base[:2] else 'igual'
        summary[name,key]+=1;summary['total',key]+=1
        summary['total','torres extra']+=better[0]-base[0]
        if key=='mejor' and b:
            summary['clase',b[0]]+=1
        samples.append(dict(group=name,seed=seed,state=asdict(s),building_only=(base,a),troops_in_lanes=(lanes_only,c),with_troops=(better,b)))
    for k,v in summary.items():print(k,v)
    g=[x for x in samples if x['with_troops'][0][:2]>x['building_only'][0][:2]]
    if g:print('muestra',g[0])
    Path('audit/lures.json').write_text(json.dumps(samples,ensure_ascii=False,indent=2))
if __name__=='__main__':main()
