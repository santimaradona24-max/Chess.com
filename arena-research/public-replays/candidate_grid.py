from pathlib import Path
from PIL import Image,ImageDraw
import numpy as np
# Red level plaques as a candidate source. Restrict to field, not red HUD.
def badge_locs(a):
 r,g,b=a.astype(int).transpose(2,0,1)
 red=(r>115)&(g<72)&(r-g>70)&(b>15)&(b<125)&(r-b>53)
 red[:280]=False;red[624:]=False
 coords=set(zip(*red.nonzero()));rows=[]
 while coords:
  queue=[coords.pop()];found=[]
  while queue:
   y,x=queue.pop();found.append((y,x))
   for q in ((y-1,x),(y+1,x),(y,x-1),(y,x+1)):
    if q in coords:coords.remove(q);queue.append(q)
  ys,xs=zip(*found);l,t,w,h=min(xs),min(ys),max(xs)-min(xs)+1,max(ys)-min(ys)+1
  if not(7<=w<=22 and 7<=h<=22 and 28<=len(found)<=260 and len(found)>=(w*h)*.35):continue
  c=a[t+1:t+h-1,l+1:l+w-1].astype(int)
  white=(c.min(2)>154)&(c.max(2)-c.min(2)<67)
  if 3<=white.sum()<=60:rows.append((int(l+w//2),int(t+h//2)))
 return sorted(rows)
root=Path('labels')
for name,at in [('same',7),('right',18),('left',17)]:
 rows=[]
 for i,f in enumerate(sorted(root.glob(name+'-*.png'))):
  a=Image.open(f).convert('RGB')
  for j,(x,y) in enumerate(badge_locs(np.asarray(a))):
   if not(34<x<151 or 236<x<349):continue
   label=f'{i}:{j}'
   rows.append((label,at+i/6,x,y,a.crop((x-26,y-5,x+26,y+52))))
 im=Image.new('RGB',(12*72,((len(rows)+11)//12)*90),(10,10,10));d=ImageDraw.Draw(im)
 for i,(label,stamp,x,y,crop) in enumerate(rows):
  tx,ty=i%12*72,i//12*90;im.paste(crop.resize((62,65)),(tx,ty));d.text((tx+1,ty+66),label,fill='white');d.text((tx+1,ty+78),f'{stamp:.2f}',fill='white')
 im.save(root/(name+'-candidates.jpg'),quality=92)
 print(name,'badge candidates',len(rows))
