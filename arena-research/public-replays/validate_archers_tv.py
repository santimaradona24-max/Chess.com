"""Cross-device actual TV replay checks. Art references came from other independent sources."""
from pathlib import Path
import subprocess
import runpy
from PIL import Image
import numpy as np
import io
base=Path.cwd()
z=runpy.run_path(str(Path(__file__).resolve().parent/'archers_tv_references.py'))
a,b,f=z['a'],z['b'],z['feature']
folder=base/'hand-validation';folder.mkdir(exist_ok=True)
videos=sorted(base.glob('202*.mp4'))
# Each known visible label was read from the whole-frame grid before scoring.
test=[
 (0,9.1,'red',4,'archers'),(1,6.9,'red',2,'archers'),(1,9.1,'red',2,'archers'),
 (2,6.9,'blue',4,'archers'),(2,9.1,'blue',4,'archers'),
 (2,9.1,'red',4,'archers'),(2,10.5,'red',4,'archers'),(2,12.0,'red',4,'archers'),
 (2,10.5,'blue',4,'archers_dimmed'),(0,12.0,'blue',2,'archers_dimmed'),
 (0,9.1,'red',3,'knight'),(0,9.1,'red',2,'arrows'),(0,9.1,'red',1,'fireball'),
 (1,6.9,'red',1,'mini'),(1,6.9,'red',3,'knight'),(1,6.9,'red',4,'musketeer'),
 (2,6.9,'blue',1,'giant'),(2,6.9,'blue',2,'arrows'),(2,6.9,'blue',3,'minions'),
 (2,12.0,'red',1,'minions'),(2,12.0,'red',2,'giant'),(2,12.0,'red',3,'musketeer')
]
rows=[]
for clip,t,side,slot,expected in test:
 path=folder/f'{clip}-{t}-{side}-{slot}.png'
 if not path.exists():
  input=subprocess.check_output(['ffmpeg','-loglevel','error','-ss',str(t),'-i',str(videos[clip]),'-frames:v','1','-threads','1','-vf','scale=360:800','-f','image2pipe','-vcodec','png','-'])
  path.write_bytes(input)
 x=[71,118,164,211][slot-1];y=54 if side=='red' else 717
 scores=[max((u:=f(path,(x-19+dx,y+dy,x+20+dx,y+43+dy)))@a,u@b) for dx in (-2,0,2) for dy in (-3,0,3)]
 score=max(scores); rows.append((expected,score))
 print(clip,t,side,slot,expected,round(score,3))
print('readable colored Arqueras',sum(k=='archers' and x>=.90 for k,x in rows),'/',sum(k=='archers' for k,x in rows),
      'controls over .90',sum(k!='archers' and x>=.9 for k,x in rows),'/',sum(k!='archers' for k,x in rows))
