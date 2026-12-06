"""Alternative policy with observable opponent hypotheses and delayed responses."""
from tactics_sim import *
from math import inf
from functools import lru_cache

GENERIC=(
 ('Arqueras','Duendes','Caballero','Flechas'),
 ('Esbirros','Mosquetera','Gigante','Esqueletos'),
)
def hypotheses(s,side,seen):
    enemy=1-side
    # No access to the true opponent hand or cycle. Observations are played-card names.
    seen=tuple(dict.fromkeys(reversed([name for name in seen if name in CARDS])))
    for i,default in enumerate(GENERIC):
        order=tuple(dict.fromkeys((*seen[i::2][:2],*default,*DECK)))
        deck=order[:8]
        decks=[None,None];decks[side]=s.cycle[side];decks[enemy]=deck
        yield replace(s,cycle=tuple(decks))

def quality(before,after,side):
    own=range(2*side,2*side+2);enemy=range(2*(1-side),2*(1-side)+2)
    lost=sum(before.hp[i]-after.hp[i] for i in own)
    hit=sum(before.hp[i]-after.hp[i] for i in enemy)
    own_down=sum(before.hp[i]>0 and after.hp[i]==0 for i in own)
    other_down=sum(before.hp[i]>0 and after.hp[i]==0 for i in enemy)
    # Use absolute tower-value change, not two separate asymmetric heuristics.
    return 1.0*hit-1.12*lost+650*other_down-700*own_down+5*after.elixir[side]

def propose(s,side,seen=(),mode='guard'):
    enemy=1-side
    pool=tuple(candidates(s,side))
    if len(pool)==1:return WAIT,0.
    hyp=tuple(hypotheses(s,side,seen))
    @lru_cache(maxsize=4096)
    def move(st,ours=WAIT,theirs=WAIT):
        return step(st,(ours,theirs) if side==0 else (theirs,ours))

    def roll(st,a=WAIT,b=WAIT,delay=0,length=9,extra=WAIT):
        for t in range(length):
            x=a if t==0 else WAIT
            y=b if t==delay else extra if t==2 else WAIT
            if y!=WAIT and y not in candidates(st,enemy):y=WAIT
            st=move(st,x,y)
        return st

    def attacks(st,delay):
        pool=tuple(candidates(st,enemy))
        if not pool:return ()
        best={}
        for b in pool:
            if not b.card:continue
            pts=quality(st,roll(st,b=b,length=6),enemy)
            if b.lane not in best or pts>best[b.lane][0]:
                best[b.lane]=(pts,b)
        return tuple((b,delay) for _,b in best.values())

    sets=[]
    for base in hyp:
        late=move(move(base))
        first=attacks(base,0)
        responses=[(b,d,WAIT) for b,d in ((WAIT,0),*first,*attacks(late,2))]
        if mode=='chain':
            for b,_ in first:
                after=move(move(base,theirs=b))
                responses.extend((b,0,c) for c,_ in attacks(after,2) if b.lane!=c.lane)
        sets.append((base,responses))
    opts=[]
    for a in pool:
        vals=[quality(base,roll(base,a,b,d,extra=c),side) for base,r in sets for b,d,c in r]
        h=CARDS.get(a.card)
        price=2*h.cost if h else 0
        reserve=s.elixir[side]-price
        if mode in ('guard','chain'):
            # Penalise reaching zero without an affordable response. Cheap defense is exempt.
            opening_tax=max(0,4-reserve)*14 if h and h.cost>=4 else 0
            value=.54*min(vals)+.46*(sum(vals)/len(vals))-opening_tax
        elif mode=='split':
            # Penalize committing resources to one lane when the other lane is
            # already occupied by live enemies. No penalty for choosing to wait.
            own=0 if side==0 else N
            routes={u.lane for u in s.units if u.side==enemy and abs(u.x-own)<=7}
            opening_tax=max(0,5-reserve)*14 if h and h.cost>=4 else 0
            pressure_tax=max(0,7-reserve)*13 if h and (routes-{a.lane}) else 0
            value=.46*min(vals)+.54*(sum(vals)/len(vals))-opening_tax-pressure_tax
        else:
            value=.26*min(vals)+.74*(sum(vals)/len(vals))
        opts.append((value,a))
    value,a=max(opts,key=lambda x:(x[0],x[1]==WAIT))
    return a,value
