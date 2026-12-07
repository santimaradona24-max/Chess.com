"""Research-only recognition of explicit upper hand in a spectator UI.

A positive is a reason to reject player-view evidence. A negative never
means standard 1v1 (zero elixir, hidden upper HUD, and other layouts exist).
"""
from pathlib import Path
import argparse

import numpy as np
from PIL import Image

W,H=320,710

def normalize(img):
    img=img.convert('RGB')
    k=min(W/img.width,H/img.height)
    out=Image.new('RGB',(W,H))
    b=img.resize((round(img.width*k),round(img.height*k)),Image.Resampling.BILINEAR)
    out.paste(b,((W-b.width)//2,(H-b.height)//2))
    return np.array(out,dtype=np.int16)

def runs(seg):
    ix=np.flatnonzero(seg)
    if not len(ix):return []
    return [(int(x[0]),int(x[-1])+1) for x in np.split(ix,np.flatnonzero(np.diff(ix)!=1)+1)]

def shapes(a):
    r,g,b=np.moveaxis(a,-1,0)
    purple=(r>119)&(b>98)&(r-g>43)&(b-g>34)
    red=(r>70)&(r-g>27)&(r-b>18)
    possible=[]
    for y in range(24,192):
        candidates=[(l,h) for l,h in runs(purple[y,:267]) if 14<=l<=45 and h-l>=21]
        for l,h in candidates:
            consistent=0
            for yy in range(y-2,y+3):
                if purple[yy,l+5:min(h,l+30)].mean()>.90:consistent+=1
            if consistent<3:continue
            a0=max(red[yy,55:225].mean() for yy in range(y-17,y-5))
            a1=max(red[yy,55:225].mean() for yy in range(y+4,y+13))
            if min(a0,a1)<.74:continue
            possible.append((l,h,y))
    return possible

def framed(a,x0,y0,pitch,height):
    # Four real vertical card panes. Measure edge against its own interior;
    # a flat panel or an isolated purple sprite cannot satisfy this pattern.
    quick=[]
    for j in range(4):
        c=x0+j*pitch
        xs=range(max(3,c-3),c+4)
        rect=a[y0:y0+height,c+7:c+pitch-8]
        if not rect.size:return False
        variation=np.mean(rect.std(axis=(0,1)))
        l=max(np.abs(a[y0:y0+height,x+2]-a[y0:y0+height,x-2]).mean() for x in xs)
        h=max(np.abs(a[y0:y0+height,x+2]-a[y0:y0+height,x-2]).mean() for x in range(c+pitch-7,c+pitch+1))
        quick.append(l>=23 and h>=23 and variation>=19)
    return sum(quick)>=3

def detect(a):
    for l,h,y in shapes(a):
        for pitch in (37,39,41,43):
            for x in (l+15,l+17,l+19,l+21,l+23):
                for dy in (14,18,22):
                    if framed(a,x,y+dy,pitch,29):return True
    return False

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('frames',nargs='+',type=Path)
    a=p.parse_args()
    for f in a.frames:
        rgb=normalize(Image.open(f))
        print(f.name,'SPECTATOR_UPPER_HAND' if detect(rgb) else 'NO_POSITIVE_WITNESS',
              'bar_candidates',len(shapes(rgb)))
if __name__=='__main__':main()
