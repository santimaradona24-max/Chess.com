"""Research join, not an Arena APK feature, a release gate, or a real touch."""
import argparse
from collections import Counter
from pathlib import Path
import csv
import numpy as np
import zlib

from temporal_knight_audit import Track,badges,classify,model,player_frames,prepared,spawn_clock
from starter_tower_presence import reference_pair,scores
from second_row_bank_check import read_bank,counts

def split_cells(raw):
    if not raw.startswith('[') or not raw.endswith(']'):
        raise ValueError("invalid slot row")
    a=raw[1:-1].split(', ')
    if len(a)!=4:raise ValueError("not four slots")
    return a

def inputs(path):
    with path.open() as inp:
        table={}
        for row in csv.DictReader(inp,delimiter='|'):
            t=int(row['time_ms'])
            if t in table:raise ValueError("duplicate input sample")
            table[t]=row
        return table

def rehearsal(args):
    _,db=prepared(args.root,args.public)
    ref=model(db)
    known=inputs(args.hud)
    tracks=[Track() for _ in range(4)]
    raw=np.memmap(args.player.with_suffix('.rgb'),mode='r',dtype=np.uint8).reshape(-1,345,384,3)
    with args.player.with_suffix('.csv').open() as meta:
        frame_rows=list(csv.DictReader(meta))
    if len(frame_rows)!=len(raw):raise ValueError("frame hashes do not line up with the board data")
    bank=[read_bank(p) for p in args.bank]
    roofs=reference_pair(args.bank)
    reasons=Counter()
    for i,(t,tv,eli,good,motion) in enumerate(player_frames(args.player.with_suffix('.rgb'),args.player.with_suffix('.csv'))):
        if not good:
            for tr in tracks:tr.reset()
            reasons['invalid-scene-hud-selection-or-resource']+=1
            continue
        b=[]
        for xy in badges(tv):
            p,n,match=classify(tv,xy,ref)
            b.append((*xy,p,n,match and not spawn_clock(tv,xy)))
        pairs=tracks[i%4].observe(t,b)
        left=[xy for xy,old in pairs if xy[0]<192]
        if len(left)!=1:
            reasons['no-unique-left-advancing-Knight-pair']+=1
            continue
        if not motion[0]:
            reasons['duplicate-or-no-adjacent-motion']+=1
            continue
        row=known.get(t)
        if row is None or row['atlas_stable']!='true' or row['selection']!='false' or row['system_nav']!='false' or int(row['elixir'])!=eli:
            reasons['same-frame-HUD-proof-mismatch']+=1
            continue
        slots=split_cells(row['independent_slots']); prices=split_cells(row['printed'])
        candidate=[k for k,v in enumerate(slots) if v=='MINI' and prices[k]=='4']
        if len(candidate)!=1 or eli<4:
            reasons['Mini-not-independently-payable']+=1
            continue
        if not row.get('source_frame_sha256') or row['source_frame_sha256']!=frame_rows[i].get('source_frame_sha256'):
            reasons['raw-source-frames-do-not-match']+=1
            continue
        if str(zlib.crc32(raw[i]))!=row.get('registered_board_crc'):
            reasons['registered-board-bytes-do-not-match']+=1
            continue
        tile=raw[i].astype(np.int16)
        (l,_),(r,_)=scores(tile,roofs)
        if min(l,r)<.85:
            reasons['towers-not-affirmatively-standing']+=1
            continue
        if any(counts(bank0,tile)[1]>25 for bank0 in bank):
            reasons['candidate-tile-not-clear-in-both-reference-banks']+=1
            continue
        reasons['historical-trial-only']+=1
        print(f'{t}ms: Mini P.E.K.K.A. slot={candidate[0]+1}, payable=4, own elixir={eli}, left Knight candidate;'
              ' historical candidate center=(101,391). No current-match legal placement or physical draw proof.',flush=True)
    print(dict(reasons))

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--root',type=Path,default=Path(__file__).resolve().parent)
    p.add_argument('--public',type=Path,required=True)
    p.add_argument('--player',type=Path,required=True,help='current local normalization file basename')
    p.add_argument('--hud',type=Path,required=True,help='same-timeline local StarterDecisionInputs output')
    p.add_argument('--bank',type=Path,action='append',required=True)
    args=p.parse_args()
    if len(args.bank)!=2:raise ValueError('need both independent published terrain reference banks')
    rehearsal(args)
