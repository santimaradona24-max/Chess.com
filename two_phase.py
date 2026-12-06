"""Two-action tactical experiment for the offline, simplified combat model."""
from dataclasses import dataclass
from functools import lru_cache
from tactics_sim import *
from tactical_audit import propose,hypotheses

@dataclass(frozen=True)
class Sequence:
    first:Action
    branch_followups:tuple[Action,...]
    advantage:float
    phase:str

def active_lanes(s,side):
    own=0 if side==0 else N
    return {u.lane for u in s.units if u.side!=side and abs(u.x-own)<=8
            and s.hp[side*2+u.lane]>0}

def search(s,side,seen=(),mode='both'):
    base,_=propose(s,side,seen,'guard')
    active=active_lanes(s,side)
    if any(s.hp[i]==s.hp[i+1]==0 for i in (0,2)):
        return Sequence(WAIT,(),0.0,'terminada')
    if (bool(active) and mode=='attack') or (not active and mode in ('defense','rescue')) or (len(active)==1 and mode=='triage'):
        return Sequence(base,(),0.0,'base')
    pool=tuple(candidates(s,side))
    if len(pool)==1:return Sequence(WAIT,(),0.0,'sin carta')
    other=1-side
    is_def=bool(active)
    home=0 if side==0 else N

    @lru_cache(maxsize=10000)
    def move(scene,ours=WAIT,theirs=WAIT):
        return step(scene,(ours,theirs) if side==0 else (theirs,ours))

    def idle(scene,n):
        for _ in range(n):scene=move(scene)
        return scene

    def utility(end):
        own=range(2*side,2*side+2);their=range(2*other,2*other+2)
        lost=sum(s.hp[i]-end.hp[i] for i in own)
        gained=sum(s.hp[i]-end.hp[i] for i in their)
        gone=sum(s.hp[i]>0 and end.hp[i]==0 for i in own)
        took=sum(s.hp[i]>0 and end.hp[i]==0 for i in their)
        pressure=sum(u.hp/(10+abs(u.x-home)*4) for u in end.units if u.side==other)
        if is_def:
            if mode=='rescue':
                # A save in the second lane matters before enemy tower chip.
                left_loss=max((s.hp[i]-end.hp[i] for i in own),default=0)
                dangerous=sum((s.hp[i]-end.hp[i])*1.7 for i in own if 0<s.hp[i]<=220)
                return .24*gained-1.7*lost-1.0*left_loss-1400*gone+220*took+3.5*end.elixir[side]-pressure-dangerous
            critical=0 if mode!='triage' else sum((s.hp[i]-end.hp[i])*.85 for i in own if 0<s.hp[i]<=300)
            return 1.0*gained-1.34*lost-880*gone+670*took+4*end.elixir[side]-pressure-critical
        return 1.24*gained-1.19*lost-880*gone+720*took+4*end.elixir[side]-pressure

    def plausible(scene):
        # One visible reaction per lane from hypothesized cards, plus no reaction.
        scored={}
        for a in candidates(scene,other):
            if not a.card:continue
            q=idle(move(scene,theirs=a),4)
            adverse=-utility(q)
            if a.lane not in scored or adverse>scored[a.lane][0]:scored[a.lane]=(adverse,a)
        return (WAIT,*(a for _,a in scored.values()))

    def second_move(scene):
        possible=[]
        # Follow-up can be immediate or a step later to regain elixir.
        for delay in (0,1):
            ready=idle(scene,delay)
            for a in candidates(ready,side):
                if delay and not a.card:continue
                final=idle(move(ready,ours=a),5-delay)
                possible.append((utility(final),a))
        return max(possible,key=lambda x:(x[0],x[1]==WAIT))

    def evaluate(a):
        futures=[]
        for guess in hypotheses(s,side,seen):
            for response in plausible(guess):
                next_scene=move(guess,ours=a,theirs=response)
                futures.append(second_move(next_scene))
        values=[n for n,_ in futures]
        spread=max(values)-min(values)
        mark=.57*min(values)+.43*sum(values)/len(values) if is_def else .44*min(values)+.56*sum(values)/len(values)
        if is_def and a.card and a.lane not in active and s.elixir[side]<=2*(CARDS[a.card].cost+2):
            mark-=55
        if not is_def and a.card and CARDS[a.card].tower_only and s.elixir[side]<2*(CARDS[a.card].cost+2):
            mark-=25
        return mark,tuple(k for _,k in futures),spread

    # First pass is inexpensive; keep the top choices per lane so one lane isn't pruned.
    ranked={}
    for a in pool:
        if a.card:
            ranked.setdefault(a.lane,[]).append((utility(idle(move(s,ours=a),6)),a))
    short=[base,WAIT]
    for group in ranked.values():
        short.extend(a for _,a in sorted(group,key=lambda p:p[0],reverse=True)[:2])
    candidates_by_score={a:evaluate(a) for a in dict.fromkeys(short)}
    first,(best,follow,_)=max(candidates_by_score.items(),key=lambda p:(p[1][0],p[0]==base))
    incumbent=candidates_by_score[base][0]
    margin=35 if is_def else 29
    if best-incumbent<margin:
        first=base
        follow=candidates_by_score[base][1]
        best=incumbent
    return Sequence(first,follow,max(0.,best-incumbent),'defensa' if is_def else 'ataque')

def gated_candidate(s,side,seen=()):
    """Reserve the experimental attack for observed fast-plus-heavy pressure."""
    victory={n for n in seen if n in CARDS and CARDS[n].tower_only}
    if not (len(victory)>=2 and any(CARDS[n].speed>=2 for n in victory)):
        return propose(s,side,seen,'guard')[0]
    return search(s,side,seen,mode='attack').first


def audited_recommend(s,side,seen=()):
    """Retain Guard: the new attack regressed on fresh seeds."""
    return propose(s,side,seen,'guard')[0]
