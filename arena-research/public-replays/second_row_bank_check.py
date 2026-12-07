"""Reproduce the old local texture test at candidates for audit, never as legality."""
import argparse
import csv
import gzip
from pathlib import Path
import numpy as np

ANCHORS=[(135,278),(184,300),(300,311),(136,404),(248,412)]
POINTS=[('prior-minions-zone',79,377),('historical-mini-snapped',101,391),
        ('historical-mini-clock-near',101,394),('standing-princess-control',79,482),
        ('enemy-control',79,332),('starter-opening',162,452)]
TOP=230

def read_bank(path):
    with gzip.open(path,'rb') as f:
        if f.read(4)!=b'AST1':raise ValueError("unrecognized bank")
        return np.frombuffer(f.read(384*345*3),dtype=np.uint8).astype(np.int16).reshape(345,384,3)

def normalize(a,b):
    values=[np.trunc(np.median(b[y-TOP-6:y-TOP+7:4,x-6:x+7:4]-
                   a[y-TOP-6:y-TOP+7:4,x-6:x+7:4],axis=(0,1))).astype(int) for x,y in ANCHORS]
    if np.abs(values).max()>14 or np.ptp(values,axis=0).max()>5:return (0,0,0)
    blend=np.floor(np.mean(values,axis=0)+.5).astype(int)
    if (np.array([2,7,4])<=blend).all() and (blend<=np.array([9,14,12])).all():return blend
    return (0,0,0)

def counts(a,b):
    d=np.abs(a-b+normalize(a,b))
    return [int((d[y-TOP-8:y-TOP+9,x-8:x+9].max(2)>35).sum()) for _,x,y in POINTS]

if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('board',type=Path)
    ap.add_argument('--bank',type=Path,action='append',required=True)
    ap.add_argument('--time',type=int,nargs='+',required=True)
    args=ap.parse_args()
    rows=list(csv.DictReader(args.board.with_suffix('.csv').open()))
    table={int(r['time_ms']):i for i,r in enumerate(rows) if r['valid']=='true'}
    raw=np.memmap(args.board.with_suffix('.rgb'),mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    if len(rows)!=len(raw):raise ValueError("frame count mismatch")
    boards=[read_bank(b) for b in args.bank]
    print('ms','profile',*(p[0] for p in POINTS),sep='\t')
    for t in args.time:
        b=raw[table[t]].astype(np.int16)
        for i,a in enumerate(boards):print(t,i,*counts(a,b),sep='\t')
