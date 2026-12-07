"""Measure visible normalized board seams, not whether the game accepts a deployment."""
import argparse
from pathlib import Path

import numpy as np
from PIL import Image

W,H=384,806

def load(p):
    return np.array(Image.open(p).convert('RGB').resize((W,H),Image.Resampling.BILINEAR),dtype=float)

def profile(frame,axis,box):
    x0,y0,x1,y1=box
    q=frame[y0:y1,x0:x1]
    shifted=q if axis=='y' else q.transpose(1,0,2)
    g=np.mean(np.abs(shifted[3:]-shifted[:-3]),axis=(1,2))
    return np.arange(len(g),dtype=float)+(y0 if axis=='y' else x0)+1.5,g

def find(frame,axis,box,expected):
    x,g=profile(frame,axis,box)
    sample=(x>=expected-3)&(x<=expected+3)
    if sample.sum()<4:return None
    sub=g[sample]
    if sub.max()<4.5:return None
    return float(x[sample][np.argmax(sub)])

def measure(frame):
    # Read both flanks independently. Neither band crosses the king tower.
    bands={
        'back-r': ('y',(229,510,265,578),[534,549,565]),
        'back-l': ('y',(114,510,140,578),[534,549,565]),
        'front-row': ('y',(140,420,188,478),[443,459]),
        'front-col': ('x',(116,395,192,480),[151,171]),
        'back-col': ('x',(200,443,271,475),[231,252]),
    }
    return {name:[find(frame,axis,box,v) for v in targets] for name,(axis,box,targets) in bands.items()}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('frames',nargs='+',type=Path)
    a=parser.parse_args()
    counts={};n=0
    for p in a.frames:
        rows=measure(load(p));n+=1
        for name,t in rows.items():
            counts.setdefault(name,[]).append(t)
    print('Frames:',n)
    for n,(name,rows) in enumerate(counts.items()):
        ranges=[]
        for col in zip(*rows):
            peak=[x for x in col if x is not None]
            ranges.append(f"{min(peak):.1f}..{max(peak):.1f} ({len(peak)}/{len(col)})" if peak else 'absent')
        print(name,', '.join(ranges))
    for s in ('back-r','back-l'):
        seam=[r[1] for r in counts[s] if r[1] is not None]
        if not seam:raise SystemExit("back seam not observed")
        print(s,'distance legacy y549.5 to seam, min .. max:',
              f"{min(abs(y-549.5) for y in seam):.1f}..{max(abs(y-549.5) for y in seam):.1f}")
    for name,center in [('front-row',452.5),('front-col',162.5)]:
        margin=[min(center-l,r-center) for l,r in counts[name] if l is not None and r is not None]
        if not margin:raise SystemExit("front cell witness not observed")
        print(name,'front center min distance from a seam:',round(min(margin),1))
if __name__=='__main__':main()
