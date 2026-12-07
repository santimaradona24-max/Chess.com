"""Bound an optional early board scan; never use a cheap plaque match as an action."""
from bisect import bisect_right
from pathlib import Path
from collections import Counter
import argparse,json
from temporal_knight_audit import Track

def read(path):
    frames=[]
    for line in path.read_text().splitlines():
        stamp,valid,good,diff,encoded=line.split('\t')
        pts=int(stamp)
        if frames and pts<=frames[-1][0]:raise ValueError('non-increasing timeline')
        c=[]
        for obj in encoded.split(',') if encoded else []:
            x,y,f=map(int,obj.split(':'))
            c.append((x,y,.9,0.,bool(f)))
        frames.append((pts,bool(int(valid)),bool(int(good)),int(diff),c))
    return frames

def evaluate(frames,poll,strategy):
    times=[r[0] for r in frames]
    out=Counter()
    all_yes=[]
    scans=[]
    for phase in range(poll):
        track=Track();last_scan=None;landed=None;spent=False;cheap_at=None;n=0
        for tick in range(times[0]+phase,times[-1]+1,poll):
            j=bisect_right(times,tick)-1
            if j<0 or tick-times[j]>35:continue
            t,usable,good,diff,c=frames[j]
            if not usable:cheap_at=None
            seen=usable and len(c)==1 and c[0][0]<192 and diff>=100
            trusted=seen and c[0][-1] and good
            arm=seen if strategy=='plaque' else trusted if strategy=='typed' else False
            if arm:cheap_at=t
            ordinary=last_scan is None or tick-last_scan>=300
            # Unlike a global 140-ms rate, this introduces at most one extra
            # expensive pass. A plaque only changes cadence, not the decision.
            extra=not ordinary and not spent and cheap_at is not None and 0<=t-cheap_at<=35 and tick-last_scan>=100
            if not ordinary and not extra:continue
            if extra:
                spent=True;out['extra_reads']+=1
            last_scan=tick;n+=1
            if not usable:
                track.reset();continue
            hit=track.observe(t,c)
            if landed is None and good and diff>=100 and any(x[0]<192 for x,y in hit):
                landed=t
        scans.append(n)
        if landed is not None:
            out['phases_with_pair']+=1
            all_yes.append(landed)
    return {'strategy':strategy,'poll_ms':poll,'phases':poll,
            'phases_with_pair':out['phases_with_pair'],'extra_reads':out['extra_reads'],
            'scan_count_span':[min(scans),max(scans)],'first_pts_if_pair':[min(all_yes),max(all_yes)] if all_yes else None}

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('timeline',type=Path);p.add_argument('summary',type=Path)
    args=p.parse_args()
    frames=read(args.timeline)
    result=[evaluate(frames,poll,strategy) for poll in (150,170,178,195,220) for strategy in ('baseline','plaque','typed')]
    for row in result:print(json.dumps(row))
    args.summary.write_text(json.dumps(result,indent=2)+'\n')
