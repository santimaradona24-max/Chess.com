from PIL import Image
from scipy.signal import fftconvolve
from scipy import ndimage
import numpy as np,json
from pathlib import Path

# Provenance: calibration and evaluation come from separate clips of this arena.
# Coordinates are 360 px-wide replay coordinates. Labels only name visible sprites.
TEMPLATES={'giant':[(16,(286,304)),(18,(261,325)),(24,(215,382))],
           'balloon':[(18,(324,265)),(20,(319,297)),(22,(312,335))]}
TARGETS={
14:{'giant':(268,224)},16:{'giant':(268,242)},18:{'giant':(270,270)},
20:{'giant':(272,304)},22:{'giant':(275,325)},24:{'giant':(276,344)},
26:{'giant':(282,366),'balloon':(325,257)},28:{'giant':(270,400),'balloon':(318,291)},
30:{'giant':(271,418),'balloon':(313,326)},32:{'giant':(269,423),'balloon':(311,353)}}
def read(p):
    return np.asarray(Image.open(p).convert('RGB'),dtype=np.float32)/255.
def features(src):
    r,g,b=src.transpose(2,0,1)
    return (r-g,.299*r+.587*g+.114*b)
def score(src,tpl):
    hits=[]
    for a,t in zip(features(src),features(tpl)):
        t=t-t.mean()
        yy,xx=t.shape
        kernel=np.ones(t.shape,np.float32)
        m=fftconvolve(a,kernel,mode='same')
        v=fftconvolve(a*a,kernel,mode='same')-m*m/(yy*xx)
        cross=fftconvolve(a,t[::-1,::-1],mode='same')
        hits.append(cross/(np.sqrt(np.maximum(v,.00001)*(t*t).sum())+.000001))
    return .55*hits[0]+.45*hits[1]
def run(root,out):
    rows=[]
    coords={}
    for kind,ts in TEMPLATES.items():
        bank=[]
        for t,(x,y) in ts:
            a=read(root/f'clip-{t}.png')
            rad=15 if kind=='balloon' else 9
            bank.append(a[y-rad:y+rad+1,x-rad:x+rad+1])
        coords[kind]=bank
    for at,labels in TARGETS.items():
        frame=read(root/f'test-{at}.png')
        for kind,bank in coords.items():
            allmaps=[score(frame,t) for t in bank]
            a=np.max(allmaps,axis=0)
            a[:207,:]=-2;a[465:,:]=-2;a[:,:174]=-2;a[:,343:]=-2
            y,x=np.unravel_index(a.argmax(),a.shape)
            raw=float(a[y,x])
            seen=(int(x),int(y)) if raw>=(.735 if kind=='balloon' else .75) else None
            want=labels.get(kind)
            err=round(float(np.hypot(x-want[0],y-want[1])),1) if want else None
            rows.append(dict(s=at,kind=kind,confidence=round(raw,3),position=seen,label=want,error_px=err,match=bool(seen and want and err<=14)))
    out.write_text(json.dumps(rows,indent=2)+'\n')
    for t in rows: print(t)
if __name__=='__main__':
    import sys
    run(Path(sys.argv[1]),Path(sys.argv[2]))
