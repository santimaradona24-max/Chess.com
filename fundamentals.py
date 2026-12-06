"""Base 1v1 rules backed by published documentation and local test fixtures."""
from dataclasses import dataclass
from fractions import Fraction as F
from replay_engine import Replay,Range
from tactics_sim import CARDS,WAIT,candidates,roll,State
from predicts import bridge_opportunity

def standard_elixir(base_per_second,initial):
    """Use a measured base rate; 1x till 120s, 2x till 240s, then 3x."""
    rate=F(base_per_second)
    if rate<=0:raise ValueError('base rate must be positive')
    return Replay(initial,((0,rate),(120000,2*rate),(240000,3*rate)))

@dataclass(frozen=True)
class Response:
    action:object
    cost:int
    damage:tuple
    towers_lost:int
    reserve:int
    outcome:State
    trade:int|None

def response_results(s,side=0,enemy_cost=None,horizon=8):
    if side not in (0,1) or horizon<1 or (enemy_cost is not None and enemy_cost<0):
        raise ValueError('Invalid defense scenario')
    out=[]
    for a in candidates(s,side):
        new=roll(s,side,a,horizon=horizon)
        cost=CARDS[a.card].cost if a.card else 0
        ours=range(2*side,2*side+2)
        damage=tuple(s.hp[i]-new.hp[i] for i in ours)
        gone=sum(s.hp[i]>0 and new.hp[i]==0 for i in ours)
        out.append(Response(a,cost,damage,gone,s.elixir[side]-2*cost,new,
                            None if enemy_cost is None else enemy_cost-cost))
    return tuple(out)

def defend(s,side=0,enemy_cost=None,horizon=8,tolerance=20):
    if tolerance<0:raise ValueError('Invalid damage budget')
    options=response_results(s,side,enemy_cost,horizon)
    minimum_lost=min(a.towers_lost for a in options)
    safe=[a for a in options if a.towers_lost==minimum_lost]
    min_dmg=min(sum(a.damage) for a in safe)
    viable=[a for a in safe if sum(a.damage)<=min_dmg+tolerance]
    pick=min(viable,key=lambda a:(a.cost,max(a.damage),sum(a.damage),not bool(a.action.card)))
    # Spending less is only a positive trade if the defense actually works.
    if pick.towers_lost or sum(pick.damage)>tolerance:
        return Response(pick.action,pick.cost,pick.damage,pick.towers_lost,pick.reserve,pick.outcome,None)
    return pick

def counterpush_allowed(s,side,lane,budget,backup_reserve):
    if side not in (0,1) or lane not in (0,1) or min(budget,backup_reserve)<0:
        raise ValueError('Invalid counter-push')
    home=0 if side==0 else 12
    surviving=any(u.side==side and u.lane==lane and u.hp>0 for u in s.units)
    danger=any(u.side!=side and abs(u.x-home)<=4 for u in s.units)
    has_tower=s.hp[2*(1-side)+lane]>0
    return surviving and not danger and has_tower and s.elixir[side]>=2*(budget+backup_reserve)

def attack_window(counter_range,cost,usable_elixir,reserve,alternate_counter=False,under_pressure=False):
    if min(cost,usable_elixir,reserve)<0:raise ValueError('Invalid economic input')
    return bridge_opportunity(counter_range,usable_elixir-reserve,cost,alternate_counter,under_pressure)
