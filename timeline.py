"""Reconstruct a partial event order from an analysed recording, not the live game."""
from collections import defaultdict
from dataclasses import dataclass

@dataclass(frozen=True)
class Reading:
    id: str              # stable ID assigned by the recognizer or annotator
    frame: int
    first_possible: int
    visible_at: int
    player: str
    kind: str            # deploy, ability, spawn, income, contested
    card: str = ""
    source: str = ""      # e.g., parent entity for generated units

@dataclass(frozen=True)
class Observed:
    id: str
    earliest: int
    latest: int
    player: str
    kind: str
    card: str
    parent: str
    supporting_frames: int

def combine(readings, minimum=2):
    if minimum<2: raise ValueError("Require independent frame evidence")
    by_id=defaultdict(dict)
    conflicts=set()
    for obs in readings:
        if obs.kind not in {'deploy','ability','spawn','income','contested'} or (
            not obs.id or obs.frame<0 or not 0<=obs.first_possible<=obs.visible_at
            or obs.player not in {'local','opponent'}
            or (obs.kind=='spawn' and not obs.source)
            or (obs.kind=='deploy' and not obs.card)):
            raise ValueError("Invalid observation")
        prior=by_id[obs.id].get(obs.frame)
        if prior and prior!=obs: conflicts.add(obs.id)
        by_id[obs.id][obs.frame]=obs
    confirmed=[]
    for identity, frames in by_id.items():
        reports=list(frames.values())
        signatures={(r.player,r.kind,r.card,r.source) for r in reports}
        lo=max(r.first_possible for r in reports)
        hi=min(r.visible_at for r in reports)
        if identity in conflicts or len(signatures)!=1 or lo>hi:
            conflicts.add(identity);continue
        if len(reports)<minimum:continue
        player,kind,card,source=signatures.pop()
        if kind=='contested':
            conflicts.add(identity);continue
        confirmed.append(Observed(identity,lo,hi,player,kind,card,source,len(reports)))
    return tuple(sorted(confirmed,key=lambda r:(r.earliest,r.latest,r.id))),tuple(sorted(conflicts))

def relation(a,b):
    if a.latest < b.earliest:return "before"
    if b.latest < a.earliest:return "after"
    return "undetermined"

def card_actions(events, player):
    # A spawn, income or paid ability is not another deck card.
    return tuple(e for e in events if e.player==player and e.kind=='deploy')

def as_known_at(readings, ms):
    """For causal replay evaluation, never consult evidence from future frames."""
    if ms<0: raise ValueError("Negative replay timestamp")
    return combine(r for r in readings if r.visible_at<=ms)

def overlap_groups(events):
    """Partitions interval readings; groups with multiple members lack total order."""
    groups=[]
    end=-1
    for e in sorted(events,key=lambda e:(e.earliest,e.latest,e.id)):
        if e.earliest>end:
            groups.append([])
        groups[-1].append(e)
        end=max(end,e.latest)
    return tuple(tuple(g) for g in groups)
