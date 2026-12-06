from concurrent.futures import ProcessPoolExecutor
from collections import Counter
from dataclasses import asdict
from random import Random
import json
from tactics_sim import *
from timing import plan
from marker import cue
from arena import Arena
from audit_tactics import greedy

# These are synthetic archetypes. Costs/combat are model assumptions, not a balance patch.
CARDS.update({'Montapuercos':Card(4,245,92,1,2,tower_only=True),
 'Bebé Dragón':Card(4,270,48,2,1,True,True),'Valquiria':Card(4,325,57),
 'Bola de Fuego':Card(4,0,190,2,1,False,True),'Mini P.E.K.K.A':Card(4,290,105),
 'Gigante Noble':Card(6,380,79,3,1,tower_only=True),'Murciélagos':Card(2,85,48,1,2,True,True)})
PACKS={
 'Ciclo rápido': ('Montapuercos','Esqueletos','Duendes','Caballero','Arqueras','Flechas','Murciélagos','Mosquetera'),
 'Tanque pesado': ('Gigante','Gigante Noble','Mini P.E.K.K.A','Mosquetera','Bola de Fuego','Flechas','Bebé Dragón','Valquiria'),
 'Presión aérea': ('Bebé Dragón','Esbirros','Murciélagos','Mosquetera','Arqueras','Gigante','Flechas','Duendes'),
 'Doble presión': ('Montapuercos','Gigante Noble','Esbirros','Duendes','Valquiria','Mosquetera','Bola de Fuego','Esqueletos'),
 'Control': ('Caballero','Valquiria','Mini P.E.K.K.A','Mosquetera','Arqueras','Bola de Fuego','Flechas','Duendes'),
}
def target_policy(s,side,name):
    legal=tuple(candidates(s,side))
    own=0 if side==0 else N
    incoming=any(u.side!=side and abs(own-u.x)<=6 for u in s.units)
    def value(a):
        out=roll(s,side,a,horizon=7)
        raw=score(s,out,side)
        if not a.card:return raw
        c=CARDS[a.card]
        if name=='Ciclo rápido' and c.cost<=2:raw+=20
        if name=='Tanque pesado' and c.tower_only and not incoming:raw+=35
        if name=='Presión aérea' and c.air:raw+=22
        if name=='Control' and incoming and c.targets_air:raw+=14
        if name=='Doble presión' and sum(u.side==side and u.lane==a.lane for u in s.units)==0:raw+=16
        return raw
    return max(legal,key=value)

def geometry(flip=False):
    return Arena((360,620),[(43,45),(317,45),(345,565),(15,565)],
                 ((180,281),(.5,.5)),(18,26),flip,tolerance=.03)

def validate(p,s,m):
    arena=geometry(bool(p.side))
    mark=cue(p,s,arena)
    if not mark:return (False,None)
    loc=arena.locate(mark.x,mark.y)
    expected_col=int((.25 if p.action.lane==0 else .75)*18)
    expected_row=25-2*p.action.x
    assert loc and (loc.col,loc.row)==(expected_col,expected_row),(p,mark,loc)
    assert cue(p,s,arena,False) is None
    assert cue(p,s,None) is None
    if m:
        # Actual simulated board is no longer the idle projection.
        altered=replace(s,hp=tuple(v+1 if i==0 else v for i,v in enumerate(s.hp)))
        assert cue(p,altered,arena) is None
    return True, asdict(mark)

def battle(task):
    archetype,seed,side,*version=task
    if version:from tactical_audit import propose,hypotheses
    if version and version[0].startswith('2fase-'):from two_phase import search,gated_candidate
    observed=[]
    prior=WAIT
    applied=0
    rng=Random(20261205+seed+100000*list(PACKS).index(archetype))
    own=list(DECK);other=list(PACKS[archetype]);rng.shuffle(own);rng.shuffle(other)
    decks=[None,None];decks[side]=tuple(own);decks[1-side]=tuple(other)
    s=State(cycle=tuple(decks),elixir=(10,10))
    marks=0;audits=0;stored=None;actions=Counter()
    # Probe timing once while entering combat; use tactical policy for the full match.
    for tick in range(30):
        if tick==3:
            p=plan(s,side,max_delay=2,hypothetical=hypotheses(s,side,observed) if version else None)
            passed,mark=validate(p,s,tick==3)
            marks+=passed;audits+=1
            stored={'side':side,'tick':tick,'state':asdict(s),
                    'mark':mark,'status':p.status(s),'first':p.first,'last':p.last,'card':p.action.card}
        if version and version[0].startswith('2fase-'):
            if version[0]=='2fase-gated':
                a=gated_candidate(s,side,observed)
            else:
                a=search(s,side,observed,version[0].removeprefix('2fase-')).first
        else:
            a=propose(s,side,observed,('guard' if version[0]=='pro-pressure' else version[0]))[0] if version else choose(s,side)[0]
        if version and version[0]=='pro-pressure' and prior.card and prior.x==(10 if side==0 else 2):
            from predicts import opposite_pressure
            candidate=opposite_pressure(s,side,prior.lane,prior.card)
            if candidate is not None and candidate!=a:a=candidate;applied+=1
        b=target_policy(s,1-side,archetype)
        if b.card:observed.append(b.card)
        prior=b
        if a.card:actions[a.card]+=1
        s=step(s,(a,b) if side==0 else (b,a))
        if (s.hp[0]==s.hp[1]==0) or (s.hp[2]==s.hp[3]==0):break
    def value(k):
        towers=s.hp[2*k:2*k+2]
        return sum(x>0 for x in towers),sum(towers)
    return {'archetype':archetype,'seed':seed,'side':side,'ticks':s.time,
        'outcome':('G' if value(side)>value(1-side) else 'P' if value(side)<value(1-side) else 'E'),
        'hp':s.hp,'pro_overrides':applied,'marker_audits':audits,'visible_markers':marks,'example':stored,'actions':dict(actions)}

def main():
    tasks=[(p,n,s) for p in PACKS for n in range(10) for s in (0,1)]
    with ProcessPoolExecutor(max_workers=4) as pool:
        rows=list(pool.map(battle,tasks,chunksize=2))
    assert len(rows)==100 and len({(r['archetype'],r['seed'],r['side']) for r in rows})==100
    for p in PACKS:
        outcomes=Counter(x['outcome'] for x in rows if x['archetype']==p)
        print(p,dict(outcomes))
    print('Total',dict(Counter(x['outcome'] for x in rows)))
    print('Por lado',[(s,dict(Counter(x['outcome'] for x in rows if x['side']==s))) for s in (0,1)])
    print('Aros',sum(x['visible_markers'] for x in rows),'sobre',sum(x['marker_audits'] for x in rows))
    with open('audit/match100.json','w') as out:json.dump(rows,out,ensure_ascii=False,indent=2)
if __name__=='__main__':main()
