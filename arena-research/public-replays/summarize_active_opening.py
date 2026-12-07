"""Aggregate an offline gameplay read and the original visible control; no frame export."""
from bisect import bisect_right
from collections import Counter
from pathlib import Path
import argparse,csv,json

def bins(rows,start,end):
    subset=[r for r in rows if start<=int(r['ms'])<=end]
    viable=[int(r['ms']) for r in subset if r['published_shape']=='Jugá Caballero']
    return {'range_ms':[start,end],'frames':len(subset),
            'control':dict(Counter(r['visible_control'] for r in subset)),
            'tested_action_count':len(viable),
            'first_last_host_pts':(min(viable),max(viable)) if viable else None}

def phase(rows, start, end, poll):
    times=[int(r['ms']) for r in rows]
    admissions=[]
    for offset in range(poll):
        prev=None; last=None
        for tick in range(start+offset,end+1,poll):
            i=bisect_right(times,tick)-1
            if i<0:continue
            r=rows[i];ts=times[i]
            if tick-ts>95 or (last is not None and tick-last<300):continue
            last=tick
            if r['visible_control']!='running' or r['stable']!='starter' or r['candidate']!='Caballero':
                prev=None
                continue
            if prev is not None and 0<ts-prev<=700:
                admissions.append(ts)
                break
            prev=ts
    return {'poll_ms':poll,'phases':poll,'accepted_phase_count':len(admissions),
            'earliest_latest_host_pts':(min(admissions),max(admissions)) if admissions else None}

def main():
    a=argparse.ArgumentParser(description=__doc__)
    a.add_argument('aggregate',type=Path);a.add_argument('out',type=Path)
    args=a.parse_args()
    with args.aggregate.open() as inp:rows=list(csv.DictReader(inp,delimiter='|'))
    if not rows or not any(r['visible_control']=='stopped' for r in rows):raise ValueError('missing control evidence')
    if any((r['published_shape'] and r['published_shape']!='-') for r in rows if r['visible_control']!='running'):
        raise ValueError('host advice emitted while capture was visibly stopped')
    phases=[phase(rows,12833,19500,poll) for poll in (170,178,195)]
    result={'frames':len(rows),'original_visible_control':dict(Counter(r['visible_control'] for r in rows)),
            'windows':[bins(rows,a,b) for a,b in [(8000,11350),(11400,12833),(12900,19500),(19833,21167)]],
            'phases_after_restart':phases,
            'limit':'Host-only calculations on older recording, not rendering or timing on physical phone.'}
    args.out.write_text(json.dumps(result,ensure_ascii=False,indent=2)+'\n')
if __name__=='__main__':main()
