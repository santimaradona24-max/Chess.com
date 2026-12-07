"""Discover hard cases missed by cropped snippets; review grouped thumbnails manually."""
from pathlib import Path
from PIL import Image,ImageDraw
from concurrent.futures import ThreadPoolExecutor
import numpy as np
import runpy, subprocess, json
# Reuse exactly the previously held threshold, rather than retraining on scan results.
z=runpy.run_path('evaluate_giant_appearance.py')
score=z['score'];threshold=z['threshold'];locs=z['badge_locs'];vec=z['vec']
root=Path('.'); out=root/'review-whole'
out.mkdir(exist_ok=True)
videos=sorted(root.glob('202*.mp4'))
if len(videos)!=3:raise ValueError('expect the three pinned Arena1 cases')
def scan(video):
 prefix=video.name[0:15]; tag=video.stem
 # no prior frame is skipped/overwritten on an exploit: this decodes public replay pixels offline.
 cmd=['ffmpeg','-loglevel','error','-i',str(video),'-vf','fps=4,scale=384:854,format=rgb24',
      '-c:v','rawvideo','-threads:v','1','-f','rawvideo','-']
 samples=[];seen=0;badges=0;accepted=0
 proc=subprocess.Popen(cmd,stdout=subprocess.PIPE)
 while (raw:=proc.stdout.read(384*854*3)) and len(raw)==384*854*3:
  t=seen/4;seen+=1
  if t<6:continue
  im=Image.frombytes('RGB',(384,854),raw);pixels=np.asarray(im)
  for xy in locs(pixels):
   if not(35<xy[0]<153 or 232<xy[0]<349):continue
   badges+=1
   conf=score(vec(im,xy))
   if conf<threshold:continue
   accepted+=1
   x,y=xy;lane=int(x>=192)
   prev=next((s for s in reversed(samples) if s['lane']==lane),None)
   if prev is not None and t-prev['t']<1.20 and abs(y-prev['y'])<44 and abs(x-prev['x'])<23:continue
   name=f'{tag}-{len(samples):02d}.png'
   im.crop((x-34,y-9,x+34,y+62)).save(out/name)
   samples.append({'t':t,'x':x,'y':y,'score':round(conf,3),'lane':lane,'crop':name})
 if proc.wait()!=0:raise ValueError(video)
 return {'video':video.name,'frames':seen,'all_candidates':badges,'admitted_frames':accepted,'review_groups':samples}
with ThreadPoolExecutor(max_workers=2) as pool:r=list(pool.map(scan,videos))
(out/'review.json').write_text(json.dumps(r,indent=2)+'\n')
for i,video in enumerate(r):
 rows=video['review_groups']; n=len(rows)
 img=Image.new('RGB',(900,((n+11)//12)*100),(14,14,14)); draw=ImageDraw.Draw(img)
 for j,row in enumerate(rows):
  x,y=j%12*75,j//12*100
  img.paste(Image.open(out/row['crop']).convert('RGB'),(x,y))
  draw.text((x+3,y+74),str(j)+': '+str(row['t']),fill='white')
  draw.text((x+3,y+87),str(row['score']),fill='white')
 img.save(out/f'review-{i}.jpg',quality=91)
 print(video['video'],'frames',video['frames'],'candidate plaques',video['all_candidates'],'above cut',video['admitted_frames'],'groups',n,flush=True)
