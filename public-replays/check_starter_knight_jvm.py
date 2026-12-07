"""Compare host-only JVM witness against pinned footage, not a runtime classifier."""
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from collections import Counter
import argparse
import csv
import hashlib
import json
import re
import struct
import subprocess
import tempfile
import numpy as np
from temporal_knight_audit import (
    prepared, model, badges, classify, spawn_clock, tv_frames, player_frames, Track
)

def lines_for(p, queries, sample_stride, refs):
    results=Counter()
    oracle=[Track() for _ in range(4)];oracle_clear=[Track() for _ in range(4)]
    max_delta=0
    clear=[]
    for i,(t,img,speed,enabled,motion,phase,raw) in enumerate(queries):
        if not enabled:
            p.stdin.write(struct.pack('>qdiB',-2,0.0,0,0))
            p.stdin.flush()
            if p.stdout.readline()!=b'RESET\n':raise RuntimeError('missing reset')
            for track in oracle+oracle_clear:track.reset()
            results['reset']+=1
            continue
        # Frames are streamed; only proof files are retained.
        p.stdin.write(struct.pack('>qdiB',t,speed,phase,int(raw is not None))+(img.tobytes() if raw is None else raw.tobytes()))
        p.stdin.flush()
        start=p.stdout.readline().decode().split()
        if len(start)!=5 or start[:2]!=['FRAME',str(t)]:
            raise RuntimeError(f'invalid frame response {start!r}')
        counts=list(map(int,start[3:]))
        if counts!=([-1,-1] if motion is None else list(motion)):
            raise AssertionError((t,counts,motion))
        if raw is not None and motion is not None:results['adjacent_motion_parity']+=1
        results['frames']+=1
        seen={}
        paired=[]
        kept=[]
        while True:
            line=p.stdout.readline().split()
            if not line:raise EOFError('JVM exited before end')
            if line==[b'END']:break
            op,*rest=line
            if op==b'BADGE':
                x,y,pos,neg,clock=int(rest[0]),int(rest[1]),float(rest[2]),float(rest[3]),rest[4]==b'true'
                seen[x,y]=pos,neg,clock
                results['badges']+=1
                if pos>=.78 and pos-neg>=.08:results['appearance']+=1
                if clock:results['clock_blocked_single']+=1
            elif op in (b'PAIR',b'CLEAR'):
                pair=tuple(map(int,rest))
                if op==b'PAIR':paired.append(pair);results['paired']+=1
                else:
                    kept.append(pair);results['clock_clear_pair']+=1
                    clear.append((t,pair))
                    if counts[0 if pair[0]<192 else 1]>0:
                        results['motion_clock_clear_pair']+=1
                        print('JVM nonduplicate',t,pair,'changed',counts[0 if pair[0]<192 else 1],flush=True)
            else:raise RuntimeError(f'unknown JVM response {line}')
        if sample_stride and (i%sample_stride==0 or (t and (paired or kept))):
            expect=badges(img)
            if set(expect)!=seen.keys():
                results['parity_plaque_mismatch']+=1
                print('Plaque parity differs',t,expect,list(seen),flush=True)
            for xy in set(expect)&seen.keys():
                a,b,c=classify(img,xy,refs)
                clock=c and spawn_clock(img,xy)
                jp,jn,jc=seen[xy]
                max_delta=max(max_delta,abs(jp-a),abs(jn-b))
                if c!=(jp>=.78 and jp-jn>=.08) or clock!=jc:results['parity_label_mismatch']+=1
            results['parity_frames']+=1
            results['parity_badges']+=len(expect)
        if sample_stride==1:
            cdata=[];kdata=[]
            for (x,y),(a,b,clock) in seen.items():
                pa,pb,yes=classify(img,(x,y),refs)
                cdata.append((x,y,pa,pb,yes))
                kdata.append((x,y,pa,pb,yes and not spawn_clock(img,(x,y))))
            for tr,data,actual in ((oracle[phase],cdata,paired),(oracle_clear[phase],kdata,kept)):
                expected={(*a[:2],*b[:2]) for a,b in tr.observe(t,data,speed)}
                if expected!=set(actual):results['parity_pair_mismatch']+=1
    p.stdin.write(struct.pack('>q',-1))
    p.stdin.close()
    if p.wait():raise RuntimeError(p.stderr.read().decode())
    return results,clear,max_delta

