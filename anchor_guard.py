"""Offline check for an existing arena calibration. Never returns a new grid.

Find one small common translation from static patches, then independently
check a patch that was not used to estimate it. Fail closed on ambiguity.
"""
from dataclasses import dataclass
import math
import numpy as np
from numpy.lib.stride_tricks import sliding_window_view

@dataclass(frozen=True)
class Patch:
    x:int
    y:int
    pixels:np.ndarray

def patch(image, x, y, w=25, h=22):
    a=np.asarray(image,dtype=np.float32)
    if a.ndim!=2 or w<3 or h<3 or min(x,y)<0 or x+w>a.shape[1] or y+h>a.shape[0]:
        raise ValueError('patch outside scene')
    p=a[y:y+h,x:x+w].copy()
    if np.std(p)<8:
        raise ValueError('patch has too little detail')
    return Patch(x,y,p)

def verify(image, patches, independent, *, search=10, threshold=.84, required=4):
    z=np.asarray(image,dtype=np.float32)
    if z.ndim!=2 or not isinstance(search,int) or not 0<=search<=32 or not math.isfinite(threshold) or not 0<threshold<=1 or not 0<required<=len(patches):
        return None
    def response(p):
        h,w=p.pixels.shape
        x,y=p.x,p.y
        if min(x,y)<search or x+w+search>z.shape[1] or y+h+search>z.shape[0]:
            return None
        cells=sliding_window_view(z[y-search:y+h+search,x-search:x+w+search],(h,w))
        k=p.pixels-p.pixels.mean()
        # Subtract the mean implicitly in the numerator because sum(k)=0.
        sums=cells.sum(axis=(2,3))
        squares=np.square(cells).sum(axis=(2,3))
        sigma=np.sqrt(np.maximum(squares-sums*sums/(h*w),1))
        return np.einsum('ijab,ab->ij',cells,k)/sigma/np.linalg.norm(k)
    votes=[v for p in patches if (v:=response(p)) is not None]
    check=response(independent)
    if check is None or len(votes)<required:
        return None
    stack=np.stack(votes)
    count=(stack>=threshold).sum(axis=0)
    yy,xx=np.indices(count.shape)
    candidates=np.argwhere(count>=required)
    if len(candidates)==0:
        return None
    strengths=np.maximum(0,stack-threshold).sum(axis=0)
    value=count+strengths
    y,x=max(candidates,key=lambda q:value[tuple(q)])
    if np.any((count>=required)&((xx-x)**2+(yy-y)**2>9)&(value>=value[y,x]-.20)):
        return None
    if check[y,x]<threshold:
        return None
    return int(x-search),int(y-search)

def gray(im, shape=(384,806)):
    if abs(im.width/im.height-shape[0]/shape[1])>.012:
        return None
    return np.array(im.convert('L').resize(shape),dtype=np.float32)
