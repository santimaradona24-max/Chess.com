"""Projection of a simulation cue onto an independently calibrated arena."""
from dataclasses import dataclass
from arena import Arena
from tactics_sim import N,State,candidates
from timing import Plan

@dataclass(frozen=True)
class Mark:
    x:float
    y:float
    style:str
    card:str

def screen_point(arena,u,v):
    a,b,c,d,e,f,g,h=arena.matrix
    p,q=a-u*g,b-u*h
    r,s=d-v*g,e-v*h
    divider=p*s-q*r
    if abs(divider)<1e-9:return None
    x=((u-c)*s-q*(v-f))/divider*arena.w
    y=(p*(v-f)-(u-c)*r)/divider*arena.h
    return (x,y) if 0<=x<arena.w and 0<=y<arena.h else None

def cue(plan:Plan,scene:State,calibration:Arena|None, reliable=True):
    status=plan.status(scene,reliable)
    if calibration is None or status not in ('ahora','esperar'):return None
    a=plan.action
    if not a.card or not (0<=a.x<=N and a.lane in (0,1)):return None
    if status=='ahora' and a not in candidates(scene,plan.side):return None
    # Simulation ground coordinate 0 belongs at bottom, N at top.
    col=(calibration.cols*(1 if a.lane==0 else 3))//4
    row=(calibration.rows*(2*N+1-2*a.x))//(2*(N+1))
    u,v=(col+.5)/calibration.cols,(row+.5)/calibration.rows
    if calibration.flipped:u,v=1-u,1-v
    xy=screen_point(calibration,u,v)
    return None if xy is None else Mark(*xy,'ready' if status=='ahora' else 'prepare',a.card)
