"""Offline Starter Princess-roof proof. Unclear/dead is unknown; never a full legality mask."""
import argparse
import csv
import gzip
from pathlib import Path
import numpy as np
from PIL import Image
from temporal_knight_audit import tv_frames, MX,BX,MY,BY

REGIONS=[(60,461,102,482),(281,461,323,482)]
TOP=230
THRESHOLD=.85

def sample_reference(path):
    with gzip.open(path,'rb') as f:
        if f.read(4)!=b'AST1':raise ValueError("unknown terrain bank")
        a=np.frombuffer(f.read(384*(575-TOP)*3),dtype=np.uint8).reshape(575-TOP,384,3)
    return a

def feature(data):
    a=data.astype(np.float32)
    a-=a.mean((0,1),keepdims=True)
    norm=np.linalg.norm(a)
    return (a/norm).ravel() if norm>1 else None

def subtiles(image):
    mid=image.shape[0]//2
    return [image[y0:y1,x0:x1] for y0,y1 in [(0,mid),(mid,image.shape[0])]
        for x0,x1 in [(0,14),(14,28),(28,42)]]

def reference_pair(banks):
    out=[]
    for p in banks:
        ref=sample_reference(p)
        pair=[]
        for x0,y0,x1,y1 in REGIONS:
            crop=ref[y0-TOP:y1-TOP,x0:x1]
            features=[feature(crop)]+[feature(s) for s in subtiles(crop)]
            if any(x is None for x in features):raise ValueError("flat roof reference")
            pair.append(features)
        out.append(pair)
    return out

def scores(board,refs):
    pair=[]
    for i,(x0,y0,x1,y1) in enumerate(REGIONS):
        best=-1.; parts=0
        for dx in (-1,0,1):
            for dy in (-1,0,1):
                crop=board[y0-TOP+dy:y1-TOP+dy,x0+dx:x1+dx]
                f=feature(crop)
                if f is None:continue
                best=max(best,max(float(f@old[i][0]) for old in refs))
                ss=[feature(s) for s in subtiles(crop)]
                for ref in refs:
                    hit=[s is not None and float(s@old)>=.82 for s,old in zip(ss,ref[i][1:])]
                    if any(hit[:3]) and any(hit[3:]) and (hit[0] or hit[3]) and (hit[2] or hit[5]):
                        parts=max(parts,sum(hit))
        pair.append((best,parts))
    return pair

def query_frame_tv(img):
    return np.asarray(img.transform((384,345),Image.Transform.AFFINE,
       (MX,0,BX,0,MY,TOP*MY+BY),Image.Resampling.BILINEAR))

def player(base):
    with base.with_suffix('.csv').open() as f:
        rows=list(csv.DictReader(f))
    raw=np.memmap(base.with_suffix('.rgb'),mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    if len(raw)!=len(rows):raise ValueError("mismatched data")
    for i,row in enumerate(rows):
        if row['valid']=='true':yield int(row['time_ms']),raw[i]

def run(cases,label,refs,log):
    n=l=r=both=sl=sr=sb=0
    for t,im in cases:
        (a,la),(b,lb)=scores(im,refs)
        threshold=[v>=THRESHOLD for v in (a,b)]
        n+=1;l+=threshold[0];r+=threshold[1];both+=all(threshold)
        sl+=la>=4;sr+=lb>=4;sb+=la>=4 and lb>=4
        log.write(f'{label}\t{t}\t{a:.5f}\t{b:.5f}\t{la}\t{lb}\n')
    print(label,n,l,r,both,sl,sr,sb,flush=True)

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--bank',action='append',type=Path,required=True)
    p.add_argument('--sample',action='append',type=Path,default=[])
    p.add_argument('--tv-window',action='append',nargs=4,default=[],metavar=('FILE','START','END','LABEL'))
    p.add_argument('--out',type=Path,required=True)
    args=p.parse_args()
    refs=reference_pair(args.bank)
    with args.out.open('w') as out:
        out.write('case\tms\tleft_roof\tright_roof\tleft_sections\tright_sections\n')
        for x in args.sample:run(player(x),x.name,refs,out)
        for file,lo,hi,label in args.tv_window:
            run(((t,query_frame_tv(im)) for t,im in tv_frames(Path(file),8,float(lo),float(hi))),label,refs,out)
