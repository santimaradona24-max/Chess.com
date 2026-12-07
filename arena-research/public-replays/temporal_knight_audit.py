"""Offline stress test: appearance + same advancing badge across two real samples."""
import argparse
from collections import Counter, defaultdict
import csv
import hashlib
import json
from pathlib import Path
import subprocess

import numpy as np
from PIL import Image, ImageDraw
from scipy import ndimage as ndi
from evaluate_knight_appearance import template, frames

W,H=384,854
MX, BX=1.00689756,-1.569158
MY, BY=1.085526,82.638
XLO,XHI=31,353
YLO,YHI=365,533
CUTS=((33,140),(244,350))

def badges(im):
    p=np.asarray(im.crop((XLO,YLO,XHI,YHI)),dtype=np.int16)
    r,g,b=p.transpose(2,0,1)
    red=(r>115)&(g<72)&(r-g>70)&(b>15)&(b<125)&(r-b>53)
    white=(p.min(2)>156)&(np.ptp(p,axis=2)<63)
    labels,n=ndi.label(red)
    sizes=np.bincount(labels.ravel())
    out=[]
    for k,bounds in enumerate(ndi.find_objects(labels),1):
        if not bounds or not 28<=sizes[k]<=265:continue
        y,x=bounds
        w,h=x.stop-x.start,y.stop-y.start
        if not 7<=w<=20 or not 7<=h<=22 or sizes[k]*100<w*h*35:continue
        wh=int(white[y.start+1:y.stop-1,x.start+1:x.stop-1].sum())
        if not 3<=wh<=63:continue
        xx=XLO+(x.start+x.stop-1)//2
        yy=YLO+(y.start+y.stop-1)//2
        if any(lo<=xx<=hi for lo,hi in CUTS):out.append((xx,yy))
    return out

def spawn_clock(im,xy):
    # Conservative blocker only. Look below the level plaque: a red disk
    # aligned with the actor may hide the body while the spawn hand advances.
    x,y=xy
    p=np.asarray(im.crop((x-19,y+12,x+20,y+48)),dtype=np.int16)
    r,g,b=p.transpose(2,0,1)
    red=(r>170)&(g<119)&(r-g>85)&(b<90)
    labels,_=ndi.label(red)
    area=np.bincount(labels.ravel())
    for k,bounds in enumerate(ndi.find_objects(labels),1):
        if bounds is None or area[k]<120:continue
        yy,xx=bounds
        w,h=xx.stop-xx.start,yy.stop-yy.start
        cx=(xx.start+xx.stop-1)/2
        if 14<=w<=29 and 13<=h<=27 and .7<=w/h<=1.4 and abs(cx-19)<=11:
            if area[k]/(w*h)>=.48:return True
    return False

def prepared(root, path):
    labels=defaultdict(list)
    with (root/'replay-knight-labels.tsv').open() as fh:
        for row in csv.DictReader(fh,delimiter='\t'):
            if row['label']!='ambiguous':labels[row['replay']].append(row)
    source=root/'real-replay-witnesses.json'
    if not source.is_file():source=root.parent/'real-replay-witnesses.json'
    known=json.loads(source.read_text())
    ids={Path(rec['path']).name:rec['sha256'] for k in ('low_arena_sources','additional_corpus_checks') for rec in known[k]}
    db=[]
    for name,rows in labels.items():
        file=path/(name.split('-')[1].split('_')[0]+'.mp4')
        with file.open('rb') as fh:
            if hashlib.file_digest(fh,'sha256').hexdigest()!=ids[name]:raise ValueError('source hash changed')
        cache=frames(file,{int(r['frame_index_at_4fps']) for r in rows})
        for rec in rows:
            im=cache[int(rec['frame_index_at_4fps'])]
            xy=(int(rec['x']),int(rec['y']))
            db.append((name,rec['label'],template(im,xy,0,0,False)))
    return labels,db

def model(db,excluded=None):
    pos=np.array([v for f,k,v in db if f!=excluded and k=='knight'])
    neg=np.array([v for f,k,v in db if f!=excluded and k!='knight'])
    assert len(pos)>=6 and len(neg)>=10
    return pos,neg

