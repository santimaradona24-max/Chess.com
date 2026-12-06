"""Read only the divider and two crossings on a portrait 1v1 player view.

The field is measured in a normalized view, never from a stored arena image.
This partial calibration must not be used to authorize tile coordinates.
"""
from dataclasses import dataclass
from PIL import Image
import numpy as np

@dataclass(frozen=True)
class Field:
    divider_y: int
    left_x: int
    right_x: int

def landmarks(image: Image.Image) -> Field|None:
    w,h=image.size
    if w<220 or not 1.8<=h/w<=2.45:
        return None
    img=np.asarray(image.convert('RGB').resize((384,806),Image.Resampling.BILINEAR),dtype=np.int16)
    clock=img[32:76,310:382]
    clock_marks=(clock.min(2)>212)&(np.ptp(clock,axis=2)<44)
    if np.count_nonzero(clock_marks)<100:
        return None
    r,g,b=np.moveaxis(img[694:793,:382],-1,0)
    blue_tray=(b>70)&(b-r>27)&(b-g>10)
    if any(x.mean()<.15 for x in np.array_split(blue_tray,3,axis=1)):
        return None
    gray=np.einsum('ijk,k->ij',img,np.array([.299,.587,.114],dtype=np.float32))
    center=gray[:,124:260]
    scores=[]
    for y in range(305,400):
        seam=center[y-3:y+4].mean(0)
        min_drop=np.minimum(center[y-18:y-12].mean(0)-seam,center[y+12:y+18].mean(0)-seam)
        scores.append((float(np.quantile(min_drop,.36)),y))
    score,y=max(scores)
    runner=max(v for v,t in scores if abs(t-y)>9)
    if score<22 or score-runner<12:
        return None
    bar=gray[y-3:y+4].mean(0)
    ref=float(np.median(bar[124:260]))
    crossings=[]
    for lo,hi in ((48,113),(269,336)):
        contrast=bar[lo:hi]-ref
        # A crossing is an actual break in the dark divider, not a bright pixel.
        mask=np.convolve(contrast,np.ones(7)/7,'same')>18
        on=np.flatnonzero(mask)
        for first,last in zip(on[:-1],on[1:]):
            if last-first<=5:
                mask[first:last]=True
        boundaries=np.flatnonzero(np.diff(np.r_[False,mask,False].astype(np.int8))).tolist()
        runs=[(end-start,start,end) for start,end in zip(boundaries[::2],boundaries[1::2])
              if 22<=end-start<=46 and start>0 and end<hi-lo]
        if not runs:
            return None
        _,start,end=max(runs)
        if np.count_nonzero(contrast[start:end]>26)<12:
            return None
        crossings.append(lo+(start+end-1)//2)
    left,right=crossings
    if abs(left+right-383)>10 or not 190<=right-left<=240:
        return None
    return Field(y,left,right)
