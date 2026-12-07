"""Offline hypothesis: size and warm torso below a hostile badge. Not a live classifier."""
from pathlib import Path
from PIL import Image
import numpy as np
ROOT=Path(__file__).resolve().parent
s=(ROOT/'candidate_grid.py').read_text().split("root=Path(")[0]
exec(compile(s,'candidate_grid badge extractor','exec'))
def vec(im,box):
 x,y=box
 crop=im.crop((x-22,y+4,x+23,y+44)).resize((48,48)).convert('HSV')
 a=np.asarray(crop,dtype=int)
 out=[]
 for div in (2,4):
  stride=48//div
  for j in range(div):
   for i in range(div):
    h,s,v=a[j*stride:(j+1)*stride,i*stride:(i+1)*stride].transpose(2,0,1).reshape(3,-1)
    hue=np.where(s<39,12,np.where(v<44,13,h//22))
    counts=np.bincount(hue,minlength=14);out.extend(np.sqrt(counts/counts.sum()+1e-6))
 out=np.array(out);return out/np.linalg.norm(out)
def group(n):
 out={}
 for i,p in enumerate(sorted((ROOT/'labels').glob(n+'-*.png'))):
  im=Image.open(p).convert('RGB')
  for j,xy in enumerate(badge_locs(np.asarray(im))):
   if not(34<xy[0]<151 or 236<xy[0]<349):continue
   out[f'{i}:{j}']=vec(im,xy)
 return out
g=group('same')
positive=['3:2','4:3','5:3','6:2']
negative=['0:0','0:1','1:0','1:1','1:2','2:0','2:1','2:2','3:0','3:1','4:0','4:1','5:0','5:1','5:2','6:0','6:1','6:3','7:0','7:2','9:0','9:2','10:0','14:0','14:1','15:0']
refs=[g[i] for i in positive]
def score(v):return max(float(p@v) for p in refs)
lo=min(max(float(o@p) for j,o in enumerate(refs) if i!=j) for i,p in enumerate(refs))
hi=max(score(g[n]) for n in negative)
print('train one match: lowest held-one-out giant',round(lo,4),'highest non-giant',round(hi,4))
threshold=(lo+hi)*.5
print('threshold (no held-out tuning)',round(threshold,4))
cases={
'right':(
 ['7:2','8:2','9:2','10:2','11:2','12:1','13:1','14:1','15:1','16:1','17:1','18:0','19:0','25:0','26:0'],
 ['0:0','1:1','2:0','3:0','3:1','4:0','4:1','5:0','5:1','6:0','6:1','7:0','7:1','8:0','8:1','9:0','9:1','10:0','10:1','11:0','11:1','12:0','13:0','14:0','15:0','16:0','17:0']),
'left':(
 ['2:0','3:0','4:0','5:0','6:0','7:0','18:0'],
 ['8:1','8:2','8:3','9:2','9:3','9:4','10:1','10:2','11:1','11:2','11:3','12:0','12:1','12:2','12:3','13:0','14:1','15:0','16:0','17:0','18:1','19:0','20:0','21:0','22:0','27:0','27:1','28:0','31:0'])
}
for name,(pos,neg) in cases.items():
 m=group(name)
 print('unmatched labels', name,sorted(set(pos+neg)-m.keys()))
 ps=[(i,round(score(m[i]),3)) for i in pos if i in m]
 ns=[(i,round(score(m[i]),3)) for i in neg if i in m]
 tp=sum(v>=threshold for i,v in ps);fp=sum(v>=threshold for i,v in ns)
 print(name,'confirmed',tp,'of',len(ps),'false positives',fp,'of',len(ns),'positive range',min(v for _,v in ps),max(v for _,v in ps),'hardest negatives',sorted(ns,key=lambda z:-z[1])[:3])
