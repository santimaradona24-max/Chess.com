"""Estimate Starter grass grid from each original replay, independent of simulator coordinates."""
from pathlib import Path
import numpy as np
from PIL import Image
from statistics import median
root=Path(__file__).parent
def grass(im):
 a=np.asarray(im.convert('RGB'),dtype=float)
 r,g,b=a.transpose(2,0,1)
 plants=(g>r+4)&(g>b+55)&(g>=88)&(g<232)
 luminance=(.25*r+.5*g+.25*b)
 return luminance,plants
def signal(a,valid,axis,bounds):
 if axis=='y':a=a.T;valid=valid.T
 t,l,u,r=bounds
 a=a[t:u,l:r];valid=valid[t:u,l:r]
 # Typical capture has an alternating light/dark lawn. The half period is the tile pitch.
 lo,hi=(35,48) if axis=='x' else (25,36)
 periodic=[]
 for d in range(lo,hi+1):
  ok=valid[:,d:]&valid[:,:-d]
  loss=np.abs(a[:,d:]-a[:,:-d])[ok]
  periodic.append((float(np.median(loss)) if loss.size else float('inf'),d))
 residual,d=min(periodic)
 grad=np.abs(np.diff(a,axis=1));valid2=valid[:,1:]&valid[:,:-1]
 grad*=valid2
 # Evaluate cell seam candidate phases inside each approximate half-period.
 pitch=d/2
 def peak(p0):
  peaks=np.arange(p0,grad.shape[1]-1,pitch)
  zs=[]
  for pos in peaks:
   ix=round(pos)
   zs.append(np.median(grad[:,max(0,ix-1):ix+2]))
  return (float(np.mean(zs)) if zs else 0,p0)
 _,off=max(peak(i/2) for i in range(int(pitch*2)))
 return pitch,off+l,residual,periodic
for path in sorted(root.glob('*.png')):
 a,mask=grass(Image.open(path))
 x=signal(a,mask,'x',(397,100,483,277))
 y=signal(a,mask,'y',(135,385,248,495))
 print(path.stem,'x pitch / seam around x=',x[:3], 'y pitch / seam around y=',y[:3], 'not eligibility test')
