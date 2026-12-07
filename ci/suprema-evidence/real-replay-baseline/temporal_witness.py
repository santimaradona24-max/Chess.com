"""Offline-only check: does a short same-kind track reject one-frame false calls?"""
import argparse
import json
from dataclasses import dataclass
from math import hypot
from pathlib import Path

from team_anchor_probe import bank, observe, read
from two_card_probe import TARGETS

@dataclass(frozen=True)
class Sight:
    kind: str
    xy: tuple
    badge: tuple

def pair(older, newer, max_travel=16, margin=3):
    """Mutual nearest or abstain; never let two newer observations reuse an older one."""
    def distance(a,b):
        return max(hypot(a.xy[0]-b.xy[0],a.xy[1]-b.xy[1]),
                   hypot(a.badge[0]-b.badge[0],a.badge[1]-b.badge[1]))
    def candidates(ref, others):
        return sorted((d,i) for i,item in enumerate(others)
                      if item.kind==ref.kind and (d:=distance(ref,item))<=max_travel)
    def best(items):
        return items[0][1] if items and (len(items)==1 or items[1][0]-items[0][0]>=margin) else None
    out={}
    for i,ref in enumerate(newer):
        j=best(candidates(ref,older))
        if j is not None and best(candidates(older[j],newer))==i:
            out[i]=j
    return out

def persistent(history, minimum):
    if not 1<=minimum<=len(history): raise ValueError("invalid sample requirement")
    # Frames must be ordered; only consecutive confirmations count. No extrapolation.
    counts=[1]*len(history[0])
    for older,newer in zip(history,history[1:]):
        links=pair(older,newer)
        counts=[1+counts[links[i]] if i in links else 1 for i in range(len(newer))]
    return [s for s,c in zip(history[-1],counts) if c>=minimum]

def evaluate(root):
    refs=bank(root)
    def observe_file(name):
        _,out=observe(read(root/name),refs,(18,188,343,449))
        return [Sight(kind, xy, badge) for _,kind,xy,badge in out]
    results={}
    histories={}
    for at,labels in TARGETS.items():
        filenames=[f"before-{at}-.{step}.png" for step in ("75","50","25")]+[f"test-{at}.png"]
        histories[at]=[observe_file(n) for n in filenames]
    for n in range(1,5):
        summary=dict(giant=0,balloon=0,joint=0,false=0)
        frames=[]
        for at,labels in TARGETS.items():
            visible=persistent(histories[at],n)
            matched=set()
            for s in visible:
                if s.kind in labels and s.kind not in matched and hypot(s.xy[0]-labels[s.kind][0],s.xy[1]-labels[s.kind][1])<=14:
                    matched.add(s.kind)
                    summary[s.kind]+=1
                else:
                    summary["false"]+=1
            summary["joint"]+=len(matched)==2
            frames.append(dict(second=at, correct=sorted(matched), calls=[dict(kind=s.kind,xy=s.xy) for s in visible]))
        results[n]=dict(summary=summary,frames=frames)
    return results

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("frames",type=Path);p.add_argument("output",type=Path)
    a=p.parse_args()
    results=evaluate(a.frames)
    a.output.write_text(json.dumps(results,indent=2)+"\n")
    print({k:v["summary"] for k,v in results.items()})
