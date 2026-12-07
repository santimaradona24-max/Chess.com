"""Offline real-frame timing feasibility; never conditions Android input or suggests a live move."""
import argparse
from bisect import bisect_right
from collections import Counter
import csv
import json
from pathlib import Path
import zlib
import numpy as np
from PIL import Image
from temporal_knight_audit import badges,classify,model,prepared,spawn_clock,Track,MX,MY,BX,BY
from starter_tower_presence import reference_pair,scores
from second_row_bank_check import read_bank,counts
from rehearse_starter_mini import inputs,split_cells

BANK_RECT=(46,137,45,171)
def moved(a,b,r):
    x1,x2,y1,y2=r
    d=np.abs(a[y1:y2,x1:x2,:].astype(np.int16)-b[y1:y2,x1:x2,:].astype(np.int16)).sum(axis=2)
    return int((d>32).sum())

def study(args):
    with args.board.with_suffix('.csv').open() as f:
        rows=list(csv.DictReader(f))
    board=np.memmap(args.board.with_suffix('.rgb'),mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    if len(rows)!=len(board):raise ValueError('read stream length mismatch')
    hud=inputs(args.hud)
    times=[int(r['time_ms']) for r in rows]
    if not times or any(t<=s for s,t in zip(times,times[1:])):raise ValueError('invalid recorded PTS')
    if times!=list(hud):raise ValueError('frame probes used dissimilar timestamps')
    _,db=prepared(args.root,args.public)
    ref=model(db)
    ref_banks=[read_bank(b) for b in args.bank];roofs=reference_pair(args.bank)
    cases=[];reasons=Counter()
    for i,r in enumerate(rows):
        t=times[i];h=hud[t];a=board[i]
        if r['valid']!='true' or h['atlas_stable']!='true' or h['system_nav']!='false' or h['selection']!='false' or r['selection']!='false':
            reasons['unregistered_or_blocked']+=1
            cases.append((None,[],False,0));continue
        if r['source_frame_sha256']!=h['source_frame_sha256'] or str(zlib.crc32(a))!=h['registered_board_crc']:
            raise ValueError('independently normalized field does not match HUD witness')
        hslots=split_cells(h['independent_slots']);prices=split_cells(h['printed'])
        payable=sum(c=='MINI' and k=='4' for c,k in zip(hslots,prices))==1 and int(h['elixir'])>=4
        pose=Image.fromarray(a).transform((384,854),Image.Transform.AFFINE,
                     (1/MX,0,-BX/MX,0,1/MY,-BY/MY-230),resample=Image.Resampling.BILINEAR)
        c=[]
        for xy in badges(pose):
            ps,ns,found=classify(pose,xy,ref)
            c.append((*xy,ps,ns,found and not spawn_clock(pose,xy)))
        left=[x for x in c if x[0]<192 and x[-1]]
        right=[x for x in c if x[0]>=192]
        (l,_),(m,_)=scores(a,roofs)
        compatible=len(left)==1 and not right and payable and min(l,m)>=.85 and all(counts(bank,a.astype(np.int16))[1]<=25 for bank in ref_banks)
        j=bisect_right(times,t-60)-1
        recent=moved(board[j],a,BANK_RECT) if j>=0 and rows[j]['valid']=='true' and t-times[j]<=90 else 0
        reasons['same_frame']+=1
        reasons['safe_scope_excluding_time']+=compatible
        cases.append((h,c,compatible,recent))
    print('frames',len(cases), 'known',dict(reasons))
    print('ms','own_proof','plate_x_y','appearance','local_change','candidate_without_time',sep='\t')
    for t,(h,c,g,m) in zip(times,cases):
        if c: print(t,'slot3' if h and split_cells(h['independent_slots'])[2]=='MINI' else '-',[(a[0],a[1]) for a in c],[k[-1] for k in c],m,g,sep='\t')

    if args.timeline:
        with args.timeline.open('w') as f:
            for t,(h,c,g,m) in zip(times,cases):
                plaques=','.join(f'{a}:{b}:{int(ok)}' for a,b,_,_,ok in c)
                f.write(f'{t}\t{int(h is not None)}\t{int(g)}\t{m}\t{plaques}\n')
    # Phase is unknown. These are deterministic enumerations of millisecond
    # phase in one trace, not percentages of matches or estimates of game skill.
    summary=[]
    for poll,interval in ((170,300),(178,300),(195,300),(170,140),(120,110),(100,100),(83,100),(50,100)):
        q=Counter();totaltime=[]
        for phase in range(poll):
            track=Track();last=None;accepted=[];weak=[]
            for tick in range(times[0]+phase,times[-1]+1,poll):
                f=bisect_right(times,tick)-1
                if f<0 or (last is not None and tick-last<interval):continue
                if tick-times[f]>35:continue
                last=tick
                h,cs,good,diff=cases[f]
                if h is None:
                    track.reset();continue
                hits=track.observe(times[f],cs)
                if good and any(a[0]<192 for a,b in hits):
                    weak.append(times[f])
                    if diff>=100:accepted.append(times[f])
            if weak:q['appearance_pair']+=1
            if accepted:
                q['advancing_and_locally_fresh']+=1
                totaltime.append(min(accepted))
        row={'poll_period_ms':poll,'scan_spacing_ms':interval,
             'phases_checked':poll,'phases_with_pair':q['appearance_pair'],
             'phases_with_pair_and_local_motion':q['advancing_and_locally_fresh'],
             'first_pts_range_if_admitted': [min(totaltime),max(totaltime)] if totaltime else None}
        summary.append(row)
        print(row)
    print('bounded follow-up, not a continuous high-rate scan:')
    burst=[]
    # Use the same first-scan floor. At most one earlier recheck can be
    # requested per episode; then back to normal. Start from the unknown
    # scheduler phase and model completion of the first read separately.
    for poll in (170,178,195):
        for work in (0,25,60,130,220):
            for minimum in (100,300):
                q=Counter();pts=[];counts_scan=[]
                for phase in range(poll):
                    track=Track();last=None;early_wait=None
                    first=[];scan_count=0;triggered=False
                    next_phase=times[0]+phase
                    for tick in range(next_phase,times[-1]+1,poll):
                        f=bisect_right(times,tick)-1
                        if f<0 or tick-times[f]>35:continue
                        ordinary=last is None or tick-last>=300
                        bonus=early_wait is not None and early_wait[0]<=tick<=early_wait[1] and not ordinary
                        if not ordinary and not bonus:continue
                        if bonus:q['boosts']+=1
                        if early_wait is not None:
                            # Any subsequent admissible read consumes or
                            # clears the one-shot token, whichever is first.
                            early_wait=None
                        last=tick;scan_count+=1
                        h,cs,good,diff=cases[f]
                        if h is None:
                            track.reset();continue
                        hits=track.observe(times[f],cs)
                        if good and any(a[0]<192 for a,b in hits) and diff>=minimum:
                            first.append(times[f])
                        # Eligible and local motion observed, not a generic
                        # "recent pixel changed" trigger by itself. Never
                        # expand the two-read or legal-cell conditions.
                        if not triggered and good and diff>=minimum and not first:
                            triggered=True
                            early_wait=(tick+max(120,work),tick+285)
                    counts_scan.append(scan_count)
                    if first:
                        q['phases']+=1;pts.append(min(first))
                item={'poll_ms':poll,'worker_ms':work,'min_local_motion_pixels':minimum,
                      'phases_checked':poll,'phases_with_early_evidence':q['phases'],
                      'extra_reads_consumed_across_phases':q['boosts'],
                      'scans_per_phase_min_max':[min(counts_scan),max(counts_scan)],
                      'first_pts_range_if_admitted':[min(pts),max(pts)] if pts else None}
                burst.append(item)
                if minimum==100:print(item)

    if args.out:
        args.out.write_text(json.dumps({'counts':reasons,'schedule':summary,'one_extra_read':burst},indent=2,ensure_ascii=False)+'\n')

if __name__=='__main__':
    ap=argparse.ArgumentParser(description=__doc__)
    for k in ('board','hud','root','public'):ap.add_argument('--'+k,type=Path,required=True)
    ap.add_argument('--bank',type=Path,action='append',required=True)
    ap.add_argument('--out',type=Path)
    ap.add_argument('--timeline',type=Path,help='optional local geometry/time TSV for the independent Java gate; not a distributable asset')
    args=ap.parse_args()
    if len(args.bank)!=2:raise ValueError('exactly two terrain references')
    study(args)
