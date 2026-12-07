"""Fit one previously annotated own air-deployment clock and compare visible UI health.

This is an offline measurement of an already reviewed scene, not a general
unit/clock/health classifier. No inputs or encoded frames are written.
"""
from pathlib import Path
import argparse

import numpy as np
from PIL import Image

def frame(p):
    return np.array(Image.open(p).convert('RGB').resize((384,806)),dtype=np.int16)

def clock(a):
    y0,y1,x0,x1=358,399,59,99
    r,g,b=np.moveaxis(a[y0:y1,x0:x1],-1,0)
    yy,xx=np.indices(r.shape)
    gold=(r>155)&(g>100)&(b<105)&(g-b>40)&(r-b>72)
    best=(-1,0,0)
    for x in np.arange(76,83.5,.5):
        for y in np.arange(375,382.5,.5):
            dist=(xx+x0-x)**2+(yy+y0-y)**2
            rim=(dist>=8**2)&(dist<=11.2**2)
            inner=dist<=6.5**2
            beyond=(dist>=12.5**2)&(dist<=14.5**2)
            w=gold[rim].mean()-.48*gold[inner].mean()-.25*gold[beyond].mean()
            if w>best[0]:best=(w,x,y)
    if best[0]<.30:return None
    return best

def diff_health(initial,other):
    # Exact user-visible numeric area; only relative to manually read baseline.
    return float(np.mean(np.abs(initial[492:504,64:96]-other[492:504,64:96])))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--clock',nargs='+',type=Path,required=True)
    p.add_argument('--health',nargs='+',type=Path,required=True)
    a=p.parse_args()
    answers=[clock(frame(f)) for f in a.clock]
    print('clock fits',[(f.name,None if v is None else tuple(round(float(n),2) for n in v)) for f,v in zip(a.clock,answers)])
    base=frame(a.health[0])
    delta=[diff_health(base,frame(f)) for f in a.health]
    print('relative HUD box: samples',len(delta),'max average RGB difference',round(max(delta),3),'of 255')
if __name__=='__main__':main()
