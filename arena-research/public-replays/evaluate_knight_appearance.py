"""Replay-match holdout for an offline Knight shape/colour hypothesis, not live advice."""
from pathlib import Path
import csv
import hashlib
import json
import subprocess
from collections import defaultdict
import numpy as np
from PIL import Image

ROOT=Path(__file__).resolve().parent
W,H=384,854
FPS=4

def template(im, xy, tx, ty, horizontal):
 x,y=xy
 im=im.crop((x-15+tx,y+4+ty,x+16+tx,y+33+ty)).resize((36,36))
 if horizontal: im=im.transpose(Image.Transpose.FLIP_LEFT_RIGHT)
 hsv=np.asarray(im.convert('HSV'),dtype=int)
 rgb=np.asarray(im,dtype=float)/255
 h,s,v=hsv.transpose(2,0,1)
 shade=np.dstack([v/255,np.clip((s-40)/195,0,1)])
 rr,gg,bb=rgb.transpose(2,0,1)
 # Keep colors orthogonal to common green grass and tan bridge where possible.
 steel=np.clip((bb-rr)*4,0,1)*np.clip(bb*4,0,1)
 dull=np.clip((rr+gg-2*bb)*2,0,1)*np.clip((rr-gg)*5,0,1)
 red=np.clip((rr-gg)*4,0,1)*np.clip(rr-bb,0,1)
 hue=np.dstack((steel,dull,red))
 out=[]
 for data in (shade,hue):
  a=data.reshape(6,6,6,6,data.shape[2])
  out.extend(np.concatenate([a.mean((1,3)),a.std((1,3))],axis=-1).ravel())
 out=np.array(out)
 out-=out.mean()
 return out/np.linalg.norm(out)

def frames(path, required):
    size=W*H*3
    cmd=['ffmpeg','-v','error','-i',str(path),'-vf',f'fps={FPS},scale={W}:{H},format=rgb24',
         '-threads','1','-f','rawvideo','-']
    max_i=max(required); found={}
    with subprocess.Popen(cmd,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL) as p:
        for i in range(max_i+1):
            b=p.stdout.read(size)
            if len(b)!=size:raise ValueError(f'short frame {path.name} {i}')
            if i in required: found[i]=Image.frombytes('RGB',(W,H),b)
        p.kill()
        p.wait()
    return found

def main():
    known=json.loads((ROOT.parent/'real-replay-witnesses.json').read_text())
    pin={Path(rec['path']).name:rec['sha256'] for k in ('low_arena_sources','additional_corpus_checks') for rec in known[k]}
    rows=defaultdict(list)
    with (ROOT/'replay-knight-labels.tsv').open() as f:
        for r in csv.DictReader(f,delimiter='\t'):rows[r['replay']].append(r)
    cases=[]
    for clip,labels in rows.items():
        path=ROOT/clip
        with path.open('rb') as f:
            if hashlib.file_digest(f,'sha256').hexdigest()!=pin[clip]:raise ValueError(f'source changed: {clip}')
        raw=frames(path,{int(r['frame_index_at_4fps']) for r in labels})
        for r in labels:
            label=r['label']
            if label=='ambiguous':continue
            i=int(r['frame_index_at_4fps']);xy=(int(r['x']),int(r['y']))
            im=raw[i]
            f0=template(im,xy,0,0,False)
            f=np.array([template(im,xy,dx,dy,flip) for dx in (-2,0,2) for dy in (-2,0,2) for flip in (False,True)])
            cases.append((clip,i,label,f0,f))
    fp=tp=tpall=fpall=0
    for clip,i,label,_,features in cases:
        pos=max((features@ref).max() for g,_,lab,ref,_ in cases if g!=clip and lab=='knight')
        neg=max((features@ref).max() for g,_,lab,ref,_ in cases if g!=clip and lab!='knight')
        take=pos>=.78 and pos-neg>=.08
        tp+=int(take and label=='knight');tpall+=int(label=='knight')
        fp+=int(take and label!='knight');fpall+=int(label!='knight')
        print(clip,i,label,round(pos,3),round(neg,3),take)
    print(f'Match holdout, candidate-selected groups: {tp}/{tpall} Knight, {fp}/{fpall} controls')
if __name__=='__main__':
    main()
