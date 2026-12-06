"""Conservative scoring from labelled replay observations.
Visual recognition and public API access are not part of this module.
"""
from dataclasses import dataclass
from fractions import Fraction as F
from replay_engine import Range,Replay
from timeline import as_known_at,overlap_groups,relation

UNKNOWN=Range(F(0),F(10))

@dataclass(frozen=True)
class Estimate:
    elixir: Range
    until_return: dict
    unknown: tuple
    unordered: tuple

def summarize(readings, now, rules: Replay, player, values, gaps=()):
    """values maps observed IDs to version-specific (minimum,maximum) magnitudes.
    gaps are explicit timestamps where the observation stream missed time.
    Output is conditional on all other events having been observed.
    """
    if player not in {'local','opponent'} or any(g<0 for g in gaps):
        raise ValueError("Invalid player or gap")
    available=[r for r in readings if r.visible_at<=now]
    seen=[r for r in available if r.player==player]
    identities={r.id for r in seen}
    events,invalid=as_known_at((r for r in available if r.id in identities),now)
    confirmed={e.id for e in events}
    pending=tuple(sorted({r.id for r in seen if r.id not in confirmed} | set(invalid)))
    if pending:
        return Estimate(UNKNOWN,{},pending,())
    recent_gap=max((g for g in gaps if g<=now),default=None)
    start=recent_gap if recent_gap is not None else 0
    events=[e for e in events if e.earliest>=start]
    state=UNKNOWN if recent_gap is not None else rules.initial
    unknown=[]
    unordered=[]
    deploy=[]
    for group in overlap_groups(events):
        if len(group)>1:
            unordered.append(tuple(e.id for e in group))
        beginning=min(e.earliest for e in group)
        end=max(e.latest for e in group)
        regen=rules.regen(start,beginning)
        before=state.gain(regen,regen)
        spend_min=spend_max=gain_min=gain_max=0
        known=True
        for e in group:
            if e.kind=='spawn':
                continue
            amt=values.get(e.id)
            if amt is None:
                known=False
                unknown.append(e.id)
                continue
            lo,hi=amt
            if not 0<=lo<=hi<=10:
                raise ValueError("Invalid cost or income")
            if e.kind=='income':
                gain_min+=lo
                gain_max+=hi
            else:
                spend_min+=lo
                spend_max+=hi
        inside=rules.regen(beginning,end)
        # Delaying all debits until after capped gains is a lower bound.
        # Ignoring leakage when debits could precede cap is an upper bound.
        hi=min(10,before.high+inside+gain_max-spend_min)
        lo=max(0,min(10,before.low+inside+gain_min)-spend_max)
        if not known or hi<lo:
            state=UNKNOWN
            deploy.clear()
            if known: unknown.extend(e.id for e in group)
        else:
            state=Range(lo,hi)
            deploy.extend(e for e in group if e.kind=='deploy')
        start=end
    delta=rules.regen(start,now)
    state=state.gain(delta,delta)
    counts={}
    for card in {e.card for e in deploy}:
        copies=[e for e in deploy if e.card==card]
        latest=[e for e in copies if all(relation(e,c)!='before' for c in copies)]
        lower_after=[];upper_after=[]
        for e in latest:
            others=[c for c in deploy if c.card!=card]
            lower_after.append(sum(relation(e,c)=='before' for c in others))
            upper_after.append(sum(relation(e,c)!='after' for c in others))
        counts[card]=(max(0,rules.cycle_length-max(upper_after)),
                      max(0,rules.cycle_length-min(lower_after)))
    return Estimate(state,counts,tuple(unknown),tuple(unordered))
