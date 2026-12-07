"""Benchmark a separately annotated, already registered RGB replay.

Manifest: {"empty":"...", "templates":{"known-name":"mask.png"},
"gate": 7, "frames":[{"file":"...", "ms":100, "epoch":1,
"expected":[{"kind":"known-name or null","x":34,"y":23}]}]}.
Each expected object is a visible center in normalized replay pixels. Unknown
must be separately annotated; guessed labels do not count as correct.
"""
import argparse,json,math
from pathlib import Path
from functools import lru_cache
from PIL import Image
import numpy as np
from arena_vision import ReplayObserver,Tracker

def read(root,name,mode):
    relative=Path(name)
    if relative.is_absolute() or '..' in relative.parts:raise ValueError('relative image paths only')
    with Image.open(root/name) as image:
        return np.array(image.convert(mode))

def assign(found,wanted,gate):
    @lru_cache(maxsize=None)
    def solve(i,used):
        if i==len(wanted):return (0,0.,())
        n,d,rest=solve(i+1,used)
        options=[(n,d,(-1,)+rest)]
        ref=wanted[i]
        for j,o in enumerate(found):
            if used&(1<<j):continue
            error=math.hypot(ref['x']-o.x,ref['y']-o.y)
            if error>gate:continue
            n,d,rest=solve(i+1,used|(1<<j))
            options.append((n-1,d+error,(j,)+rest))
        return min(options)
    return solve(0,0)[2]

def run(path):
    manifest=json.loads(path.read_text())
    root=path.parent
    o=ReplayObserver(read(root,manifest['empty'],'RGB'),{k:read(root,p,'L')>0 for k,p in manifest['templates'].items()})
    tracker=Tracker()
    result=dict(frames=0,expected=0,detected=0,position_matches=0,correct_id=0,unknown_declared=0,oversubscribed=0,errors=[])
    for r in manifest['frames']:
        found=o.observe(read(root,r['file'],'RGB'))
        tracker.update(found,r['ms'],r['epoch'])
        result['frames']+=1
        ref=r['expected']
        result['expected']+=len(ref)
        result['detected']+=len(found)
        result['unknown_declared']+=sum(o.kind is None for o in found)
        if len(found)>12 or len(ref)>12:
            result['oversubscribed']+=1
            result['errors'].append(dict(frame=r['file'],reason='too-many-candidates'))
            continue
        matched=assign(found,ref,manifest.get('gate',7))
        pos=sum(j>=0 for j in matched)
        id_ok=sum(j>=0 and found[j].kind==expected['kind'] for j,expected in zip(matched,ref))
        result['position_matches']+=pos
        result['correct_id']+=id_ok
        if pos!=len(ref) or len(found)!=len(ref) or id_ok!=pos:
            result['errors'].append(dict(frame=r['file'],positions=pos,identity=id_ok,expected=len(ref),detected=len(found)))
    return result

if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('manifest',type=Path)
    p.add_argument('--strict',action='store_true')
    args=p.parse_args()
    result=run(args.manifest)
    print(json.dumps(result,indent=2))
    if args.strict and (not result['frames'] or result['errors']):raise SystemExit(1)
