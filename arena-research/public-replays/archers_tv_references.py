"""Take explicitly staged reference images; no screenshots are shipped in source."""
import os
from pathlib import Path
import numpy as np
from PIL import Image
def feature(p,bbox):
 c=Image.open(p).convert('RGB')
 a=np.asarray(c.crop(bbox).resize((48,48),Image.Resampling.BILINEAR).convert('HSV')).astype(int)
 features=[]
 for scale in (2,4):
  edge=48//scale
  for row in range(scale):
   for col in range(scale):
    v=a[row*edge:(row+1)*edge,col*edge:(col+1)*edge]
    h,s,v=v.transpose(2,0,1).reshape(3,-1)
    region=np.where(s<40,12,np.where(v<48,13,h//22))
    counts=np.bincount(region,minlength=14).astype(float)
    features.extend(np.sqrt(counts/counts.sum()+1e-6))
 f=np.asarray(features);return f/np.linalg.norm(f)
upstream=Path(os.environ.get('ARENA_ARCHERS_PUBLIC_CROP','clean_archers_f1261_s2.png'))
a=feature(upstream,(4,6,57,66))
menu=os.environ.get('ARENA_ARCHERS_MENU_450')
if menu:b=feature(Path(menu),(128,255,210,331))
else:b=a
