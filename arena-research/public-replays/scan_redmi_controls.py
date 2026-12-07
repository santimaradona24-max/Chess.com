"""True user-device negative control for a proposed Giant appearance detector."""
from pathlib import Path
import numpy as np
from PIL import Image
import subprocess,runpy,sys
identity=runpy.run_path('evaluate_giant_appearance.py')
crop,locs,score,threshold=[identity[k] for k in ('vec','badge_locs','score','threshold')]
root=Path(sys.argv[1])
cases=[('187757',46,16),('187765',8,16),('187767',8,13)]
for name,at,span in cases:
 p=subprocess.Popen(['ffmpeg','-loglevel','error','-ss',str(at),'-t',str(span),'-i',str(root/(name+'.mp4')),
                     '-vf','fps=4,scale=384:854,format=rgb24','-c:v','rawvideo','-threads:v','1','-f','rawvideo','-'],stdout=subprocess.PIPE)
 accepted=[];n=cand=0;highest=-1
 while (raw:=p.stdout.read(384*854*3)) and len(raw)==384*854*3:
  im=Image.frombytes('RGB',(384,854),raw)
  for xy in locs(np.asarray(im)):
   if not(35<xy[0]<153 or 232<xy[0]<349):continue
   value=score(crop(im,xy));cand+=1;highest=max(highest,value)
   if value>=threshold:accepted.append((at+n/4,xy,round(value,3)))
  n+=1
 if p.wait()!=0:raise ValueError(name)
 print(name,n,'raw Redmi frames;',cand,'red badge candidates;',len(accepted),'admitted;',max(highest,0),'max',accepted)