def classify(im,xy,ref):
    x,y=xy
    f=np.array([template(im,xy,dx,dy,flip) for dx in (-2,0,2) for dy in (-2,0,2) for flip in (False,True)])
    a,b=ref
    p=float((f@a.T).max()); n=float((f@b.T).max())
    return p,n,p>=.78 and p-n>=.08

class Track:
    def __init__(self):
        self.before=[];self.at=None
    def reset(self):
        self.before=[];self.at=None
    def observe(self,now,candidates,time_base=1.0):
        if self.at is None:
            self.at=now;self.before=candidates
            return []
        gap=(now-self.at)*time_base
        old=self.before;self.at=now;self.before=candidates
        if not 100<=gap<=720:return []
        links=defaultdict(list);back=defaultdict(list)
        for i,(x,y,_,_,_) in enumerate(candidates):
            for j,(px,py,_,_,_) in enumerate(old):
                if abs(px-x)<=14 and 2<=y-py<=29:
                    links[i].append(j);back[j].append(i)
        return [(candidates[i],old[k]) for i,j in links.items() if len(j)==1 
                for k in j if len(back[k])==1 and candidates[i][-1] and old[k][-1]]

def tv_frames(file,fps,start,end):
    dur=end-start
    cmd=['ffmpeg','-v','error','-ss',str(start),'-i',str(file),'-t',str(dur),'-vf',
         f'fps={fps},scale={W}:{H},format=rgb24','-threads','1','-f','rawvideo','-']
    with subprocess.Popen(cmd,stdout=subprocess.PIPE,stderr=subprocess.PIPE) as process:
        i=0
        while raw:=process.stdout.read(W*H*3):
            if len(raw)!=W*H*3:raise RuntimeError('short TV frame')
            yield int(1000*(start+i/fps)+.5),Image.frombytes('RGB',(W,H),raw)
            i+=1
        if process.wait():raise RuntimeError(process.stderr.read().decode())

