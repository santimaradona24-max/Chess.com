"""Causal predict gate and independent tournament-inspired scenario checks."""
from dataclasses import dataclass
from math import isfinite
from tactics_sim import CARDS,Action,N,WAIT,candidates,roll,score
from tactical_audit import propose

@dataclass(frozen=True)
class Response:
    match:str
    start:int
    confirmed:int
    trigger:str
    lane:int
    card:str
    reply_lane:int

@dataclass(frozen=True)
class Verdict:
    use:bool
    estimate:float|None
    n:int
    reason:str

def decision(history,match,now,trigger,lane,expected,reply_lane,cycle,
             hit_value,miss_value,reserve,estimated_cost,reaction_value=0,minimum=4):
    if (lane not in (0,1) or reply_lane not in (0,1) or now<0 or minimum<1 or
        not all(isfinite(x) for x in (hit_value,miss_value,reserve,estimated_cost,reaction_value)) or
        min(reserve,estimated_cost)<0):
        raise ValueError('Invalid forecast parameters')
    if cycle is not None and (len(cycle)!=2 or not 0<=cycle[0]<=cycle[1]):
        raise ValueError('Invalid cycle interval')
    if cycle and cycle[0]>0:return Verdict(False,None,0,'la defensa sigue fuera de ciclo')
    if reserve<estimated_cost:return Verdict(False,None,0,'faltaría reserva defensiva')
    eligible={}
    for e in history:
        if e.match!=match or e.confirmed>=now or e.trigger!=trigger or e.lane!=lane:continue
        if not(0<=e.start<=e.confirmed):raise ValueError('Invalid observation time')
        k=(e.match,e.start,e.trigger,e.lane)
        if k in eligible and e!=eligible[k]:return Verdict(False,None,len(eligible),'observaciones contradictorias')
        eligible[k]=e
    n=len(eligible)
    if n<minimum:return Verdict(False,None,n,'faltan respuestas comparables')
    hits=sum(x.card==expected and x.reply_lane==reply_lane for x in eligible.values())
    probability=(hits+1)/(n+2)
    edge=probability*hit_value+(1-probability)*miss_value-reaction_value
    if probability<.65 or edge<=0:return Verdict(False,probability,n,'conviene reaccionar')
    return Verdict(True,probability,n,'anticipar solo mientras sigan válidos el ciclo y la reserva')

def opposite_pressure(s,side,commit_lane,commit_card,minimum_reserve=3):
    """Offer a counterattack only if the visible board supports it."""
    if commit_lane not in (0,1) or side not in (0,1) or commit_card not in CARDS:
        raise ValueError('Invalid deployment')
    if CARDS[commit_card].cost<5:return None
    own=0 if side==0 else N
    towerless=all(v==0 for v in s.hp[side*2:side*2+2])
    if towerless or any(u.side!=side and abs(u.x-own)<=4 for u in s.units):return None
    enemy=1-side
    defend_now=propose(s,side)[0]
    neutral=score(s,roll(s,side,defend_now),side)
    ready=[]
    for a in candidates(s,side):
        if (not a.card or a.lane==commit_lane or not CARDS[a.card].tower_only
            or a.x not in (5,N-5) or s.hp[enemy*2+a.lane]<=0
            or s.elixir[side]<2*(CARDS[a.card].cost+minimum_reserve)):
            continue
        value=score(s,roll(s,side,a),side)
        if value>=neutral:ready.append((value,a))
    return max(ready,key=lambda p:p[0])[1] if ready else None

def bridge_opportunity(cycle_interval,reserve,cost,enemy_has_other_verified_counter,threat_near):
    # Out-cycle is an information gate, not an unconditional launch order.
    if cycle_interval is None or cycle_interval[0]<=0:return False
    return reserve>=cost and not enemy_has_other_verified_counter and not threat_near
