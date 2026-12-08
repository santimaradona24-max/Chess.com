"""Offline experiment: independent near-confuser appearance veto, no gameplay integration."""
import argparse
import json
from math import hypot
from pathlib import Path
import numpy as np
from two_card_probe import TARGETS, TEMPLATES, score
from team_anchor_probe import EXTRA_POSES, NEGATIVES, bank, observe, read

# Sprite centers from visually reviewed calibration clip only. The intervening
# poses belong to the same encounter, not independent matches.
CONFUSERS = {
    "night-witch": [(11,269,225),(12,270,239),(13,271,261)],
    "bats": [(11,278,257),(12,278,292),(13,278,334)],
}
MARGINS = (-0.03,0.0,0.04,0.08,0.12)

def patch_at(frame,x,y,r):
    if not (r<=y<frame.shape[0]-r and r<=x<frame.shape[1]-r):
        raise ValueError("patch outside frame")
    return frame[y-r:y+r+1,x-r:x+r+1]

def confuser_bank(root):
    return {kind:[patch_at(read(root/f'train-{t:02d}.png'),x,y,9) for t,x,y in rows]
            for kind,rows in CONFUSERS.items()}

def wide_bank(root):
    base = [(f"clip-{t}.png",x,y) for t,(x,y) in TEMPLATES["giant"]]
    extra = [(f"train-{t:02d}.png",x,y) for t,x,y in EXTRA_POSES["giant"]]
    return [patch_at(read(root/name),x,y,15) for name,x,y in base+extra]

def structure(frame,xy,wide):
    x,y=xy
    try: crop=patch_at(frame,x,y,18)
    except ValueError: return None
    return max(float(score(crop,ref)[15:22,15:22].max()) for ref in wide)

def compare(frame, xy, refs):
    # Consult the same candidate neighborhood. A better match elsewhere cannot veto it.
    x,y=xy
    try:
        crop=patch_at(frame,x,y,15)
    except ValueError:
        return None
    peaks=[]
    for kind,templates in refs.items():
        for ref in templates:
            result=score(crop,ref)[10:21,10:21]
            peaks.append((float(result.max()),kind))
    return max(peaks) if peaks else None

def retain(hit, rival, margin):
    return rival is not None and bool(hit-rival[0] >= margin)

def run(root, negatives=False):
    positives=bank(root)
    other=confuser_bank(root)
    wide=wide_bank(root)
    evidence=[]
    for sec,truth in TARGETS.items():
        frame=read(root/f'test-{sec}.png')
        _,calls=observe(frame,positives,(18,188,343,449))
        matches=[]
        for pos,k,xy,a in calls:
            rival=compare(frame,xy,other) if k=="giant" else None
            matches.append(dict(kind=k,xy=xy,score=pos,rival=rival,
                                wide=structure(frame,xy,wide) if k=="giant" else None))
        evidence.append(dict(second=sec,truth=truth,calls=matches))
    report={}
    for margin, floor in [(m,None) for m in (None,*MARGINS)]+[(None,b) for b in (.44,.50,.56,.62,.68)]:
        s=dict(giant=0,balloon=0,joint=0,false=0)
        for r in evidence:
            seen=set()
            for c in r["calls"]:
                k=c["kind"];xy=c["xy"]
                if margin is not None and k=="giant" and not retain(c["score"],c["rival"],margin):
                    continue
                if floor is not None and k=="giant" and (c["wide"] is None or c["wide"]<floor):
                    continue
                if k in r["truth"] and k not in seen and hypot(xy[0]-r["truth"][k][0],xy[1]-r["truth"][k][1])<=14:
                    seen.add(k);s[k]+=1
                else:
                    s["false"]+=1
            s["joint"]+=len(seen)==2
        report[f"rival={margin};wide={floor}"]=s
    output = dict(conditions=report,frames=evidence)
    if negatives:
        rows = []
        for key in NEGATIVES:
            frame = read(root/f"neg-{key}.png")
            _, calls = observe(frame, positives, (18,188,343,449))
            rows.append(dict(source=key, calls=[dict(kind=k, xy=xy, score=s,
                wide=structure(frame,xy,wide) if k=="giant" else None) for s,k,xy,_ in calls]))
        output["negative_frames"] = rows
    return output

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument('input_dir',type=Path)
    p.add_argument('output',type=Path)
    p.add_argument('--negatives',action='store_true')
    a=p.parse_args()
    d=run(a.input_dir,negatives=a.negatives);a.output.write_text(json.dumps(d,indent=2)+"\n")
    print(d["conditions"])