def player_frames(rgb, meta):
    with meta.open() as inp:
        rows=list(csv.DictReader(inp))
    data=np.memmap(rgb,mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    if len(data)!=len(rows):raise ValueError("metadata/frame mismatch")
    previous=None
    last=None
    for row,d in zip(rows,data):
        t=int(row['time_ms'])
        own_hud=row['valid']=='true'
        phase_eligible=own_hud and row['selection']=='false' and row['tint']=='false' and int(row['elixir'])>=3
        # Reuse only a measured two-view transform; no spectator enemy HUD is input.
        norm=Image.fromarray(np.asarray(d))
        tv=norm.transform((W,H),Image.Transform.AFFINE,
            (1/MX,0,-BX/MX,0,1/MY,-BY/MY-230),resample=Image.Resampling.BILINEAR)
        motion=[None,None]
        if phase_eligible and previous is not None and last is not None and 70<=t-last<=100:
            ls=np.abs(d[50:155,42:133].astype(np.int16)-previous[50:155,42:133]).sum(axis=2)
            rs=np.abs(d[50:155,249:340].astype(np.int16)-previous[50:155,249:340]).sum(axis=2)
            motion=[int((ls>32).sum()),int((rs>32).sum())]
        # Only reject exact/pixel-near duplicate local samples. Nonzero motion
        # is not proof of actor identity: spell and water effects can move.
        yield t,tv,int(row['elixir']),phase_eligible,motion
        previous=d if phase_eligible else None
        last=t

def evaluate_tv(args,labels,db):
    wanted={Path(x['video']).name:x for x in json.loads(args.metadata.read_text())}
    if args.query_public is not None and set(wanted)&set(labels):
        raise ValueError("an independent query collection cannot contain training files")
    for name in wanted:
        record=wanted[name]
        start=max(float(record['speed_change_at_s'])+0.25,float(record['battle_start_s']))
        end=float(record['battle_end_s'])
        file=(args.query_public or args.public)/(name.split('-')[1].split('_')[0]+'.mp4')
        if args.query_public is not None:
            with file.open('rb') as fh:
                if hashlib.file_digest(fh,'sha256').hexdigest()!=record['sha256']:
                    raise ValueError(f"query footage hash changed: {file.name}")
        ref=model(db,name)
        track=Track();armed=Track();n=Counter()
        dir_out=args.out;dir_out.mkdir(exist_ok=True)
        with (dir_out/(file.stem+'.tsv')).open('w') as out:
            out.write('time_ms\txy\tgate\tpos\tmargin\n')
            for t,im in tv_frames(file,12,start,end):
                # 4× replay => consecutive 12fps media samples bracket ~333ms of game time.
                # Joining with time deliberately excludes the slow intro and playback transitions.
                recorded_speed=float(record['speed_multiplier'])
                n['frames']+=1
                current=[];ready=[]
                for xy in badges(im):
                    p,m,c=classify(im,xy,ref)
                    current.append((*xy,p,m,c));n['badges']+=1;n['appearance']+=c
                    occluded=c and spawn_clock(im,xy)
                    ready.append((*xy,p,m,c and not occluded))
                    if occluded:n['clock_blocked_single']+=1
                    if c:out.write(f'{t}\t{xy}\tsingle\t{p:.4f}\t{p-m:.4f}\n')
                matched=track.observe(t,current,recorded_speed)
                for (a,b) in matched:
                    x,y,score,m,_=a;n['paired']+=1
                    out.write(f'{t}\t{(x,y)}\tpair\t{score:.4f}\t{score-m:.4f}\n')
                    im.crop((max(0,x-37),y-23,min(W,x+38),min(H,y+46))).save(dir_out/f'{file.stem}-{t}-{x}-{y}.png')
                for a,b in armed.observe(t,ready,recorded_speed):
                    x,y,score,m,_=a;n['clock_clear_pair']+=1
                    out.write(f'{t}\t{(x,y)}\tclock-clear-pair\t{score:.4f}\t{score-m:.4f}\n')
        print(file.stem, 'first',start,'last',end,dict(n),flush=True)

def evaluate_player(args,db):
    ref=model(db)
    for video in args.player:
        tracks=[Track() for _ in range(4)]
        armed=[Track() for _ in range(4)]
        rgb=args.player_dir/(video+'-board.rgb')
        meta=args.player_dir/(video+'-board.csv')
        n=Counter()
        epochs=0
        for i,(t,im,eli,good,motion) in enumerate(player_frames(rgb,meta)):
            if not good:
                for tracker in tracks+armed:tracker.reset()
                continue
            cur=[];ready=[];n['eligible']+=1
            for xy in badges(im):
                p,neg,c=classify(im,xy,ref)
                cur.append((*xy,p,neg,c));n['badges']+=1;n['appearance']+=c
                occluded=c and spawn_clock(im,xy)
                ready.append((*xy,p,neg,c and not occluded))
                if occluded:n['clock_blocked_single']+=1
                if c:print(video,t,'single',xy,eli,round(p,3),round(p-neg,3),flush=True)
            for a,b in tracks[i%4].observe(t,cur):
                n['paired']+=1
                print(video,t,'paired',a,b,eli,flush=True)
            for a,b in armed[i%4].observe(t,ready):
                n['clock_clear_pair']+=1
                independent=motion[0 if a[0]<W//2 else 1]
                if independent is not None and independent>0:
                    n['nonduplicate_pair']+=1
                print(video,t,'clock-clear-pair',a,b,eli,'adjacent_local_changed_pixels',independent,flush=True)
        print(video,dict(n),flush=True)

if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--root',type=Path,default=Path(__file__).resolve().parent)
    ap.add_argument('--public',type=Path,required=True)
    ap.add_argument('--query-public',type=Path,help='additional, disjoint footage with pinned query hashes')
    ap.add_argument('--out',type=Path,required=True)
    ap.add_argument('--metadata',type=Path,required=True)
    ap.add_argument('--player-dir',type=Path)
    ap.add_argument('--player',nargs='*',default=[])
    ap.add_argument('--skip-tv',action='store_true')
    args=ap.parse_args()
    labels,db=prepared(args.root,args.public)
    if not args.skip_tv:evaluate_tv(args,labels,db)
    if args.player:evaluate_player(args,db)