def with_worker(classes, queries, stride, refs):
    with tempfile.NamedTemporaryFile() as fh:
        p,n=refs
        fh.write(struct.pack('>ii',len(p),len(n)))
        fh.write(p.astype('>f8').tobytes())
        fh.write(n.astype('>f8').tobytes())
        fh.flush()
        with subprocess.Popen(['java','-Xms24m','-Xmx96m','-cp',str(classes),'StarterKnightEvidence',fh.name],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.PIPE) as proc:
            return lines_for(proc,queries,stride,refs)

def metadata_queries(path,one):
    start=max(float(one['speed_change_at_s'])+.25,float(one['battle_start_s']))
    end=float(one['battle_end_s'])
    speed=float(one['speed_multiplier'])
    yield from ((t,img,speed,True,None,0,None) for t,img in tv_frames(path,12,start,end))

def player_queries(d):
    # Existing Python normalization, purposefully not an Android input or runtime gate.
    field=d.with_suffix('.rgb'); metadata=d.with_suffix('.csv')
    raw=np.memmap(field,mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    for i,(t,img,_elixir,eligible,motion) in enumerate(player_frames(field,metadata)):
        yield t,img,1,eligible,None if motion[0] is None else motion,i%4,raw[i]

def expected_pairs(file):
    def pair(s):
        return tuple(map(int,re.findall(r'\d+',s)))
    with file.open() as f:
        return {(int(r['time_ms']),pair(r['xy'])) for r in csv.DictReader(f,delimiter='\t') if r['gate']=='clock-clear-pair'}

def require_parity(c,error,need_positive=True):
    if (need_positive and not c['parity_badges']) or not c['parity_frames'] or error>1e-4 or any(c[k] for k in (
        'parity_plaque_mismatch','parity_label_mismatch','parity_pair_mismatch','new_clear','missing_clear'
    )):
        raise AssertionError((dict(c),error))

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    for k in ('source','public','classes'):
        parser.add_argument('--'+k,type=Path,required=True)
    for k in ('query','meta','old-results'):
        parser.add_argument('--'+k,type=Path)
    parser.add_argument('--player',type=Path,action='append',default=[],help='local registered .csv/.rgb basename; repeatable')
    parser.add_argument('--stride',type=int,default=17)
    args=parser.parse_args()
    if args.meta and (not args.query or not args.old_results or args.stride<1):
        parser.error('public comparison needs footage, previous Python results, and a positive stride')
    if not args.meta and not args.player:
        parser.error('no footage selected')
    _,db=prepared(args.source,args.public)
    ref=model(db)
    local_total=Counter();local_error=0
    for i,source in enumerate(args.player,1):
        counts,clear,error=with_worker(args.classes,player_queries(source),1,ref)
        print('LOCAL HISTORICAL NORMALIZATION',i,':',dict(counts),f'largest score delta={error:.7g}','pairs',clear,flush=True)
        require_parity(counts,error,need_positive=False)
        local_total.update(counts);local_error=max(local_error,error)
    if args.player:require_parity(local_total,local_error,need_positive=False)
    if not args.meta:return
    def one(record):
        file=args.query/(Path(record['video']).name.split('-')[1].split('_')[0]+'.mp4')
        with file.open('rb') as fp:
            if hashlib.file_digest(fp,'sha256').hexdigest()!=record['sha256']:raise ValueError(file.name)
        counts,clear,error=with_worker(args.classes,metadata_queries(file,record),args.stride,ref)
        if args.old_results:
            old=expected_pairs(args.old_results/(file.stem+'.tsv'))
            now={(t,p[:2]) for t,p in clear}
            counts['new_clear']=len(now-old);counts['missing_clear']=len(old-now)
            if now!=old:print(file.stem,'changed',sorted(now-old),sorted(old-now),flush=True)
        print(file.stem,dict(counts),f'largest score delta={error:.7g}',flush=True)
        return counts,error
    with ThreadPoolExecutor(max_workers=3) as exe:
        total=Counter();worst=0
        for count,error in exe.map(one,json.loads(args.meta.read_text())):
            total.update(count);worst=max(worst,error)
    print('TOTAL',dict(total),f'largest score delta={worst:.7g}',flush=True)
    require_parity(total,worst)

if __name__=='__main__':main()
