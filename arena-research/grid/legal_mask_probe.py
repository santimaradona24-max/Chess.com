"""Observe *blocked tint* on the user's live Starter map. Absence of red tint is not legality."""
import csv
from pathlib import Path
from PIL import Image
import numpy as np
p=Path(__file__).parent
cases=['53.75','57.83','58.67']
before=np.asarray(Image.open(p/'187757.png').convert('RGB'),dtype=np.int16)
now={e:np.asarray(Image.open(p/f'187757-{e}.png').convert('RGB'),dtype=np.int16) for e in cases}
w,h=384,806
r,g,b=before.transpose(2,0,1)
grass=(g>r+4)&(g>b+55)&(g>=88)&(g<232)
base={}
for t,img in now.items():
 delta=img-before
 # Warm restriction: room must be grassy in the untouched frame; red rises
 # relative to green in a coherent patch, not a red troop formed over the lawn.
 on=((delta[:,:,0]-delta[:,:,1])>32)&(delta[:,:,0]>14)&grass
 base[t]=on
 # Outside the river by at least 36 world pixels; these are diagnostic bands
 # from the measured source view, not universal board/nav coordinates.
 north=on[135:310,18:366];south=on[398:539,18:366]
 print(t,'north blocked pixels',int(north.sum()),'south blocked pixels',int(south.sum()))
# Use x seams inferred from vegetation, near x109+n*20.5 and y398+n*15.
centers_x=[109+20.5*(k+.5) for k in range(-5,13)]
centers_y=[398+15*(k+.5) for k in range(-16,12)]
with (p/'redmi-observed-restrictions.tsv').open('w') as f:
 out=csv.writer(f,delimiter='\t');out.writerow(['x_world','y_world',*cases])
 for y in centers_y:
  for x in centers_x:
   ix,iy=round(x),round(y)
   gmask=grass[iy-4:iy+5,ix-4:ix+5]
   vals=[]
   for t in cases:
    v=base[t][iy-4:iy+5,ix-4:ix+5]
    if int(gmask.sum())<30:vals.append('no-grass-witness')
    elif v.sum()/gmask.sum()>=.75:vals.append('red-restriction-observed')
    else:vals.append('not-confirmed')
   out.writerow([x,y,*vals])
print('sampled cell centers',len(centers_x)*len(centers_y),'; unknown is NOT legal')
