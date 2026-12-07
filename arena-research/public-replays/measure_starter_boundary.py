"""Offline recorded territory tint measurements. Not an action or a legal-mask compiler."""
import argparse
from collections import Counter
import csv
from pathlib import Path
import numpy as np

def read(base):
    cfg=base.with_suffix(".csv")
    raw=base.with_suffix(".rgb")
    with cfg.open() as f:
        rows=list(csv.DictReader(f))
    rgb=np.memmap(raw,mode="r",dtype=np.uint8).reshape(-1,345,384,3)
    if len(rows)!=len(rgb):raise ValueError("frame count mismatch")
    idx=[int(x['time_ms']) for x in rows]
    if any(a>=b for a,b in zip(idx,idx[1:])):raise ValueError("not chronological")
    return rows,rgb

def locate_boundary(pixels,reference):
    # A territory tint reduces green over most columns, not just a red line
    # near one troop or a bridge. Ignore animations covering only a small part.
    d=pixels[100:161,27:357,1].astype(np.int16)-reference[100:161,27:357,1].astype(np.int16)
    cover=(d<-22).mean(axis=1)
    edge=[]
    for i in range(20,52):
        if np.min(cover[i-6:i])>=.84 and np.max(cover[i:i+4])<=.16:
            edge.append(i)
    return 330+edge[0] if len(edge)==1 else None

def region_stats(board,reference,x,y):
    # Exclude seams: central part of the ~20x15 observed visual cell.
    z=board[y-230-3:y-230+4,x-5:x+6].astype(int)
    base=reference[y-230-3:y-230+4,x-5:x+6].astype(int)
    delta=z-base
    return tuple(round(float(v),1) for v in np.median(delta.reshape(-1,3),axis=0))

def main(args):
    rows,rgb=read(args.inputs)
    pool={int(r['time_ms']):i for i,r in enumerate(rows) if r['valid']=='true'}
    ref=rgb[pool[args.reference]]
    periods=[(int(a),int(b),s) for a,b,s in args.interval]
    points=[(int(a),int(b)) for a,b in args.point]
    for lo,hi,s in periods:
        selected=[(t,i) for t,i in pool.items() if lo<=t<=hi]
        found=[locate_boundary(rgb[i],ref) for t,i in selected]
        print(s,len(selected),Counter(found))
        for x,y in points:
            values=[region_stats(rgb[i],ref,x,y) for t,i in selected]
            if values:
                print((x,y),'median tint delta:',np.median(values,axis=0).round(1).tolist())
if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('inputs',type=Path,help='base name of matching .csv/.rgb normalized dump')
    ap.add_argument('--reference',required=True,type=int)
    ap.add_argument('--interval',nargs=3,required=True,action='append')
    ap.add_argument('--point',nargs=2,required=True,action='append')
    main(ap.parse_args())
