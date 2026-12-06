"""Conservative offline extraction of a game viewport from symmetric black bars."""
from dataclasses import dataclass
from PIL import Image
import numpy as np
from field_landmarks import landmarks,Field

@dataclass(frozen=True)
class MeasuredViewport:
    box: tuple[int,int,int,int]
    field: Field  # coordinates in the detector's normalized 384x806 frame
    def device_point(self,x,y):
        l,t,r,b=self.box
        if not (0<=x<384 and 0<=y<806):return None
        return (l+(x+.5)*(r-l)/384,t+(y+.5)*(b-t)/806)

def _padding(dark):
    limits=(0,len(dark))
    starts=np.flatnonzero(~dark)
    if len(starts)<.60*len(dark):return None
    lo,hi=int(starts[0]),int(starts[-1])+1
    if abs(lo-(len(dark)-hi))>max(2,len(dark)*.008):
        return None
    if min(lo,len(dark)-hi)<4:
        return limits if lo<4 and len(dark)-hi<4 else None
    return lo,hi

def measure_viewport(image:Image.Image)->MeasuredViewport|None:
    w,h=image.size
    if w<220 or h<=w:return None
    rgb=np.asarray(image.convert('RGB'))
    dark=rgb.max(axis=2)<=12
    lr=_padding(dark.mean(axis=0)>=.995)
    tb=_padding(dark.mean(axis=1)>=.995)
    if lr is None or tb is None:
        return None
    l,r=lr;t,b=tb
    box=(l,t,r,b)
    match=landmarks(image if box==(0,0,w,h) else image.crop(box))
    if match is None:return None
    return MeasuredViewport(box,match)
