"""Compare y anchors of Starter views, never output a legal deployment cell."""
import argparse
from collections import Counter
from pathlib import Path
import numpy as np
from PIL import Image

def observe(path):
    pixels=np.asarray(Image.open(path).convert('RGB'),dtype=int)
    if pixels.shape[1]!=384:
        return 'unsupported-width'
    rr,gg,bb=pixels.transpose(2,0,1)
    color=(rr<70)&(gg>100)&(bb>90)&(bb>gg-50)&(gg>rr+45)
    ys=np.flatnonzero(color[:,112:271].mean(1)>.62)
    runs=np.split(ys,np.flatnonzero(np.diff(ys)>1)+1)
    plausible=[a for a in runs if len(a)>=20 and 270<=a.mean()<=520]
    if len(plausible)!=1:
        return 'water-not-verified'
    center=float(plausible[0].mean())
    turf=(gg>rr+12)&(gg>bb+35)&(gg>=80)
    grass=turf[:,np.r_[90:147,224:275]].mean(1)
    # Two separate seams: upper lip (flat lawn -> grass/wood border) and
    # lower lip (grass/wood -> planks). Do not choose their most prominent edge interchangeably.
    upper=[]
    lower=[]
    for y in range(int(center)+205,min(int(center)+280,len(grass)-8)):
        if grass[y-8:y-2].mean()>.83 and grass[y+2:y+8].mean()>.23 and grass[y+2:y+8].mean()<.60:
            upper.append(y)
        if .16<grass[y-8:y-2].mean()<.65 and grass[y+2:y+8].mean()<.08:
            lower.append(y)
    if not upper or not lower or max(upper)-min(upper)>9 or max(lower)-min(lower)>9:
        return 'turf-edge-not-verified'
    top,edge=float(np.median(upper)),float(np.median(lower))
    if not 8<edge-top<23:
        return 'turf-seams-inconsistent'
    return center,top,edge

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--redmi',type=Path,nargs='+',required=True)
    p.add_argument('--tv',type=Path,nargs='+',required=True)
    a=p.parse_args()
    media={};summary={}
    for mode,rows in [('player',a.redmi),('public_tv',a.tv)]:
        data=[observe(x) for x in rows]
        good=np.asarray([x for x in data if isinstance(x,tuple)],dtype=float)
        if len(good)<2: raise ValueError(f'too little independent support in {mode}')
        media[mode]=good
        print(mode,'accepted',len(good),'of',len(data),'rejected',dict(Counter(x for x in data if isinstance(x,str))))
        for i,name in enumerate(('water center','upper turf seam','lower turf seam')):
            print(name,'median',np.median(good[:,i]),'range',good[:,i].min(),good[:,i].max())
    rp=np.median(media['player'],axis=0); tv=np.median(media['public_tv'],axis=0)
    scale=(tv[1]-tv[0])/(rp[1]-rp[0]);shift=tv[0]-rp[0]*scale
    print('rough yTV =',round(scale,6),'× yPlayer +',round(shift,3),'; verification on separate lower seam MAE',
          round(np.mean(np.abs(media['public_tv'][:,2]-(rp[2]*scale+shift))),2),'px')
    print('Not a map placement conversion; no x, offsets, UI clipping, growth of legal zones or touch tested.')
if __name__=='__main__':
    main()
