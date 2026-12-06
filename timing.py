"""Bounded rollout coach for the local simplified Clash testbed."""
from dataclasses import dataclass,replace
from functools import lru_cache
from tactics_sim import WAIT,Action,State,candidates,score,step

@dataclass(frozen=True)
class Plan:
    side: int
    action: Action
    origin: State
    first: int
    last: int
    favor: float
    reason: str
    predicted: tuple[State,...]

    def status(self, scene:State, reliable:bool=True)->str:
        elapsed=scene.time-self.origin.time
        if elapsed<0 or not reliable:return 'recalcular'
        if scene.time>self.last:return 'vencido'
        if elapsed>=len(self.predicted) or not same_scene(scene,self.predicted[elapsed],self.side):
            return 'recalcular'
        if not self.action.card:return 'sin_jugada'
        if scene.time<self.first:return 'esperar'
        return 'ahora' if self.action in candidates(scene,self.side) else 'recalcular'

def same_scene(a,b,side):
    return (a.time,a.hp,a.units,a.elixir,a.cycle[side])==(b.time,b.hp,b.units,b.elixir,b.cycle[side])

def mix(side,own=WAIT,enemy=WAIT):
    return (own,enemy) if side==0 else (enemy,own)

def idle(s,n):
    records=[s]
    for _ in range(n):records.append(step(records[-1],(WAIT,WAIT)))
    return tuple(records)

def summarize_values(raw):
    return .65*min(raw)+.35*sum(raw)/len(raw)

def delayed_roll(initial,side,own,delay,enemy,enemy_delay,horizon,advance=step):
    s=initial
    for t in range(horizon):
        a=own if t==delay else WAIT
        b=enemy if t==enemy_delay else WAIT
        if a!=WAIT and a not in candidates(s,side):return None
        if b!=WAIT and b not in candidates(s,1-side):return None
        s=advance(s,mix(side,a,b))
    return s

def plan(s,side,max_delay=3,horizon=11,slack=16.0,verified=True,hypothetical=None):
    if side not in (0,1) or not 0<=max_delay<6 or not max_delay+2<horizon<=20 or slack<0:
        raise ValueError('Invalid search parameters')
    predicted=idle(s,max_delay)
    advance=lru_cache(maxsize=4096)(step)
    if not verified or any(s.hp[i]==s.hp[i+1]==0 for i in (0,2)):
        return Plan(side,WAIT,s,s.time,s.time,0.0,'sin estado fiable o fase terminada',predicted)
    # Enumerate single replies that are lawful at their own emission time in the
    # idle branch; no assumptions about what the next seen move must be.
    enemy=1-side
    depths=tuple(dict.fromkeys((0,min(max_delay,2))))
    input_states=(s,) if hypothetical is None else tuple(hypothetical)
    if not input_states or any(not same_scene(s,h,side) for h in input_states):
        raise ValueError('Hypotheses may only change the hidden enemy deck')
    branches=[]
    for base in input_states:
        timeline=idle(base,max_delay)
        replies=[(WAIT,0)]
        for d in depths:
            replies.extend((a,d) for a in candidates(timeline[d],enemy) if a.card)
        branches.extend((base,b,d) for b,d in replies)
    own_idx=range(2*side,2*side+2)
    no_reply=delayed_roll(s,side,WAIT,0,WAIT,0,horizon,advance)
    under_pressure=any(no_reply.hp[i]<s.hp[i] for i in own_idx)
    evaluated={}
    safety={}
    def assess(a,d):
        results=[delayed_roll(base,side,a,d,b,t,horizon,advance) for base,b,t in branches]
        if any(r is None for r in results):return
        worst=max(sum(s.hp[i]-r.hp[i] for i in own_idx) for r in results)
        value=summarize_values([score(s,r,side) for r in results])
        if under_pressure:value-=1.2*worst
        evaluated[a,d]=value
        safety[a,d]=worst
    assess(WAIT,0)
    for d,p in enumerate(predicted):
        for a in candidates(p,side):
            if a.card:assess(a,d)
    baseline=evaluated[WAIT,0]
    viable={key:v for key,v in evaluated.items() if key[0].card and v>baseline+1e-6}
    if not viable:
        return Plan(side,WAIT,s,s.time,s.time,0.0,'ninguna acción mejora esperar',predicted)
    # One fixed placement per displayed plan. Do not merge disjoint windows.
    (a,peak),best=max(viable.items(),key=lambda x:(x[1],-x[0][1]))
    left=right=peak
    def close(d):
        return evaluated.get((a,d),float('-inf'))>=max(best-slack,baseline+1e-6) and (
            not under_pressure or safety.get((a,d),float('inf'))<=safety[a,peak]
        )
    while left>0 and close(left-1):left-=1
    while right<max_delay and close(right+1):right+=1
    if a not in candidates(s,side):
        why='falta elixir; volver a comprobar el campo'
    elif under_pressure:
        why='proteger torres en las respuestas simuladas'
    else:
        why='mejora frente a guardar el elixir'
    return Plan(side,a,s,s.time+left,s.time+right,best-baseline,why,predicted)
